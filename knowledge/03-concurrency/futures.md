# Future и CompletableFuture

Java SE 21. Future — объект, через который можно наблюдать исход вычисления, получить значение или запросить отмену. CompletableFuture (далее CF) дополнительно позволяет строить граф зависимых вычислений: результат одного этапа запускает преобразование, объединение или обработку ошибки другого.

Важно различать **завершение объекта результата и завершение реальной работы**. Например, ответ клиенту уже может считаться просроченным, пока выполнявшая запрос задача ещё обращается к базе данных. Сам по себе Future не владеет всеми последствиями вычисления.

Предпосылки: [ExecutorService и ThreadPoolExecutor](executors.md), [потоки и interruption](threads.md), [Java Memory Model](java-memory-model.md), [BlockingQueue](blocking-queues.md). Здесь не повторяем правила настройки пулов. В примерах используются Java 21, импорт java.util.concurrent.* и, где необходимо, java.util.concurrent.atomic.AtomicInteger. Короткие фрагменты с ручными завершениями — локальные проверки графа без фоновой работы, а сценарии с удерживаемыми worker описаны аналитически до интеграции исполняемого примера.

## 1. Типы и получение результата

### I01. Задача, handle и этап

| Тип | Что представляет |
|---|---|
| Runnable | Действие без возвращаемого значения; run не объявляет checked exception. |
| Callable<T> | Вычисление с результатом T; call может выбросить Exception. |
| Future<T> | Интерфейс наблюдения результата, статуса и запроса отмены; не предоставляет run или композицию. |
| FutureTask<T> | Реализация RunnableFuture<T>, то есть одновременно Runnable и Future. Оборачивает Callable либо Runnable с заданным результатом. |
| CompletionStage<T> | Этап графа, к завершению которого привязаны другие этапы. Не обязательно сам является Future. |
| CompletableFuture<T> | Реализует Future и CompletionStage; может быть завершён как вычислением, так и явно владельцем без какого-либо worker. |

FutureTask после создания ещё не выполняется. Нужно вызвать run либо передать его исполнителю. Например, вызывающий поток дважды вызывает run у одного объекта task, тело которого заведомо короткое:

```java
AtomicInteger calls = new AtomicInteger();
FutureTask<Integer> task = new FutureTask<>(() -> {
    calls.incrementAndGet();
    return 67;
});
task.run();
task.run();
if (calls.get() != 1 || task.resultNow() != 67) {
    throw new AssertionError();
}
```

У обычного FutureTask повторный run после нормального завершения или отмены не запускает вычисление заново. Это не два submit независимых задач. Защищённый метод runAndReset — специальная возможность подклассов, позволяющая выполнить вычисление без установки результата и вернуть объект в начальное состояние при успешном сбросе; не обычный способ повторного запуска Future.

CF можно создать без задачи: new CompletableFuture<Integer>() создаёт незавершённый handle, который владелец потом завершит. Сам факт создания не запускает поток.

### I02. Состояние Future

isDone означает терминальный исход handle: успех, ошибка или отмена. isCancelled отличает отмену. Начиная с Java 19 доступны Future.State, resultNow и exceptionNow. RUNNING означает незавершённость, в том числе если задача ещё даже не была запущена.

Таблица для стабильного состояния обычного Future; последний столбец относится к CF. Методы now не ждут результата. Для успешного значения null этот null является результатом, а не отсутствием результата.

| state() | isDone | isCancelled | resultNow() | exceptionNow() | CF.getNow(fallback) |
|---|---|---|---|---|---|
| RUNNING | false | false | IllegalStateException | IllegalStateException | fallback |
| SUCCESS | true | false | значение, в том числе null | IllegalStateException | значение, в том числе null |
| FAILED | true | false | IllegalStateException | причина ошибки | CompletionException |
| CANCELLED | true | true | IllegalStateException | IllegalStateException | CancellationException |

Столбцы описывают один устойчивый исход, а не атомарный снимок нескольких вызовов. CF, завершённый исключительно с CompletionException, имеет FAILED; зависимый этап от отменённого источника может иметь именно такой исход, а не собственную отмену.

```java
CompletableFuture<Integer> pending = new CompletableFuture<>();
if (pending.state() != Future.State.RUNNING
        || pending.getNow(67) != 67 || pending.isDone()) {
    throw new AssertionError();
}
pending.complete(null);
if (pending.resultNow() != null || pending.getNow(67) != null) {
    throw new AssertionError();
}
```

Fallback из getNow не изменяет объект. Если вычисление завершено ошибкой или отменено, этот fallback не подменяет исключение. Для Java 8 методов Future.state/resultNow/exceptionNow ещё нет.

### I03. get, join и исключения

| Метод | Что происходит, если результата пока нет | Успех | Ошибка вычисления | Отмена самого handle |
|---|---|---|---|---|
| Future.get() | Может ждать; InterruptedException при прерывании ожидающего | T | ExecutionException | CancellationException |
| Future.get(timeout, unit) | Ограниченное ожидание; TimeoutException или InterruptedException | T | ExecutionException | CancellationException |
| CF.join() | Может ждать; в сигнатуре нет checked InterruptedException/ExecutionException/TimeoutException | T | CompletionException | CancellationException |
| CF.getNow(default) | Не ждёт, возвращает default | T | CompletionException | CancellationException |

