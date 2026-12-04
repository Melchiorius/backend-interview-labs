# CON-QUEUE — BlockingQueue и producer–consumer

[Теория](../../../knowledge/03-concurrency/blocking-queues.md) · [Принятый G1](../../../docs/plans/CON-QUEUE.md) · [JMM](../../../knowledge/03-concurrency/java-memory-model.md) · [Legacy lab](../../../labs/concurrency/README.md)

Из корня репозитория (JDK21, Linux/WSL, Bash, GNU timeout/coreutils, diff):

```bash
bash examples/concurrency/blocking-queues/verify.sh
```

[BlockingQueueProbe.java](src/BlockingQueueProbe.java) — R01–04, H01–06 silent, N0/newExercise0. [expected.stdout](expected.stdout) — четыре строки на JVM. [verify.sh](verify.sh): javac21, LC_ALL=C, unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS JDK_JAVAC_OPTIONS _JAVA_OPTIONS CLASSPATH; строгая компиляция --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics, пустые compiler stdout/stderr. Три независимые JVM, exit0, пустой stderr, точный diff. Watchdog 30s compile / 90s JVM +2s kill; timeout FAIL. Не JUnit.

| Группа | Проверка |
|---|---|
| R01 | LBQ bound2/default MAX_VALUE, ABQ inspect/drain max2/remove, PBQ distinct priorities/growth, LTQ no-peer tryTransfer immediate/timed0 false no enqueue, offer/poll; isolated validation. |
| R02 | ABQ cap1 full timed false/unchanged67, empty timed null, no enabling actor, positive min(work remaining,20ms); available zero/negative operations. |
| R03 | Explicit fair SQ, no-peer and zero view, two started distinct workers, permission before transfer, timed successful offer/poll67, confirmed termination. No fairness observation. |
| R04 | ABQ cap2, 2×3 unique ordinary data fields, 2 consumers, all four started before permission and data writes. Actual success ledgers, all6 processed before two typed STOP, joins and empty; separate actual receipt followed by sentinel before processing/ack and abandoned producer remainder. |

R04 normal: data fields written by corresponding producer before successful offer; read inside consumer immediately after receipt, before reporting, shared per-ID processing ledger or next operation. Ordinary separate fields, not volatile. Per-ID CAS on a distinct cell AFTER read prevents duplicate processed ack; local ledgers combined only after joins. Outbound processed latch counted down only after successful read and processing, never finally. Both producers joined normally and all6 acknowledgements before any STOP insertions. Intent and start permission precede writes; no post-write inbound gate for reader. No claim excluding all incidental queue/latch/ledger HB; same-item API HB is normative justification. STOP reception not proof of processing; accepted/received/processed exact ID sets, not merged completion order. Abnormal: first actual ID0/value67 accepted/received, sentinel before ack, remaining producer work never permitted, abort opens permission only with recheck; no new data/pill/ack, no rollback. Unknown operation outcome on arbitrary failure is not counted as success. DelayQueue remains analytical.

Scope adapted from [PARK](../lock-support/README.md): 8s shared elapsed work/3s separate cleanup per fixture; positive remaining, actual started registration/remove on start failure, bounded join(Duration), terminal confirmation; non-daemon. Abort before permission release/interrupt, no fake data/STOP/ack. Independent failure slots after termination; primary identity and genuine suppressed once, pending checks before/after waits and completed joins, cleanup collects/restores interrupt and late flag. Six silent H controls: preinterrupted checkpoint, completed join, live false-guard cancellation during interrupted cleanup, late flag, independent primary/secondary, abort before permission plus separate false-guard IE without enabling actor. Intent not physical wait entry. Controlled false-guard probe may see preinterrupt at call. No sleep/poll Thread.State, unbounded controller join or executor close. No universal termination, actual blocking, exact latency, fairness, all-schedules/JMM or benchmark claim.

Legacy separate ten named tests and own harness: [test](../../../labs/concurrency/src/test/java/labs/concurrency/BoundedBlockingQueueTest.java), [class](../../../labs/concurrency/src/main/java/labs/concurrency/BoundedBlockingQueue.java), [filtered command](../../../labs/concurrency/README.md). Class unchanged; T01–04/H01–06 legacy evidence cannot be inferred from this runner. Full BQ01–52 trace in article/G1; I01–18/E01–08/F01–05 retained. Historical F02/F03 static analysis, not reproduced hang.
