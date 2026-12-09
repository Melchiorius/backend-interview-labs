# EX-INT-TASKS-01 — ограниченная обработка партии задач

**Самостоятельное упражнение.** В [разобранном примере](../../../examples/integration/int-tasks/README.md) вся группа помещается в одно окно допуска и можно собирать её результаты в порядке входа. Теперь работ больше, чем одновременно разрешено принять. Если первая работа ещё не завершилась, а вторая уже обработана, нужно допустить следующую, не ожидая первую. При этом возвращаемый список по-прежнему соответствует входному порядку.

Реализуйте BoundedTaskBatch. Требуется один collect-all контракт, а не два режима fail-fast/collect-all. Тесты проверяют публичное поведение, а не выбор конкретного класса очереди, полей или вида блокировки.

> Заготовка, reference, тесты и Gradle-файлы добавлены. Фактические student RED, reference GREEN и три мутационные проверки зафиксированы ниже. Независимое G4 остаётся отдельной проверкой.

## Предварительные знания

[Callable, ExecutorService и отказ подачи](../../../knowledge/03-concurrency/executors.md), [Future, get, отмена](../../../knowledge/03-concurrency/futures.md), [очереди и outstanding work](../../../knowledge/03-concurrency/blocking-queues.md), [interrupt и join](../../../knowledge/03-concurrency/threads.md), [CountDownLatch](../../../knowledge/03-concurrency/countdown-latch.md), [зависимости задач](../../../knowledge/03-concurrency/failures.md), [исключения](../../../knowledge/01-java-core/exceptions.md), [владение ресурсами](../../../knowledge/01-java-core/resources.md), [generics](../../../knowledge/01-java-core/generics.md), [контракт List](../../../knowledge/02-collections/contracts.md). Полезные API: [CompletionService SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/CompletionService.html), [ExecutorCompletionService](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ExecutorCompletionService.html). Не нужно заново реализовывать эти механизмы.

## Публичный контракт

В пакете edu.labs.tasks предоставлены следующие public типы:

```java
record Job(String id, Callable<Integer> action) { /* provided */ }
record TaskOutcome(String id, Integer value, Exception failure) { /* provided */ }
```

Это схема сигнатур, не код для замены предоставленных типов. Job: id и action non-null; id nonblank, регистр и пробелы значимы, нормализации нет. TaskOutcome: id той же формы, failure != null требует value == null, failure == null означает успех, включая законный null result. Null обязательного аргумента → NullPointerException; недопустимая форма → IllegalArgumentException. Сохраняется точная ссылка на Exception, не глубокая копия Throwable. Record не делает автоматически thread-safe данные, захваченные action.

Реализуемый public класс с одинаковыми сигнатурами в student и reference:

```java
public BoundedTaskBatch()
public List<TaskOutcome> run(
        List<Job> jobs, int limit, ExecutorService owned)
        throws InterruptedException
```

Runner stateless, не возвращает handles и не требует от caller callback. Список 0..16 работ, limit1..4, limit>N допустим. Null list/entry/executor → NPE; недопустимый размер/limit или duplicate id по equals → IAE. Повторно использовать один Callable под разными id допустимо; каждое вхождение — отдельная работа. Копирование и полная проверка стабильного списка выполняются до первой подачи, даже если неправильный id/entry находится в конце. Последующее изменение исходного списка не должно менять выбранные слоты. Caller не меняет список во время копирования/валидации; hostile/raw collections и конкурентная мутация входа в это время вне контракта.

### Владение

С успешной валидацией метод получает исключительное владение переданным executor, в том числе при N=0 или pending caller interrupt. При неправильной форме executor остаётся caller: метод не подаёт работу, не вызывает shutdown. Executor fresh dedicated idle non-shutdown, обычный асинхронный, честно принимает либо бросает REE до принятия. Не допускаются direct executor, CallerRuns, silent discard, shared executor или посторонние submissions/shutdown/cancellation. Действия независимы, конечны, кооперативны при interruption, не манипулируют executor, не вызывают runner реентерабельно и не зависят от продвижения других работ. Caller обеспечивает эти предпосылки и thread safety захваченного состояния. Тестовые исполнители могут иметь больше workers, чем limit. Работа с нарушающими контракт исполнителями, фатальные ошибки VM и произвольная некооперативная задача не входят в гарантию.

