#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
export LC_ALL=C
unset CLASSPATH JDK_JAVAC_OPTIONS JDK_JAVA_OPTIONS JAVA_TOOL_OPTIONS _JAVA_OPTIONS
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
fail() { printf 'FAIL: %s\n' "$*" >&2; exit 1; }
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
[[ $(timeout 60s "$bin/java" -version 2>&1) =~ version\ \"21([.+-]|\") ]] || fail 'java is not 21'
[[ $(timeout 60s "$bin/javac" -version) =~ ^javac\ 21([.+-]|$) ]] || fail 'javac is not 21'
[[ $(timeout 60s "$bin/javap" -version) =~ ^21([.+-]|$) ]] || fail 'javap is not 21'
mkdir "$work/empty"
compile() {
  local dest=$1 cp=$2 src=$3
  mkdir "$dest"
  printf 'COMMAND'; printf ' %q' "$bin/javac" --release 21 -encoding UTF-8 -Xlint:all -Werror -classpath "$cp" -sourcepath "$work/empty" -d "$dest" "$src"; printf '\n'
  timeout --kill-after=2s 60s "$bin/javac" --release 21 -encoding UTF-8 -Xlint:all -Werror -classpath "$cp" -sourcepath "$work/empty" -d "$dest" "$src" > "$work/compile.out" 2> "$work/compile.err" || { cat "$work/compile.out" "$work/compile.err" >&2; fail 'compilation'; }
  [[ ! -s "$work/compile.out" && ! -s "$work/compile.err" ]] || fail 'compile output'
  printf 'EXIT compile=0\n'
}
dump() {
  local file=$1 dest=$2
  [[ -f $file ]] || fail "missing class $file"
  printf 'COMMAND %q -v -c -p -s %q\n' "$bin/javap" "$file"
  timeout --kill-after=2s 60s "$bin/javap" -v -c -p -s "$file" > "$dest" 2> "$work/javap.err" || fail "javap $file"
  [[ ! -s "$work/javap.err" ]] || fail 'javap stderr'
}
# Match a unique declaration and descriptor inside the selected class body.
member() {
  awk -v name="$2" -v desc="$3" '
    /^\{$/ {body=1; next}
    /^\}$/ {body=0; active=0}
    body && /^  [^ ]/ {active=0; candidate=($0 ~ ("[ ]" name "\\(")); declaration=$0; next}
    body && candidate && /^    descriptor:/ {if($2==desc) {active=1; found++; print declaration}; candidate=0}
    active {print}
    END {if(found!=1) exit 1}
  ' "$1" > "$4" || fail "missing/ambiguous $2 $3 in $1"
}
for variant in v1 v2-compatible v2-incompatible; do
  compile "$work/$variant" "$work/empty" "src/$variant/api/Library.java"
  [[ $(find "$work/$variant" -type f -print) == "$work/$variant/api/Library.class" ]] || fail 'unexpected library output'
  dump "$work/$variant/api/Library.class" "$work/$variant.dump"
  grep -Eq '^public final class api\.Library$' "$work/$variant.dump" || fail 'library declaration'
  name=value
  if [[ $variant == v2-incompatible ]]; then
    name=replacement
    # No declaration named value at all (stronger than absence of value:()I).
    if grep -Eq '^  [^ ].* value\(' "$work/$variant.dump"; then fail 'incompatible library still declares value'; fi
  fi
  member "$work/$variant.dump" "$name" '()I' "$work/library.member"
  grep -Eq "^  public static int $name\(\);$" "$work/library.member" || fail 'library method declaration'
  printf 'OBSERVED %s api.Library.%s:()I\n' "$variant" "$name"
  cat "$work/library.member"
done
# Compile the client exactly once, with only v1 on the classpath and no library sourcepath.
compile "$work/client" "$work/v1" src/client/ClientProbe.java
client="$work/client/ClientProbe.class"
[[ $(find "$work/client" -type f -print) == "$client" ]] || fail 'unexpected client output (possible library fallback)'
dump "$client" "$work/client.dump"
member "$work/client.dump" callLibrary '()I' "$work/client.member"
grep -Eq '^[[:space:]]*[0-9]+:[[:space:]]+invokestatic[[:space:]]+#[0-9]+[[:space:]]+// Method api/Library\.value:\(\)I$' "$work/client.member" || fail 'client symbolic reference'
printf 'OBSERVED ClientProbe.callLibrary:()I\n'
cat "$work/client.member"
original=$(sha256sum "$client")
printf 'CLIENT SHA256 %s\n' "$original"
check_client() {
  [[ $(sha256sum "$client") == "$original" ]] || fail 'client changed'
  [[ $(find "$work/client" -type f -print) == "$client" ]] || fail 'unexpected client output'
  printf 'CLIENT SHA256 unchanged\n'
}
for variant in v1 v2-compatible v2-incompatible; do
  check_client
  cp="$work/client:$work/$variant"
  printf 'COMMAND %q -cp %q ClientProbe\n' "$bin/java" "$cp"
  status=0
  timeout --kill-after=2s 60s "$bin/java" -cp "$cp" ClientProbe > "$work/$variant.stdout" 2> "$work/$variant.stderr" || status=$?
  printf 'EXIT %s java=%s\n' "$variant" "$status"
  printf 'STDOUT %s (%s bytes)\n' "$variant" "$(wc -c < "$work/$variant.stdout")"
  cat "$work/$variant.stdout"
  printf 'STDERR %s (%s bytes)\n' "$variant" "$(wc -c < "$work/$variant.stderr")"
  cat "$work/$variant.stderr"
  if [[ $variant != v2-incompatible ]]; then
    [[ $status -eq 0 && ! -s "$work/$variant.stderr" ]] || fail 'positive runtime status/stderr'
    diff -u "$variant.expected.stdout" "$work/$variant.stdout"
  else
    # Exit 1 is the observed uncaught Java exception status, not timeout/setup/signal.
    [[ $status -eq 1 && ! -s "$work/$variant.stdout" ]] || fail 'negative runtime status/stdout'
    # Match type and missing target on the exception header, not a random stack line.
    IFS= read -r first < "$work/$variant.stderr" || fail 'missing exception header'
    [[ $first =~ ^Exception\ in\ thread\ \"main\"[[:space:]]+java\.lang\.NoSuchMethodError: ]] || fail 'not uncaught NoSuchMethodError'
    # Bind the entire missing-member message, with either balanced quotes or no quotes.
    missing=${first#*java.lang.NoSuchMethodError:}
    target='(int[[:blank:]]+api\.Library\.value\(\)|api[./]Library\.value:\(\)I)'
    target_pattern="^[[:blank:]]+($target|'$target')$"
    [[ $missing =~ $target_pattern ]] || fail 'wrong missing method or descriptor'
    grep -Eq '^[[:space:]]+at ClientProbe\.callLibrary\(ClientProbe\.java(:[0-9]+)?\)$' "$work/$variant.stderr" || fail 'missing client call frame'
    grep -Eq '^[[:space:]]+at ClientProbe\.main\(ClientProbe\.java(:[0-9]+)?\)$' "$work/$variant.stderr" || fail 'missing client main frame'
    if grep -Eq 'ClassNotFoundException|NoClassDefFoundError|Could not create the Java Virtual Machine|^Caused by:|^Suppressed:' "$work/$variant.stderr"; then fail 'unexpected runtime failure'; fi
    # No extra non-stack diagnostic is accepted after the expected header.
    awk 'NR>1 && $0 !~ /^[[:space:]]+at / {exit 1}' "$work/$variant.stderr" || fail 'unexpected stderr diagnostic'
  fi
  check_client
  printf 'PASS %s\n' "$variant"
done
printf 'PASS: JVM-LOADING R01 (2 positive JVM runs, 1 expected NoSuchMethodError; same client); N0/H0\n'
