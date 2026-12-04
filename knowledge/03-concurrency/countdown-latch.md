# CON-LATCH — CountDownLatch и одноразовая координация

**Java SE 21, без preview · Middle, дополнительные нюансы Middle+.** [Принятый план CL-01–38](../../docs/plans/CON-LATCH.md). Предпосылки: [THREAD](threads.md), [RACE](race-conditions.md), [JMM](java-memory-model.md), [LOCK](locks.md), [SEM](semaphore.md).

Представим загрузку конфигурации и подготовку двух независимых наборов данных. Основной поток не должен использовать результат, пока оба набора не готовы. При этом потоки, которые их готовят, могут после объявления результата продолжить другую работу. Нужно дождаться **двух событий**, а не захватывать ресурс два раза и не обязательно ждать прекращения существования двух потоков.

`CountDownLatch` — одноразовая защёлка из `java.util.concurrent`. Она хранит число оставшихся сигналов. Пока число положительно, наблюдатели не могут успешно пройти через `await`; когда счётчик достигает нуля, защёлка остаётся открытой. Смысл сигнала определяет программа: API не знает, действительно ли завершилась загрузка, успешно ли выполнена задача и кто обязан сообщить об этом.

## 1. I01. Один общий latch, события и наблюдатели

Создадим `CountDownLatch(2)`. Пусть A и B обязаны объявить по одному завершённому событию; O1 и O2 ждут обоих. Все участники используют **один и тот же экземпляр**.

```mermaid
flowchart TB
    A["Общий latch: count = 2"]
    B["Событие A: countDown → 1"]
    C["Событие B: countDown → 0"]
    D["O1 и O2 могут пройти await"]
    E["Поздний countDown: count = 0"]
    A --> B --> C --> D --> E
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d
    classDef waiting fill:#fef3c7,stroke:#b45309,color:#78350f
    classDef release fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    class A initial
    class B waiting
    class C release
    class D,E active
```

Стрелки показывают один аналитический порядок событий, не состояния конкретного потока и не расписание ОС. Серый — начальное состояние, жёлтый — ещё не все сигналы, синий — открытие, зелёный — открытая защёлка. После первого сигнала A не ждёт B: `countDown()` не требует дожидаться нуля. B мог бы сигнализировать первым, с тем же результатом.

| Операция без конкурентов | Остаток |
|---|---:|
| new CountDownLatch(2) | 2 |
| countDown() | 1 |
| countDown() | 0 |
| countDown() ещё раз | 0 |

Конструктор принимает неотрицательный **int**; отрицательное значение вызывает `IllegalArgumentException`. При начальном нуле защёлка уже открыта. `getCount()` возвращает long, но это не расширяет тип аргумента конструктора. При нуле countDown ничего не меняет; методов increment/reset нет.

Счётчик — количество обязательств программы, не количество зарегистрированных потоков. Один поток вправе сообщить о двух разных событиях двумя вызовами. Два сигнала об одном событии тоже технически допустимы, но могут нарушить протокол. Наблюдатели не уменьшают счётчик, не владеют защёлкой и ничего не возвращают после await. Каждый может пройти через открытую защёлку снова, как и новый наблюдатель. Сигнал не выдаёт индивидуальный permit. Для следующего раунда нужна новая защёлка с корректно определённым набором обязательств.

## 2. I02. Методы, interruption и timeout

| Метод | Нормальный результат | Ограничения |
|---|---|---|
| `await()` | Возврат после достижения нуля; при уже открытой защёлке не ждёт. | Interruptible; может бросить InterruptedException. |
| `await(timeout, unit)` | true при нуле; false если время ожидания истекло до нуля. | Interruptible; при timeout ≤ 0 не ждёт. |
| `countDown()` | При положительном count уменьшает его на 1, при нуле ничего не меняет. | Не ждёт нуля; нет checked InterruptedException. |
| `getCount()` | Текущее значение long. | Диагностика/тестирование, не разрешение на чтение результата. |
| `toString()` | Идентификация защёлки и состояние с Count = и остатком. | Не очередь, не список завершённых задач; не стоит фиксировать полный текст в тесте. |

