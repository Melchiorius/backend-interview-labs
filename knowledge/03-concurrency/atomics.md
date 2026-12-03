# CON-ATOM — атомарные классы, CAS, ABA и агрегация

**Java SE 21, без preview.** [Принятый план AT-01–50](../../docs/plans/CON-ATOM.md). Предпосылки: [RACE](race-conditions.md), [JMM](java-memory-model.md), [VOLATILE](volatile.md), [LOCK](locks.md), [COL-CONCURRENT](../02-collections/concurrent.md).

Представим сервис, в котором два клиента претендуют на последнее свободное место, несколько потоков обновляют настройки, а метрики считают запросы. Все задачи связаны с разделяемым состоянием, но требования различны: резервирование должно атомарно проверить и изменить остаток, настройки — сохранить согласованность версии, метрика — накопить обновления. Один и тот же счётчик не обязательно подходит для всех трёх задач.

Потоки A и B ниже — логические участники; в таблицах последовательность действий задаётся аналитически, а не наблюдается в реальном планировщике. Каждый пример начинает работу с указанного корректно опубликованного исходного состояния. Если не сказано иначе, нет иных писателей, сбросов и переполнения.

## 1. I01. Какое значение атомарно?

Пакет [java.util.concurrent.atomic](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/package-summary.html) предоставляет операции над отдельной переменной, включая неделимый переход read-modify-write (RMW).

| Класс | Защищаемое значение | Пример |
|---|---|---|
| AtomicBoolean | boolean | Одноразовый захват права выполнить работу. |
| AtomicInteger | int | Остаток, счётчик, номер состояния. |
| AtomicLong | long | Точный счётчик или последовательность в пределах диапазона. |
| AtomicReference<T> | Ссылка T | Замена текущего объекта или неизменяемого снимка. |

Один экземпляр содержит одну атомарную переменную. Две ссылки на тот же экземпляр обращаются к ней, два экземпляра с числом 67 — к разным переменным. AtomicInteger — изменяемый объект, не замена Integer: два независимо созданных AtomicInteger(67) не равны по числовому содержимому через equals. Не использовать их как ключи с ожидаемой семантикой равенства числа. Наследование Number позволяет извлекать числовое значение, не превращая сам wrapper в immutable value.

Различайте три свойства: **атомарность** перехода (неразделимость относительно других операций этого контракта), **эффекты памяти** (порядок и публикация), **прогресс** завершения операции. Из одного свойства другие автоматически не следуют. В частности, atomic не означает «все операции этого класса wait-free» или «всё состояние объекта защищено».

### Старое и новое значение

Для AtomicInteger и AtomicLong обычные get/set имеют volatile-эффекты. Но get, вычисление, set — три действия, не один атомарный переход.

| Вариант при исходном x=67 | Допустимое исполнение | Итог |
|---|---|---|
| Два клиента делают x.set(x.get()+1) | A читает 67, B читает 67, A пишет 68, B пишет 68 | 68 вместо 69. |
| Два клиента делают incrementAndGet() | Два неделимых увеличения | 69, возвращённые значения 68 и 69 в неизвестном порядке. |

Вторая гарантия проверяется уже существующим [RACE R04](../../examples/concurrency/race-conditions/README.md) с двумя реальными потоками ([исходник](../../examples/concurrency/race-conditions/src/RaceConditionsProbe.java)); первый порядок — допустимый SC-контрпример. RACE R02 реализует раздельные защищённые read/write, а не фактическое исполнение raw volatile++. Не повторяем этот runner.

Для следующих строк начальное значение каждый раз 67, один вызов, иных изменений нет:

| Метод | Возврат | Значение после |
|---|---:|---:|
| getAndIncrement() | 67 | 68 |
| incrementAndGet() | 68 | 68 |
| getAndDecrement() | 67 | 66 |
| decrementAndGet() | 66 | 66 |
| getAndAdd(2) | 67 | 69 |
| addAndGet(2) | 69 | 69 |
| getAndSet(68) | 67 | 68 |

getAndSet атомарно заменяет значение и возвращает предыдущее; доступен также для boolean/reference. Следующее отдельное get при конкуренции может вернуть уже другой результат. При int MAX_VALUE + 1 результат MIN_VALUE; для long аналогично. Атомарность не добавляет проверки переполнения, уникальности идентификаторов на бесконечном интервале или исключения при обычном переполнении ([CORE-OPERATORS](../01-java-core/operators.md), JLS §4.2.2).

### I15 (часть 1). Элементы и поля

AtomicIntegerArray, AtomicLongArray, AtomicReferenceArray дают атомарные операции над отдельным элементом по индексу. Конструктор из массива копирует его элементы; для ссылок копируются ссылки, не достижимые объекты. Два индекса не образуют одну атомарную пару. В отличие от этого volatile int[] делает volatile само поле-ссылку, а не обычные обращения к элементам ([VOLATILE](volatile.md)). AtomicIntegerFieldUpdater позволяет работать с указанным volatile int instance field; его документированная гарантия CAS ограничена относительно compareAndSet и set **на том же updater**, не даёт автоматически общий протокол для всех обращений к полю. VarHandle — другой способ указать переменную и режим доступа (§4). Это не полный каталог фабрик, проверок доступности и сигнатур.

