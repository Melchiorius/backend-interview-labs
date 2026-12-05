# Нарушения прогресса: deadlock, starvation, livelock, lock convoy

Java SE 21. Правильно синхронизированная программа всё равно может не выполнять полезную работу. Например, два потока без гонок изменяют защищённые данные, но каждый ждёт освобождения блокировки, принадлежащей другому. Чтобы разобраться в ситуации, нужно установить не только состояние потока, но и какое условие необходимо для его дальнейшего продвижения, кто может его выполнить и какие ресурсы уже заняты.

Предпосылки: [THREAD](threads.md), [JMM](java-memory-model.md), [MONITOR](monitors.md), [LOCK](locks.md), [RWLOCK](read-write-locks.md), [SEM](semaphore.md), [QUEUE](blocking-queues.md), [EXEC](executors.md), [FUTURE](futures.md), [FORKJOIN](fork-join.md), [TLOCAL](thread-local.md), [VIRTUAL](virtual-threads.md). Здесь связываем эти механизмы в модель зависимостей, не повторяем полные контракты примитивов. Примеры синтетические.

## 1. Что перестало работать

### I01. Safety и liveness

Safety: ничего недопустимого не происходит (например, баланс не меняется без разрешённой операции). Liveness: нужное действие в итоге происходит при сформулированных предположениях о планировании, доступности ресурсов и других участниках. Эти свойства независимы. Happens-before помогает рассуждать о видимости и порядке действий, но не гарантирует, что поток когда-нибудь сможет выполнить следующее действие.

| Проблема | Механизм | Что выяснить |
|---|---|---|
| Deadlock | Группа участников не может продолжить из-за замкнутой зависимости. | Кто чем владеет и чего ждёт; есть ли независимое разрешающее действие. |
| Starvation | Участник неопределённо долго не получает ресурс или возможность продвижения, хотя другие могут продвигаться. | Политику допуска, планирование, повторяемость отказов и прогресс конкретного участника. |
| Livelock | Участники меняют состояния или реагируют друг на друга, но полезный результат не достигается. | Фактические попытки, конфликты и отсутствие commit. |
| Lock convoy | Претенденты сериализуются за задержанным владельцем или цепочкой передач ресурса. | Время удержания и ожидания, зависимости от владельца. |
| Обычная задержка, перегрузка | Работа ждёт медленный, но способный продвинуться ресурс; поступление задач может превышать скорость обслуживания. | Внешний ресурс, очередь, реальные результаты. |
| Data race / ошибка видимости | Конфликтующий доступ или неверное наблюдение данных без нужной синхронизации. | Порядок доступов и HB; сам по себе дефект не равен deadlock. |

Deadlock может затронуть только часть потоков, а остальное приложение продолжит работу. Тайм-аут, высокая/низкая CPU load, отсутствие логов, один стек или Thread.State сами по себе не доказывают диагноз. Из конечного наблюдения нельзя вывести произвольное бесконечное поведение. Для замкнутого цикла исключительных ресурсов доказательство возможно при известной модели зависимостей, а не из длительности ожидания.

### I02. Starvation и livelock: конечный след против «никогда»

Пусть A неоднократно захватывает ресурс, а B трижды не получает его. История согласуется с риском starvation, но четвёртая попытка B может быть успешной. Для утверждения о бесконечном голодании нужны предположения о допустимых расписаниях и доказательство возможности или неизбежности бесконечного отказа в выбранной модели. Нельзя считать любое долгое ожидание starvation.

Другой пример: A и B берут разные первые блокировки, пытаются взять вторую, оба получают false, освобождают первые и повторяют. Они выполняют действия, но ни одна операция не совершает commit. Три таких раунда дают шесть фактических отказов и ноль полезных результатов; если исчерпан лимит, это конечное исчерпание retries, а не бесконечный livelock. В R04 конфликтующие раунды намеренно организованы, поэтому не утверждаем, что такое расписание возникло бы само собой. Исправленная фаза даёт двум операциям завершиться по выбранной асимметричной политике.

### I03. Convoy и длительное удержание

Владелец X долго ждёт I/O внутри критической секции. Другие задачи, которым нужен X, образуют очередь. После освобождения X они могут продвинуться, то есть замкнутый цикл не обязателен. Задержка владельца или сериализация передач lock ухудшает потенциальный прогресс претендентов.

Можно сократить критическую секцию, вынести независимые вычисления и внешнее ожидание, разделить действительно независимые домены на разные ресурсы. Однако разбиение одного инварианта на две несогласованные блокировки может нарушить safety. Справедливость допуска тоже имеет цену и зависит от нагрузки; не обещаем конкретного выигрыша в throughput или latency. Это объяснение, не benchmark.

## 2. Модель ресурсов и замкнутых зависимостей

### I04. Условия Coffman

В классической модели повторно используемых ресурсов выделяют четыре необходимых условия deadlock:

- mutual exclusion: экземпляр ресурса не может одновременно принадлежать нескольким несовместимым пользователям;
- hold-and-wait: участник удерживает один ресурс, пока ждёт другой;
- no preemption: занятый ресурс нельзя произвольно отобрать с сохранением корректности работы;
- circular wait: существует цикл участников, каждый ждёт ресурс, занятый следующим.

Если во всей рассматриваемой системе исключить одно из условий, соответствующий класс resource deadlock невозможен. Но наличие возможностей захватывать два lock и ждать ещё не означает, что цикл действительно возник. Надо установить реальные владения и запросы, достаточность ресурсов и отсутствие другого разрешающего действия. Вытеснение потока планировщиком ОС не освобождает его Java lock. Thread.interrupt не является принудительным изъятием ресурса: владелец должен сам прекратить работу и корректно освободить приобретённое.

### I05. Resource-allocation graph и wait-for graph

В графе распределения ресурсов вершинами служат участники и ресурсы: стрелка T→R означает неудовлетворённый запрос, R→T — предоставленный экземпляр. Для одноэкземплярных исключительных ресурсов можно заменить пару стрелок T→R→U зависимостью T→U: T ждёт, пока U освободит ресурс.

```mermaid
flowchart LR
    A["Поток A"] -->|"ждёт"| Y["Lock Y"]
    Y -->|"принадлежит"| B["Поток B"]
    B -->|"ждёт"| X["Lock X"]
    X -->|"принадлежит"| A
```

Wait-for graph содержит A→B и B→A. В модели одного экземпляра каждого ресурса, при неизменном владении до удовлетворения запросов, без внешнего освобождения/отмены, такой замкнутый цикл достаточен для deadlock данной группы. Сценарий с interruptible locks допускает внешнее вмешательство и поэтому может быть безопасно разорван; факт текущего цикла от этого не становится просто предположением.

Для ресурсов с несколькими взаимозаменяемыми экземплярами цикл в RAG недостаточен. X имеет один экземпляр, Y — два. A владеет X и ждёт любой экземпляр Y; B владеет Y1 и ждёт X; C владеет Y2, но ничего не ждёт и может освободить Y2. В RAG есть цикл A→Y→B→X→A, однако C может дать A требуемый экземпляр, после чего A освобождает X. Не следует моделировать общий Semaphore как множество JVM-мониторов с обязательным владельцем permit: API Semaphore не устанавливает ownership release по потоку.

### I06. Reentrancy, monitor и собственные зависимости

ReentrantLock и intrinsic monitor позволяют одному владельцу повторно захватывать ту же блокировку, но не исключают цикл на разных ресурсах. Для нерекурсивных lock возможна зависимость от собственного освобождения. Поток, ожидающий самого себя через join без тайм-аута, не создаёт независимого завершителя. Попытка повысить read lock до write в ReentrantReadWriteLock без освобождения read lock не поддерживается; освободите read, приобретите write и заново проверьте условие. StampedLock не является reentrant. См. [RWLOCK](read-write-locks.md).

Вход в synchronized monitor не становится прерываемым от Thread.interrupt. Object.wait освобождает только тот monitor, на котором вызывается wait, сохраняя владение другими. Если A держит X, ждёт завершения B, а B для завершения нужен X, join внутри synchronized добавляет ребро зависимости. См. [MONITOR](monitors.md). Не исполняем учебный неразрываемый monitor cycle.

В R01 оба реальных platform thread удерживают разные ReentrantLock и пытаются захватить второй через lockInterruptibly. Контроллер подтверждает цикл поддерживаемым диагностическим API, затем может разорвать его реальным interrupt и проверить собственное освобождение lock каждым владельцем. Намерение взять второй lock ещё не есть доказательство ожидания.

## 3. Проектирование исправления

### I07. Единый строгий порядок ресурсов

Каждому ресурсу сопоставим неизменяемый уникальный rank. Все участники берут блокировки в порядке возрастания rank, независимо от логического направления операции. Тогда в любом цикле ожидания ранги последовательно строго возрастают: r1 < r2 < ... < rk < r1, что невозможно. Это доказательство исключает циклы именно тех зависимостей, для которых порядок соблюдается всеми участниками. Оно не исключает циклы с callback, ожиданием внешнего сервиса, слотом executor или нарушением порядка в другой части программы.

Две операции могут переводить деньги в противоположных направлениях, но должны брать lock одних и тех же Account в одинаковом порядке. Если объекты идентичны, в данной модели перевод самому себе — no-op. equals, hashCode и даже System.identityHashCode не гарантируют уникальный порядок разных объектов. Один вариант — уникальный immutable rank как инвариант домена, distinct equal rank отвергается до захвата. Альтернатива при порядке по неуникальному ключу — общая tie lock для конфликтующих пар, причём её место в общем порядке тоже должно быть согласовано для всех путей. Простая локальная случайная развязка не обеспечивает глобальный порядок.

### I08. Частичное владение и изменение состояния

