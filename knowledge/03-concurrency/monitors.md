# CON-MONITOR — synchronized, мониторы и ожидание условия

**Java SE 21, без preview.** [Принятый план MO-01–43](../../docs/plans/CON-MONITOR.md). Предпосылки: [потоки и их жизненный цикл](threads.md), [гонки и инварианты](race-conditions.md), [Java Memory Model](java-memory-model.md).

Пусть один поток кладёт результат вычисления в общий объект, а другой должен дождаться этого результата. Одного взаимного исключения мало: читателю надо уступить доступ писателю, если результат ещё не готов, а затем проверить состояние заново. Для этого Java предоставляет монитор объекта и протокол ожидания условия.

В этой статье мы сначала определим, кто и какой монитор захватывает, затем построим протокол защиты общего состояния и разберём, что происходит при ожидании, уведомлении, прерывании и истечении времени.

## 1. Какой объект является монитором

### I01. Идентичность и владение

Каждый объект Java (включая массив) связан с intrinsic monitor. Монитор можно представить как средство взаимного исключения с владельцем и числом его незавершённых захватов. У объекта также есть wait set — множество потоков, ожидающих через wait именно на нём. Это модель контракта, не схема физических очередей JVM.

```text
Object m:
  monitor: owner A, depth 2
  contenders: B (пытается захватить m)
  wait set: C (выполнил wait на m и освободил его)
```

На схеме разные роли: A владеет монитором, B ждёт возможности входа, C ждёт удаления из wait set и последующего повторного захвата. Наличие C не мешает A владеть m. Это допустимая конфигурация, а не утверждение о текущем состоянии конкретного JVM-потока. В один момент владеть монитором может не более одного потока.

Тождество мониторов определяется тождеством объектов, а не equals или hashCode. Если alias == m, оба имени обозначают один монитор. Если два объекта равны по содержимому, но не идентичны, их мониторы различны. В следующем примере record Key содержит только число; создаются два разных экземпляра, не value-based wrapper.

```java
class MonitorIdentity {
    record Key(int id) {}

    static void demo() {
        Key first = new Key(67);
        Key alias = first;
        Key other = new Key(67);
        synchronized (first) {
            System.out.println(first.equals(other)); // true
            System.out.println(Thread.holdsLock(alias)); // true
            System.out.println(Thread.holdsLock(other)); // false
        }
        System.out.println(Thread.holdsLock(first)); // false
    }
}
```

Thread.holdsLock(obj) сообщает, владеет ли **текущий** поток этим монитором; для null бросает NPE. Метод не измеряет глубину захвата, не даёт владельца чужого монитора и не является способом координировать чужие потоки.

### Методы и блоки

| Форма | Что захватывается |
|---|---|
| synchronized instance method | Монитор this фактического получателя вызова. |
| static synchronized method класса C | Монитор объекта Class, представляющего **объявляющий** класс C. |
| synchronized (expression) { ... } | Монитор объекта, вычисленного expression. |

Синхронизированные методы и блоки используют один механизм: synchronized(this) конкурирует с synchronized методом того же экземпляра. Два разных this — разные мониторы; static synchronized и instance synchronized обычно не мешают друг другу, поскольку Class и экземпляр — разные объекты. Но несинхронизированные методы и прямые обращения к полям не блокируются автоматически только из-за того, что кто-то захватил монитор объекта. Участники должны соблюдать протокол.

Наследование не меняет этот принцип. Вызов унаследованного instance method на Child захватывает именно этот Child (this). Унаследованный static method, объявленный в Base, захватывает Base.class даже при обращении через Child. Скрытый static method класса Child захватывает Child.class. Override может не иметь synchronized: модификатор не часть сигнатуры, и синхронизация определяется реально исполняемым методом. Вызов super.synchronizedMethod внутри override приобретёт монитор this на время этого вызова.

```java
class MonitorDispatch {
    static class Base {
        synchronized boolean instance() {
            return Thread.holdsLock(this);
        }

        static synchronized boolean inherited() {
            return Thread.holdsLock(Base.class)
                    && !Thread.holdsLock(Child.class);
        }

        synchronized boolean overridden() {
            return Thread.holdsLock(this);
        }
    }

    static class Child extends Base {
        @Override
        boolean overridden() {
            return Thread.holdsLock(this);
        }
    }

    static void demo() {
        Child c = new Child();
        System.out.println(c.instance()); // true
        System.out.println(Child.inherited()); // true
        System.out.println(c.overridden()); // false вне guard
    }
}
```

Если caller уже владеет монитором, несинхронизированный override тоже может увидеть holdsLock(this)=true; это не доказывает, что сам override его захватил. См. [CORE-INHERITANCE](../01-java-core/inheritance.md).

