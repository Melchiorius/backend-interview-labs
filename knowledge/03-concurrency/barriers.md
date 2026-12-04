# CON-BARRIER — CyclicBarrier, Phaser и циклическая координация

**Java SE 21, без preview · Middle, дополнительные нюансы Middle+.** [Принятый план BR-01–53](../../docs/plans/CON-BARRIER.md). Предпосылки: [LATCH](countdown-latch.md), [JMM](java-memory-model.md), [RACE](race-conditions.md), [THREAD](threads.md), [LOCK](locks.md), [SEM](semaphore.md).

Представим параллельную обработку матрицы по итерациям. Каждый worker вычисляет свою строку. Следующая итерация зависит от результата всей текущей итерации. Одноразовая защёлка пригодна для окончания одного этапа, но для повторяющихся встреч нужен повторяемый барьер. Если состав участников фиксирован, подходит CyclicBarrier. Если он меняется или нужно отдельно сообщить о прибытии и отдельно дождаться других, полезен Phaser.

Участники используют **один общий экземпляр** и согласованное определение события прибытия. Поколение CyclicBarrier — один цикл встречи. Фаза Phaser — интервал между переходами его номера. Ни одно из этих понятий само по себе не означает успешное вычисление, физическое одновременное исполнение или termination потока.

## 1. I01. CyclicBarrier: фиксированное число участников

`CyclicBarrier(int parties)` создаёт барьер на заданное положительное число прибытий; 0 и отрицательное число вызывают IllegalArgumentException. Вторая форма конструктора принимает Runnable action, в том числе null. N=1 допустимо: единственный вызов await является последним прибытием. API не предоставляет регистрацию конкретных задач; программа обеспечивает одно прибытие каждого обязанного участника за поколение. Участники могут меняться между согласованными поколениями, но требуемое число arrivals фиксировано.

```mermaid
flowchart TB
    A["Поколение g: parties = 2"]
    B["Первый await: index 1"]
    C["Второй await: index 0"]
    D["Последний участник выполняет action"]
    E["Открытие: поколение g+1, parties = 2"]
    F["Участники g могут успешно вернуться"]
    A --> B --> C --> D --> E --> F
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d
    classDef waiting fill:#fef3c7,stroke:#b45309,color:#78350f
    classDef release fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    class A initial
    class B waiting
    class C,D active
    class E,F release
```

Стрелки показывают один нормальный порядок логических событий, не точное расписание. Серый — начало поколения, жёлтый — ещё не все прибыли, зелёный — последний участник и action, синий — возможность продолжения. Для барьера из N участников индекс первого прибывшего N-1, последнего 0; в успешно завершённом поколении индексы различны. Индекс не порядковый номер потока, не порядок возврата из await. При штатном открытии автоматически начинается новое поколение, даже если некоторые участники прежнего ещё не вернулись из await; reset для очередной итерации не нужен.

Action выполняется **один раз последним прибывшим потоком**, до разрешения нормального продолжения остальных. Это не отдельный поток и не задача executor. Отличайте action от `if (barrier.await() == 0) merge();`: второй вариант выбирает одного исполнителя после открытия, но остальные уже могут начать следующую работу, не дожидаясь merge. Если результат merge нужен всем, выполняйте короткое объединение внутри action либо проектируйте отдельную следующую фазу.

## 2. Исключения и поколения CyclicBarrier

### I02. Нормальный и аварийные исходы

| Случай при корректных аргументах | Инициирующий вызов | Другие вызовы этого поколения |
|---|---|---|
| Все прибыли, action отсутствует или завершилась нормально | Индекс 0 последнего | Остальные индексы 1..N-1 |
| Entry interrupt в свежем неповреждённом поколении или interrupt, прерывающий активное ожидание | InterruptedException (IE), статус очищается по контракту | BrokenBarrierException (BBE), либо собственный IE при конкурентном прерывании |
| Истёк timeout ещё незавершённой встречи | TimeoutException (TE) | BBE |
| Action бросила исключение | То же исключение распространяется из await исполняющего action потока | BBE |
| Кто-то не прибыл, нет прерывания, timeout, reset и других отказов | Ожидание продолжается | Само отсутствие участника не ломает барьер |

`await()` объявляет IE и BBE; `await(timeout, unit)` дополнительно TE. Timed-форма не возвращает false. При timeout ≤ 0 она не ждёт других: если требуемых прибытий ещё нет, в изолированном нормальном случае TE и broken; если этот вызов является последним, возможен нормальный индекс 0 даже при timeout=0. Предварительный interrupt проверяется в неповреждённом поколении; пример со смешанным уже broken и interrupt — ниже. Не выводите порядок ошибок для невалидного TimeUnit. Timeout — ограничение ожидания, не жёсткий предел длительности action, приобретения внутреннего lock, выполнения или планирования.

После прерванного ожидания, истечения timeout или ошибки action поколение ломается. Уже ожидающие получают аварийный исход; последующие вызовы в broken state получают BBE до reset. BBE не содержит автоматически конкретный бизнес-результат всех участников. Если action успела изменить часть данных и бросила исключение, изменения не откатываются.

### I03. Reset, диагностика и interrupt races

`reset()` переводит барьер в начальное неповреждённое состояние с тем же parties. Ожидающие в прежнем поколении получают BBE. Это не продолжение незавершённой работы и не автоматическое согласование итераций. Представим, что A прервался, B ещё вычисляет, controller вызвал reset и начал новое поколение. Поздний B может прийти со старым результатом уже в новую встречу. Правильное восстановление требует согласования epoch и подтверждения прекращения старых вызовов (I11). Для практики reset выполняется только в quiescent fixture, без прежних активных callers.

