# CON-QUEUE — BlockingQueue, bounded buffers и producer–consumer

**Java SE 21, без preview · Middle, дополнительные нюансы Middle+.** [Принятый план BQ01–52](../../docs/plans/CON-QUEUE.md). Предпосылки: [COL-CONCURRENT](../02-collections/concurrent.md), [MONITOR](monitors.md), [LOCK](locks.md), [JMM](java-memory-model.md), [THREAD](threads.md).

Представим сервис, в котором одни потоки получают задания, а другие обрабатывают их. Если задания поступают быстрее обработки, нельзя бесконечно накапливать их в памяти. Если заданий нет, незачем постоянно опрашивать список. Нужен общий буфер и согласованный способ ожидать место или элемент. Producer — участник, который создаёт и передаёт задание; consumer — участник, который получает и обрабатывает его. Приём задания, извлечение из очереди, успешное выполнение и завершение потока — разные события.

## 1. Контракт операций

### I01. Queue и BlockingQueue

`java.util.Queue<E>` задаёт операции с головой очереди, но не гарантирует потокобезопасность, FIFO для каждой реализации или ожидание. `java.util.concurrent.BlockingQueue<E>` расширяет Queue потокобезопасными операциями и формами ожидания доступного места/элемента. Порядок головы зависит от реализации.

| Операция | Исключение при недоступности | Специальный результат | Ожидание без срока | Ограниченное ожидание |
|---|---|---|---|---|
| Вставить | add(e): true или IllegalStateException | offer(e): true/false | put(e): void при успехе | offer(e,time,unit): true/false |
| Извлечь голову | remove(): элемент или NoSuchElementException | poll(): элемент/null | take(): элемент | poll(time,unit): элемент/null |
| Посмотреть голову | element(): элемент или NoSuchElementException | peek(): элемент/null | — | — |

Таблица описывает именно исходы при отсутствии места/доступного элемента, а не все исключения валидации. Не всякая реализация имеет верхнюю границу вместимости; например, приоритетная очередь не имеет логического ограничения вместимости. DelayQueue специально ограничивает доступность головы сроком её истечения, SynchronousQueue не хранит элементы. Их особенности — I06–I08.

При положительном результате вставки объект принят очередью или передан партнёру согласно контракту реализации. Это не гарантия успешной обработки. `remove(Object o)` — другая перегрузка: удаляет один равный элемент (если есть), возвращает boolean; не обязательно голову, не ждёт появления элемента. Для очереди [67,7] remove(7) может удалить 7, оставив 67. Peek/element не удаляют. Нет блокирующей или timed формы peek.

### I02. Аргументы, interrupt, timeout и статический тип

BlockingQueue не допускает null в качестве элемента. Вставка null бросает NullPointerException; null от poll означает отсутствие доступного элемента (в timed форме — не удалось дождаться), а не служебное сообщение от производителя. Отдельные реализации могут бросать ClassCastException при несовместимом типе/сравнении и IllegalArgumentException при других ограничениях. ArrayBlockingQueue и bounded LinkedBlockingQueue требуют положительную capacity; положительная initial capacity PriorityBlockingQueue задаёт начальный размер, не верхний предел. Разбираем изолированные недопустимые аргументы, не угадываем порядок проверки при их сочетании.

Для ABQ или LBQ при отсутствии конкурентов и чистом interrupt status timed offer/poll с нулевым или отрицательным временем допускают немедленную попытку: если место/элемент доступен, она может успешно завершиться; иначе false/null без ожидания изменения условия. Это не строгая верхняя граница времени всего вызова, включая получение внутреннего lock и планирование. Interruptible waiting может закончиться InterruptedException (IE), а не false/null. API «wait if necessary» не даёт универсального правила приоритета preinterrupt для всех реализаций и всех быстрых путей. Прерывание передают вызывающему или обрабатывают как отмену с сохранением/восстановлением статуса в согласованной точке, см. [THREAD](threads.md). Не поглощать IE пустым catch и не повторять работу, считая её успешной.

**Статический тип важен.** Интерфейс BlockingQueue объявляет IE в put и timed offer. Конкретные PriorityBlockingQueue, DelayQueue и LinkedTransferQueue для этих операций не объявляют checked IE и не ждут свободного места. Например, следующий полный класс компилируется с разными объявлениями throws, хотя передать ему можно один объект PBQ.

```java
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.TimeUnit;

final class QueueSignatures {
    static boolean throughInterface(BlockingQueue<Integer> q)
            throws InterruptedException {
        q.put(67);
        return q.offer(7, 0, TimeUnit.NANOSECONDS);
    }

    static boolean throughConcrete(PriorityBlockingQueue<Integer> q) {
        q.put(67);
        return q.offer(7, 0, TimeUnit.NANOSECONDS);
    }
}
```

Второй метод не становится wait-free только потому, что не объявляет IE. Первый должен учитывать статический контракт, даже когда передан PBQ. Не добавляем новый compile-negative: в [существующей практике COL-CONCURRENT](../../examples/collections/concurrent-tradeoffs/README.md) уже есть N01/N02 для Queue.put и checked exception BlockingQueue.take.

## 2. Вместимость и выбор реализации

### I03. Снимок состояния не резервирует место

При capacity=1 два producer могут увидеть remainingCapacity()==1, затем один успешно выполнит offer(67), другой получит false от offer(7). Проверка остатка не резервирует место. У очереди без собственной границы capacity remainingCapacity возвращает Integer.MAX_VALUE; это не гарантия наличия такой памяти. Аналогично !isEmpty() не гарантирует последующий poll != null. Решение о допуске строится на результате собственной операции; size/remainingCapacity/contains — наблюдения. При конкуренции нельзя считать последовательность отдельных чтений атомарным снимком.

По контракту отдельные операции BlockingQueue потокобезопасны и дают атомарный эффект операции очереди; это не транзакция нескольких вызовов. Bulk Collection methods (addAll, containsAll, retainAll, removeAll и т. п.) не обязательно атомарны, если конкретная реализация не оговорила иное. Например, addAll двух элементов в пустую очередь capacity1 может вставить первый, затем бросить исключение; нельзя предполагать откат или обязательный конкретный остаток для каждой реализации.