ExecutionException — checked-обёртка, CompletionException — unchecked-обёртка, CancellationException — unchecked-исключение. Если CF завершён с CompletionException, то get выбрасывает ExecutionException с той же причиной, которую содержит эта CompletionException; join/getNow выбрасывают CompletionException непосредственно. В изолированном случае с исходным RuntimeException sentinel проверяют getCause, а не текст сообщения. Не предполагаем одинаковую цепочку произвольных пользовательских обёрток у всех реализаций Future.

InterruptedException сообщает об interruption **ожидающего**, а не об остановке вычисления. При обработке либо передают исключение выше, либо восстанавливают флаг на соответствующей границе. Нулевой интервал timed get допустим для проверки доступного результата; если результата нет, ожидание может закончиться TimeoutException. Тайм-аут не отменяет вычисление. join CF не является Thread.join и не подтверждает завершение потока. Отсутствие checked IE в сигнатуре join не даёт общего контракта о приоритете interrupt-флага на всех путях. В проверочных графах ниже join разрешён лишь на заведомо завершённых handles без внешних писателей и obtrude; для общего ожидания используется timed get.

Отдельно различаем прямой TimeoutException от ожидания и ExecutionException с причиной TimeoutException, если само вычисление завершено такой ошибкой (см. I16). У dependent CF с CompletionException(CancellationException) получение результата может дать обёрнутую отмену, а не прямую CancellationException.

## 2. Публикация результата

### I04. Два направления happens-before

Контракт ExecutorService связывает действия submitter до подачи задачи с действиями её тела. Future связывает действия асинхронного вычисления с действиями после соответствующего Future.get в другом потоке. Пример с обычным полем input=67, прочитанным заранее запущенным worker, и обычным полем output=68, записанным до возврата из тела, разобран и фактически проверяется в [EXEC, I04/R04](executors.md). Вызывающий читает output после успешного get именно этой задачи. Для этой модели отдельный volatile для каждого поля не требуется.

На схеме участвуют два потока и handle, соответствующий задаче. Стрелки внутри потока означают порядок действий, между потоками — подписанные гарантии HB, не передачу права собственности на объект.

```mermaid
flowchart TD
    A["Submitter: записывает input=67"] --> B["submit"]
    B -->|"HB подачи"| C["Worker: читает input, пишет output=68"]
    C --> D["Возвращает 67"]
    D -->|"HB соответствующего get"| E["Submitter: получает 67, читает output"]
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d,font-size:13px;
    class A,B initial;
    class C,D,E active;
```

После submit вызывающий может записать input=100; исходное отношение HB эту позднюю запись с чтением worker не упорядочивает. Если владелец вручную завершил CF значением 67 раньше, чем реальный supplier записал output, получение 67 не доказывает даже выполнения supplier, тем более публикацию его будущих записей. Аналогично не следует переносить гарантию get на произвольное чтение state, на истёкший тайм-аут, на отмену или на получение другого handle. Это не утверждение об отсутствии всех возможных внутренних связей реализации. Основание гарантии — API и [JMM](java-memory-model.md), а не результат одного запуска.

## 3. Отмена и владение

### I05. FutureTask: отмена до и после входа в тело

Future.cancel(mayInterruptIfRunning) запрашивает отмену. Если успешно отменена ещё не начатая задача, она не должна выполняться. Возвращаемый boolean интерфейса не заменяет isCancelled для проверки итогового статуса.

```java
AtomicInteger entries = new AtomicInteger();
FutureTask<Integer> beforeStart = new FutureTask<>(() -> {
    entries.incrementAndGet();
    return 67;
});
if (!beforeStart.cancel(false)) {
    throw new AssertionError();
}
beforeStart.run();
if (!beforeStart.isCancelled() || entries.get() != 0) {
    throw new AssertionError();
}
```

Для уже выполняющейся задачи false допускает продолжение работы, хотя результат handle уже недоступен. true позволяет попытаться прервать известный выполняющий поток. Прерывание — кооперативный запрос, не принудительное уничтожение потока. Обычная завершившаяся или завершённая с ошибкой задача не становится отменённой задним числом; в конкурентной гонке отмены и завершения не обещаем конкретного победителя.

Контролируемый сценарий для FutureTask: владелец создаёт raw worker, внутри Callable отмечается фактический вход, затем worker ожидает разрешение с ограниченным временем. Владелец ждёт входа и вызывает cancel(false), проверяет отмену и отсутствие нормального бизнес-завершения до выдачи разрешения. После нормального разрешения тело выполняет побочный эффект и выходит, а владелец подтверждает действительное окончание потока. В независимом сценарии cancel(true) разрешение не выдаётся: реальный InterruptedException из interruptible await (в том числе при уже установленном флаге) фиксируется телом до выхода; нельзя подменять его исключением, искусственно созданным контроллером. Наблюдение входа в тело не доказывает, что поток физически успел перейти в состояние WAITING.