## 2. CAS: условный атомарный переход

### I02. Boolean или witness

CAS (compare-and-set): операция сравнивает текущее значение с expected и только при совпадении устанавливает candidate. Сравнение и условное обновление — один атомарный переход, а не два вызова get/set.

| Метод | Успех | Неуспех |
|---|---|---|
| compareAndSet(expected, candidate), strong | true; обновление выполнено | false; несовпадение в момент сравнения, записи нет |
| compareAndExchange(expected, candidate), strong | возвращает наблюдавшееся expected; обновляет | возвращает несовпавший witness; записи нет |
| weakCompareAndSet… | true; обновление выполнено | false при несовпадении либо допустимом spurious failure |

Например, x=67: CAS(67,68) true; затем CAS(67,69) false. exchange(67,69) вернёт 68 без обновления, exchange(68,69) вернёт 68 и установит 69. Возврат exchange — **старый witness**, не новый результат. Успех определяется равенством witness с expected; после возврата значение может снова измениться. Strong false не доказывает, что другой поток выполнялся: expected мог быть неверным изначально.

Для AtomicReference сравнение — идентичность ссылки (==), не equals. Пусть a и a2 — отдельно созданные record Key(int value) с 67: a.equals(a2) true, a==a2 false. При текущей ссылке a CAS(a2,b) false, exchange(a2,b) возвращает именно a, CAS(a,b) true. Expected null допустим для текущего null. CAS ссылки не сравнивает состояние полей referent. Weak false не позволяет установить ни конкретный witness, ни обязательный конфликт с другим writer; слабость сравнения и режим памяти — разные характеристики (см. I09). Не обещаем, что weak обязательно удастся за N повторов.

### I03. Перерасчёт после конфликта и точка линеаризации

Участник A прочитал 67 и вычислил 68. Пока он готовил результат, B успел выполнить CAS(67,68).

| Действие | Текущее значение |
|---|---:|
| A: CAS(67,68) → false | 68 |
| A: прочитать заново 68, вычислить 69 | 68 |
| A: CAS(68,69) → true | 69 |

Если заменить только expected на 68, оставив candidate=68, CAS(68,68) успешно запишет прежнее значение, и второй логический increment потеряется. Нужно повторить и наблюдение, и **вычисление**. Можно использовать подходящий witness exchange вместо отдельного чтения; это всё ещё снимок в момент сравнения, не обещание, что значение не менялось позже. Схема идеального повторения (псевдокод, не исполняемый бесконечный тест): read expected → derive candidate → strong CAS → при false вернуться к read; при true завершить. Для прикладной операции может потребоваться отдельный результат исчерпания числа попыток.

