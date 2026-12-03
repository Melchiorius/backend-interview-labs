# CON-LOCK — Lock, ReentrantLock, Condition

**Java SE 21, без preview.** [Принятый план LK-01–48](../../docs/plans/CON-LOCK.md). Предпосылки: [THREAD](threads.md), [RACE](race-conditions.md), [JMM](java-memory-model.md), [MONITOR](monitors.md), [VOLATILE](volatile.md).

Пусть несколько потоков используют один общий ресурс. Мы уже умеем защищать его монитором: при входе в synchronized поток получает исключительный доступ, при выходе освобождает монитор. Но иногда требуется отказаться от попытки захвата при занятости, ограничить время ожидания, отменить захват при interrupt или разбудить только потоки, ожидающие определённое условие. Для этих задач существуют явные блокировки.

Сначала определим общий ресурс, его инвариант и объект блокировки. Затем рассмотрим правила владения, варианты приобретения, условия ожидания и безопасное освобождение нескольких ресурсов. В схемах controller — управляющий поток, worker — рабочий; writer/reader — потоки, записывающие и читающие защищённые данные.

## 1. Владение и эффекты памяти

### I01. Интерфейс Lock и конкретная реализация

[Lock](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/Lock.html) — интерфейс явного управления блокировкой. [ReentrantLock](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/ReentrantLock.html) — его конкретная реализация с взаимным исключением и повторным захватом владельцем. Не всякий Lock обязан быть эксклюзивным, reentrant или иметь тот же контракт владения; например read lock допускает совместное владение читателями. Подробности RWLock — отдельная тема.

| Свойство | synchronized | ReentrantLock |
|---|---|---|
| Объект защиты | Intrinsic monitor объекта | Явная блокировка экземпляра ReentrantLock |
| Владение | Один поток, reentrant | Один поток, reentrant |
| Получение и освобождение | В пределах лексической области, выход автоматически освобождает соответствующий захват | Явные вызовы, ответственность за баланс лежит на коде |
| Варианты входа | Нет try/timed/interruptible acquire | lock, lockInterruptibly, tryLock, timed tryLock |
| Ожидание условия | Wait set монитора | Отдельные Condition, связанные с одним lock |

Используйте стабильный объект защиты (например private final ReentrantLock guard) и соблюдайте один протокол во всех обращениях к инварианту. Две разные блокировки не исключают одновременные обращения к одному полю. Даже один и тот же объект ReentrantLock имеет собственный intrinsic monitor, который не эквивалентен его явной блокировке. Аналитические фрагменты:

```text
synchronized (guard) { ... }  → intrinsic monitor guard
guard.lock(); ...              → explicit lock guard
```

Стрелки обозначают разные механизмы, а не разные объекты Java. Thread.holdsLock(guard) отвечает о первом, guard.isHeldByCurrentThread() — о втором. Захват одного не даёт владения другим. Не смешивайте протоколы. Аналогично synchronized(condition) не приобретает associated explicit lock. См. [MONITOR](monitors.md) и [RACE LockedAccounts](race-conditions.md).

ReentrantLock: при первом успешном захвате текущим потоком hold count=1; повторный захват этим же потоком увеличивает count, даже если конкуренты ожидают. unlock() владельца уменьшает count; только при нуле lock становится доступен другому потоку.

```text
owner A: lock → 1 → lock → 2 → unlock → 1 → unlock → 0
owner B:            не может получить lock до полного освобождения A
```

Числа — число незавершённых захватов A. Они не показывают длину очереди. Неправомерный unlock не владельцем бросает IllegalMonitorStateException (IMSE). Нельзя отнять lock у другого потока для cleanup. Неуспешная попытка или InterruptedException при приобретении не добавляет захват; прежние захваты этого потока не исчезают. Reentrancy позволяет одному потоку вызвать другой метод под тем же guard; она не предотвращает цикл ожиданий разных locks. API ReentrantLock ограничивает число захватов одним владельцем до 2147483647 (следующая попытка вызывает Error); десериализованный lock свободен независимо от состояния при сериализации. Это границы контракта, не сценарии для испытания.

### I02. Happens-before через один explicit lock

По разделу Memory Synchronization интерфейса Lock успешные операции acquire/release имеют эффекты памяти соответствующих действий с монитором. Для передачи защищённых данных между владельцами:

```text
PO writer: acquire(L) → write x=67 → full release(L)
PO reader: successful acquire(L) → read x
HB:        write x=67 → read x (через release/acquire L)
```

Здесь L — одна и та же блокировка; reader действительно приобретает её после полного освобождения writer. Стрелки внутри строк — program order, последнее ребро — результат транзитивности с эффектами памяти release/acquire. Если исходное значение x=0, запись 67 — единственное обновление, начальная запись HB предшествует ей, то обычное чтение под L видит 67. Это тот же принцип публикации, что у монитора ([JMM JG04](java-memory-model.md)), но основание для explicit lock — API Lock, а не заявление о его реализации посредством monitorenter.

Для неуспешных lock/unlock и reentrant acquire/release не требуются дополнительные эффекты памяти. Это не обещание, что конкретная реализация вообще не выполняет синхронизирующих действий. Неуспешный tryLock не даёт права читать защищённое поле и не доказывает его публикацию. Внутренний unlock, при котором глубина осталась 1, не передаёт владение конкуренту.

