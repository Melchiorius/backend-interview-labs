# CON-BARRIER — CyclicBarrier и Phaser

[Теория](../../../knowledge/03-concurrency/barriers.md) · [Принятый G1](../../../docs/plans/CON-BARRIER.md) · [JMM](../../../knowledge/03-concurrency/java-memory-model.md)

Из корня репозитория (JDK21, Linux/WSL, Bash, GNU timeout/coreutils, diff):

```bash
bash examples/concurrency/barriers/verify.sh
```

[BarrierProbe.java](src/BarrierProbe.java) — один runner R01–06, N0/newExercise0. [expected.stdout](expected.stdout) — шесть строк на JVM. [verify.sh](verify.sh): javac21, LC_ALL=C, исключены JAVA_TOOL_OPTIONS, JDK_JAVA_OPTIONS, JDK_JAVAC_OPTIONS, _JAVA_OPTIONS, CLASSPATH; строгая компиляция --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics, пустые stdout/stderr компилятора. Три независимые JVM, exit0, stderr пуст, точный diff. Watchdog 30s javac/90s JVM +2s kill; timeout FAIL. Не Gradle/JUnit.

| Группа | Проверка |
|---|---|
| R01 | CB invalid 0/-1, N1 no-action/index и action twice, отдельные N2 timed0/negative/10ms TE→broken→BBE, quiescent reset/fresh TE. Изолированные preinterrupt timed/void: IE/clear/broken. |
| R02 | Два worker, две генерации одного CB2 с nonnull action; ordinary per-generation slots 67/68 и 69/70, sums135/139, каждый читает peer/action result после своего await, actor iff index0, unordered indices. |
| R03 | CB3 два callers без третьего, intent A не очередь, B deliberate IE/clear, A BBE; CB2 action sentinel и peer BBE, identity после joins; отдельный quiescent reset и два успешных caller. |
| R04 | Phaser quiescent ledger 0/3/0/3→0/3/1/2→0/2/1/1→1/2/0/2, midphase register, old/negative wait-only, default termination, valid terminal methods, normal combined getPhase1; custom threshold, false-empty re-register, hook sentinel без advance, explicit abort. |
| R05 | A/B/controller: phase0 67/68/69→204, все читают после advance1; B затем пишет71 и deregister, A/C читают 70/71/72→213 после advance2, потом оба final deregister. Hook counts3/2/0, termination и outcomes. |
| R06 | TE/IE после arrival, ledger0/2/1/1 сохраняется, actual controller arrival advances, abort future obligations; I-P status cases обеих interruptible форм old/current и uninterruptible advance, отдельная forceTermination→ABORT с сохранением registered count. |

R02/R05: обычные массивы, отдельные phase/party slots; нет overwrite, worker stdout, дополнительной публикации результатов или joins до целевого чтения. CB action читает все slots и записывает sum/actor; каждый party проверяет их после corresponding successful await. Phaser hook читает все slots и пишет sum/count; phase0 cannot advance twice before B's phase0 read (B owes phase1 deregistration), phase2 cannot terminate before both A/C phase1 reads (both owe final deregistration). Controller участвует в фазах и не ждёт workers до своей обязанности. Abort volatile читается для прекращения, не записывается worker как publication. Intent checkpoints только до tested wait, не queue proof. Action/hook finite, без self-reentry/ожидания peers. Нет требования фактического одновременного исполнения или исключения всех иных HB.

I-P: status/return expectations scoped к pinned OpenJDK jdk-21+35, см. I07/I09 статьи. Runner сравнивает наблюдаемое поведение установленного Java21 с этим source-level expectation; не исполняет pinned binary, не утверждает vendor-independent mixed-status precedence. Normal combined проверяет только getPhase, terminal transition sign не тестируется; вызов combined после уже состоявшегося termination — отдельный documented terminal control. Negative argument не current-phase wait. Никаких принудительных race winners, huge limits или hierarchy runtime; no-action HB, wrap/tiering/limit/dependencies остаются аналитическими.

Scope адаптирован из [LATCH](../latch/README.md): 8s elapsed work и отдельные shared 3s cleanup на независимый Scope, quiescent calls с finite timeout/known immediate conditions вне Scope под process watchdog. При start failure удалить незапущенного и abort. Register phasers до работы; cleanup abort→permission gates→forceTermination nonterminal phasers→interrupt live children→bounded join(Duration)/termination. Normal successful fixtures уже joined/terminated или explicit abort как заданный исход; CB cleanup не reset, no fake arrival/deregister/countDown, no sleep/poll/daemon escape. Failure slots только после termination, primary identity и independent suppressed once, pending interrupt до/после ожиданий/completed join, late cleanup restore. Семь тихих controls: lone/peer failure, interrupted wait/completed join, late cleanup standalone/primary, forceTermination uninterruptible waiter с primary и ABORT, без normal phase claim. Бюджеты не обещание hard latency или остановки любого дефектного worker/JVM.

Трасса: BR01–12/48 → I01–03/R01–03; BR13–16 → I04–05/R02 (SC witness и no-action I-C analytic); BR17–33/45/49 → I06–09/R04/R06; BR34–36 → I10/R05/R06; BR37–40/44 → I11–12/Scope/analytic; BR41/53 → I13/I15/E01–06; BR42–44/50/52 → I14/Scope/R01–06; BR46–47/51 → I15 analytical. Полная 53-ID matrix в статье/плане. API vs I observation vs analytical witness различаются. Нет всех расписаний/JMM, FIFO, actual wait membership, benchmark, forced stale или универсальной termination. Шесть строк не JUnit counts.