FutureTask.done вызывается при переходе в done, в том числе при отмене. Этот hook может сработать до окончания тела; счётчик done не равен счётчику остановленных worker. Специальный runAndReset описан в I01.

### I06. CompletableFuture — завершение обещания

CF предоставляет complete(value), completeExceptionally(error) и cancel. Обычные попытки завершения одного незавершённого объекта конкурируют за один терминальный исход. Успешный complete/completeExceptionally возвращает true, если именно он установил исход; повторная попытка обычным методом не заменяет установленное значение или ошибку. Повторный cancel уже отменённого CF может вернуть true — это не новый переход состояния.

```java
CompletableFuture<Integer> promise = new CompletableFuture<>();
if (!promise.complete(67)
        || promise.complete(100)
        || promise.completeExceptionally(new IllegalStateException())
        || promise.cancel(true)
        || promise.resultNow() != 67) {
    throw new AssertionError();
}
```

В CF cancel по смыслу задаёт исключительное завершение с CancellationException. Параметр mayInterruptIfRunning **не управляет interruption supplier**. Это отличие от FutureTask: CF не обязан владеть вычисляющим потоком.

Пусть supplier уже фактически вошёл в тело на принадлежащем владельцу executor и ждёт разрешения. Владелец вызывает cf.cancel(true). Сам handle отменён, но разрешение по-прежнему закрыто; работа ещё не дала результат. Когда владелец в нормальной фазе выдаёт разрешение, supplier может выполнить побочный эффект и выйти, несмотря на отменённый CF. Возвращённое им значение не восстанавливает отменённый handle. Для доказательства продолжения нужно отдельно наблюдать фактический результат тела/побочный эффект и termination worker после остановки принадлежащего пула. Ручной complete или наличие Future не доказывают запуск supplier. Если отмена была до его входа, не предполагаем универсально, что тело обязательно начнётся.

### I07. Что отменяется в графе

У ordinary success-dependent этапа отмена источника приводит к исключительному завершению (CompletionException с причиной CancellationException). Обработчик ошибок может преобразовать отмену в fallback, если это разрешает политика приложения. Отмена downstream-этапа не является командой автоматически отменить источник или соседние этапы. allOf/anyOf также не управляют жизненным циклом всех исходных задач.

```java
CompletableFuture<Integer> root = new CompletableFuture<>();
CompletableFuture<Integer> dependent = root.thenApply(n -> n + 1);
dependent.cancel(true);
if (root.isDone()) {
    throw new AssertionError();
}
root.complete(67);
if (root.resultNow() != 67 || !dependent.isCancelled()) {
    throw new AssertionError();
}
```

В этой проверке только один владелец, manual root и dependent, ни одного worker. На практике несколько клиентов могут ждать один и тот же CF. Отмена или тайм-аут одного клиента не должны без согласования завершать общий объект результата для всех остальных. Клиенту можно дать отдельный handle (см. I17), а владельцу реальной работы — явную политику остановки, например отмену отдельного FutureTask и кооперативный abort. Ни один handle не делает автоматически rollback записи в БД.

## 4. Создание этапов и выбор потока

### I08. Создание или выполнение

| Метод CF | Значение и действие |
|---|---|
| new CompletableFuture<T>() | Незавершённый объект; работу должен организовать владелец. |
| completedFuture(value) / failedFuture(error) | Уже завершённый CF с результатом или ошибкой. |
| completedStage(value) / failedStage(error) | Уже завершённый CompletionStage с ограниченным набором операций. |
| supplyAsync(Supplier<T>, executor) | Организует вызов Supplier, результатом этапа является возвращённое T. |
| runAsync(Runnable, executor) | Организует действие; при успехе CompletableFuture<Void> завершён с null. |

completedStage/failedStage/failedFuture появились в Java 9. У Supplier.get, как и у Runnable.run, нет объявленного checked Exception. Для вызова Callable из supplier необходимо явно обработать checked exception (в том числе interruption) или адаптировать её без потери причины; не возвращать null ради сокрытия ошибки. Async-варианты без аргумента executor используют правила default execution facility.

### I09. Как выбирается исполнитель

У CompletionStage три семейства: обычный метод, Async без аргумента и Async с явным Executor. Зависимость задаёт момент, когда действие становится допустимым, а не обязательно поток исполнения.

- Обычные методы CF могут выполнить callback в потоке, завершающем источник, или в другом потоке, участвующем в вызове завершения. Не полагаемся на конкретную идентичность, в том числе при регистрации после завершения.
- Async без явного Executor у стандартного CF использует ForkJoinPool.commonPool, а если тот не поддерживает parallelism хотя бы 2 — для каждого такого действия используется новый Thread. У нестатических методов подкласс может переопределить defaultExecutor. Это правило CF, не универсальный контракт CompletionStage.
- Async с Executor передаёт исполнение заданному объекту. Такой executor вправе исполнить Runnable прямо в вызывающем потоке.

```java
Executor direct = Runnable::run;
Thread caller = Thread.currentThread();
CompletableFuture<Integer> inline = CompletableFuture
        .completedFuture(67)
        .thenApplyAsync(n -> {
            if (Thread.currentThread() != caller) {
                throw new AssertionError();
            }
            return n + 1;
        }, direct);
if (inline.resultNow() != 68) {
    throw new AssertionError();
}
```