### I03. Сначала успешный захват, затем try/finally

```java
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

class LockedValue {
    private final ReentrantLock guard = new ReentrantLock();
    private int value;

    void set(int next) {
        guard.lock();
        try {
            value = next;
        } finally {
            guard.unlock();
        }
    }

    int read() throws InterruptedException {
        guard.lockInterruptibly();
        try {
            return value;
        } finally {
            guard.unlock();
        }
    }

    boolean trySet(int next, long nanos) throws InterruptedException {
        if (!guard.tryLock(nanos, TimeUnit.NANOSECONDS)) {
            return false;
        }
        try {
            value = next;
            return true;
        } finally {
            guard.unlock();
        }
    }
}
```

Все обращения к value используют один guard. set ждёт захвата без отмены самого приобретения, read допускает interrupt при приобретении, trySet возвращает false при неуспешной timed попытке. nanos<=0 в последнем методе означает попытку без ожидания, не безусловный отказ. InterruptedException (далее IE) передаётся вызывающему. Если захват бросил исключение, соответствующий finally ещё не активен. Если исключение возникает в защищённом теле, finally снимает приобретённый захват, но не отменяет уже совершённую мутацию.

Опасный аналитический фрагмент (не запускается): try { guard.lockInterruptibly(); work(); } finally { guard.unlock(); }. Если приобретение выбросило IE без владения, finally добавит IMSE и может скрыть первоначальную ошибку. Если у потока уже был захват, ошибочный finally может снять его вместо несуществующего нового. При нескольких успешных захватах каждому нужен свой соответствующий release. Не использовать isLocked() как признак того, что именно этот вызов приобрёл lock.

## 2. I04. Способы приобретения ReentrantLock

Таблица относится к ReentrantLock, при валидных аргументах, обычном исполнении без overflow, статус прерывания первоначально clear, кроме явно указанных строк. «Свободен» означает отсутствие владельца; для fair lock наличие ожидающих имеет значение.

| Метод | Свободен / нет конкурентов | Текущий поток уже владеет | Владеет другой поток |
|---|---|---|---|
| lock() | Захват, depth1 | depth+1 | Ожидание до захвата |
| lockInterruptibly() | Захват, depth1 | depth+1 | Ожидание с возможностью отмены через IE |
| tryLock() | Немедленная попытка, при успехе true | true, depth+1 | false без ожидания освобождения |
| tryLock(t, unit) | Захват при соблюдении политики, true | true, depth+1 | Ожидание до успеха, interrupt либо истечения t |

При конкуренции за свободный lock успех конкретного вызова зависит от допустимого чередования. Для fair lock обычный lock, interruptible и timed варианты учитывают fair policy, а untimed tryLock её игнорирует. Reentrant захват владельца не превращается в ожидание освобождения самого себя. Timed t<=0 не ожидает; если свободен и разрешён политикой, захват всё ещё возможен. Нулевой timeout не отменяет проверку interrupt.

| Метод | Pending interrupt при входе | Interrupt в процессе ожидания приобретения |
|---|---|---|
| lock() | Не отменяет захват; в закреплённой реализации флаг сохраняется | Не отменяет захват; наблюдавшийся interrupt сохраняется/восстанавливается к успешному возврату |
| tryLock() | Не бросает IE, в закреплённой реализации флаг не проверяется и не очищается | Не ожидает освобождения, interrupt не является механизмом отмены этой попытки |
| lockInterruptibly() | IE, очистка флага, нового захвата нет | IE при отмене приобретения; флаг очищается |
| tryLock(t, unit) | IE/clear даже при t<=0 или reentrant захвате | IE при отмене; не путать с false при истечении времени |

Проверка pending interrupt у interruptible методов ReentrantLock имеет приоритет над нормальным или повторным захватом; у timed также над сообщением об истечении времени. Не обещаем, что interrupt, пришедший уже после успеха, отменит состоявшийся захват; дальнейшая политика отмены — обязанность кода. Для timed tryLock null TimeUnit приводит к NPE. Таблица не фиксирует порядок исключений при нескольких одновременных нарушениях предусловий.

Контракт интерфейса Lock допускает отличия поддерживаемых видов приобретения (например отмена только при входе, а не во время всей попытки). Не переносить таблицу на произвольную реализацию. ReentrantLock обеспечивает interruptible acquisition, в отличие от intrinsic monitor entry ([THREAD R05](../../examples/concurrency/thread-lifecycle/README.md)). Статус при обычном lock()/tryLock() уточнён по I-L/I-Q ниже: на закреплённой версии OpenJDK jdk-21+35 немедленные пути не очищают его, а успешное contended acquire в noninterruptible режиме восстанавливает наблюдённое прерывание. Это version-specific подтверждение, не универсальная семантика всех Lock.

### Один бюджет вместо полного timeout на каждую попытку

