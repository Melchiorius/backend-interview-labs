# INT-TASKS — конечная группа независимых задач

Пусть сервису нужно вычислить три оценки для локальных документов. Одна задача возвращает число 67, другая — допустимый результат null («оценки нет»), третья завершается проверяемым исключением. Клиенту нужен список исходов в порядке исходной заявки, а не только список удачных значений. Кроме того, после завершения вызова нельзя оставлять принадлежащий ему пул потоков без владельца.

В [INT-STATE](../int-state/README.md) мы объединяли несколько изменений состояния в одну операцию. Здесь работы независимы: уже выполненное вычисление не откатывается, если подача другой задачи не удалась. Общая обязанность — вести учёт принятых задач, связать их результаты с исходными идентификаторами и закончить жизненный цикл исполнителя. После этого разбора переходите к [EX-INT-TASKS-01](../../../exercises/integration/task-batch/README.md), где размер партии больше окна допуска.

> TaskGroupDemo, проверочный скрипт и эталонный вывод реализованы. Аналитические трассы ниже объясняют возможный порядок событий, а не измеряют скорость. Фактические наблюдения двух сценариев приведены в R01.

## I01. Кто владеет работой и результатом?

У одной работы четыре разных аспекта:

| Понятие | Роль |
|---|---|
| Job | Неизменяемый дескриптор: id и Callable<Integer> |
| Callable | Действие, которое вычисляет значение или бросает Exception |
| Future | Объект, через который наблюдаем результат или отмену конкретной подачи |
| ExecutorService | Ресурс исполнения, принимающий задачи и имеющий отдельный жизненный цикл |

Две задачи могут иметь один и тот же Callable, но разные идентификаторы; это две самостоятельные подачи. Напротив, две разные строки с равным содержимым обозначают один id, поэтому дубликат недопустим. Список задаёт порядок результатов, а не порядок запуска. Не используем ссылочное равенство строк и не выводим порядок из HashMap. См. [COL-CONTRACTS](../../../knowledge/02-collections/contracts.md), [CON-EXEC](../../../knowledge/03-concurrency/executors.md), I02–04.

### Контракт разобранного примера W

Локальные типы внутри TaskGroupDemo:

```java
record Job(String id, Callable<Integer> action) { /* validation */ }
record TaskOutcome(String id, Integer value, Exception failure) { /* validation */ }
static List<TaskOutcome> runGroup(
        List<Job> jobs, int limit, ExecutorService owned)
        throws InterruptedException
```

Это схема сигнатур, не самостоятельный компилируемый файл. Job: id и action не null, id не blank, регистр и пробелы значимы, нормализации нет. TaskOutcome: id той же формы; если failure != null, value обязан быть null; если failure == null, результат успешен, включая value == null. Нарушение обязательности аргумента — NullPointerException, прочих ограничений — IllegalArgumentException. Обычная ошибка сохраняет исходный объект Exception, не только его текст. Record не делает захваченные Callable данные или Throwable глубоко неизменяемыми.

Метод принимает от 0 до limit задач, limit от 1 до 4. Null list/entry/executor → NPE; неверный размер/limit или повторный id по equals → IAE. Контроллер копирует стабильный входной список и проверяет всю форму до первой подачи и до передачи владения, в том числе поздний дубликат. Допустима одна и та же action под двумя различными id. Вызывающая сторона не меняет список во время копирования и проверки; последующая замена элементов исходного списка не влияет на копию. Raw types, враждебные коллекции и конкурентная мутация во время копирования вне контракта.

После успешной валидации метод получает исключительное владение новым выделенным исполнителем, который ещё не остановлен и не выполняет других работ, — даже для пустого списка или уже установленного флага прерывания. При некорректной форме исполнитель остаётся у вызывающей стороны. Предпосылки: обычный асинхронный исполнитель либо принимает задачу, либо бросает RejectedExecutionException до принятия; нет внешних подач, shutdown/cancel, CallerRuns, молчаливого отбрасывания или непосредственного исполнения в вызывающем потоке. Действия конечны, независимы, кооперативны при прерывании; не управляют этим executor, не вызывают runner повторно и не ждут прогресса другой работы. За эти предпосылки отвечает вызывающая сторона. Для обычного примера выбираем ThreadPoolExecutor с платформенными потоками (core=max=limit, ArrayBlockingQueue вместимости limit, AbortPolicy). Это не производственная рекомендация по размерам.