Здесь source уже завершён, только один вызывающий и прямой исполнитель. Наличие Async не гарантирует другой поток. Если вместо direct владелец передал собственный предварительно запущенный pool, проверки действительных Thread внутри supplyAsync и thenApplyAsync относятся к этому пулу; передавать pool надо в каждый нужный async-вызов. Последующий thenApplyAsync без второго аргумента не обязан наследовать executor исходного supplyAsync.

Собственный ограниченный пул полезен для отделения блокирующей работы от иных нагрузок. Не делаем из commonPool или суффикса Async гарантию параллельного запуска, передачи ThreadLocal, порядка или latency; внутреннее устройство ForkJoinPool и виртуальных потоков — отдельные темы.

### I10. Отказ executor

При создании или запуске dependent этапа исполнителю может быть отказано в приёме команды. Путь наблюдения зависит от API и момента подачи: нельзя обещать, что любой async factory непременно вернёт CF с ошибкой, а не выбросит исключение, или что любое исключение возникает именно при регистрации. Молчаливое отбрасывание команды исполнителем может оставить ожидающий handle без результата.

Для проверяемых сценариев выбирается принадлежащий владельцу ограниченный executor с явной AbortPolicy; ошибки подачи и уже полученные handles учитываются отдельно. [EXEC](executors.md) объясняет отказ и потерянные обёртки. У supplyAsync передаваемый исполнителю Runnable не обязан быть тем же объектом, что возвращённый CF; нельзя искать в returned-list от shutdownNow идентичность с CF без собственной установленной связи.

## 5. Композиция графа

### I11. thenApply и thenCompose

thenApply принимает функцию T→U и преобразует нормальный результат. Если U сам CF<V>, получится вложенный результат CF<CF<V>>. thenCompose принимает функцию T→CompletionStage<U> и связывает результат нового этапа с исходом возвращённого функцией этапа. Он не запускает отдельный поток автоматически.

Ручной граф: source и inner принадлежат одному владельцу. Callback возвращает уже существующий inner; нет вычислительных потоков.

```java
CompletableFuture<Integer> source = new CompletableFuture<>();
CompletableFuture<Integer> inner = new CompletableFuture<>();
CompletableFuture<CompletableFuture<Integer>> nested =
        source.thenApply(n -> inner);
CompletableFuture<Integer> flat = source.thenCompose(n -> inner);
source.complete(67);
if (nested.resultNow() != inner || flat.isDone()) {
    throw new AssertionError();
}
inner.complete(68);
if (nested.resultNow().resultNow() != 68 || flat.resultNow() != 68) {
    throw new AssertionError();
}
```

nested уже имеет результат — ссылку на пока незавершённый inner; flat ждёт его исхода. После inner.complete(68) оба позволяют получить 68, но типы и промежуточные состояния разные. Если функция возвращает этап асинхронного запроса, thenCompose позволяет избежать ожидания join внутри callback. При ошибке исходного этапа обычная success-функция не вызывается; ошибка передаётся dependent. Функция compose должна возвращать допустимый ненулевой этап, а не null.

### I12. Два источника и независимые ветви

| Семейство | Аргументы callback | Результат |
|---|---|---|
| thenApply | значение T | U |
| thenAccept | значение T | Void |
| thenRun | нет аргументов | Void |
| thenCombine | два значения | U |
| thenAcceptBoth | два значения | Void |
| runAfterBoth | нет аргументов | Void |

Both-семейство срабатывает на нормальном завершении обоих источников. thenCombine сам не запускает эти источники и не гарантирует, что они вычислялись параллельно.

```java
CompletableFuture<Integer> a = new CompletableFuture<>();
CompletableFuture<Integer> b = new CompletableFuture<>();
CompletableFuture<Integer> combined = a.thenCombine(b, Integer::sum);
AtomicInteger value = new AtomicInteger();
AtomicInteger observedRuns = new AtomicInteger();
CompletableFuture<Void> accepted = combined.thenAccept(value::set);
CompletableFuture<Void> ran = combined.thenRun(observedRuns::incrementAndGet);
a.complete(67);
if (combined.isDone()) {
    throw new AssertionError();
}
b.complete(7);
if (combined.resultNow() != 74 || accepted.resultNow() != null
        || ran.resultNow() != null || value.get() != 74
        || observedRuns.get() != 1) {
    throw new AssertionError();
}
```

На схеме A и B — два независимых корня, C — объединение, D и E — независимые продолжения C. Стрелка означает зависимость запуска обычного успешного callback от нормального исхода предыдущего этапа, а не фиксированный порядок выполнения соседей.

```mermaid
flowchart TD
    A["A: 67"] --> C["C: thenCombine = 74"]
    B["B: 7"] --> C
    C --> D["thenAccept: значение"]
    C --> E["thenRun: действие"]
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d,font-size:13px;
    class A,B initial;
    class C,D,E active;
```

Две регистрации thenApply на одном source — соседние ветви, а не последовательная цепочка. Если необходимо, чтобы второе действие зависело от первого, нужно регистрировать его на результате первого.