Пусть операция приобретает несколько locks или повторно ждёт условие. Если на каждый шаг дать полный timeout 100 ms, вся операция может ждать намного дольше. Для конечного неотрицательного budgetNanos определим start=System.nanoTime() один раз и remaining=budgetNanos-(System.nanoTime()-start) перед каждой попыткой. Для интервалов, представимых signed long, измерение прошедшего времени разностью корректно при переполнении самого счётчика; в примерах ограничим budget одним часом. Не сравниваем now с start+budget по абсолютному значению счётчика и не полагаемся на wall clock. Можно явно выбрать последнюю попытку с нулевым timeout (Math.max(0L, remaining)), либо сразу отказаться при исчерпании бюджета — это разные контракты.

Различайте false (не удалось захватить), IE (отмена), true (получен дополнительный захват), ошибку операции. TimeUnit задаёт единицы преобразования; при переводе к более грубым единицам возможна потеря дробной части, при переполнении некоторые преобразования насыщаются. Используем наносекунды и ограниченный бюджет. Таймаут ожидания lock не ограничивает выполнение защищённой операции, планирование потока или все возможные задержки возврата; false не доказывает deadlock.

## 3. Fairness и диагностика

### I05. Fair lock — не FIFO выполнения

new ReentrantLock() эквивалентен new ReentrantLock(false). Nonfair policy не обещает конкретного порядка обслуживания. Fair policy при конкуренции благоприятствует дольше ожидающим. Документация указывает отсутствие starvation в рамках этой политики и возможное уменьшение разброса времени получения lock ценой пропускной способности. Это не обещание абсолютного прогресса при неснятом владении, несправедливом scheduler или использовании попыток, обходящих политику. Один поток может получить fair lock несколько раз подряд, пока другие не планируются.

Допустимый аналитический сценарий: A отпускает fair lock, B уже ждёт, C выполняет untimed tryLock() до успешного захвата B. C может получить lock: это barging, разрешённый контрактом. Timed tryLock(0, TimeUnit.NANOSECONDS) не ждёт, но учитывает fairness и pending interrupt (в отличие от untimed). Если текущий поток уже владелец, повторный захват допустим при обеих политиках с учётом interruptible правил. Нельзя требовать фактически воспроизвести это расписание или измерением одного запуска доказать FIFO. Порядок прихода вызовов по часам, предоставления lock, исполнения тела и завершения — разные вещи. Ни один общий количественный рейтинг производительности не следует из API.

### I06. Что показывают методы наблюдения

| Метод ReentrantLock | Значение и ограничение |
|---|---|
| getHoldCount() | Число захватов текущим потоком, 0 если он не владелец. |
| isHeldByCurrentThread() | Владение текущим потоком. |
| isLocked() | Есть ли владелец вообще; состояние может измениться сразу после вызова. |
| isFair() | Настройка policy. |
| hasQueuedThreads(), hasQueuedThread(t) | Диагностическая проверка ожидающих приобретения; отмена может изменить результат, true не обещает будущего захвата. Null t для второго — NPE. |
| getQueueLength() | Оценка числа ожидающих приобретения, не точное admission condition. |
| getOwner(), getQueuedThreads() | Protected: best-effort owner (null при отсутствии), коллекция потенциально ожидающих без гарантированного порядка. |
| hasWaiters(c), getWaitQueueLength(c) | Диагностика конкретной associated Condition, caller должен владеть этим lock; длина — оценка (верхняя граница), true у hasWaiters не обещает будущего пробуждения. |
| getWaitingThreads(c) | Protected, best-effort collection потенциальных waiters, без порядка. |

Для трёх condition inspection methods документация перечисляет IMSE при невладении, IAE для чужой Condition, NPE для null. Рассматриваем изолированные ошибки с другими валидными предусловиями, не универсальную precedence. Не вводим subclass только ради проверки очереди. Отрицательный isLocked() не заменяет acquire: между этим чтением и действием другой поток может получить lock. Не использовать getState(), queue length или intent latch как доказательство фактического членства в очереди; это диагностика, не протокол передачи управления.

## 4. Condition: ожидание с освобождением блокировки

### I07. Условие, его предикат и принадлежность lock

Condition — объект ожидания для конкретного lock, создаётся через lock.newCondition(). Например, один guard защищает два независимых предиката readyA/readyB; cA и cB — два разных объекта Condition, связанные с тем же guard. Ждущие cA и cB могут быть уведомлены отдельно. Condition не хранит сам boolean: все проверки и изменения данных происходят под guard. Интерфейс Lock допускает отсутствие поддержки newCondition() (UnsupportedOperationException), а Condition может документировать особые требования владения и ordering. Ниже конкретно ReentrantLock.

При вызове await/signal/signalAll необходимо владеть associated explicit lock, иначе IMSE (изолированное нарушение, валидные аргументы). Владение другим lock или монитором объекта Condition недостаточно. Успешное ожидание атомарно освобождает associated lock относительно протокола ожидания и изменения предиката; чужой lock не освобождается. Для ReentrantLock все прежние hold counts восстанавливаются перед нормальным возвратом. Это не просто один unlock.

```text
worker: owns aux, owns L (holdCount=2)
  → await on cA associated with L: release L fully, aux retained
controller: acquire L → update predicate → signal cA → unlock L
worker: eligible to reacquire L → reacquire (depth=2) → return → check predicate
```

