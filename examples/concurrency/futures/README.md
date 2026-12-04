# CON-FUTURE — Future и CompletableFuture

[Теория](../../../knowledge/03-concurrency/futures.md) · [Принятый G1](../../../docs/plans/CON-FUTURE.md) · [EXEC](../../../knowledge/03-concurrency/executors.md) · [JMM](../../../knowledge/03-concurrency/java-memory-model.md)

Из корня репозитория (JDK21, Linux/WSL, Bash, GNU timeout/coreutils, diff):

```bash
bash examples/concurrency/futures/verify.sh
```

[FutureProbe.java](src/FutureProbe.java), [expected.stdout](expected.stdout), [verify.sh](verify.sh): один runner R01–05, H01–06 silent, N0/newExercise0. LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS JDK_JAVAC_OPTIONS _JAVA_OPTIONS CLASSPATH; javac21 --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics, compiler stdout/stderr empty. Три свежие JVM, точный diff пяти строк, пустой stderr, exit0. Watchdog30s compile/120s JVM +2s kill; FAIL only, выбран как в EXEC из-за нескольких независимых subfixtures. Не JUnit.

| Группа | Проверка |
|---|---|
| R01 | Конечное тело FutureTask запускается непосредственно в управляющем потоке; повторный run, отмена до запуска и фактическая ошибка тела. Ручные CF: незавершённость, null, значение, ошибка, отмена; state/now/get/join, последовательные попытки завершения и фабрики. |
| R02 | Ручной граф: идентичность вложенного inner, незавершённый flat до inner.complete, combine=74, фактические вызовы thenAccept/thenRun. Отдельно direct executor и supplyAsync/thenApplyAsync/runAsync на принадлежащем стенду исполнителе с предварительно запущенным рабочим потоком; проверка участников и результатов. |
| R03 | Ручные графы: допустимое множество причин both, нормальный either, allOf ждёт B при ошибке либо отмене A, anyOf получает ошибку без отмены соседнего входа. Исходные значения, пустые/null аргументы, счётчики вызовов восстановления и наблюдения, предпочтение исходной ошибки, незавершённый fallback в exceptionallyCompose и нормальный null. |
| R04 | Отмена FutureTask через cancel(false) и продолжение тела после обычного разрешения; отдельный cancel(true) и реальный InterruptedException из await на неоткрываемой защёлке. Отмена CF, исключительный dependent и fallback 68, затем фактический результат тела 67 после разрешения. Отмена dependent не завершает root. |
| R05 | Тайм-аут get оставляет ручной root незавершённым; orTimeout и completeOnTimeout меняют тот же CF, отдельные проверки уже завершённых объектов. Реальный supplier остаётся активным при ошибке CF, затем после обычного разрешения выполняет побочный эффект и завершается. |

Ручное завершение графа не доказывает выполнения задачи. Вызов run в R01 выполняет конечное тело непосредственно в управляющем потоке, не в отдельном worker. Actual body ledger separately records entry, actor, value, failure, exit (volatile exited for pre-release check). Normal cancellation/timeout probes release permission only after state checks, body checks abort before side effect. No assertion of physical wait entry, exact latency, automatic cancellation of work, callback order or all-schedules guarantees. Timer fixtures use 20ms target with much larger shared outer budget; direct TE vs EE(TE) checked. JDK-owned timer not shut down. No default common-pool dependency.

Scope: 8s shared elapsed work and 3s separate cleanup each fixture. Owned raw threads and factory workers registered before start/return, no daemon; NEW distinct from TERMINATED. All manual/derived handles explicitly registered, actual executor adapter commands registered separately from CF; drained identities checked only against actual commands. Abort first, shutdownNow/interrupt workers, settle unresolved handles in reverse order, release only permission gates, bounded pool termination/actual joins. Non-business hold never opened. Body failures independently identity-deduplicated even if handle is cancelled. Finite callbacks check abort before normal business work; cancellation fallback not actual task result. No executor.close, unbounded waits, sleep, state polling or synthetic completion as cleanup. Known-completed join only after explicit check and without obtrude/external writers. Pending before/after get/checkpoint/join and late cleanup restoration; primary retained and independent secondary once. Watchdog FAIL only, not universal termination promise.

H01–06 проходят без вывода: H01 — флаг перед уже открытой контрольной точкой и готовым get; H02 — флаг перед получением готового результата и join завершённого потока; H03 — живой участник, реальный InterruptedException в нём, установленный флаг контроллера на входе в очистку и восстановление статуса; H04 — поздний флаг после последнего join; H05 — контрольное исключение тела supplier после отмены CF, сохранение независимой первичной ошибки и однократное добавление вторичной; H06 — живой участник на неоткрываемой защёлке, отдельный участник, который наблюдает abort при получении разрешения или при реальном InterruptedException после abort, без бизнес-действия. Отменяются незавершённые root/derived и никогда не запущенный FutureTask, подтверждается завершение потоков; фиктивного завершения бизнес-работы нет. Deliberate flags isolated in owned raw controller workers. H03/H06 are not forced interrupt-inside-join race tests.

FT01–57 full matrix in article/G1, I01–18. Reuse accepted EXEC/JMM, no new I, no old runner or legacy modifications. F03/BARRIER N1 remain deferred to whole-CON audit.