### Допуск и порядок

Обозначим accepted число успешных подач и consumed число результатов, уже полученных и записанных владельцем. На устойчивых переходах:

```text
0 <= consumed <= accepted <= N
accepted - consumed <= limit
```

Ограничение относится ко всей незавершённой с точки зрения контроллера работе: queued, running, completed-but-uncollected. Не заменяйте его числом workers, queue.size или isDone. В начале допускается min(limit,N) работ. После обработки доступного результата нужно подать следующую ещё не принятую работу (если такая есть) до ожидания следующего результата. Нельзя ожидать целую «волну», первого input Future или подать всё заранее. Начальный допуск и refill могут использовать только свободные слоты; обработка каждого результата освобождает один. Не терять уже принятый handle, если interrupt замечен сразу после успешного submit. Результаты ассоциируются с исходными позициями/id, не с порядком извлечения завершений. Не требуется, чтобы очередность обработки совпадала с физическим моментом возврата тел.

Нормально каждый Job исполняется ровно один раз, результат каждой записи получен один раз, без retry. Итоговый List structurally unmodifiable, detached от будущих изменений внутренних структур, содержит ровно N non-null outcomes в исходном порядке. Не требуем отдельного экземпляра списка при каждом вызове. Действия не должны конкурентно менять общий итоговый список; не предполагаем безопасность произвольного shared state из-за Future.get.

### Ошибки и завершение

Обычное Exception тела, checked или unchecked, включая task-thrown InterruptedException/CancellationException, сохраняется как failure ровно того Job; остальные задачи продолжаются. Null value без failure — успех. Не преобразовывать Error в ordinary failure: Error, полученный через ExecutionException, означает abort с IllegalStateException и исходной причиной. Неожиданное ExecutionException/отмена самого handle или иная orchestration failure также abort. REE из submit передаётся исходным объектом, caller InterruptedException — checked IE. Не возвращать частичный нормальный список при abort. Не обещать выполнения не принятых работ или rollback эффектов принятых.

Нормальный путь (включая пустую группу) возвращает список только после shutdown и подтверждённой termination с положительным общим бюджетом ожидания 3 s. False/отсутствие подтверждения → failure и abnormal cleanup. Проверить pending interrupt после перехода владения, перед submissions/waits и после быстрых путей, перед normal return. Если submit успел вернуть handle, он должен учитываться до post-submit interrupt check.

При abort прекратить новые подачи; попытаться отменить известные unsettled handles, выполнить shutdownNow и подтвердить termination с отдельным монотонным cleanup budget 3 s. Не ждать N completions после неполной подачи/отмены и не отождествлять возвращённые из shutdownNow Runnable wrappers с собственными handles. Попытки независимы: одна ошибка не отменяет другие фазы; при исчерпанном бюджете не начинать новое неограниченное ожидание. Сохранить primary и independent suppressed diagnostics, не маскировать исходную REE. Caller IE — primary, его передача не требует повторно выставлять флаг лишь из-за того же события; дополнительные/поздние interrupt signals сохранить, включая временно снятый перед cleanup pending flag и IE при cleanup, восстановить к границе выхода. Если primary другой, сохранить его и suppressed IE, восстановить сигнал. Если единственный сбой — IE во время нормального termination wait, передать его. Не обещаем обнаружить interrupt после последней проверки. Не использовать unbounded close. Нормальная работа finite independent tasks ожидается interruptibly, нет business deadline. Termination budget — не гарантия остановки некооперативного кода.

## Примеры ожидаемого поведения

| Вход | Что должен получить caller |
|---|---|
| [] при limit4 | Пустой unmodifiable список, owned executor завершён |
| [A→67, B→null, C→IOException, D→7] при limit2 | A success67, B success null, C failed с exact cause, D success7; порядок A,B,C,D независимо от очередности завершений |
| A и B с одинаковым id (две разные строки равного содержания) | IAE, никаких submissions, executor остаётся caller |
| A принята, вторая подача отвергнута | Исходная REE, не список; нет последующих подач, cleanup принятой работы |
| A ожидает, контроллер прерван | Checked IE, не TaskOutcome для A, cleanup и отсутствие поздней подачи |