Стрелки показывают возможную последовательность при успешном сигнале и захвате, не обязательный scheduler trace. Signal не отпускает L и не передаёт владение немедленно; worker может продолжить защищённое тело только после reacquire. При normal return он может увидеть предикат false из-за spurious wakeup, сигнала о другом состоянии или действий другого участника. Поэтому while, не if. Condition object monitor methods wait/notify не управляют данным протоколом. Сравните с [MONITOR](monitors.md): там один wait set на объект, здесь отдельные conditions на одном guard.

### I08. Прерывание ожидания и восстановление глубины

Interruptible await имеет несколько причин выхода: signal/signalAll, interrupt, spurious wakeup; timed варианты добавляют истечение времени. В обычном корректном ReentrantLock протоколе возврат после ожидания, включая IE при отмене фактического ожидания, требует восстановления associated lock до прежнего hold count. Если поток прерывается, пока notifier удерживает lock, исключение не обязано возникнуть немедленно: нужно reacquire.

При pending interrupt на входе Condition API для interruptible await не устанавливает, проверяется ли interrupt до освобождения lock. В pinned jdk-21+35 I-Q await()/awaitNanos() проверяют Thread.interrupted() до освобождения, и при корректном владении preinterrupt приводит к IE/clear, исходная глубина остаётся. При actual wait путь I-Q сохраняет depth и вновь приобретает его перед обычным завершением/выбрасыванием IE вследствие отмены. Тест holdCount после catch подтверждает владение, но сам по себе не доказывает отсутствие промежуточного release в preinterrupt ветви. Не переносить JLS §17.2 для Object.wait на Condition; исключительные сбои VM, неверные аргументы и их сочетания не анализируются этой схемой.

При awaitUninterruptibly поток отдаёт associated lock и продолжает ожидание несмотря на interrupt (общий контракт допускает spurious return); когда нормально возвращается, interrupt status, установленный до/во время ожидания, остаётся установленным. ReentrantLock восстанавливает depth. Нет timed overload у awaitUninterruptibly. Нельзя применять interrupt как гарантированный способ прекратить это ожидание. Пример аналитический: worker depth2 с pending flag вызывает awaitUninterruptibly, controller захватывает L, делает ready=true, signal, unlock; worker возвращается с depth2 и установленным flag. Не запускаем бессрочное ожидание без гарантированного участника.

При соревновании signal и interrupt интерфейс Condition допускает предпочтение отмены нормальному возврату (для timed форм также исходу timeout). Если реализация выбрала отмену вместо получения сигнала, она должна перенаправить сигнал другому ожидающему, если такой есть. Это правило Condition, не формула множества s из JLS Object.wait. Для обычного await закреплённая I-Q реализация различает два пути: отмена до перехода к reacquisition → reacquire saved depth → IE; сигнал уже перевёл ожидание в путь reacquisition, затем interrupt → reacquire → normal return с сохранённым/восстановленным pending status. Не предсказываем, какой исход получится при конкретной гонке; при новом interrupt после очистки статус может снова стать true. Нормальный возврат с pending flag не является подтверждением успешной бизнес-операции; приложение выбирает политику отмены. IE не проглатывают: пробрасывают либо на границе восстанавливают статус и завершают работу согласно контракту.

### I09. Пять вариантов ожидания

Все строки относятся к корректному использованию associated ReentrantLock, при этом отличия интерфейса Condition описаны выше. После выхода проверяется предикат под lock; ни один возврат сам по себе не доказывает его истинность.

| Вызов | Контракт |
|---|---|
| await() | Interruptible ожидание без заданного срока; normal return или IE, возможен spurious wakeup. |
| awaitUninterruptibly() | Ожидание без отмены по interrupt, сохраняет статус при normal return. |
| awaitNanos(n) | Interruptible относительное ожидание; возвращает оценку оставшихся наносекунд, <=0 времени не осталось, >0 можно использовать для повторного ожидания. |
| await(t, unit) | Interruptible относительное ожидание, boolean time outcome (по API поведенчески соответствует awaitNanos(unit.toNanos(t)) > 0). |
| awaitUntil(Date deadline) | Interruptible ожидание до абсолютной даты; false если deadline истёк при возврате, иначе true по контракту. |

Timed boolean не означает condition true/false. Оценка awaitNanos — не точный timestamp, и после истечения срока требуется reacquire, который может задержаться. Для Date deadline при повторном ожидании используют ту же дату; абсолютная дата относится к wall clock, изменение системных часов влияет на интерпретацию срока, в отличие от относительного elapsed budget по nanoTime. Не обещаем равенство внутренней реализации timed методов или точность времени. Null unit/deadline — NPE согласно API при изолированном нарушении, без переноса проверки порядка из Object.wait.

## 5. Guarded protocol: один guard, разные predicates

### I10. Выбор signal и signalAll

У ReentrantLock Condition документирован FIFO порядок **выбора ожидающих для сигнала**. Порядок повторного приобретения L — обычная политика ReentrantLock: default не задан, fair благоприятствует дольше ожидающим. Выбор первого waiter не означает, что он начнёт выполнять тело раньше любого конкурента; signal вызывается под L, поток должен восстановить владение. Это не гарантия FIFO completion, точного состава очереди или fairness scheduler. Не распространять FIFO selection на любую Condition.