Для обеих форм await с корректными аргументами: если interrupt status уже установлен при входе или поток прерывают во время ожидания, метод бросает InterruptedException и очищает статус. Это касается и **уже открытой защёлки**, и timed await с нулевым timeout. В catch флаг может оказаться вновь установленным, если пришло ещё одно прерывание; сам класс исключения не очищает флаг автоматически у произвольного пользовательского кода. Сопоставьте с [THREAD: interruption](threads.md).

Прерывание одного наблюдателя не уменьшает count и не ломает защёлку. Другие наблюдатели по-прежнему могут пройти при нуле. `countDown` может сообщать о закончившейся попытке даже в коде обработки прерывания: это не метод ожидания и не способ обработать отмену вместо вызывающего. В API нет uninterruptible await. Не следует проглатывать InterruptedException ради продолжения как при успехе.

Аналитическая таблица для валидного TimeUnit, без конкурирующих сигналов и повторного interrupt:

| Состояние | timeout = 0 или -67 ns, чистый флаг | Положительный конечный timeout, чистый флаг | Entry interrupt |
|---|---|---|---|
| count=1, никто не сигнализирует | false | false; count остаётся 1 | IE, флаг очищается |
| count=0 | true | true | IE, флаг очищается |

Обычный await при count=1 и отсутствии сигнала ждёт, если не прерван; при count=0 и чистом флаге возвращается. В учебной проверке не нужно запускать обычный бесконечно закрытый await. Отдельно проверяют заранее установленный interrupt: даже void await закрытой защёлки должен обнаружить его, а внешний watchdog при дефекте означает FAIL, не успешную проверку.

Timeout выражает максимальное время **ожидания условия**, а не гарантированную длительность вызова с учётом планирования, очистки и работы после возврата. Используйте валидный TimeUnit; порядок ошибок при комбинации некорректного unit и interrupt здесь не выводится. Если истечение времени, открытие и interrupt конкурируют, не предсказывайте универсального победителя по времени на часах.

Чтение getCount()>0 не даёт обещания, что следующий вызов застанет положительный счётчик. Ноль необратим, но для оговорённой гарантии памяти используйте успешный await, не заменяйте его диагностическим чтением. Ноль также не означает успех задач. Открытие делает наблюдателей пригодными к продолжению выполнения; не гарантирует одновременного запуска, FIFO возврата или fairness планировщика.

Небольшой полный пример, выполняющийся в одном потоке (не конкурентный тест):

```java
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

final class LatchLedger {
    public static void main(String[] args) throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(2);
        if (latch.await(0, TimeUnit.NANOSECONDS)) {
            throw new AssertionError("premature opening");
        }
        latch.countDown();
        if (latch.getCount() != 1L) {
            throw new AssertionError("expected one event");
        }
        latch.countDown();
        latch.countDown();
        if (!latch.await(0, TimeUnit.NANOSECONDS)
                || latch.getCount() != 0L) {
            throw new AssertionError("expected permanent opening");
        }
        System.out.println("count: 2 -> 1 -> 0 -> 0");
    }
}
```

## 3. Память: что именно публикуется

### I03. Все contributing countDown, не только последний

Контракт памяти Java SE 21 CountDownLatch устанавливает HB от действий потока **до его countDown, пока счётчик ещё уменьшается к нулю**, к действиям другого потока **после успешного соответствующего await**. Это касается всех contributing сигналов, а не только вызова, который перевёл 1 в 0. Для timed формы успешный исход — true. Предполагается тот же экземпляр.

Пусть объект с двумя обычными полями a и b и защёлка(2) корректно переданы A, B и O. A единственный писатель a, B единственный писатель b, после сигналов никто больше их не изменяет.

```text
A: a = 67  --PO--> countDown() ----+
                                   |
                                   +-- HB по API --> O: await успешно --PO--> read a,b
                                   |
B: b = 68  --PO--> countDown() ----+
```