### I04. drainTo и частичный эффект

`drainTo(destination)` переносит доступные элементы, `drainTo(destination,maxElements)` ограничивает число переносимых. Аналитический пример без конкурентов: FIFO ABQ содержит [67,7,9], max=2, mutable ArrayList пуст; возвращается2, список [67,7], head9 остаётся. Источник нельзя передать как destination (IAE), null destination вызывает NPE. Используйте отдельную подходящую mutable коллекцию.

Контракт прямо предупреждает: если добавление в destination бросит исключение, элементы могут оказаться в одной, обеих или ни в одной коллекции. Не заявляем универсальную атомарность, rollback или согласованный снимок двух объектов. Если destination изменяется конкурентно во время переноса, поведение не определено контрактом. Итерация и произвольное удаление не становятся операциями извлечения головы. Детали конкретных iterator contracts — [COL-CONCURRENT](../02-collections/concurrent.md).

### I05. ArrayBlockingQueue и LinkedBlockingQueue

| Реализация | Ёмкость и порядок элементов | Политика допуска |
|---|---|---|
| ArrayBlockingQueue (ABQ) | Положительная фиксированная capacity, хранение в массиве, FIFO | Конструктор с fairness=true: FIFO-доступ ожидающих producer/consumer; по умолчанию порядок доступа не гарантирован. |
| LinkedBlockingQueue (LBQ) | FIFO, связанные узлы; можно задать положительную capacity, по умолчанию Integer.MAX_VALUE | Нет общей гарантии fair FIFO ожидающих. |

У LBQ «по умолчанию очень большая» не означает бесконечная память. Heap может закончиться раньше достижения числа Integer.MAX_VALUE. Нельзя из формы хранения или флага fairness вывести универсальное превосходство по throughput. Не переносим внутренние lock claims из других реализаций в публичный контракт.

Три разных порядка: вставка, извлечение и завершение обработки. C1 и C2 — два потребителя общей очереди; стрелки показывают последовательность действий каждого из них.

```text
Очередь FIFO: 67 -> 7
C1: take -> 67 -------- длинная работа -------- finish(67)
C2:          take -> 7 -- finish(7)
```

Стрелки показывают порядок извлечений и возможное завершение обработки в обратном порядке. FIFO относится к элементам в порядке успешных вставок, не к времени начала put и не к скорости исполнения consumer. Fairness ожидающих — отдельное свойство реализации, не строгий порядок завершения или обещание отсутствия starvation от планировщика.

### I06. SynchronousQueue — встреча, а не буфер из одного элемента

SynchronousQueue (SQ) не имеет внутренней ёмкости, даже одного места. Каждая вставка требует соответствующего приёма другим потоком. Без партнёра immediate offer возвращает false, immediate poll — null; put/take могут ждать партнёра, timed offer/poll ограничивают ожидание. При встрече соответствующие операции могут обе успешно завершиться.

Методы просмотра очереди описывают её как пустую коллекцию, но это не исключает встречу участников: size()==0, remainingCapacity()==0, isEmpty()==true, peek()==null, iterator пуст даже если имеются ожидающие producers. Это не означает, что poll обязательно вернёт null: он может встретить ожидающего producer. Snapshot не резервирует партнёра. Унаследованный element() вызывает peek и бросает NoSuchElementException даже при возможной встрече с producer; в отличие от remove(), который пытается получить элемент через poll.

Fair mode true задаёт FIFO-доступ ожидающих потоков, default не гарантирует такого порядка. Не обещает глобальный порядок выполнения после встречи. SQ — BlockingQueue, но не TransferQueue. Получение партнёром означает передачу элемента, не конец его обработки. В интегрированном R03 проверяется передача между двумя действительно запущенными потоками, не позиция в очереди и не фактическое блокирование.

### I07. PriorityBlockingQueue

PBQ логически не ограничена по вместимости: put/offer не ждут capacity и при корректном элементе не отказывают из-за заполненности (не гарантируют успешную аллокацию; возможен OutOfMemoryError). Initial capacity не максимальная. Take и timed poll всё равно могут ждать доступный элемент. Голова определяется natural order или Comparator; для natural order элементы должны поддерживать требуемое сравнение.

Без конкуренции вставки 67,7,9 дают извлечение 7,9,67 при естественном порядке. Равный приоритет не гарантирует FIFO; если он нужен, спроектируйте вторичный ключ порядка и соответствующий comparator. Iterator не обещает отсортированный обход. Изменение ключа уже помещённого элемента не обещает перестроения приоритета, безопасное изменение — отдельный протокол. См. [COL-HEAP](../02-collections/priority-queue.md); не повторяем реализацию heap.

### I08. DelayQueue, TransferQueue и соседние API

**DelayQueue<D extends Delayed>.** Логически unbounded очередь, где голова — элемент с наиболее ранним сроком истечения, даже если этот срок ещё в будущем. Delayed.getDelay(unit) ≤ 0 означает истечение; compareTo должен быть согласован с getDelay. Например, один элемент A с положительным остатком: size=1, peek=A и унаследованный element()=A, но poll() возвращает null, remove() бросает NoSuchElementException при отсутствии expired head. Take/timed poll ждут доступный истёкший элемент. Если B уже истёк и расположен раньше A, можно получить B. Это явно документированная специфика DelayQueue, не противоречие к общей таблице BQ. Remove(Object) может удалить и неистёкший элемент. DrainTo переносит доступные истёкшие элементы. Put/offer не ждут capacity; это не hard latency guarantee.

Для локального относительного срока delayed item обычно используют elapsed nanoTime, а не сравнение абсолютных nanoTime с epoch (см. [PARK](lock-support.md)). Не проверяем реальное истечение sleep или точной длительностью в этой теме. Полная реализация Delayed не требуется.

