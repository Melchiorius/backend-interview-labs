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
mkdir -p "$work/classes"
timeout --kill-after=2s 30s javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics \
  -d "$work/classes" src/BarrierProbe.java > "$work/compile.out" 2> "$work/compile.err" || {
  cat "$work/compile.out" "$work/compile.err" >&2; exit 1;
}
if [[ -s "$work/compile.out" || -s "$work/compile.err" ]]; then
  cat "$work/compile.out" "$work/compile.err" >&2; exit 1
fi
[[ "$(wc -l < expected.stdout)" -eq 6 ]]
for run in 1 2 3; do
  timeout --kill-after=2s 90s java -cp "$work/classes" BarrierProbe \
    > "$work/actual.stdout" 2> "$work/actual.stderr" || {
    cat "$work/actual.stdout" "$work/actual.stderr" >&2; exit 1;
  }
  if [[ -s "$work/actual.stderr" ]]; then cat "$work/actual.stderr" >&2; exit 1; fi
  diff -u expected.stdout "$work/actual.stdout"
  printf 'R01-R06 replay %s: %s stdout lines match\n' "$run" "$(wc -l < "$work/actual.stdout" | tr -d ' ')"
done
printf 'PASS: CON-BARRIER R01-R06 (3 replays), failure/interrupt/forceTermination cleanup controls; N-count=0\n'