PO — порядок действий внутри потока. Средние стрелки обозначают гарантию API для соответствующего успешного await после нуля, а не отдельную физическую передачу permit. O после успешного await читает a=67 и b=68. Даже если A сигнализировал первым, его запись покрыта контрактом. Подробные определения и транзитивность HB — [CON-JMM](java-memory-model.md).

Если пришёл только сигнал A, timed await вернул false или ожидание закончилось IE, необходимая гарантия успешного await не получена. Нельзя на этом основании читать обычные поля как готовый результат. Другие отношения HB (например, от подтверждённого завершения потока или общего монитора) могут существовать; не утверждаем, что данные обязательно невидимы.

### I04. Сигнал после работы, не наоборот

Три отдельных контрпримера:

- Latch создан с count=0. Writer записывает x=67, вызывает no-op countDown; observer проходит await. У этой защёлки не было contributing сигнала, поэтому указанная гарантия не публикует запись x.
- Два сигнала уже открыли latch(2). Третий поток позднее записал x и вызвал countDown при нуле. Этот вызов не добавляет нужное ребро HB по контракту latch.
- Writer сначала уменьшил count=1 до0, потом записывает x=67. Возможен последовательный порядок: countDown → успешный await → чтение начального x=0 → запись67. Запись после countDown не покрыта его prior-action edge. Не обещаем, что такое чтение обязательно даст0; это допустимый SC witness, а не принудительное наблюдение устаревшего значения.

Другой корректный путь HB может публиковать данные и в этих случаях. Ошибка в том, чтобы оправдывать чтение именно отсутствующим ребром latch. Результат и статус попытки нужно записать **до** contributing countDown. Нельзя сначала объявить READY, а затем инициализировать обычные поля.

### I05. Защёлка не сериализует производителей

Два worker с общим обычным x=67 и done(2) могут оба прочитать67, вычислить68, записать68 и сигнализировать. После успешного await observer вправе увидеть68 вместо ожидаемого69. Done публикует предшествующие действия, но не делает конкурентные `x++` одной атомарной операцией и не задаёт взаимный порядок конфликтующих действий A/B. Нужен отдельный [guard](race-conditions.md), [AtomicInteger](atomics.md) или независимые слоты результатов, по одному писателю на слот. Не запускаем небезопасную гонку для «доказательства» потерянного обновления.

Для фазового запуска можно построить цепочку:

```text
controller: write config=67 -> start.countDown()
                                      |
                                HB start
                                      v
A: start.await успешно -> read config -> write slotA -> done.countDown()
B: start.await успешно -> read config -> write slotB -> done.countDown()
                                                         |
                                                     HB done
                                                         v
observer:                              done.await успешно -> read slots
```

Каждый worker получает конфигурацию по start, каждый contributing done публикует его слот observer. Если конфигурация записана controller **после** запуска потоков, одной гарантии Thread.start для этой записи недостаточно. Путь через start остаётся полезным и когда worker ещё не успел вызвать await. Если же controller читает результаты только после producer join или дополнительного result-bearing checkpoint, такие действия могут сами установить HB; тогда наблюдение нельзя приписать исключительно done. Для теории важна карта рёбер, а не результат одного запуска.

## 4. Паттерны и точный смысл события

### I06. Ready, start, done и исход попытки

| Защёлка | Кто сигнализирует | Что объявлено |
|---|---|---|
| ready(N) | N обязательств рабочих задач | Достигнут заданный checkpoint (не обязательно успешная инициализация). |
| start(1) | Controller | Разрешено начать фазу. |
| done(N) | N завершённых попыток | Опубликован исход каждой попытки. |
| tail(1), если нужен | Controller | Разрешено завершить дополнительную фазу после done. |

Ready перед вызовом start.await сообщает только, что worker дошёл до соответствующей точки кода. Он мог ещё не войти в await, а observer может не ждать в момент открытия. Это не proof actual queue membership, не гарантия одновременного выполнения. После done worker может выполнять другую работу, поэтому done=0 не заменяет join.

