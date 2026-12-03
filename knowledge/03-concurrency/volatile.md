# CON-VOLATILE — volatile: видимость, порядок и границы атомарности

**Java SE 21, без preview.** [Принятый план VO-01–38](../../docs/plans/CON-VOLATILE.md). Предпосылки: [THREAD](threads.md), [RACE](race-conditions.md), [JMM](java-memory-model.md), [MONITOR](monitors.md).

Рабочий поток обновил настройки, другие потоки должны пользоваться ими без частичного состояния. Что выбрать: volatile-флаг, volatile-ссылку на снимок или блокировку? Ответ зависит от того, передаём ли мы одно значение, публикуем подготовленное состояние или выполняем переход, зависящий от предыдущего состояния.

Volatile задаёт гарантии для чтений и записей конкретной переменной, а через отношения happens-before — для связанных с ними действий. Он не даёт взаимного исключения. Сначала определим переменную, затем построим путь публикации и проверим, нужен ли составной атомарный переход.

## 1. V01–V03. Что именно объявляется volatile

### V01. Допустимые объявления и идентичность

Модификатор volatile относится к полям класса (instance или static), в том числе к полям ссылочного типа. Поля интерфейса не могут быть volatile: они неявно public static final. В отличие от final, его нельзя использовать при объявлении локальной переменной или параметра. Совместное объявление одного поля final и volatile запрещено. Это ошибки компиляции, не исключения в runtime.

```java
class VolatileFields {
    volatile int count = 67;
    static volatile boolean stopped;
    volatile int[] values = new int[] {67};
    final int limit = 67;
}
```

| Аналитический фрагмент (некорректные варианты не входят в положительный класс) | Причина |
|---|---|
| volatile int n = 67; внутри метода | Грамматика local variable declaration не допускает volatile (JLS §14.4). N01. |
| void f(volatile int n) | Модификатор не разрешён у formal parameter (§8.4.1). |
| final volatile int n = 67; как поле | Два несовместимых модификатора поля (§8.3.1.4). N02. |
| int volatile[] a; | Нельзя объявить компонент массива volatile-модификатором; volatile int[] a объявляет поле-ссылку. |

Если a и b — разные VolatileFields, то a.count и b.count — разные переменные. Если c=a, то c.count и a.count — одна переменная. Значение 67 и одинаковое имя не определяют тождество. Static stopped относится к конкретному определению класса, не ко всем одноимённым классам из разных defining loaders; см. [MONITOR](monitors.md), раздел об идентичности Class. По той же причине volatile-ссылка на guard не исправляет смену монитора: один участник уже может владеть старым объектом, а другой — новым.

### V02. Ссылка не превращает весь объект в volatile

В объявлении volatile int[] values volatile-переменная — само поле values. Рассмотрим один writer и один reader, holder правильно передан обоим, первоначально values=null:

```text
PO writer: w0 (new array, element[0]=67) → wRef(values=array)
PO reader: rRef(values) → r0(element[0])
SW: wRef → rRef
HB: w0 → r0
```

SW от записи к последующему чтению именно этой ссылки в SO; PO — порядок действий потока. Если reader получил array, w0 HB r0, и при отсутствии иных записей в элемент r0=67. Но последующее values[0]=68 означает чтение volatile-ссылки, затем обычную запись элемента, а не volatile write самого элемента. Старая публикация не создаёт нужного HB от этой поздней записи к чужому чтению. То же справедливо для обычных полей объекта, на который указывает volatile ref. При замене массива читатель, сохранивший старую ссылку, всё ещё обращается к старому массиву.

Per-element volatile-доступ возможен через поддерживаемые режимы VarHandle; это отдельный API-контракт (§7), не свойство всех элементов из-за модификатора поля.

### V03. Неделимость отдельного доступа и видимость — не одно и то же