**TransferQueue<E>.** Transfer добавляет семантику receipt: transfer(e) ждёт, пока consumer получит именно элемент; обычный put может только поместить его в очередь. При IE во время ожидания transfer элемент не остаётся в очереди. TryTransfer(e) без ожидающего consumer возвращает false и **не оставляет** элемент в очереди. Timed tryTransfer ждёт получение до истечения времени; false или IE при таком ожидании не оставляют элемент enqueued. Успешная передача не подтверждает обработку. HasWaitingConsumer/getWaitingConsumerCount — диагностические оценки, не резервирование получателя. В LinkedTransferQueue (LTQ) логически неограниченное linked хранение, FIFO **для элементов данного producer** согласно class contract; size требует traversal, может быть неточным при изменениях. Не делаем из этого строгого глобального порядка вызовов разных producers. В изолированной очереди без peer tryTransfer(67) и timed0 tryTransfer(67) дают false и пустую очередь; обычный offer(67) может принять элемент, poll получить67.

**Другие варианты:** ConcurrentLinkedQueue — concurrent unbounded FIFO с неблокирующим в смысле API offer/poll (нет put/take/timed waiting API); LinkedBlockingDeque — optionally bounded, блокирующие операции у обоих концов, если нужен deque. Не делаем blanket progress/performance claims. [COL-SEQUENTIAL](../02-collections/sequential.md) объясняет Queue/Deque как интерфейсы; [COL-CONCURRENT](../02-collections/concurrent.md) — выбор коллекций и уже принятые пределы.

| Потребность | Что рассмотреть |
|---|---|
| Ограничить число элементов в FIFO | ABQ / bounded LBQ |
| Передача непосредственно ожидающему получателю | SQ |
| Приоритетная доступная голова | PBQ |
| Получать только истёкшие по времени элементы | DelayQueue |
| Опционально ждать фактический приём элемента | TransferQueue / LTQ |
| Операции у обоих концов с ожиданием | LinkedBlockingDeque |
| Опрос FIFO без API ожидания места/элемента | ConcurrentLinkedQueue |

## 3. Память и владение данными

### I09. HB для того же элемента

Контракт памяти Java SE21 BlockingQueue: действия потока до помещения объекта в очередь happen-before действий после доступа к этому элементу или его извлечения из очереди другим потоком. Именно **тот же элемент**, а не любое действие с той же очередью. Не нужно знать внутренний lock или предполагать конкретный fence.

На схеме производитель и потребитель работают с одной очередью и одним экземпляром payload. Стрелки PO обозначают порядок внутри потока; отдельная стрелка HB показывает гарантию публикации данных.

```mermaid
flowchart LR
    A["Producer: payload.value = 67"]
    B["Успешное помещение payload"]
    C["Consumer: получение того же payload"]
    D["Consumer: чтение value = 67"]
    A -->|"PO"| B
    B -->|"тот же элемент"| C
    C -->|"PO"| D
    A -->|"HB по API"| D
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d
    classDef waiting fill:#fef3c7,stroke:#b45309,color:#78350f
    classDef release fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    class A initial
    class B active
    class C release
    class D active
```

Стрелки PO — порядок внутри потока; связь между помещением и получением обозначает соответствие элемента, а отдельная стрелка A→D — гарантию HB между действиями до помещения и после получения. Это не утверждение о внутреннем SW действии JDK. Серый — подготовка, зелёный — действие участника, синий — соответствующее получение. Если производитель единственный записывает поле и после помещения никто его не меняет, потребитель читает 67. Если объект только просмотрен через peek, также нужно проверить предпосылку доступа к тому же элементу; peek не выдаёт ownership или обязательство эксклюзивной обработки.

Ниже небольшой компонент PayloadChannel. Производитель вызывает send(), создаёт объект Payload и записывает его обычное поле до успешной вставки. Потребитель вызывает receive() на том же экземпляре PayloadChannel и читает поле полученного объекта. Управляющий поток запускает обоих участников, не меняет данные и не создаёт дополнительной публикации после записи до чтения. Бюджет общий, положительный и конечный. Это компонент, а не полноценный стенд обработки партии.

```java
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class PayloadChannel {
    static final class Payload {
        int value;
    }

    private final BlockingQueue<Payload> queue =
            new ArrayBlockingQueue<>(1);

    void send(long started, long budgetNanos)
            throws InterruptedException, TimeoutException {
        Payload p = new Payload();
        p.value = 67;
        if (!queue.offer(p, remaining(started, budgetNanos),
                TimeUnit.NANOSECONDS)) {
            throw new TimeoutException("admission");
        }
    }

    int receive(long started, long budgetNanos)
            throws InterruptedException, TimeoutException {
        Payload p = queue.poll(remaining(started, budgetNanos),
                TimeUnit.NANOSECONDS);
        if (p == null) {
            throw new TimeoutException("receipt");
        }
        return p.value;
    }

    private static long remaining(long started, long budgetNanos)
            throws TimeoutException {
        long left = budgetNanos - (System.nanoTime() - started);
        if (budgetNanos <= 0 || left <= 0) {
            throw new TimeoutException("budget exhausted");
        }
        return left;
    }
}
```

Метод send не возвращает ссылку для последующей мутации; receive возвращает прочитанное значение. Исключения передаются управляющему потоку для отмены и очистки. Не называем этот метод retry-safe или exactly-once. Если результат не подтверждён, это не означает откат совершившейся операции.

### I10. Что публикация не гарантирует

Ошибочный SC-сценарий: producer помещает p с value=0, consumer извлекает p и читает0, producer записывает67 позже. Запись после помещения не входит в оговорённую гарантию. При конкурентной последующей мутации может возникнуть data race; публикация ссылки не делает объект immutable или thread-safe. Нужен собственный протокол для всех последующих accesses. Failed offer не является успешным помещением; poll null не является доступом к элементу. Извлечение другого объекта не доказывает требуемую same-item цепочку. Не утверждаем, что иных HB нет.

В тесте потребитель должен быть запущен **до** записи payload. Сигнал о намерении ждать, отправленный потребителем управляющему потоку до записи, не публикует данные в обратном направлении. Если после записи controller открывает для consumer ещё один latch или запускает его только тогда, это альтернативная публикация. Submit/start, latch, обнаружение interrupt и join имеют собственные условия HB. Чтение actual payload выполняется внутри получившего потока до report/join, без дополнительного inbound helper после записи. Отчёт controller после termination — не доказательство, что именно очередь опубликовала данные до целевого чтения.