Пусть событие done означает **завершение попытки**, включая отмену или бизнес-ошибку. Тогда полезно сохранять явный исход SUCCESS, FAILED или CANCELLED перед countDown. Следующий полный класс задаёт одну обязанность уже допущенной задачи; controller обязан обеспечить ровно один вызов run на слот и ровно один сигнал. Стартовый gate и общая done передаются всем экземплярам. Для простоты работа — IntSupplier, её runtime-ошибка не превращается в успех. Это компонент задачи, не самостоятельный многопоточный harness.

```java
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.function.IntSupplier;

final class Attempt implements Runnable {
    enum Status { SUCCESS, FAILED, CANCELLED }

    record Outcome(Status status, int value, Throwable error) {}

    private final CountDownLatch start;
    private final CountDownLatch done;
    private final IntSupplier work;
    private Outcome outcome;

    Attempt(CountDownLatch start, CountDownLatch done, IntSupplier work) {
        this.start = Objects.requireNonNull(start);
        this.done = Objects.requireNonNull(done);
        this.work = Objects.requireNonNull(work);
    }

    @Override
    public void run() {
        try {
            start.await();
            outcome = new Outcome(Status.SUCCESS, work.getAsInt(), null);
        } catch (InterruptedException ex) {
            outcome = new Outcome(Status.CANCELLED, 0, ex);
            Thread.currentThread().interrupt();
        } catch (RuntimeException ex) {
            outcome = new Outcome(Status.FAILED, 0, ex);
        } catch (Error error) {
            outcome = new Outcome(Status.FAILED, 0, error);
            throw error;
        } finally {
            done.countDown();
        }
    }

    // Читатель вызывает только после успешного общего done.await.
    Outcome outcomeAfterDone() {
        return Objects.requireNonNull(outcome, "missing outcome");
    }
}
```

Начальное ожидание start находится внутри try: если оно прерывается, уже начатая попытка публикует CANCELLED и исполняет свою обязанность. FAILED содержит конкретное исключение, observer обязан его проверить, а Error дополнительно передаётся наружу для обработки границей потока. Никакого автоматического распространения ошибок через latch нет. При катастрофической ошибке записи исхода или невозможности завершить работу общий контроллер должен считать операцию неуспешной; этот компонент не обещает универсальную обработку всех отказов JVM. Нельзя запускать Attempt повторно или читать outcome без соответствующего HB. При полном сценарии controller дополнительно регистрирует запуски, проверяет результаты/termination и ограничивает ожидания (I10).

Если latch считает **успешно подготовленные ресурсы**, signal в finally на каждом исключительном пути был бы ложным READY. Нужен отдельный канал сообщения ошибки и решение об abort либо другой явно определённый event contract. Нельзя механически ставить countDown в finally без ответа на вопрос, что именно завершилось. Для completion-of-attempt даже при done=0 один FAILED означает, что весь batch не успешен. Роль 03 проверит это отдельным сценарием с заранее выбранным sentinel exception, а не проглатыванием произвольного Throwable.

### I07. Потерянные, лишние и чужие сигналы

| Ошибка | Аналитический результат при N=2 |
|---|---|
| Забыт второй countDown или count слишком высок | count=1 после всех фактических работ; timed0 false, обычный await может ждать навсегда. |
| A дважды сообщил об одном событии, B ещё не закончил | count=0 раньше B; защёлка не знает, что сигнал повторный. |
| Count слишком низок | Успешный await ещё не означает выполнение всех обязательств. |
| Сигнал до записи результата | Не покрывает последующую запись (I04). |
| Каждый worker получил собственный latch вместо общего | Уменьшается чужой счётчик; observer ждёт свой. |

Нельзя «переиспользовать» открытую защёлку. Для нового batch создают новый экземпляр, передаваемый именно его задачам и наблюдателям. Например, если старый worker читает изменяемое поле currentDone только при завершении, после замены поля он может уменьшить счётчик уже новой партии. Захватывайте final ссылку per batch до начала работы и передавайте её участникам; новые задачи не должны использовать старую открытую защёлку. Это протокол принадлежности события поколению, не thread ownership со стороны API.

### I08. Не начавшаяся задача и зависимость от производителя