Линеаризуемость (linearizability) — свойство корректности истории операций: существует допустимая последовательная история, сохраняющая порядок непересекающихся по времени вызовов. У завершившейся операции можно указать момент в интервале invocation–response, в который она логически произошла. Это не утверждение о физической инструкции или порядке всех действий программы. См. [вторичное изложение Herlihy–Wing](https://mwhittaker.github.io/papers/html/herlihy1990linearizability.html) (B-L). Для конкретной операции «зарезервировать одно место, если оно имеется» рассмотрим следующий полный класс. Остаток изначально 1, никто не пополняет его; все клиенты используют только reserve. Контракт допускает EMPTY (мест нет) и RETRY (лимит попыток исчерпан без захвата, не утверждение о наличии мест).

```java
import java.util.concurrent.atomic.AtomicInteger;

class Reservation {
    enum Result { RESERVED, EMPTY, RETRY }
    private final AtomicInteger remaining = new AtomicInteger(1);

    Result reserve(int attempts) {
        if (attempts <= 0) {
            throw new IllegalArgumentException("attempts");
        }
        for (int i = 0; i < attempts; i++) {
            int expected = remaining.get();
            if (expected == 0) {
                return Result.EMPTY;
            }
            int candidate = expected - 1;
            if (remaining.compareAndSet(expected, candidate)) {
                return Result.RESERVED;
            }
        }
        return Result.RETRY;
    }
}
```

Инвариант remaining ∈ {0,1}; только CAS(1,0) меняет остаток. У RESERVED точка линеаризации — успешный CAS, у EMPTY — чтение 0 (данный контракт действительно допускает отказ при нуле). При RETRY нет успешного перехода; это отдельный разрешённый контрактом отказ от дальнейших попыток, не доказательство пустого ресурса. A и B могут прочитать 1, лишь один CAS успешен, второй повторно прочитает 0 либо отдаст RETRY. Не переносить это обоснование на произвольную композицию методов или на контракт «всегда резервировать, если ресурс станет доступен». Бюджет попыток не даёт срока исполнения по часам. Никакой внешний эффект здесь не входит в атомарный переход.

### I04. Функции обновления

Функции AtomicInteger/AtomicLong/AtomicReference получают наблюдавшееся значение и вычисляют новое. Для binary-функции первый аргумент — текущее значение, второй — переданный x. Таблица для исходного 67 (каждая строка свежая):

| Метод с pure function | Возврат | После |
|---|---:|---:|
| getAndUpdate(v -> v+1) | 67 | 68 |
| updateAndGet(v -> v+1) | 68 | 68 |
| getAndAccumulate(2, (v,x) -> v-x) | 67 | 65 |
| accumulateAndGet(2, (v,x) -> v-x) | 65 | 65 |

Возможна повторная оценка функции при конкурирующих изменениях. API требует функцию без побочных эффектов; не гарантирует число её вызовов. Не путать это с обещанием реализации именно конкретного CAS-цикла. Вычитание допустимо для последовательной атомарной операции с фиксированным порядком аргументов; для LongAccumulator, где группировка и порядок не гарантируются, оно не подходит для предсказуемого результата.

Если функция отправляет email, списывает деньги во внешней системе или мутирует разделяемый объект, неуспешная попытка не отменяет этот эффект. Вызов функции мог повториться, хотя результат принят только один раз. Готовить новый неизменяемый кандидат без side effects; действие после успешного commit требует собственного контракта надёжности/идемпотентности: ошибка между commit и внешним эффектом всё ещё возможна, нет автоматического exactly-once. См. [RACE AtomicAccounts](race-conditions.md).

## 3. Составное состояние и однократное право на работу

### I05. Инвариант одной версии

Пусть два баланса должны иметь сумму 67. Если A и B — отдельные AtomicInteger, то после A.decrementAndGet() до B.incrementAndGet() наблюдаемое состояние (66,0), сумма 66; две атомарные операции не транзакция. То же относится к двум индексам atomic array и двум ключам ConcurrentHashMap (см. [COL-CONCURRENT](../02-collections/concurrent.md), [COL runner R04](../../examples/collections/concurrent-tradeoffs/README.md)). Единый монитор или lock может защищать оба поля ([MONITOR](monitors.md), [LOCK](locks.md)).

Другой вариант — один AtomicReference на неизменяемый Accounts(a,b), оба компонента int, сумма 67. Начальный снимок (67,0); клиент читает одну ссылку old, вычисляет новую допустимую пару (66,1), пытается заменить old на new. Конкурентный успешный перевод заставляет пересчитать пару на основе новой версии (65,2) для второго перевода; простое переиспользование старого кандидата теряет переход. Каждый writer соблюдает этот протокол, читатель сохраняет одну ссылку на версию. Не повторяем целиком уже существующий код [RACE](race-conditions.md), раздел AtomicReference. Если record содержит mutable array/list, одна неизменяемая ссылка не гарантирует глубокую неизменяемость ([CORE-IMMUTABLE](../01-java-core/immutability.md)). CAS не защищает последующие мутации referent или внешних ресурсов.

### I06. Claim не completion

AtomicBoolean initially false, только CAS(false,true), без reset. Один участник получает true от CAS и право выполнить работу. Если он остановлен до её начала или выбросил исключение, флаг уже true, работа не завершена. Другой участник, увидев true, не вправе считать результат доступным. Для «готово» нужен контракт с состояниями RUNNING/READY/FAILED, опубликованным результатом и при необходимости ожиданием/сигналом. Возврат флага в false по произвольной ошибке может разрешить повторный claim, но не гарантирует отсутствие уже совершённых внешних эффектов. Выбор одного claimant не равен единственному успешному выполнению или exactly-once delivery.

## 4. Эффекты памяти: точный режим важен

### I08. Access modes Java SE21

VarHandle описывает переменную через тип значения и координаты (например объект/поле или массив/индекс). Режим обращения задаётся вызванным методом. Обычное Java-чтение поля volatile имеет volatile-семантику, а VarHandle.get для того же поля — plain; declaration не переопределяет выбранный access mode.

| Режим | Свойство |
|---|---|
| plain get/set | Нет дополнительных межпоточных ordering constraints от самого доступа. Битовая атомарность гарантирована для ссылок и primitives до 32 бит; по VarHandle API get/set (если поддержаны) по умолчанию также атомарны для long/double кроме 32-bit platforms, с оговоркой документации конкретной фабрики. |
| opaque | Неделимый доступ и coherent ordering относительно обращений к той же переменной; не самостоятельное обещание публикации другого payload. |
| acquire read / release write | В дополнение к opaque, последующие действия читателя упорядочены после соответствующей release-записи и предшествующих ей действий. Требуется matching publication, не произвольное чтение другого поля. |
| volatile | В дополнение к acquire/release свойствам, volatile-операции тотально упорядочены относительно друг друга. |

Обычный JLS §17.7 для nonvolatile long/double — отдельный языковой контракт; VarHandle описывает свои plain modes (§ class documentation). Не утверждаем обязательное tearing. Plain атомарность одиночного доступа не равна видимости, opaque coherence одной переменной не атомарный снимок всей памяти. Сопоставьте [JMM JG02/JG05](java-memory-model.md) и [VOLATILE](volatile.md): acquire/release — понятия ordering, не любая их пара образует JLS synchronizes-with (SW) или общий volatile synchronization order.

У AtomicInteger/Long/Reference/Boolean обычные get/set имеют эффекты getVolatile/setVolatile; lazySet соответствует setRelease, как и явно названный setRelease. getPlain/setPlain — plain, getOpaque/setOpaque — opaque, getAcquire — acquire. Release не означает обещание «не позже N миллисекунд» и не ухудшает атомарность supported одиночной записи. Смешанные режимы требуют доказательства отдельно. VarHandle access mode support зависит от типа/координат/фабрики: get поддержан всеми handles, write/RMW для read-only (например final field) не поддержаны и бросают UnsupportedOperationException. Не все варианты доступов присутствуют в каждом Atomic API. См. [VarHandle Java21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/invoke/VarHandle.html).

### I07. Как публикуется обычное значение

Один писатель подготавливает Payload с обычным полем value=67 и один раз публикует ссылку, первоначально null. Holder правильно передан участникам; нет escape до construction, последующих мутаций или других записей в published.

```java
import java.util.concurrent.atomic.AtomicReference;

class ReferenceMessage {
    static final class Payload {
        int value = 67;
    }

    private final AtomicReference<Payload> published = new AtomicReference<>();

    void publish() {
        published.set(new Payload());
    }

    Payload snapshot() {
        return published.get();
    }
}
```

Reader сохраняет snapshot один раз, проверяет null и лишь при ненулевой ссылке читает value. Через volatile memory effects set/get одной переменной получаем путь от initialization к чтению: PO → соответствующая volatile publication/acquisition → PO. При указанных предпосылках value=67, иначе null допустим до публикации. Та же аргументация для успешного compareAndSet с volatile write effect вместо set. Старое acquire не защищает позднюю мутацию; см. точный HB-разбор в [VOLATILE](volatile.md).

Для одного флага можно использовать matching release/acquire вместо volatile total order:

```java
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicBoolean;

class AtomicMessage {
    private int data;
    private final AtomicBoolean ready = new AtomicBoolean();

    void publish() {
        data = 67;
        ready.setRelease(true);
    }

    OptionalInt read() {
        if (!ready.getAcquire()) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(data);
    }
}
```

Здесь один publisher, ready initially false, ровно одна публикация true, никаких reset, early escape, других писателей data/ready, поздних мутаций. Оба потока получили holder корректно. PO писателя: data=67 → setRelease(true); чтение getAcquire, наблюдающее **эту** запись true, → чтение data по PO. Matching ordering по VarHandle связывает предыдущие действия writer с последующими reader: при true reader получает 67; false допускает empty. Не называем произвольные release/acquire доступы JLS SW, и не утверждаем, что opaque или plain read получит такую публикацию, что другой флаг создаёт нужную связь или что writer может сначала поставить ready, затем записать payload. Ни гарантии срока чтения, ни теста устаревшего значения.

### I09. Чтение и запись RMW, включая неуспех

Таблица относится к валидным поддерживаемым вызовам, не к ошибкам типов/аргументов. Read — режим чтения witness, write — режим записи при выполненном обновлении. Это эффекты API, не описание аппаратных инструкций.

| Scalar API или VarHandle (VH) | Read | Write при успехе | Normal false/mismatch |
|---|---|---|---|
| compareAndSet (scalar/VH) | volatile | volatile | volatile read, нет write |
| compareAndExchange (scalar/VH) | volatile | volatile | volatile read, witness, нет write |
| compareAndExchangeAcquire | acquire | plain | acquire read, witness, нет write |
| compareAndExchangeRelease | plain | release | plain read, witness, нет write |
| weakCompareAndSetPlain | plain | plain | plain read effects, possible spurious false, нет write |
| weakCompareAndSetAcquire | acquire | plain | acquire read effects, possible spurious false, нет write |
| weakCompareAndSetRelease | plain | release | plain read effects, possible spurious false, нет write |
| scalar weakCompareAndSetVolatile / VH weakCompareAndSet | volatile | volatile | volatile read effects, possible spurious false, нет write |
| deprecated scalar weakCompareAndSet | plain | plain | weak plain, нет write |
| VH getAndSet/getAndAdd (обычные scalar RMW соответствуют этим эффектам) | volatile | volatile | Безусловное обновление, возвращает old, нет mismatch |
| VH getAndSetAcquire/getAndAddAcquire | acquire | plain | Безусловное обновление |
| VH getAndSetRelease/getAndAddRelease | plain | release | Безусловное обновление |

Источники: VarHandle Java21 — одноимённые methods; [AtomicInteger](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicInteger.html), [AtomicReference](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicReference.html) и конкретные scalar API делегируют контракт эффектов к VarHandle. Для функций update/accumulate документированы эффекты compareAndSet, но это не доказательство точной реализации или числа повторов. Не предполагать наличие всех acquire/release RMW на каждом scalar class.

Сильное сравнение при несовпадении выполняет чтение с указанным режимом; **нет записи**. Пример отдельного одноразового протокола: ready сначала false, только publisher записал data=67, затем ready.set(true), без reset/escape/дальнейших изменений. Reader выполняет strong ready.compareAndSet(false,false); рассматриваем именно ветвь false (сравнение не совпало, witness true — единственное другое значение). До сравнения нет других переходов ready кроме публикации true; если эта операция могла бы выполниться раньше, успешная ветвь записала бы false, и не даёт доступа к data. При false volatile-read эффект обеспечивает получение публикации true, и только после сравнения reader читает data=67. Аналогично strong compareAndExchangeAcquire с известным matching release witness может получить публикацию. Failed compareAndExchangeRelease имеет лишь plain read, не acquire. Неуспешное сравнение не создаёт release-запись для публикации прежнего payload самого caller. Weak false не доказывает, что witness=true; не подменять matching observation результатом произвольного failed weak CAS.

Имена имеют значение: scalar weakCompareAndSet у AtomicInteger/Long/Boolean/Reference deprecated since 9 и имеет plain effects; VarHandle.weakCompareAndSet не тот же метод, имеет volatile effects. Explicit scalar weakCompareAndSetVolatile соответствует последнему. У stamped/markable reference собственный weakCompareAndSet: API допускает spurious failure и не гарантирует ordering, не переносить ни deprecation, ни таблицу scalar modes автоматически. Не запускаем deprecated методы под Werror, не вынуждаем weak failure. Никаких обещаний full fence, кешей, конкретной CPU-инструкции или неизменности порядка всех операций.

## 5. ABA: совпадение текущего значения не гарантирует неизменность истории

### I10. Почему CAS может быть корректным, а протокол — нет

Три живых объекта a,b,c различны по идентичности. Одна AtomicReference сначала содержит a. Логический клиент A получил ticket: он может действовать только если ресурс не менял владельца/поколение с момента выдачи ticket. Он запомнил expected=a.

| Действие | Значение ссылки |
|---|---|
| A: прочитал a | a |
| B: установил b | b |
| B: вернул именно тот же a | a |
| A: CAS(a,c) → true | c |

CAS проверяет только текущую идентичность, не историю. Требование ticket нарушено, но API отработал правильно. Новый объект с равными полями a2 не равен a по ==; ABA здесь использует возвращение **того же живого объекта**, без предположений о переиспользовании адресов. GC не отменяет логическое ABA. Для чистого числового перехода «прибавить 1 к текущему 67» порядок 67→68→67 может быть безвреден: результат 68 соответствует спецификации current-only. Если требовалось «никто не менял счётчик после выдачи ticket», он не подходит. Сначала определите зависимость инварианта от истории.

### I11. Stamp, mark и новая идентичность

AtomicStampedReference хранит атомарно пару (reference, int stamp). compareAndSet(expectedRef,newRef,expectedStamp,newStamp) сравнивает и identity, и stamp. get(int[1]) возвращает reference и записывает соответствующий stamp в holder; holder должен быть локальным для вызова/участника, без конкурирующего изменения. getReference и getStamp отдельно — две операции: прочитали a, B поменял (a,0) на (b,1), прочитали 1. Получили несогласованную пару (a,1), которой не было в состоянии. Coherent get выбирает одну пару, не фиксирует её на будущее.

| История | Проверка stale (a,0) |
|---|---|
| (a,0)→(b,1)→(a,2) | CAS(a,c,0,3) false |
| После coherent get(a,2) | CAS(a,c,2,3) true при отсутствии новых изменений |
| (a,0)→(b,1)→(a,0) | Stale CAS(a,c,0,3) true, версия повторилась |

Stamp выбирает приложение, класс не увеличивает его автоматически. При обычном int stamp+1 повтор значения возможен через 2^32 увеличений (при строго единичном приращении, без reset; возврат полной пары также требует ту же ссылку). Не выполняем огромный цикл для доказательства. Явный reset/reuse может вернуть пару раньше. attemptStamp(expectedRef,newStamp) проверяет только ссылку, не старый stamp; set меняет пару без сравнения, оба могут разрушить протокол версий.

AtomicMarkableReference хранит (reference, boolean mark); get(boolean[1]) возвращает согласованную пару, compareAndSet проверяет оба компонента. Например logical deletion: (a,false)→(a,true), stale (a,false) не совпадает. При монотонном mark для одной идентичности (никогда обратно false, не переустанавливать прежние deleted pairs) он может быть полезен для такого предиката. Если затем set(a,false), старая пара снова совпадает; mark — не счётчик всех поколений. attemptMark сравнивает только reference. Нельзя обещать универсальное ABA prevention ни от stamp, ни от mark.

Альтернатива для snapshot protocol: каждый успешный переход публикует новую неизменяемую идентичность и ни одна прежняя ссылка никогда не устанавливается снова. Тогда stale reference не совпадёт даже при равном содержимом. Это условие **всех** writers, а не свойство AtomicReference автоматически. Не защищает изменение mutable payload, внешнее состояние или history за пределами выбранной переменной. Не строим production lock-free stack и не рассматриваем native reclamation.

## 6. Прогресс: отличать корректность от завершения

### I12. Модель и определения

Здесь абстрактная асинхронная shared-memory модель с конечным числом участников, операции выполняются шагами; active участник продолжает делать шаги, halted может остановиться на неопределённое время. Примитивы, которыми пользуется доказательство, сами завершаются за конечное число шагов, локальные вычисления конечны. Не предполагаем реальное время, fairness ОС, отсутствие GC или bounded latency. Определения основаны на [Herlihy–Shavit, On the Nature of Progress](https://lrita.github.io/images/posts/datastructure/on-the-nature-of-progress.pdf) (доступная копия рукописи, B-P по G1; MIT direct PDF недоступен) и [Pekko 2.0 terminology](https://nightlies.apache.org/pekko/docs/pekko/2.0/docs/general/terminology.html). Терминология bound у авторов различается, ниже явно принята модель шагов.

| Свойство | Что требуется от операции/системы |
|---|---|
| Blocking (пример) | Остановившийся владелец lock может помешать завершению операций других активных участников. |
| Obstruction-free | Из достижимого состояния активная операция, получив достаточно шагов в одиночку без конкуренции, завершится. |
| Lock-free | В бесконечном исполнении с продолжающимися шагами операций система продолжает завершать операции; не обязательно каждый конкретный участник. |
| Wait-free | Каждая активная операция завершится за конечное число собственных шагов независимо от поведения остальных. |
| Bounded wait-free (явно более строгая формулировка) | Есть единая верхняя граница числа собственных шагов для рассматриваемых вызовов при заданных параметрах модели. |

В указанной модели wait-free ⇒ lock-free ⇒ obstruction-free. Это не шкала скорости и не автоматически linearizability. Например, неверный метод, всегда немедленно возвращающий число 67, может завершаться за один шаг, но не удовлетворять контракту increment. Оптимистический протокол, который при конфликте отменяет попытку и в одиночестве завершается, может бесконечно конфликтовать под конкуренцией; solo progress сам по себе не доказывает system-wide. Не классифицируем все optimistic algorithms по одному примеру.

Условный аргумент для идеального strong CAS retry loop (не для произвольного Java API): все writers изменяют одну переменную только успешными CAS соответствующих операций, после каждого свежего read локальный pure candidate вычисляется за конечное число шагов, сильное сравнение само завершается и не даёт spurious failure, каждый успешный commit ведёт к возврату за конечное число дальнейших собственных шагов. Других блокирующих зависимостей нет. Если CAS не совпал с прочитанным expected, между read и сравнением произошло хотя бы одно изменение другим успешным переходом. Предположим бесконечные шаги активных операций и лишь конечное число завершений. Конечное число участников может остановиться между commit и response; каждый из них может оставить только конечное (в этом протоколе не более одного) число таких незавершённых commit. Тогда успешных изменений тоже конечное число. После последнего изменения активная попытка с новым read и конечным вычислением больше не может постоянно терпеть strong mismatch. Она успешно завершится — противоречие предположению о прекращении завершений. Это system-wide argument в заданной модели, не доказательство progress JVM-реализации, callbacks, weak/spurious CAS или произвольного смешивания writers.

Отдельный A может никогда не завершиться: на каждой итерации A читает x, B успевает изменить x и завершить свою операцию, A CAS не совпадает, затем снова то же (переходы B каждый раз меняют наблюдаемое значение). A делает бесконечно много шагов, система прогрессирует. Это не wait-free. В идеальной модели примитив fetch-and-add, **если по предпосылке** он атомарен и завершается за один шаг, даёт пример bounded wait-free одиночной операции. Не переносить предпосылку на фактическую реализацию AtomicInteger.incrementAndGet. Не называем все concurrent collections, LongAdder.add или любые операции на атомиках lock-free/wait-free из названия пакета.

### I13. Выбирать по инварианту и стоимости конфликтов

При конкуренции повторное построение кандидата может быть дорого: успешный результат один, вычислений много. Atomic не означает быстрее при любой нагрузке. Ограничить число попыток можно, если контракт допускает отдельный отказ, но это меняет операцию; не доказательство wait-free выполнения исходной always-successful спецификации. Если работа долгая, побочная или меняет несколько объектов, общий guard часто проще обосновать. Если надо ожидать состояние или отменять ожидание, нужны соответствующие механизмы ([LOCK runner](../../examples/concurrency/locks/README.md)), а не обещание, что CAS сам проверяет interrupt.

| Требование | Подход |
|---|---|
| Независимый сигнал или полная публикация без зависимого обновления | volatile при соблюдении [CON-VOLATILE](volatile.md) premises. |
| Точный RMW одного числа/флага | AtomicInteger/Long/Boolean с нужным методом и режимом. |
| Атомарный переход неизменяемой версии | AtomicReference и чистый перерасчёт; согласовать версии/ABA. |
| Составное изменяемое состояние, дорогая работа, условия/отмена | Один согласованный monitor или explicit lock/condition либо иной доказанный протокол. |
| Агрегация статистики при частых обновлениях | LongAdder/Accumulator, если допустим concurrent non-snapshot. |

Нет общего количественного рейтинга. Вопрос о производительности требует отдельных измерений на соответствующей нагрузке, здесь не проводится.

## 7. I14. LongAdder и LongAccumulator — статистика, не резервирование

AtomicLong даёт точное атомарное изменение отдельного числа с возвратом результата. LongAdder ведёт сумму нескольких агрегируемых значений, набор которых по API может динамически расти при конкуренции, чтобы снизить конфликтность. LongAdder.sum()/longValue() не образуют атомарный снимок при перекрывающихся обновлениях; concurrent update может не попасть в результат. При отсутствии перекрывающихся обновлений, когда все прежние add завершены и правильно видимы читателю, sum точна для накопленных значений без concurrent reset; математическая точность дополнительно требует отсутствия переполнения. Не гарантируется принудительно получить неточную сумму в каком-то запуске.

| Последовательная модель LongAdder | Результат |
|---|---:|
| initially 0; add(67), add(-2), increment(), decrement() | sum/longValue=65 |
| sumThenReset() при quiescence | возвращает 65, затем sum=0 |
| add(67), reset() без concurrent updates | sum=0 |

Reset предназначен для применения при отсутствии конкурентных обновлений. sumThenReset не атомарная граница эпохи: при перекрывающихся add нельзя гарантировать, какие обновления будут учтены в возвращённой сумме и какие относятся к новому периоду. Не утверждаем конкретный внутренний lost-update interleaving. Для точного периодического учёта нужна координация writer/collector или иной протокол.

LongAccumulator задаётся функцией и identity. Например LongAccumulator(Long::max, Long.MIN_VALUE) имеет начальное значение MIN_VALUE, accumulate(-7), accumulate(67), accumulate(12) дают get=67 при quiescence; getThenReset возвращает 67 и восстанавливает MIN_VALUE (не 0). Если все значения -7 и -12, корректный max=-7, identity=0 дала бы ложный максимум. Для предсказуемого результата функция чистая, ассоциативная и коммутативная, identity нейтрален. API не обещает порядок накопления; возможна повторная оценка функции. Вычитание (a-b) не коммутативно и не ассоциативно, поэтому фиксированного значения при произвольной группировке ожидать нельзя. get/longValue не atomic snapshot, getThenReset/reset требуют того же внимания к quiescence. LongAdder соответствует суммированию с identity=0, не универсальная замена AtomicLong.

Quiescence — не «поспали 100ms»: нужно знать, что все операции закончились, нет новых writers, корректный HB для чтения итогов (например confirmed joins всех работников или успешное получение результатов Future.get с соответствующим контрактом), нет concurrent reset или замены счётчиков. См. [THREAD](threads.md), [legacy counter](../../labs/concurrency/src/main/java/labs/concurrency/SynchronizedCounter.java), [тест](../../labs/concurrency/src/test/java/labs/concurrency/SynchronizedCounterTest.java) и [legacy README](../../labs/concurrency/README.md): guarded counter и завершение задач уже покрыты, этот тест не проверяет атомики/adder.

При высокой конкуренции документация LongAdder/Accumulator мотивирует использование ожидаемой пропускной способностью ценой дополнительной памяти; не утверждает универсальное ускорение, фиксированное количество ячеек или измеренный выигрыш в нашем примере. Для статистики допустим частичный concurrent результат; для выдачи ID нужна атомарная операция изменения с возвратом значения (плюс ограничение overflow). Для лимита sum()<limit и затем increment — не резервирование: два клиента могут одновременно пройти проверку; даже AtomicLong.get()<limit, потом incrementAndGet не единая транзакция. Нужен CAS проверенного перехода или общий guard.

В [COL-CONCURRENT](../02-collections/concurrent.md) уже разобрана частотная карта ConcurrentHashMap<String,LongAdder>: computeIfAbsent(key,...) выбирает счётчик, затем increment обновляет этот объект. Атомарность выбора/создания не обеспечивает общий lifetime между map и adder: другой участник может удалить/заменить mapping до increment, и обновление попадёт в прежний объект. Reset и сбор общей суммы также отдельные операции. Не выводим прогресс всей карты из её отдельных CAS, не копируем её реализацию.

## 8. I15 (границы) и практика

Точный API scope — Java SE21, поддерживаемые modes/типы/координаты; не изучаем все numeric/bitwise signatures, fences, Unsafe, AQS, JIT/CPU/OS, virtual threads/pinning. RWLock/StampedLock — CON-RWLOCK, LockSupport — CON-PARK, detailed deadlock diagnostics — CON-FAILURES. Не обещаем отсутствие starvation, fairness, универсальный latency или bounded retries, не строим production lock-free data structures. Нет полного proof всех histories/JMM executions. Не переносим выводы abstract step model на физический scheduler.

По принятому G1 добавлен один **однопоточный** [runner R01–03 с инструкцией запуска](../../examples/concurrency/atomics/README.md) (N=0, standalone exercise=0). Ниже критерии проверки, не доказательство всех конкурентных исполнений:

| Группа | Проверка |
|---|---|
| R01 | Scalar old/new/overflow/claim, ref identity/null, strong boolean/witness. Роли A/B скриптово создают известный конфликт и проверяют fresh recomputation vs stale candidate; pure update/accumulate argument order. |
| R02 | Same live ref ABA, stale stamped pair fails, refresh succeeds, explicit stamp reuse and mark toggle, mixed separate reads vs coherent get. |
| R03 | Quiescent LongAdder sum65/reset0, LongAccumulator max67/identity MIN_VALUE/negative-only -7. |

Все шаги конечные, fresh variables per subcase, одна настоящая Java thread, A/B — имена логических действий. Это воспроизводимый scripted interleaving model и quiescent sequential observation, не новое наблюдение конкуренции, memory-order litmus, scheduler fairness, доказательство progress или throughput. RACE R04 и COL runner остаются прежними. Не запускаем forced weak/spurious failure, stale read, tearing, concurrent inexact sum, unbounded retry или sleep coordination. Нет новых workers/gates/joins, поэтому не имитируем controls для отсутствующего worker harness. Три независимых JVM replays, строгий javac, stable stdout exactly three labeled lines, explicit checks (не disabled assert), fresh temp dirs, sanitized env и watchdog как FAIL, не успех. Не считаем количество callback invocations или печать unstable identity strings. Предсказания условий и ограничения — отдельно от наблюдений.

## Самопроверка

- Почему get+set не incrementAndGet? Что возвращает compareAndExchange при успехе и несовпадении?
- Почему weak false не доказательство изменения другим потоком? Какие эффекты имеет failed strong CAS?
- Как пересчитать candidate после конфликта? Что происходит с side effects функции?
- Чем claim отличается от completion? Когда можно выбрать точку линеаризации отказа?
- Почему один immutable snapshot защищает пару, а два атомарных поля нет?
- Постройте same-ref ABA, stale stamp failure и stamp reuse. Почему mark не счётчик?
- Чем system-wide progress отличается от завершения каждой операции? Назовите предпосылки доказательства идеального CAS-loop.
- Когда sum точна, почему sumThenReset не атомарная эпоха и почему нельзя использовать adder для лимита?

## Источники и пределы

A: [atomic package](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/package-summary.html), [AtomicInteger](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicInteger.html), [AtomicLong](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicLong.html), [AtomicBoolean](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicBoolean.html), [AtomicReference](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicReference.html), [VarHandle](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/invoke/VarHandle.html), [AtomicStampedReference](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicStampedReference.html), [AtomicMarkableReference](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicMarkableReference.html), [LongAdder](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/LongAdder.html), [LongAccumulator](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/LongAccumulator.html), [AtomicIntegerArray](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicIntegerArray.html), [AtomicIntegerFieldUpdater](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicIntegerFieldUpdater.html), [JLS §4.2.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-4.html#jls-4.2.2), [§17.4.4–5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html#jls-17.4.4). Все точные loci, включая API других arrays, B-P/B-G/B-L/B-A и независимые C (Baeldung Q9–11, Chernyshov 08–11, Teamlead) — в [G1](../../docs/plans/CON-ATOM.md). B-P — доступная копия, B-L — вторичное изложение (первичный PDF Herlihy–Wing не получен при G1), C — вопросы интервью, не нормативные ответы и не частотность. Не копируем утверждения о гарантированной exactly-once initialization, universal ABA cure, fixed CPU timing или all atomics lock-free. I-источники не нужны, утверждений о реализации нет. Три полных Java-класса — самостоятельные фрагменты для компиляции; остальные выражения/таблицы — аналитические примеры. R01–03 проверяются отдельно после интеграции.