В нормальной ветке контроллер собирает исход каждой работы, в том числе обычные Exception; каждая работа выполняется один раз. Он возвращает структурно неизменяемый список, отделённый от внутреннего накопителя, в порядке входа только после подтверждённого завершения исполнителя. Нет повторных попыток, второго режима fail-fast или частичного нормального списка. При отказе подачи, прерывании контроллера или неожиданном сбое оркестрации прекращаем новые подачи и освобождаем executor по I04. Действие может иметь эффекты; их откат не обещан.

Нормативный happens-before: действия до подачи в ExecutorService предшествуют действиям задачи, а действия вычисления предшествуют действиям после соответствующего Future.get, получившего результат. Для CompletionService есть также гарантия публикации через успешное получение завершённой задачи посредством take. Эти связи не делают произвольные конкурентные обращения к одному захваченному ArrayList безопасными и не дают видимости работы, которая ещё продолжается после отмены. В выбранной схеме только контроллер формирует итоговый список; сами работы не дописывают в него результаты. [ExecutorService SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ExecutorService.html), [Future](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Future.html), [CompletionService](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/CompletionService.html), [generics](../../../knowledge/01-java-core/generics.md).

## I02. Порядок ожидания не равен порядку завершения

Для маленькой фиксированной партии W допустимо подать все работы (не больше limit), сохранить возвращённые объекты Future в порядке входа, затем вызвать get для каждого из них по этому порядку. Это корректная база при независимых конечных задачах, не специально сломанный алгоритм.

Пусть A и B приняты, A ждёт разрешения, B уже завершилась. Пока контроллер находится на get(A), B может быть готова, но этот алгоритм ещё не обработал её результат. Условная трасса (не обещание расписания):

| Событие | A | B | Действие контроллера W |
|---|---|---|---|
| Поданы A, B | Принята | Принята | Хранит оба handles |
| A ждёт, B завершилась | Не завершена | Результат 67 | Ожидает A |
| A получила разрешение | Результат null | Результат 67 | Получает A |
| Следующий get | Завершена | Завершена | Получает B |

Это блокировка обработки результатов на первом ещё не готовом элементе (head-of-line blocking), а не обязательное последовательное выполнение тел. invokeAll тоже не решает задачу раннего пополнения окна: обычный вызов без таймаута ждёт все задачи, возвращает Futures в порядке входа. Для W это может быть альтернативой, но здесь отдельные submit показывают владение после каждой подачи. В R01 разрешение A выдаёт тестовый наблюдатель после фактического получения B через её Future; это не означает, что алгоритм W стал обрабатывать результаты в порядке завершения.

Почему ограничения числа рабочих потоков недостаточно? В пуле из двух рабочих потоков могут находиться 16 принятых задач: две исполняются, остальные ждут. Даже завершённые задачи, результаты которых контроллер ещё не забрал, входят в объём удерживаемой работы. Определим accepted — число успешных подач, consumed — число результатов, уже полученных и занесённых в собственную таблицу исходов. Тогда outstanding = accepted - consumed. Это не размер очереди executor, не количество живых потоков и не число Future, для которых isDone возвращает false. [CON-QUEUE](../../../knowledge/03-concurrency/blocking-queues.md), I14/I17, [IO-PRESSURE](../../../knowledge/05-io/pressure.md).

В самостоятельной задаче X партия N=5, limit=2, и пул может иметь больше двух workers. Контроллер должен забрать любой доступный результат и пополнить окно до следующего ожидания. Например:

| Событие | accepted | consumed | outstanding |
|---|---:|---:|---:|
| Поданы A,B | 2 | 0 | 2 |
| B завершена, результат ещё не обработан | 2 | 0 | 2 |
| Получен и записан B | 2 | 1 | 1 |
| Подана C, A ещё ожидает | 3 | 1 | 2 |
| Получен и записан C | 3 | 2 | 1 |
| Подана D | 4 | 2 | 2 |
| Получен и записан A | 4 | 3 | 1 |
| Подана E | 5 | 3 | 2 |
| Получены D,E | 5 | 5 | 0 |

Числа — аналитически выбранная допустимая история. Нельзя пополнить окно просто потому, что B физически завершила тело, если её результат ещё не обработан. Отдельная очередь завершений позволяет ждать доступную работу вместо заданной входной позиции. ExecutorCompletionService использует переданный executor, а очередь завершений по умолчанию — LinkedBlockingQueue; API рассматривает переданную очередь завершений как неограниченную. Подстановка произвольной ограниченной очереди может привести к потере возможности извлечь завершённую задачу при отказе add. Не путать ограничение допуска и ограничение ёмкости очереди завершений. При корректном протоколе фактическое число ожидающих обработки результатов ограничено окном, несмотря на отсутствие заданного предела ёмкости очереди по API.

Не требуем порядок результатов по физическим моментам возврата тел: конкурирующие окончания и публикация в очередь могут иметь другой порядок. [ExecutorCompletionService SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ExecutorCompletionService.html), class/constructors/submit/take. Выбор алгоритма X остаётся задачей ученика; инвариант и семантика результата заданы в его контракте.

## I03. Ошибка тела, ошибка ожидания и отмена — разные исходы

Callable может объявлять throws Exception. Runnable.run такого checked контракта не имеет: например, lambda, непосредственно бросающая new IOException("document"), подходит к Callable<Integer>, но не к Runnable без обработки исключения. Это вывод по сигнатурам, не отдельная compile-negative проверка. [Callable SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Callable.html), [исключения](../../../knowledge/01-java-core/exceptions.md), ER-20/26.

В нашем API контроллеру нужен объект исхода, а не досрочное прекращение обработки всех работ из-за обычной ошибки одной. Поэтому тело W оборачивается следующим образом (аналитический фрагмент, не standalone):

```java
static TaskOutcome evaluate(Job job) {
    try {
        return new TaskOutcome(job.id(), job.action().call(), null);
    } catch (Exception failure) {
        return new TaskOutcome(job.id(), null, failure);
    }
}
```

В реализации catch ограничен вызовом action, чтобы случайная ошибка собственного формирования TaskOutcome не была принята за ошибку клиента. Job заранее валидирован. Не ловим Error как обычный исход задачи. Если Error тела приходит через ExecutionException, прекращаем обработку с IllegalStateException и исходной причиной; фатальные ошибки VM вне гарантий.

| Что произошло | Как различаем |
|---|---|
| action вернула null | Успех, failure == null |
| action бросила IOException или RuntimeException | FAILED с тем же объектом Exception, другие задачи продолжаются |
| action сама бросила InterruptedException | Обычная ошибка задачи с тем же объектом исключения, не прерывание контроллера |
| action сама бросила CancellationException | Обычная ошибка задачи, не отмена её Future |
| Future.get в контроллере бросил InterruptedException | Прекратить нормальную оркестрацию, выполнить очистку, передать IE вызывающему |
| Future неожиданно отменена, get бросил CancellationException | Сбой оркестрации, прекращение обработки, не искусственный FAILED для Job |
| get бросил ExecutionException из оболочки задачи | Неожиданный сбой оркестрации (Error сохраняется как cause IllegalStateException), прекращение обработки |

Не передаём наружу Future каждого принятого действия. В W итоговая ассоциация обеспечена порядком собственных handles; в X порядок обработки может отличаться от порядка списка, поэтому ассоциация обязана сохраняться отдельно. Структурно неизменяемый список не должен отражать поздние изменения внутреннего накопителя; List.copyOf после всех проверенных non-null outcomes подходит. Внутренние null values допустимы, но элементы самого списка не null. Нельзя заменять Throwable строкой, сравнение cause по identity — часть контракта.