CountDownLatch(N) предполагает N объявлений. Если создание/запуск потока или submit бросил исключение, либо задача была отменена до запуска, её run и finally могут вообще не выполниться. Счётчик не уменьшается автоматически. Один из вариантов — abort batch, прекратить ожидать успеха и очистить уже запущенные задачи. Другой — заранее определить событие как terminal disposition каждого принятого обязательства, в том числе не начавшихся, и обеспечить ровно один терминальный переход:

```text
PENDING -> RUNNING -> TERMINAL (SUCCESS / FAILED / CANCELLED)
    |
    +----> REJECTED / CANCELLED_BEFORE_START
```

Переходы из PENDING взаимоисключающие; для каждой задачи нужен согласованный протокол, например отдельная атомарная машина состояний, а не простой несинхронизированный if. Сначала публикуется окончательный исход, затем один назначенный переход исполняет единственный countDown. Нельзя уменьшить счётчик в controller на основании Future.cancel(true), а потом ещё раз в finally worker. Успешная отмена Future не означает, что уже работающий код остановлен. Для контракта «работа действительно закончилась» нельзя подменять завершение running отменой; при неподтверждённом исходе abort вместо фиктивного done. Полный протокол executor submission/cancellation вне данной темы.

Ещё одна ошибка — ждать latch, удерживая монитор, который нужен producer для выполнения события. Producer не может войти в монитор и сигнализировать, observer ждёт его. Или пул из одного рабочего потока: первая задача ждёт latch, сигнал должна дать вторая, стоящая в очереди того же пула. Это возможные циклы зависимостей, не обязательный deadlock при каждом timeout. Не запускайте демонстрацию бесконечного ожидания. [CON-LOCK](locks.md), [CON-MONITOR](monitors.md), [CON-SEM](semaphore.md) разбирают аналогичные зависимости. Timeout не освобождает чужой guard, не запускает отложенную задачу и не отменяет batch.

## 5. I09. Как выбрать механизм

| Потребность | Механизм |
|---|---|
| Однократно дождаться N объявленных событий, несколько observers | CountDownLatch |
| Дождаться прекращения конкретного запущенного потока | Thread.join; [CON-THREAD](threads.md) |
| Получить результат вычисления или сведения об ошибке/отмене | Future, отдельный контракт результата, не обязательно termination worker |
| Ограничить число одновременных операций | [Semaphore](semaphore.md) |
| Повторяющаяся встреча фиксированного числа участников перед следующей итерацией | CyclicBarrier |
| Несколько фаз и меняющаяся регистрация участников | Phaser |

У Semaphore(1) успешный acquire потребляет доступное разрешение, release делает его снова доступным; даже бинарный semaphore при таком протоколе не эквивалентен открытой защёлке, где любое число awaits могут пройти без потребления. Semaphore не является rate limiter сам по себе. Join относится к конкретному потоку, latch — к событиям, Future — к результату вычисления; done0 ничего не говорит об исключении, пока его не проверили. В отличие от rendezvous, сигнализирующие потоки latch не обязаны сами ждать других. Для одноразовой подготовки выбирают latch; при повторяющемся вычислении по раундам рассмотрите barrier/phaser. Подробные контракты последних и Future — будущие темы, не часть этой статьи.

## 6. Свидетельства и границы

### I10. Ограниченная проверка и очистка

Программа должна отличать true, false и IE. При false результат batch пока не подтверждён; решение abort или продолжить ожидание с оставшимся общим бюджетом принимает controller. Отмена ожидания сама по себе не отменяет workers. Не читать обычные неопубликованные результаты на false/IE. Не открывать ready/done искусственно ради завершения теста.

Для контролируемой проверки регистрируйте фактически запущенных участников и их исходы. Разделяйте **permission gates** (start, tail — разрешения продолжить) и **business counters** (ready, done — объявления событий). При неуспехе сначала объявите abort и откройте только разрешающие gates, затем запросите отмену/interrupt, дождитесь подтверждённого termination. Не выдавайте forced opening за успешный старт или фиктивное завершение. Не присоединяйте незапущенного worker как подтверждённо завершившего работу.