Отдельная история прогресса: N=3, limit2. A ждёт разрешения, B завершилась обычной ошибкой. Слот B должен освободиться после обработки исхода, и C должна быть допущена до ожидания A. В проверке разрешение A выдаётся только после фактического входа C в тело. Это структурная проверка прогресса, а не сравнение быстродействия алгоритмов. Если просто использовать порядок входных get или ожидать целую волну, C не получит такой возможности.

Подумайте, какой механизм позволит ждать готовое завершение, как связать его с id и как вести учёт уже принятых работ при отказе очередной подачи. Ограниченная очередь executor не является решением сама по себе. Default completion queue подходит, если вы ограничиваете число outstanding на своей границе; custom bounded completion queue может потерять извлекаемое завершение при отказе add. Не полагайтесь на неоговорённую идентичность wrapper/handle. Выбор реализации остаётся за вами.

## Где писать и как запускать

Файлы упражнения:

| Путь относительно этой папки | Назначение |
|---|---|
| [Job.java](src/common/java/edu/labs/tasks/Job.java), [TaskOutcome.java](src/common/java/edu/labs/tasks/TaskOutcome.java) | Предоставленные типы |
| [Ученический BoundedTaskBatch.java](src/main/java/edu/labs/tasks/BoundedTaskBatch.java) | Ученическая заготовка — редактируйте её |
| [BoundedTaskBatchTest.java](src/test/java/edu/labs/tasks/BoundedTaskBatchTest.java) | Один общий контрактный набор тестов |
| [Эталонный BoundedTaskBatch.java](src/reference/java/edu/labs/tasks/BoundedTaskBatch.java) | Доступный эталон после собственной попытки |
| [settings.gradle.kts](settings.gradle.kts), [build.gradle.kts](build.gradle.kts) | Изолированный build |

Starter компилируется, публичный метод обозначает TODO через UnsupportedOperationException, не возвращает фиктивный успех. Не изменяйте common types, тесты или Gradle ради обхода задачи. Команды из корня (JDK21, wrapper Gradle8.8, JUnit Jupiter BOM5.11.4; первая загрузка зависимостей может требовать интернет):

```bash
./gradlew -p exercises/integration/task-batch clean test --rerun-tasks --no-daemon
# После собственной попытки: те же тесты, но с reference.
./gradlew -p exercises/integration/task-batch clean test -Preference=true --rerun-tasks --no-daemon
```

PowerShell:

```powershell
.\gradlew.bat -p exercises/integration/task-batch clean test --rerun-tasks --no-daemon
.\gradlew.bat -p exercises/integration/task-batch clean test -Preference=true --rerun-tasks --no-daemon
```

Не запускайте обе clean-команды параллельно в одном working tree. Ожидается functional student RED из-за TODO, не compilation/dependency/watchdog error, и reference GREEN того же набора. Один common source directory, main/reference с одним binary name, tests compileClasspath и runtimeClasspath содержат common и только выбранную реализацию плюс нужные зависимости/test output; explicit dependency выбранных classes. Не полагаемся на перекрытие классов. Нужны actual task graph, обе classpath, CodeSource BoundedTaskBatch, test JDK и XML-derived counts/names/no skips. Строгий JavaCompile release21/UTF-8/Xlint:all/Werror для нового упражнения. Корневой BUILD SUCCESSFUL или dry-run не подтверждает эти требования.

Конфигурации IntelliJ: [student](../../../.run/Task%20batch%20-%20student%20tests.run.xml) и [reference](../../../.run/Task%20batch%20-%20reference%20tests.run.xml), без абсолютных путей. После импорта root settings команда `./gradlew projects` должна показать три composite builds (Semaphore, Stock Batch, Task Batch); выбранный запуск не должен компилировать другие упражнения. Reload All Gradle Projects при необходимости. IDE import, clean clone и Obsidian пока NOT RUN; при проблеме используйте явные CLI-команды. Не изменяйте общие source roots вручную.

## Что проверят тесты

