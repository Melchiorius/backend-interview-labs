#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
export LC_ALL=C
unset CLASSPATH JDK_JAVAC_OPTIONS JDK_JAVA_OPTIONS JAVA_TOOL_OPTIONS _JAVA_OPTIONS
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
fail() { printf 'FAIL: %s\n' "$*" >&2; exit 1; }
# Resolve all tools to one actual JDK, rather than trusting --release or PATH aliases.
for tool in java javac javap; do
  path=$(readlink -f "$(command -v "$tool")")
  printf '%s: %s\n' "$tool" "$path"
  [[ ${path%/*} == "${bin:-${path%/*}}" ]] || fail 'mixed JDK tools'
  bin=${path%/*}
done
run() { printf 'COMMAND'; printf ' %q' "$@"; printf '\n'; timeout --kill-after=2s 60s "$@"; }
run "$bin/java" -version 2>&1
run "$bin/javac" -version
run "$bin/javap" -version
[[ $(timeout 60s "$bin/javac" -version) =~ ^javac\ 21([.+-]|$) ]] || fail 'javac is not 21'
[[ $(timeout 60s "$bin/java" -version 2>&1) =~ version\ \"21([.+-]|\") ]] || fail 'java is not 21'
[[ $(timeout 60s "$bin/javap" -version) =~ ^21([.+-]|$) ]] || fail 'javap is not 21'
compile() {
  local dest=$1 release=$2 debug=$3 src=$4
  mkdir "$dest"
  printf 'COMMAND'; printf ' %q' "$bin/javac" --release "$release" -encoding UTF-8 "$debug" -Xlint:all -Werror -classpath "$dest" -d "$dest" "$src"; printf '\n'
  timeout --kill-after=2s 60s "$bin/javac" --release "$release" -encoding UTF-8 "$debug" -Xlint:all -Werror -classpath "$dest" -d "$dest" "$src" > "$work/compile.log" 2> "$work/err" || { cat "$work/compile.log" "$work/err" >&2; fail 'positive compilation'; }
  [[ ! -s "$work/compile.log" && ! -s "$work/err" ]] || fail 'compile output'
  printf 'EXIT compile=0\n'
}
dump() {
  local file=$1 dest=$2
  printf 'COMMAND %q -v -c -p -s %q\n' "$bin/javap" "$file"
  timeout --kill-after=2s 60s "$bin/javap" -v -c -p -s "$file" > "$dest" 2> "$work/err" || fail "javap $file"
  [[ ! -s "$work/err" ]] || fail 'javap stderr'
}
execute() {
  local dir=$1 cls=$2 expected=$3
  printf 'COMMAND %q -cp %q %q\n' "$bin/java" "$dir" "$cls"
  timeout --kill-after=2s 60s "$bin/java" -cp "$dir" "$cls" > "$work/stdout" 2> "$work/err" || { cat "$work/err" >&2; fail "java $cls"; }
  [[ ! -s "$work/err" ]] || fail 'runtime stderr'
  diff -u "$expected" "$work/stdout"
  cat "$work/stdout"
  printf 'EXIT java=0, stderr empty, stdout matched\n'
}
require() { grep -Eq -- "$2" "$1" || fail "missing $2 in $1"; }
reject() { if grep -Eq -- "$2" "$1"; then fail "unexpected $2 in $1"; fi; }
# Exactly one declaration in the class body with the selected name and descriptor.
member() {
  local source=$1 name=$2 desc=$3 dest=$4
  awk -v name="$name" -v desc="$desc" '
    /^\{$/ { body=1; next }
    /^\}$/ { body=0; active=0 }
    body && /^  [^ ]/ {
      active=0; candidate=0
      if ($0 ~ ("(^|[ ])" name "\\(")) candidate=1
      if ($0 ~ ("[ ]" name ";$")) candidate=1
      declaration=$0; next
    }
    body && candidate && /^    descriptor:/ {
      if ($2==desc) { active=1; found++; print declaration }
      candidate=0
    }
    active {print}
    END {if(found!=1) exit 1}
  ' "$source" > "$dest" || fail "missing/ambiguous $name $desc in $source"
}
# Check a specific opcode and symbolic target on the same instruction line.
ins() { require "$1" "^[[:space:]]*[0-9]+:[[:space:]]+$2([[:space:]]|$)$3"; }
header() {
  local file=$1 major=$2 hex=$3 listing=$4 bytes
  bytes=$(od -An -tx1 -N8 "$file" | tr -d ' \n')
  [[ $bytes == "cafebabe0000$hex" ]] || fail "header $bytes"
  require "$listing" '^[[:space:]]*minor version: 0$'
  require "$listing" "^[[:space:]]*major version: $major$"
  printf 'HEADER %s %s major=%s minor=0\n' "$file" "$bytes" "$major"
}
compile "$work/out21" 21 -g src/BytecodeProbe.java
compile "$work/out17" 17 -g src/BytecodeProbe.java
compile "$work/nog" 21 -g:none src/BytecodeProbe.java
compile "$work/api21" 21 -g src/ReleaseApi.java
printf 'api21=67\n' > "$work/api.expected"
for variant in out21 out17 nog; do
  dir="$work/$variant"; listing="$work/$variant.dump"
  dump "$dir/BytecodeProbe.class" "$listing"
  dump "$dir/BytecodeProbe\$Step.class" "$work/$variant.step"
  dump "$dir/BytecodeProbe\$Child.class" "$work/$variant.child"
  if [[ $variant == out17 ]]; then header "$dir/BytecodeProbe.class" 61 003d "$listing"; else header "$dir/BytecodeProbe.class" 65 0041 "$listing"; fi
  require "$listing" '^Constant pool:$'
  require "$listing" 'Methodref.*BytecodeProbe\$Base\.apply:\(I\)I'
  member "$listing" C I "$work/constant"
  require "$work/constant" 'ConstantValue: int 67$'
  member "$work/$variant.step" apply '(I)I' "$work/abstract"
  require "$work/abstract" 'ACC_ABSTRACT'; reject "$work/abstract" '^    Code:'
  execute "$dir" BytecodeProbe expected.stdout
  # R02 and R03: scoped method blocks, also on the no-debug variant.
  for spec in 'arithmetic|(II)I' 'mixed|(IJD)J' 'viaBase|(LBytecodeProbe$Base;I)I' 'viaInterface|(LBytecodeProbe$Step;I)I' 'overloadObject|(Ljava/lang/Object;)I' 'overloadString|(Ljava/lang/String;)I' 'create|()LBytecodeProbe;' 'fields|(LBytecodeProbe;II)I' 'capture|(I)Ljava/util/function/IntUnaryOperator;' 'lambda|(II)I' 'divide|(I)I'; do
    name=${spec%%|*}; desc=${spec#*|}; member "$listing" "$name" "$desc" "$work/$name"
    require "$work/$name" '^    Code:'
  done
  member "$work/$variant.child" superApply '(I)I' "$work/superApply"
  require "$work/superApply" '^    Code:'
  for op in 'iload(_[0-9]+)?' 'istore(_[0-9]+)?' iadd 'if_icmp[a-z]+' ireturn; do ins "$work/arithmetic" "$op" '.*'; done
  # Every observed conditional/unconditional branch target must be an actual instruction.
  awk '/^[[:space:]]*[0-9]+: / {offset=$1; sub(/:$/, "", offset); code[offset]=1; if($2 ~ /^(if|goto)/) targets[$3]=1} END {for(t in targets) if(!(t in code)) exit 1}' "$work/arithmetic" || fail 'branch target'
  require "$work/mixed" 'locals=[5-9][0-9]*,|locals=[1-9][0-9]+,'
  for op in 'lload_1|lload[[:space:]]+1' 'iload_0|iload[[:space:]]+0' 'dload_3|dload[[:space:]]+3' i2l d2l ladd lreturn; do ins "$work/mixed" "($op)" '.*'; done
  ins "$work/viaBase" invokevirtual '.*// Method BytecodeProbe\$Base\.apply:\(I\)I$'
  ins "$work/viaInterface" invokeinterface '.*// InterfaceMethod BytecodeProbe\$Step\.apply:\(I\)I$'
  ins "$work/superApply" invokespecial '.*// Method BytecodeProbe\$Base\.apply:\(I\)I$'
  ins "$work/overloadObject" invokestatic '.*// Method (BytecodeProbe\.)?choose:\(Ljava/lang/Object;\)I$'
  ins "$work/overloadString" invokestatic '.*// Method (BytecodeProbe\.)?choose:\(Ljava/lang/String;\)I$'
  ins "$work/create" new '.*// class BytecodeProbe$'; ins "$work/create" dup '.*'
  ins "$work/create" invokespecial '.*// Method (BytecodeProbe\.)?"<init>":\(\)V$'
  for op in putfield getfield; do ins "$work/fields" "$op" '.*// Field (BytecodeProbe\.)?value:I$'; done
  for op in putstatic getstatic; do ins "$work/fields" "$op" '.*// Field (BytecodeProbe\.)?shared:I$'; done
  ins "$work/capture" invokedynamic '.*// InvokeDynamic #[0-9]+:applyAsInt:\(I\)Ljava/util/function/IntUnaryOperator;$'
  # The actual instruction's CP index must refer to the same bootstrap ordinal and callsite descriptor.
  read -r cp bootstrap < <(awk '/: invokedynamic / {gsub(/[#,:]/,"",$3); split($0,a,"InvokeDynamic #"); split(a[2],b,":"); print $3,b[1]}' "$work/capture")
  [[ $cp =~ ^[0-9]+$ && $bootstrap =~ ^[0-9]+$ ]] || fail 'dynamic indexes'
  require "$listing" "^[[:space:]]*#$cp = InvokeDynamic[[:space:]]+#$bootstrap:#[0-9]+[[:space:]]+// #$bootstrap:applyAsInt:\(I\)Ljava/util/function/IntUnaryOperator;$"
  awk -v ordinal="$bootstrap" '/^BootstrapMethods:$/ {inboot=1;next} inboot && /^[^ ]/ {inboot=0} inboot && /^  [0-9]+:/ {active=($1==ordinal ":"); if(active) count++} inboot && active {print} END {if(count!=1) exit 1}' "$listing" > "$work/bootstrap" || fail 'bootstrap association'
  # Match bootstrap_method_ref on the selected entry header, not a handle in Method arguments.
  require "$work/bootstrap" "^  $bootstrap: #[0-9]+ REF_invokeStatic java/lang/invoke/LambdaMetafactory\.metafactory:"
  ins "$work/lambda" invokestatic '.*// Method (BytecodeProbe\.)?capture:\(I\)Ljava/util/function/IntUnaryOperator;$'
  ins "$work/lambda" invokeinterface '.*// InterfaceMethod java/util/function/IntUnaryOperator\.applyAsInt:\(I\)I$'
  ins "$work/divide" idiv '.*'; ins "$work/divide" ireturn '.*'
  awk '/^[[:space:]]*[0-9]+: / {offset=$1; sub(/:$/, "", offset); code[offset]=$2; if($2=="idiv") {div=offset; n++}} /Class java\/lang\/ArithmeticException$/ && $1 ~ /^[0-9]+$/ {from=$1;to=$2;handler=$3;rows++} END {if(n!=1||rows!=1||!(from in code)||!(to in code)||!(handler in code)||!(from+0<=div+0 && div+0<to+0)) exit 1; printf "HANDLER from=%s to=%s target=%s idiv=%s instruction=%s\n",from,to,handler,div,code[handler]}' "$work/divide" || fail 'exception range/handler'
  require "$work/arithmetic" 'StackMapTable: number_of_entries = [1-9]'
  require "$work/divide" 'StackMapTable: number_of_entries = [1-9]'
  require "$work/divide" 'stack = \[ class java/lang/ArithmeticException \]'
  for name in arithmetic mixed divide; do
    if [[ $variant == nog ]]; then reject "$work/$name" '(LineNumberTable|LocalVariableTable):'; else require "$work/$name" 'LineNumberTable:'; require "$work/$name" 'LocalVariableTable:'; fi
  done
  if [[ $variant == out21 ]]; then
    for name in arithmetic mixed viaBase viaInterface superApply overloadObject overloadString create fields capture lambda divide bootstrap; do printf 'OBSERVED %s %s\n' "$variant" "$name"; cat "$work/$name"; done
  fi
  printf 'PASS %s: runtime, named method blocks, branches, bootstrap, exception range and metadata\n' "$variant"
done
execute "$work/api21" ReleaseApi "$work/api.expected"
mkdir "$work/api17"
printf 'COMMAND %q --release 17 -encoding UTF-8 -g -Xlint:all -Werror -XDrawDiagnostics -classpath %q -d %q src/ReleaseApi.java\n' "$bin/javac" "$work/api17" "$work/api17"
set +e
timeout --kill-after=2s 60s "$bin/javac" --release 17 -encoding UTF-8 -g -Xlint:all -Werror -XDrawDiagnostics -classpath "$work/api17" -d "$work/api17" src/ReleaseApi.java > "$work/negative.out" 2> "$work/negative.err"
status=$?
set -e
cat "$work/negative.err"
[[ $status -eq 1 && ! -s "$work/negative.out" ]] || fail "negative status=$status"
line=$(grep -n 'getFirst()' src/ReleaseApi.java | cut -d: -f1)
require "$work/negative.err" "^ReleaseApi.java:$line:[0-9]+: compiler.err.cant.resolve.location.args: kindname.method, getFirst,.*java.util.List"
[[ $(wc -l < "$work/negative.err") -eq 2 ]] || fail 'unexpected extra diagnostics'
require "$work/negative.err" '^1 error$'
[[ -z $(find "$work/api17" -type f -print) ]] || fail 'negative produced stale output'
printf 'PASS: JVM-BYTECODE R01-R03, N01 actual javac exit=%s; no old runtime or verifier-rejection run\n' "$status"