### I13. Both и either при ошибках

У both-зависимости обычная функция требует нормальных результатов обоих источников. Если оба завершились ошибкой, зависимая CompletionException может соответствовать **любой** из двух причин. Нельзя обещать первую хронологическую ошибку или немедленное fail-fast завершение. У controlled manual-графа проверяется допустимое множество причин, а не победитель гонки.

applyToEither преобразует значение одного нормально завершившегося источника; acceptEither потребляет значение, runAfterEither запускает действие без значения. Если первый источник нормально завершён при ещё незавершённом втором, можно проверить нормальный результат на этом контролируемом случае. Второй затем завершает владелец. Если один источник завершился ошибкой, а другой нормально, общий контракт CompletionStage не обещает нормальный исход dependent: допустимы нормальный или исключительный исход. Если оба источника завершились исключениями, конкретная причина исключительного завершения также не определена общим контрактом. Поэтому either — не готовый протокол «первый успешный несмотря на ошибки». У уже завершённых одновременно источников и при гонке не определяем победителя по времени регистрации.

### I14. allOf и anyOf

| Операция | Тип | Контракт при обычном использовании без внешнего завершения aggregate |
|---|---|---|
| allOf(a,b,...) | CompletableFuture<Void> | После завершения всех входных handles; при исключительном входе исключительный исход. |
| anyOf(a,b,...) | CompletableFuture<Object> | Исход одного завершившегося входа, нормальный или исключительный. |

allOf не возвращает список результатов, не останавливает задачи и не доказывает фактическое окончание работы. Если один handle уже ошибочный, а второй ещё незавершён, aggregate ждёт второго; нет гарантии немедленного fail-fast. После завершения обоих при успехе значения извлекают из исходных handles в явно выбранном порядке.

```java
CompletableFuture<Integer> left = CompletableFuture.completedFuture(67);
CompletableFuture<Integer> right = CompletableFuture.completedFuture(7);
CompletableFuture<Void> all = CompletableFuture.allOf(left, right);
all.resultNow(); // aggregate успешен; результат Void = null
java.util.List<Integer> values = java.util.List.of(
        left.resultNow(), right.resultNow());
if (!values.equals(java.util.List.of(67, 7))) {
    throw new AssertionError();
}
```

Для null-результатов нужна коллекция, допускающая null (List.of в этом конкретном примере подходит, поскольку результаты ненулевые). Для большого списка после успешного aggregate в закрытой модели владения можно собрать typed list из исходных resultNow. При ошибке aggregate следует отдельно классифицировать каждый вход: state/resultNow/exceptionNow, CancellationException при прямой отмене и ExecutionException/CompletionException при соответствующем получении ошибки. Не скрываем ошибочные или отменённые элементы под общим fallback и не предполагаем конкретную причину из нескольких отказов.

anyOf не ищет первый успех. В ручном сценарии A завершается ошибкой, пока B ещё не завершён: anyOf получает ошибку, а B остаётся незавершённым до явного действия владельца. Отмена aggregate не является автоматической отменой B. При конкурентных завершениях нет обещания точного победителя.

Границы пустого ввода: allOf() завершён успешно с null; anyOf() создаёт незавершённый CF, который можно явно завершить или отменить. Нельзя делать на нём неограниченный join. Для null вместо массива или отдельного элемента allOf/anyOf выбрасывают NullPointerException. Эти случаи проверяются изолированно.

Если требуется первый **успешный** ответ, владелец должен явно учитывать успехи и отказы: первый допустимый успех завершает общий ответ, все отказы приводят к оговорённой ошибке, пустой вход имеет отдельный контракт. Политика остановки проигравших принадлежит владельцу работы и должна быть кооперативной. Для задач Callable у ExecutorService есть invokeAny с соответствующим контрактом, но он не равен anyOf (см. [EXEC](executors.md)). Не строим здесь новый framework повторов/hedging.

## 6. Восстановление и наблюдение ошибок

### I15. exceptionally, handle, whenComplete

| Метод | Когда вызывается | Что становится результатом dependent |
|---|---|---|
| exceptionally(Function<Throwable,T>) | Только исключительный исход | Замена T, если callback успешно вернул значение; иначе ошибка callback. |
| handle(BiFunction<T,Throwable,U>) | Нормальный или исключительный исход | Новое U или ошибка callback. |
| whenComplete(BiConsumer<T,Throwable>) | Нормальный или исключительный исход | Исход источника при нормальном callback; ошибка callback при успешном источнике. |

В handle и whenComplete проверяют exception, а не value==null: успешный результат вполне может быть null. exceptionally может обработать и отмену, но не следует превращать её в успех бизнеса без осознанного решения. Если источник уже исключителен и whenComplete тоже выбрасывает исключение, согласно CompletionStage предпочтение отдаётся исходной ошибке; количество suppressed исключений не является обещанием этого контракта. Ошибка callback завершает его dependent, а исходный источник не переписывает.

