#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
source_file="$PWD/src/HttpSemanticsProbe.java"
fixture="$PWD/expected.stdout"
export LC_ALL=C
unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS CLASSPATH JDK_JAVAC_OPTIONS
umask 077
work=$(mktemp -d /tmp/io-http.XXXXXXXXXX)
trap 'rm -rf -- "$work"' EXIT
fail() { printf 'FAIL: %s\n' "$*" >&2; exit 1; }
java=$(readlink -f "$(command -v java)")
javac=$(readlink -f "$(command -v javac)")
[[ -x $java && -x $javac ]] || fail 'missing JDK tool'
printf 'ENV os=%s arch=%s java=%s javac=%s\n' "$(uname -s)" "$(uname -m)" "$java" "$javac" >&2
[[ $(uname -s) == Linux && $(uname -m) == x86_64 ]] || fail 'requires Linux x86-64'
[[ ${java%/*} == "${javac%/*}" ]] || fail 'mixed JDK tools'
java_home=${java%/bin/java}
[[ $java_home != "$java" ]] || fail 'unexpected java path'
cd -- "$work"
mkdir classes empty tmp
export TMPDIR="$work/tmp"

run() {
  local label=$1 status=0
  shift
  printf 'COMMAND'; printf ' %q' "$@"; printf '\n'
  timeout --kill-after=2s 60s "$@" > "$label.out" 2> "$label.err" || status=$?
  printf 'EXIT %s=%s\n' "$label" "$status"
  printf 'STDOUT %s (%s bytes)\n' "$label" "$(wc -c < "$label.out")"; cat "$label.out"
  printf 'STDERR %s (%s bytes)\n' "$label" "$(wc -c < "$label.err")"; cat "$label.err"
  [[ $status -eq 0 ]] || fail "$label exit=$status"
}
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

run javac-version "$javac" -version >&2
version_line=$(cat javac-version.out javac-version.err)
[[ $version_line =~ ^javac\ (21(\.[0-9]+)*)$ ]] || fail 'requires JDK 21 compiler'
version=${BASH_REMATCH[1]}
# Separate version-only diagnostic keeps application stderr a strict empty oracle.
run java-version "$java" -XshowSettings:properties -version >&2
[[ ! -s java-version.out ]] || fail 'unexpected version stdout'
require_property java-version.err java.specification.version 21
require_property java-version.err java.version "$version"
require_property java-version.err java.vendor 'Eclipse Adoptium'
require_property java-version.err java.vm.vendor 'Eclipse Adoptium'
require_property java-version.err java.vm.name 'OpenJDK 64-Bit Server VM'
require_property java-version.err java.home "$java_home"
require_property java-version.err os.name Linux
require_property java-version.err os.arch amd64
runtime=$(property java-version.err java.runtime.version) || fail 'runtime version record'
[[ $runtime == "$version"+* ]] || fail 'runtime/compiler version mismatch'
build=${runtime#"$version"+}
[[ $build =~ ^[0-9]+(-LTS)?$ ]] || fail "unsupported runtime build: $runtime"
require_property java-version.err java.vm.version "$runtime"
require_property java-version.err java.vendor.version "Temurin-${runtime%-LTS}"
printf 'VERIFIED environment build=%s\n' "$runtime" >&2
run modules "$java" --list-modules >&2
[[ ! -s modules.err ]] || fail 'module diagnostic stderr'
awk -F@ -v version="$version" '$1=="jdk.httpserver" {s++; if ($2==version && NF==2) sv++} $1=="java.net.http" {c++; if ($2==version && NF==2) cv++} END {exit !(s==1 && sv==1 && c==1 && cv==1)}' modules.out || fail 'required JDK modules missing or wrong version'
printf 'VERIFIED modules jdk.httpserver,java.net.http\n' >&2
run compile "$javac" --release 21 --add-modules jdk.httpserver,java.net.http -encoding UTF-8 -Xlint:all -Werror -classpath "$work/empty" -sourcepath "$work/empty" -d "$work/classes" "$source_file" >&2
[[ ! -s compile.out && ! -s compile.err && -f classes/HttpSemanticsProbe.class ]] || fail 'unexpected compilation output/classes'
run probe "$java" --add-modules jdk.httpserver,java.net.http -cp "$work/classes" HttpSemanticsProbe >&2
[[ ! -s probe.err ]] || fail 'unexpected application stderr'
diff -u "$fixture" probe.out >&2 || fail 'stdout fixture mismatch'
printf 'VERIFIED four-case fixture, HTTP loopback and owner termination, empty stderr\n' >&2
# Preserve exact validated bytes (including final LF) for publication after cleanup.
normalized=$(cat probe.out)
cd -- /
rm -rf -- "$work"
[[ ! -e $work ]] || fail 'cleanup failed'
trap - EXIT
printf 'CLEANUP removed private directory\n' >&2
printf 'PASS: IO-HTTP R01 C01-C04; one compile, one probe JVM; N0/H0\n' >&2
printf '%s\n' "$normalized"