В каждой группе — fresh executor/fixtures, exact outcomes/identity/counts, actual termination там, где ownership перешло. Не проверяются порядок завершений, конкретный класс алгоритма, текст исключения (кроме диагностического различения мутационных проверок), точные thread names или время. T01–07 — группы критериев, не заранее объявленное число JUnit-методов.

| Группа | Проверяемые условия |
|---|---|
| T01 | Null/invalid common types/list/entry/executor, whole shape с late duplicate равных отдельных String, 0/1/16/17 jobs, limits0/1/4/5 и >N. Invalid: ноль submissions/executions, executor не shutdown (test cleanup отдельно). Valid empty: terminated empty list. Same Callable два разных id — две actual calls. Границы 1 и 16 jobs с полным результатом. |
| T02 | Distinct success67/7, null success, checked/unchecked sentinels, task-thrown IE/CancellationException с exact cause, later success, each exactly once, immutable ordered list. В отдельной fresh mutable input fixture с limit1: после actual first entry (валидация уже выполнена), пока первая работа ждёт permission, заменить/удалить исходные будущие slots; после release ожидаются первоначальные jobs. Синхронизировать checkpoint, не менять вход во время копирования; сломанный вариант, который перечитывает original, не предполагается race-free. |
| T03 | k2, real pool минимум3 workers. A/B actual entry, A остаётся на permission gate, B после разрешения бросает обычный sentinel Exception и регистрирует body exit. Наблюдать actual C entry прежде release A; C succeeds. Проверить полный ordered outcomes A/B/C, exact causes/counts; actual submissions trace, C не подана до body exit B при закрытом A. Не засчитывать cleanup release как успех. |
| T04 | k1 и k2, real pools с >=k+1 workers, конечные gated tasks, trace actual accepted submissions и body exits под одним коротким recorder monitor; на следующей подаче проверить lower bound accepted-minus-observed-body-exits <=k (включая успешную новую подачу). Положительные checkpoints и полные результаты/counts; не задерживать producer ради получения удачного расписания. |
| T05 | k2,N>=3, реальный pool контролируемо бросает exact REE на второй execute только после actual entry A и до передачи второй команды. A ждёт на closed latch, actual IE непосредственно из await, finally exit, pool terminated, controller joined; no normal return, attempts2/accepted1, B/C calls0. Не требовать wrapper identity или точного cancel API. |
| T06 | k1, controller thread вызывает run, первая работа ждёт на closed latch; после actual entry test interrupts controller. Checked IE как исход всего вызова, не task failure, no later submit; actual worker IE/finally, terminated executor, controller joined. Не утверждать, что controller физически находился в take в момент сигнала. |
| T07 | Внутри controller установить собственный interrupt flag до вызова с valid nonempty и с valid empty input (отдельные fixtures). Checked IE, no submissions, owned executor terminated. Дополнительный normal fast-result control с actual termination. Не требовать повторной установки флага только для уже переданного primary IE. |

T03/T04 запись на execute boundary должна отражать фактическое принятие (не только попытку). Согласовать короткий recorder и publication of body exit; отклонённую команду не засчитывать. Не держать recorder lock на latch/get/join. Accepted-minus-observed-body-exits является нижней оценкой accepted-minus-consumed: выход тела может предшествовать обработке его результата. Она способна обнаружить ранний допуск, но не доказывает внутреннее consumption или корректность окна во всех расписаниях. Если eager-submit mutant фактически не нарушит наблюдаемую трассу, это не PASS дискриминации. G4 отдельно проверит инвариант actual code. C-entry при закрытом A — положительное причинное требование, не ожидание отсутствия события по короткому timeout.

Для concurrency fixtures: actual non-daemon controller/recording factory workers, register references до start/return, monotonic 8 s на весь сценарий, positive remaining перед и после waits, отдельный 3 s test teardown budget. Контроллер и работы сохраняют Throwable и наблюдения, основной тест проверяет их после actual join/termination. Expected task errors только в объявленных местах; IE из контролируемого closed wait, а не произвольное исключение или признак abort. В T05/T06 test не подаёт worker interrupt сам на нормальном observation path. Gate — причинное разрешение, не доказательство состояния Thread. При failure отметить abort до открытия permission gates, не открывать interruption latch для имитации отмены, emergency interrupt controller и shutdownNow pool, независимые bounded joins/await, primary/suppressed/additional interrupt preservation. Не засчитывать аварийное вмешательство как штатный успех, actual started workers отдельно join где заявляется их exit, NEW отдельно. Никакого sleep, polling Thread.State, timing/performance oracle или hard-stop обещания.