В нормальной партии из нескольких задач все data reads и настоящие processed acknowledgements должны произойти **до** отправки coordinator любых STOP. Иначе STOP, помещённый после producer join, может стать альтернативной публикацией к consumer до ещё не совершившегося чтения. Отдельный outbound acknowledgement после чтения направлен consumer→controller. Не претендуем на отсутствие всех возможных внутренних HB JDK; доказательство опирается на нормативный контракт очереди. См. [JMM](java-memory-model.md), [LATCH](countdown-latch.md), [PARK](lock-support.md).

## 4. Существующая учебная очередь на мониторе

### I11. Инвариант и while

В репозитории уже есть [BoundedBlockingQueue.java](../../labs/concurrency/src/main/java/labs/concurrency/BoundedBlockingQueue.java) (исходный blob 8f52af6df0f357b6ccc0c7eb1841be4ed62ac936, F01). Это небольшой собственный класс, **не реализация интерфейса BlockingQueue**. Capacity final и положительна, ArrayDeque private, начальная size0. Put/take/size синхронизированы на this (доступный извне объект, не private lock). Capacity() читает final поле. Put проверяет nonnull под монитором, затем пока size==capacity вызывает wait, после доступности добавляет в конец. Take пока empty вызывает wait, после доступности удаляет первый.

Инвариант 0≤size≤capacity сохраняется индукцией: при входе корректное состояние, под одним монитором put добавляет1 только при size<capacity, take вычитает1 только при size>0, внешней мутации deque нет. Проверка равенства capacity достаточна при этом инварианте. FIFO следует из addLast/removeFirst и порядка фактических вставок. Это доказательство для имеющегося исходника, не для любого изменённого буфера.

Wait освобождает монитор this и перед нормальным возвратом либо выбросом IE восстанавливает его владение. Это не автоматическое освобождение других locks. Пока consumer A ожидал, producer мог добавить один элемент, а consumer B — забрать его раньше, чем A снова захватит монитор. Поэтому while(empty) обязателен: при возврате A вновь проверяет условие; spurious wakeup — ещё одно основание. При if можно попытаться удалить из пустой очереди. Аналогично full для producer. Нет FIFO fairness между ожидающими потоками.

### I12. notifyAll и HB

Оба типа ожидающих используют один wait set this. После успешной вставки/удаления очередь вызывает notifyAll под тем же монитором. Потоки получают возможность снова конкурировать за монитор и проверить свои предикаты; notify выбирает произвольного ожидающего, возможно неподходящей категории. См. существующий [MONITOR](monitors.md), I10, пример неподходящего waiter в ограниченном буфере, а не новый runnable hang. NotifyAll не гарантирует, что конкретный producer или consumer немедленно продолжит работу. Вариант с ReentrantLock и отдельными Conditions notEmpty/notFull может направлять signal нужной категории; await всё равно требует while, корректное владение и повторный захват. См. [LOCK](locks.md). Класс не переписываем.

Для обычного поля payload=67, записанного до put, производитель освобождает монитор this при выходе из успешного put. Это освобождение synchronizes-with последующим захватом того же монитора потребителем в take (включая повторный захват после wait). Чтение поля после take следует по порядку действий потребителя. Транзитивно получаем HB от записи к чтению, если извлечён тот же объект и нет дальнейшей записи. NotifyAll сам не является отдельным ребром публикации, а изменение состояния и unlock важны. См. [JMM](java-memory-model.md). Переносить этот мониторный proof на любую JDK BlockingQueue как описание её реализации нельзя.

### I13. Pending interrupt: специфический fast path

Сравним изолированные сценарии данного класса, без конкуренции и второго interrupt, с валидным nonnull элементом.

| Начальное состояние и действие | Результат с заранее установленным флагом |
|---|---|
| Пустая очередь, take() | false guard для извлечения, wait обнаруживает interrupt, IE, статус очищен, size0 |
| Полная очередь, put(67) | false guard для вставки, wait обнаруживает interrupt, IE, статус очищен, прежний элемент остаётся |
| Есть место, put(67) | Не вызывается wait, вставка успешна, флаг остаётся |
| Есть элемент, take() | Не вызывается wait, извлечение успешно, флаг остаётся |

Вход в synchronized сам не является interruptible acquisition. На быстрых путях нет явной проверки флага; метод объявляет IE из-за wait, но это не означает обязательный IE при любом pending interrupt. Для JDK BQ нельзя обобщать эту таблицу. Вызывающий определяет политику отмены; intentional clear у отдельного test worker допустим только в изолированном контроле. Конструктор отклоняет capacity<=0, put(null) — NPE. Нет timed методов, close, offer/poll или полного production контракта.

## 5. Bounded buffer и перегрузка

### I14. Вместимость очереди не равна всему outstanding work

Capacity=2 ограничивает число **помещённых, но ещё не извлечённых** элементов. Два consumer могут уже держать по одному заданию, producer — ещё одно подготовленное, но не помещённое. В таком примере одновременно существует до пяти payload (2+2+1), а не два. Нет ограничения числа байт, общего числа submitted задач, времени обработки или запросов в секунду. Чтобы ограничить общий lifetime операции, нужен дополнительный admission protocol, например [Semaphore](semaphore.md), где разрешение удерживается до нужного этапа завершения.

При перегрузке возможны разные политики: put ждёт место; offer позволяет явно отклонить, отбросить или перенаправить задачу; timed offer ограничивает время ожидания места в пределах общего бюджета. Upstream throttling уменьшает скорость поступления. Выбор зависит от смысла отказа: не молча потерять принятую задачу, не бесконечно retry на false, не выдать полный новый timeout на каждую попытку. Если внешняя система требует подтверждения, отдельно договоритесь о результате admission и business outcome. Unbounded очередь может отложить проявление перегрузки, но не сделать capacity бесконечной.

### I15. Зависимость, которая мешает освобождению места

P — производитель, C — потребитель общей заполненной очереди. G — дополнительная блокировка, которую должен получить потребитель. Стрелки обозначают последовательность действий и зависимость от освобождения ресурса.

```text
P удерживает guard G -> put в полную очередь -> ждёт места
C должен получить G перед take -> ждёт G, не освобождает место
```

