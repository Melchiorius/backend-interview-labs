# CON-PARK — LockSupport, park/unpark и семантика permit

**Java SE 21, без preview · Middle, дополнительные нюансы Middle+.** [Принятый план PK01–45](../../docs/plans/CON-PARK.md). Предпосылки: [THREAD](threads.md), [JMM](java-memory-model.md), [VOLATILE](volatile.md), [ATOM](atomics.md), [LOCK](locks.md).

Представим поток, который должен обработать результат другого потока, но пока данных нет. Вместо непрерывного чтения флага можно дать ему возможность приостановить выполнение, а при готовности результата — возможность продолжить. Для большинства прикладных задач подходят готовые синхронизаторы: [защёлка](countdown-latch.md), [очередь](blocking-queues.md), [Condition](locks.md), [Future](futures.md). LockSupport — более низкоуровневый инструмент построения таких протоколов. Он отвечает за возможность ожидания/возобновления конкретного потока, но не определяет, когда результат готов, кто владеет ресурсом и как передать данные.

В примерах ниже используются обычные платформенные потоки (platform threads). **Permit** (разрешение на продолжение), предикат готовности, статус прерывания и завершение потока — четыре разных понятия.

## 1. I01. Один permit на поток

`java.util.concurrent.locks.LockSupport` предоставляет статические методы. `park()` вызывается самим ожидающим потоком; `unpark(Thread t)` адресуется конкретному потоку, в том числе текущему. Каждый использующий механизм поток имеет собственный permit, изначально недоступный. Это абстрактное двоичное состояние P=0/1, а не объект, очередь сообщений, счётчик всех уведомлений или разрешение на владение lock.

| Действие (аналитически, без других park/unpark) | P_A | P_B |
|---|---:|---:|
| Начальное состояние потоков A и B | 0 | 0 |
| unpark(A) после start A | 1 | 0 |
| Ещё один unpark(A), без промежуточного потребления | 1 | 0 |
| A вызывает park при доступном permit | 0 | 0 |
| Новый unpark(A) | 1 | 0 |

При доступном permit park потребляет его и возвращается без ожидания (для parkNanos с неположительным аргументом отдельное правило no-op, см. I11). При отсутствии permit park **может** приостановить поток, но не обязан реально блокироваться: разрешены и другие причины возврата. Повторный unpark не накапливает второй permit, если первый ещё доступен. После отдельного потребления можно выдать следующий. Permit привязан к потоку, а не к объекту, который он передаёт как blocker; вызовы из разных библиотек в одном потоке используют один и тот же механизм.

На схеме `t` — один и тот же поток: другой поток может вызвать `unpark(t)`, а `park` вызывает сам `t`. Стрелки обозначают возможные переходы состояния разрешения и ожидания.

```mermaid
flowchart LR
    A["P = 0"]
    B["P = 1"]
    C["park: возможность ожидания"]
    A -->|"unpark(t)"| B
    B -->|"unpark(t): без накопления"| B
    B -->|"park: потребление"| A
    A -->|"park без permit"| C
    C -->|"например, spurious return без сигнала"| A
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d
    classDef waiting fill:#fef3c7,stroke:#b45309,color:#78350f
    classDef release fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    class A initial
    class B active
    class C waiting
```

Стрелки показывают абстрактные случаи контракта, а не полную машину состояний JVM. Серый — permit недоступен, зелёный — доступен, жёлтый — возможность ожидания. Последняя стрелка иллюстрирует, например, spurious return без выданного permit; она не утверждает, что всякий возврат оставляет P=0. В API нет операции чтения P. Нельзя восстановить его точное значение по времени вызова, флагу interrupt или числу возвратов park.

### I02. Ранний и поздний unpark

Пусть P — отправитель сигнала, W — уже запущенный через `Thread.start()` поток. W ещё предстоит вызвать `park`; между сигналом и этим вызовом его permit не расходуется.

```text
P: unpark(W)
W:              park -> возврат без ожидания permit
```

Если W уже ожидает, unpark делает permit доступным и позволяет продолжить. Это не передача CPU, не обещание немедленного исполнения и не доказательство завершения работы. Приостановка W после вызова и его дальнейшее расписание зависят от других условий. Вызов unpark(null) ничего не делает; если целевой поток ещё не запущен, эффект unpark не гарантирован. Не используйте unpark до start как надёжный протокол стартового сигнала.

Такой ранний сигнал закрывает узкое окно потери уведомления между проверкой условия и ожидающим вызовом, в отличие от примитивной пары suspend/resume, где возобновление до приостановки может не помочь. Это не универсальная гарантия прогресса: необходимы правильный адресат, устойчивое условие и отсутствие промежуточного потребления permit. Это только сравнение с исторической семантикой: в Java SE21 Thread.suspend() и Thread.resume() безусловно бросают UnsupportedOperationException; не являются рабочей альтернативой LockSupport.

## 2. Предикат приложения, регистрация и потерянное уведомление

