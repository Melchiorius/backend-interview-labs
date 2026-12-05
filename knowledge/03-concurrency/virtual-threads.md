# Virtual threads: жизненный цикл, ресурсы и structured concurrency

Java SE 21. Виртуальный поток позволяет представить отдельную логическую работу обычным Thread, не резервируя для каждого ожидающего запроса отдельный поток ОС на всё время его жизни. Это особенно полезно для большого числа независимых задач, которые значительную часть времени ждут внешних операций.

**Количество виртуальных потоков, количество одновременно выполняемых инструкций и количество доступных внешних ресурсов — разные величины.** Переход на virtual threads не устраняет необходимость управлять отменой, ограничивать доступ к ресурсам, правильно публиковать данные и наблюдать завершение настоящей работы.

Предпосылки: [THREAD](threads.md), [JMM](java-memory-model.md), [EXEC](executors.md), [FUTURE](futures.md), [FORKJOIN](fork-join.md), [SEM](semaphore.md), [TLOCAL](thread-local.md), [LOCK](locks.md). Примеры используют синтетические данные, стабильные API Java 21, импорты java.time.Duration, java.util.concurrent.* и java.util.concurrent.atomic.AtomicInteger. Короткие фрагменты проверяют отдельные свойства; это не реализация общего аварийного стенда. Preview API описаны только аналитически.

## 1. Модель выполнения и область применения

### I01. Logical Thread и carrier

Platform thread обычно соответствует потоку ОС на время своего существования. Virtual thread тоже является java.lang.Thread, но его выполнение планируется JVM с использованием platform threads, которые в этой роли называются carrier threads.

Когда виртуальный поток исполняется на carrier, говорят, что он mounted. Если поддерживаемая операция ожидания позволяет приостановить выполнение и освободить carrier, виртуальный поток unmounted. Carrier тогда может исполнять другую работу. Когда ожидание закончится и планировщик возобновит виртуальный поток, он сможет продолжить на доступном carrier, не обязательно на прежнем. На схеме A и B — логические виртуальные потоки, C1 — платформенный carrier; стрелки показывают возможные переходы выполнения и ожидания, а не отношения happens-before.

```mermaid
flowchart TD
    A["VT A выполняется на C1"] --> B["A ждёт: возможен unmount"]
    B --> C["C1 исполняет VT B"]
    B --> D["Ожидание A завершилось"]
    D --> E["VT A продолжает на доступном carrier"]
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d,font-size:13px;
    classDef waiting fill:#fef3c7,stroke:#b45309,color:#78350f,font-size:13px;
    class A,D initial;
    class B waiting;
    class C,E active;
```

Это один возможный сценарий, не предсказание порядка событий или фактической миграции. Не любая блокирующая операция освобождает carrier. Thread.currentThread() внутри A возвращает логический Thread A, а не C1. Идентичность Thread, его interrupt status и ThreadLocal принадлежат A. Не используем доступ к внутренним carrier для проверки идентичности.

### I02. Когда virtual threads полезны

Допустим, приложение обрабатывает 67 независимых запросов. Каждый выполняет небольшую CPU-часть и значительное время ждёт ответа внешнего ресурса. При освобождении carrier ожидающие виртуальные потоки не занимают по одному platform thread на всё ожидание. Поэтому при подходящей нагрузке можно поддерживать больше одновременно обслуживаемых запросов.

Если же все 67 задач непрерывно вычисляют, виртуальный поток не ускоряет арифметические инструкции. Фактический параллелизм ограничивается доступным CPU и планированием. Нельзя вывести число одновременно исполняемых задач из числа созданных Thread или из размера произвольного executor.

Модель виртуальных потоков снижает стоимость большого количества ожидающих потоков, но не делает потоки бесплатными. Объекты задач, локальные данные, стеки и удерживаемые ссылки занимают память. Не обещаем фиксированного размера стека, точного числа carrier, отношения к числу CPU или конкретного прироста throughput/latency. Для CPU-bound работы по-прежнему важны гранулярность и ограничение параллелизма; см. [Fork/Join](fork-join.md). Для I/O-bound работы отдельно учитываем capacity внешних ресурсов (I08). Планировщик virtual threads не следует отождествлять с commonPool только потому, что реализации могут использовать механизмы Fork/Join.

### I03. Версии JDK

| Версия | Свойство |
|---|---|
| Java 21 | Virtual Threads (JEP 444) — стабильные API Thread и Executors, не требуют preview-флагов. |
| Java 21 | Structured Concurrency (JEP 453) и Scoped Values (JEP 446) — preview, отдельные контракты этой версии. |
| JDK 24 | JEP 491 меняет реализацию мониторной синхронизации virtual threads: мониторное ожидание больше не требует удерживать carrier по прежней причине. Остаточные ограничения native/foreign сохраняются. |