Это аналитический цикл, если иных enabling actors нет. BlockingQueue не освобождает произвольный G за caller. Другой сценарий: единственный worker пула выполняет producer, ждёт место, consumer стоит в очереди того же пула. Таймаут может позволить выйти из ожидания, но не гарантирует разрешение всех зависимостей или прекращение выполняемого callback. Не воспроизводим намеренный deadlock. См. [LOCK](locks.md), [BARRIER](barriers.md), [EXEC](executors.md) и [FAILURES](failures.md).

## 6. Протокол завершения и учёт работы

### I16. Typed STOP только после завершения производства

В BlockingQueue нет intrinsic close/shutdown, а null запрещён. Для конечной партии в FIFO возможен явно типизированный контрольный элемент, не совпадающий с бизнес-данными. Например:

```java
sealed interface QueueMessage permits Data, Stop {}

record Data(int id, int value) implements QueueMessage {}

enum Stop implements QueueMessage {
    INSTANCE
}
```

Это фрагмент объявления типов, не runnable harness. В проверке publication ordinary payload используем отдельный изменяемый data carrier с записью поля после start, а record выше только иллюстрирует разделение типов. Для приоритетных/отложенных очередей нужен другой proof расположения STOP; здесь ABQ FIFO и фиксированные consumers.

Два производителя создают по три уникальных задания, два потребителя обрабатывают их. Управляющий поток запускает всех, подтверждает нормальное завершение обоих производителей и получает шесть подтверждений **после фактической успешной обработки**. Только затем он отправляет два STOP через offer с ограниченным временем ожидания; перед началом отправки оба потребителя ещё живы. Каждый consumer прекращает чтение после своего первого STOP. На normal path проверяем оба действительных приёма STOP, termination и empty после joins. Ни один producer не может послать данные позже, чем controller начинает отправлять STOP. Ack не выполняется в finally для неуспешной обработки.

```mermaid
flowchart TB
    A["P1/P2: по 3 уникальных Data"]
    B["C1/C2: получают и обрабатывают Data"]
    C["Controller: оба producer завершены нормально"]
    D["6 подтверждений успешной обработки"]
    E["Controller: 2 typed STOP"]
    F["C1/C2: выход после первого STOP"]
    G["Подтверждённое завершение и сверка"]
    A -->|"помещение"| B
    A -->|"normal termination"| C
    B -->|"ack после обработки"| D
    C --> E
    D --> E
    E -->|"FIFO очередь"| F
    F --> G
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d
    classDef waiting fill:#fef3c7,stroke:#b45309,color:#78350f
    classDef release fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    class A,B active
    class C,D waiting
    class E release
    class F,G active
```

Стрелки обозначают зависимости нормального протокола, не фиксированное расписание; обе предпосылки C и D нужны до E. Жёлтый — условия допуска следующей фазы, синий — служебные сообщения, зелёный — работа/проверка. Нет утверждения одновременности. В этой партии processed-before-STOP также изолирует target data reads от возможной публикации через STOP после producer join.

Ошибка: каждый producer отправляет poison pill после собственных данных независимо от других. При одном consumer быстрый P1 может послать STOP, consumer завершится, затем медленный P2 отправит Data, которое некому обработать. При отказе или отмене до start P2 может вообще не выполнить finally. Число pills не гарантирует правильный lifecycle. Если событие — normal completion, не объявляем его из finally на каждом ошибочном пути. Нужны глобальное согласование и отдельные failure outcomes.

### I17. Извлечение не равно обработке

| Состояние задания | Что подтверждено |
|---|---|
| Prepared | Создан payload, admission ещё не подтверждён |
| Accepted | Успешная вставка/передача |
| Received | Consumer действительно получил элемент |
| Processed | Business action успешно завершилась |
| Failed / abandoned / unknown | Ошибка или abort; требуется явный учёт, не фиктивный успех |

Пусть потребитель получил элемент со значением 67, но выбросил контрольное исключение до подтверждения обработки. Элемент уже извлечён, автоматического отката нет. Нельзя считать его обработанным или отправлять фиктивное подтверждение. Retry может привести к дублированию эффекта, если работа частично выполнена; idempotency, durable delivery, транзакции и exactly-once — отдельные задачи. При сбое вставка STOP в ограниченную очередь без таймаута может ждать бесконечно, если полная очередь осталась без живых consumers. Поэтому controller ограничивает все admission/waits общим бюджетом, наблюдает failures/abort, отменяет участников и проверяет termination; **не фабрикует** data, STOP или countDown ради разблокировки аварийного пути.

Успешный сценарий сверяет уникальные ID и поля, отдельно accepted/received/processed и две остановки, не только totals. При failure сохраняется фактически известный эффект операций или unknown/abandoned; interrupt не откатывает уже выполненную вставку или извлечение. Нельзя склеивать локальные списки двух consumers и утверждать, что это точный глобальный dequeue order. Ни успешное получение, ни Future.cancel, ни shutdown не гарантируют прекращение работы или результат. См. [THREAD](threads.md), [LATCH](countdown-latch.md), [FUTURE](futures.md) и [EXEC](executors.md).

## 7. I18. Ограниченная проверка, legacy repair и границы свидетельств

### Исходные тесты и утверждённые исправления

Прямо прочитаны [исходный класс](../../labs/concurrency/src/main/java/labs/concurrency/BoundedBlockingQueue.java), [тесты](../../labs/concurrency/src/test/java/labs/concurrency/BoundedBlockingQueueTest.java) и [README лаборатории](../../labs/concurrency/README.md) на BASE плана (F01–05 в [G1 §5](../../docs/plans/CON-QUEUE.md)). F01–05 относятся к историческому BASE, а не к интегрированным исправленным тестам и README.

F02: старые T02/T03 (blob661f85be725560f94d77e4c53c2a06247ffd17b2, L27–67) запускают один worker через executor, ожидают TimeoutException от Future.get(100ms), затем controller меняет условие (put или take). TimeoutException говорит только, что future не предоставил результат к истечению ожидания. Задача могла даже не начать исполнение. Это не доказательство входа в wait, физического блокирования, правильного monitor state или длительности ожидания; get timeout сам не отменяет задачу; см. [FUTURE](futures.md).