```java
RuntimeException sentinel = new IllegalStateException("source");
RuntimeException observerError = new IllegalArgumentException("observer");
CompletableFuture<Integer> bad = CompletableFuture.failedFuture(sentinel);
CompletableFuture<Integer> recovered = bad.exceptionally(ex -> 67);
CompletableFuture<String> observedNull =
        CompletableFuture.<Integer>completedFuture(null)
                .handle((value, error) -> error == null ? "ok" : "failed");
CompletableFuture<Integer> observed = bad.whenComplete((v, ex) -> {
    throw observerError;
});
if (recovered.resultNow() != 67 || !observedNull.resultNow().equals("ok")
        || observed.exceptionNow() != sentinel) {
    throw new AssertionError();
}
```

Обычный whenComplete с callback, который ничего не выбрасывает, не исправляет ошибку. Если callback выбрасывает observerError на успешном source, dependent становится исключительным; исходный source остаётся успешным. Точный sentinel проверяем в изолированных графах без obtrude и произвольных пользовательских wrapper.

В Java 12 добавлены exceptionallyAsync и exceptionallyCompose с соответствующими async-вариантами. Если восстановление возвращает CompletionStage<T>, exceptionallyCompose связывает итог с этим этапом, а не заставляет блокировать callback в ожидании. Например, источник failed, функция возвращает ещё pending manual fallback, dependent ждёт его завершения и затем получает value. Успешный источник не вызывает recovery. Для handle/whenComplete также существуют Async-варианты с выбором executor как в I09.

Нужно наблюдать **возвращённый терминальный этап**, а не только исходный CF: ошибка, выброшенная поздним callback, может отсутствовать в исходном handle. Универсальной доставки каждой ошибки CF в UncaughtExceptionHandler нет. Терминальная политика владельца отделяет успех работы, ошибки и отмену; если fallback возвращён как ответ, это отдельный согласованный исход, не доказательство выполнения первоначальной операции.

## 7. Время, владение и завершение работы

### I16. Три разных тайм-аута

| Метод | Что меняется |
|---|---|
| get(timeout,unit) | Ограничивает ожидание вызывающего; при истечении времени бросает TimeoutException, сам handle не завершает. |
| orTimeout(timeout,unit) | Если CF не завершён к сроку, завершает **этот же** CF исключением TimeoutException; возвращает его самого. |
| completeOnTimeout(value,timeout,unit) | Если CF не завершён к сроку, нормально завершает **этот же** CF fallback-значением; возвращает его самого. |

Последние два метода появились в Java 9. Если нормальный или исключительный исход уже установлен, таймер не заменяет его. Если победил таймер, последующий обычный complete не заменит его исход. В конкурентной гонке не обещаем, кто именно победит. В частности, orTimeout не создаёт независимый deadline для одного клиента.

Изолированное ручное наблюдение: нет производителя результата, один владелец; timed get с коротким положительным интервалом выбрасывает прямой TimeoutException. Handle всё ещё незавершён, владелец явно завершает его значением 67. В другом графе orTimeout(20,MILLISECONDS) на pending handle при отсутствии других писателей завершает объект с TimeoutException. Владелец ждёт через timed get с более крупным общим остатком; ожидаем ExecutionException с причиной TimeoutException, а не прямой TimeoutException от внешнего ожидания (такой исход — провал проверки таймера). Для completeOnTimeout аналогично fallback=67 и проверяется идентичность возвращённого объекта. Отдельно проверяют уже завершённый handle; не оценивают точный момент срабатывания.

Реальное вычисление: supplier уже вошёл в тело и ждёт закрытое разрешение; владелец применяет orTimeout, получает исключительный исход CF и обычного dependent, пока тело не завершено. После нормального разрешения supplier всё ещё может выполнить побочный эффект и выйти; handle останется ошибочным. Для проверки требуется отдельное наблюдение тела и termination, а не только get. completeOnTimeout тоже не гарантирует прекращение реальной работы. Если запрос должен прекратить выполнение, владельцу нужны собственная кооперативная отмена/ограничение ресурсов и учёт фактических результатов. Не делаем обещаний о сетевом протоколе отмены или точности задержки.

### I17. Изолированный handle и специальные методы

copy() создаёт другой CF, который отражает исход source; клиент может завершить/отменить свою копию, не переписывая source. Это не глубокая копия payload: оба успешных handle могут содержать одну ссылку на изменяемый объект. При исключительном исходе источник отражается с CompletionException согласно контракту copy, а не обязательно с тем же собственным isCancelled. minimalCompletionStage возвращает представление с ограниченным набором операций CompletionStage; не следует рассчитывать на произвольный cast к полностью управляемому CF. Для перехода к CF существует toCompletableFuture с контрактом конкретного этапа; не предполагаем всегда тождественность объектов.

```java
CompletableFuture<Integer> shared = new CompletableFuture<>();
CompletableFuture<Integer> client = shared.copy();
client.complete(7);
if (shared.isDone()) {
    throw new AssertionError();
}
shared.complete(67);
if (shared.resultNow() != 67 || client.resultNow() != 7) {
    throw new AssertionError();
}
```

Один владелец в этом примере вручную закрывает оба handles. В приложении клиент может применить собственный orTimeout к копии, но это не остановит исходную работу.