Представим Future, успешно отменённую cancel(true), пока её действие выполняет finally. isDone/isCancelled уже могут быть true, но finally ещё не вышел. Более того, попытка interrupt может не остановить некооперативное тело. Из состояния Future нельзя заключить, что рабочий поток физически завершился; в R01 C02 наблюдаем отдельный сигнал выхода из тела и фактическое завершение исполнителя. [CON-FUTURE](../../../knowledge/03-concurrency/futures.md), I02–07, [CON-THREAD](../../../knowledge/03-concurrency/threads.md), разделы 5–7.

## I04. Протокол владельца при отказе и завершении

Рассмотрим W: первая задача принята, вторая подача бросила RejectedExecutionException. Возвращённый первый Future остаётся в нашем владении. Отказ второй не откатывает первую и не создаёт handle второй. Нельзя ждать результат всех N входных работ, как если бы они все были приняты. Третья не подаётся. Это применимо также к X при refill.

На схеме контроллер получает во владение исполнитель, учитывает возвращённые Future и собирает результаты. Стрелки показывают логические переходы контроллера, включая отказ и очистку, а не порядок исполнения рабочих потоков. Серое состояние — проверка входа, зелёные — владение и действия, жёлтое — ожидание завершения, синие — подтверждение завершения и возврат результата.

```mermaid
flowchart TD
    V["Скопировать и проверить весь ввод"]
    O["Передача владения executor"]
    S["Подать работу; записать успешный handle"]
    G["Получить и записать результат"]
    Q["shutdown; bounded awaitTermination"]
    A["Abort: прекратить подачи, cancel известных handles, shutdownNow"]
    T["Termination подтверждена"]
    F["Сообщить исходную ошибку; suppressed cleanup diagnostics"]
    R["Вернуть полный список"]
    V -->|валидно| O --> S --> G
    O -->|пустая группа| Q
    G -->|всё обработано| Q
    O -->|pending interrupt| A
    S -->|отказ или interruption| A
    G -->|сбой оркестрации| A
    Q -->|не подтверждена или interruption| A
    Q -->|успех| T --> R
    A --> F
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d,font-size:13px;
    classDef waiting fill:#fef3c7,stroke:#b45309,color:#78350f,font-size:13px;
    classDef release fill:#dbeafe,stroke:#2563eb,color:#1e3a8a,font-size:13px;
    class V initial;
    class O,S,G,A active;
    class Q waiting;
    class T,R release;
```

S и G здесь обозначают этапы W (сначала подать всю допустимую маленькую партию, затем собрать в порядке входа); на схеме не изображён алгоритм X. При неверной форме входа контроллер выходит до O, executor остаётся у вызывающей стороны. В A обязательно отдельное ограниченное по времени подтверждение завершения исполнителя либо диагностика его отсутствия перед F.