Основания: [SE21 preview list](https://docs.oracle.com/en/java/javase/21/docs/api/preview-list.html), [Oracle Java21 announcement](https://blogs.oracle.com/java/the-arrival-of-java-21), [JDK24 release notes](https://www.oracle.com/java/technologies/javase/24-relnote-issues.html), [JDK21 guide](https://docs.oracle.com/en/java/javase/21/core/virtual-threads.html), [JDK24 guide](https://docs.oracle.com/en/java/javase/24/core/virtual-threads.html). Это границы выбранных версий, не утверждение о статусе API в новейшем JDK. Прямой доступ к текстам JEP/JBS был ограничен на G1; используем официальные альтернативы. Не переносим изменения JDK24 назад в21, не смешиваем API StructuredTaskScope разных версий.

## 2. Создание, идентичность и жизненный цикл

### I04. Stable Thread API

| API Java 21 | Действие |
|---|---|
| new Thread(task) | Создаёт незапущенный platform thread. |
| Thread.ofPlatform() / Thread.ofVirtual() | Builder для соответствующего типа потока. |
| builder.unstarted(task) | Создаёт Thread без запуска тела. |
| builder.start(task) | Создаёт и запускает поток. |
| Thread.startVirtualThread(task) | Создаёт и запускает виртуальный поток сразу. |
| builder.factory() | ThreadFactory для создания новых незапущенных потоков. |

Builder не является thread-safe; созданная им factory потокобезопасна. Политика inheritInheritableThreadLocals применяется при фактическом создании Thread, а не захватывает все значения в момент получения factory.

У виртуального Thread прямой вызов run() не выполняет тело. start() запускает поток один раз; второй start недопустим даже после termination. Обычный platform Thread с Runnable при прямом вызове run исполняет Runnable в вызывающем потоке (не запускает новый Thread); детали и ранее проверенный inline пример — [THREAD](threads.md).

Короткая локальная проверка: тело только увеличивает счётчик, нет внешних ресурсов, на нормальном пути подтверждается actual join. Это не тест всех аварийных путей.

```java
static void lifecycle() throws InterruptedException {
    AtomicInteger calls = new AtomicInteger();
    Thread vt = Thread.ofVirtual().unstarted(calls::incrementAndGet);
    vt.run();
    if (calls.get() != 0 || !vt.isVirtual() || !vt.isDaemon()) {
        throw new AssertionError();
    }
    vt.setPriority(Thread.MAX_PRIORITY);
    if (vt.getPriority() != Thread.NORM_PRIORITY) {
        throw new AssertionError();
    }
    vt.start();
    if (!vt.join(Duration.ofSeconds(2))) {
        vt.interrupt();
        throw new AssertionError("join timeout");
    }
    if (calls.get() != 1) {
        throw new AssertionError();
    }
}
```

R01 дополнительно проверяет фактические Thread references внутри обоих видов потоков, unstarted/start/termination и immediate-start API с учётом акторов. Имена могут совпадать, имя virtual thread по умолчанию пустое; имя не идентификатор.

### I05. Daemon, priority, мониторинг

Virtual threads всегда daemon. setDaemon(false) для незапущенного виртуального потока недопустим (IllegalArgumentException); daemon status нельзя превратить в false. Валидное изменение priority игнорируется: priority виртуального потока всегда NORM_PRIORITY. Это не обещание справедливого планирования. Неправильный аргумент priority всё равно не следует считать допустимым.

JVM может завершиться после окончания всех non-daemon потоков, даже если virtual threads ещё живы. Поэтому нельзя считать завершение процесса доказательством выполнения всех тел/очистки. Владелец должен явно дождаться принадлежащих ему фактически запущенных потоков.

У virtual threads особая модель ThreadGroup. activeCount/enumerate не дают полного списка виртуальных участников; Thread.getAllStackTraces возвращает platform threads. Статистика JVM и диагностический dump (I13) полезны при расследовании, но не заменяют реестр задач владельца. Для R01 не запускаем отдельный процесс, специально завершающийся раньше daemon work.

### I06. Прерывание и видимость

Thread.start, interrupt, join и JMM имеют ту же смысловую модель. Действия до start публикуются запускаемому потоку; действия завершившегося потока наблюдаются после подтверждённого join. Публикация через submit/get также сохраняет обычный контракт. Это не новая модель памяти и не изолированный weak-memory тест.

interrupt — запрос кооперативной остановки. Если тело использует interruptible wait, оно может получить настоящий InterruptedException и выполнить finally. Если вычисляет или подавляет interruption, остановка не гарантируется. В отдельном сценарии R01 владелец заранее создаёт запись о теле и запускает его через startVirtualThread. Виртуальный поток регистрирует currentThread, сигнализирует о входе и вызывает ограниченное ожидание на диагностической защёлке, которую владелец не открывает. Контроллер после entry вызывает interrupt; тело записывает полученный из await IE, выполняет собственный finally, выходит. Контроллер ждёт bounded ack и подтверждает actual join. Entry до await не доказывает физического блокирования: interrupt может быть замечен сразу при входе в await. Не генерируем искусственный IE от проверки abort ради PASS.

Thread.join(Duration) с положительным остатком бюджета позволяет проверить окончание; не преобразуем истёкший интервал в join(0). Thread.startVirtualThread уже запускает работу, поэтому запись о теле создают до вызова, фактический actor фиксируют внутри тела и сопоставляют с возвращённым Thread. Если admission не подтверждён при сбое, не объявляем все потоки завершёнными.

## 3. Executor на задачу, cancellation и независимый учёт

### I07. Per-task executor не является fixed thread pool

Executors.newVirtualThreadPerTaskExecutor() запускает новый virtual Thread на каждую принятую задачу, число создаваемых потоков не имеет заданного лимита. Это не переиспользуемый fixed-size пул работников. Эквивалент по API — Executors.newThreadPerTaskExecutor(Thread.ofVirtual().factory()). Вторая форма допускает и platform factory. В pinned [Executors.java L245–269](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/util/concurrent/Executors.java#L245-L269) видна эта фабричная связь.

В R02 нужны два раздельных контроля:

- непосредственно newVirtualThreadPerTaskExecutor: две короткие задачи и отдельное продолжение CF с явным executor возвращают фактические Thread; проверяются три разные ссылки на виртуальные потоки и реальные результаты тел;
- newThreadPerTaskExecutor с собственной регистрирующей фабрикой виртуальных потоков: фабрика до возврата регистрирует незапущенный Thread и переданную ей команду Runnable, а запускает поток executor. Этот отдельный вариант позволяет владельцу независимо прерывать и ожидать реальные потоки на аварийном пути; он не является прямым вызовом newVirtualThreadPerTaskExecutor.

Pooling virtual threads технически возможен, но обычно не нужен ради экономии платформенных потоков: тогда снова появляется ограниченное число переиспользуемых worker и возникает проблема смешивания контекстов между задачами. Выбор bounded admission относится к работе и ресурсам, а не к обязательному reuse виртуального Thread. Не утверждаем, что пул виртуальных потоков запрещён API.

У каждой нормальной задачи нужно получить соответствующий результат и подтверждение фактического завершения принадлежащего ей actor. Состояние executor и его handle недостаточно для всех случаев (I09). При convenience factory, где нет предварительной instrumented регистрации Thread, тело регистрирует currentThread до работы, запись о теле создаётся до submit. Нормальные короткие задачи сопоставляют возвращённую identity с записью. Если abnormal admission остаётся неизвестным, это FAIL проверки, а не основание объявить actor отсутствующим.

### I09. Четыре разных исхода и pinned accounting hazard

Подача через submit возвращает Future. Нормальное get даёт результат; реальная ошибка задачи передаётся через ExecutionException с причиной. Для непосредственного execute необработанное исключение идёт по пути uncaught exception потока, а не через Future submit; см. [EXEC](executors.md). У одного handle есть состояния normal/failure/cancel, но они не описывают весь жизненный цикл реального тела.

Per-task executor документирует попытку прерывания исполняющего Thread при отмене submitted Future с true. cancel(false) не требует прерывания. После cancel(false) уже вошедшее тело может закончить работу и выполнить побочный эффект, хотя handle отменён. true не гарантирует завершение: реальная реакция зависит от interruption и кооперации. Для controlled normal demonstration тело получает разрешение только после наблюдения отмены и делает реальную работу; abort cleanup не должен выдавать фиктивный normal outcome. При true-сценарии сигнал разрешения остаётся закрытым, фиксируется реальный IE из await.

Различаем: terminal handle, фактический выход тела (включая его finally), termination Thread и termination executor. shutdown прекращает новые подачи и инициирует orderly shutdown, shutdownNow пытается остановить работу, а close может ждать без конечного дедлайна. После shutdown новая внешняя задача отклоняется. У владельца необходимы bounded ожидания и самостоятельный учёт actor.

**I-E: узкое описание OpenJDK jdk-21+35, commit 890adb6410dab4606a4f26a942aed02fb2f55387.** В [ThreadPerTaskExecutor.java L226–348](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/util/concurrent/ThreadPerTaskExecutor.java#L226-L348) submitted Callable оборачивается ThreadBoundFuture (подкласс FutureTask); done вызывает executor.taskComplete(thread). В taskComplete запись Thread удаляется из множества threads. FutureTask.done может быть вызван на переходе handle в cancelled, до фактического окончания тела. Поэтому в этой версии возможна показанная ниже последовательность: стрелки описывают переходы учёта Future и executor, а отдельная ветвь — фактический выход тела и завершение потока. Она не устанавливает обязательный порядок этих двух ветвей.

```mermaid
flowchart TD
    A["Тело задачи ещё выполняется"] --> B["Future переходит в CANCELLED"]
    B --> C["done → taskComplete(thread)"]
    C --> D["Thread удалён из threads"]
    D --> E["После shutdown: если set пуст, tryTerminate"]
    A --> F["Реальный body exit / Thread termination отдельно"]
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef waiting fill:#fef3c7,stroke:#b45309,color:#78350f,font-size:13px;
    class A,F initial;
    class B,C,D,E waiting;
```

В [L104–177](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/util/concurrent/ThreadPerTaskExecutor.java#L104-L177) tryTerminate использует threads.isEmpty при SHUTDOWN; shutdownNow прерывает учтённые потоки, если executor ещё не terminated, и возвращает пустой список. Отсюда **условный риск учёта**: отмена может убрать живого actor из множества, а дальнейшая остановка executor может не прервать этот actor. Это статический анализ конкретного исходника, не универсальная семантика ExecutorService и не доказательство бага на установленном update JDK. Контракт termination не следует переопределять как «любой набор Future завершён». Не требуем наблюдать преждевременное termination на runtime; не считаем пустой список shutdownNow доказательством отсутствия работы. Не переносим логику TPE drained queue на per-task executor.

Практическое следствие для принадлежащего стенду: заранее зарегистрированные actual Thread должны быть отдельно доступны для interrupt и bounded join, в том числе когда handle отменён или executor сообщил termination. При очистке владелец сначала устанавливает abort и прекращает приём задач через shutdown, затем пытается отменить незавершённые объекты результата, вызывает shutdownNow и независимо запрашивает прерывание известных живых потоков, даже если executor уже сообщает termination. Лишь затем открывает разрешения для выхода из ожиданий. После этого подтверждаем termination реальных потоков, а не только executor. Не пытаемся прерывать неизвестные или чужие Thread.

### I10. CompletableFuture не переключается на VT автоматически

Стандартный CF для Async без явного Executor использует commonPool (если он не поддерживает parallelism хотя бы2, отдельный Thread на задачу); instance defaultExecutor может быть переопределён. Переход внешней программы на virtual threads сам по себе не меняет эти правила. Non-async действия могут исполниться в потоке, завершающем stage, или другом допустимом вызывающем.

Если нужна конкретная virtual execution policy, передаём принадлежащий per-task executor в каждый необходимый async-вызов. R02 проверяет реальное продолжение CF с явно переданным executor: оно получает входное значение 67 и возвращает ссылку на исполняющий Thread, у которого проверяется isVirtual(); не выводим из имени callback, что он исполнился на virtual thread. В [FUTURE](futures.md) уже разобраны прямой executor, зависимые этапы и cancellation. CF.cancel(true) не прерывает автоматически underlying supplier даже тогда, когда он выполняется виртуальным потоком. Для прекращения реальной работы требуется собственный механизм, учёт body exit и фактического Thread.

## 4. I08. Ограничение ресурса не равно ограничению Thread

Пусть четыре задачи используют внешний ресурс ёмкостью два. Мы можем создать четыре независимых virtual threads и разрешить только двум одновременно войти в защищённую область. Для этого можно использовать Semaphore(2), если такой лимит не реализован самим ресурсом.

```java
static void work(Semaphore permits, Runnable finiteCall)
        throws InterruptedException {
    if (!permits.tryAcquire(2, TimeUnit.SECONDS)) {
        throw new IllegalStateException("resource deadline");
    }
    try {
        finiteCall.run();
    } finally {
        permits.release();
    }
}
```

В этом фрагменте finiteCall — конечная операция, разрешение на которую получено; timeout — короткий иллюстративный интервал, в реальном стенде используется остаток общего work budget. finally начинается только после успешного приобретения. Если acquire/tryAcquire прерван до выдачи разрешения или истёк тайм-аут, release не выполняется. При отмене после acquire контроллер тоже не освобождает permit за реально работающую задачу: пока та не завершила protected region, ресурс ещё занят. Semaphore не требует владения потоком на уровне API, здесь это осознанный инвариант приложения.

Контролируемый R03: все четыре тела сигнализируют о входе, любые два из них успешно приобретают разрешения и удерживают ресурс до открытия общей защёлки. Два других ещё не получили разрешения; не предполагаем порядок приобретения. Владелец по фактическим записям проверяет peak=2; затем выдаёт нормальное разрешение, получает все четыре фактических результата, подтверждает actual joins и permits=2. Не выводим порядок прохода из semaphore или очереди.

Отдельный сценарий capacity1: holder не освобождает permit до того, как contender, действительно вошедший в тело перед interruptible acquire, получит IE и завершится. У contender нет protected entry и release; holder затем освобождает свой permit. Сигнал before-acquire не доказывает, что contender успел физически заблокироваться. См. [SEM](semaphore.md): уже есть проверка логики ограниченного ресурса, здесь дополнительный контроль actual virtual actor. Не добавляем второй Semaphore, если connection pool уже обеспечивает тот же предел одновременных соединений. При необходимости отдельно ограничиваем ingress/backlog, память, rate и общий deadline. Permit limit не ограничивает число ожидающих Thread и не задаёт rate limiter.

## 5. Pinning, блокировки и диагностика

### I11. Не все операции ожидания одинаковы

| Случай | Влияние на carrier |
|---|---|
| VT исполняет CPU-код | Занимает carrier во время выполнения; это не доказательство pinning при ожидании. |
| Поддерживаемое ожидание с unmount | Carrier может обслуживать другой VT, пока первый ждёт. |
| Pinned wait | VT не может освободить carrier при ожидании; carrier тоже занят/заблокирован. |
| Иная операция, удерживающая carrier, с явной компенсацией | Реализация может попытаться предоставить дополнительные ресурсы планировщика; это не то же самое, что unmount. |

Для JDK21 официальное руководство описывает ограничение при выполнении блокирующей операции внутри synchronized region, а также при выполнении native метода или foreign function. Короткий CPU-фрагмент под monitor не доказывает вредного carrier wait. Pinning сам по себе не нарушает корректность monitor или protected invariant, но длительное/частое удержание carrier при ожидании может ограничить масштабируемость.

I-P: в pinned [VirtualThread.java L580–687](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/lang/VirtualThread.java#L580-L687) park может вернуться сразу при доступном parking permit или pending interrupt. Иначе пытается yieldContinuation; если yield не состоялся, вызывает parkOnCarrierThread, где предусмотрена JFR event instrumentation. Наличие вызова park не означает наблюдаемого физического ожидания. Отдельно [Blocker.java L35–109](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/jdk/internal/misc/Blocker.java#L35-L109) имеет явные begin/end для potentially blocking operations и условную попытку компенсации; пример callsite — [FileChannelImpl.java L232–236](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/sun/nio/ch/FileChannelImpl.java#L232-L236). Все три ссылки фиксированы на OpenJDK jdk-21+35 (commit из I09). Это узкие исходные пути, не модель каждого файлового вызова, не гарантия роста carrier pool и не эксперимент. Не утверждаем, что любое файловое I/O пинит или компенсируется; pinning и компенсация разных операций требуют раздельной диагностики.

В JDK21 для часто выполняемой critical section с потенциально долгим блокированием можно рассмотреть ReentrantLock вместо synchronized, если при этом сохраняется тот же инвариант, все обращения защищены согласованно, lock/unlock находятся в корректном try/finally. [LOCK](locks.md) объясняет контракт. Не заменяем все synchronized механически; native/foreign ограничения такая замена сама по себе не устраняет. В JDK24 monitor-related pinning изменён (I03), поэтому совет зависит от версии. Не обещаем, что ReentrantLock всегда быстрее или что все причины pinning исчезли.

### I13. Как исследовать pinning без ложных выводов

Для JDK21 [официальное руководство](https://docs.oracle.com/en/java/javase/21/core/virtual-threads.html) описывает JFR events:

| Event | Назначение и настройки JDK21 |
|---|---|
| jdk.VirtualThreadPinned | Длительность удержания carrier при pinned wait; default threshold 20 ms, событие включено по умолчанию. |
| jdk.VirtualThreadStart / jdk.VirtualThreadEnd | Начало/конец VT; по умолчанию выключены. |
| jdk.VirtualThreadSubmitFailed | Ошибка подачи виртуального потока планировщику; включено по умолчанию. |

Настройки записи, thresholds, конкретный JDK и длительность наблюдения существенны. Отсутствие событий не доказывает, что pinning не было. Для JDK21 также документируется -Djdk.tracePinnedThreads=full (полный trace с выделением соответствующих frames) или short (сокращённый вывод при pinned blocking). Руководство JDK24 сохраняет JFR и меняет объяснение pinning; точную семантику удаления/игнорирования tracePinnedThreads в24 не утверждаем.

Команда jcmd с Thread.dump_to_file (text/json) позволяет получить dump, включающий virtual threads; не обещаем все сведения традиционного thread dump о monitor/locks. Это диагностика конкретного процесса, а не portable API перечисления всех actor. В учебной практике не запускаем native/FFM, JFR, tracePinnedThreads, scheduler tuning или benchmark. Никакая R-группа не заявляет наблюдение mount, carrier identity, физического wait или pinning. Результат isVirtual не подтверждает unmount.

## 6. I12. ThreadLocal и InheritableThreadLocal в virtual threads

В Java21 virtual threads поддерживают TL/ITL. Привязка относится к фактическому логическому Thread. Если два виртуальных потока по очереди используют один carrier, из этого не следует совместная привязка. Не измеряем carrier и не опираемся на его имя.

```java
static void context()
        throws InterruptedException, ExecutionException, TimeoutException {
    ThreadLocal<Integer> local = new ThreadLocal<>();
    FutureTask<Integer> task = new FutureTask<>(() -> {
        try {
            local.set(67);
            return local.get();
        } finally {
            local.remove();
        }
    });
    Thread vt = Thread.ofVirtual().unstarted(task);
    local.set(7);
    try {
        vt.start();
        if (task.get(2, TimeUnit.SECONDS) != 67
                || !vt.join(Duration.ofSeconds(2)) || local.get() != 7) {
            throw new AssertionError();
        }
    } finally {
        local.remove();
        if (vt.isAlive()) {
            task.cancel(true);
            vt.interrupt();
            if (!vt.join(Duration.ofSeconds(2))) {
                throw new AssertionError("cleanup timeout");
            }
        }
    }
}
```

Это локальный конечный контроль одной задачи, не общий harness: фиксированные интервалы здесь не заменяют shared work/cleanup budget и независимую обработку interrupt/failure из раздела практики. На нормальном пути результат задачи67 и значение controller7 наблюдаются после соответствующего get/join. Удаление выполняется фактическим actor. В R04 отдельный same-thread post-remove probe проверяет логическое отсутствие, затем сам удаляет ассоциацию, которую мог создать get. Контроллер не читает raw map виртуального потока.

Для отдельных свежих per-task Thread исчезает причина contamination, связанная с reuse того же worker между независимыми задачами. Но в одном логическом Thread могут быть вложенные области, значение может ссылаться на общий изменяемый объект, а ссылки на Thread/значения могут пережить запрос. TL не заменяет cleanup ресурсов, nested restore, явную передачу контекста и корректную publication. Не выводим гарантированное отсутствие memory leak или конкретный объём памяти из окончания Thread.

ITL наследуется при создании Thread, а не при start. Если родитель установил A, создал unstarted virtual child с разрешённым наследованием, затем поменял на B и запустил child, тот первоначально видит A при default childValue и immutable данных. Обычный TL не наследуется; builder.inheritInheritableThreadLocals(false) отключает наследование. Default childValue может вернуть ту же ссылку, поэтому не получаем deep copy. Создание фабрики не равно созданию Thread. R04 проверяет реальные actor, creation-time A/B, opt-out и новый Thread на каждую per-task подачу. Для arbitrary CF/async boundary сохраняются явные capture/install/restore и no-context policy из [TLOCAL](thread-local.md).

Per-thread cache дорогого ресурса может быть разумным для небольшого фиксированного числа worker, но при большом числе VT способен умножить число объектов/ресурсов. Вместо этого выбираем подходящее владение ресурсом, например уже существующий connection pool, либо безопасно разделяем immutable данные. Это качественная модель, не расчёт heap или GC timing. См. JDK21 guide, разделы о thread-local variables и resource pooling.

## 7. Structured Concurrency и ScopedValue — только preview Java 21

### I14. Связанные подзадачи и область жизни

В обычном ExecutorService два связанных Future могут оказаться независимо живущими: если первая задача завершилась ошибкой, владелец должен сам выбрать, что делать со второй, дождаться её фактического выхода и обработать причины. ExecutorService.close определяет остановку executor, но не устанавливает политику «одна ошибка — отменить семью».

StructuredTaskScope в SE21 preview организует семейство связанных subtasks внутри области жизни владельца. На схеме ниже вершины обозначают владельца, две подзадачи и этапы ожидания/закрытия; стрелки показывают структуру управления, а не обязательное расписание завершения подзадач. У scope есть owner (создавший поток), по умолчанию подзадачи получают virtual threads, можно выбрать ThreadFactory через конструктор. fork принимает Callable и возвращает StructuredTaskScope.Subtask<T>, а не Future<T>. join/joinUntil/close выполняются owner. fork доступен owner или потоку, содержащемуся в scope, с соблюдением структуры и scoped bindings. Не переносим ограничения более поздних версий API на SE21.

```mermaid
flowchart TD
    A["Owner открывает scope"] --> B["Subtask A"]
    A --> C["Subtask B"]
    B --> D["Join / policy outcome"]
    C --> D
    D --> E["Close: ожидание actual exit"]
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d,font-size:13px;
    class A,B,C initial;
    class D,E active;
```

Subtask.State в Java21: UNAVAILABLE (результат ещё недоступен, в том числе при shutdown), SUCCESS, FAILED. get — получение доступного нормального результата, exception — доступной причины ошибки; не тот же контракт, что у блокирующего Future.get. При неподходящем состоянии/нарушении требования owner join возможен IllegalStateException. Владелец выполняет join после fork до обращения к результатам. Не обещаем конкретного состояния незавершённых subtasks, заканчивающихся около shutdown.

Псевдокод (не Java и не runnable):
```text
owner открывает scope с выбранной политикой
    fork A: получить данные A
    fork B: получить данные B
    join / joinUntil
    проверить исход политики
    если политика допускает результат: использовать доступные результаты
owner закрывает scope на всех путях
```

### I15. Политика ошибки и фактическое закрытие

| Политика SE21 preview | Что определяет |
|---|---|
| ShutdownOnFailure | Запоминает первую наблюдённую ошибку, вызывает shutdown, чтобы прервать незавершённые потоки и разбудить owner. После join owner вызывает throwIfFailed; только при успехе использует все необходимые результаты. |
| ShutdownOnSuccess<T> | Запоминает первый нормальный результат, вызывает shutdown остальных. После join owner получает result; если успеха нет, result сигнализирует невозможность получить результат (ошибку при наличии failure, либо отсутствие завершившихся subtasks). |

ShutdownOnSuccess не равен anyOf: anyOf может завершиться первой ошибкой. Не предсказываем победителя конкурирующих завершений или первый хронологический Throwable при одновременных отказах. Политика не обещает rollback внешней операции.

join ждёт завершения всех запущенных subtasks **или shutdown scope**. joinUntil(Instant) может выбросить TimeoutException/InterruptedException; само истечение времени ожидания не доказывает отмену или выход всех sibling. Явный shutdown доступен owner или потоку, содержащемуся в scope; запрещает новые запуски и прерывает незавершённые потоки, кроме самого вызывающего shutdown, может разбудить owner раньше окончания тел. Явный shutdown не свидетельствует об успехе всех subtasks; при all-results policy проверяют реальные успешные состояния. Не считаем успешный возврат join после shutdown подтверждением окончания каждой фактической подзадачи.

close инициирует shutdown при необходимости и ждёт окончания фактических потоков. Если owner прерывается во время закрытия, продолжает ожидание и восстанавливает interrupt status согласно SE21 API. После закрытия возможна ошибка структуры, в том числе если owner не предпринял попытку join/joinUntil после fork; это не правило, что любая неуспешная попытка join сама вызывает такую ошибку close. Эта структура упрощает владение lifetime, но close не даёт жёсткой верхней границы ожидания некооперативного тела. Timeout на joinUntil не делает закрытие гарантированно bounded. Здесь не демонстрируем зависание и не компилируем preview; анализ нарушений прогресса — в [CON-FAILURES](failures.md).

Источники: [StructuredTaskScope](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/StructuredTaskScope.html), [Subtask](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/StructuredTaskScope.Subtask.html), [ShutdownOnFailure](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/StructuredTaskScope.ShutdownOnFailure.html), [ShutdownOnSuccess](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/StructuredTaskScope.ShutdownOnSuccess.html), [Oracle Structured Concurrency guide SE21](https://docs.oracle.com/en/java/javase/21/core/structured-concurrency.html).

### I16. ScopedValue: отличие от изменяемого TL

ScopedValue в SE21 preview позволяет связывать значение с динамически ограниченной областью вызова; вложенная область может переопределить привязку, после выхода снова видна внешняя. Привязку не меняют произвольным set так, как TL. API поддерживает конкретное наследование scoped bindings через structured task scope при соблюдении его правил; не обещает перенос через любой executor, CF, callback или общий пул. Неизменность привязки не делает сам value глубоко неизменяемым. См. [ScopedValue SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/ScopedValue.html) и [TLOCAL](thread-local.md). Это сравнение, не рекомендация смешивать preview и stable API в текущей сборке.

## Практика, владение и пределы проверки

Интегрирован [один самостоятельный пример с инструкцией запуска](../../examples/concurrency/virtual-threads/README.md). Здесь критерии R/H; фактические результаты проверок фиксируются на точный HEAD.

| Группа | Проверяемый контракт |
|---|---|
| R01 | Реальные незапущенные платформенный и виртуальный потоки, проверка currentThread и isVirtual, daemon/name/priority, прямой run виртуального потока без входа в тело, однократный start. Отдельно startVirtualThread, фактическое InterruptedException, finally и завершение потока. |
| R02 | Непосредственный newVirtualThreadPerTaskExecutor: две задачи и явное продолжение CF на трёх разных виртуальных потоках. Отдельно регистрирующая фабрика: нормальный результат 67, фактическая ошибка, продолжение тела после cancel(false) и выдачи разрешения, cancel(true) с реальным InterruptedException, finally, подтверждённое завершение, shutdown и отказ новой подаче. Воспроизведение I-E не требуется. |
| R03 | Четыре разных виртуальных потока при ёмкости 2: два разрешения удерживаются одновременно, максимальное число допущенных задач равно 2, все результаты получены и оба разрешения возвращены. Отдельно ёмкость 1: претендент получает реальный InterruptedException до приобретения, не вызывает release, затем владелец возвращает своё разрешение. |
| R04 | Два разных виртуальных потока устанавливают 67 и 68 через общий ключ TL, значение 7 контроллера не меняется. Каждый поток сам удаляет привязку и проверяет значение по умолчанию, затем удаляет пробную запись. Отдельно наследование A при создании потока до изменения родительского значения на B, отключение наследования и две последовательные подачи на разные виртуальные потоки. |

В каждом независимом fixture общий work budget8s и отдельный cleanup budget3s через монотонную разность System.nanoTime. Timed get, latch, awaitTermination, Thread.join(Duration) используют положительный остаток соответствующего бюджета, не отдельные полные интервалы на каждого. Controller не выполняет неограниченный get/join/close. Не используем sleep или polling Thread.State для доказательства порядка. В коротких inline фрагментах выше только ограниченные проверки свойств; полный harness обязан соблюдать общий бюджет, независимую очистку и failure policy.

Владелец регистрирует запись о теле до подачи, а конкретный Thread до запуска, если фабрика позволяет это сделать. Публичный submit возвращает Future после подачи, поэтому именно возвращённый объект результата регистрируется отдельно. Владелец раздельно учитывает вход, finally, выход тела, его результат/ошибку и терминальное состояние Future. Для immediate-start/convenience API actual actor записывается внутри тела до работы, сверяется с возвращённым Thread/результатом; неизвестное abnormal admission не считается доказанным отсутствием. CF internal Runnable не обязательно равен handle. Never-started actor отличаем от фактически запущенного, не join NEW и не считаем его terminated. Все started Thread должны действительно окончиться, даже если daemon или executor уже сообщает termination.

На аварийном пути:
1. Установить abort до permission release, прекратить новую работу. Тело проверяет abort перед разрешённым побочным эффектом; non-business hold для actual IE не открывается.
2. Вызвать shutdown собственного executor, попытаться отменить известные незавершённые объекты результата в обратном порядке регистрации, затем вызвать shutdownNow. Независимо от состояния executor запросить прерывание известных живых потоков (I-E). Только после этого открыть зарегистрированные разрешения для выхода из ожиданий. Стенд не требует сопоставления списка shutdownNow с реестром команд и не выводит отсутствие работы из пустого списка.
3. Подтвердить bounded executor termination, перечитать реестр actor и проверить actual bounded joins всех started. Если actor/admission/handle не урегулирован или termination не подтверждён, FAIL. Не делать синтетическое body completion, permit release или TL remove из контроллера.
4. Сохранить первичную ошибку и добавить независимую реальную ошибку тела только один раз, даже если отменённый Future скрывает её. В частном стенде исключение, полученное через get, сопоставляется с записью о теле конкретной задачи по идентичности обёртки или непосредственной причины. Для собственного заведомо завершённого CF без obtrude и внешних писателей предусмотрено дополнительное сопоставление CompletionException из join с причиной ExecutionException, поскольку get может раскрыть обёртку. Сверка предшествует контрольной проверке после ожидания; если прерывание или дедлайн становятся первичной ошибкой, уже полученное исключение сохраняется как suppressed. Отмена и тайм-аут сами по себе не подтверждают получение ошибки тела. Не дедуплицируем по тексту или произвольной цепочке причин, не создаём self-suppression. Дополнительная сверка CF предусмотрена кодом стенда, но отдельного эксперимента с ошибкой CF в H05 нет. Протокол VirtualThreadProbe связывает stop с actual owner до конкретного interrupt, cancel(true) известного Future или shutdownNow; CF cancel сам не прерывает тело. Размеченные await/tryAcquire с закрытым набором источников дают точный ожидаемый IE; независимый ранее полученный и неизвестный IE сохраняются (unknown attribution явно). R01/R03 и R02 true-cancel сохраняют отдельные фактические подтверждения обычного прерывания. Дополнительные raw/factory/convenience controls проверяют owner release, primary и 0/1/1 suppressed, actual termination и handle settlement; не устанавливают универсальную причинность по флагу, carrier или времени.
5. Проверять pending interrupt контроллера перед и после ожиданий, включая fast path, и после последнего ожидания. Cleanup фиксирует/временно очищает, делает ограниченные независимые попытки в том же бюджете и восстанавливает флаг. Никакого daemon exit как PASS; внешний watchdog только обнаруживает отказ, не гарантирует hard deadline.

H01–06 отдельно проверяют частный стенд: H01 — установленный флаг перед контрольной точкой и получением готового результата; H02 — флаг перед получением результата и join завершённого потока; H03 — живой виртуальный поток на неоткрываемой защёлке, фактическое InterruptedException, finally и восстановление флага контроллера, установленного на входе в очистку; H04 — позднее прерывание после последнего join; H05 — два сценария: исходная ошибка получена через get без дублирования, а скрытая после cancel(false) ошибка тела добавлена к независимой первичной ровно один раз после самостоятельного прерывания потока, его finally и завершения. H06 — живой участник наблюдает abort через реальный InterruptedException или отдельное кооперативное исключение Abort, не выполняет бизнес-действие и выполняет finally; зарегистрированный FutureTask никогда не запущенного виртуального потока отменяется, Thread остаётся NEW, входов в тело и очисток нет. H06 не проверяет идентичность извлечённой из очереди задачи. Не имитируем IE или успешный business outcome. Нет физического wait, scheduler/GC/heap/benchmark/pinning oracle, native/preview compilation, общего изменения commonPool. N0, новых отдельных упражнений и изменений legacy нет. F03/BARRIER N1 остаются отложенными для общего аудита Concurrency.

## Источники и карта покрытия

Стабильный контракт: [Thread SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Thread.html), [Thread.Builder](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Thread.Builder.html), [Executors](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Executors.html), [ExecutorService](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ExecutorService.html), [Future](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Future.html), [CompletableFuture](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/CompletableFuture.html), [Semaphore](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Semaphore.html), [ThreadLocal](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/ThreadLocal.html), [InheritableThreadLocal](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/InheritableThreadLocal.html), [JLS §17.4.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html#jls-17.4.5).

[План CON-VIRTUAL](../../docs/plans/CON-VIRTUAL.md) содержит полные loci источников и ограничения доступа. [Baeldung](https://www.baeldung.com/java-virtual-thread-vs-thread), [Chernyshov](https://viacheslavchernyshov.github.io/java-interview-questions-and-answers/questions/09-multithreading/22-what-are-virtual-threads-in-java-21/), [alxkm](https://github.com/alxkm/java-concurrency-interview/blob/main/questions/11-virtual-threads.md) помогают определить вопросы, но не являются нормативными; не принимаем их фиксированные оценки стека/worker, универсальное unmount или перенос поздних preview API в Java21. Прямой доступ JEP/JBS ограничен на G1, официальные альтернативы указаны выше; B/C mutable, registry gaps сохраняются, no prevalence. I-P/I-E только выбранные pinned paths; внутренний scheduler/continuations, [FAILURES](failures.md), framework migration, benchmark и статус SC/SV вне SE21 за пределами темы.

> [!note]- Карта соответствия VT01–49
> P0 — обязательное самостоятельное объяснение, P1 — существенная граница, P2 — специальные вопросы. Ссылка на практику не означает её выполнение.

>
> | ID | Приоритет | Место |
> |---|---|---|
> | VT01 | P0 | I01 |
> | VT02 | P0 | I01 |
> | VT03 | P0 | I02 |
> | VT04 | P0 | I02/I08 |
> | VT05 | P1 | I02 |
> | VT06 | P0 | I03 |
> | VT07 | P0 | I04 |
> | VT08 | P0 | I04 |
> | VT09 | P0 | I04 |
> | VT10 | P0 | I05 |
> | VT11 | P1 | I05 |
> | VT12 | P1 | I04/I12 |
> | VT13 | P0 | I06 |
> | VT14 | P0 | I06 |
> | VT15 | P0 | I07 |
> | VT16 | P0 | I07 |
> | VT17 | P0 | I07/I08 |
> | VT18 | P0 | I09 |
> | VT19 | P0 | I09 |
> | VT20 | P0 | I09 |
> | VT21 | P0 | I09 |
> | VT22 | P0 | I10 |
> | VT23 | P0 | I10 |
> | VT24 | P0 | I08 |
> | VT25 | P0 | I08 |
> | VT26 | P0 | I08 |
> | VT27 | P0 | I11 |
> | VT28 | P0 | I11 |
> | VT29 | P0 | I11 |
> | VT30 | P0 | I11 |
> | VT31 | P0 | I03/I11 |
> | VT32 | P0 | I13 |
> | VT33 | P1 | I13 |
> | VT34 | P0 | I12 |
> | VT35 | P0 | I12 |
> | VT36 | P0 | I12 |
> | VT37 | P0 | I12 |
> | VT38 | P0 | I14 |
> | VT39 | P0 | I14 |
> | VT40 | P0 | I15 |
> | VT41 | P0 | I15 |
> | VT42 | P0 | I15 |
> | VT43 | P0 | I15 |
> | VT44 | P0 | I14/I15 |
> | VT45 | P1 | I16 |
> | VT46 | P0 | I09/Практика |
> | VT47 | P0 | Практика |
> | VT48 | P2 | I11/I13/Границы |
> | VT49 | P2 | I03/I16/Границы |