Более серьёзная проблема — try-with-resources с ExecutorService.close. Если до enabling action controller получает неожиданное исключение, например после timeout до put, close выполняет orderly shutdown и ждёт termination. Worker, которому нужен элемент/место, может всё ещё ждать, а controller уже не выполнит enabling action. Обычная исключительная ветка не прерывает worker и не имеет бюджета cleanup. При interrupt во время close API пытается остановить задачи как shutdownNow, затем продолжает ожидать завершения, восстанавливая флаг; это тоже не hard bound (см. [EXEC](executors.md) и [FAILURES](failures.md)). Возможность зависания — **статический анализ**, не воспроизведённый hang и не утверждение, что всякий exception path зависает.

F03: последовательный T01 проверяет FIFO67,7, size и capacity, но выполняет unbounded put/take прямо в тестовом controller; аналогично заключительный take T03. При регрессии такие вызовы сами могут не вернуться. В текущих тестах семантика сохранена: потенциально блокирующие вызовы custom queue выполняют зарегистрированные workers, наблюдаемые через bounded coordination/join. Не позволяем controller ждать монитор дефектной очереди на аварийном пути. F04: реализованы отдельные interrupt/validation и чтение обычного поля payload самим consumer до report/join. F05: не строим вторую custom queue и не дублируем прежние COL quiescent controls. Класс BoundedBlockingQueue.java остаётся byte-for-byte.

Интегрированная практика legacy:

- T01: зарегистрированный поток проверяет вместимость 2, FIFO 67/7, size/capacity, а также изолированные недопустимую вместимость и null; контроллер подтверждает завершение.
- T02: consumer intent перед take пустой очереди, затем разрешён producer, записывает ordinary payload67 после старта и intent consumer, put; чтение actual payload внутри consumer до report/join. Intent не означает entry в wait; не использовать Future.get timeout как доказательство.
- T03: capacity1, действительная инициализация7 в worker, producer intent перед put67, только затем разрешить remover, который получает7 и затем67. Все операции custom queue в зарегистрированных workers, нормальное завершение и исходы.
- T04: в четырёх изолированных случаях поток заранее устанавливает собственный флаг прерывания. При пустой take или полной put получаем IE, очищенный флаг и неизменённую очередь; при доступной операции — успех и сохранённый флаг, который намеренно очищается в тестовом потоке. Четыре именованных @Test для T01–04 и ещё шесть для H01–06 относятся к собственному стенду учебной очереди. Десять объявлений методов не доказывают десять фактических выполнений.

### Standalone runner

[Runner и инструкция запуска](../../examples/concurrency/blocking-queues/README.md). R01 — incremental quiescent API: LBQ bound/default, ABQ drainTo/inspect/remove, PBQ distinct priorities/growth, LTQ no-peer tryTransfer immediate/timed0 false no enqueue, offer/poll. R02 — ABQ cap1 clear flag, full timed offer false без remover, empty timed poll null без producer, available zero/negative immediate success. Короткий положительный локальный timeout (20ms) подчинён общему бюджету. Проверяется исход actual queue method, не физический blocking/latency. R03 — SQ выбранный fairness mode, no-partner controls и zero collection view, два реальных started участника до permission release, bounded timed offer/poll и actual67, оба terminated, не доказательство waiter fairness. R04 — ABQ cap2, 2×3 unique ordinary payloads, два consumers, normal protocol I16/I17 с reads до STOP/joins/inbound helpers; отдельно actual received item затем sentinel до ack, abort остальных без fake work. Все data writes после старта участников, проверяем поля, принятые/извлечённые/обработанные ID, два STOP и empty; не фиксированный порядок interleaving.

Четыре stable stdout lines в эталонном fixture: R01 api-contrasts=true; R02 timed-boundaries=true; R03 rendezvous=67; R04 accepted=6 processed=6 stops=2. Три независимых запуска JVM по четыре совпавшие строки — это не 12 JUnit-тестов. R04 abnormal/H silent. DelayQueue только аналитически. Существующая практика COL already covers quiescent empty/full/null/zero and N01/N02, новых N и самостоятельных упражнений нет.

### Общий бюджет и две независимые проверки harness

На каждый независимый сценарий выделяется общий бюджет работы **8 с** и отдельный общий бюджет очистки **3 с**. Использовать nanoTime subtraction, positive remaining перед каждым wait/offer/poll/join, min(remaining,target) для short timed controls, исключения только intentional isolated boundary cases. Timeout не успех normal transfer. Join(Duration.ofNanos(left)) при left>0 плюс подтверждение started и terminated, не случайный join(0). Работа и cleanup не получают новый полный бюджет на каждого worker. Не обещаем hard duration при остановке планировщика.

Register before start/remove on failure; на abort сначала выставить abort, затем открыть только permission gates, прервать actual started children, recheck abort до бизнес-операции. Не добавлять data/STOP/ack для фиктивного успеха. Не читать failure slot без отдельного valid HB (termination или корректный outbound failure signal). Primary сохранить по identity, независимые secondary присоединить once, не self suppression. Controller pending flag проверить до/после ожидания, включая completed join, при cleanup сознательно собрать/очистить его для bounded joins, учитывать IE и поздний interrupt, восстановить перед выходом. Unconfirmed termination — FAIL. Custom synchronized acquisition не interruptible: daemon допускается лишь в JUnit для containment неуспешного теста с явным FAIL и внешним watchdog; standalone non-daemon, watchdog всегда FAIL. Не создавать нарочно hanging mutant. В текущих BlockingQueueProbe и BoundedBlockingQueueTest размеченная контролируемая queue operation или permission await с закрытым набором источников и запросом stop конкретному actor даёт связь именно с наблюдённым IE. Независимый IE до abort, доставленный позднее, сохраняется, а неразмеченный IE помечается unknown и тоже сохраняется. Никакого вывода об источнике interrupt только из флага, типа или времени; ожидаемая отмена не маскирует отсутствие требуемого transfer. См. R1 в README практики.

H01–06 предусмотрены **отдельно в каждом из двух стендов**: флаг прерывания перед контрольной точкой; флаг перед повторным join завершённого потока; прерывание на входе в очистку при живом участнике (не доказательство прерывания внутри заблокированного join); управляемое позднее прерывание после join в варианте без первичной ошибки; независимая ошибка дочернего потока с сохранением первичной и однократным добавлением вторичной; отмена до разрешения на работу и отдельный сценарий прерывания при ложном условии без участника, способного изменить это условие. Контролируемые инъекции, не forced race winner. Intent/timeout/Thread.State не доказывают actual wait entry. Нормальные пути требуют реальные исходы и confirmed termination, отсутствие результата само по себе не успех.