1. До успешной валидации не принимаем работу. После неё контроллер проверяет уже установленный флаг прерывания, перед каждым submit/get и после быстрых путей снова проверяет его. Если submit вернул Future, контроллер записывает её в собственный реестр до проверки позднего прерывания. Иначе можно потерять уже принятую работу. Thread.interrupted() позволяет обнаружить сигнал и очистить флаг для передачи InterruptedException.
2. Нормальный путь: после сбора всех исходов shutdown, awaitTermination с общим положительным бюджетом 3 s. Проверить actual termination, не только isShutdown. False → IllegalStateException, abnormal cleanup. Перед нормальным возвратом снова проверить interrupt, включая пустой вход. Нормальное ожидание вычисления interruptible, без скрытого дедлайна бизнес-операции. Не используем безусловный close с неограниченным ожиданием.
3. При сбое контроллер прекращает подачи, пытается вызвать cancel(true) для каждой известной ещё не завершённой Future, затем shutdownNow независимо от результата отмены. Команды, которые shutdownNow вернул из очереди, могут быть задачами-обёртками, не обязательно собственными Future. Например, ECS может иметь обёртку для помещения завершения в очередь. Не приводим произвольно к Future и не ждём недостающих завершений после отмены/отказа. Принятые действия могли иметь эффекты; отмена — не откат.
4. Abnormal cleanup имеет отдельный монотонный бюджет 3 s (включая попытки отмены и shutdownNow), остаток пересчитывается перед awaitTermination, не выдаётся заново при каждом interruption. При истёкшем бюджете всё равно предпринимаем независимые попытки cancel и shutdownNow, затем проверяем доступное состояние termination, не начинаем новое неограниченное ожидание. Если termination не подтверждена — явная cleanup failure. Сохраняем primary и отдельные cleanup diagnostics как suppressed, избегая self-suppression. Исключение из одной очистки не отменяет остальные попытки.
5. Если primary — IE контроллера, он передаётся как checked IE; повторно устанавливать флаг лишь из-за этого же сигнала не обязательно. Перед cleanup временно снимаем pending flag, чтобы он не лишил нас возможности bounded ожидания; дополнительный/поздний interrupt учитываем отдельно (включая IE во время cleanup) и восстанавливаем к границе возврата/throw. При другом primary сохраняем его, а cleanup IE добавляем как suppressed и восстанавливаем сигнал. Если IE — единственный сбой во время нормального await, он становится primary. Не обещаем обнаружить interrupt после последней проверки на границе нормального возврата. Не повторяем бесконечно interrupted wait.

Почему именно AbortPolicy? Молчаливое отбрасывание может вернуть Future, которая никогда не завершится, CallerRuns при определённых условиях выполняет задачу в контроллере и меняет модель асинхронности; оба не соответствуют предпосылке явного принятия или отказа. Обычный фиксированный пул не ограничивает outstanding без протокола допуска. Для маленького N≤limit W прост, но при N>limit подача всех задач заранее перестаёт удовлетворять контракту X. Альтернативы ассоциации — собственные индексные теги или строго согласованная таблица соответствия Future и id; не полагаемся на недокументированное тождество Future произвольной реализации CompletionService. В X допустимы разные корректные реализации.

[ExecutorService SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ExecutorService.html), shutdown/shutdownNow/awaitTermination/isTerminated/close; [ThreadPoolExecutor](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ThreadPoolExecutor.html), Queuing/Rejected tasks; [AbortPolicy](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ThreadPoolExecutor.AbortPolicy.html); [ресурсы и suppressed](../../../knowledge/01-java-core/resources.md), [CON-FAILURES](../../../knowledge/03-concurrency/failures.md), I12. Бюджет ожидания не делает произвольный shutdownNow/cancel неблокирующим и не гарантирует жёсткий срок окончания некооперативного действия.

## R01. TaskGroupDemo — две наблюдаемые истории

Один самостоятельный файл Java 21 с вложенными локальными доменными типами, одним runGroup и двумя конечными сценариями. Ниже описаны условия проверки, а результаты фактического исполнения приведены отдельно после команды запуска. Все проверки явные независимо от -ea. Обычная ветка W не имеет тестового обратного вызова или публичного доступа к Future.

### C01 — B готова раньше разрешения A, все исходы на своих местах

Группа A,B,C, limit3, fresh owned pool с тремя platform workers, bounded queue3, AbortPolicy. Actual non-daemon controller вызывает runGroup. Тестовый наблюдатель (main) управляет разрешениями, а fixture-local recording ThreadPoolExecutor (например, override generic submit(Callable<T>) с вызовом super.submit и публикацией actual returned handle) даёт доступ к B handle только для наблюдения. Вне fixture доступ к handles отсутствует. Записывать успешную подачу и actual handle, не считать execute wrapper результатом submit. Присвоить B handle по проверенному порядку plain submit, не по предполагаемому порядку начала тел.