| Доступ к переменной | Гарантия одиночного чтения или записи |
|---|---|
| Обычные boolean, byte, short, char, int, float и ссылки | Атомарный доступ, но сам по себе не публикует данные другому потоку. |
| Обычные long, double | JLS §17.7 допускает раздельные доступы к 32-битным половинам; чтение может сочетать части разных записей. |
| Volatile primitive (включая long/double) или reference | Неделимый доступ плюс правила SO/SW/HB. |
| volatile count++ | Чтение и запись по отдельности неделимы; весь read-modify-write — нет. |

Конкретная JVM может выполнять обычные 64-битные доступы атомарно; tearing не обязательный результат и не выводится из разрядности ОС. Атомарное чтение ссылки не означает атомарность мутаций объекта. См. [CORE-TYPES](../01-java-core/types.md) и [RACE](race-conditions.md).

## 2. V04–V05. Как рассуждать по JMM

| Отношение | Область |
|---|---|
| Program order (PO) | Порядок действий конкретного потока по его внутрипоточной семантике. |
| Synchronization order (SO) | Полный порядок всех synchronization actions данного исполнения, включая volatile accesses и monitor actions, согласованный с PO. |
| Synchronizes-with (SW) | Рёбра между действиями синхронизации, заданные конкретными правилами. |
| Happens-before (HB) | Частичный порядок; в частности, включает PO, SW и транзитивность. |
| Sequential consistency (SC) | Общий порядок всех действий, согласованный с PO, с чтением последней предыдущей записи своей переменной. |