### I03. Guarded loop, а не один park

Пусть один поток-производитель (producer) публикует данные, а один поток-читатель (reader) ждёт их. Общий объект содержит обычное поле `payload` и поле `volatile ready`, изначально равное false. Производитель знает читателя до публикации; читатель уже запущен. После установки ready=true никто не меняет payload и не сбрасывает флаг. Abort — отдельное состояние отмены, а не искусственная установка ready=true ради пробуждения. Управляющий поток отвечает за регистрацию и завершение читателя, а не за управление скрытым permit.

Алгоритм reader:

1. Проверить признак аварийной отмены и статус прерывания. Если один из них обнаружен, завершить ожидание с CANCELLED, не очищая статус прерывания.
2. Прочитать ready. При true использовать payload и вернуть READY.
3. Вычислить остаток общего монотонного бюджета. При исчерпании вернуть TIMEOUT.
4. Вызвать parkNanos с положительным остатком и снова перейти к проверкам.

Park может вернуться по unpark, interrupt, истечении времени (timed формы) или без указания причины. Даже если ready=false, возврат допустим. Отсюда следует цикл проверок, а не `if (!ready) park(); use(payload);`. В частности, посторонний unpark — не готовность. Нельзя определять причину возврата по наличию флага или отсутствию задержки.

Политика выше локальна: **наблюдённая** отмена имеет приоритет над наблюдённой готовностью, затем проверяется timeout. Это последовательность чтений, не атомарный снимок всех состояний и не строгий победитель гонки. Interrupt/abort может появиться после своей проверки, готовность — после проверки ready. Например, возможен READY, если отмена пришла сразу после проверки, а ready уже прочитан true; возможен TIMEOUT, если ready стал true после чтения false. Если приложение требует атомарного выбора исхода, нужно отдельно согласовать переходы состояний (см. I15).

### I04. Два окна гонки и промежуточный park

Производитель P записывает payload, затем ready=true и вызывает unpark(W). Читатель W правильно зарегистрирован и уже запущен; ready не сбрасывается, payload после публикации не меняется. Стрелки ниже обозначают последовательность действий одного потока, а не самостоятельные рёбра HB.

```text
Случай A: W читает ready=false
          P: payload=67 -> ready=true -> unpark(W)
          W: park -> повторная проверка ready

Случай B: W читает ready=false -> park
          P: payload=67 -> ready=true -> unpark(W)
          W: возвращается -> повторная проверка ready
```

В A при отсутствии промежуточного потребления permit следующий целевой park не ждёт разрешения. В B если reader действительно ожидал, unpark позволяет ему продолжить. Если W вернулся раньше (например, spurious), цикл и устойчивый ready защищают от ложного успеха. Условие памяти разбирается отдельно в I07; из одной последовательности вызовов park/unpark HB для payload не следует.

Промежуточный вызов park того же потока может использовать ранний permit:

```text
W: проверка false
P: ready=true -> unpark(W)
W: сторонний вызов, внутри которого park потребляет permit
W: целевой park (permit уже не обещан)
```

Документация класса предупреждает также о косвенном вызове park, например при загрузке классов. Предварительно подготовить необходимые классы полезно, но это не доказательство отсутствия всех промежуточных вызовов. Не добавляйте произвольное логирование, обратные вызовы или блокирующие вспомогательные операции между решением ждать и целевым park. Даже при потере раннего permit timed wait и повторная проверка ограничивают ожидание по собственному бюджету; безусловная гарантия планировщика отсутствует.

Другая гонка — поздняя регистрация reader: producer прочитал waiter=null, установил ready=true и не отправил сигнал; reader регистрируется позднее. Если reader проверял ready **до** регистрации и потом без проверки заснул, сигнал потерян. В одноразовом протоколе можно публиковать устойчивое состояние до чтения зарегистрированного адресата, а reader сначала регистрируется (с корректной синхронизацией), затем перечитывает предикат перед ожиданием. Альтернатива проще: адресат известен и начат до допуска producer. Именно её используем в полном примере, не реализуя очередь ожидающих.

### I05. Почему порядок state → signal важен

Ошибочный порядок даёт допустимый последовательный (SC) сценарий:

```text
P: unpark(W)
W: park возвращается, ready == false
W: снова вызывает park
P: payload = 67; ready = true
   (нового unpark нет)
```

При отсутствии другого сигнала reader может продолжать ждать даже при готовом состоянии. Spurious return допускается, поэтому не утверждаем, что зависание обязательно бесконечно. Timed loop может позже обнаружить готовность, но не исправляет сам порядок уведомления. Даже volatile ready не заменяет сигнал для своевременного возобновления. Сначала публикуется состояние, затем отправляется сигнал на продолжение.

## 3. Память: уведомление не равно публикации

### I06. Plain flag и точная граница API

Документация LockSupport требует использовать volatile или атомарные переменные для управления условием park/unpark. Она оговаривает порядок вызовов относительно обращений к volatile-полям, но не обязательно относительно обычных обращений к памяти. Из этого не следует самостоятельное универсальное synchronizes-with ребро от unpark к park для обычного payload.