delayedExecutor(delay,unit,base) создаёт Executor, который при вызове execute организует передачу команды base после относительной задержки (неположительная задержка — без ожидания). Переносится момент подачи, а не задаётся дедлайн всей работы. В CF есть инфраструктура таймера для запуска/отмены действий; поток таймера не является обещанным worker для отложенной команды. Учитываем владение base и возможность отказа; не останавливаем чужой JDK timer.

obtrudeValue/obtrudeException предназначены для специальных восстановительных случаев: могут принудительно изменить дальнейшее наблюдение даже завершённого CF. Уже запущенные dependent могут использовать старый исход. Это исключение из обычной одноразовой семантики complete, а не способ повторного исполнения всего графа. getNumberOfDependents — диагностическая приблизительная оценка, не средство координации. В контролируемых графах выше obtrude не используется.

### I18. Границы графа и ограниченная очистка

Блокирующее ожидание внутри callback опасно. В пуле с единственным worker callback A может поставить задачу B в тот же пул и вызвать B.join. Worker занят ожиданием, B не может получить worker. При отсутствии внешнего разрыва зависимость лишает граф прогресса. Это аналитический пример, не запускаемый hang. Если B возвращает CF, используем композицию вместо блокирующего ожидания. При этом compose не исправляет произвольную циклическую зависимость между этапами.

Fan-out (много зависимых работ на один исход) может перегрузить очередь, пул, БД или внешний сервис. allOf/anyOf не ограничивают admission и не являются rate limiter. Согласуйте пределы ресурсов, реакцию на отказ, тайм-аут ответа и политику остановки фактической работы (см. [EXEC](executors.md), [очереди](blocking-queues.md)). Тайм-аут или cancel не откатывает уже сделанный внешний commit; при неоднозначном исходе нужны идемпотентность и сверка состояния по реальным идентификаторам операций, а не слепое повторение.

Для принадлежащего владельцу графа раздельно учитываются:
- manual root, derived handle, задача и её фактический вход/выход;
- принятая executor команда (может быть иной объект, чем CF), отказ/неизвестное принятие/возвращённая never-started команда;
- нормальный результат, исключительный исход, отмена handle и фактический побочный эффект;
- fallback как решение политики, а не как исход первоначальной работы;
- реальное окончание всех запущенных принадлежащих стенду потоков и урегулирование оставшихся handles.

В контролируемых проверках данной темы принят общий рабочий бюджет 8 секунд для каждого независимого стенда (elapsed System.nanoTime), затем отдельные 3 секунды на общую очистку. Все get/await/join расходуют остаток одного соответствующего бюджета, короткий timeout ограничен им. Не передавать округлённый до нуля остаток в Thread.join(0). Timeout внешнего watchdog означает FAIL, не успешную остановку вычисления. Это не гарантия жёсткого реального времени.

При аварии владелец:
1. Устанавливает abort до открытия разрешений, прекращает admission, не запускает новую бизнес-работу. Разрешение нормального учебного сценария cancel/timeout не равно аварийной очистке. При необходимости доказать реальное IE оставляет соответствующий non-business hold закрытым.
2. Запрашивает прерывание реально выполняющихся задач/потоков, вызывает shutdownNow у принадлежащего пула, учитывает возвращённые команды, закрывает незавершённые принадлежащие handles, включая manual/derived. CF.cancel не заменяет прерывание реальной работы. Не создаёт фиктивную нормальную completion, чтобы очистка выглядела успешной.
3. При попытках cleanup сохраняет первичную ошибку и независимую вторичную один раз по идентичности, без self-suppression. Ошибка тела может скрыться из get, если CF уже отменён или просрочен; её необходимо учитывать отдельно по реальному наблюдению.
4. Ограниченно ждёт termination и actual join зарегистрированных запущенных потоков, отличает NEW от TERMINATED. Не считает daemon containment успехом. close ExecutorService не предоставляет конечного дедлайна; shutdownNow только пытается остановить работу, не гарантирует termination.
5. Проверяет pending interrupt контроллера до/после ожиданий (даже быстрых) и после последнего ожидания. При cleanup фиксирует/временно очищает сигнал, пытается продолжить независимые этапы в том же бюджете, сохраняет причину и восстанавливает флаг перед выходом.

complete, cancel и регистрация callback могут синхронно исполнять пользовательское действие. Поэтому нельзя считать отмену произвольного графа гарантированно быстрой: hostile/blocking callback способен задержать контроллер. Здесь используются только короткие bounded callbacks и известные принадлежащие задачи, с abort-aware политикой. Не отменяем чужой executor, не запускаем неизвестные callbacks в cleanup. Если recovery даёт fallback при abort, учитываем его как результат политики, не как исполнение работы.

## Практика и пределы проверки

Планируется один самостоятельный пример в examples/concurrency/futures/. Ссылку на новый README и результаты запуска следует добавить после его фактической интеграции; здесь описаны критерии, не выполненные R/H.