Один монотонный рабочий бюджет применяется ко всем фазам: оставшееся время вычисляют через длительность `System.nanoTime() - started`, а не сравнением абсолютных показаний. Не выдавайте полный новый timeout каждой операции. Cleanup использует отдельный общий бюджет, не случайный бесконечный join(0). Проверяйте termination, а не только cancel/done флаг Future. Учитывайте interrupt controller до и после ожидания, даже если цель join уже завершена, и поздний interrupt в cleanup; не глотайте основной сбой, независимую ошибку очистки присоединяйте один раз, не саму себя. Ошибки работников должны быть доступны и при отмене. См. принятые примеры [THREAD](../../examples/concurrency/thread-lifecycle/README.md), [LOCK](../../examples/concurrency/locks/README.md) и [SEM](../../exercises/concurrency/semaphore-limited-service/README.md).

Не используйте sleep, busy-poll или Thread.State как доказательство фактического ожидания. Внешний watchdog означает FAIL, не гарантию, что произвольный дефектный worker остановится. Контроллер не должен держать guard, необходимый для очистки. Успех требует фактических результатов, ожидаемых фаз и подтверждённого завершения, не одного счётчика.

### I11. Практика и точные ограничения наблюдений

Согласованная практика R01–03 из [плана CON-LATCH](../../docs/plans/CON-LATCH.md) интегрирована в [runner с инструкцией запуска](../../examples/concurrency/latch/README.md).

- **R01**: однопоточная матрица constructor negative/zero, count 2→1→0→0, поздние awaits, timed false/true/0/negative и изолированные preinterrupt обеих форм на открытом/закрытом latch. Не конкурентное испытание; finite false при отсутствии signaller проверяет исход, а не точное время.
- **R02**: два фактических producers, отдельный observer и controller (второй observer). Ordinary config после запуска, до start signal; готовность — intent, не очередь. Каждый пишет в свой обычный слот и сигнализирует done. Оба observer читают слоты после успешного done.await **до producer joins**; отдельная tail gate удерживает нормальный путь завершения, пока оба не подтвердили чтение. Поздний await также проходит. Все исходы и termination проверяются; никакого намеренного дополнительного producer→observer payload edge между записью и чтением. Ready до payload, start направлен controller→producer, tail после чтений, подтверждение observer направлено от observer к controller после его чтения. В runner controller читает до observed checkpoint и O join; abort flag используется только для cleanup, на нормальном пути читается до payload. Не утверждаем отсутствие всех иных HB.
- **R03**: закрытая latch1, observer сообщает intent, controller прерывает его до открытия; IE/clear при отсутствии второго interrupt, подтверждён termination, count всё ещё1, другой observer после настоящего сигнала успешно проходит. IE мог обнаружиться до входа либо во время await. Отдельная партия из двух попыток, одна SUCCESS67, другая FAILED с конкретным sentinel; done0 и чтение обоих исходов не означают успех партии. Никакой гонки interrupt против открытия.

Различайте API-контракт, аналитический SC witness и фактический запуск. Наблюдаемое значение не доказывает все допустимые исполнения JMM. Граф I03/I05 описывает логические гарантии; runner проверяет конкретные вызовы и фазы, а не заставит процессор воспроизводить слабую память. Ни queue membership, ни точный порядок возвращения из await, ни одновременное исполнение, ни starvation/fairness, ни производительность не следуют из этих испытаний. Детали AQS, внутренние CAS, парковка, CPU fences и JVM/OS вне объёма.

### I12. Что уже есть в базе