- A отмечает actual entry, ждёт закрытый permission latch с положительным остатком сценарного бюджета, после разрешения возвращает null. B возвращает 67 и в finally регистрирует actual body exit. C бросает один заранее созданный checked IOException sentinel; ordinary exception результат, не авария контроллера. Каждая работа увеличивает свой собственный наблюдаемый count, тело и ошибки регистрируются безопасно.
- Основной поток получает сигнал входа A и фактически возвращённую Future задачи B, вызывает get с ограниченным временем ожидания, проверяет успешный TaskOutcome B/value67/failure null и выход из тела B, пока разрешение A ещё не выдано. Только после этого разрешает A. Проверить именно значение полученной Future, а не вручную вызвать action. Это дополнительное наблюдение тестового сценария; в runGroup обработка по-прежнему идёт через get в порядке входа. Не утверждаем, что контроллер к этому моменту физически заблокирован в get(A).
- Дождаться actual controller join и !isAlive, затем получить его полный список без оркестрационной ошибки. Проверить actual ordered IDs [A,B,C], A successful null, B successful67, C value null и failure == sentinel, counts1,1,1, exact number of accepted handles3. Попытка List.set на существующем индексе с корректным альтернативным TaskOutcome → UnsupportedOperationException; итоговый список остаётся неизменён. Проверить executor.isShutdown/isTerminated, actual finally exits всех трёх действий. Безопасное получение результата и наблюдений через gate/ledger и завершение controller.

### C02 — отказ второй подачи не оставляет первую без владельца

Fresh real ThreadPoolExecutor с core=max=2, queue2, AbortPolicy, fixture-local narrowly overridden execute. На первой попытке вызвать super.execute; на второй дождаться actual entry A (bounded wait), затем бросить один заранее созданный RejectedExecutionException sentinel до передачи команды super.execute. Если entry не подтверждён, timeout/interrupt — unexpected fixture failure, не sentinel. Это контролируемый отказ, не эксперимент реального saturation. Группа A,B,C, limit3 (test pool с двумя workers допустим, bound окна не равен размеру пула).

- A отмечает actual entry, ожидает отдельный closed interruption latch; в обычном сценарии он никогда не открывается. Только фактический InterruptedException непосредственно из этого bounded await при закрытом latch и без внешнего источника interrupt засчитывается как ожидаемый контроль, регистрируется причина/событие, затем тело пробрасывает IE и отмечает finally exit. Если await вернулся нормально/истёк или другое место бросило исключение — FAIL. Не считать общий флаг abort или cancel достаточным доказательством источника.
- Controller вызвал runGroup, получил exact same REE объект, normal return отсутствует; actual attempts2, accepted1, B/C calls0. Проверить наблюдаемые entry, interrupt, body finally, executor.isShutdown/isTerminated и реальное завершение controller. Не требовать конкретной внутренней Future cancellation state или wrapper identity; именно outcome и cleanup являются oracle.
- На normal observation path тест не прерывает A или controller и не вызывает внешний shutdown: ожидаем эффект собственного cleanup runner. Внешнее вмешательство допустимо только при уже установленном fixture failure, не источник успешного interrupt observation. Проверить, что неожиданных ошибок или suppressed cleanup failures нет.

### Общая организация наблюдений

Сценарный бюджет 8 s от одного nanoTime на C01 или C02, positive remaining перед каждым latch/get/join и после него. Gate не доказывает физический Thread.State. Не использовать sleep, polling состояния или отрицательное окно времени как oracle. Отдельный 3 s teardown budget для fixture failure, независимо от нормального 3 s и abnormal 3 s бюджетов владельца runGroup. Все тестовые actors и factory-created worker references зарегистрировать до start/возврата factory; non-daemon. Внешний fixture наблюдатель после подтверждённой pool termination отдельно проверяет фактические joins started workers (NEW отделить от started, как минимум реально использованные workers должны существовать). CountDownLatch/короткий recorder monitor безопасно публикуют события; не держать monitor во время ожидания. Actor catches Throwable и передаёт ошибку main, не теряет assertion в thread или Future. Expected IOException только в C01 C, IE только на объявленном closed wait C02. Любая unexpected failure/timeout — FAIL.