Ошибочный аналитический протокол: producer пишет обычные поля payload=67 и ready=true, затем unpark(W), reader читает обычный ready и при true обычный payload. Между этими конфликтующими обращениями нет доказанного HB только из park/unpark. Это data race при отсутствии другого упорядочивания. Даже если в конкретном запуске всё прочиталось правильно, гарантия не получена. Не утверждаем обязательное чтение 0, обязательную невидимость флага или физическое «обновление всех кэшей». См. [JMM](java-memory-model.md) и [VOLATILE](volatile.md).

### I07. Полный одноразовый протокол с volatile

P записывает данные и флаг готовности, W читает их из того же общего объекта. W(...) и R(...) в схеме означают запись и чтение поля; стрелки PO и SW обозначают отношения порядка действий и synchronizes-with соответственно.

```text
P: W(payload=67) --PO--> W(ready=true)
                              |
                              SW (тот же volatile ready)
                              v
W:                      R(ready=true) --PO--> R(payload=67)
```

PO — порядок действий в одном потоке, SW — synchronizes-with. Из этих рёбер транзитивно следует HB от записи payload к чтению. При единственном writer и отсутствии последующих записей чтение payload после наблюдения true получает 67. Unpark используется для возможности продолжить ожидание, не как доказательство этой цепочки. При false/timeout/cancel читать ordinary payload как опубликованный результат нельзя, если нет отдельного HB.

Ниже — полный компонент одноразового протокола, не самостоятельный менеджер потоков. Предпосылки: один управляющий поток-производитель и один читатель, которого он создаёт и запускает. Оба используют один экземпляр OneShotGate. Читатель один раз вызывает awaitResult; управляющий поток передаёт ссылку на его Thread в publish/abort, не допускает повторной публикации и не меняет payload после ready. Объект корректно передан до start. Бюджет положительный, разумного конечного размера; результат чтения controller получает отдельно по корректной публикации/после подтверждённого join.

```java
import java.util.Objects;
import java.util.concurrent.locks.LockSupport;

final class OneShotGate {
    enum Status { READY, CANCELLED, TIMEOUT }
    record Outcome(Status status, int value) {}

    private int payload;
    private volatile boolean ready;
    private volatile boolean aborted;

    void publish(Thread reader, int value) {
        Objects.requireNonNull(reader, "reader");
        payload = value;
        ready = true;
        LockSupport.unpark(reader);
    }

    void abort(Thread reader) {
        Objects.requireNonNull(reader, "reader");
        aborted = true;
        LockSupport.unpark(reader);
    }

    Outcome awaitResult(long started, long budgetNanos) {
        if (budgetNanos <= 0) {
            throw new IllegalArgumentException("positive budget required");
        }
        Thread self = Thread.currentThread();
        for (;;) {
            if (aborted || self.isInterrupted()) {
                return new Outcome(Status.CANCELLED, 0);
            }
            if (ready) {
                return new Outcome(Status.READY, payload);
            }
            long left = budgetNanos - (System.nanoTime() - started);
            if (left <= 0) {
                return new Outcome(Status.TIMEOUT, 0);
            }
            LockSupport.parkNanos(this, left);
        }
    }
}
```

Компонент не проверяет, что передана ссылка именно на нужного читателя, и не запрещает повторный вызов publish; эти условия — часть явно ограниченного протокола, а не свойства LockSupport. При нормальной публикации нет последующего permission gate от producer и нет interrupt как business signal. Abort не устанавливает ready. Значение value=0 при CANCELLED/TIMEOUT не является опубликованным результатом: сначала проверяется status. Возврат READY сам по себе ещё не доказывает termination читателя.

Ошибочный вариант: сначала volatile ready=true, затем payload=67. Даже при SC reader может увидеть true и прочитать начальный 0 до записи67. Ребро SW не включает будущие действия producer. Не пытайтесь воспроизводить слабую память ради подтверждения этого контрпримера.

Обычные AtomicBoolean.get()/set() дают соответствующие volatile memory effects; можно использовать такой флаг вместо volatile boolean. Plain/opaque методы — иные режимы, а CAS полезен для согласованного перехода при конкуренции нескольких участников. Не переносите доказательство на произвольное изменение флага или совместное обновление нескольких полей без нового инварианта; [ATOM](atomics.md).

### I08. Другие HB в тестовом стенде

Управляющий поток запускает читателя, получает от него сигнал о достижении контрольной точки и лишь затем публикует данные. Стрелки обозначают порядок действий внутри каждого потока; межпоточные связи разбираются после схемы.

```text
controller: start(reader)
reader:       checkpoint -> (ожидание по guard)
controller: observe checkpoint -> write payload=67 -> write ready=true -> unpark(reader)
reader:                                read ready=true -> read payload -> report -> termination
controller:                                                                         join успешно
```

