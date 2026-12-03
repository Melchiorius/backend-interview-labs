#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
export LC_ALL=C
unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS JDK_JAVAC_OPTIONS _JAVA_OPTIONS CLASSPATH
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT

version=$(timeout --kill-after=2s 30s javac -version)
printf '%s\n' "$version"
[[ "$version" =~ ^javac\ 21([.+-]|$) ]]

compile() {
  local source=$1 out=$2
  timeout --kill-after=2s 30s javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics \
    -d "$out/classes" "$source" > "$out/stdout" 2> "$out/stderr"
}

positive() {
  local label=$1 source=$2 edit=$3 name out status=0
  name=$(basename -- "$source")
  out="$work/$label"
  mkdir -p "$out/classes"
  sed "$edit" "$source" > "$out/$name"
  compile "$out/$name" "$out" || status=$?
  if [[ "$status" != 0 || -s "$out/stdout" || -s "$out/stderr" || ! -f "$out/classes/${name%.java}.class" ]]; then
    printf 'FAIL: %s positive control exit=%s\n' "$label" "$status" >&2
    cat "$out/stdout" "$out/stderr" >&2
    return 1
  fi
  printf '%s positive control: exit=0, no diagnostics, class present\n' "$label"
}

negative() {
  local label=$1 source=$2 out="$work/$1" status=0 classes
  mkdir -p "$out/classes"
  cat > "$out/expected.stderr"
  compile "$source" "$out" || status=$?
  printf '%s exit=%s\n' "$label" "$status"
  cat "$out/stderr"
  classes=$(find "$out/classes" -name '*.class' -print)
  if [[ "$status" != 1 || -s "$out/stdout" || -n "$classes" ]]; then
    printf 'FAIL: %s expected compiler rejection without class output\n' "$label" >&2
    cat "$out/stdout" >&2
    return 1
  fi
  if ! diff -u "$out/expected.stderr" "$out/stderr"; then
    printf 'FAIL: %s unexpected diagnostics\n' "$label" >&2
    return 1
  fi
  printf '%s expected diagnostics match; no class files\n' "$label"
}

positive N01-local negative/BadVolatileLocal.java 's/volatile int n/int n/'
positive N02-final negative/BadFinalVolatile.java 's/final volatile int n/final int n/'
positive N02-volatile negative/BadFinalVolatile.java 's/final volatile int n/volatile int n/'

negative N01 negative/BadVolatileLocal.java <<'DIAGNOSTICS'
BadVolatileLocal.java:4:9: compiler.err.illegal.start.of.expr
BadVolatileLocal.java:6:1: compiler.err.expected4: class, interface, enum, record
2 errors
DIAGNOSTICS
negative N02 negative/BadFinalVolatile.java <<'DIAGNOSTICS'
BadFinalVolatile.java:3:24: compiler.err.illegal.combination.of.modifiers: final, volatile
1 error
DIAGNOSTICS
printf 'PASS: CON-VOLATILE N01-N02 expected compiler rejections; 3 valid controls\n'