При failure тест помечает abort прежде, чем открыть permission gates (не открывать C02 interruption latch для имитации отмены), пытается interrupt started live controller, выполняет emergency shutdownNow принадлежащего fixture пула, независимо bounded joins/await из одного teardown budget. Проверяет actual termination и !isAlive, сохраняет primary/suppressed и дополнительные interrupt signals. Работы проверяют abort до обычного действия; не засчитывать прогресс при teardown. Не использовать daemon escape или forced kill как PASS. Это конечные наблюдения, не доказательство корректности всех аварийных путей или всех расписаний. [CountDownLatch](../../../knowledge/03-concurrency/countdown-latch.md), I06/I10.

### Точный ожидаемый stdout

Две ASCII LF записи, включая последнюю LF. Поля выводятся из actual values/counts/causes либо из проверенных predicates: order — список actual id, values — null/67/маркер FAILED после проверки value null и причины C; failure — actual simple class name; cause — identity sentinel. calls — actual body counts; accepted — число successful submits; beforeA — actual B get и exit до выдачи разрешения A; immutable — actual expected exception type; closed/terminated — проверенные executor flags, exited — все ожидаемые body exits, joined — реальный join контроллера и started factory workers. C02 rejected — actual exception class, identity — exact sentinel, attempts/accepted/calls — реальные счётчики, entered/interrupted/exited — наблюдения A, noReturn — отсутствие нормального списка, suppressed — actual count. Печатать только после всех проверок обоих сценариев, включая cleanup и отсутствие unexpected errors.

```text
C01 PASS order=A,B,C values=null,67,FAILED failure=IOException cause=true calls=1,1,1 accepted=3 beforeA=true immutable=UnsupportedOperationException exited=true closed=true terminated=true joined=true
C02 PASS rejected=RejectedExecutionException identity=true attempts=2 accepted=1 calls=1,0,0 entered=true interrupted=true exited=true noReturn=true suppressed=0 closed=true terminated=true joined=true
```

Не печатаем время, thread IDs, порядок начала/окончания C относительно B или внутреннюю структуру очереди. Никакого искусственного task deadline в API; test budget и watchdog только защитные границы. Не выводим literal PASS при несовпадении наблюдений.

### Запуск

Файлы: [TaskGroupDemo.java](src/TaskGroupDemo.java), [expected.stdout](expected.stdout), [verify.sh](verify.sh). Из корня:

```bash
bash examples/integration/int-tasks/verify.sh
```

Целевая среда: Temurin JDK 21 HotSpot Linux x86_64, фактически разрешённые java/javac из одной установки, изолированный временный каталог mktemp, umask077, LC_ALL=C, очистка JAVA_TOOL_OPTIONS, JDK_JAVA_OPTIONS, _JAVA_OPTIONS, JDK_JAVAC_OPTIONS, CLASSPATH. Строгая изолированная компиляция `javac --release 21 -encoding UTF-8 -Xlint:all -Werror -classpath <empty> -sourcepath <empty> -d <classes> <source>`; один запуск на переднем плане `java -cp <classes> TaskGroupDemo`. GNU timeout60s/kill-after2s для каждого compile/run только ограничивает последствия отказа. Требуются фактические среда, команды, коды возврата, пустые stdout/stderr компилятора, probe exit0/stderr0, точный ASCII LF эталон и проверенное удаление рабочего каталога до PASS. Windows/IDE/чистый клон/Obsidian не проверены.

### Фактическое выполнение R01

[Первый целевой PR CI run48421615014/job148724090299](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48421615014/job/148724090299), HEAD `2b10d87d82c8515fa147ff973603ca2b0c7b78bd`, checkout `3f6c087b455e6a31631234a5e2cb1e0933372ef4` (L124, ordered BASE/HEAD parents, root равен HEAD). Root 67/67 workflow steps SUCCESS. Step 62: actual Temurin JDK21 HotSpot Linux x86_64, build 21.0.13.1+2-LTS (L3258); strict isolated compile exit0 и пустые compile stdout/stderr (L3259–3262), foreground probe exit0 L3264, stdout404 bytes L3265, две ASCII LF записи L3266–3267, stderr0 L3268, verification L3269, cleanup L3270, derived records L3271–3272 и PASS L3273. Timestamp-stripped raw/derived записи совпали с committed fixture `d2495ef498f07c91dca54676f1e8b1459194f516`; это сравнение записей лога, не внешнее побайтное снятие stdout. Внутренние проверенные predicates включают фактический B handle до разрешения A, точные cause identity и счётчики, rejection/actual IE на закрытом ожидании, exits, shutdown/termination и joins. Порядок перемешанных потоков лога не доказывает порядок stdout/stderr.

