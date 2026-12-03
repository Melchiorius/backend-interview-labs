#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
export LC_ALL=C
unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
mkdir -p "$work/positive" "$work/negative"
javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics \
  -d "$work/positive" src/MonitorProbe.java > "$work/compile.out" 2> "$work/compile.err" || {
  cat "$work/compile.out" "$work/compile.err" >&2; exit 1;
}
if [[ -s "$work/compile.out" || -s "$work/compile.err" ]]; then
  cat "$work/compile.out" "$work/compile.err" >&2; exit 1
fi
for run in 1 2 3; do
  timeout --kill-after=2s 90s java -cp "$work/positive" MonitorProbe \
    > "$work/actual.stdout" 2> "$work/actual.stderr" || {
    cat "$work/actual.stdout" "$work/actual.stderr" >&2; exit 1;
  }
  if [[ -s "$work/actual.stderr" ]]; then cat "$work/actual.stderr" >&2; exit 1; fi
  diff -u expected.stdout "$work/actual.stdout"
  printf 'R01-R04 replay %s: %s stdout lines match\n' "$run" "$(wc -l < "$work/actual.stdout" | tr -d ' ')"
done
status=0
javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics -d "$work/negative" \
  negative/PrimitiveMonitor.java > "$work/negative.out" 2> "$work/negative.err" || status=$?
cat "$work/negative.err"
printf 'N01 exit=%s\n' "$status"
[[ "$status" == 1 ]]
test ! -s "$work/negative.out"
grep -Eq '^PrimitiveMonitor\.java:[0-9]+:[0-9]+: compiler\.err\.type\.found\.req: int, \(compiler\.misc\.type\.req\.ref\)$' "$work/negative.err"
test "$(wc -l < "$work/negative.err")" -eq 2
grep -Fxq '1 error' "$work/negative.err"
test -z "$(find "$work/negative" -name '*.class' -print)"
printf 'PASS: CON-MONITOR R01-R04 (3 replays), failure/interrupt controls, N01 expected compiler rejection\n'