Для legacy отдельная команда (из корня):

```bash
./gradlew :labs:concurrency:test --tests 'labs.concurrency.BoundedBlockingQueueTest' --rerun-tasks --no-daemon
```

Windows: gradlew.bat с теми же аргументами. Для точного числа выполненных, неуспешных и пропущенных тестов нужны результаты реального запуска и XML-отчёт, если он доступен. Десять объявлений @Test или успешная общая сборка сами по себе не подтверждают десять успешных тестов. Runner и legacy repair интегрированы; фактическое CI/Gradle evidence фиксируется на точный HEAD. Не заявляем результаты, которые не выполнялись.

### Переиспользуемые материалы

- E01 [COL-CONCURRENT](../02-collections/concurrent.md), [runner](../../examples/collections/concurrent-tradeoffs/README.md) — уже есть quiescent API checks и negative compile controls.
- E02 [COL-SEQUENTIAL](../02-collections/sequential.md), [COL-HEAP](../02-collections/priority-queue.md) — Queue/Deque и priority, не дублируем heap.
- E03 [THREAD](threads.md), [JMM](java-memory-model.md) — cancellation, publication/termination, helper HB.
- E04 [legacy class](../../labs/concurrency/src/main/java/labs/concurrency/BoundedBlockingQueue.java), [test](../../labs/concurrency/src/test/java/labs/concurrency/BoundedBlockingQueueTest.java), [lab README](../../labs/concurrency/README.md) — F01–05, сохранить класс и ограничить repair тестами/queue subsection.
- E05 [MONITOR](monitors.md), [LOCK](locks.md) — wrong waiter, Conditions, bounded loops.
- E06 [SEM](semaphore.md) — admission, intent vs actual operation.
- E07 [LATCH](countdown-latch.md), [BARRIER](barriers.md) — obligation accounting, actual outcome, permission gates.
- E08 [PARK](lock-support.md), [runner](../../examples/concurrency/lock-support/README.md), [CI](../../.github/workflows/java-build.yml) — existing bounded Scope pattern, strict Java21 verify. Не переносить свидетельства одного harness на другой.

Нет новых pinned I claims: внутренние lock/CAS/nodes и алгоритмы JDK не выводим из интерфейса, ранее ограниченные I-утверждения COL не расширяем. Не обещаем lock-free/wait-free, FIFO scheduler, actual blocking, производительность, exactly-once или универсальную termination. Подробности [CON-EXEC](executors.md), [CON-FUTURE](futures.md), [CON-FORKJOIN](fork-join.md), [CON-TLOCAL](thread-local.md), [CON-VIRTUAL](virtual-threads.md), [CON-FAILURES](failures.md) разобраны отдельно; get/close здесь нужны для оценки конкретных тестов. Отдельные observations не доказывают все JMM executions, fairness, latency или отсутствие всех deadlock.

## Источники и пределы

A — Java SE21 normative: [BlockingQueue](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/BlockingQueue.html), [ArrayBlockingQueue](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ArrayBlockingQueue.html), [LinkedBlockingQueue](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/LinkedBlockingQueue.html), [SynchronousQueue](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/SynchronousQueue.html), [PriorityBlockingQueue](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/PriorityBlockingQueue.html), [DelayQueue](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/DelayQueue.html), [Delayed](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Delayed.html), [TransferQueue](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/TransferQueue.html), [LinkedTransferQueue](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/LinkedTransferQueue.html), [ConcurrentLinkedQueue](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ConcurrentLinkedQueue.html), [LinkedBlockingDeque](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/LinkedBlockingDeque.html), [Queue](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Queue.html), [Deque](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Deque.html), [Collection](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Collection.html). Class descriptions, constructors, operation signatures, memory clauses and boundaries exactly as [G1 §2](../../docs/plans/CON-QUEUE.md).