`getParties()` возвращает фиксированное число требуемых прибытий. `isBroken()` сообщает текущее состояние, `getNumberWaiting()` — текущий снимок числа ожидающих. Это не атомарная проверка нескольких условий, не свидетельство, что определённый поток уже вошёл в await; значение может измениться сразу после чтения. Не строить на опросе этих методов доказательство membership, FIFO или точного момента прерывания.

**A-C против I-C.** API описывает активное ожидание, его аварийные исходы и breakage, но конкурентный interrupt рядом с trip/reset/timeout не следует сводить к универсальной последовательности. Для точного объяснения одной реализации используется [OpenJDK jdk-21+35 CyclicBarrier.java](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/util/concurrent/CyclicBarrier.java#L207-L265) (I-C, blob 87e498d9c247a19b71a3dd67e06db513d0154c0e).

| Ветка исходника I-C, не дополнительное обещание API | Последствие в этой реализации |
|---|---|
| Уже broken при входе | Сначала BBE, до проверки Thread.interrupted; установленный флаг может сохраниться. |
| Entry interrupt при неповреждённом поколении | Проверка очищает флаг, ломает поколение и выбрасывает IE. |
| Condition wait бросила IE, прежнее поколение всё ещё текущее и неповреждённое | Ломает поколение, передаёт IE. |
| Condition wait бросила IE, но поколение уже открылось или сломалось | Восстанавливает interrupt status; затем проверяет старое поколение. При нормальной смене возвращает индекс, при broken бросает BBE. |

Следовательно, нормальный возврат может сочетаться с pending interrupt. Нельзя обещать, что любой interrupt непременно победит открытие. Восстановленный статус не означает, что worker обязан продолжить бизнес-работу: решение следует контракту отмены. Новый interrupt также может прийти после очистки флага при IE. Эта таблица — анализ конкретного source pin, не эксперимент с гонкой и не утверждение о всех JVM.

## 3. Память CyclicBarrier

### I04. Два ребра через action

Пусть A и B записывают каждый своё обычное поле, после чего вызывают await на одном CB(2, action). Action читает оба поля и записывает sum. Нет конкурентных перезаписей этих слотов.

```text
A: slotA=67 --PO--> await --+
                            +-- HB по A-C --> action: sum=135
B: slotB=68 --PO--> await --+                      |
                                                   +-- HB --> post-await других участников
```

PO — порядок внутри потока. Контракт Java SE21 CyclicBarrier (A-C) связывает действия до await с barrier action, а action — с действиями после успешного соответствующего await в других потоках. Для исполнителя action его последующие действия упорядочены собственной PO. Поэтому оба участника после нормального возврата вправе прочитать результаты67/68 и sum135. Это **одно конкретное поколение**. Случайный поздний callback или наблюдение isBroken не заменяет успешный соответствующий переход.

Полный компонент одного вычисления двух итераций. Каждый из двух workers вызывает runParty один раз, с отдельным id=0 или 1; controller создаёт объект до запуска, предоставляет общий положительный монотонный рабочий бюджет, регистрирует запуски и при любом исключении abort всей партии и подтверждение termination (I14). Здесь нет запуска потоков и нет production harness.

```java
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class RoundMerge {
    private final int[][] slots = new int[2][2];
    private final int[] sums = new int[2];
    private int actionRound;

    private final CyclicBarrier barrier = new CyclicBarrier(2, () -> {
        int g = actionRound;
        sums[g] = slots[g][0] + slots[g][1];
        actionRound = g + 1;
    });

    void runParty(int id, long started, long budgetNanos)
            throws InterruptedException, BrokenBarrierException,
                   TimeoutException {
        if (id < 0 || id >= 2 || budgetNanos <= 0) {
            throw new IllegalArgumentException("party or budget");
        }
        for (int g = 0; g < 2; g++) {
            slots[g][id] = 67 + 2 * g + id;
            long left = budgetNanos - (System.nanoTime() - started);
            if (left <= 0) {
                throw new TimeoutException("work budget exhausted");
            }
            int index = barrier.await(left, TimeUnit.NANOSECONDS);
            if (index < 0 || index >= 2
                    || slots[g][0] != 67 + 2 * g
                    || slots[g][1] != 68 + 2 * g
                    || sums[g] != 135 + 4 * g) {
                throw new AssertionError("incorrect phase result");
            }
        }
    }
}
```

Action nonnull, отдельные неизменяемые после заполнения слоты каждого поколения, чтение непосредственно после успешного await. ActionRound используется только successive action, предыдущая action упорядочена относительно новой (последняя прибывающая сторона прошла собственный предыдущий await, либо сама исполняла action). Controller не читает эти поля до подтверждённого termination. Если один worker не пришёл, например истёк общий бюджет ещё до await, партнёр не обязан автоматически увидеть breakage до своего собственного таймаута/interrupt; controller отвечает за abort. Это ограниченный шаблон, не обещание полного срока операции.

**Без action:** class и package memory clauses A-C/A-J сформулированы через action. Не подставляйте вымышленный callback и не приписывайте документу дополнительную безусловную фразу. Для закреплённого I-C (L149–265) существует отдельное доказательство: нормальный ранний entrant приобретает общий ReentrantLock, Condition.await/awaitNanos при ожидании освобождает его; следующий entrant захватывает этот же lock. Последний entrant выполняет trip и unlock, а ожидавшие перед нормальным возвратом вновь приобретают lock. По контрактам [Lock](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/Lock.html) и [Condition](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/Condition.html) и транзитивности HB записи до входа ранних участников упорядочены до последнего, а записи всех — до последующих чтений после возвратов из того же успешно завершённого поколения. Это доказательство конкретного I-C lock chain, а не новый универсальный текст API. Для переносимого учебного примера используем настоящую nonnull action, допустима даже пустая.

При BBE/IE/TE или исключении action нельзя применять предпосылку успешного соответствующего возврата. Другие HB могут существовать; не утверждаем, что данные обязательно невидимы. В аварийной ветке чтение обычных чужих слотов только через независимо подтверждённую публикацию, например после успешного join.

### I05. Фаза не является mutex

Два работника до await могут одновременно прочитать общий x=67, вычислить68 и записать68. После barrier ожидается завершение обеих попыток, но x=68 вместо69 допустим уже при SC-порядке. Барьер не делает read-modify-write атомарным и не защищает инвариант во время работы. Нужен [атомарный RMW](atomics.md), отдельный guard или независимые слоты.

Если A вернулся первым и перезаписал общий slotA новой итерацией, B может ещё читать прежний результат. Поэтому храните per-phase данные раздельно, как в примере; повторное использование памяти требует отдельного протокола, который гарантирует окончание чтений. Никаких принудительных race/lost-update запусков для доказательства.

## 4. I06. Phaser: регистрация, прибытие и счётчики

Phaser позволяет изменять число зарегистрированных обязательств и разделять arrival и wait. Начальная фаза 0. Конструктор без аргументов или Phaser(0) создаёт **пустой, но не завершённый** phaser. Конструктор Phaser(n) создаёт n ещё не прибывших логических участников. Участник — обязательство программы, а не запись Thread в реестре. API не проверяет, кто именно зарегистрирован.

В устойчивом незавершённом состоянии одной фазы R — registered, A — arrived, U — unarrived; R=A+U. При прибытии всех оставшихся обязанностей происходит переход фазы и для оставшихся зарегистрированных участников начинается новый набор обязательств.

| Операция (однопоточная модель разных логических parties) | Фаза | R | A | U |
|---|---:|---:|---:|---:|
| new Phaser() | 0 | 0 | 0 | 0 |
| register() | 0 | 1 | 0 | 1 |
| bulkRegister(2) | 0 | 3 | 0 | 3 |
| arrive() | 0 | 3 | 1 | 2 |
| arriveAndDeregister() другого участника | 0 | 2 | 1 | 1 |
| arrive() последнего | 1 | 2 | 0 | 2 |
| register() в фазе 1 | 1 | 3 | 0 | 3 |

`register()` и `bulkRegister(n)` добавляют ещё не прибывшие обязанности в применимую фазу и возвращают её номер; bulk0 не добавляет участников. Регистрация не запускает задачу и не объявляет прибытие; может ждать окончания текущего onAdvance. `arrive()` регистрирует одно прибытие, не ждёт других, возвращает **фазу прибытия** (даже при нормальном переходе последним), оставляет участника зарегистрированным. Последний может выполнять hook; «не ждёт других» не означает константную длительность вызова. `arriveAndDeregister()` совмещает прибытие за текущую фазу и снятие обязательств на будущие; может быть последним прибытием.

Пример нарушения: при R=2 одна задача дважды вызывает arrive, другая ещё не готова. Агрегатный счётчик может дойти до нуля, хотя обязанность второго участника не исполнена. Для незарегистрированного/повторного arrival это usage error; IllegalStateException возникает при обнаружении недопустимого агрегатного счётчика, возможно позже или вообще не обнаруживается. Не рассчитывайте на проверку личности.

В Java21 документация отмечает лимит 65 535 parties для одного phaser. Отрицательный или превышающий лимит аргумент конструктора вызывает IAE, превышение лимита при регистрации — ISE, отрицательное количество bulkRegister — IAE. Не делаем выводов о приоритете ошибок при смешанных невалидных аргументах. Не создаём десятки тысяч потоков для демонстрации границы.

## 5. I07. Phaser: arrival и wait — разные действия

| Метод | Нормальный смысл |
|---|---|
| `arriveAndAwaitAdvance()` | Один arrival плюс ожидание перехода; ожидание не прекращается только из-за interrupt. |
| `awaitAdvance(phase)` | Только ожидание изменения относительно переданного phase, без arrival; interrupt сам не прекращает ожидание. |
| `awaitAdvanceInterruptibly(phase)` | То же ожидание, но IE при прерывании ожидания. |
| `awaitAdvanceInterruptibly(phase, timeout, unit)` | Дополнительно TE при истечении времени ожидания. |

Wait-only методы принимают номер, обычно сохранённый результат arrive/arriveAndDeregister. Если переданное значение не равно текущему или phaser уже terminated, возвращаются без ожидания перехода; отрицательный аргумент возвращается сам. Это проверка **неравенства**, а не current > requested. Произвольный номер, например будущая фаза, не является запросом ждать достижения этой фазы. Номер повторится при wrap (I09). API class description говорит о зарегистрированных parties, method locus wait-only не требует нового прибытия; в pinned I-P нет проверки identity регистрации. Не обобщаем это в неограниченный переносимый протокол для незарегистрированных наблюдателей.

Для ограниченного interruptible ожидания разделяйте действия:

```java
int phase = phaser.arrive(); // ровно один раз за свою обязанность
int observed = phaser.awaitAdvanceInterruptibly(
        phase, remainingNanos, TimeUnit.NANOSECONDS);
```

Это фрагмент внутри контролируемого сценария: phaser общий, participant зарегистрирован, remainingNanos вычислен из общего бюджета, исход phase проверяется на termination до объявления нормального успеха, observed сверяется с ожидаемой фазой и бизнес-исходами. Если ожидание бросило IE или TE, первый arrive уже состоялся. Само исключение ожидания **не откатывает прибытие, не снимает регистрацию, не ломает phaser и не отменяет других**. При R2/A1/U1 счётчики могут остаться такими же, если другая обязанность удерживается. Последующий реальный arrive второго участника по-прежнему может продвинуть фазу. Если решено продолжить ожидание, повторяется wait с тем же сохранённым phase, а не arrive. Нельзя после записанного arrival вызвать arriveAndDeregister за то же поколение: это ещё одно arrival. Согласуйте снятие будущего обязательства после перехода или abort всей группы.

**Флаг interrupt: API A-P и I-P.** Interruptible wait methods говорят об исключении при прерывании ожидания, а не об универсальной проверке флага на входе даже при немедленном возврате. [Pinned Phaser.java](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/util/concurrent/Phaser.java#L718-L800) I-P (blob 22e2f663cb9a79a372cb351e6993bb547a222dcc) и [ветви ожидания](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/util/concurrent/Phaser.java#L1030-L1135) объясняют устойчивые случаи:

- При стабильной текущей незавершённой фазе и заранее установленном флаге interruptible wait обнаруживает/очищает его и бросает IE (при отсутствии конкурентного продвижения/повторного interrupt).
- При другом или отрицательном переданном phase, корректных аргументах, немедленный путь не проверяет флаг и сохраняет его, в отличие от безусловного entry check.
- Uninterruptible путь, если потребил interrupt, записывает и восстанавливает его перед возвратом; если возвращается сразу, флаг не потреблён. Не трактуйте uninterruptible как «статус теряется».

Это source-specific объяснение, а не универсальная precedence table. Не фиксируем победителя фазового перехода, timeout и interrupt в гонке, не делаем выводов о смешанных некорректных аргументах. Для timed формы нужен валидный TimeUnit. Нулевой бюджет в устойчивой ожидающей фазе без продвижения и interrupt даёт TE; немедленный путь при другой фазе может вернуть число. Wait failure не определяет состояние бизнес-операции.

## 6. Жизненный цикл Phaser

### I08. onAdvance, прекращение фаз и аварийный выход

`protected boolean onAdvance(int phase, int registeredParties)` вызывается участником, инициирующим переход, до смены фазы. phase — текущая заканчивающаяся фаза, registeredParties — число зарегистрированных после учтённых снятий. true означает termination, false — продолжение. При default поведении снятие последней регистрации завершает phaser; начальный пустой phaser сам по себе не вызывает hook и не terminated.

Полный маленький подкласс только для конечного числа фаз (0, 1, 2):

```java
import java.util.concurrent.Phaser;

final class ThreePhases extends Phaser {
    ThreePhases(int parties) {
        super(parties);
    }

    @Override
    protected boolean onAdvance(int phase, int registeredParties) {
        return registeredParties == 0 || phase == 2;
    }
}
```

При нормальном выполнении каждая из трёх фаз должна быть реально завершена. Если все deregister раньше, termination наступает раньше; он не доказывает выполнение трёх фаз. Override с постоянным false позволяет остаться незавершённым даже после снятия всех регистраций, позже снова register; не оживляет уже terminated экземпляр. onAdvance должен быть коротким, не вызывать неизвестные callbacks, не выполнять reentrant registration/arrival/wait на том же phaser (эффекты таких вызовов внутри hook не специфицированы). 

Unchecked exception или Error из onAdvance распространяется в продвигающего участника; переход не выполняется. Это не CB broken state и не автоматический BBE другим. Например, Phaser(1) с hook, бросающим sentinel, на последнем arrive может остаться на той же фазе без нормального advancement. Не обещайте rollback внутренних счётчиков или безопасную повторную попытку arrive; зафиксируйте failure и abort.

`forceTermination()` прекращает phaser, освобождает ожидающих с terminal outcome, не изменяя число зарегистрированных parties. Повторный вызов не нужен для восстановления. Не является arrival, успешным окончанием фазы, deregistration или interrupt других потоков. После этого работа потоков может продолжаться, поэтому для очистки нужны явные abort/cancel и подтверждение termination workers. Для иерархии прекращает всё дерево (I15).

### I09. Phase number, возврат из методов и терминальный знак

Фазы незавершённого phaser идут 0..Integer.MAX_VALUE, затем снова 0. Не использовать phase как неограниченно возрастающий business generation id. Даже сравнение equality с очень старым номером после полного оборота неоднозначно; предусловие учебного протокола — известные близкие фазы без wrap. Для завершённого phaser getPhase возвращает отрицательное значение; документация задаёт prevailing phase number выражением `getPhase() + Integer.MIN_VALUE`, эквивалентным для отрицательного phase выражению `phase & Integer.MAX_VALUE`, но это не доказательство успеха. Проверяйте isTerminated и отдельно нормальный/аварийный исход.

После termination register/bulkRegister с допустимыми аргументами не добавляют parties и возвращают отрицательную фазу; arrival/combined/wait также возвращают terminal phase без ожидания. Отрицательный аргумент wait возвращается сам. Reset нет. Важно отличить вызов **уже после termination** от вызова, который сам вызывает переход к termination.

**Граница A-P / I-P.** Описание arriveAndAwaitAdvance говорит об эквивалентном эффекте awaitAdvance(arrive()), а return clause — об arrival phase или negative current phase при termination. У конкретного [I-P jdk-21+35, L653–709](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/util/concurrent/Phaser.java#L653-L709) обычный путь ожидания возвращает наблюдаемую фазу. Последний root caller при успешной установке нового состояния возвращает nextPhase, причём этот локальный номер не включает установленный в состоянии termination bit, даже если onAdvance вернула true. При конфликте изменения состояния возможна другая ветвь с возвратом текущей фазы. Отдельный arrive по контракту возвращает arrival phase, не обязательно новое число. Следовательно, нельзя требовать отрицательный combined-return у последнего caller именно на переходе к termination. Это source-level напряжение формулировок и реализации, не воспроизведённый runtime defect и не утверждение о всех Java21 vendors. Переносимый учебный шаблон использует split saved phase и wait, контролируемый ожидаемый переход, isTerminated и явные исходы. Ни один знак числа не доказывает бизнес-успех.

## 7. I10. HB Phaser: до arrival, через соответствующий advance

Phaser имеет собственную memory clause (A-P): действия до любой формы arrive HB соответствующему фазовому переходу и onAdvance (если есть), а они — действиям после этого перехода. В отличие от CB, само прибытие может вернуться ещё в старой фазе. Нельзя прочитать чужой результат сразу после собственного arrive и обосновать чтение тем, что позже произойдёт advance.

```text
A: slotA=67 -> arrive(phase 0) --+
                                 +-- HB --> advance / onAdvance(sum)
B: slotB=68 -> arrive(phase 0) --+                       |
                                                         +-- HB --> read after corresponding advance
```

Стрелки внутри стороны — PO; средняя связь — API HB. Каждый заполняет только свой слот, не меняет его после arrival. Registered party сохраняет arrival phase0 и успешно наблюдает переход в фазу1, которая ещё не успела измениться далее. Тогда слоты67/68 и результат hook доступны по этой цепочке. Hook выполняется при переходе и не читает новые незавершённые данные другого поколения.

Контрпример: A сначала arrive, потом записывает x=67. B выполняет последнее arrive, наблюдает переход и читает начальное x=0 до записи A. Это допустимый SC-порядок; такой post-arrival write не покрыт предыдущим сигналом. Не воспроизводим racy reading в тесте.

Timeout/IE wait и forceTermination не дают предпосылку подтверждённого нормального соответствующего фазового перехода. Произвольный несовпадающий номер и отрицательный результат также не доказывают, что нужная работа закончилась. Не делать blanket утверждение об отсутствии всех HB: например, join может отдельно публиковать данные. Не читать неопубликованные слоты при abort; проверка after join — другой путь HB, не доказательство барьера.

## 8. Recovery и ответственность приложения

### I11. Учёт обязательств и восстановление epoch

| Ситуация | Корректная ответственность |
|---|---|
| Участник завершил нормальную работу текущей фазы | Публикует результат до единственного await/arrive. |
| Участник не прошёл работу, но контракт события — завершение попытки | Может объявить terminal outcome только при явно согласованном протоколе, все проверяют outcome до следующей фазы. |
| Событие означает успешную готовность, а работа упала | Не фабриковать arrival в finally; передать failure и abort. |
| Запуск/submit отклонён, отмена до старта | Незапущенная задача не исполнит finally. CB parties нельзя уменьшить; Phaser требует согласованного снятия ещё не исполненного обязательства ровно один раз или abort. |
| Участник уже прибыл, потом отменён | Не выдавать повторный arrival или same-phase deregister; согласовать следующую фазу или abort. |

Для каждого логического party и фазы учёт состояния pending/running/arrived/deregistered должен быть согласованным (например, отдельный атомарный переход). Нельзя сделать Future.cancel(true) сигналом автоматического завершения работы: это попытка отмены, а не termination исполняющего потока. Нельзя считать вызовы контроллера и worker двумя независимыми разрешениями менять одно обязательство. Если фазовый контракт больше не может быть выполнен, безопаснее abort, не синтетические arrivals.

CB после аварии требует прекратить старый epoch: распространить отмену, дождаться подтверждённого прекращения всех старых вызовов, затем reset при согласованном наборе участников либо новый барьер. Phaser terminated не переиспользуется; новый epoch получает новый экземпляр. Захватывайте final ссылку для партии, не позволяйте старому callback уменьшать счётчик новой. Успешная синхронизация — не бизнес-успех; termination phaser — не прекращение worker. Проверяйте конкретные результаты и завершение потоков отдельно.

### I12. Почему барьеры тоже могут зависнуть

Пул из одного рабочего потока и две обязательные задачи: первая блокируется, ожидая второго участника, вторая стоит в очереди того же пула. Или A ждёт барьер, удерживая guard, без которого B не может вычислить свою часть. Аналогично action/onAdvance, ожидающая участника своей же группы, может создать цикл: нормальное открытие зависит от окончания action. Timeout не является общим доказательством deadlock или способом решить зависимость; не обещает предельное время callback/registration/internal lock/cleanup. Для работы под барьером нужны достаточные ресурсы и отсутствие циклических зависимостей. Не запускаем заведомо зависающие fixtures. ForkJoinPool, паркинг и внутренние очереди — отдельные темы.

## 9. Выбор, практика и ограничения

### I13. Сравнение по назначению

| Механизм | Когда применять |
|---|---|
| CyclicBarrier | Повторные встречи с фиксированным числом прибытий, общий action. |
| Phaser | Несколько фаз, изменяемые регистрации, отдельный arrival и wait. |
| [CountDownLatch](countdown-latch.md) | Одноразовый сигнал N событий, несколько observers, не нужно всем встречаться. |
| [Semaphore](semaphore.md) | Допуск до N одновременных операций при правильном балансе. |
| [Thread.join](threads.md) | Прекращение конкретного запущенного потока. |
| Future | Результат/ошибка/отмена вычисления, не обязательно termination worker. |

Не выбирайте Phaser только из-за нескольких раундов: CB уже циклический. Не используйте барьер для admission control или ограничения запросов по времени. CON-PARK/QUEUE/EXEC/FUTURE/FORKJOIN/TLOCAL/VIRTUAL/FAILURES — будущие темы, не полный API здесь.

### I14. Практика, actual evidence и bounded cleanup

По [принятому плану](../../docs/plans/CON-BARRIER.md) интегрирован [один runner с инструкцией запуска](../../examples/concurrency/barriers/README.md), шесть групп R01–06.

- R01: CB quiescent invalid constructor, N1 no-action/index/reuse и action count, N2 timeout→broken→BBE, isolated preinterrupt обеих форм, quiescent reset. Никакого proof queue.
- R02: два действительных worker, две итерации одного CB(2, nonnull action), слоты67/68 и69/70, суммы135/139, unordered indices {0,1}, index0 совпадает с action actor; peer slots/merge проверяются внутри workers после соответствующего await до joins/других producer→reader publication checkpoints.
- R03: CB3 два фактических callers, третий отсутствует; один designated preinterrupt IE/clear, другой BBE без утверждения actual wait. Отдельный CB2 action throws sentinel: тот же объект у исполняющего action, peer BBE. После quiescent timed0 failure отдельный CB2 reset, два реальных caller нормально встречаются. Не reset в активном поколении.
- R04: Phaser quiescent ledger, empty vs terminal, registration/deregistration, old/negative argument, default/custom hook, unchecked hook error без advancement и explicit abort, normal combined control; numeric combined return при проверке помечен I-P observation, terminal combined sign не требуется.
- R05: три зарегистрированных party A/B/controller, phase0 слоты67,68,69→204, все читают после nonterminal advance; в фазе1 B записывает71 и deregister, A/controller записывают70/72 и await phase2, проверяют все слоты/merge213 до joins. Hook наблюдает registered count3,2,0; последние A/controller снимают регистрации только после чтений, нормальный termination. B может закончить раньше, его join не используется до целевых чтений. Прежние слоты не переписываются. B не снимает регистрацию за фазу1 до своего чтения результатов фазы0; A и controller не снимают последние регистрации в фазе2 до своих чтений результатов фазы1. Поэтому при нормальном протоколе ожидаемые nonterminal phase1/phase2 не будут пройдены до соответствующих проверок.
- R06: после arrival при удерживаемой второй обязанности TE/IE оставляют phase0/R2/A1/U1, subsequent real advance возможен, оставшийся будущий долг снимается explicit abort, не фиктивным arrival. Отдельные изолированные I-P flag cases (current/different, interruptible/uninterruptible), actual phase advance или forceTermination, terminal wait и неизменная регистрация, no success при abort.

На normal path action/hook не печатает и не использует альтернативный checkpoint после payload до target read. В runner нет post-payload helper checkpoint до соответствующего чтения; abort flag используется для cleanup, а не для публикации payload. Controller проверяет отчёты workers после подтверждённого termination, но целевые peer reads уже должны состояться внутри участников после барьера. Не принимать поздний join как доказательство нужного HB. Ни один тест не доказывает все JMM executions, FIFO, одновременную работу, queue membership, latency, throughput или универсальную termination.

Один общий монотонный **work budget 8 s** и отдельный **cleanup budget 3 s** на независимый Scope. Остаток вычисляют из elapsed nanoTime, не выдают полный timeout на каждый вызов. Регистрируют фактически начатые участники, исходы и permission gates; start failure означает abort, не считать незапущенный поток завершившейся работой. На failure: объявить abort, открыть только permission gates, forceTermination зарегистрированных phasers при необходимости (иначе uninterruptible wait не остановить одним interrupt), прервать/отменить реально запущенных работников, bounded join с общим остатком и проверкой termination, не join(0). Для CB cleanup не зависит от потенциально блокирующего reset; reset только при quiescent recovery. Никаких synthetic arrival/deregister/countDown для фиктивного бизнес-завершения. Не читать чужие failure slots без независимого HB; сохранить primary failure и действительно отдельные suppressed один раз; учитывать pending interrupt контроллера до/после completed join и позднее в cleanup. Изолированные deliberate interrupt injections не должны стирать внешний interrupt. Внешний watchdog FAIL only, не обещание, что сломанный код завершится. Не использовать sleep, polling, Thread.State или getNumberWaiting как proof actual waiting. Helper failure/interrupt/abort controls проверяются отдельно от шести стабильных групп, не JUnit counts.

### I15. Иерархия Phaser и диагностика

Пример дерева: root содержит одну обязанность coordinator и одну обязанность child. Child содержит две зарегистрированные задачи A и B. Пока child непуст, он представлен **одной** регистрацией в parent; когда обе задачи child прибывают, его последний arrival сообщает о прибытии parent. Когда последняя регистрация child снимается, child автоматически снимается в parent. Переход/вызов onAdvance у root; не выполняется независимый hook каждой дочерней фазы. forceTermination любого звена прекращает всю связанную иерархию. Это агрегирование локальных обязательств, не удвоение R root; никакого обещания неограниченного числа parties в одном phaser или универсального выигрыша производительности.

getRegisteredParties, getArrivedParties, getUnarrivedParties, getPhase, getParent/getRoot и toString дают диагностическую информацию, не реестр identity и не механизм ожидания. Отдельные getters при конкуренции не дают атомарной общей строки R/A/U; после termination arrived/unarrived могут быть бессмысленными, не проверяем их точное значение. Registered count не меняется от forceTermination. Не использовать toString для синхронизации.

Вне темы: layout state bits, AQS, очереди, spin/park/fences, benchmark, распределённый barrier, production subclass framework. I-C/I-P приведены только для конкретных границ контракта, не для переноса реализации на все JVM.

### Уже принятые материалы

- E01 [LATCH](countdown-latch.md), [runner](../../examples/concurrency/latch/README.md) — intent, ready/start/done/tail, publication до joins.
- E02 [JMM](java-memory-model.md), [RACE](race-conditions.md), [runner](../../examples/concurrency/race-conditions/README.md) — HB, helper edges, separate slots; не новый lost-update runner.
- E03 [THREAD](threads.md), [MONITOR](monitors.md), [thread runner](../../examples/concurrency/thread-lifecycle/README.md), [monitor runner](../../examples/concurrency/monitors/README.md) — actual termination и checkpoint vs ожидание.
- E04 [LOCK](locks.md), [runner](../../examples/concurrency/locks/README.md) — lock/unlock/condition, bounded cleanup, I-C proof.
- E05 [SEM](semaphore.md), [EX-CON-SEM-01](../../exercises/concurrency/semaphore-limited-service/README.md) — explicit outcomes, разрешающие gates, failure controls, не копируем весь harness.
- E06 [RWLOCK](read-write-locks.md), [ATOM](atomics.md), [COL-CONCURRENT](../02-collections/concurrent.md) — quiescent controls и инварианты; никаких повторных упражнений.

## Источники и пределы

A — нормативные: [CyclicBarrier Java21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/CyclicBarrier.html) class/action/HB, constructors, await, reset, diagnostics; [Phaser Java21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Phaser.html) class/registration/synchronization/termination/tiering/HB, constructors, arrival/wait/forceTermination, onAdvance; [JLS §17.4.4–5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html#jls-17.4.4), [java.util.concurrent package](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/package-summary.html), [Lock](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/Lock.html), [Condition](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/Condition.html), [ReentrantLock](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/ReentrantLock.html), [Thread](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Thread.html), [TimeUnit](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/TimeUnit.html), [Future](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Future.html), [ExecutorService](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ExecutorService.html), [BrokenBarrierException](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/BrokenBarrierException.html), [TimeoutException](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/TimeoutException.html), [InterruptedException](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/InterruptedException.html). Точные loci в [G1 §2](../../docs/plans/CON-BARRIER.md).

I — только OpenJDK tag jdk-21+35 commit 890adb6410dab4606a4f26a942aed02fb2f55387: [I-C CyclicBarrier.java](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/util/concurrent/CyclicBarrier.java) L149–265/466–475, [I-P Phaser.java](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/util/concurrent/Phaser.java) L376–418/653–800/1030–1135. Не заявляется выполнение именно этого бинарного JDK.

B — [Baeldung CyclicBarrier](https://www.baeldung.com/java-cyclic-barrier) и [Phaser](https://www.baeldung.com/java-phaser), обе от 08.01.2024. Объяснительные примеры merge и registration; не копировать случайные sleeps, swallowed IE и неограниченное ожидание как надёжный стенд.

C — [Baeldung concurrency questions](https://www.baeldung.com/java-concurrency-interview-questions) Q2 соседняя тема; [Chernyshov deadlock](https://github.com/ViacheslavChernyshov/java-interview-questions-and-answers/blob/597e08112ab6a57d6eac8e3c70c070da606dae73/eng/9.%20Multithreading/19.%20How%20to%20prevent%20deadlock.md) контекст зависимостей; [Teamlead README](https://github.com/teamlead/java-interview-questions/blob/4c0784024412904625e1455189d3c05cba07bebf/README.md) L1560–1580 прямое сравнение CB/LATCH. Дополнительные [JiQuest Q18–21](https://www.jiquest.com/2026/07/java-synchronization-locks-concurrent.html) (точная дата публикации не установлена) и [ExamClouds quiz](https://cdn-4.examclouds.com/java-core/java-synchronizers/quiz) (версия/дата не установлены) — прямые вопросы о breakage/registration/choice. Уточняем формулировки «отсутствующий участник ломает CB», «игнорирует interrupt» и «все продолжают одновременно» по A и I. Не статистика собеседований, не ответная норма. Полный внешний аудит не заявляется.

## Самопроверка

1. Чем action отличается от работы после await()==0? Что означает индекс?
2. Почему timed0 может дать index0 или TE? Что получает peer?
3. Почему reset не восстанавливает незавершённую итерацию?
4. Откуда HB у CB с action и что отдельно объясняет I-C без action?
5. Чем регистрация отличается от arrival? Почему retry wait не новый arrival?
6. Что остаётся после TE/IE Phaser? Что происходит при onAdvance exception?
7. Почему getPhase<0 не доказательство успеха и почему нельзя полагаться на знак combined return на terminal transition?
8. Как исключить перезапись слотов и ложное доказательство HB через join?

## Карта BR-01–53

I01–15 — аналитические случаи, I-C/I-P — отдельная категория источников. R — согласованные сценарии 03, не наблюдения автора; E — существующие материалы. N0/newExercise0. [Точные источники и loci G1](../../docs/plans/CON-BARRIER.md).

| ID | P | Раздел | I | Источник G1 | R/E |
|---|---|---|---|---|---|
| BR-01 | P0 | 1 | I01 | A-C L149–162 | R01 |
| BR-02 | P0 | 1 | I01 | A-C L15–16/176–194 | R02 |
| BR-03 | P0 | 1 | I01 | A-C L64–69/193–194/224–225 | R02 |
| BR-04 | P0 | 1 | I01 | A-C L16/64–71/192 | R02 |
| BR-05 | P0 | 2 | I02 | A-C L174–197/198–229 | R01 |
| BR-06 | P0 | 2 | I02 | A-C L70/185–192/211–219; I-C | R01,R03 |
| BR-07 | P0 | 2 | I02 | A-C L216–229/236 | R01,R03 |
| BR-08 | P0 | 2 | I02 | A-C L192/220/229 | R03 |
| BR-09 | P0 | 2 | I02 | A-C L178–192/204–220; C-X | — |
| BR-10 | P0 | 2 | I03 | A-C L190/217/233–240 | R01,R03 |
| BR-11 | P0 | 2 | I03 | A-C L70/185–197; I-C L209–258 | — |
| BR-12 | P0 | 2 | I03 | A-C L165–171/230–248; A-T | R01,R03 |
| BR-13 | P0 | 3 | I04 | A-C L71; A-J L303–312 | R02 |
| BR-14 | P0 | 3 | I04 | A-C L16/71; A-J pkg59; A-K; I-C L158–263 | R01 (reuse only) |
| BR-15 | P0 | 3 | I04 | A-C L70–71/192; A-J | — |
| BR-16 | P0 | 3 | I05 | A-C L15–16/71; A-J; E02 | R02,E02 |
| BR-17 | P0 | 4 | I06 | A-P L15–18/24/254–268 | R04 |
| BR-18 | P0 | 4 | I06 | A-P L18–20/29–31/388–399 | R04 |
| BR-19 | P0 | 4 | I06 | A-P L288–306 | R04 |
| BR-20 | P0 | 4 | I06 | A-P L20/307–317/429 | R04,R05 |
| BR-21 | P0 | 4 | I06 | A-P L318–327/434 | R04,R05 |
| BR-22 | P0 | 4 | I06 | A-P L17/312–317/322–327/332–337 | — |
| BR-23 | P0 | 5 | I07 | A-P L18–22/328–337 | R04,R05 |
| BR-24 | P0 | 5 | I07 | A-P L338–345/376–377; I-P | R04 |
| BR-25 | P0 | 5 | I07 | A-P L22/346–368 | R06 |
| BR-26 | P0 | 5 | I07 | A-P L22–23/307–368 | R06 |
| BR-27 | P0 | 5 | I07 | A-P L22/338–368; I-P L718–800/1030–1135 | R06 (I-P status) |
| BR-28 | P0 | 6 | I08 | A-P L20/429–444 | R04,R05 |
| BR-29 | P0 | 6 | I08 | A-P L430–431/372 | R04 |
| BR-30 | P0 | 6 | I08 | A-P L24/254–258/434–439 | R04 |
| BR-31 | P0 | 6 | I08 | A-P L369–372 | R06 |
| BR-32 | P0 | 6 | I09 | A-P L24/288–306/315–368/376; I-P | R04 |
| BR-33 | P0 | 6 | I09 | A-P L18/376–377 | — |
| BR-34 | P0 | 7 | I10 | A-P L31/307–368; A-J | R05 |
| BR-35 | P0 | 7 | I10 | A-P L31/22/372 | — |
| BR-36 | P0 | 7 | I10 | A-P L31/338–368 | R05,R06 |
| BR-37 | P0 | 8 | I11 | A-C/A-P; E01 | R03,R06 |
| BR-38 | P0 | 8 | I11 | A-C/A-P L17/318; A-F; E01 | — |
| BR-39 | P0 | 8 | I11 | A-C L240; A-P L24/372; E01 | R03 |
| BR-40 | P0 | 8 | I12 | A-P L23; A-C; A-F; E03/E04 | E03,E04 |
| BR-41 | P0 | 9 | I13 | A-C/A-P/A-T/A-F; E01/E05; C-T/C-Q/C-X | E01,E05 |
| BR-42 | P0 | 9 | I14 | A-C/A-P/A-J; E01/E02 | R02,R05 |
| BR-43 | P0 | 9 | I14 | A-C L240/A-P L372/A-T; E01/E05 | R01–06 / helper controls |
| BR-44 | P0 | 8–9 | I12,I14 | A-C L16/216–220; A-P L291/429–431; I-C; A-T | — |
| BR-45 | P1 | 4 | I06 | A-P L110/268/285/295–306 | R04 (isolated invalid) |
| BR-46 | P1 | 9 | I15 | A-P L26–28/280/291/299/321/372/433 | — |
| BR-47 | P1 | 9 | I15 | A-P L29–30/381–415/448 | R04,R06 |
| BR-48 | P1 | 2 | I03 | I-C L209–258; A-C | — |
| BR-49 | P1 | 5–6 | I07,I09 | A-P L330–368; I-P L376–418/653–800/1030–1135 | R04,R06 (I-P) |
| BR-50 | P1 | 9 | I14 | A-C/A-P/A-T; I-C/I-P | R01–06 |
| BR-51 | P2 | 9 | I15 | A-C/A-P/I-C/I-P | — |
| BR-52 | P2 | 9 | I14 | A-J/A-C/A-P; E01–05 | R01–06 |
| BR-53 | P2 | 9 | I13,I15 | G0/A-P/A-F | E01–06 |
