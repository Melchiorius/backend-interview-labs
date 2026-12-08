#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
export LC_ALL=C
unset CLASSPATH JDK_JAVAC_OPTIONS JDK_JAVA_OPTIONS JAVA_TOOL_OPTIONS _JAVA_OPTIONS
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
fail() { printf 'FAIL: %s\n' "$*" >&2; exit 1; }
for tool in java javac; do
  path=$(readlink -f "$(command -v "$tool")")
  printf '%s: %s\n' "$tool" "$path"
  [[ ${path%/*} == "${bin:-${path%/*}}" ]] || fail 'mixed JDK tools'
  bin=${path%/*}
done
java_version=$(timeout --kill-after=2s 60s "$bin/java" -version 2>&1) || fail 'java version'
javac_version=$(timeout --kill-after=2s 60s "$bin/javac" -version 2>&1) || fail 'javac version'
printf 'COMMAND %q -version\n%s\n' "$bin/java" "$java_version"
printf 'COMMAND %q -version\n%s\n' "$bin/javac" "$javac_version"
[[ $java_version =~ version\ \"21([.+-]|\") ]] || fail 'java is not 21'
[[ $javac_version =~ ^javac\ 21([.+-]|$) ]] || fail 'javac is not 21'
mkdir "$work/classes" "$work/empty"
printf 'COMMAND'; printf ' %q' "$bin/javac" --release 21 -encoding UTF-8 -Xlint:all -Werror -classpath "$work/empty" -sourcepath "$work/empty" -d "$work/classes" src/ReferenceProbe.java; printf '\n'
status=0
timeout --kill-after=2s 60s "$bin/javac" --release 21 -encoding UTF-8 -Xlint:all -Werror -classpath "$work/empty" -sourcepath "$work/empty" -d "$work/classes" src/ReferenceProbe.java > "$work/compile.out" 2> "$work/compile.err" || status=$?
printf 'EXIT compile=%s\n' "$status"
cat "$work/compile.out" "$work/compile.err"
[[ $status -eq 0 && ! -s "$work/compile.out" && ! -s "$work/compile.err" ]] || fail 'compilation status/output'
printf 'COMMAND %q -cp %q ReferenceProbe\n' "$bin/java" "$work/classes"
status=0
timeout --kill-after=2s 60s "$bin/java" -cp "$work/classes" ReferenceProbe > "$work/stdout" 2> "$work/stderr" || status=$?
printf 'EXIT java=%s\n' "$status"
printf 'STDOUT (%s bytes)\n' "$(wc -c < "$work/stdout")"
cat "$work/stdout"
printf 'STDERR (%s bytes)\n' "$(wc -c < "$work/stderr")"
cat "$work/stderr"
[[ $status -eq 0 && ! -s "$work/stderr" ]] || fail 'runtime status/stderr'
diff -u expected.stdout "$work/stdout" || fail 'stdout mismatch'
printf 'PASS: JVM-MEMORY R01 C01-C03, stdout matched; one compile, one JVM; N0/H0\n'