Пример для двух счетов с общим положительным elapsed budget. Импорты: java.util.concurrent.TimeUnit, java.util.concurrent.locks.ReentrantLock. Тип Account и метод помещаются в класс владельца. Допущения: уникальные rank обеспечиваются для разных счетов, баланс неотрицателен при создании, все обращения к нему защищены тем же lock; чтение oracle после окончания участников. Возврат false означает истечение бюджета приобретения, а не диагноз deadlock.

```java
static final class Account {
    final int rank;
    final ReentrantLock lock = new ReentrantLock();
    long balance;

    Account(int rank, long balance) {
        if (balance < 0) {
            throw new IllegalArgumentException("negative balance");
        }
        this.rank = rank;
        this.balance = balance;
    }
}

static boolean transfer(Account from, Account to, long amount,
                        long start, long budgetNanos)
        throws InterruptedException {
    if (amount < 0) {
        throw new IllegalArgumentException("negative amount");
    }
    if (from == to) {
        return true;
    }
    if (from.rank == to.rank) {
        throw new IllegalArgumentException("duplicate rank");
    }
    Account first = from.rank < to.rank ? from : to;
    Account second = first == from ? to : from;
    long remaining = budgetNanos - (System.nanoTime() - start);
    if (remaining <= 0
            || !first.lock.tryLock(remaining, TimeUnit.NANOSECONDS)) {
        return false;
    }
    try {
        remaining = budgetNanos - (System.nanoTime() - start);
        if (remaining <= 0
                || !second.lock.tryLock(remaining, TimeUnit.NANOSECONDS)) {
            return false;
        }
        try {
            if (from.balance < amount) {
                throw new IllegalStateException("insufficient funds");
            }
            long nextFrom = from.balance - amount;
            long nextTo = Math.addExact(to.balance, amount);
            // Все проверки завершены; commit под обеими блокировками.
            from.balance = nextFrom;
            to.balance = nextTo;
            return true;
        } finally {
            second.lock.unlock();
        }
    } finally {
        first.lock.unlock();
    }
}
```

Если первый tryLock возвращает false или бросает IE, внешний finally не выполняется: ownership отсутствует. Если не приобретён второй lock, внешний finally освобождает первый, а внутренний finally не запускается. Не освобождаем чужой или неприобретённый lock. Возвращаемся после освобождения обоих в обратном порядке. Interruptible acquisition позволяет прервать ожидание, но не делает автоматически rollback выполненных действий. Полные проверки partial acquisition и actual interrupt есть в [LOCK](locks.md), включая [LockProbe](../../examples/concurrency/locks/src/LockProbe.java).

Если две операции переводят 3 из счёта с67 на счёт с7 и 2 в обратном направлении, нормальный итог после обоих commit — 66,8, сумма74; достаточно средств в любом из двух последовательных порядков. R02 проверяет реальные два противоположных transfer, commit каждого, later reacquire, same object no-op, equal rank rejection и отдельный действительный sentinel до commit при обеих приобретённых блокировках. Код выше иллюстрирует валидацию и точную сумму; инъекция sentinel принадлежит runner.

Валидация суммы и вычисление обоих новых значений до первой записи защищают от рассмотренных обычных ошибок до commit (например, недостатка средств или overflow). unlock не является откатом транзакции. При исключении после фактической мутации или внешнего эффекта нужны собственные атомарные операции, компенсация либо другая модель домена. Не обещаем hard deadline всего тела, лишь не возобновляем полный тайм-аут на каждом захвате.

### I09. Open calls и инвариант

Вызов неизвестной функции под lock может добавить незаметное ребро в граф: callback ждёт другой lock, сеть, завершение задачи или вход обратно через другой поток. Если инвариант позволяет, под lock формируем неизменяемый snapshot, освобождаем lock, выполняем внешнюю операцию, снова захватываем и проверяем, что snapshot всё ещё применим. Это не универсальный перенос любого кода наружу: при необходимости вводим версии/повторную проверку или другую согласованную транзакционную границу. Иначе исправление liveness может создать race или lost update.

### I10. Fairness и starvation

Fair ReentrantLock при contention предпочитает наиболее долго ожидающего претендента. Это политика данного lock, не гарантия справедливого планирования JVM/ОС, точного FIFO всех событий или верхней границы ожидания. Документация говорит об отсутствии starvation для справедливой политики получения lock, но отдельно предупреждает, что fairness lock не гарантирует fairness scheduling. Untimed tryLock может получить свободный fair lock, обходя ожидающих; timed tryLock(timeout, unit) учитывает fairness данного lock. Reentrant acquisition владельца — отдельный случай. См. [ReentrantLock SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/ReentrantLock.html).

Для борьбы с риском starvation выбирают политику допуска, измеряют ожидание конкретных участников, ограничивают попытки и вводят явный отказ/эскалацию; это не доказывает вечный прогресс. Для Semaphore справедливость относится к условиям его собственных методов (см. [SEM](semaphore.md)), а не к любому потребителю ресурса. Не заменяем все lock на fair ради абстрактной «справедливости»: цена и польза зависят от нагрузки.

### I11. Retries и конечная асимметрия