Сигнал контрольной точки направлен от читателя W к управляющему потоку **до** записи payload. Start предшествует payload; join и report следуют после целевого чтения W. Эти helper действия не должны сами публиковать payload к W перед целевым чтением. Если controller после записи откроет дополнительную защёлку, а reader сначала успешно дождётся её, она создаст альтернативное HB. Если controller запишет payload до start, start тоже может его публиковать. У JLS есть отдельное SW от interrupt к обнаружению прерывания; нельзя использовать normal interrupt для изоляции target volatile edge. Сходные границы — [LATCH](countdown-latch.md), [THREAD](threads.md), [JMM](java-memory-model.md).

Проверка конкретного результата внутри reader до report/join полезна, но не является доказательством всех разрешённых JMM executions. Доказательство HB выше — API/JLS; диагностика и наблюдаемое значение — другие уровни.

## 4. Interrupt и отмена

### I09. Чтение и очистка флага

park не объявляет checked InterruptedException и сам не очищает interrupt status. При уже установленном interrupt вызов park возвращается без ожидания; прерывание ожидающего позволяет возврат. Не обещаем, что interrupt всегда единственная причина, или какое значение permit осталось после конкурентных событий.

| Метод | Действие |
|---|---|
| t.interrupt() | Запрашивает прерывание t. Не завершает поток автоматически. |
| t.isInterrupted() | Читает статус t, не очищает. |
| Thread.interrupted() | Читает и очищает статус текущего потока. |
| park / timed park | Допускают возврат при interrupt, не бросают checked IE и не очищают его сами. |

Аналитическая последовательность для свежего изолированного worker без повторных внешних interrupt: установить свой флаг, выполнить конечный parkNanos, дважды проверить isInterrupted()==true, затем Thread.interrupted()==true, следующий Thread.interrupted()==false. Это преднамеренная очистка собственного тестового флага. Не делать то же в рабочем controller, где очистка могла бы скрыть настоящую отмену. При pending interrupt без политики выхода цикл повторных park может активно возвращаться и расходовать CPU.

### I10. Выбрать контракт ожидания

В OneShotGate отмена означает CANCELLED с сохранением флага, а не READY. Interrupt и unpark — разные операции, не два способа объявить бизнес-результат. Возврат при установленном флаге не доказывает, что только interrupt его вызвал; не выводим победителя гонки с сигналом, timeout или готовностью, не измеряем остаток permit. Ребро JLS interrupt detection не заменяет предикат готовности.

У высокоуровневого API с прерываемым ожиданием может быть другая договорённость: сознательно вызвать Thread.interrupted(), при true бросить InterruptedException и передать отмену вызывающему. Очистка в таком случае часть документированного контракта, а не неявное свойство класса исключения. Для обёртки с непрерываемым ожиданием можно запомнить обнаруженное прерывание, очистить собственный флаг на время дальнейшего ожидания, а в finally восстановить его через currentThread().interrupt(), если оно было потреблено. Нельзя просто игнорировать interrupt или механически одновременно бросать IE и восстанавливать флаг без оговорки. Выбор зависит от API, полноценный многоразовый синхронизатор с непрерываемым ожиданием здесь не реализуем. См. [THREAD](threads.md) и [LOCK](locks.md).

## 5. Время и диагностика

### I11. Шесть форм park

| Метод | Ожидание |
|---|---|
| park() | Без заданного срока |
| park(Object blocker) | То же, с диагностическим blocker |
| parkNanos(long nanos) | Относительный интервал в наносекундах |
| parkNanos(Object blocker, long nanos) | То же, с blocker |
| parkUntil(long deadline) | Абсолютный срок в миллисекундах от Unix epoch |
| parkUntil(Object blocker, long deadline) | То же, с blocker |

Ни один метод не возвращает код причины. Для обеих форм parkNanos при nanos ≤ 0 вызов не выполняет ожидание (no-op по контракту); при положительном интервале возможен ранний возврат. Для обеих форм parkUntil с уже прошедшим deadline нет основания ждать будущего срока; в примерах берём заведомо прошедшую epoch дату, не делаем выводов о смешанном interrupt/permit/expired случае или точной судьбе permit. Это не минимальная или точная длительность вызова. Untimed park объясняется по API, но не используется для намеренно бесконечного испытания. Blocker не добавляет новое условие и не меняет целевой поток.

### I12. Общий elapsed budget, а не новый timeout после каждого возврата

Для длительности внутри одного процесса используйте `System.nanoTime()` и разность значений, не сравнивайте абсолютные nanoTime как epoch. Например, начальный started и budget=20ms в наносекундах; каждый раз вычисляется left=budget-(System.nanoTime()-started). При конечных умеренных длительностях elapsed subtraction корректно работает и при переходе представления счётчика через границу long. Если left≤0, возвращаем TIMEOUT согласно политике I03; если left>0, вызываем parkNanos(blocker,left). Никогда не заменяем истёкший бюджет на park() без срока. Даже при многих возвратах общий бюджет не обновляется.