Для именованного класса идентичность включает binary name и defining class loader. Два определения одного имени разными определяющими загрузчиками дают разные объекты Class и разные мониторы; два initiating loader не обязательно означают два определения. Class initialization lock LC не обязана совпадать с C.class, см. [CORE-INIT](../01-java-core/initialization.md) и [CON-JMM](java-memory-model.md). Не считать static synchronized глобальной блокировкой всех экземпляров или всех процессов.

### I04. Вычисление объекта, выход и reentrancy

В synchronized(expression) выражение вычисляется один раз до входа. Его тип должен быть ссылочным; primitive int не преобразуется здесь автоматически в Integer. Если вычисление бросило исключение, тело не выполняется и соответствующего захвата не было. Если получено null, бросается NullPointerException. Если получен объект, захватывается именно он, и при выходе освобождается соответствующий захват даже при переприсваивании переменной-ссылки внутри блока.

```java
class MonitorExit {
    private int evaluations;
    private final Object original = new Object();

    private Object choose() {
        evaluations++;
        return original;
    }

    void demo() {
        Object alias = original;
        RuntimeException sentinel = new RuntimeException("sentinel");
        try {
            synchronized (choose()) {
                alias = new Object();
                synchronized (original) {
                    System.out.println(Thread.holdsLock(original)); // true
                    System.out.println(Thread.holdsLock(alias)); // false
                }
                System.out.println(Thread.holdsLock(original)); // true
                throw sentinel;
            }
        } catch (RuntimeException e) {
            if (e != sentinel) {
                throw e;
            }
            System.out.println(Thread.holdsLock(original)); // false
            System.out.println(evaluations); // 1
        }
    }
}
```

Повторный захват того же монитора тем же потоком называется reentrancy. При первом входе глубина 1, при вложенном входе 2, при внутреннем выходе 1; только внешний выход в этом примере полностью освобождает монитор. Если вызванный synchronized метод использует тот же this, это также повторный захват. Не нужно освобождать монитор вручную; нормальный return или исключение при выходе снимают соответствующий захват. Если исключение перехвачено внутри ещё не завершившегося внешнего synchronized, внешний захват сохраняется.

Это exception-safe release, не rollback: списание с одного счёта перед исключением не отменяется автоматически. Нельзя полагаться на выполнение выходов при принудительном завершении JVM. Аналитический compiler-negative N01: int lock=67; synchronized(lock) {} — недопустимое выражение по JLS §14.19; вместо этого нужен объект, например private final Object guard = new Object(). Ошибка null и неправильное владение монитором при wait — другие случаи, обнаруживаемые во время выполнения.

## 2. Монитор защищает протокол, а не имя поля

### I02. Взаимное исключение и happens-before

Определите общий инвариант и его участников. Например, у одного счётчика есть writers, меняющие value, и readers, возвращающие value. Если каждый использует один монитор m, обращения сериализуются, и действует следующий путь:

```text
A: lock(m) → write value=67 → unlock(m)
SW: unlock(m) A → subsequent lock(m) B
B: lock(m) → read value → unlock(m)
```

Стрелки внутри строки — program order, межпоточное ребро SW задаёт JLS §17.4.4. По транзитивности write HB read. При отсутствии других записей между ними в смысле модели и конкурирующих writers читатель видит 67. Подробный критерий наблюдаемой записи — [CON-JMM](java-memory-model.md). Ни порядок по часам, ни unlock другого монитора сами по себе не устанавливают нужную связь.

Если update использует synchronized(this), а другой update этого же поля использует synchronized(privateLock), они не конкурируют за один монитор. Аналогично static counter, защищённый instance methods разных экземпляров, может иметь data race. Защищать нужно все операции, влияющие на инвариант, включая чтение и составные переходы. Два отдельно synchronized метода canReserve/commit не гарантируют целостность резервации — [CON-RACE](race-conditions.md) и [RACE R01/R03](../../examples/concurrency/race-conditions/README.md) показывают контрпример и исправление. Пример минимального единого протокола — [SynchronizedCounter](../../labs/concurrency/src/main/java/labs/concurrency/SynchronizedCounter.java), оба метода используют this.

### I03. Как выбрать guard

Часто удобно сделать guard отдельным private final Object, созданным вместе с объектом-владельцем. Не выдавать его наружу и использовать везде для одного защищаемого состояния. Если состояние static и разделяется всеми экземплярами, guard тоже должен быть общим (например private static final). Final обеспечивает стабильность ссылки, не автоматическую безопасность данных. Публичный this или Class может быть осознанной частью документированного протокола, например при составной операции над синхронизированной обёрткой коллекции. См. [COL-CONCURRENT](../02-collections/concurrent.md).