tryLock позволяет обнаружить неудачу попытки, но пара отдельных tryLock не является атомарным захватом обоих ресурсов. Если у A и B одинаковое правило «в случае false освободить первый и сразу повторить», они могут снова столкнуться. В R04 наблюдается намеренно заданная последовательность: каждый удерживает свой первый lock до подтверждения обоих false; каждый освобождает только свой; три раунда → шесть actual failures, exhaustion и ноль commits. Нельзя засчитать сгенерированный счётчик без реальных попыток или доказать естественный livelock по этому сценарию.

В исправленной конечной фазе оба участника проходят согласованное правило асимметрии (например, явный turn или строгий порядок), выполняют две реальные операции. В приложении backoff/jitter могут уменьшать вероятность повторного конфликта, но не гарантируют прогресс. Выбирают ограничение числа попыток и общий deadline, учитывают idempotency, interruption и последствия отказа. Не запускаем sleep/random benchmark для проверки fairness.

## 4. Зависимости без цикла Java lock

### I12. Занятый слот executor

Рассмотрим prestarted ThreadPoolExecutor с одним worker, ограниченной очередью и AbortPolicy. Parent занимает единственный слот. Он подаёт child в ту же очередь и вызывает child.get. Child может выполниться только после освобождения слота; parent ждёт child.

```mermaid
flowchart LR
    P["Parent"] -->|"ждёт результат"| C["Child: в очереди"]
    C -->|"нужен"| S["Единственный слот"]
    S -->|"занят"| P
```

Это зависимость ёмкости executor, не обязательно цикл мониторов/ownable synchronizers, поэтому MXBean detector не обязан её обнаруживать. Для вывода необходимы actual queued unfinished child, удерживаемый parent слот и отсутствие альтернативного разрешающего действия. CallerRuns при насыщении, rejection, отдельный executor, внешняя отмена или завершение могут изменить граф; из одного submit внутри задачи deadlock не следует.

R03 использует известный FutureTask child, зарегистрированный до подачи через execute (не предполагаем identity произвольной обёртки submit). Parent сообщает admission и держит слот. Контроллер подтверждает фактическую identity child в очереди и ноль входов child, после чего разрешает bounded get. Parent получает настоящий TimeoutException; child всё ещё pending и не отменён. Затем child явно отменяется до освобождения слота parent. После завершения executor и actual worker подтверждаем ноль исполнений тела child, даже если отменённая обёртка впоследствии извлечена из очереди. getQueue здесь только наблюдение, не обход admission путём ручной мутации.

TimeoutException завершает ожидание вызывающего, а не работу другого участника. Без отдельного решения child может позднее исполнить нежелательную операцию. Отмена handle тоже не доказывает выход начатого тела. В исправленной независимой конечной топологии child выполняется другим принадлежащим executor, отдаёт67, parent возвращает68. Это демонстрация исправления конкретного ребра, не гарантия, что любое увеличение pool size решит любую зависимость. См. [EXEC](executors.md), [FUTURE](futures.md).

### I13. Другие ресурсы и асинхронность

У producer, ожидающего put в заполненную bounded queue, может быть удерживаемый G, который нужен consumer для take. Пока G не освобождён, consumer не может освободить место. Участники также могут удерживать часть permits и ждать дополнительных. Объект зависимостей — место в очереди, допуск к ресурсу или результат операции, не обязательно lock-owner. Внешний connection pool, DB transaction или network dependency может выходить за область Java process. См. [QUEUE](blocking-queues.md), [SEM](semaphore.md).

Если зависимость допускает continuation, thenCompose может выразить последующий шаг без удержания worker на блокирующем get. Это не автоматическое устранение любого цикла: CF может использовать общий ограниченный executor, а callback может блокироваться. ForkJoinTask должен строить ациклический граф join-зависимостей; work stealing/ManagedBlocker не создают отсутствующего результата. Virtual threads снижают стоимость ожидания, но не отменяют логические циклы и capacity внешних ресурсов. Не считаем pinning единственной причиной остановки VT. См. [FUTURE](futures.md), [FORKJOIN](fork-join.md), [VIRTUAL](virtual-threads.md). Очистка контекста в том потоке, где он установлен, остаётся отдельной обязанностью ([TLOCAL](thread-local.md)).

## 5. Диагностика средствами Java SE 21

### I14. Что означает Thread.State

| State | Смысл в JVM |
|---|---|
| NEW | Thread создан, но ещё не запущен. |
| RUNNABLE | Выполняется в JVM или может ожидать ресурс ОС, например CPU. Не доказательство загрузки CPU. |
| BLOCKED | Ожидает monitor entry или повторный захват monitor после Object.wait. Не общий термин для всех ожидающих lock. |
| WAITING | Неограниченное по времени ожидание другого действия, например Object.wait без тайм-аута, join без тайм-аута или LockSupport.park. |
| TIMED_WAITING | Ожидание с заданным временем, например sleep, timed wait/join/park. |
| TERMINATED | Исполнение Thread закончилось. |

