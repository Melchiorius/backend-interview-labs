#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
source_file="$PWD/src/DiagnosticProbe.java"
fixture="$PWD/expected.stdout"
export LC_ALL=C
unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS CLASSPATH JDK_JAVAC_OPTIONS
umask 077
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
fail() { printf 'FAIL: %s\n' "$*" >&2; exit 1; }
java=$(readlink -f "$(command -v java)")
javac=$(readlink -f "$(command -v javac)")
jfr=$(readlink -f "$(command -v jfr)")
[[ -x $java && -x $javac && -x $jfr ]] || fail 'missing JDK tool'
printf 'ENV os=%s arch=%s java=%s javac=%s jfr=%s\n' "$(uname -s)" "$(uname -m)" "$java" "$javac" "$jfr" >&2
[[ $(uname -s) == Linux && $(uname -m) == x86_64 ]] || fail 'requires Linux x86-64'
[[ ${java%/*} == "${javac%/*}" && ${java%/*} == "${jfr%/*}" ]] || fail 'mixed JDK tools'
java_home=${java%/bin/java}
[[ $java_home != "$java" ]] || fail 'unexpected java path'
cd -- "$work"
mkdir classes empty tmp repository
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

# Narrow text grammar for this instant custom event in JDK 21 jfr print.
# Time and thread fields are structural only; their contents are not oracles.
parse_cli() {
  awk '
    function reject() { bad=1; exit 1 }
    /^org[.]example[.]DiagProbe [{]$/ {
      if (inside) reject()
      inside=1; nvalue=0; ntime=0; nthread=0; value=""; next
    }
    /^}$/ {
      if (!inside || nvalue!=1 || ntime!=1 || nthread!=1) reject()
      if (value=="67") { a++; lo=value } else if (value=="68") { b++; hi=value } else reject()
      count++; inside=0; next
    }
    /^[[:blank:]]*$/ { if (inside) reject(); next }
    /^  value = (67|68)$/ {
      if (!inside || ++nvalue!=1) reject()
      value=$3; next
    }
    /^  startTime = .+$/ { if (!inside || ++ntime!=1) reject(); next }
    /^  eventThread = .+$/ { if (!inside || ++nthread!=1) reject(); next }
    { reject() }
    END {
      if (bad || inside || count!=2 || a!=1 || b!=1) exit 1
      printf "R01-CLI=%s,%s\n", lo, hi
    }
  ' "$1"
}

run javac-version "$javac" -version >&2
version_line=$(cat javac-version.out javac-version.err)
[[ $version_line =~ ^javac\ (21(\.[0-9]+)*)$ ]] || fail 'requires JDK 21 compiler'
version=${BASH_REMATCH[1]}
run jfr-version "$jfr" "-J-Djava.io.tmpdir=$TMPDIR" version >&2
[[ $(cat jfr-version.out) == "$version" && ! -s jfr-version.err ]] || fail 'jfr/compiler version mismatch'
run compile "$javac" --release 21 -encoding UTF-8 -Xlint:all -Werror -classpath "$work/empty" -sourcepath "$work/empty" -d "$work/classes" "$source_file" >&2
[[ ! -s compile.out && ! -s compile.err && -f classes/DiagnosticProbe.class ]] || fail 'unexpected compilation output/classes'
run api "$java" "-Djava.io.tmpdir=$TMPDIR" "-XX:FlightRecorderOptions=repository=$work/repository" -XshowSettings:properties -cp "$work/classes" DiagnosticProbe >&2
require_property api.err java.specification.version 21
require_property api.err java.version "$version"
require_property api.err java.vendor 'Eclipse Adoptium'
require_property api.err java.vm.vendor 'Eclipse Adoptium'
require_property api.err java.vm.name 'OpenJDK 64-Bit Server VM'
require_property api.err java.home "$java_home"
require_property api.err java.io.tmpdir "$TMPDIR"
require_property api.err os.name Linux
require_property api.err os.arch amd64
runtime=$(property api.err java.runtime.version) || fail 'runtime version record'
[[ $runtime == "$version"+* ]] || fail 'runtime/compiler version mismatch'
build=${runtime#"$version"+}
[[ $build =~ ^[0-9]+(-LTS)?$ ]] || fail "unsupported runtime build: $runtime"
require_property api.err java.vm.version "$runtime"
require_property api.err java.vendor.version "Temurin-${runtime%-LTS}"
[[ $(grep -Fxc 'JFR available=true' api.err) == 1 ]] || fail 'JFR capability record'
[[ -f probe.jfr && ! -L probe.jfr && -s probe.jfr ]] || fail 'missing or empty owned recording'
sha256sum probe.jfr > file.before
{ printf 'RECORDING SHA-256 '; cat file.before; } >&2
run cli "$jfr" "-J-Djava.io.tmpdir=$TMPDIR" print --events org.example.DiagProbe probe.jfr >&2
[[ ! -s cli.err ]] || fail 'unexpected jfr stderr'
sha256sum probe.jfr > file.after
diff -u file.before file.after >&2 || fail 'recording changed'
parse_cli cli.out > cli.normalized || fail 'unexpected CLI event blocks/values'
cat api.out cli.normalized > normalized.stdout
diff -u "$fixture" normalized.stdout >&2 || fail 'API/CLI fixture mismatch'
printf 'VERIFIED API/CLI count=2 each; recording hash unchanged; fixture matched; build=%s\n' "$runtime" >&2
# Remove the owned artifact and repository before publishing any success record.
normalized=$(cat normalized.stdout)
cd -- /
rm -rf -- "$work"
[[ ! -e $work ]] || fail 'cleanup failed'
trap - EXIT
printf 'CLEANUP removed private directory\n' >&2
printf 'PASS: JVM-DIAG R01; own JFR API/CLI roundtrip; N0/H0\n' >&2
printf '%s\n' "$normalized"