Если guard можно заменить, A может уже владеть старым объектом, а B захватить новый. Даже volatile-ссылка на guard не делает эти мониторы одним. Не используйте строки с интернированными значениями или boxed numbers как случайные locks. Две строки-литерала "key" обозначают один интернированный объект; два boxing conversion константного int 67 в Integer по JLS §5.1.7 дают идентичные ссылки. Для произвольных значений за гарантированными диапазонами не следует угадывать identity. Integer — value-based класс, его API предписывает не использовать такие экземпляры для синхронизации. Предупреждение компилятора/политика сборки не равнозначны языковому запрету любого ссылочного выражения; N01 отличается тем, что выражение primitive. Подробнее [CORE-STRINGS](../01-java-core/strings.md). Не исполняем синхронизацию на таких объектах для демонстрации.

Сокращать критическую секцию полезно только при сохранении инварианта. Например, под guard можно подготовить независимый неизменяемый снимок, отпустить guard и затем вызвать внешний callback, если контракт допускает, что исходное состояние уже изменится. Нельзя вынести check наружу, а commit внутрь только ради короткой секции. Вызов внешнего кода под монитором может вызвать обратный вход, другой lock или блокирующий I/O; это также вопрос liveness, а не только производительности.

Intrinsic monitor не поддерживает try-enter, timed enter и interruptible enter в синтаксисе synchronized. Прерывание ожидающего входа не отменяет захват, а прерывание владельца не отнимает владение. [THREAD R05](../../examples/concurrency/thread-lifecycle/README.md) уже проверяет: controller удерживает монитор, worker сообщает intent, controller прерывает его, освобождает монитор; worker входит и наблюдает флаг. Intent сам по себе не доказывает BLOCKED. Не обещаем порядок приобретения, fairness или срок входа. Явные Lock/Condition — [CON-LOCK](locks.md); семафор отличается тем, что допускает заданное количество разрешений и не требует ownership при release, см. [CON-SEM](semaphore.md).

## 3. Ожидание на мониторе

### I05. Wait set и entry contention

Методы Object.wait, notify, notifyAll объявлены final. Их вызывает текущий поток на объекте-получателе: wait помещает самого вызывающего в ожидание, notify/notifyAll воздействуют на wait set получателя. Вызов на объекте Thread не означает, что именно представленный им поток начнёт ждать. Вызов требует владеть монитором именно этого объекта. Например, владение synchronized(a) не разрешает b.wait(1), если a != b и b не захвачен.

Состояния Thread.State — диагностические снимки JVM, не протокол передачи управления. Различайте:

| Состояние / действие | Что ожидается и какие мониторы удерживаются |
|---|---|
| BLOCKED | Попытка входа в monitor либо его повторный захват после wait. Ранее захваченные другие мониторы могут оставаться у потока. |
| WAITING | Например, wait без временного критерия, join без таймаута; причины различны. |
| TIMED_WAITING | Например, wait с положительным временем, timed join, sleep. |
| sleep | Приостанавливает текущий поток, не освобождая его мониторы. |
| join | Ожидание завершения конкретного target; не произвольное условие. Не рассчитывайте, что оно освободит мониторы, необходимые target. |

Для wait возможен переход от RUNNABLE к WAITING/TIMED_WAITING и после удаления из wait set к конкуренции за монитор (BLOCKED, если он занят), затем к RUNNABLE. Нет отдельного enum RUNNING, не требуется наблюдать все эти состояния, они не определяют OS scheduler trace или точную принадлежность wait set. Подробности [CON-THREAD](threads.md).

### I06. Перегрузки и ошибки

| Вызов | Контракт времени |
|---|---|
| wait() | Эквивалент wait(0L). |
| wait(long millis) | millis >= 0; ноль без временного критерия. |
| wait(long millis, int nanos) | millis >= 0, nanos в 0..999999; оба нуля без временного критерия, иначе timed wait. |

Нулевые аргументы не означают «не ждать». Время — критерий удаления из wait set, не гарантия точного времени возврата. По JLS §17.2.1 удаление *по тайм-ауту* происходит не ранее указанной длительности от начала wait action; notify, interrupt и spurious removal могут произойти раньше. После удаления reacquisition может занять дополнительное время. Timed return не подтверждает ни истинность predicate, ни причину выхода.

JLS §17.2.1 описывает ветви wait action для n — количества некомпенсированных захватов m текущим потоком: при n=0 ошибка владения, затем проверка параметров времени, затем pending interrupt, иначе фактическое ожидание. Для изолированных условий API Object устанавливает следующие исключения:

| Предпосылки | Результат |
|---|---|
| Не владеет m, валидные аргументы и нет pending interrupt | IllegalMonitorStateException. |
| Владеет m, отрицательный millis или nanos вне диапазона, flag clear | IllegalArgumentException. |
| Владеет m, валидные аргументы, уже установлен interrupt status | InterruptedException; статус очищается, actual wait не начинается. |