Volatile не делает SO полным порядком всех обычных действий. Нормативное правило [JLS §17.4.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html#jls-17.4.4): запись volatile v связана SW со всеми более поздними в SO чтениями **той же переменной**. Не только с тем чтением, которое выбрало именно эту запись. Для volatile read r условие SO-consistency (§17.4.7) запрещает:

```text
so(r, W(r))
exists w of same variable: so(W(r), w) AND so(w, r)
```

Здесь so — строгий порядок, W(r) — идентификатор наблюдаемой записи. Поэтому r наблюдает последнюю предшествующую запись v в SO, а не «самую свежую по часам». Read-from само по себе не создаёт SW.

### V04. Два writer и одно чтение

Пусть v volatile, и в конкретном SO имеем w1(v=67) → w2(v=68) → r(v), иных записей между ними нет. Оба w1 и w2 SW r, но r возвращает 68, W(r)=w2. Выбор w1 запрещён SO-consistency из-за промежуточной w2. Даже если w2 записывает 67, W(r) остаётся w2. Из равенства наблюдаемого числа нельзя установить идентичность публикации.

Порядок w1 so w2 сам по себе **не** означает w1 HB w2. Правило SW связывает запись с последующим чтением, а не две записи. Если разные потоки выполняют только эти конфликтующие записи и нет HB в обе стороны, пара write-write удовлетворяет формальному критерию data race (§17.4.5). Не объявляем автоматически все volatile-программы DRF или data-racy; учитываем остальные рёбра. Потерянное обновление составной операции — самостоятельная логическая ошибка, даже если доступы упорядочены.

Для аналитических примеров далее: G — требуемый исход при указанных предпосылках, F — исключение конкретным критерием (F-SC не равнозначно запрету JMM), A — допустимый исход с SC witness либо нормативным примером, H — только прохождение HB-consistency. Свежая начальная конфигурация перед каждым примером доступна обоим участникам через корректную инициализацию до старта. Никаких скрытых операций синхронизации, если не указано иное.

В [JMM](java-memory-model.md), LT02/LT04, обе записи выполняются перед соответствующими чтениями разных переменных (store buffering). Для обычных полей оба нуля H, но не SC; для volatile полей обе пары в SO должны сохранять PO, а два нуля требуют, чтобы каждое чтение предшествовало записи другого потока. Получается цикл в SO, поэтому F-SO. Там же показан кандидат, где чтение выбирает будущую в SO запись: HB-проверка может его не исключить, SO-consistency исключает. Не выводим полную legality только из HB. JMM ограничивает наблюдаемое поведение; нельзя утверждать обязательную физическую последовательность инструкций, чтение непосредственно из RAM, немедленный flush всех caches или отсутствие любых оптимизаций.

### V05. Публикация через один volatile-флаг

Обычное поле data, начальное значение 0. Writer записывает data=67, затем устанавливает ready=true. Reader сначала читает ready, и только если true, читает data. Один writer, первоначально false, нет reset/последующих записей, holder не escaped раньше и корректно передан потокам.

```java
import java.util.OptionalInt;

class VolatileMessage {
    private int data;
    private volatile boolean ready;

    void publish() {
        data = 67;
        ready = true;
    }

    OptionalInt read() {
        if (!ready) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(data);
    }
}
```

```text
wD(data=67) --PO--> wF(ready=true)
                         | SW (same ready, subsequent in SO)
                         v
                     rF(true) --PO--> rD(data)
```

Если rF=true, он наблюдает единственную wF. Получаем wD HB rD. Начальная запись d0 HB wD. Условия HB-consistency для чтения rD: оно не может выбрать запись после себя по HB и не может выбрать запись w, если существует другая запись этой переменной между w и rD по HB. d0 HB wD HB rD, следовательно d0 запрещена. При отсутствии иных writers rD=67 (G при true), true/0 F-HB. Если reader читает false до wF в SO, он законно возвращает empty (A) и data не читает. Это не гарантия, что reader вообще выполнит чтение или получит true к некоторому сроку.

Если ready обычный, read-from wF не даёт SW: true/0 не исключается HB (H), а не результат обязательного запуска. Если writer пишет a.ready, а reader читает b.ready (другой объект) или совсем другой volatile h, такого SW нет. Но цепочка может пройти через промежуточного участника: A пишет data, затем g=true; B читает g=true из этой публикации, затем пишет h=true; C читает h=true из публикации B, затем data. PO→SW→PO→SW→PO связывает запись data с чтением C. При одном writer payload и без иных записей C получает 67. См. [JMM JG05/LT03](java-memory-model.md) и [RACE §5](race-conditions.md).

## 3. Границы публикации: порядок, поколения и объекты

### V06. Две ошибки порядка

Те же data=0, ready=false, один writer. В таблице последовательность действий слева направо — SC witness, сохраняющий PO обеих сторон. wF — true, wD — 67, rF/rD — чтения.

| Ошибка | Допустимый порядок | Итог |
|---|---|---|
| Writer сначала flag, потом payload | wF → rF → rD → wD | true/0 (A). wD не предшествует release по PO. |
| Reader сначала payload, потом flag | rD → wD → wF → rF | data=0, flag=true (A). acquire не публикует данные ретроактивно в rD. |

Обе ошибки возможны даже при SC; запрещение каких-либо аппаратных переупорядочиваний их не исправляет. Нужно изменить сам протокол.

### V07. Repeated signal и several writers

Boolean — текущее состояние, не номер поколения. Пусть writer использует один ready для повторных публикаций:

| Последовательность volatile actions в SO | Что видит reader |
|---|---|
| w1(true), w2(false), w3(true), r(true) | W(r)=w3. Значение true не говорит приложению, первая это публикация или третья запись. |
| r1(false), w1(true), w2(false), r2(false) | Обе проверки false, промежуточный true пропущен (A). |

Во втором случае SC witness достаточен, чтобы опровергнуть обещание доставки каждого события. Даже монотонный номер версии позволяет обнаружить изменение, но сам не хранит все пропущенные события и не делает RMW номера атомарным. Если нужны все события, требуется, например, очередь или протокол подтверждения/хранения по контракту задачи.

Многократная запись того же флага не привязывает ordinary payload к поколению. Пример с двумя writers, нет reset и иной координации:

```text
SC witness:
A: wA(data=67)
A: wFA(ready=true)
B: wB(data=68)
R: rF(ready=true), W(rF)=wFA
R: rD(data=68), W(rD)=wB
B: wFB(ready=true)
```

Reader получает flag A, а payload B (A), даже до release B. От wA к rD есть HB через wFA/rF; wB и wA не упорядочены HB в этом фрагменте, и wB не обязан предшествовать rD по HB. Обычные конфликтующие записи/чтения data могут иметь data race. При дополнительных каналах синхронизации анализ меняется. Если оба volatile release уже произошли раньше rF в SO, они оба SW rF, но из этого не следует атомарная пара «flag/payload» или уникальный write-write HB. Нужен единый публикуемый снимок, guard или иной протокол поколений. Не переносим вывод на все многократные корректные публикации.

### V08. Публикация ссылки

```java
class VolatilePublication {
    static final class Payload {
        int value;

        Payload() {
            value = 67;
        }
    }

    private volatile Payload published;

    void publish() {
        published = new Payload();
    }

    Payload snapshot() {
        return published;
    }
}
```

Предпосылки: один publish, исходно null, нет преждевременного escape, Payload.value после construction не меняется. Читатель вызывает snapshot один раз, сохраняет результат в локальную ссылку и, если она ненулевая, читает value. Запись value PO запись published SW последующее чтение published PO чтение value, то есть value=67 (G при получении объекта). Null допустим до публикации. Та же аргументация охватывает релевантные записи в достижимое состояние, которые HB предшествуют release; не требуется делать каждое поле volatile. Это обычная HB-публикация, не специальная final-field semantics.

Если после release кто-то мутирует Payload.value или массив из V02, старое acquire не даёт HB от поздней мутации. Новый release может публиковать предшествующие ему записи, но не отменяет гонок с неупорядоченными чтениями. Не выдавать mutable aliases без продуманного протокола. Record со ссылкой на mutable array/list не становится глубоко immutable. См. [CORE-IMMUTABLE](../01-java-core/immutability.md) и [COL-CONCURRENT](../02-collections/concurrent.md).

DCL (double-checked locking) решает две задачи: безопасно публикует ссылку и предотвращает повторное создание при конкурирующих slow paths. В [JMM JG13](java-memory-model.md) local h читается из volatile ref, при null выполняется повторная проверка под одним монитором и создание с release ref. Ненулевая fast-path ссылка публикует обычные поля; общий monitor + второй check обеспечивают единственность при отсутствии reset/escape. Plain ref на fast path не получает HB от monitor writer. Это не утверждение, что всякий plain DCL обязательно наблюдает плохое значение или что частный случай с final fields эквивалентен общему.

## 4. V09–V11. Согласованный снимок и атомарный переход

### V09. Одна ссылка на одну версию

Пусть две ячейки должны сохранять сумму 67; начальное состояние (67,0), обновление (66,1). В этом примере каждый публикуемый Pair валиден, содержит только primitive fields, nonnull, не меняется после construction. Holder правильно передан потокам.

```java
class VolatileSnapshots {
    record Pair(int a, int b) {
        Pair {
            if (a < 0 || b < 0 || (long) a + b != 67L) {
                throw new IllegalArgumentException("sum");
            }
        }
    }

    private volatile Pair state = new Pair(67, 0);

    void replace(Pair next) {
        state = java.util.Objects.requireNonNull(next);
    }

    int coherentSum() {
        Pair s = state;
        return s.a() + s.b();
    }

    int mixedSum() {
        return state.a() + state.b();
    }
}
```

coherentSum читает volatile ref один раз и работает с одним объектом. Каждая версия гарантирует сумму 67 (G); mismatch F по предпосылкам. Это согласованность версии, а не обещание, что она новейшая по wall-clock. mixedSum — контрпример, не рекомендуемый API. Порядок read state old (a=67) → replace new → read state new (b=1) сохраняет PO и SO, даёт 68 (A). Несмотря на неизменяемость обоих объектов, два чтения выбирают разные ссылки. Внутрипоточный порядок вычисления выражения не делает его межпоточно атомарным; см. [CORE-OPERATORS](../01-java-core/operators.md).

### V10. Несколько volatile полей — не одна переменная

Если вместо Pair имеются volatile int a=67,b=0 и writer присваивает a=66, затем b=1, reader читает a, затем b. Нет других записей, переполнения. wA/wB — записи новых значений.

| SC witness | Пара, которую получил reader |
|---|---|
| wA → rA → rB → wB | (66,0), сумма 66 (A): промежуточное состояние. |
| rA → wA → wB → rB | (67,1), сумма 68 (A): два наблюдения в разные моменты. |

[JLS §8.3.1.4, пример i/j](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.3.1.4) рассматривает одного writer, который повторяет i++; j++; из нуля без переполнения, и reader, который читает i, затем j. При volatile каждое увеличение i в SO предшествует соответствующему увеличению j, поэтому для общего состояния, заданного префиксом SO, j не превышает i. Но reader может взять i=0, writer выполнить i=1,j=1, reader взять j=1. Наблюдаемая пара (0,1) не противоречит порядку обновления. Синхронизация обоих методов одним монитором в исходном примере делает пару согласованной (равные значения i/j при этих условиях). Volatile ordering не означает atomic snapshot. Если writers несколько или возможен overflow, указанная монотонная аргументация не переносится без проверки.

### V11. Валидный снимок ещё не гарантирует сохранение всех переходов

Пусть теперь два writers переводят по одной единице из a в b. Оба читают один volatile state=(67,0), оба создают Pair(66,1), оба присваивают state свой объект. SC witness readA old → readB old → publishA → publishB даёт итог (66,1). Сумма всё ещё 67, но два перехода должны были дать (65,2): один потерян. Atomic reference assignment не atomic read-calculate-set. Для одного writer без других замен/reset такой переход может использовать volatile (reader лишь наблюдает опубликованное состояние). Независимые полные замены с контрактом «последняя замена в SO побеждает» тоже возможны. Если каждая команда должна учитывать предыдущую версию и все переходы, нужен общий monitor либо атомарное обновление ссылки по подходящему API. CAS-циклы, ABA и прогресс — будущая CON-ATOM.

## 5. V12. Сигнал остановки — не прерывание и не доставка события

Один controller устанавливает stop=true один раз, worker проверяет его до каждой конечной порции работы. Для простоты порция — чистое вычисление; число порций ограничено. Результат явно различает cancelled и completed, частичная сумма только уже законченных порций.

```java
class VolatileCancellation {
    record Outcome(boolean cancelled, int processed, long sum) {}

    private volatile boolean stop;

    void requestStop() {
        stop = true;
    }

    Outcome process(int units) {
        if (units < 0 || units > 1000) {
            throw new IllegalArgumentException("units");
        }
        long sum = 0;
        for (int i = 0; i < units; i++) {
            if (stop) {
                return new Outcome(true, i, sum);
            }
            sum += i + 1L;
        }
        return new Outcome(false, units, sum);
    }
}
```

Если check следует за записью stop в SO, он увидит true (G при этих предпосылках); уже начатая порция может закончиться. Запрос после последнего check может дать completed по заданному контракту, даже если до возврата flag уже true. При units=0 проверок нет. Не обещаем фиксированную задержку обнаружения, планирование worker или доставку промежуточных значений. Отдельно controller должен получить результат и подтвердить termination (например через успешный join для завершившегося worker, см. [THREAD](threads.md) и [THREAD runner](../../examples/concurrency/thread-lifecycle/README.md)). Не использовать этот флаг как подтверждение окончания.

Обычный shared boolean без нужного HB может не наблюдать update даже в многократных проверках; sleep/yield не добавляют HB (JLS §17.3). Не будем запускать намеренно бесконечный faulty loop. Volatile сам не разбудит поток, спящий в sleep, ожидающий wait, мониторный вход или блокирующий I/O; запись не равна notify или interrupt. Если требуется отмена ожидания, нужен соответствующий протокол: например, изменить guarded predicate под monitor и уведомить, или interrupt по контракту операции. Thread.interrupt имеет конкретные эффекты для wait/join/sleep (IE и очистка), блокирующего I/O на InterruptibleChannel (закрытие канала, установленный статус, ClosedByInterruptException), блокирующего selection на Selector (установленный статус и возврат из selection); в остальных предусмотренных API случаях — установка статуса; не обещает прерывание любого I/O или отнятие монитора. Подробности [MONITOR](monitors.md) и [MONITOR runner](../../examples/concurrency/monitors/README.md). Флаг не заменяет cleanup или confirmed join. Повторный stop/false/true и подсчёт событий требуют других гарантий (V07).

## 6. V13–V14. Что volatile не делает атомарным

### V13. Read-modify-write и check-then-act

Пусть x — volatile int, исходно 67, два worker по одному разу выполняют x++, никаких других writers/reset/overflow. Postfix increment читает старое значение, вычисляет следующее и записывает его; значение самого выражения x++ — старое (JLS §15.14.2). Это не описание числа инструкций JVM/CPU.

| Шаг одного допустимого SC/SO порядка | Значение |
|---|---|
| rA(x), rB(x) | Оба читают 67. |
| wA(x=68), wB(x=68) | Каждый записывает вычисленное по своему старому чтению значение. |
| Контроллер после confirmed joins читает x | 68 вместо ожидаемых 69 (A). |

При rA→wA→rB→wB итог 69 (A), не обязательно наблюдать потерю в прогоне. Postfix decrement и compound assignment тоже составные; однократное вычисление левой части при += (§15.26.2) не делает всю операцию неделимой. [RACE R02](../../examples/concurrency/race-conditions/README.md) реально исполняет guarded split read/write; [исходник](../../examples/concurrency/race-conditions/src/RaceConditionsProbe.java) показывает контролируемый разрыв, не фактическое исполнение raw volatile++. Не путать этот runner с нормативным SC witness.

Check-then-act: volatile boolean reserved=false. Два участника читают false, затем каждый записывает true и сообщает успех. Этот SC witness даёт два успеха при одном разрешённом. Неделимы доступы к флагу, не «проверить и занять». Анализ data race требует отдельных HB-пар (V04); логическая гонка может существовать и при правильно синхронизированных отдельных действиях, как в RACE R01.

Если один writer дважды увеличивает независимый счётчик без reset/других записей, между его read и write никто не меняет счётчик: после подтверждённого завершения получаем 69; readers могут пропустить 68. Это не доказывает атомарность сложного перехода с другими полями/внешними эффектами.

AtomicInteger.incrementAndGet атомарно меняет значение и возвращает новое, getAndIncrement возвращает старое. При двух incrementAndGet от 67, без иных updates/overflow, получаем неупорядоченную пару {68,69} и после завершения итог 69. [RACE R04](../../examples/concurrency/race-conditions/README.md) проверяет именно этот сценарий. Если заменить атомарное обновление на get, вычисление, set, снова возможен rA,rB,wA,wB с потерей обновления. Индивидуальные get/set имеют volatile memory effects по API, но не образуют единый RMW. Не делаем из этого обещания lock-free/wait-free или всех atomic access modes.

### V14. Выбор протокола

| Требование | Подход и условие |
|---|---|
| Независимое значение/одноразовый сигнал | Volatile при отсутствии составного конкурентного обновления, либо уже достаточный HB-канал. |
| Согласованная версия нескольких полей | Один полностью подготовленный immutable snapshot через volatile ref, reader сохраняет одну ссылку; full replacement либо один writer. |
| Несколько writers изменяют прежнее значение | Атомарный RMW соответствующей переменной или monitor вокруг всей операции. |
| Инвариант нескольких mutable fields / check-then-act с эффектами | Один общий monitor для всех нужных доступов, либо другой доказанный составной протокол. |
| Ожидание условия и пробуждение | Guarded wait/notifyAll с единым guard, explicit lock/condition или подходящий blocking API; одного volatile мало. |
| Передача результата задачи | Start/confirmed join, monitor, concurrent container и другие документированные HB-каналы могут уже обеспечить публикацию без volatile. |

Не заменять стабильный guard volatile-ссылкой на сменяемый объект. Семафор ([CON-SEM](semaphore.md)) даёт свой контракт разрешений и memory effects, не автоматически взаимное исключение для всех значений capacity. Подробные explicit Lock и Condition — CON-LOCK, атомики — CON-ATOM. Выбор определяется инвариантом и контрактом, не универсальным рейтингом производительности.

## 7. API-доступы и границы доказательства

VarHandle описывает переменную и координаты, в том числе array/index. Поддерживаемые getVolatile/setVolatile имеют volatile memory effects даже для переменной, не объявленной volatile; поддержка зависит от factory, type и read-only ограничения. Напротив, VarHandle.get/set — plain access modes, и выбранный режим переопределяет ordering effects объявления (даже get для volatile field не равнозначен обычному чтению этого volatile поля). Не смешивать режимы без отдельного доказательства. AtomicInteger.get/set определены через getVolatile/setVolatile, incrementAndGet через атомарный getAndAdd; getPlain, getOpaque, getAcquire, setRelease и другие методы имеют свои контракты. Подробная иерархия access modes, CAS/ABA/progress вне scope. Это API-гарантии, не описание аппаратных барьеров.

Проверяя публикацию, учитывайте сам test harness: если writer после записи payload вызывает countDown на latch и reader успешно ждёт этот latch перед чтением data, API уже публикует данные независимо от volatile. Если controller подтверждает join writer и только потом запускает reader, появляется отдельный HB-путь. Общий старт до проверяемых действий и сбор результатов после обоих confirmed joins сами по себе не упорядочивают все worker-worker accesses; синхронизированные логи/прочие общие операции могут добавить рёбра. [JMM JG15](java-memory-model.md) и [RACE runner](../../examples/concurrency/race-conditions/README.md) различают target actions и coordination. Никакой конечный тест не доказывает все исполнения, обязательный stale/tear/reorder, задержку обнаружения или fairness. Full well-formedness/causality см. CON-JMM; здесь H не равно A, F-SC не равно F-JMM. Не исследуем JVM flags/bytecode, Unsafe, физические cache, JIT, benchmarks.

**Практика:** V01–14 — аналитические примеры и inline classes. По принятому G1 добавлены [два изолированных compile-only negative N01 (volatile local) и N02 (final volatile field) с валидными контролями](../../examples/concurrency/volatile/README.md). Новый многопоточный runner не требуется, существующие примеры не повторяются. Диагностические причины отражают языковые ограничения; воспроизводимая проверка и её границы описаны в README практики. В N01 важно отличить запрещённый local modifier от возможного каскада ошибок разбора исходного текста; точные диагностики относятся к проверяемому компилятору, а не к JLS.

## Самопроверка

- Почему a.flag и b.flag могут не иметь SW даже с одинаковыми именами и значениями? Как SO отличает записи одного числа?
- Какие два условия исключают W(r) для volatile read? Почему SW от всех предшествующих writes не делает r чтением всех их значений?
- Постройте HB-путь для сообщения 67. Что изменится, если читать data до flag, писать data после flag или переиспользовать flag?
- Почему одной сохранённой volatile-ссылки достаточно для согласованной версии Pair, но недостаточно для сохранения двух конкурирующих переходов?
- Постройте SC witness потери increment, двойной резервации и пропуска промежуточного сигнала.
- Когда нужен interrupt или уведомление вместо одного stop-флага? Что гарантирует проверка до каждой порции, а что нет?

## Источники и пределы

Нормативные: [JLS 21 §8.3.1.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.3.1.4), [§8.4.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.1), [§14.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-14.html#jls-14.4), [§17.3–17.4.7 и §17.7](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html), [§15.14.2–3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.14.2), [§15.26.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.26.2), [Thread Java21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Thread.html#interrupt()), [AtomicInteger](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicInteger.html), [VarHandle](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/invoke/VarHandle.html). Объясняющие источники (Oracle Atomic Access JDK8) и вопросы интервью (Baeldung Q9–11, Chernyshov 01/02/03/20, Teamlead) — в [G1](../../docs/plans/CON-VOLATILE.md); не нормативный контракт или статистика. I-источники не требуются. Полные Java-классы предназначены для самостоятельной компиляции; некорректные фрагменты явно обозначены, аналитические порядки не являются выводом многопоточного прогона.
