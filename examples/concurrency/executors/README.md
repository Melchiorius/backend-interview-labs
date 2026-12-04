# CON-EXEC — ExecutorService и ThreadPoolExecutor

[Теория](../../../knowledge/03-concurrency/executors.md) · [Принятый G1](../../../docs/plans/CON-EXEC.md) · [JMM](../../../knowledge/03-concurrency/java-memory-model.md) · [Лаборатория](../../../labs/concurrency/README.md)

Из корня репозитория (JDK21, Linux/WSL, Bash, GNU timeout/coreutils, diff):

```bash
bash examples/concurrency/executors/verify.sh
```

[ExecutorProbe.java](src/ExecutorProbe.java) — R01–05, H01–06 silent, N0/newExercise0. [expected.stdout](expected.stdout) — пять строк на JVM. [verify.sh](verify.sh) проверяет javac21, LC_ALL=C, исключает JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS JDK_JAVAC_OPTIONS _JAVA_OPTIONS CLASSPATH; строгая компиляция --release21 UTF-8 -Xlint:all -Werror -XDrawDiagnostics, пустые compiler stdout/stderr. Три независимые JVM, exit0, stderr empty, exact diff. 30s compile/120s JVM +2s kill watchdog FAIL only: больше независимых subfixtures и H, общий внешний предел не обещает завершение всех возможных schedules. Не JUnit.

| Группа | Проверка |
|---|---|
| R01 | Invalid core/max, finite core0; core1/max2/ABQ1 Abort, held A/C, actual queued B identity, rejected D; real A/B/C results and body entries. |
| R02 | CallerRuns short C on actual submitter, one invocation/result67, held A/queued B then drain; closed pool silent drop timed probe and explicit cancellation. |
| R03 | Discard C / DiscardOldest B, actual queued wrapper identity before/after, short get timeout on lost handle, cancel(false), no body entry, real retained results; separate closed variants. |
| R04 | prestarted worker, ordinary input67 written after start, actual task output68, successful corresponding get before output read; actual execute UEH identity vs submit EE cause, no additional UEH after actual worker termination. |
| R05 | Orderly shutdown held A/queued B and new rejection, both actual results; immediate shutdownNow before B cancellation, returned wrapper identity, actual A IE/result failure, B cancelled/no entry. |

Scope owns TPE and actual submitted handles, distinct IDs/body entries/results/failures; returned handle alone does not establish admission, silent loss explicitly classified, rejected submit has no handle, unknown outcome not success. Factory registers Thread before return, never starts it; read registry after pool termination, skip NEW as unstarted (not terminated), join actual started workers and confirm no live. Shared elapsed work8s/cleanup3s per independent fixture; positive remaining for gates/get/awaitTermination/join, lost get min(20ms,left). Abort before shutdownNow (capture returned identities), cancel unsettled known/returned handles, release only permissions, bounded waits/joins. Best effort independent cleanup phases, identity-based task/worker/UEH failure capture separate from cancelled Future, primary retained and independent cause once. Check pending before/after fast paths, collect and restore cleanup interrupt including late hook. Non-daemon runner; no executor.close, sleep, state polling, fake completion or unbounded join. Six H controls per harness: pending checkpoint/get; completed pool/worker pending; live cooperative cancellation + pending cleanup; late flag; actual sentinel hidden by cancel(false) with independent primary; abort before permission and actual returned queued handle settled with running worker terminated. Isolated controllers use outer owned pool. H03/H06 no actual wait-entry proof. No latency/fairness/replacement timing/all-schedules/JMM/guaranteed termination or arbitrary blocking CallerRuns task.

R04 normal payload: no inbound post-write helper before task read; no outbound report before controller reads output after corresponding get. Worker registry/expected failure bookkeeping not normal result publication; not proof excluding all incidental HB. I-P only pinned source as article, no broad implementation claim. Legacy [counter test](../../../labs/concurrency/src/test/java/labs/concurrency/SynchronizedCounterTest.java) T01 + six named H, [counter class](../../../labs/concurrency/src/main/java/labs/concurrency/SynchronizedCounter.java) unchanged. Separate actual Gradle evidence required (see lab command), not derived from runner. F03 explicitly deferred per00; old COL/QUEUE unchanged. Full EX01–55 trace in article/G1; no new I.