## Самопроверка и доказательства

Сформулируйте инвариант окна, почему каждая успешная подача учитывается ровно один раз и почему каждый обработанный результат освобождает только один слот. Объясните, как сохраняются исходные позиции, почему ошибка тела не прерывает всю партию, и что происходит при REE или caller interruption после частичной подачи. Где проверяется фактическая termination, а не только isDone? Эти рассуждения нужны даже при зелёных тестах.

Для автора/ревью: после появления реализации отдельно подтвердить student functional RED и reference GREEN тем же именованным suite. Три временных semantic mutation controls на отдельной копии reference: M1 eager submit-all, M2 ассоциация результатов по completion order, M3 abort/skip refill при ordinary task exception. Требуются actual специфичные contract failures (например, T03 unmet causal C-entry checkpoint, а не общий infrastructure timeout); если M1 не обнаружен, честно сообщить, не заменять без решения 00 и не подбирать время до удачного запуска. Для каждой мутации actual compile/runtime/task graph/CodeSource isolation, XML names/counts/no skips; восстановление точного исходного blob после каждой, final reference GREEN и clean diff. Это проверка тестов, не задание ученику. При local DNS/dependency blocker допускается только согласованный PR-number-guarded одноразовый hosted validation step в существующем workflow согласно [поручению 00](https://github.com/Melchiorius/backend-interview-labs/issues/576#issuecomment-7565758998), затем удаление и точное восстановление постоянного workflow, distinct historical evidence. Фактические результаты приведены ниже.

Нормальный CI запускает новый worked runner и выбранный reference в изоляции, не незавершённый student; сохраняет прежние регрессии, включая INT-STATE и Stock Batch reference. После изменения root settings отдельно требуется actual SEM pilot на том же combined PR checkout. Не заменять его корневым build. Финальный combined CI после снятия временной валидации, если она понадобилась. Никаких новых зависимостей, Mockito, внешних сервисов, сетей/БД, production scheduler, fail-fast режима, измерения масштабируемости или all-schedules guarantees. [Принятый план INT-TASKS](../../../docs/plans/INT-TASKS.md) задаёт IT01–18 и точную область работ; это одно упражнение, не новый curricular ID.

### Фактические результаты G2

[Первый целевой root run48421615014/job148724090299](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48421615014/job/148724090299), HEAD `2b10d87d82c8515fa147ff973603ca2b0c7b78bd`, combined checkout `3f6c087b455e6a31631234a5e2cb1e0933372ef4` L124, SUCCESS67/67 workflow steps. Isolated reference step63: selected reference L3299, graph3300, compile/runtime classpaths3301/3307, Temurin21.0.13.1+2-LTS L3308, actual CodeSource reference3311, все семь именованных тестов L3313–3332, XML names3333–3339, XML-derived **7/0/0/0** L3340, BUILD SUCCESSFUL3349. Actual T03 C-before-release-A=true, trace [accept1, accept2, exit1, accept3, exit2, exit0] L3314; T04 limit1/high1 и limit2/high2 L3323–3324. Это finite lower-bound observation, не доказательство всех расписаний. [Semaphore pilot run48421614883/job148724089903](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48421614883/job/148724089903) SUCCESS11/11 на том же combined checkout; projects L261–264 показывает три included builds, reference compile и test L272–330.

[One-off hosted run48422061198/job148725690073](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48422061198/job/148725690073), exact temporary HEAD `5e19ce947a1e496321f1f9c527fcc2f0954d6244`, combined `a2044c2df65e8d446f059659d404d1f1bc69b4a8` L124, SUCCESS68/68 workflow steps. Условный шаг только pull_request PR578, разрешён [00](https://github.com/Melchiorius/backend-interview-labs/issues/576#issuecomment-7565758998); [точные anchors и blobs до изменения](https://github.com/Melchiorius/backend-interview-labs/pull/578#issuecomment-7568125663). Temurin21.0.13.1+2-LTS, Gradle8.8. Команды `./gradlew -p exercises/integration/task-batch clean test --rerun-tasks --no-daemon`, для reference/mutants добавлено `-Preference=true`. Каждый запуск fresh clean, та же suite из семи методов, actual task graph, обе classpaths, CodeSource и XML-derived counts/names/no skips. Standalone XML не скачан, наблюдение — raw log и чтение фактического XML валидатором в runner.

| Вариант | Фактический результат | Лог |
|---|---|---|
| Student RED | exit1, **7/7/0/0** (tests/failures/errors/skipped); все T01–T07 actual UnsupportedOperationException: TODO: run, не ошибка компиляции | L3544–3641 |
| M1 eager submit-all | blob `778c6abf7e09c1be31ef87463abd2844f6ea38bb`, exit1, **7/3/0/0**; T03 actual accept3 раньше exit1 L3673; T04 limit1 observed5 L3686; T06 actual 2 submissions вместо 1 L3695 | L3643–3735 |
| M2 completion-order association | blob `e70670396c2cfec5c6b153ffdd81a36064acd33c`, exit1, **7/3/0/0**; T03 expected A, actual B L3767, T01/T02 также input association assertions | L3737–3835 |
| M3 abort on ordinary Exception | blob `3a0075cdee2245cf755caaf11377b74554102f6c`, exit1, **7/2/0/0**; T03/T02 actual IllegalStateException unexpected task failure, M3 ordinary task abort cause, не общий watchdog | L3837–3951 |
| Restored reference | exit0, **7/0/0/0**, все T01–T07 PASSED, XML summary L4008, validator PASS L4026 | L3952–4028 |

В student actual selected main/graph L3558–3559, classpaths L3560/3566, CodeSource main L3570. Для M1, M2, M3 и restored reference соответственно selected/graph/compile/runtime/CodeSource L3658–3670,3752–3764,3852–3864,3967–3979: только reference+common и нужные зависимости/test output, без main/других упражнений. Валидатор checked specific discriminators, exact names/no skips, observed exit codes; все пять variant checks PASS, `TASK_BATCH_ONE_OFF_VALIDATION=PASS` L4028. Ни один мутант не коммитился. Exact original reference blob `28f266000595b21d6674168cb2ec4f2eaa4c581d` восстановлен между каждым запуском и после последнего L3541/3642/3736/3836/3952/4027; clean source/test diff подтверждён перед PASS. Test blob `30d0b3c137707115d1f99a1d71c17d8893a3773f`. Временный шаг удалён, постоянный workflow восстановлен побайтно к `18cd8bcf56be7bd57f5f798d6e1cb0bad242d8e0`.

Отдельный pilot на временном HEAD [run48422061420/job148725691234](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48422061420/job/148725691234) завершился infrastructure failure: Maven Central HTTP429 при получении POM Mockito5.15.2 (L315–337), не фактический отказ SEM тестов. Обязательная финальная CI на новом HEAD оценивается отдельно.

После hosted evidence добавлены только нормативные префиксы комментариев `// Theory: knowledge/...` в шесть Java-файлов (не изменение исполняемого текста); новое reference blob `b27b5d995eab34f387ee94943c52432f4e01112b`, test blob `8d71e79ad4465abbd70fc34a5a0d922f7b65715e`. При исключении ровно этих добавленных комментариев/пустой строки текст совпадает с исторически проверенным. Строгое восстановление исходного blob относится к one-off run, не утверждается равенство новых blob SHA. Финальная CI отдельно проверяет текущие файлы. Local Debian OpenJDK21.0.12.1 доступен, Gradle/JUnit локально недоступны, DNS lookup для services.gradle.org/repo.maven.apache.org без результата; локальные compile/test не заявляются. Clean clone, IntelliJ и Obsidian NOT RUN. Конечная проверка не доказывает универсальное отсутствие deadlock или корректность всех расписаний. G4 обязателен.