ReentrantLock может использовать park; такой waiter не обязан иметь state BLOCKED. State — моментальный снимок, не OS thread state, не индикатор точного владения и не синхронизация. Переходы между снимками возможны в любой момент. Для доказательства фактического завершения собственного actor используем соответствующий bounded join и контракт HB, а не ожидание конкретного имени состояния. Для анализа аварии несколько снимков и business counters дают дополнительный контекст, но не подтверждают бесконечность ожидания или отсутствие гонки.

### I15. ThreadMXBean: область применимости

В Java SE21 ManagementFactory.getThreadMXBean() предоставляет диагностический интерфейс платформенных потоков. Thread.threadId() уникален в течение жизни Thread; идентификатор может переиспользоваться после завершения. Сопоставляем известные живые actual Thread и их IDs, не имена.

| API | Семантика SE21 |
|---|---|
| getAllThreadIds, getThreadCount | Идентификаторы/число живых platform threads, не инвентаризация всех virtual threads. |
| getThreadInfo(id), getThreadInfo(ids,...) | Диагностические сведения; для неизвестного, умершего или виртуального Thread возвращается null (в массиве — null на соответствующей позиции). |
| findMonitorDeadlockedThreads() | Находит циклы platform threads, ожидающих захвата object monitors, включая повторный захват после wait. Не анализирует произвольные условия Object.wait или запросы внешних ресурсов. |
| findDeadlockedThreads() | Находит циклы platform threads, ожидающих object monitors или ownable synchronizers. Не все типы Lock/зависимостей обязаны иметь представимое ownership. |
| dumpAllThreads(lockedMonitors, lockedSynchronizers) | Снимки platform threads, при запрошенных и поддерживаемых опциях — информация о владении. |

Циклы, включающие virtual threads (в том числе смешанные), не входят в область этих двух detector методов SE21. При поддерживаемом успешном поиске null означает, что подходящий цикл не найден, не отсутствие всех deadlock в программе. isSynchronizerUsageSupported и isObjectMonitorUsageSupported позволяют проверить поддержку соответствующих деталей; запрос неподдерживаемой информации может бросить UnsupportedOperationException. Отказ доступа (SecurityException) и неподдерживаемая диагностика — не отрицательный результат detector. Проверяем условия конкретной среды, включая разрешения и версию.

Это методы troubleshooting, которые могут быть дорогими; у вызова detector нет параметра timeout. Не ставим его в горячий путь запроса как средство синхронизации. Источник: [ThreadMXBean SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.management/java/lang/management/ThreadMXBean.html).

### I16. Как подтвердить контролируемый разрываемый цикл

ThreadInfo содержит ID, state, stack trace, информацию об ожидаемом lock (getLockInfo, getLockName), ID владельца (getLockOwnerId, -1 если владельца нет/он не установлен) и сведения о принадлежащих monitors/synchronizers при соответствующем запросе. Стек может быть пустым/ограниченным; пустой массив владельческих сведений означает отсутствие предоставленных записей, не обязательно отсутствие всех удерживаемых ресурсов. LockInfo хранит class name и identity hash code; это диагностическое описание, не collision-free identity. Два разных объекта могут иметь одинаковый hash.

В R01 известны два зарегистрированных non-daemon platform Thread A/B, X/Y — два ReentrantLock. Оба сначала берут собственный первый lock с ограниченным временем, сообщают hold; затем подтверждают намерение взять второй. После разрешения обоих используют lockInterruptibly на втором, намеренно без timeout только в этом прерываемом цикле. В диагностической фазе нет бизнес-мутации. Намерение или state snapshot не засчитываются как обнаружение.

Нужное положительное наблюдение: findDeadlockedThreads содержит оба действительных ID, а getThreadInfo(ids,false,true) при запросе lockedSynchronizers показывает A, ожидающего владельца B, и B, ожидающего владельца A; описания ожидаемых synchronizer соответствуют owned lists партнёра. Известная topology и реальное владение X/Y в телах связывают описание с ресурсами; hash не используется как единственное доказательство. Один monitor-only scan при стабильной паре не включает ни A, ни B. Не требуем глобального отсутствия других циклов или точного массива ID во всей JVM.

Согласованное исключение только для R01: отдельный принадлежащий non-daemon diagnostic observer делает не более 80 вызовов findDeadlockedThreads в общем рабочем бюджете8s. Между неудачными снимками ждёт на отдельном stop latch не более min(100ms, remaining), без sleep и polling Thread.State. После positive candidate получает данные владельцев и monitor-only negative check, пока пара ещё удерживает lock. API сам не timed, поэтому observer не владеет ресурсами приложения, не блокирует controller cleanup. Если detector неподдерживаем, недоступен, наблюдение не подтверждено до deadline или observer не завершился — FAIL, не «пропущенный успешный» тест. Нет гарантии жёсткого времени JVM.