signal выбирает одного текущего ожидающего на данной condition (если есть), signalAll уведомляет всех текущих ожидающих на ней. Signal при отсутствии waiter не запасает permit на будущее. Signal подходит, если один переход делает возможным одно действие и любой выбранный waiter относится к подходящему классу, а протокол liveness учитывает cancellation. При широком изменении состояния (например close, которое должен заметить каждый) обычно нужен signalAll и соответствующий предикат. Если на одной Condition ожидаются разные предикаты, снова возникает проблема выбора неподходящего waiter; разные conditions не исправляют неправильный выбор самих предикатов. SignalAll даёт возможность перепроверить состояние, а не гарантирует успех каждого.

### I11. Одно место, две очереди ожидания

У одного буфера вместимости 1 состояние full/item. Инвариант: full означает, что имеется ровно один доступный item; empty означает, что читать item как доступный нельзя. Все чтения и записи под одним guard, put ждёт notFull, take ждёт notEmpty. Для учебного примера без close, без таймаута, с одним или несколькими producers/consumers:

```java
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

class OneSlot {
    private final ReentrantLock guard = new ReentrantLock();
    private final Condition notEmpty = guard.newCondition();
    private final Condition notFull = guard.newCondition();
    private boolean full;
    private int item;

    void put(int value) throws InterruptedException {
        guard.lockInterruptibly();
        try {
            while (full) {
                notFull.await();
            }
            item = value;
            full = true;
            notEmpty.signal();
        } finally {
            guard.unlock();
        }
    }

    int take() throws InterruptedException {
        guard.lockInterruptibly();
        try {
            while (!full) {
                notEmpty.await();
            }
            int value = item;
            full = false;
            notFull.signal();
            return value;
        } finally {
            guard.unlock();
        }
    }
}
```

Здесь методы приобретают lock interruptibly до try, при IE из await остаются владельцами восстановленной блокировки, finally освобождает захват. Уже выполненный переход не откатывается автоматически при interrupt после него. Граница cancellation: отмена при захвате/ожидании; после прохождения условия операция завершает защищённый переход, даже если пришёл новый запрос. Нет постпроверки флага, которая могла бы оставить незавершённым обновление item/full. Требуются участники, способные изменять состояние; это иллюстрация протокола, не production BlockingQueue и не гарантия завершения без peer.

Writer меняет состояние, сигнализирует соответствующую Condition, полностью освобождает L. Reader приобретает L, проверяет условие, выполняет действие. Signal сам по себе не отдельное правило публикации ordinary item: эффекты памяти даёт release/acquire L (I02). Если предикат уже true, ждать не нужно. Если проснулся C1, но другой C2 успел под L забрать элемент, C1 после reacquire снова видит empty. С if он мог бы прочитать отсутствующий элемент, while исключает это. Даже при явном сигнале правильной condition перепроверка обязательна. Сигнал и мутация выполняются под одним guard; порядок «изменить, затем сигнализировать» делает протокол ясным и не оставляет ложного сигнала при исключении до мутации. Не утверждаем, что обратный порядок внутри одного непрерывного захвата всегда нарушает контракт, если изменение всё же гарантированно выполнено до unlock.

В [legacy BoundedBlockingQueue](../../labs/concurrency/src/main/java/labs/concurrency/BoundedBlockingQueue.java) один intrinsic monitor, оба класса ждут в одном wait set и notifyAll позволяет перепроверить full/empty. [MONITOR I10](monitors.md) показывает, как notify при смешанных предикатах может выбрать неподходящего producer вместо consumer. Здесь сигнал notEmpty направлен только соответствующему классу, notFull — другому; нет доказательства абсолютного прогресса. Для production используйте подходящую реализацию BlockingQueue, а не копию учебного буфера. Existing [тесты очереди](../../labs/concurrency/src/test/java/labs/concurrency/BoundedBlockingQueueTest.java) используют timed Future.get: timeout не доказывает, что worker уже ждёт; legacy executor.close может ждать. Не повторяем или не ремонтируем их в этой теме.

### I09 (продолжение). Condition-first и один бюджет времени

Пример одноразовой публикации (один writer, нет reset), где timeout включает время начального приобретения guard. Контракт результата: BUSY — acquire не удался, TIMEOUT — guard получен, predicate false и бюджет истёк, READY — predicate true при наблюдении под guard. IE отдельно пробрасывается. После успешного acquire при true отдаём результат даже при исчерпании бюджета; это condition-first, а не строгий deadline. Нулевая timed попытка при истечении бюджета разрешена контрактом. Pending interrupt на входе в timed acquire имеет приоритет даже перед уже готовым состоянием; если interrupt приходит после acquisition, обработка зависит от того, потребовалось ли вызвать interruptible await.

