# CON-PARK — LockSupport и guarded waiting

[Теория](../../../knowledge/03-concurrency/lock-support.md) · [Принятый G1](../../../docs/plans/CON-PARK.md) · [JMM](../../../knowledge/03-concurrency/java-memory-model.md)

Из корня репозитория (JDK21, Linux/WSL, Bash, GNU timeout/coreutils, diff):

```bash
bash examples/concurrency/lock-support/verify.sh
```

[ParkProbe.java](src/ParkProbe.java) — один runner R01–05, N0/newExercise0, H01–06 silent. [expected.stdout](expected.stdout) — пять строк на JVM. [verify.sh](verify.sh): javac21, LC_ALL=C; unset JAVA_TOOL_OPTIONS, JDK_JAVA_OPTIONS, JDK_JAVAC_OPTIONS, _JAVA_OPTIONS, CLASSPATH; строгая компиляция --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics, пустые stdout/stderr компилятора. Три независимые JVM, exit0, пустой stderr, точный diff. Watchdog 30s javac/90s JVM +2s kill; timeout FAIL. Не Gradle/JUnit.

| Группа | Проверка |
|---|---|
| R01 | Actual started worker, volatile intent1, два unpark, permission2, затем один конечный положительный parkNanos и RETURNED. Bounded spin только staging; warmed API/classes не абсолютная гарантия отсутствия иных park. |
| R02 | Reader сначала видит ready=false, outbound intent; controller unpark при false, после возврата из targeted park reader повторно видит false и outbound ack. Только затем payload67→volatile ready=true→unpark. Reader читает 67 внутри себя после true, до report/join. False recheck не атрибутируется конкретному unpark: возможен также возврат по истечении конечного slice. |
| R03 | Изолированный fresh self-preinterrupt, конечный положительный parkNanos, два isInterrupted=true, намеренный Thread.interrupted=true затем false. Нет второго вызова park или вывода причины/остатка permit. |
| R04 | False predicate и intent, controller interrupt, CANCELLED/flag preserved/no payload read. Отдельный fresh reader: abort before unpark/interrupt, ABORT, ready=false, no business action. |
| R05 | Null unpark, nanos0/-67 обе формы, past epoch deadline обе формы, getBlocker(null) NPE. Отдельный fresh reader, false predicate, 20ms target budget внутри shared work, explicit TIMEOUT. |

Guard loop: observed abort→interrupt→ready→timeout, не атомарный выбор победителя. При обнаруженном interrupt дополнительно перечитывается abort, чтобы не принять контролируемое cleanup interrupt (отправленное после abort) за обычную отмену. Перед каждым timed park положительный min(50ms, work remaining, target remaining), elapsed subtraction nanoTime; global work exhaustion FAIL, target timeout explicit. Abort/interrupt прекращают цикл, не выставляют ready. R01 inbound volatile permission HB намеренный, не publication evidence R02. R02 start до payload, outbound intent и falseAck до записи; нет inbound permission latch, normal interrupt или другого специально добавленного post-payload checkpoint перед чтением. Volatile ready даёт PO→SW→PO для ordinary payload; park/unpark не подменяют доказательство. Controller читает результат только после termination. Не утверждаем отсутствие всех иных HB, конкретную причину возврата, физическую блокировку, очередь или подсчёт permit; nonaccumulation — API model, не timing test. Untimed park и manual blocker diagnostics остаются теорией.

Scope адаптирован из [LATCH](../latch/README.md): 8s shared elapsed work на независимый Scope, отдельные shared 3s cleanup. Start registration перед start, remove on failure. Abort flag до permission gates/unpark/interrupt реально начатых участников; bounded join(Duration) с остатком, actual termination, no join(0), no fake ready/success, no sleep/state polling/daemon escape. Failure slots только после termination, primary identity и independent suppressed once; pending interrupt перед/после checkpoint/join, cleanup собирает pending/IE/late flags и восстанавливает status перед выходом с ошибкой. H01 pending before open checkpoint; H02 pending before completed join; H03 deliberate pending at cleanup entry with live guarded reader, actual abort+termination and restore; H04 controlled late flag after joins; H05 independent child failure during cleanup with controller primary; H06 actual staging abort without permission and without target park invocation, termination. Явные businessRead/targetParkCalled отличают отсутствие действия от default payload. Isolated controllers clear only deliberate flags. No guarantee hard latency, all schedules/JMM, fairness, forced weak memory, universal termination, queue or physical blocking. Five stdout groups per JVM, not JUnit counts.

Trace PK01–09/39→I01–04/R01/R02 (permit model analytic), PK10–19→I03–08/R02 (SC witnesses analytic), PK20–24→I09–10/R03/R04, PK25–33→I11–13/R05 (blocker snapshots/manual marker analytic), PK34–38→I14/E01–08, PK40–45→I15/§7/Scope/H01–06; complete 45-ID matrix in article/G1. No new I claims.