- E01 [THREAD runner](../../examples/concurrency/thread-lifecycle/README.md) — intent, interrupt и termination; здесь не повторяем весь lifecycle.
- E02 [RACE runner](../../examples/concurrency/race-conditions/README.md) и [JMM](java-memory-model.md) — gates фиксируют фазы и объясняют HB; теперь отдельное внимание many-producer publication до joins.
- E03 [MONITOR runner](../../examples/concurrency/monitors/README.md) — checkpoint не заменяет подтверждённое владение монитором.
- E04 [LOCK runner](../../examples/concurrency/locks/README.md) — cancellation intent, bounded cleanup, отличие helper HB от проверяемого механизма.
- E05 [EX-CON-SEM-01](../../exercises/concurrency/semaphore-limited-service/README.md) — intent/entered/release и подтверждение исходов, включая контроль очистки. Не копируем весь этот harness и не меняем упражнение.
- E06 [RWLOCK runner](../../examples/concurrency/rwlocks/README.md) — однопоточные scripted API controls, не наблюдение перекрытия readers. R01 здесь тоже однопоточный.

Не создаём новое упражнение, собственную реализацию latch, production batch framework или распределённый barrier. CON-BARRIER, CON-EXEC, CON-FUTURE, CON-PARK, CON-VIRTUAL, CON-FAILURES — за границами темы. Все ссылки ведут на существующие материалы; отдельный runner добавляет 03 в том же PR.

## Источники

