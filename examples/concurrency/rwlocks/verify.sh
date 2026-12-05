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
  -d "$work/classes" src/ReadWriteProbe.java > "$work/compile.out" 2> "$work/compile.err" || {
  cat "$work/compile.out" "$work/compile.err" >&2; exit 1;
}
if [[ -s "$work/compile.out" || -s "$work/compile.err" ]]; then
  cat "$work/compile.out" "$work/compile.err" >&2; exit 1
fi
[[ "$(wc -l < expected.stdout)" -eq 3 ]]
for run in 1 2 3; do
  timeout --kill-after=2s 90s java -cp "$work/classes" ReadWriteProbe \
    > "$work/actual.stdout" 2> "$work/actual.stderr" || {
    cat "$work/actual.stdout" "$work/actual.stderr" >&2; exit 1;
  }
  if [[ -s "$work/actual.stderr" ]]; then cat "$work/actual.stderr" >&2; exit 1; fi
  diff -u expected.stdout "$work/actual.stdout"
  printf 'R01-R03 replay %s: %s stdout lines match\n' "$run" "$(wc -l < "$work/actual.stdout" | tr -d ' ')"
done
# A08.18: finite oracle sensitivity, isolated temporary copies only.
# These are runtime mutation controls, not new compiler-negative N fixtures.
for mutant in early_unlock always_R no_R mislabel; do
  dir="$work/$mutant"
  mkdir -p "$dir/classes"
  case "$mutant" in
    early_unlock)
      diagnostic="try-with-resources releases own write hold and preserves protected exception identity"
      prefix=0 ;;
    always_R)
      diagnostic="valid optimistic path is not a real read acquisition"
      prefix=1 ;;
    no_R)
      diagnostic="fallback observes actual read hold and releases it"
      prefix=1 ;;
    mislabel)
      diagnostic="O-to-W fixture fully released"
      prefix=2 ;;
  esac
  awk -v kind="$mutant" '
    kind == "early_unlock" && $0 == "      throw sentinel;" {
      print "      exceptional.writeLock().unlock();"; changes++
    }
    kind == "always_R" && $0 == "    Snapshot finishOptimistic(long stamp, int copiedX, int copiedY) {" {
      print; print "      return readUnderLock();"; skip=1; changes++; next
    }
    skip { if ($0 == "    }") { print; skip=0 }; next }
    kind == "no_R" && ($0 == "      long readStamp = guard.readLock();" ||
                       $0 == "        guard.unlockRead(readStamp);") { changes++; next }
    kind == "mislabel" && $0 == "        \"O-to-W succeeds and actual W held\");" {
      print; print "      lease.replace(lease.stamp(), StampMode.OPTIMISTIC);"; changes++; next
    }
    { print }
    END { if (skip || changes != (kind == "no_R" ? 2 : 1)) exit 2 }
  ' src/ReadWriteProbe.java > "$dir/ReadWriteProbe.java"
  timeout --kill-after=2s 30s javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics \
    -d "$dir/classes" "$dir/ReadWriteProbe.java" > "$dir/compile.out" 2> "$dir/compile.err"
  test ! -s "$dir/compile.out"
  test ! -s "$dir/compile.err"
  head -n "$prefix" expected.stdout > "$dir/expected-prefix"
  for run in 1 2 3; do
    status=0
    timeout --kill-after=2s 10s java -cp "$dir/classes" ReadWriteProbe \
      > "$dir/actual.out" 2> "$dir/actual.err" || status=$?
    if [[ "$status" != 1 ]] || ! grep -Fxq "Exception in thread \"main\" java.lang.AssertionError: $diagnostic" "$dir/actual.err"; then
      cat "$dir/actual.out" "$dir/actual.err" >&2
      echo "Unexpected mutant outcome: $mutant exit=$status" >&2
      exit 1
    fi
    diff -u "$dir/expected-prefix" "$dir/actual.out"
  done
  printf 'R2 oracle mutant %s: rejected 3/3 (expected assertion, exit 1)\n' "$mutant"
done
printf 'PASS: CON-RWLOCK R01-R03 (3 independent JVM runs), N=0; single-thread scripted scenarios only\n'