```java
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

class TimedMessage {
    enum Status { BUSY, TIMEOUT, READY }
    record Result(Status status, int payload) {}

    private final ReentrantLock guard = new ReentrantLock();
    private final Condition changed = guard.newCondition();
    private boolean ready;
    private int payload;

    void publish() {
        guard.lock();
        try {
            payload = 67;
            ready = true;
            changed.signalAll();
        } finally {
            guard.unlock();
        }
    }

    Result await(long budget) throws InterruptedException {
        if (budget < 0 || budget > 3_600_000_000_000L) {
            throw new IllegalArgumentException("budget");
        }
        long start = System.nanoTime();
        long remaining = budget - (System.nanoTime() - start);
        if (!guard.tryLock(Math.max(0L, remaining), TimeUnit.NANOSECONDS)) {
            return new Result(Status.BUSY, 0);
        }
        try {
            while (!ready) {
                remaining = budget - (System.nanoTime() - start);
                if (remaining <= 0) {
                    return new Result(Status.TIMEOUT, 0);
                }
                changed.awaitNanos(remaining);
            }
            return new Result(Status.READY, payload);
        } finally {
            guard.unlock();
        }
    }
}
```

В отличие от использования оценки awaitNanos как единственного бюджета, здесь пересчитываем остаток от общего start: включаем время проверок и acquire. При свободном guard и budget=0, ready=true даёт READY67 без ожидания, false даёт TIMEOUT без вызова await. При false и положительном бюджете без publisher результат TIMEOUT только если elapsed>=budget при проверке, число await может быть нулевым (бюджет уже истёк) или большим. Reacquire может занять больше, чем остаток ожидания, при true после reacquire возвращается READY даже позднее бюджета. Нет верхней гарантии wall-clock для всего метода. Не удерживать чужой ресурс, необходимый publisher. В случае IE при acquire finally не исполняется, при IE из actual await глубина восстановлена до finally. Нулевой budget не превращается в бессрочное ожидание. Если нужен cancellation-first или strict deadline, явно меняется контракт проверки, но это не превращает весь код в универсально interruptible/bounded.

## 6. Несколько ресурсов и выбор механизма

### I12. Частичное приобретение и исключения

Два потока могут создать цикл: A удерживает L1 и ждёт L2, B удерживает L2 и ждёт L1. ReentrantLock сам по себе не устраняет deadlock. При всех участниках, соблюдающих общий строгий порядок приобретения, такой цикл захватов исключается; для динамического выбора ресурсов нужен стабильный порядок, включая разрешение равных ключей (разные locks должны получить однозначный порядок, один и тот же ресурс можно обработать как один). Это не устраняет зависимости от I/O, callback, join или ожидания другого ресурса под lock.

Другой подход: попытаться получить оба ресурса за один бюджет, при отказе второго освободить первый. Пример фиксированного порядка, first/second — два разных private locks; защищённый переход uses++ выполняется только при владении обоими, чтение счётчика под first. Здесь нет внешних вызовов или повторных попыток, переполнение счётчика не относится к контракту приобретения.

```java
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

class TwoResources {
    private final ReentrantLock first = new ReentrantLock();
    private final ReentrantLock second = new ReentrantLock();
    private long uses;

    boolean tryUseBoth(long budget) throws InterruptedException {
        if (budget < 0 || budget > 3_600_000_000_000L) {
            throw new IllegalArgumentException("budget");
        }
        long start = System.nanoTime();
        long remaining = budget - (System.nanoTime() - start);
        if (!first.tryLock(Math.max(0L, remaining), TimeUnit.NANOSECONDS)) {
            return false;
        }
        try {
            remaining = budget - (System.nanoTime() - start);
            if (!second.tryLock(Math.max(0L, remaining), TimeUnit.NANOSECONDS)) {
                return false;
            }
            try {
                uses++;
                return true;
            } finally {
                second.unlock();
            }
        } finally {
            first.unlock();
        }
    }

    long uses() {
        first.lock();
        try {
            return uses;
        } finally {
            first.unlock();
        }
    }
}
```

Если second.tryLock вернул false или выбросил IE, срабатывает только внешний finally; нельзя вызвать unlock второго без полученного захвата. После true оба finally исполняются в обратном порядке. Если защищённый переход уже сделал мутацию и выбросил ошибку, снятие блокировок не означает rollback данных. В отличие от synchronized, Lock позволяет освобождение не в той же лексической области (например захват A, затем B, release A, acquire C, release B при обходе структуры); для ReentrantLock владелец остаётся тем же потоком, это не передача владения другому. Для обычных операций вложенные try/finally проще проверять.

Timeout может быть результатом конкуренции, неудачной попытки или задержки scheduler, не доказательством цикла. Повторять попытки бесконечно с отказами и откатами тоже опасно: livelock — участники активны, но не добиваются полезного результата. Ограничивайте число попыток/общий бюджет по контракту, не обещайте, что один tryLock гарантированно предотвращает любые deadlocks. Не вызывайте блокирующий чужой код под guard, если не доказаны зависимости; при возможности сформируйте снимок под lock и передайте наружу после unlock. Полный анализ deadlock/livelock/starvation/диагностики — CON-FAILURES.

### I13. Что выбрать