parkUntil принимает другое время: абсолютные миллисекунды от epoch, соответствующие currentTimeMillis, а не nanoTime. Изменение wall clock может влиять на абсолютные дедлайны; для elapsed budget оно не нужно. TimeUnit переводит единицы, при переходе к более грубой единице дробная часть отбрасывается, при переполнении преобразования насыщаются. Например, TimeUnit.NANOSECONDS.toMillis(67) равно0, но ожидание join(0) без других параметров означает ожидание без ограничения срока, не «не ждать». При положительном остатке используйте join(Duration.ofNanos(left)) и проверяйте его boolean результат для действительно started потока, либо корректное положительное сочетание millis/nanos; при неположительном остатке не выдавайте новый timeout. Не путать Duration.ZERO с положительным остатком.

Timeout нашего цикла — исход проверок abort/interrupt, ready и elapsed, а не ярлык, который возвращает LockSupport. Нет жёсткой гарантии времени всего вызова с учётом планирования, очистки и вычислений. Не измеряем минимальную задержку для доказательства корректности.

### I13. Blocker как диагностический объект

Blocker обычно обозначает объект, отвечающий за ожидание (например, сам gate). Для него не нужно владеть монитором, park не вызывает Object.wait и не освобождает удерживаемый монитор или Lock. Два разных blocker для одного потока не дают два permit.

`LockSupport.getBlocker(t)` — моментальный снимок blocker последнего ещё не закончившегося соответствующего park или установленного вручную marker; значение может измениться сразу после чтения. Null не доказывает, что поток не ждёт: есть no-blocker overloads, null marker и другие механизмы ожидания. Null в аргументе t вызывает NPE. Даже nonnull — не доказательство физического blocking, очереди, ownership или причинности unpark. Ручная маркировка через setCurrentBlocker (с Java14) относится только к текущему потоку; прежнее значение автоматически не восстанавливается. При ручном управлении очищайте marker в finally.

Фрагмент для собственного диагностического участка (не самостоятельный runnable):

```java
LockSupport.setCurrentBlocker(marker);
try {
    // Собственный ограниченный guarded loop без blocker-overload.
    // При необходимости вызывает parkNanos(positiveRemaining).
} finally {
    LockSupport.setCurrentBlocker(null);
}
```

Marker может быть установлен даже вне park, поэтому его нельзя использовать как handshake. Blocker-overloads предпочтительнее для обычного протокола, где нужна диагностика отдельного вызова. Ни thread dump, ни WAITING/TIMED_WAITING не заменяют подтверждение бизнес-предиката или termination.

## 6. Выбор примитива и пределы расширения

### I14. Не путать разные виды ожидания

| Механизм | Что делает, чего park не даёт сам |
|---|---|
| [Object.wait/notify](monitors.md) | Требуется ownership монитора; wait освобождает этот монитор и вновь захватывает перед возвратом. Notify адресует wait set, не Thread. |
| [Lock/Condition](locks.md) | Lock acquisition даёт контракт владения/освобождения конкретной реализации и эффекты памяти; Condition await освобождает связанный lock и вновь захватывает его по контракту. |
| [Thread.sleep/join](threads.md) | Sleep задерживает текущий поток, не освобождает монитор и не проверяет guard. Join подтверждает termination конкретного запущенного потока при соответствующем результате. |
| [Semaphore](semaphore.md) | Общий счётчик разрешений, acquire/release, отдельное HB. Два release могут увеличить счётчик на два; unpark до потребления не накапливается. |
| [CountDownLatch](countdown-latch.md) | Одноразовое достижение нуля от событий, отдельный HB, не расходует permit у наблюдателя. |
| [CyclicBarrier/Phaser](barriers.md) | Учёт поколений/фаз и обязательств участников, координация и собственные условия успешного HB. |
| LockSupport | Возможность приостановить текущий поток и разрешить конкретному потоку продолжить; guard, publication, ownership и учёт обязанностей проектирует вызывающий. |

Если waiter вызывает park, удерживая guard, который producer обязан захватить перед установкой ready, producer может не суметь выполнить сигнал. Сам park не освобождает guard и не reacquire его. Это возможный цикл зависимостей, не повод запускать намеренный hang. Для прикладной работы предпочтительны готовые механизмы с подходящим контрактом.

### I15. Несколько producers/waiters — другой протокол

OneShotGate не годится автоматически для многократных событий, нескольких writers или очереди readers. Два producer могут одновременно менять payload; volatile ready не сделает переходы состояния единым атомарным commit. Несколько уведомлений одному потоку до потребления не означают несколько событий. Unpark неверного reader может позволить продолжение чужого ожидания, оставив нужный reader без сигнала. Нужен атомарный учёт состояний/обязательств и выбор адресата, часто готовая очередь, Semaphore, Condition или другой synchronizer. Для смены поколений требуется новый протокол, не простое обнуление ready. Пример FIFO lock в документации LockSupport строит собственную очередь; FIFO не является обещанием park/unpark.

