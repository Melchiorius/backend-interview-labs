#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
source_file="$PWD/src/JitModeProbe.java"
fixture="$PWD/expected.stdout"
export LC_ALL=C
unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS CLASSPATH JDK_JAVAC_OPTIONS
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
fail() { printf 'FAIL: %s\n' "$*" >&2; exit 1; }
java=$(readlink -f "$(command -v java)")
javac=$(readlink -f "$(command -v javac)")
printf 'ENV os=%s arch=%s java=%s javac=%s\n' "$(uname -s)" "$(uname -m)" "$java" "$javac" >&2
[[ $(uname -s) == Linux && $(uname -m) == x86_64 ]] || fail 'requires Linux x86-64'
[[ ${java%/*} == "${javac%/*}" ]] || fail 'mixed JDK tools'
java_home=${java%/bin/java}
[[ $java_home != "$java" ]] || fail 'unexpected java path'
cd -- "$work"
mkdir classes empty
javac_version=$(timeout --kill-after=2s 60s "$javac" -version 2>&1) || fail 'javac version'
printf 'JAVAC VERSION %s\n' "$javac_version" >&2
[[ $javac_version =~ ^javac\ (21(\.[0-9]+)*)$ ]] || fail 'requires JDK 21 compiler'
version=${BASH_REMATCH[1]}

# Count every record for the exact key, including malformed records. Do not
# accept a second record even if it repeats the first value.
property() {
  local file=$1 key=$2
  awk -v key="$key" '
    { line=$0; sub(/^[[:blank:]]*/, "", line)
      split(line, fields, /[[:blank:]=]/)
      if (fields[1] == key) {
        count++
        if (index(line, key " = ") == 1) {
          value=substr(line, length(key)+4); valid++
        }
      }
    }
    END { if (count != 1 || valid != 1 || value == "") exit 1; print value }
  ' "$file"
}
require_property() {
  local actual
  actual=$(property "$1" "$2") || fail "missing, malformed or duplicate $2"
  [[ $actual == "$3" ]] || fail "unexpected $2: $actual"
}
class_manifest() {
  (cd classes && find . -type f -print0 | sort -z | xargs -0 -r sha256sum)
}

{
printf 'COMMAND'; printf ' %q' "$javac" --release 21 -encoding UTF-8 -Xlint:all -Werror -classpath "$work/empty" -sourcepath "$work/empty" -d "$work/classes" "$source_file"; printf '\n'
status=0
timeout --kill-after=2s 60s "$javac" --release 21 -encoding UTF-8 -Xlint:all -Werror -classpath "$work/empty" -sourcepath "$work/empty" -d "$work/classes" "$source_file" > compile.out 2> compile.err || status=$?
printf 'EXIT compile=%s\n' "$status"
cat compile.out compile.err
[[ $status -eq 0 && ! -s compile.out && ! -s compile.err ]] || fail 'compilation status/output'
class_manifest > classes.before
[[ -s classes.before && -f classes/JitModeProbe.class ]] || fail 'missing classes'
printf 'CLASS MANIFEST\n'; cat classes.before
} >&2

run_mode() {
  local label=$1 flag=$2 expected_mode=$3 status=0 mode runtime build vendor_build
  printf 'COMMAND'; printf ' %q' "$java" "$flag" -XshowSettings:properties -cp "$work/classes" JitModeProbe; printf '\n'
  timeout --kill-after=2s 60s "$java" "$flag" -XshowSettings:properties -cp "$work/classes" JitModeProbe > "$label.out" 2> "$label.err" || status=$?
  printf 'EXIT %s=%s\n' "$label" "$status"
  printf 'STDOUT %s (%s bytes)\n' "$label" "$(wc -c < "$label.out")"; cat "$label.out"
  printf 'STDERR %s (%s bytes)\n' "$label" "$(wc -c < "$label.err")"; cat "$label.err"
  [[ $status -eq 0 ]] || fail "$label runtime status=$status"
  require_property "$label.err" java.specification.version 21
  require_property "$label.err" java.version "$version"
  require_property "$label.err" java.vendor 'Eclipse Adoptium'
  require_property "$label.err" java.vm.vendor 'Eclipse Adoptium'
  require_property "$label.err" java.vm.name 'OpenJDK 64-Bit Server VM'
  require_property "$label.err" java.home "$java_home"
  require_property "$label.err" os.name Linux
  require_property "$label.err" os.arch amd64
  runtime=$(property "$label.err" java.runtime.version) || fail 'runtime version record'
  [[ $runtime == "$version"+* ]] || fail 'runtime/compiler version mismatch'
  build=${runtime#"$version"+}
  [[ $build =~ ^[0-9]+(-LTS)?$ ]] || fail "unsupported runtime build: $runtime"
  require_property "$label.err" java.vm.version "$runtime"
  vendor_build="Temurin-${runtime%-LTS}"
  require_property "$label.err" java.vendor.version "$vendor_build"
  mode=$(property "$label.err" java.vm.info) || fail 'mode property record'
  [[ $mode == "$expected_mode" || $mode == "$expected_mode, sharing" ]] || fail "unexpected mode: $mode"
  printf '%s\n' "$runtime" > "$label.build"
  diff -u "$fixture" "$label.out" || fail "$label stdout mismatch"
  class_manifest > classes.after
  diff -u classes.before classes.after || fail "$label class files changed"
  printf 'VERIFIED %s: %s; build=%s; fixture and class manifest matched\n' "$label" "$mode" "$runtime"
  { printf 'R01-%s=%s\n' "$label" "$mode"; sed "s/^/$label /" "$label.out"; } >> normalized.stdout
}
# Verbose evidence on stderr; normalized records only after both runs pass.
run_mode Xint -Xint 'interpreted mode' >&2
run_mode Xmixed -Xmixed 'mixed mode' >&2
diff -u Xint.build Xmixed.build >&2 || fail 'runtime build changed'
printf 'PASS: JVM-JIT R01; one compile, two verified modes, same class manifest and fixture; N0/H0\n' >&2
cat normalized.stdout