| Требование | Подход |
|---|---|
| Обычный лексически ограниченный инвариант | synchronized, если достаточно intrinsic monitor и его wait set. |
| Нужны cancel/try/timed acquire или отдельные условия | ReentrantLock и Condition при соблюдении владения и полного протокола. |
| Независимое значение/публикация полной версии | volatile при выполнении условий [CON-VOLATILE](volatile.md). Не даёт атомарный переход нескольких writers. |
| Атомарный RMW одной переменной/ссылки | Подходящий atomic API, а не отдельные read/write; см. [RACE](race-conditions.md). |
| Ограничение количества одновременных участников | [Semaphore](semaphore.md): permits, release не требует владения потоком. ReentrantLock — исключительное владение, только owner может unlock. |

Выбирать по инварианту и возможностям API, а не по общему обещанию скорости. Блокировки JVM не распределённые locks. Shared read/write locks и StampedLock — CON-RWLOCK, CAS/ABA/progress/access modes — CON-ATOM, AQS/LockSupport park/unpark — отдельный CON-PARK или согласованное углубление, virtual threads/pinning — CON-VIRTUAL. Не выводим свойства этих механизмов из чужого контракта и не описываем CPU/OS internals.

## 7. I14. Что показывает контролируемая практика

По принятому плану новый runner будет содержать пять групп наблюдений (R01–05); ссылка на его README станет действительной после интеграции ролью 03. Ниже критерии, **не фактические результаты** новых многопоточных прогонов.

| Группа | Проверяемый контракт |
|---|---|
| R01 | Явный/встроенный lock independence, reentrant counts 0→1→2→1→0, exception-safe release, isolated invalid ownership/arguments, free/reentrant preinterrupt matrix и preinterrupt awaitNanos. |
| R02 | Controller держит B; worker получает false для immediate, timed zero/negative/positive; wrong-owner unlock IMSE, partial acquisition A освобождён при отказе B. После release возможен успешный bounded acquire. |
| R03 | Controller удерживает B, прерывает попытку lockInterruptibly; worker получает IE/clear и не приобретает B до освобождения. После release отдельная попытка успешна. |
| R04 | Два predicates, две Conditions, false epoch для A, повторная проверка false до публикации 67; B получает 68 только после собственной публикации. Exact depth restoration и aux retained. |
| R05 | При false predicate interrupt без signal; после ожидания IE/clear с восстановленной глубиной, balanced unlock. Condition-first helper проверяет true/zero, false/zero и false/positive, один бюджет. |

R02: controller удерживает B до bounded completion checkpoint попытки worker; этот путь должен завершаться без получения B. Worker имеет A, пытается B с общим бюджетом, при false снимает только A. Если произошло неожиданное приобретение, снимает свой захват и отмечает ошибку, не оставляет lock захваченным. Controller отпускает B в finally до join/cleanup. Неудачный timed acquire под известным владением доказывает отказ в заданной ситуации, не фактическое нахождение в очереди и не точное время ожидания. После release другой bounded acquire проверяет доступность, но helper synchronization может также публиковать данные.

R03: intent latch сообщает, что worker собирается вызвать lockInterruptibly. Controller всё ещё держит B, поэтому worker не может получить B до release. Interrupt может прийти до входа в метод или во время acquisition — оба пути допускают IE. Controller под B ждёт только ограниченный checkpoint отмены, который не требует получения B, затем отпускает B. Никакого join под B. Worker явно регистрирует cancelled/clear/no ownership и отсутствие protected action; после открытия release gate вне B делает bounded попытку и освобождает свой захват. Не требуем определённый Thread.State или доказательство «точно прервали стоящего в очереди».

R04: controller регистрирует два worker. A владеет отдельным aux и дважды L, B один раз L; обе ready=false под L. Каждый сообщает first checkpoint после проверки своего false под L и перед bounded awaitNanos. Controller ждёт оба checkpoint вне L и затем bounded acquire **того же L**. Если final outcomes успешны, никакого раннего выхода, timeout или failure не было, получение L свидетельствует, что оба ранее действительно освободили его хотя бы раз. Это не доказательство одновременного членства в wait sets.

Controller под L устанавливает epochA=1, cA.signal() при readyA=false, unlock. A после хотя бы одного await видит epoch1/false под L, сообщает второй checkpoint и продолжает ожидать. Controller ждёт этот checkpoint вне L, вновь получает L, проверяет обе false и отсутствие потребления A, публикует readyA=true/payloadA=67, cA.signal(), освобождает L. A читает 67 и проверяет depth2 и aux; после inner unlock depth1, после outer depth0, aux удерживается до своего unlock. Controller может дождаться завершения A вне L, затем под L публикует readyB=true/payloadB=68 и cB.signalAll, unlock. B проверяет и потребляет 68 под L, затем depth0. B не потребляет при false независимо от возможных spurious returns; это проверка инварианта, а не доказательство, что сигнал cA физически никогда не разбудил B или что signal был единственной причиной пробуждения. Не фиксируем FIFO, число пробуждений или точный состав очередей.