Не выводим fairness, точный порядок возвратов, физическое блокирование, latency или throughput из permit model. LockSupport принимает Thread; runnable здесь только platform threads, выводов о carrier/pinning нет; границы Java21 рассмотрены в [CON-VIRTUAL](virtual-threads.md). AQS/Unsafe, реализация native park, очереди ОС, layout и fence mapping за рамками статьи, новых I/implementation assertions нет. Thread dump полезен для поиска места ожидания, но сам по себе не доказывает deadlock или расход permit; см. [диагностику нарушений прогресса](failures.md).

## 7. Практика, проверяемые утверждения и очистка

По [принятому плану](../../docs/plans/CON-PARK.md) интегрирован [один runner с инструкцией запуска](../../examples/concurrency/lock-support/README.md): R01–05 — пять групп, H01–06 — отдельные silent helper controls.

- R01: actual started worker, volatile intent; controller вызывает unpark(worker) дважды, затем разрешает целевой bounded parkNanos отдельной staging phase. Bounded spin с onSpinWait только до разрешения/abort, без намеренного промежуточного park. Проверяются порядок вызовов, возврат и termination, не расход permit, физический blocking или минимальная задержка. Inbound helper HB намеренно присутствует, не evidence R02.
- R02: читатель сообщает о достижении контрольной точки до записи payload. Управляющий поток вызывает unpark при ready=false до своего ожидания falseAck. Независимо читатель после возврата из целевого park повторно обнаруживает false и отправляет falseAck; эта отправка могла произойти ещё до unpark (например, после истечения slice). Порядок вызовов контроллера не задаёт ребра unpark → falseAck. Нельзя приписывать эту проверку конкретному unpark: возможен также ложный возврат (spurious return) или истечение конечного интервала ожидания. Только после подтверждения управляющий поток записывает payload=67, затем volatile ready=true и вызывает unpark(reader). Читатель получает 67 после наблюдения true, до отчёта и join, без дополнительного входящего сигнала синхронизации или штатного interrupt после записи payload. Проверяются два отдельных факта: сигнал при false и повторная проверка false до публикации payload, затем успешное чтение 67.
- R03: свежий isolated self-preinterrupted worker, конечный положительный parkNanos, isInterrupted дважды true, intentional Thread.interrupted true и затем false при отсутствии повторного interrupt. Не устанавливать второй permit или выводить причину возврата, untimed отдельно не запускается.
- R04: false predicate, controller interrupt после intent, observed CANCELLED с сохранённым флагом и без business action; может обнаружиться до или во время park, actual blocking не утверждается. Отдельная actual abort fixture: abort до wake, ready=false, прекращение цикла без фиктивной готовности, termination.
- R05: isolated unpark(null), parkNanos(0/-67) обе формы, известный past epoch deadline обе формы parkUntil, getBlocker(null) NPE. Отдельный false predicate 20ms target timeout в пределах общего бюджета, positive remaining перед каждым park, проверка собственного TIMEOUT outcome без minimum/exact elapsed и без наблюдения nonnull blocker как обязательного теста.

Пять согласованных stdout labels в эталонном fixture: R01 early-order=true; R02 payload=67 false-recheck=true; R03 interrupt-preserved=true cleared=true; R04 cancelled=true business=false; R05 timeout=true boundary-controls=true. Три свежих JVM, пять строк в каждом — не 15 JUnit tests. Не выводим причину возврата по результату и не пытаемся заставить JVM вернуть слабое значение или реально зависнуть.

На каждый независимый Scope выделяется общий бюджет работы **8 с** и отдельный общий бюджет очистки **3 с**, а не отдельное время для каждого потока. Регистрировать перед start, удалить запись при start failure; не присоединять NEW как завершившего работу. Различать intent, actual call, возврат, предикат, business outcome и termination. При failure установить abort до открытия разрешающих gates, unpark/interrupt реально начатых участников; не выставлять ready или success для завершения стенда. Все worker loops, включая staging spin, проверяют abort/interrupt и конечный остаток. После нормального исхода и на abort нужно подтвердить реальное termination bounded join, не join(0). Failure slots читать только после независимого HB, например подтверждённого join; primary сохранять по identity и отдельные вторичные ошибки присоединять once, не самоподавление. В R1-контролях Scope связывает собственный запрос с конкретным участником и точным IE из контролируемого закрытого ожидания; отдельно сохраняет ранее полученный независимый IE и IE с неизвестной принадлежностью. Это относится к обвязке, не устанавливает причину произвольного park return. Guard outcomes ABORT/CANCELLED остаются отдельной политикой выбора по наблюдаемому состоянию, а не доказательством причинности по одному флагу.

