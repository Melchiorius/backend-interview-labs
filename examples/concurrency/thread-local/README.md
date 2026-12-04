# CON-TLOCAL — ThreadLocal и явная передача контекста

[Теория](../../../knowledge/03-concurrency/thread-local.md) · [Принятый G1](../../../docs/plans/CON-TLOCAL.md) · [EXEC](../../../knowledge/03-concurrency/executors.md) · [FUTURE](../../../knowledge/03-concurrency/futures.md) · [JMM](../../../knowledge/03-concurrency/java-memory-model.md)

Из корня репозитория (JDK21, Linux/WSL, Bash, GNU timeout/coreutils, diff):

```bash
bash examples/concurrency/thread-local/verify.sh
```

[Исходник](src/ThreadLocalProbe.java), [expected.stdout](expected.stdout), [verify.sh](verify.sh): R01–04, H01–06 silent, N0/newExercise0. LC_ALL=C; unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS JDK_JAVAC_OPTIONS _JAVA_OPTIONS CLASSPATH; javac21 --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics, compiler stdout/stderr empty. Три свежие JVM, точный diff четырёх строк, пустой stderr, exit0. Watchdog30s compile/120s JVM +2s kill; FAIL only, выбран для нескольких независимых fixtures. Не JUnit.

| Группа | Проверка |
|---|---|
| R01 | Два реальных platform threads, два независимых ключа, per-actor counted initializer, lazy first/repeated get, set до get, explicit null, remove/reinit и remove/set; controller unaffected, safely published shared Holder identity read-only, own finally и actual join. |
| R02 | Prestarted single-worker TPE/AbortPolicy; намеренный stale67 и wrong-thread remove, реальный B читает67 и удаляет; отдельные normal/failure request и same-worker probe default null, удаление пробной записи самим worker. Реальный sentinel и EE cause. Не GC/heap leak measurement. |
| R03 | Private key: logical absence vs immutable Binding(null), normal/exception nested restore. Реальный W baseline на owned worker, unrelated held task, capture A до submit и CF регистрации, completion под B до release, explicit executor, actual callback/handle identity separately; absent capture, real failure restores W, final owner remove и probe. Direct inline restore B, actual AbortPolicy rejection, no invocation. |
| R04 | Реальное создание inheriting child под A/start после B, обычный TL default, shared read-only alias, custom childValue и creator identity, explicit opt-out actual child. Explicit inheriting factory prestart под A, две подачи при B тому же worker, actual owner removal/next default probe, parent B intact. |

Work8s shared elapsed и отдельный cleanup3s на fixture; ordinary non-daemon platform actors registered before start/return, NEW distinct; raw handles and actual adapter commands registered before admission; CF stage registered before pending root completion, no assumption command == stage. Bounded waits/get/joins; no unbounded controller wait, sleep/state polling, synthetic completion/IE. Abort first, shutdownNow and actual drained-command identity check (if any), interrupt actual live workers, cancel unresolved handles in reverse order, open only permissions, bounded executor termination and actual joins. Context cleanup is actual actor-side finally/removal/restore ledger, not inferred from isDone/cancel or controller remove. R02/R03 baseline deliberately left by owner only for demonstration; if abnormal abort prevents final owner probe, terminate actual worker, not fake remove. No new task solely to manufacture cleanup. H06 never-admitted handle is explicitly registered and settled, not assertion of actual queued/drained task. Logical absence policy for own private key only; no physical map inspection, deep copy, arbitrary raw TL preservation, GC/heap or all-schedules proof.

H01–06 без вывода: H01 pending before open checkpoint/completed get; H02 completed handle/terminated actor pending fast paths; H03 live context and real IE from closed hold, actual own finally, restored flag; H04 late flag after last join; H05 raw/CF get and known-completed CF join actual visible sentinel without duplicate, independent hidden raw/CF failure after cancel with real finally, primary preserved; H06 actual installed live permission participant, abort via real IE or cooperative cancellation policy (not IE), never-started pending handle cancelled with zero installs/cleanups. Known handle→body association and wrapper/original identity reconciliation before post-wait active check, no blanket cause-chain equivalence. H01–04 isolated ordinary controllers, outer bounded12s/cleanup3s; H03 not forced interrupt-inside-join. No reflection/Unsafe/add-opens/preview/GC, commonPool mutation, virtual-thread or performance experiment.

TL01–45/I01–15 в статье/G1. Reuse accepted EXEC/FUTURE/JMM; no new exercise or legacy changes. F03/BARRIER N1 remain deferred to whole-CON audit.
