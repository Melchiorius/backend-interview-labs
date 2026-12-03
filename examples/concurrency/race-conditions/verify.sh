#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
export LC_ALL=C
unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics \
  -d "$work" src/RaceConditionsProbe.java > "$work/compile.out" 2> "$work/compile.err" || {
  cat "$work/compile.out" "$work/compile.err" >&2; exit 1;
}
if [[ -s "$work/compile.out" || -s "$work/compile.err" ]]; then
  cat "$work/compile.out" "$work/compile.err" >&2; exit 1
fi
for run in 1 2 3; do
  timeout --kill-after=2s 90s java -cp "$work" RaceConditionsProbe \
    > "$work/actual.stdout" 2> "$work/actual.stderr" || {
    cat "$work/actual.stdout" "$work/actual.stderr" >&2; exit 1;
  }
  if [[ -s "$work/actual.stderr" ]]; then cat "$work/actual.stderr" >&2; exit 1; fi
  diff -u expected.stdout "$work/actual.stdout"
  printf 'R01-R04 replay %s: %s stdout lines match\n' "$run" "$(wc -l < "$work/actual.stdout" | tr -d ' ')"
done
printf 'PASS: CON-RACE R01-R04 (3 replays, failure/interruption controls); N-count=0\n'