Контроллер проверяет pending interrupt до/после checkpoint или join, даже если цель уже terminated и метод не бросил IE. Cleanup может сознательно собрать/очистить флаг для ограниченных joins, продолжить при IE в пределах остатка, сохранить поздний interrupt и восстановить флаг перед выходом; прерывание не маскируется как PASS. H01 — установленный флаг прерывания перед контрольной точкой; H02 — флаг перед повторным join завершённого потока; H03 — прерывание установлено на входе в очистку при живом участнике (не доказательство прерывания внутри заблокированного join); H04 — управляемое позднее прерывание после последних join, отдельно от первичной ошибки; H05 — независимая ошибка дочернего потока при наличии первичной ошибки контроллера, вторичная ошибка добавляется ровно один раз; H06 — отмена на этапе подготовки без разрешения на целевой park, подтверждение отсутствия его вызова и завершения потока. Условия инъекции должны быть контролируемыми, без forced race winner. Внешний watchdog означает FAIL, не обещает termination произвольного дефектного кода. Не использовать sleep, polling Thread.State/getBlocker или точный elapsed как доказательство очереди.

### Уже принятые материалы

- E01 [THREAD](threads.md), [runner](../../examples/concurrency/thread-lifecycle/README.md) — interrupt, intent и termination.
- E02 [JMM](java-memory-model.md), [RACE runner](../../examples/concurrency/race-conditions/README.md) — helper HB и аналитические SC witnesses.
- E03 [MONITOR](monitors.md), [runner](../../examples/concurrency/monitors/README.md) — guard loop и bounded wait, отличие от освобождения монитора.
- E04 [LOCK](locks.md), [runner](../../examples/concurrency/locks/README.md) — ownership, Condition и cleanup.
- E05 [LATCH](countdown-latch.md), [runner](../../examples/concurrency/latch/README.md) — gates, actual outcome и termination, отдельные HB.
- E06 [BARRIER](barriers.md), [runner](../../examples/concurrency/barriers/README.md) — shared budgets, abort и helper controls.
- E07 [SEM](semaphore.md), [EX-CON-SEM-01](../../exercises/concurrency/semaphore-limited-service/README.md), [legacy queue test](../../labs/concurrency/src/test/java/labs/concurrency/BoundedBlockingQueueTest.java) — intent vs actual admission, не новый exercise.
- E08 [ATOM runner](../../examples/concurrency/atomics/README.md), [RWLOCK runner](../../examples/concurrency/rwlocks/README.md), [Java-build](../../.github/workflows/java-build.yml) — finite API controls и интеграция отдельного verify step.

Не утверждаем отсутствие косвенных park в этих JDK-вызовах. Не дублируем их runner. Подробности см. в [CON-QUEUE](blocking-queues.md), [CON-EXEC](executors.md), [CON-FUTURE](futures.md), [CON-FORKJOIN](fork-join.md), [CON-TLOCAL](thread-local.md), [CON-VIRTUAL](virtual-threads.md) и [CON-FAILURES](failures.md); здесь только контракт LockSupport и выбранные проверки.

## Источники и пределы