R05: fresh L, worker дважды захватил L, false predicate, checkpoint, bounded awaitNanos. Controller получает L после checkpoint (при исключении ранней ошибки/timeout из successful-path доказательства), прерывает worker без изменения predicate и без signal, сразу отпускает L. Worker catch IE внутри inner scope проверяет depth2 и cleared status при отсутствии второго interrupt, затем unlock до 1/0. При spurious removal до interrupt возможно IE из следующего preinterrupted await, это всё равно корректная отмена при ещё не истёкшем бюджете. Timeout не засчитывается как cancellation. Дополнительный helper — условие first после acquisition, positive remaining пересчитывается, no await при true или false+0, false+positive timeout только после истечения бюджета, без upper wall-clock assertion и фиксированного числа waits.

```text
target HB:  writer under L → full unlock L → worker successful reacquire L → read
helper HB:  countDown(checkpoint) → successful await(checkpoint)
            worker final actions → confirmed join by controller
```

Стрелки обозначают пути видимости, не физические очереди. Helper edges не заменяют доказательство acquire/release; writer→latch→reader может сам публиковать данные, как уже разобрано в [CON-VOLATILE](volatile.md). Протоколы не используют sleep-based coordination или произвольное polling состояния.

### Границы безопасного стенда и источников

Все started workers/gates/outcomes регистрируются; один monotonic work budget на сценарий, один общий cleanup budget, bounded timed controller acquire, bounded waits/joins. В R02/R03 контроллер держит B только пока ждёт исход, который не требует B для завершения; в R04/R05 никаких latch await/join под L, необходимым peer, кроме target await, освобождающего L. Release в finally только владельцем и только успешных захватов. Controller освобождает свои locks до cleanup; cleanup не приобретает потенциально зависший lock и не вызывает чужой unlock. Открывает необходимые gates, прерывает живых workers, подтверждает termination через joins с остатком общего бюджета. Ошибки workers и timeout отдельны от бизнес-успеха. Проверять pending interrupt controller до и после join (в том числе если target уже завершён), и на поздней границе cleanup; сохранить primary failure и genuine independent suppressed cleanup errors без повторного добавления той же ошибки, восстановить или передать interrupt согласно контракту. Failure и controller interruption controls нужны в каждом прогоне. No daemon escape, unbounded executor.close/join, forced stop. Не обещаем универсальный bounded acquire/reacquire/cleanup при broken protocol или зависшем владельце. Внешний watchdog при превышении времени — FAIL, не успешное освобождение. Эти принципы опираются на [MONITOR runner](../../examples/concurrency/monitors/README.md) и [THREAD runner](../../examples/concurrency/thread-lifecycle/README.md), но не изменяют их. Не тестируем forced FIFO/spurious/interrupt-signal winner, вечный deadlock или unbounded awaitUninterruptibly.

**Узкие implementation loci.** Pinned OpenJDK jdk-21+35 commit 890adb6410dab4606a4f26a942aed02fb2f55387: [I-L ReentrantLock.java L118–183](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/util/concurrent/locks/ReentrantLock.java#L118-L183) и L195–250; [I-Q AbstractQueuedSynchronizer.java L700–730](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/util/concurrent/locks/AbstractQueuedSynchronizer.java#L700-L730), L1645–1768. Только для уточнения статуса ordinary acquire/tryLock и восстановления состояния при корректном await/interrupt; контракт API первичен. Не выводим универсальные guarantees всех Lock/Condition, внутренние очереди, layout, park pipeline, pinning, native behavior или точный порядок mixed-invalid exceptions. Никаких all-schedules proof, benchmark или вывода о физическом исполнении из одного теста.

## Самопроверка

- Почему synchronized(lock) и lock.lock() не один guard? Почему false из tryLock не разрешает читать данные?
- Какие методы реагируют на preinterrupt при reentrant acquire? Где именно должен начинаться try?
- Чем timed tryLock(0, unit) отличается от tryLock() для fair lock?
- Какие locks и сколько захватов возвращает await? Когда ожидание заканчивается IE?
- Почему FIFO signal не означает FIFO исполнения? Почему even correct signal не отменяет while?
- Как обосновать отдельные notEmpty/notFull и обработать partial acquisition без чужого unlock?
- Что доказывает checkpoint, а что — последующее приобретение того же L при исключении раннего отказа?

## Источники и пределы

A: [Lock Java21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/Lock.html), [ReentrantLock](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/ReentrantLock.html), [Condition](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/Condition.html), [package locks](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/package-summary.html), [JLS §17.4.4–5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html#jls-17.4.4), [§14.19](https://docs.oracle.com/javase/specs/jls/se21/html/jls-14.html#jls-14.19), [Thread](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Thread.html), [System.nanoTime](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/System.html#nanoTime()), [TimeUnit](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/TimeUnit.html), [CountDownLatch](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/CountDownLatch.html). B/C: Oracle Lock Objects (JDK8), Baeldung Q14–16, Chernyshov 07/19, Teamlead L1557–1582 — точные loci и пробелы в [G1](../../docs/plans/CON-LOCK.md). C — вопросы интервью, не нормативные ответы и не проверенная частотность. Не копируем unbounded retries/sleep, swallowed IE или абсолютные fairness/performance claims. I ограничены pinned loci выше. Четыре полных Java-класса — самостоятельные фрагменты для компиляции; остальные схемы/таблицы аналитические. R01–05 проверяются отдельно после интеграции, N=0, standalone exercise=0.