У notify/notifyAll также IllegalMonitorStateException без владения. Не проверять сразу несколько нарушенных предусловий в одном portable test. Порядок ветвей модели wait action не следует автоматически переносить на все проверки Java-обёртки. В **конкретном** OpenJDK jdk-21+35, [Object.java L474–488](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/lang/Object.java#L474-L488), wait(long,int) сначала проверяет millis, затем nanos, затем при положительном nanos увеличивает millis на 1, если millis не Long.MAX_VALUE, и вызывает wait(long). Последний [L338–378](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/lang/Object.java#L338-L378) делегирует native wait0. Поэтому сочетание unowned + invalid nanos в этой обёртке может дать IAE до проверки владения. Не утверждаем portable precedence для смешанных ошибок, обязательное округление для всех реализаций или точный порядок native checks (они здесь не исследованы).

### Полный release/reacquire при wait

Пусть worker владеет m дважды и ещё одним монитором aux. При валидном вызове m.wait(...) без заранее установленного interrupt выполняется следующая последовательность (§17.2.1):

```text
worker: owns aux, owns m (depth n=2)
  → добавление в wait set m
  → n unlock(m), depth m=0, aux остаётся у worker
  → ожидание удаления из wait set
  → n lock(m), depth m=n
  → normal return или InterruptedException при removal из-за interrupt
```

Стрелки обозначают порядок стадий одного wait action; длительность стадий не фиксируется. Удаление возможно при выборе notify, notifyAll, interruption, истечении времени (для timed wait) или spurious removal. До удаления дальнейшие инструкции worker не исполняются. После удаления он должен снова захватить m; возврат и исключение, связанное с interruption в ожидании, происходят **после восстановления всех n захватов**. Чужой монитор aux не освобождается. Это принципиально отличается от одного unlock и от sleep.

Пример наблюдений при вложенных synchronized: если после normal wait или catch IE внутри второго уровня holdsLock(m)=true, затем после выхода из внутреннего уровня снова true, а после выхода из внешнего false, это согласуется с полным восстановлением. При известных двух исходных захватах и отсутствии других захватов проверка после внутреннего выхода отличает восстановление одного захвата от двух; holdsLock внутри сам по себе не сообщает численное n. Аналогично holdsLock(aux) внутри и после выходов из m показывает оставшееся владение aux; controller и другие участники, от которых зависит worker, не должны пытаться захватить aux до завершения ожидающего worker, иначе возникнет цикл ожиданий. Формальная гарантия n действий — из JLS, не из одного теста.

## 4. Уведомления и прерывания

### I08. Notify — не накопительный сигнал

Владелец m вызывает notify: если есть waiters, выбирается произвольный участник текущего wait set и удаляется из него. NotifyAll удаляет всех текущих участников. Ни один вызов сам не освобождает m: выбранный worker может вернуться к защищённому телу только после повторного захвата, когда notifier полностью отпустил монитор. Новый contender может получить монитор раньше выбранного waiter (barging); FIFO, приоритет выбранного или fairness не гарантированы.

```text
notifier N: lock m → state change → notifyAll → unlock m
waiter W:  wait set → removed → конкуренция за m → lock m → check predicate
entrant E:                         конкуренция за m
```

Временное расположение строк условно; стрелки — стадии, выбор E/W после release не фиксирован. Уведомление при пустом wait set не сохраняет разрешение. Если A проверил состояние без общего guard, B успел изменить состояние и уведомить до того, как A начал wait, A может пропустить сигнал. При проверке под одним m и сохранённом состоянии A увидит true и не будет ждать. Напротив, spurious wakeup — разрешённое удаление без явного уведомления/interrupt/timeout. В обоих случаях ориентируемся на predicate, а не на счётчик сигналов. Не требуется получать спонтанное пробуждение в эксперименте.

### I07. InterruptedException, preinterrupt и гонка с notify

Если при валидном owned wait статус уже установлен, ветвь §17.2.1 очищает его и бросает InterruptedException **без входа в wait set и без освобождения m**. Если interrupt удаляет поток из wait set во время ожидания, поток сначала повторно захватывает m на прежнюю глубину, затем получает IE с очищенным статусом. Предполагаем отсутствие нового interrupt после очистки. Вызвавший interrupt controller не владеет чужим монитором автоматически, не может потребовать немедленного исключения: если сам удерживает m, worker сначала ждёт reacquire.

При соревновании notification и interruption спецификация (§17.2.1, §17.2.4) допускает два исхода для данного waiter:

| Порядок событий, определённый для waiter | Возврат из wait |
|---|---|
| interrupt считается первым | После n lock actions IE, статус очищен. Другой waiter из текущего wait set, если он имеется в момент уведомления, получает уведомление. |
| notification считается первой | Normal return с pending interrupt (при отсутствии иных действий, очищающих статус). |

Отдельный порядок событий для одного waiter не обязан совпадать с порядком другого. Нельзя одновременно погасить interrupt status в wait и нормально вернуться в этом соревновании. Не требовать конкретного победителя. Normal return с pending interrupt не означает, что приложение обязано продолжать бизнес-операцию: нужна политика отмены (например проверка флага на границе операции).

Точное правило non-loss §17.2.4: пусть s — множество потоков, находящихся в wait set m, когда другой поток вызывает notify на m. Тогда либо хотя бы один поток из s нормально возвращается из wait, либо **все** потоки из s выходят из wait с IE. Если выбранный waiter вместо нормального возврата бросает IE, уведомление получает другой waiter, если он доступен. Например, если s={A,B} и выбранный A возвращается с IE, при наличии B в wait set уведомление должно перейти B; возможна и ветвь, где оба выходят с IE. Это не гарантия времени планирования, не сохранение уведомления на будущее и не гарантия истинности predicate. Речь только о потере уведомления из-за interrupts при данном наборе waiters, а не об отсутствии всех lost signals.

IE — checked exception. Если API метода допускает, передайте её вызывающему; если граница Runnable не позволяет, восстановите статус Thread.currentThread().interrupt() и завершите работу либо явно обработайте отмену по контракту. Не проглатывать IE и бесконечно продолжать ожидание. В тесте intended cancellation можно вернуть явный результат cancellation после проверки очистки статуса; это отдельный согласованный контракт, не успешный бизнес-результат. Подробнее [CON-THREAD](threads.md).

## 5. Guarded suspension — правильное ожидание условия

### I09. Один монитор, один предикат, действие под защитой

Предположим, controller создаёт одноразовое сообщение. Writer сохраняет payload и меняет ready под guard, reader ожидает ready. Состояние ready монотонно до true, иных writers/reset нет. Минимальный класс ниже задаёт **нетаймированное** ожидание по контракту API; это самостоятельный пример протокола, не инструкция запускать без publisher. Для ограниченного ожидания см. следующий раздел.

```java
class GuardedMessage {
    private final Object guard = new Object();
    private boolean ready;
    private int payload;

    void publish() {
        synchronized (guard) {
            payload = 67;
            ready = true;
            guard.notifyAll();
        }
    }

    int await() throws InterruptedException {
        synchronized (guard) {
            while (!ready) {
                guard.wait();
            }
            return payload;
        }
    }
}
```

Если ready уже true при входе, wait не вызывается. Иначе reader проверяет predicate, затем делает wait на том же guard, отдавая его writer. Writer меняет состояние, уведомляет и освобождает guard. Reader захватывает guard обратно, перепроверяет условие и использует payload, пока ещё владеет монитором. HB: запись payload PO unlock writer SW reacquire reader PO чтение payload. Не notify сам по себе публикует данные. Порядок «сначала mutation, потом signal» под одним guard проще проверить и безопаснее поддерживать; notify до mutation внутри того же непрерывного захвата может также работать, если mutation гарантированно выполнена до unlock. Нельзя обещать это, если writer покидает guard, меняет состояние снаружи или исключение пропускает mutation.

Почему while, а не if? Предикат может быть false после возвращения по любой из разрешённых причин, включая чужое уведомление и spurious removal. Кроме того, другому consumer может достаться ресурс:

| Шаг (одна очередь, два consumer, один item) | Состояние |
|---|---|
| C1 и C2 проверяют empty и ждут | Оба в wait set. |
| P кладёт единственный элемент, notifyAll, unlock | Оба могут конкурировать за monitor. |
| C1 получает monitor первым, удаляет item | Очередь пуста, C1 освобождает monitor. |
| C2 восстанавливает захват после wait | Если использовал if, попытается удалить отсутствующий item; while снова увидит empty и будет ждать. |

Действие над ресурсом должно выполняться под тем же guard после проверки. Ошибку if можно объяснить этим законным расписанием, не пытаясь заставить JVM спонтанно пробудить поток.

### I10. Разные условия в одном wait set: когда notify опасен

В bounded FIFO queue вместимостью 1 producers ждут notFull, consumers ждут notEmpty. [BoundedBlockingQueue](../../labs/concurrency/src/main/java/labs/concurrency/BoundedBlockingQueue.java) уже реализует оба while и notifyAll под монитором this; ниже аналитический вариант с ошибочной заменой notifyAll на notify. Нет других активных участников и spurious wake не предполагается. W — wait set после шага; потоки, удалённые notify, могут ещё не захватить monitor.

| Шаг | Очередь | W | Кто ещё может выполнить действие |
|---|---|---|---|
| Начало: queue full, P1/P2 проверили full и ждут | 1 | P1,P2 | C1,C2 |
| C1 берёт item, notify выбирает P1, C1 выходит | 0 | P2 | P1 удалён, C2 ещё не вошёл |
| C2 входит раньше P1, видит empty и ждёт | 0 | P2,C2 | P1 конкурирует за monitor |
| P1 захватывает monitor, кладёт item, notify выбирает P2, P1 выходит | 1 | C2 | P2 удалён |
| P2 восстанавливает monitor, full, снова wait | 1 | C2,P2 | Нет работающих участников |

C2 мог бы забрать item, но не получил уведомление; P2 получил сигнал, но его predicate false. Прогресс может прекратиться, хотя условие одного waiter выполнено. С notifyAll на шаге P1 оба класса waiters получают возможность перепроверить свои условия; это устраняет данный сценарий wrong-waiter selection, но не гарантирует, что scheduler даст каждому CPU, и не гарантирует успех каждого waiter. Notify может подходить, если все ожидают одну и ту же условную возможность и одна enabling transition требует разбудить ровно одного, а протокол liveness действительно это обосновывает. Не считать notify всегда ошибочным или notifyAll автоматически решающим любую проблему. Раздельные множества ожидающих через Condition — в [CON-LOCK](locks.md). Не запускать намеренно зависающую версию.

### Timed guarded wait: один бюджет, проверка под guard

Пусть API обещает condition-first: если при захвате guard predicate true, результат считается успешным даже при исчерпанном бюджете. Если false — ждём только до оставшегося времени. Это не строгая гарантия wall-clock deadline, потому что вход в synchronized и повторный захват могут задержаться. System.nanoTime предназначен для измерения прошедшего времени через разность, а не для даты или обещания точности. Пример принимает конечный неотрицательный budgetNanos, ограниченный одним часом для наглядной безопасной арифметики.

```java
import java.util.OptionalInt;

class TimedMessage {
    private static final long MAX_BUDGET = 3_600_000_000_000L;
    private final Object guard = new Object();
    private boolean ready;
    private int payload;

    void publish() {
        synchronized (guard) {
            payload = 67;
            ready = true;
            guard.notifyAll();
        }
    }

    OptionalInt await(long budgetNanos) throws InterruptedException {
        if (budgetNanos < 0 || budgetNanos > MAX_BUDGET) {
            throw new IllegalArgumentException("budget");
        }
        long start = System.nanoTime();
        synchronized (guard) {
            while (!ready) {
                long remaining = budgetNanos - (System.nanoTime() - start);
                if (remaining <= 0) {
                    return OptionalInt.empty();
                }
                long millis = remaining / 1_000_000L;
                int nanos = (int) (remaining % 1_000_000L);
                guard.wait(millis, nanos);
            }
            return OptionalInt.of(payload);
        }
    }
}
```

Вычисление start перед synchronized включает время начального получения монитора в бюджет (но не ограничивает acquisition). Пока прошедший интервал укладывается в диапазон signed long (порядка 292 лет), разность корректна и при переполнении самого счётчика nanoTime. После каждого normal return, если predicate всё ещё false, пересчитываем остаток от того же start, не начинаем весь timeout заново. Положительные остатки 1 ns → (0,1), 999999 ns → (0,999999), 1000000 ns → (1,0) никогда не превращаются в wait(0,0). При <=0 возвращаем timeout без вызова wait. Слишком малая длительность может истечь до первого wait; это тоже правильный timeout по условию. Если ready уже true, даже при нулевом бюджете возвращается 67, wait не вызывается. При pending interrupt этот fast path не очищает флаг и не бросает IE от wait, поскольку wait отсутствует: это явно выбранная политика, не универсальная отмена при любом interrupt. При IE во время реально вызванного wait метод пробрасывает её. Для строгого deadline или cancellation-first нужен иной порядок проверок и иной контракт, при этом intrinsic entry всё равно не становится timed/interruptible. Не утверждать точное время возврата или число итераций.

## 6. Liveness и границы доказательства

### I11. Reentrant не означает deadlock-free

Пусть T1 владеет mA и пытается захватить mB; T2 владеет mB и пытается захватить mA. Каждый ждёт освобождения второго, но освобождение произойдёт лишь после получения второго.

```text
T1 --holds--> mA --needed by--> T2
T2 --holds--> mB --needed by--> T1
```

Стрелки holds и needed by обозначают владение и зависимость соответственно. Это цикл ожидания на разных мониторах, reentrancy одного монитора его не устраняет. Один способ исключить такой цикл — единый глобальный строгий порядок захвата всех используемых ресурсов (включая однозначное разрешение равных ключей сортировки). Все участники берут их в одном порядке, при совпадении самих объектов захватывают один guard. Это не доказательство отсутствия всех liveness-проблем: callbacks, wait на одном monitor при удержании другого, join и I/O могут добавить новые зависимости.

Например, controller внутри synchronized(m) при отдельном прикладном m != worker вызывает join(worker), а worker для завершения должен войти в synchronized(m). Controller не освобождает m, worker не может завершиться — цикл. Не пытайтесь исправить его sleep или прерыванием monitor entry. Аналогично wait(m) не освобождает aux, поэтому другой участник, нужный для изменения predicate, не должен сначала ожидать aux. Не выполнять такие зависающие примеры. Lock granularity и open calls описаны выше (I03); нарушения прогресса и явные блокировки разобраны в [CON-FAILURES](failures.md) и [CON-LOCK](locks.md). Safety (сохранение инварианта) и liveness (возможность прогресса) различны. В platform join(long) закреплённого OpenJDK jdk-21+35 ожидание освобождает monitor receiver worker через wait, но не m; см. [THREAD, join](threads.md). Это уточнение реализации, не общий внутренний контракт virtual join.

### I12. Что реально доказывает контролируемый тест

[Исполняемый пример по принятому G1](../../examples/concurrency/monitors/README.md) объединяет R01–04 и отдельную отрицательную компиляцию N01. Критерии ниже описывают проверяемые контракты; фактические результаты и ограничения приведены в README практики.

| Сценарий | Проверяемая идея |
|---|---|
| R01 | Identity, instance/static/explicit, reentrancy, expression evaluation, null/abrupt exit, unowned and invalid args, preinterrupt. |
| R02 | False notification → повторная проверка false → публикация 67 → normal return с восстановленным nested владением m и сохранённым aux. |
| R03 | При false predicate controller прерывает waiter после свидетельства release; IE/clear, nested владение восстановлено, явный cancellation result. |
| R04 | Condition-first, already true/zero/positive budget, положительная nanos conversion; не точный тайминг. |
| N01 | Отдельная компиляция primitive synchronized expression отвергается по причине типа. |

R02: worker внутри synchronized(aux) и двух synchronized(m) проверяет ready=false, сигнализирует checkpoint через latch, затем выполняет bounded wait(m). Controller ждёт latch **вне m**, затем захватывает именно m. При известных исходных захватах, запрете нормального завершения до true и успешном результате без timeout/failure это свидетельствует о хотя бы одном actual release m. Checkpoint один этого не доказывает. Состояние wait set в конкретный момент не установлено: spurious removal мог уже запустить reacquisition. Controller под m проверяет false, меняет generation=1, вызывает notifyAll без установки ready, освобождает m. Worker после как минимум одного вызова wait в цикле под m наблюдает generation=1 и false, сообщает второй checkpoint, продолжает ждать. Controller вне m получает второй сигнал, затем захватывает m, проверяет false и факт повторной проверки, публикует payload=67 и ready=true, notifyAll, unlock. Worker читает payload под m, проверяет владение m/aux после normal return, после внутреннего выхода ещё владеет m, после внешнего — нет, aux сохраняется до своего выхода. Controller никогда не захватывает aux, когда worker зависит от m. Не утверждать, что именно notify был единственной причиной пробуждения, или что число итераций фиксировано.

R03: fresh m, два захвата, постоянно false, checkpoint и захват m controller как выше. Controller вызывает interrupt, удерживая m, не уведомляет и не меняет predicate, затем освобождает m, не ждёт worker под m. При валидном ещё не исчерпанном бюджете и отсутствии второго interrupt или unexpected failure ожидаем IE: либо из actual wait, либо из следующего preinterrupted wait после spurious return/reacquire. Catch внутри внутренней секции проверяет cleared flag и holdsLock(m); после выхода из внутренней всё ещё held, после внешней false. Это outcome протокола, не утверждение о членстве wait set в момент запроса, точной причине IE или немедленном выходе. Не считать timeout ожидаемой отменой.

Во всех сценариях latch даёт свой memory-consistency edge для checkpoint, но не освобождает m; m unlock→subsequent lock даёт собственные HB-рёбра. Results/failures отдельными slots, controller читает после confirmed termination. Успех требует корректных assertions и отсутствия unexpected worker errors; timeout/failure не бизнес-успех. Work и cleanup — общие monotonic budgets, bounded awaits/joins, при ошибке release gates и interrupt workers, bounded join с проверкой завершения; не захватывать потенциально зависший monitor ради cleanup. Сохранить первичную и suppressed cleanup ошибку, IE controller пробросить либо восстановить статус на границе. Никаких sleep-based handshakes, forced stop, успеха за счёт daemon exit. Monitor acquisition/reacquisition не ограничены этими бюджетами, поэтому внешний process watchdog — дополнительный предел выполнения с ошибкой, а не доказательство универсальной очистки. Не запускать deliberately stuck monitor/deadlock или форсировать wrong-waiter/spurious timing.

Текущие [BoundedBlockingQueueTest](../../labs/concurrency/src/test/java/labs/concurrency/BoundedBlockingQueueTest.java) используют зарегистрированные платформенные потоки, защёлки и ограниченный join в Scope. T01 проверяет FIFO, T02/T03 — сигналы намерения, разрешающее действие и фактическую передачу/результаты; сигнал intent не подтверждает вход в wait set или физическое ожидание. Scope ограничивает рабочий бюджет и очистку, учитывает фактическое завершение потоков и ошибки. Исторический вариант через timed Future.get и ExecutorService.close разобран в [CON-QUEUE](blocking-queues.md), а не описывает текущий тест. Эти тесты дополняют, но не заменяют R01–04 данной темы.

## 7. Что говорит JVM, а что остаётся реализацией

| Уровень | Контракт |
|---|---|
| JLS §8.4.3.6 и §14.19 | Instance/static/block identity, нормальный/аварийный выход, reentrancy, reference expression. |
| JVMS §2.11.10 и §4.6 | Синхронизированный метод помечен ACC_SYNCHRONIZED; invocation/return обеспечивает вход и выход, в том числе при исключении. |
| JVMS §6.5 | monitorenter/monitorexit поддерживают синхронизацию последовательности инструкций. Вход при свободном monitor устанавливает владельца, при reentrant увеличивает count, чужой владелец препятствует входу; exit снимает один захват, полный выход освобождает. Null/недопустимый exit имеют соответствующие runtime ошибки. |
| Компилятор | Для block должны быть обеспечены выходы при normal и abrupt completion; используются monitorenter/monitorexit и соответствующая обработка исключений. Не обещаем точный набор/позиции инструкций конкретного javac. |
| Реализация JVM | Представление объекта, физические очереди, layout, механизмы оптимизации не предписаны этими схемами. |

У Object.wait/notify нет отдельных инструкций JVM; это API операций над монитором/wait set. Конкретный wrapper Java21 из I06 — отдельно ограниченное implementation evidence, native internals не исследованы. Не отождествлять модель owner/depth/wait set с Mark Word, biased/light/heavy locks или конкретными очередями HotSpot; не делать performance ranking. Явные Lock/Condition, timed/interruptible lock acquisition и fairness, volatile/atomics/RWLock, очереди и виртуальные потоки — отдельные темы [CON-LOCK](locks.md), [CON-VOLATILE](volatile.md), [CON-ATOM](atomics.md), [CON-RWLOCK](read-write-locks.md), [CON-QUEUE](blocking-queues.md), [CON-VIRTUAL](virtual-threads.md). Никаких переносов поведения других версий JDK о pinning. Монитор JVM также не заменяет распределённый lock/транзакцию.

## Самопроверка

- Чем отличаются два equal объекта от двух alias? Что захватывает inherited static synchronized метод?
- Почему переопределение synchronized метода может быть несинхронизированным? Что показывает holdsLock, а чего не показывает?
- Что произойдёт с глубиной m и aux, когда worker с двумя захватами m вызывает wait? Когда возможен IE?
- Какие два исхода допускает notify/interrupt race? Что именно гарантирует правило non-loss и чего не гарантирует?
- Почему while, а не if? Постройте wrong-waiter trace на очереди вместимости 1.
- Как пересчитать remaining и не получить wait(0,0)? Почему это не ограничивает monitor entry?
- Что доказывает latch checkpoint, а что — последующее приобретение того же монитора при успешном завершении протокола?

## Источники и пределы

Нормативные: [JLS 21 §17.1–17.4.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html), [§14.19](https://docs.oracle.com/javase/specs/jls/se21/html/jls-14.html#jls-14.19), [§8.4.3.6 и §8.4.8](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.3.6), [Object Java21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Object.html), [Thread](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Thread.html), [Thread.State](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Thread.State.html), [System.nanoTime](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/System.html#nanoTime()), [CountDownLatch](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/CountDownLatch.html), [JVMS §2.11.10](https://docs.oracle.com/javase/specs/jvms/se21/html/jvms-2.html#jvms-2.11.10), [§4.6](https://docs.oracle.com/javase/specs/jvms/se21/html/jvms-4.html#jvms-4.6), [§6.5](https://docs.oracle.com/javase/specs/jvms/se21/html/jvms-6.html#jvms-6.5.monitorenter), [§5.3](https://docs.oracle.com/javase/specs/jvms/se21/html/jvms-5.html#jvms-5.3), [JLS §3.10.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-3.html#jls-3.10.5), [§5.1.7](https://docs.oracle.com/javase/specs/jls/se21/html/jls-5.html#jls-5.1.7), [Integer](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Integer.html). Вводные Object methods — [CORE-OBJECT](../01-java-core/object.md).

Объясняющие источники и вопросы интервью (Oracle Guarded Blocks для JDK8, Baeldung Q13–16, Chernyshov 04–07/19, Teamlead) перечислены в [G1](../../docs/plans/CON-MONITOR.md). Они не заменяют JLS/API/JVMS, не валидируют частоту вопросов. Не копировать swallowed IE, два guard для одного инварианта и неподтверждённые характеристики физических блокировок. Pinned I-O ограничен двумя Java wrappers, не native implementation. Пять Java-классов выше — самостоятельные фрагменты для компиляции; нетаймированный GuardedMessage имеет контракт наличия publisher. Аналитические I01–12 и E01–06 не являются новым runner. R01–04/N01 выполняются и документируются отдельно после интеграции.