**A — нормативные:** [CountDownLatch Java SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/CountDownLatch.html), class description, memory consistency effects, constructor, await overloads, countDown/getCount/toString; [JLS 21 §17.4.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html#jls-17.4.4), [§17.4.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html#jls-17.4.5), [Thread](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Thread.html), [InterruptedException](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/InterruptedException.html), [TimeUnit](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/TimeUnit.html), [System.nanoTime](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/System.html#nanoTime()), [Future](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Future.html), [ExecutorService](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ExecutorService.html), [RejectedExecutionException](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/RejectedExecutionException.html). Purpose comparison: [Semaphore](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Semaphore.html), [CyclicBarrier](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/CyclicBarrier.html), [Phaser](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Phaser.html). Точные loci и границы в [G1 §2](../../docs/plans/CON-LATCH.md).

**B — объяснение:** [Baeldung Guide to CountDownLatch](https://www.baeldung.com/java-countdown-latch), 26.03.2025, примеры completion, ready/start/done и пропущенного сигнала. Не копировать необусловленное ожидание и swallowed IE как безопасный harness.

**C — вопросы:** [Baeldung Java Concurrency Interview Questions](https://www.baeldung.com/java-concurrency-interview-questions), Q2–4 (соседние темы, не прямое покрытие latch); [Chernyshov deadlock question](https://github.com/ViacheslavChernyshov/java-interview-questions-and-answers/blob/597e08112ab6a57d6eac8e3c70c070da606dae73/eng/9.%20Multithreading/19.%20How%20to%20prevent%20deadlock.md); [Teamlead README](https://github.com/teamlead/java-interview-questions/blob/4c0784024412904625e1455189d3c05cba07bebf/README.md), прямое сравнение barrier/latch L1560–1580. Дополнительные прямые вопросы [InterviewExplainer](https://interviewexplainer.com/java-concurrency-interview-questions/countdownlatch-vs-cyclicbarrier-vs-semaphore), [CodeWithVenu](https://www.codewithvenu.com/blog/Interview-Tracks/Java-Interview/Concurrency/08-CountDownLatch-CyclicBarrier-QA) (в проверенных G1 фрагментах дата/версия не указаны). Исправляем упрощения о «все одновременно», «один наблюдатель», «каждый поток обязан сигнализировать» по A-L. Источники вопросов не доказывают частоту или гарантии API; никаких implementation-source/I утверждений.

## Самопроверка

1. Может ли один поток открыть latch(2)? Что изменится, если сигналов три?
2. Почему await открытой защёлки может выбросить InterruptedException?
3. Как отличить false, IE и true в timed await? Кто отменяет работу?
4. Почему результат первого signaller тоже опубликован? Что с записью после countDown?
5. Почему latch(2) не делает два x++ атомарными?
6. Что считать в finally при ошибке? Что если задача вообще не запущена?
7. Почему ready не подтверждает очередь, а done не подтверждает успешность/termination? Когда нужен join?

## Карта CL-01–38

I — аналитические блоки, E — переиспользуемые материалы, R — запланированные сценарии 03 (не наблюдения авторского этапа). R3/N0/newExercise0. Источники с точными loci — [G1 §2–3](../../docs/plans/CON-LATCH.md).

| ID | P | Раздел | I | Источник G1 | R/E (границы в тексте) |
|---|---|---|---|---|---|
| CL-01 | P0 | 1 | I01 | A-L L15–18; C-E/C-V | R01,R02 |
| CL-02 | P0 | 1 | I01 | A-L L148–154/215 | R01 |
| CL-03 | P0 | 1 | I01 | A-L L16/204–211 | R01 |
| CL-04 | P0 | 1 | I01 | A-L L17–18/206–211 | R01 |
| CL-05 | P0 | 1 | I01 | A-L L17–18 | R01,R02 |
| CL-06 | P0 | 2 | I02 | A-L L157–175 | R01 |
| CL-07 | P0 | 2 | I02 | A-L L176–203 | R01 |
| CL-08 | P0 | 2 | I02 | A-L L181–203; A-U | R01 |
| CL-09 | P0 | 2 | I02 | A-L L169–172/190–195; A-T | R01 |
| CL-10 | P0 | 2 | I02 | A-L L164–175/183–203; A-T | R03 |
| CL-11 | P0 | 1–2 | I01,I02 | A-L L15–18/209 | R02 |
| CL-12 | P0 | 2 | I02 | A-L L213–222/86 | R01,R03 |
| CL-13 | P0 | 3 | I03 | A-L L86; A-J L303–312 | R02 |
| CL-14 | P0 | 3 | I03 | A-L L86/188–203; A-J | — |
| CL-15 | P0 | 3 | I04 | A-L L86/211 | — |
| CL-16 | P0 | 3 | I04 | A-L L86; A-J | — |
| CL-17 | P0 | 3 | I05 | A-L L86; A-J; E02 | E02 |
| CL-18 | P0 | 3 | I05 | A-L L20–22/86; A-J; E01–05 | R02 |
| CL-19 | P0 | 4 | I06 | A-L L17/20–56; B-B L101–174; E02/E05 | R02 |
| CL-20 | P0 | 4 | I06 | A-L L17–18/20–56; A-T | R02 |
| CL-21 | P0 | 4 | I06 | A-L L86; B-B L175–210; A-F | R03 |
| CL-22 | P0 | 4 | I06 | A-L L17/86; B-B L126–137/177–210 | R02,R03 |
| CL-23 | P0 | 4 | I07 | A-L L15–18/209–211; C-V L728–735 | — |
| CL-24 | P0 | 4 | I08 | A-F L20–22/128; A-L L17/86 | — |
| CL-25 | P0 | 4 | I08 | A-L L18; A-F; E03/E04/E05 | E03–05 |
| CL-26 | P0 | 5 | I09 | A-T/A-F/A-L; E01 | R02,R03 |
| CL-27 | P0 | 5 | I09 | A-S/A-L; E05; C-E | E05 |
| CL-28 | P0 | 5 | I09 | A-S L15–23/A-L L16; C-T/C-E/C-V | — |
| CL-29 | P0 | 6 | I10,I11 | A-L/A-T/A-U; E01–05 | R01–03 |
| CL-30 | P0 | 6 | I10 | A-T/A-U/A-F; E01/E03–05 | R02,R03 |
| CL-31 | P1 | 2 | I02 | A-L L103–139/206 | R01 |
| CL-32 | P1 | 2 | I02 | A-L L213–232 | R01 |
| CL-33 | P1 | 4 | I07 | A-L L16/211; E02 | — |
| CL-34 | P1 | 2 | I02 | A-L L176–203; A-U | R01 |
| CL-35 | P1 | 6 | I10 | A-L/A-F/A-T; E05 | R02,R03 |
| CL-36 | P2 | 6 | I11 | A-L; C-V | — |
| CL-37 | P2 | 3,6 | I03–05,I11 | A-L/A-J; E02/E03 | R02,E02 |
| CL-38 | P2 | 6 | I12 | G0/A-F/A-S | E01–06 |