| Группа | Проверяемый контракт |
|---|---|
| R01 | Реальный короткий FutureTask run/repeated run, отмена до старта, все четыре состояния и различия now/get/join, manual normal/failure/cancel. |
| R02 | Manual nested/flat 68 и combine 74, реальные значения callback; отдельные actual supplyAsync/thenApplyAsync/runAsync на явном принадлежащем executor, direct executor. |
| R03 | Manual both/either/all/any, ошибка A при pending B, учёт входных handles, пустые/null случаи, recovery/observation с исходной причиной и отдельным fallback. |
| R04 | Реальные FutureTask cancel(false/true) после входа, реальный IE, фактическое продолжение CF supplier после cancel и отдельная отмена dependent. |
| R05 | Manual timeout ожидания vs изменение CF и fallback, отдельно реальный уже вошедший supplier продолжает после orTimeout; actual side effect и termination. |

H01–06 отдельно проверяют частный стенд: pending до checkpoint/get, уже завершённый handle/worker с pending, живой участник при interrupted cleanup, поздний флаг после последнего join, реальная скрытая ошибочная работа с независимой первичной ошибкой, abort до разрешения с pending handles/never-started task и actual termination. Ручной граф не является доказательством запуска worker. Без намеренного зависания, sleep для порядка, физического wait-entry, fairness, all-schedules или hard-latency claim. N0, новых отдельных упражнений и изменений legacy tests нет. Публикация и bounded harness из [EXEC](executors.md) используются как принятые предпосылки, не повторяются ради количества. F03 и BARRIER N1 остаются отложенными для общего аудита Concurrency; scope этой темы не переоткрывает старый COL.

## Источники и карта покрытия

Нормативные источники Java SE 21: [Future](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Future.html), [Future.State](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Future.State.html), [FutureTask](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/FutureTask.html), [CompletionStage](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/CompletionStage.html), [CompletableFuture](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/CompletableFuture.html), [ExecutorService](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ExecutorService.html), [Executor](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Executor.html), [Callable](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Callable.html), [JLS §17.4.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html#jls-17.4.5).

[План CON-FUTURE](../../docs/plans/CON-FUTURE.md) содержит полные loci источников и вопросы. [Baeldung](https://www.baeldung.com/java-completablefuture), [Chernyshov](https://viacheslavchernyshov.github.io/java-interview-questions-and-answers/questions/19-completablefuture-and-asynchrony/) и [PracHub](https://prachub.com/resources/completablefuture-interview-questions-executors-exceptions-and-cancellation) используются для полноты, не как контракт: allOf ждёт handles, anyOf не первый успешный, orTimeout не прекращает работу, Async не обязательно новый поток. Не делаем вывода о частоте вопросов. I=0: внутренние CAS/result nodes, планировщик ForkJoinPool, ThreadLocal, virtual threads и общий анализ отказов остаются за пределами темы.

> [!note]- Карта соответствия FT01–57
> P0 — обязательное объяснение, P1 — существенная граница, P2 — специальные вопросы. Ссылка на группу практики не означает её выполнение.

>
> | ID | Приоритет | Место |
> |---|---|---|
> | FT01 | P0 | I01 |
> | FT02 | P0 | I01 |
> | FT03 | P0 | I01 |
> | FT04 | P0 | I02 |
> | FT05 | P0 | I02 |
> | FT06 | P0 | I03 |
> | FT07 | P0 | I03 |
> | FT08 | P0 | I03 |
> | FT09 | P0 | I02 |
> | FT10 | P0 | I03 |
> | FT11 | P0 | I04 |
> | FT12 | P0 | I04 |
> | FT13 | P0 | I05 |
> | FT14 | P0 | I05 |
> | FT15 | P0 | I05/I06 |
> | FT16 | P0 | I06 |
> | FT17 | P0 | I06 |
> | FT18 | P0 | I07 |
> | FT19 | P0 | I07/I17 |
> | FT20 | P0 | I08 |
> | FT21 | P0 | I08 |
> | FT22 | P0 | I09 |
> | FT23 | P0 | I09 |
> | FT24 | P0 | I09 |
> | FT25 | P0 | I10 |
> | FT26 | P0 | I11 |
> | FT27 | P0 | I11 |
> | FT28 | P0 | I12 |
> | FT29 | P0 | I12 |
> | FT30 | P0 | I12 |
> | FT31 | P0 | I13 |
> | FT32 | P0 | I13 |
> | FT33 | P0 | I14 |
> | FT34 | P0 | I14 |
> | FT35 | P0 | I14 |
> | FT36 | P0 | I14 |
> | FT37 | P1 | I14 |
> | FT38 | P0 | I15 |
> | FT39 | P0 | I15 |
> | FT40 | P0 | I15 |
> | FT41 | P0 | I15 |
> | FT42 | P1 | I15 |
> | FT43 | P0 | I15/I18 |
> | FT44 | P0 | I16 |
> | FT45 | P0 | I16 |
> | FT46 | P0 | I16 |
> | FT47 | P1 | I17 |
> | FT48 | P1 | I17 |
> | FT49 | P2 | I17 |
> | FT50 | P0 | I18 |
> | FT51 | P0 | I18 |
> | FT52 | P0 | I18 |
> | FT53 | P0 | I18 |
> | FT54 | P0 | I18 |
> | FT55 | P1 | I01/I05 |
> | FT56 | P2 | Границы, I09 |
> | FT57 | P0 | I18 |