Контроллер ставит stop/abort до прерывания A; у A должен быть actual IE из второго захвата. B может успеть приобрести X после освобождения A, поэтому не требуем двух IE; B в любом случае не делает commit и освобождает только приобретённое. При сбое диагностики независимо прерываем actual owners и подтверждаем их bounded exit/join, пытаемся завершить и observer в том же cleanup budget3s. Независимая очистка не зависит от получения диагностического результата. После нормального диагностического сценария проверяем реальные освобождения на владельцах, actual joins обоих и наблюдателя и новый успешный захват X/Y. Не используем controller force-unlock. Неразрываемый monitor cycle не запускается. Иные отклонения от согласованного oracle требуют решения 00, а не замены detector фиктивным результатом.

## 6. Thread dump, JFR и пределы наблюдения

### I17. Как читать сведения о зависимостях

Синтетическое упрощённое представление дампа (не вывод jcmd, не production telemetry):

```text
platform actor A (id=101)
  waiting to acquire synchronizer Y, owner id=102
  owns X
platform actor B (id=102)
  waiting to acquire synchronizer X, owner id=101
  owns Y
```

Стрелки из ожиданий дают A→B→A. В реальном дампе ищем контекст стека, текущие ожидания, блокировки в owned list, owner ID и согласованность снимков с фактической архитектурой. Для monitor обычно важны сведения о monitor entry/ownership, для ownable synchronizer — park/lock и соответствующий список владения. Не называем произвольный park ожиданием mutex, и не делаем вывод из одного stack frame. Не считаем хеш или адрес ресурса постоянным уникальным ID между произвольными снимками.

Для JDK21 при разрешённом доступе к целевому процессу диагностику можно начать с описанных в руководстве команд. Здесь PID — placeholder, file — путь, доступный целевому процессу:

```text
jcmd <PID> help Thread.print
jcmd <PID> Thread.print -l -e
jcmd <PID> Thread.dump_to_file -format=text <file>
jcmd <PID> Thread.dump_to_file -format=json <file>
jstack -l <PID>
```

Thread.print с -l запрашивает информацию java.util.concurrent ownable locks, -e — расширенные сведения. jstack -l — альтернативный традиционный dump (руководство JDK21 отмечает experimental/unsupported). Для virtual threads JDK21 Thread.dump_to_file создаёт текстовый/JSON dump, включающий VT; в отличие от традиционного dump он не предоставляет такой же информации о lock addresses/ownership. Не гарантируем полноту enumeration virtual threads при любой конфигурации, возможность attach, поддержку всех команд другой версией или обнаружение всех циклов. Проверяем help, версию, разрешения процесса (jcmd обычно на том же хосте и под соответствующим пользователем) и минимизируем объём чувствительных данных. В учебной практике не запускаем CLI/JFR.

**JFR — данные о событиях, не универсальный detector.** Узкие сведения I-F для OpenJDK jdk-21+35, commit 890adb6410dab4606a4f26a942aed02fb2f55387:

| Event | Что различаем |
|---|---|
| jdk.JavaMonitorEnter | Блокировка при monitor entry; metadata содержит monitorClass и previousOwner. |
| jdk.JavaMonitorWait | Ожидание на Java monitor (Object.wait); metadata содержит notifier, timeout, timedOut. |
| jdk.ThreadPark | Park с описанием parked class/timeout; не обязательно lock contention. |
| jdk.VirtualThreadPinned | Pinned wait VT в JDK21; отдельная версия-зависимая диагностическая категория, см. [VIRTUAL](virtual-threads.md). |