[One-off hosted run48422061198/job148725690073](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48422061198/job/148725690073) также SUCCESS68/68: постоянные шаги примера и эталона успешны. Временный валидатор для упражнения удалён после получения свидетельств; постоянный workflow восстановлен точно. В шесть Java-файлов после этих запусков добавлены только комментарии Theory с путями от корня; ранее испытанный текст программы без этого префикса сохранён полностью. На итоговом G2 HEAD `6db557230702cc872f0dbd20447a1a99a7eb59cb` [root run48423115477/job148729442131](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48423115477/job/148729442131) SUCCESS67/67: actual checkout `2a846ea110c7adf69431df5a90efebf5f50543e6` L124, целевая среда L3266, строгая компиляция L3267–3270, запуск L3271–3276, обе пары записей L3274–3275/3280–3281 совпадают с эталоном, проверка и очистка L3277–3278 перед PASS L3279. Это исторические результаты указанных HEAD, а не заявление о результате любого будущего CI. Чистый клон, IntelliJ, Obsidian не проверены; локальный Debian JDK21 не является target Temurin, локальная компиляция и тесты не выполнялись.

## Следующий шаг и пределы

[Самостоятельное упражнение](../../../exercises/integration/task-batch/README.md) требует обработки доступных завершений и пополнения окна для партии до 16 задач; копирование W не удовлетворяет его контракту. Здесь не реализуем общий scheduler, зависимости между работами, streaming input, retries, framework, virtual threads, StructuredTaskScope, сеть или БД. Нет измерений throughput, fairness, доказательства hard termination, полного перебора расписаний или rollback эффектов. Источники A1–6 и прикладные вопросы C1–3/B (ограниченная выборка, не частота на интервью) — [принятый G1](../../../docs/plans/INT-TASKS.md). В частности, [Tracking Completed Tasks](https://stackoverflow.com/questions/16547928/tracking-completed-tasks-in-executorservice/16548013) и [Controlling Task execution order](https://stackoverflow.com/questions/2153663/controlling-task-execution-order-with-executorservice/31682494) показывают мотив разделения ожидания и ассоциации; ответы сообщества не спецификация API.

| ID | Приоритет | Место проверки |
|---|---|---|
| IT01 | P0 | I01, X контракт |
| IT02 | P0 | I01, X T01/T02 |
| IT03 | P0 | I02, X T03/T04 |
| IT04 | P0 | I02, C01 |
| IT05 | P0 | X контракт/T01/T03/T04 |
| IT06 | P0 | C01, X T02/T03 |
| IT07 | P0 | I03, C01, X T02/T03 |
| IT08 | P0 | I03, X T02/T06 |
| IT09 | P0 | I04, C02, X T05 |
| IT10 | P0 | I03–04, C02, X T05/T06 |
| IT11 | P0 | I04, X T06/T07 |
| IT12 | P0 | I01/I03, C01, X T02 |
| IT13 | P0 | I01/I03, X обоснование |
| IT14 | P0 | I04/C02, X T05–07 |
| IT15 | P0 | X T01–07 и план проверки |
| IT16 | P1 | I02/I04, X обоснование |
| IT17 | P1 | I04, X README |
| IT18 | P2 | Границы обеих README |

I4/R1/N0/H0/newExercise1. INT-TASKS — рабочий ID интеграционного задания, не новый curricular ID. Карта показывает соответствие принятому G1, не выполненные проверки G4.