A-J/A-TH/A-E: [JLS §17.1–2/17.4.4–5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html), [Thread](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Thread.html), [System](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/System.html#nanoTime()), [TimeUnit](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/TimeUnit.html), [Future](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Future.html), [ExecutorService](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ExecutorService.html), especially get(timeout), cancel, close. Exact loci in G1; no new I.

B — [Baeldung BlockingQueue guide](https://www.baeldung.com/java-blocking-queue), §§2–4 (G1 updated 2026-08-26), example overload/pills; individual producer pills not a safe global completion protocol. [Baeldung concurrent queues](https://www.baeldung.com/java-concurrent-queues), §§3.1–3.5, choice not benchmark.

C — [Baeldung concurrency questions](https://www.baeldung.com/java-concurrency-interview-questions) Q15–16, custom wait/notify, don't swallow IE; [Chernyshov index](https://github.com/ViacheslavChernyshov/java-interview-questions-and-answers/blob/master/eng/README.md) Q430 and [Queue answer](https://viacheslavchernyshov.github.io/java-interview-questions-and-answers/questions/04-collections/09-what-is-queue-and-what-implementations-exist/) direct taxonomy, internal lock claims not A; [Teamlead](https://github.com/teamlead/java-interview-questions), no direct BlockingQueue/producer match on retrieved page (not absence across project). [Javapedia](https://www.javapedia.net/java-concurrency-and-multi-threading-in-java-17-and-java-21-interview-questions/12404/how-does-a-blockingqueue-support-the-producer-consumer-pattern) direct producer-consumer question; [VamsiLabs](https://vamsilabs.netlify.app/java/blockingqueueproducerconsumer/) Q1–Q7, shutdown/rendezvous/transfer/ties/null/fair/admission, не гарантии завершения или production performance. C — выборка вопросов, не нормативный источник и не статистика частотности; даты/границы доступа по G1, не повторный сплошной аудит.

## Самопроверка

1. Чем offer отличается от put и remove(Object) от remove()?
2. Почему remainingCapacity не резервирует место? Что гарантирует drainTo при ошибке destination?
3. Почему SynchronousQueue с size=0 может успешно передать элемент, а DelayQueue с size>0 вернуть null?
4. Чем transfer отличается от put и от processed acknowledgement?
5. Где HB для ordinary payload? Что не так с записью после offer?
6. Почему custom queue использует while и notifyAll? Что происходит с preinterrupt на fast path?
7. Почему capacity2 не ограничивает весь outstanding work двумя заданиями?
8. Когда отправлять STOP? Что делать, если consumer получил задание и упал до ack?
9. Что доказывает Future.get timeout? Почему close не гарантирует ограниченную очистку?

## Карта BQ01–52

I01–18 — аналитические случаи, E01–08 — существующие материалы, F01–05 — static findings. R01–04, T01–04 и H01–06 для каждого harness — интегрированные проверки, фактическое evidence отдельно на точный HEAD. N0/newExercise0. [Источники G1](../../docs/plans/CON-QUEUE.md).

| ID | P | Раздел | I | Источник G1 | R/E/T/H/F |
|---|---|---|---|---|---|
| BQ01 | P0 | 1 | I01 | A-Q/A-C; C-J | — |
| BQ02 | P0 | 1 | I01 | A-Q/A-AB | E01 |
| BQ03 | P0 | 1 | I01 | A-Q/A-AB/A-PQ | R02 |
| BQ04 | P0 | 1 | I01 | A-C/A-Q | E01,R01 |
| BQ05 | P0 | 1 | I01 | A-Q/A-AB | R02 |
| BQ06 | P0 | 1 | I01 | A-C/A-Q/A-DQ/A-SQ | R01 |
| BQ07 | P0 | 1 | I02 | A-Q L29; C-V Q5 | E01 |
| BQ08 | P1 | 1 | I02 | A-Q/A-AB/A-LB/A-PQ | R01 |
| BQ09 | P0 | 1 | I02 | A-Q/A-AB/A-LB/A-TH | E01,R02 |
| BQ10 | P0 | 1 | I02 | A-Q/A-TH/A-J; C-B | T04 (custom boundary) |
| BQ11 | P0 | 1 | I02 | A-Q/A-PQ/A-DQ/A-LT | E01 |
| BQ12 | P0 | 2 | I03 | A-Q/A-SQ | — |
| BQ13 | P0 | 2 | I03 | A-Q L33/A-C/A-LT | — |
| BQ14 | P0 | 2 | I04 | A-Q L275–301 | R01 |
| BQ15 | P1 | 2 | I04 | A-Q/A-C/A-PQ | R01 |
| BQ16 | P0 | 2 | I05 | A-AB L23–28; C-C/C-V | R01,R02 |
| BQ17 | P0 | 2 | I05 | A-LB L23–26; C-C | R01 |
| BQ18 | P0 | 2 | I05 | A-AB/A-LB/A-Q | — |
| BQ19 | P0 | 2 | I06 | A-SQ L24–26; C-C/C-V | R03 |
| BQ20 | P0 | 2 | I06 | A-SQ L317–337/432–454 | R03 |
| BQ21 | P1 | 2 | I06 | A-SQ/A-TQ | R03 (mode only) |
| BQ22 | P0 | 2 | I07 | A-PQ L24/316–380 | R01 |
| BQ23 | P0 | 2 | I07 | A-PQ L25–27; C-V Q4; E02 | R01,E02 |
| BQ24 | P0 | 2 | I08 | A-DQ L24–37/A-D | — |
| BQ25 | P1 | 2 | I08 | A-D/A-DQ | — |
| BQ26 | P0 | 2 | I08 | A-TQ L81–125; C-V Q3 | R01 |
| BQ27 | P1 | 2 | I08 | A-LT L24–29/A-TQ | — |
| BQ28 | P1 | 2 | I08 | A-CD/A-C; E01 | E01,E02 |
| BQ29 | P0 | 3 | I09 | A-Q L70/A-LT L29/A-J | R04 |
| BQ30 | P0 | 3 | I10 | A-Q/A-J | — |
| BQ31 | P0 | 3 | I10 | A-J/A-TH/A-E; E03/E08 | R04,T02 |
| BQ32 | P0 | 4 | I11 | A-J; E04 actual L20–60 | T01 |
| BQ33 | P0 | 4 | I11 | A-J §17.2; C-B; E04/E05 | T02,T03 |
| BQ34 | P0 | 4 | I12 | A-J §17.2; E05 MONITOR I10 | E05 |
| BQ35 | P0 | 4 | I12 | A-J §17.4.4–5; E04 | T02 |
| BQ36 | P0 | 4 | I13 | A-J/A-TH; E04 actual | T04 |
| BQ37 | P1 | 4 | I12 | E05 LOCK I08; A-J | E05 |
| BQ38 | P0 | 5 | I14 | A-Q/A-AB/A-LB; C-C/C-V | — |
| BQ39 | P0 | 5 | I14 | A-Q; B-B/C-V | R02 |
| BQ40 | P0 | 5 | I15 | A-J/A-Q; C-B Q16 | — |
| BQ41 | P0 | 6 | I16 | A-Q L34; C-V Q2 | R04 |
| BQ42 | P0 | 6 | I16 | A-Q/A-AB; B-B/C-V | R04 |
| BQ43 | P0 | 6 | I16 | A-Q; B-B L220–301 | — |
| BQ44 | P0 | 6 | I17 | A-Q/A-E; E06–08 | R04,H |
| BQ45 | P0 | 6 | I17 | A-Q/A-TQ | R04 |
| BQ46 | P0 | 7 | I18 | A-TH/A-Q; E08 | R/T/H |
| BQ47 | P0 | 7 | I18 | A-E; E04 tests | T02,T03 |
| BQ48 | P0 | 7 | I18 | A-E L327–337; E04 tests | F02 |
| BQ49 | P0 | 7 | I18 | A-Q/A-E; E04/E08 | R02,T02,T03 |
| BQ50 | P0 | 7 | I18 | A-TH/A-J; E06–08 | H01–06 (both) |
| BQ51 | P2 | 7 | I18 | A-AB/A-LB/A-CD; E01 | E01 |
| BQ52 | P2 | 7 | I18 | A-E; E03/E08 | E03,E08 |