[metadata.xml L92–113](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/hotspot/share/jfr/metadata/metadata.xml#L92-L113) различает Enter/Wait/Park; [objectMonitor.cpp L1413–1447](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/hotspot/share/runtime/objectMonitor.cpp#L1413-L1447) показывает формирование JavaMonitorWait и путь ObjectMonitor::wait. Это уточняет обобщённое описание monitor events в руководстве JFR: ожидание notify не тождественно contention при monitor entry. [default.jfc L60–96](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/jdk.jfr/share/conf/jfr/default.jfc#L60-L96) в этой версии включает перечисленные четыре события с default threshold20ms (locking-threshold control для Enter/Wait/Park). Это конкретный config, не универсальная настройка каждого recording или JDK.

Длительность события, частота и stack помогают локализовать затраты и предположить bottleneck. Отсутствие событий может объясняться порогом, выключенной записью, периодом сбора или тем, что ожидание ещё не завершилось. Тишина не доказывает отсутствие contention, pinning или deadlock. Не измеряем latency/CPU/throughput и не воспроизводим диагностику CLI/JFR в runner.

## 7. I18. От симптома к проверяемому исправлению

1. Определить отсутствующий бизнес-прогресс: какой результат ожидается, сколько задач завершилось, какие ошибки/тайм-ауты появились. Проверить, не ограничен ли доступ к внешнему ресурсу и не растёт ли очередь.
2. Установить actual participants и условия, нужные каждому для продвижения. Сопоставить время нескольких допустимых снимков, state, stack, lock/owner, admission/capacity и реальные счётчики результатов. Найти возможную группу зависимостей; отличить ожидание внешнего разрешающего действия от замкнутого цикла.
3. Выбрать исправление для этого графа: строгий порядок/изменение ownership, разрыв зависимости capacity, пересмотр длительности критической секции или ограничение retries. При необходимости остановить только собственную работу кооперативно. Не предписывать автоматический restart всей системы, force-release или безусловный retry.
4. Повторно проверить safety (баланс, число commit, уникальность эффекта, права владения) и liveness (фактические завершения, освобождения, выходы, возможность следующей операции). Исходный симптом может исчезнуть из-за замены worker или потерянной задачи, а не исправления. Недостаточно получить отсутствие detector IDs.

В ThreadMXBean поддержка contention monitoring и его включённость — разные вещи; getBlockedTime/getWaitedTime могут возвращать -1 при выключенном измерении, значения относятся к предусмотренным API периодам ожидания, не ко всем задержкам приложения. CPU time — отдельно поддерживаемая/настраиваемая возможность; RUNNABLE не означает высокий CPU time. Счётчики ожидания/входов не являются business commits. Диагностические показатели JVM, ОС, DB и внешнего сервиса отвечают на разные вопросы. Не выдаём пример за фактическую телеметрию, не собираем пользовательские данные и не заявляем частоту конкретных отказов.

Timeout/cancel/retry не откатывают внешний эффект. Если результат запроса неизвестен, повтор может продублировать перевод/запись/вызов внешнего сервиса; нужны согласованные idempotency keys, транзакционные или компенсирующие протоколы и проверка доменного состояния. Это граница темы, а не универсальная реализация recovery.

## Практика, владение и пределы проверки

Интегрирован [один самостоятельный пример с инструкцией запуска](../../examples/concurrency/failures/README.md). Ниже критерии R/H; результаты выполнения runner фиксируются на точный HEAD.

| Группа | Проверяемый контракт |
|---|---|
| R01 | Реальный разрываемый reciprocal cycle, positive supported detector + reciprocal owner IDs/owned lists, monitor-only excludes pair; actual IE и owner releases/joins, fresh acquisition после. |
| R02 | Два реальных противоположных transfer со строгим rank order, exact balances66,8/sum74/commit counts; same-object/equal-rank, sentinel до commit при обеих блокировках, no mutation и later reacquire. |
| R03 | Actual one-worker parent/queued known FutureTask, timeout при pending child, явная отмена до выхода parent, ноль child entries после termination; независимая corrected topology result68. |
| R04 | Три конечных конфликтующих раунда, шесть actual failures/0 commits и explicit exhaustion; отдельная исправленная конечная фаза, actual2 commits. |

Общий монотонный work budget8s и отдельный cleanup budget3s на независимый fixture. Timed get/latch/awaitTermination/Thread.join(Duration) расходуют положительный остаток; не join(0), не unbounded controller wait/close, не sleep/state polling. Единственное согласованное диагностическое исключение — R01 из I16. Реестр actual actors/handles создаётся до start/admission, отдельно записываем фактический вход, приобретение, отказ, commit/failure, release, выход и termination. Raw platform actors и observer non-daemon; все started actors должны реально окончиться, NEW не считается TERMINATED. Отдельное подтверждение worker termination и завершения всех started Thread, даже если executor сообщает termination (см. VIRTUAL).

Порядок аварийной очистки: abort до открытия разрешений на работу, прекратить admission, отменить известные unresolved handles, shutdownNow и сопоставление действительно возвращённых commands только при установленной identity; независимо interrupt принадлежащих живых actors и bounded actual join. Блокировки освобождают сами фактические владельцы в finally, только приобретённые. Контроллер не освобождает чужой lock/permit и не создаёт фиктивную очистку; для проверки реального IE non-business hold остаётся закрытым. Не допускаем commit из-за аварийного открытия business gate. Неподтверждённое завершение, диагностический отказ или неурегулированное состояние — FAIL. Watchdog ограничивает неисправный процесс, не означает PASS и не гарантирует hard real-time.

Сохранить primary и независимую actual body failure один раз, даже если cancelled handle скрывает её; согласовать доставленный EE/CE с известной задачей и original cause, не по одинаковому сообщению или произвольному совпадению цепочки причин. Не добавлять self-suppression. Pending interrupt контроллера проверять перед/после ожиданий, включая fast paths, и после последнего ожидания; cleanup фиксирует/временно очищает, делает ограниченные независимые попытки в общем остатке и восстанавливает флаг.

H01–06: pending до checkpoint/get, уже завершённый handle/actor при pending, actual IE при попытке взять Y (Y удерживается до подтверждения cancellation, A сам освобождает X), late flag после последнего join, visible failure и independent hidden failure cancelled handle с actual release, abort-before-release с live participant и известным queued/pending FutureTask без body entry. Без synthetic IE/commit/cleanup, all-schedules proof, daemon exit, неразрываемого monitor cycle, CLI/JFR/preview runtime, benchmark. N0, новых упражнений и изменений legacy нет.

Последняя тема CON-FAILURES не является итоговым аудитом Concurrency. F03/BARRIER N1 остаются отложенными до отдельного назначенного 00 аудита всего раздела после 19/19. Не рассматриваем distributed deadlock detection, Banker implementation, формальные lock-free progress proofs, OS/GC/JIT tuning или нативную диагностику.

## Источники и карта покрытия

Java SE21: [JLS §17](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html), [Thread.State](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Thread.State.html), [Lock](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/Lock.html), [ReentrantLock](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/ReentrantLock.html), [ThreadMXBean](https://docs.oracle.com/en/java/javase/21/docs/api/java.management/java/lang/management/ThreadMXBean.html), [ThreadInfo](https://docs.oracle.com/en/java/javase/21/docs/api/java.management/java/lang/management/ThreadInfo.html), [LockInfo](https://docs.oracle.com/en/java/javase/21/docs/api/java.management/java/lang/management/LockInfo.html), [ExecutorService](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ExecutorService.html), [Future](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Future.html).

JDK21: [jcmd](https://docs.oracle.com/en/java/javase/21/docs/specs/man/jcmd.html), [jstack](https://docs.oracle.com/en/java/javase/21/docs/specs/man/jstack.html), [Virtual Threads](https://docs.oracle.com/en/java/javase/21/core/virtual-threads.html), [JFR troubleshooting](https://docs.oracle.com/en/java/javase/21/troubleshoot/troubleshoot-performance-issues-using-jfr.html). I-F — только закреплённые исходники из I17. Теоретические предпосылки: [Illinois CS341 deadlock](https://github.com/cs341-illinois/coursebook/blob/master/deadlock/deadlock.tex), [Oracle starvation and livelock tutorial](https://docs.oracle.com/javase/tutorial/essential/concurrency/starvelive.html). Вопросы [Baeldung](https://www.baeldung.com/java-concurrency-interview-questions), [Chernyshov](https://viacheslavchernyshov.github.io/java-interview-questions-and-answers/questions/09-multithreading/17-what-is-deadlock/) и [alxkm](https://github.com/alxkm/java-concurrency-interview/blob/main/questions/13-deadlocks-and-diagnostics.md) не нормативны и не свидетельствуют о частоте. Не принимаем hashCode как уникальный rank, CPU% как диагноз, tryLock как атомарный захват пары, interrupt как preemption или detector как универсальный поиск. Полная матрица источников/ограничений — [CON-FAILURES G1](../../docs/plans/CON-FAILURES.md); B/C mutable, reuse/access limits сохраняются.

> [!note]- Карта соответствия FL01–52
> P0 — обязательное самостоятельное объяснение, P1 — существенная граница, P2 — специальные вопросы. Ссылка на практику не означает её выполнение.

>
> | ID | Приоритет | Место |
> |---|---|---|
> | FL01 | P0 | I01 |
> | FL02 | P0 | I01 |
> | FL03 | P0 | I02 |
> | FL04 | P0 | I02 |
> | FL05 | P0 | I03 |
> | FL06 | P0 | I01/I03 |
> | FL07 | P0 | I04 |
> | FL08 | P0 | I04 |
> | FL09 | P0 | I05 |
> | FL10 | P0 | I05 |
> | FL11 | P0 | I06 |
> | FL12 | P0 | I06/I16 |
> | FL13 | P0 | I06 |
> | FL14 | P0 | I07 |
> | FL15 | P0 | I07 |
> | FL16 | P0 | I08 |
> | FL17 | P0 | I08 |
> | FL18 | P0 | I08 |
> | FL19 | P0 | I08/I16 |
> | FL20 | P0 | I09 |
> | FL21 | P0 | I10 |
> | FL22 | P0 | I10 |
> | FL23 | P0 | I11 |
> | FL24 | P0 | I03/I09 |
> | FL25 | P0 | I06 |
> | FL26 | P0 | I12 |
> | FL27 | P0 | I12 |
> | FL28 | P0 | I12 |
> | FL29 | P0 | I13 |
> | FL30 | P0 | I13 |
> | FL31 | P0 | I14 |
> | FL32 | P0 | I14/I18 |
> | FL33 | P0 | I15 |
> | FL34 | P0 | I15 |
> | FL35 | P0 | I15 |
> | FL36 | P0 | I15 |
> | FL37 | P0 | I16 |
> | FL38 | P0 | I16 |
> | FL39 | P0 | I16 |
> | FL40 | P0 | I17 |
> | FL41 | P0 | I17 |
> | FL42 | P0 | I17 |
> | FL43 | P0 | I17 |
> | FL44 | P0 | I17 |
> | FL45 | P1 | I18 |
> | FL46 | P0 | I18 |
> | FL47 | P0 | Практика |
> | FL48 | P0 | Практика |
> | FL49 | P1 | I18 |
> | FL50 | P1 | I18 |
> | FL51 | P2 | Границы |
> | FL52 | P2 | Границы |