A — нормативные Java SE21: [LockSupport](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/LockSupport.html), class permit/volatile ordering/sample, unpark, все шесть park overloads, getBlocker/setCurrentBlocker; [JLS §17.2–3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html#jls-17.2), [§17.4.4–5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html#jls-17.4.4); [Thread](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Thread.html), interrupt/isInterrupted/interrupted, start/join/onSpinWait; [InterruptedException](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/InterruptedException.html); [System.nanoTime](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/System.html#nanoTime()), [TimeUnit](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/TimeUnit.html), [AtomicBoolean](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicBoolean.html), [Object](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Object.html), [Lock](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/Lock.html), [Condition](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/Condition.html), [Semaphore](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Semaphore.html), [CountDownLatch](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/CountDownLatch.html). Точные loci и ограничения в [G1 §2](../../docs/plans/CON-PARK.md).

B — [Baeldung WAITING (parking)](https://www.baeldung.com/java-lang-thread-state-waiting-parking), §§2.3/3.1–3.3/4: объяснение wait/park и диагностики, но не обещание actual blocking или «refresh all variables». Не использовать sleep для подтверждения порядка.

C — [Baeldung concurrency questions](https://www.baeldung.com/java-concurrency-interview-questions) Q15–16 (соседние wait/deadlock), [Chernyshov index](https://github.com/ViacheslavChernyshov/java-interview-questions-and-answers/blob/master/eng/README.md) Q291–301 (только индекс), [Teamlead](https://github.com/teamlead/java-interview-questions) Multithreading (смежные вопросы). Прямой [Withoutbook Q20](https://www.withoutbook.com/InterviewQuestionList.php?dl=Top&s=Java+Concurrency+Interview+Questions+and+Answers&tech=227) не даёт полного guard/HB контракта. [alxkm Q41](https://github.com/alxkm/java-concurrency-interview) проверен в G1 через [доступную копию](https://gh.poscat.moe/alxkm/java-concurrency-interview), ревизия не установлена: ordering depends on started target/no intervening consumption/correct guard. [Mishra Q27](https://medium.com/@anjalimishraa17/java-interview-questions-part-3-advanced-top-50-must-know-q-a-d4f80ed1e278) от 24.05.2026 — только поисковый фрагмент за paywall, не полный источник; park не защищён от spurious returns. C — выборка вопросов, не норма и не доказательство частотности. Новых I claims нет; полный аудит источников не заявляется.

## Самопроверка

1. Почему два unpark не создают два прохода park? Чей permit?
2. Когда ранний unpark сохраняет гарантию? Что если reader ещё не started?
3. Почему после возврата park нельзя сразу выполнять business action?
4. Где HB для ordinary payload? Что не так с plain flag и ready перед payload?
5. Почему interrupt не обязан означать успешную публикацию? Кто очищает флаг?
6. Чем parkNanos отличается от parkUntil, и почему timeout проверяется заново?
7. Что означает null blocker? Освобождает ли park монитор?
8. Как подтвердить отмену и termination, не выдавая intent за actual waiting?

## Карта PK01–45

I01–15 — аналитические случаи, E01–08 — принятые материалы. R01–05/H01–06 — интегрированные проверки; фактические результаты фиксируются в отчёте на точный HEAD. N0/newExercise0. [Точные источники G1](../../docs/plans/CON-PARK.md).

| ID | P | Раздел | I | Источник G1 | R/E/H |
|---|---|---|---|---|---|
| PK01 | P0 | 1 | I01 | A-P; C-W/A | — |
| PK02 | P0 | 1 | I01 | A-P | — |
| PK03 | P0 | 1 | I01 | A-P; C-A | R01 |
| PK04 | P0 | 1 | I01 | A-P; C-A/M | R01 (ordering only) |
| PK05 | P0 | 1 | I01 | A-P; C-A | — |
| PK06 | P0 | 1 | I02 | A-P; C-A/M | R01,R05 |
| PK07 | P0 | 1 | I02 | A-P | — |
| PK08 | P0 | 2 | I03 | A-P; C-A/M | R02 |
| PK09 | P0 | 1 | I02 | A-P; A-T; C-A | — |
| PK10 | P0 | 2 | I03 | A-P | R02 |
| PK11 | P0 | 2 | I04 | A-P/A-J | R01,R02 |
| PK12 | P0 | 2 | I04 | A-P class | — |
| PK13 | P0 | 2 | I05 | A-P/A-J | — |
| PK14 | P0 | 3 | I06 | A-P/A-J | — |
| PK15 | P0 | 3 | I06 | A-P class; A-J | — |
| PK16 | P0 | 3 | I07 | A-J/A-P | R02 |
| PK17 | P0 | 3 | I07 | A-J | — |
| PK18 | P1 | 3 | I07 | A-AB/A-J; C-C | E08 |
| PK19 | P0 | 3 | I08 | A-J/A-C/A-T | R02,E01,E02,E05 |
| PK20 | P0 | 4 | I09 | A-P/A-T/A-E | R03 |
| PK21 | P0 | 4 | I09 | A-P/A-T | R03 |
| PK22 | P0 | 4 | I09 | A-T; A-P sample | R03 |
| PK23 | P0 | 4 | I10 | A-P/A-J/A-T | R04 |
| PK24 | P0 | 4 | I10 | A-P sample/A-T/A-E | R04 |
| PK25 | P0 | 5 | I11 | A-P/A-S | R05 |
| PK26 | P0 | 5 | I11 | A-P | R05 |
| PK27 | P0 | 5 | I11 | A-P/A-S | R05 |
| PK28 | P0 | 5 | I12 | A-P/A-S | R05 |
| PK29 | P0 | 5 | I12 | A-S | R05 |
| PK30 | P1 | 5 | I12 | A-S/A-T | E06 |
| PK31 | P0 | 5 | I13 | A-P/A-O | — |
| PK32 | P1 | 5 | I13 | A-P | R05 |
| PK33 | P1 | 5 | I13 | A-P L137–144 | — |
| PK34 | P0 | 6 | I14 | A-P/A-O/A-J; C-B | E03 |
| PK35 | P0 | 6 | I14 | A-T/A-P | E01 |
| PK36 | P0 | 6 | I14 | A-L/A-P; C-C | E04 |
| PK37 | P0 | 6 | I14 | A-C/A-P | E07 |
| PK38 | P0 | 6 | I14 | A-C/A-P; accepted BARRIER | E05,E06 |
| PK39 | P0 | 2 | I04 | A-P sample/A-J | R02 |
| PK40 | P1 | 6 | I15 | A-P sample/A-AB | — |
| PK41 | P0 | 6–7 | I15 | A-P/A-T; B-P/C-A | R01–05 |
| PK42 | P0 | 7 | I03,I10 | A-P/A-T/A-J; E03–E07 | R04,H01–06 |
| PK43 | P2 | 6–7 | I15 | A-P/A-T | — |
| PK44 | P2 | 6 | I15 | A-P sample; C-A/M | — |
| PK45 | P2 | 5–7 | I13,I15 | A-P; B-P/C-A | — |
