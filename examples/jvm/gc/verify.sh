#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
fixture="$PWD/expected.stdout"
export LC_ALL=C
unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS CLASSPATH
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
fail() { printf 'FAIL: %s\n' "$*" >&2; exit 1; }
java=$(readlink -f "$(command -v java)")
os=$(uname -s)
arch=$(uname -m)
printf 'ENV os=%s arch=%s java=%s\n' "$os" "$arch" "$java" >&2
[[ $os == Linux && $arch == x86_64 ]] || fail 'requires Linux x86-64'
cd -- "$work"
printf 'DIAGNOSTIC COMMAND %q -XshowSettings:properties -version\n' "$java" >&2
status=0
timeout --kill-after=2s 60s "$java" -XshowSettings:properties -version > diagnostic.out 2> diagnostic.err || status=$?
printf 'DIAGNOSTIC EXIT=%s\n' "$status" >&2
cat diagnostic.out diagnostic.err >&2
[[ $status -eq 0 ]] || fail 'version diagnostic failed'
grep -Eq '^[[:blank:]]*java\.specification\.version = 21$' diagnostic.err || fail 'requires JDK 21'
grep -Eq '^[[:blank:]]*java\.vendor = Eclipse Adoptium$' diagnostic.err || fail 'requires Temurin vendor Eclipse Adoptium'
grep -Eq '^OpenJDK Runtime Environment Temurin-21([.+-]|[[:blank:]])' diagnostic.err || fail 'requires Temurin 21 build'
grep -Eq '^[[:blank:]]*java\.vm\.name = OpenJDK 64-Bit Server VM$' diagnostic.err || fail 'requires HotSpot 64-bit Server VM'
grep -Eq '^[[:blank:]]*os\.name = Linux$' diagnostic.err || fail 'requires Linux VM'
grep -Eq '^[[:blank:]]*os\.arch = amd64$' diagnostic.err || fail 'requires amd64 VM'

# A complete, unique selection line is required. Any other Using line fails closed.
selected_marker() {
  local log=$1 expected=$2
  [[ -s $log ]] || return 1
  awk -v expected="$expected" '
    /^[[:blank:]]*Using([[:space:]]|$)/ { count++; if ($0 == expected) { match_count++; marker=$0 } }
    END { if (count != 1 || match_count != 1) exit 1; print marker }
  ' "$log"
}
startup() {
  local label=$1 flag=$2 log=$3 marker status=0
  [[ ! -e $log && ! -L $log ]] || fail "stale log: $log"
  printf 'COMMAND'; printf ' %q' "$java" -Xms32m -Xmx64m "$flag" "-Xlog:gc=info:file=$log:none" -version; printf '\n'
  timeout --kill-after=2s 60s "$java" -Xms32m -Xmx64m "$flag" "-Xlog:gc=info:file=$log:none" -version > "$label.out" 2> "$label.err" || status=$?
  printf 'EXIT %s=%s\n' "$label" "$status"
  printf 'STDOUT %s (%s bytes)\n' "$label" "$(wc -c < "$label.out")"
  cat "$label.out"
  printf 'STDERR %s (%s bytes)\n' "$label" "$(wc -c < "$label.err")"
  cat "$label.err"
  [[ $status -eq 0 ]] || fail "$label startup status=$status"
  [[ -s $log ]] || fail "$label missing/empty GC log"
  printf 'RAW LOG %s\n' "$log"
  cat "$log"
  marker=$(selected_marker "$log" "Using $label") || fail "$label missing, contradictory or ambiguous collector selection"
  printf 'VERIFIED MARKER %s: %s\n' "$label" "$marker"
  printf 'R01-%s=%s\n' "$label" "$marker" >> normalized.stdout
}
# Verbose evidence goes to stderr; stdout is the verified, normalized fixture only.
startup Serial -XX:+UseSerialGC serial.log >&2
startup G1 -XX:+UseG1GC g1.log >&2
diff -u "$fixture" normalized.stdout >&2 || fail 'stdout mismatch'
printf 'PASS: JVM-GC R01; two measured startup commands; one separate version diagnostic; fixture matched; N0/H0\n' >&2
cat normalized.stdout
