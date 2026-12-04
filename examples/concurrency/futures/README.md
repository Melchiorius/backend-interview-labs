# CON-FUTURE — Future и CompletableFuture

[Теория](../../../knowledge/03-concurrency/futures.md) · [Принятый G1](../../../docs/plans/CON-FUTURE.md) · [EXEC](../../../knowledge/03-concurrency/executors.md) · [JMM](../../../knowledge/03-concurrency/java-memory-model.md)

Из корня репозитория (JDK21, Linux/WSL, Bash, GNU timeout/coreutils, diff):

```bash
bash examples/concurrency/futures/verify.sh
```

[FutureProbe.java](src/FutureProbe.java), [expected.stdout](expected.stdout), [verify.sh](verify.sh): один runner R01–05, H01–06 silent, N0/newExercise0. LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS JDK_JAVAC_OPTIONS _JAVA_OPTIONS CLASSPATH; javac21 --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics, compiler stdout/stderr empty. Три свежие JVM, точный diff пяти строк, пустой stderr, exit0. Watchdog30s compile/120s JVM +2s kill; FAIL only, выбран как в EXEC из-за нескольких независимых subfixtures. Не JUnit.

| Группа | Проверка |
|---|---|
| R01 | Direct finite FutureTask repeated run, prestart cancel, actual normal/failed body; manual CF incomplete/null/value/failed/cancelled, state/now/get/join, sequential winners и factories. |
| R02 | Manual nested identity/flat pending, combine74, accept/run callback counts, direct executor; actual supplyAsync/thenApplyAsync/runAsync on one prestarted owned executor, actual actors/results. |
| R03 | Manual both allowed cause set, normal either, all waits B (normal B and cancelled-input variant), any failure without sibling cancel, original values, empty/null boundaries; recovery/observation counts, source preference, compose pending, normal null. |
| R04 | Actual raw FutureTask cancel(false) then body continuation; cancel(true) and actual IE from never-opened hold; actual CF cancel(true) and dependent exceptional/recovery, body continued only after normal permission; dependent cancel does not settle root. |
| R05 | Timed get leaves manual root pending; orTimeout same-object failure, completeOnTimeout same-object fallback, early controls; actual held supplier outlives timeout and records actual side effect. |

Manual graph completion is not actual task execution. Direct run is finite in controller, no worker claimed. Actual body ledger separately records entry, actor, value, failure, exit (volatile exited for pre-release check). Normal cancellation/timeout probes release permission only after state checks, body checks abort before side effect. No assertion of physical wait entry, exact latency, automatic cancellation of work, callback order or all-schedules guarantees. Timer fixtures use 20ms target with much larger shared outer budget; direct TE vs EE(TE) checked. JDK-owned timer not shut down. No default common-pool dependency.

Scope: 8s shared elapsed work and 3s separate cleanup each fixture. Owned raw threads and factory workers registered before start/return, no daemon; NEW distinct from TERMINATED. All manual/derived handles explicitly registered, actual executor adapter commands registered separately from CF; drained identities checked only against actual commands. Abort first, shutdownNow/interrupt workers, settle unresolved handles in reverse order, release only permission gates, bounded pool termination/actual joins. Non-business hold never opened. Body failures independently identity-deduplicated even if handle is cancelled. Finite callbacks check abort before normal business work; cancellation fallback not actual task result. No executor.close, unbounded waits, sleep, state polling or synthetic completion as cleanup. Known-completed join only after explicit check and without obtrude/external writers. Pending before/after get/checkpoint/join and late cleanup restoration; primary retained and independent secondary once. Watchdog FAIL only, not universal termination promise.

Silent H: H01 pending open checkpoint/get; H02 actual completed get and terminated join pending; H03 live raw participant, real IE, pending at cleanup entry and restored status; H04 late flag after last join; H05 real sentinel thrown by actual supplier after cancelled CF and distinct controller primary; H06 live raw participant with never-opened hold, separate actual permission participant observing abort (or real IE after abort) without business action, never-started raw FutureTask, pending manual root/derived settlement, no fake business completion. Deliberate flags isolated in owned raw controller workers. H03/H06 are not forced interrupt-inside-join race tests.

FT01–57 full matrix in article/G1, I01–18. Reuse accepted EXEC/JMM, no new I, no old runner or legacy modifications. F03/BARRIER N1 remain deferred to whole-CON audit.
