# ThreadLocal: контекст потока, очистка и удержание памяти

Java SE 21. ThreadLocal позволяет хранить значение, связанное с текущим потоком, без передачи этого значения через каждый аргумент метода. Например, несколько методов, выполняемых в рамках одного синхронного запроса, могут обращаться к идентификатору запроса через общий ключ.

**Локальность значения по потоку не означает локальность по задаче.** Один поток пула может обработать множество запросов. Если первый запрос оставил значение, второй запрос на том же потоке может получить чужой контекст. Кроме того, отдельные привязки не делают сами объекты независимыми или потокобезопасными.

Предпосылки: [потоки](threads.md), [JMM](java-memory-model.md), [ExecutorService](executors.md), [Future и CompletableFuture](futures.md), [Fork/Join](fork-join.md), [неизменяемость](../01-java-core/immutability.md). Рассматриваем платформенные потоки Java 21, обычные ключи ThreadLocal и InheritableThreadLocal. Примеры используют синтетические идентификаторы A/B/W/67, не данные реальных пользователей. В коротких Java-фрагментах предполагаются необходимые импорты java.util.concurrent.*, java.util.concurrent.atomic.AtomicInteger; фрагменты с существующим executor требуют отдельного владельца пула.

## 1. Модель ассоциации и инициализация

### I01. Один ключ, разные потоки

Объект ThreadLocal<T> — ключ доступа к значению текущего Thread. Мысленно можно представить функцию от пары (Thread, экземпляр ThreadLocal) к соответствующему значению. Это абстрактная модель, не утверждение о внутренней структуре всех реализаций Java.

| Текущий поток | Ключ K1 | Ключ K2 |
|---|---|---|
| T1 | 67 | 7 |
| T2 | 9 | 3 |

Если T1 выполняет K1.set(68), T2 продолжает иметь собственное значение K1=9. K2 также не меняется. Thread.currentThread() позволяет установить фактическую идентичность участника; имя потока может повторяться, оно не является ключом ассоциации.

Часто ключ объявляют как private static final ThreadLocal<Context> CONTEXT. static позволяет использовать один стабильный экземпляр ключа из разных вызовов, final запрещает переназначить ссылку. Значение при этом остаётся индивидуальным для каждого потока. Нестатический ключ тоже допустим: каждый экземпляр владельца может иметь свой набор ассоциаций. Ни static, ни final сами по себе не создают утечку и не решают проблему очистки. Важно, сколько времени живёт значение, кто владеет ключом и где заканчивается логическая работа.

### I02. Когда вызывается initialValue

| Действие | Эффект для текущего потока |
|---|---|
| new ThreadLocal<T>() | Создаёт ключ, но не вычисляет initialValue для всех потоков. |
| get() без ассоциации | Вызывает initialValue и устанавливает возвращённое значение (по умолчанию null). |
| set(v) | Устанавливает v; set до первого get позволяет не вызывать initializer. |
| set(null) | Устанавливает значение null, не удаляет ассоциацию. |
| remove() | Удаляет ассоциацию; следующий get снова инициализирует, если не было set. |

ThreadLocal.withInitial(Supplier) появился в Java 8. Supplier вычисляется лениво для конкретного потока, а не при создании ключа; null supplier недопустим (NullPointerException). Сам supplier может вернуть null или ссылку на общий объект: новый объект на каждый вызов не гарантируется. remove появился в Java 1.5.

Изолированное наблюдение на текущем потоке с двумя ключами; другие участники не используют эти экземпляры:

```java
AtomicInteger calls = new AtomicInteger();
ThreadLocal<Integer> key = ThreadLocal.withInitial(() -> {
    calls.incrementAndGet();
    return 67;
});
ThreadLocal<Integer> beforeGet = ThreadLocal.withInitial(() -> {
    calls.incrementAndGet();
    return 7;
});
try {
    if (calls.get() != 0 || key.get() != 67 || key.get() != 67
            || calls.get() != 1) {
        throw new AssertionError();
    }
    key.set(null);
    if (key.get() != null || calls.get() != 1) {
        throw new AssertionError();
    }
    key.remove();
    if (key.get() != 67 || calls.get() != 2) {
        throw new AssertionError();
    }
    beforeGet.set(9);
    key.remove();
    key.set(3);
    if (beforeGet.get() != 9 || key.get() != 3 || calls.get() != 2) {
        throw new AssertionError();
    }
} finally {
    key.remove();
    beforeGet.remove();
}
```

В R01 такой порядок дополнительно проверяется на реальных независимых потоках с собственными результатами и счётчиками. Здесь нет измерения объёма памяти.

### I03. null — не способ обнаружить отсутствие привязки

Публичный ThreadLocal API не предоставляет isPresent, peek или перечисление всех ключей потока. get способен вызвать пользовательский initializer, установить значение и даже выбросить ошибку initializer; это не чтение без побочного эффекта. При default initialValue, равном null, результат null может означать как только что выполненную инициализацию, так и ранее установленный null. Удаление и set(null) различаются наблюдаемым поведением при следующем get, как показал счётчик.

remove у стандартного ThreadLocal действует только на пару «текущий поток — этот ключ». Повторное remove без новой установки безвредно. Если выполнить remove, затем get, можно снова создать ассоциацию; проверка после remove сама требует учёта. В примерах с собственными ключами такой контрольный get также завершается remove. Не проверяем сырое состояние чужой внутренней таблицы.

## 2. Объектная модель и переиспользование потоков

### I04. Два локальных значения могут ссылаться на один объект

Предположим, оба участника получили безопасно опубликованный Holder и сделали key.set(holder). Теперь у них две независимые привязки к одному Holder. Изменение ссылки в одной привязке не меняет другую; изменение holder.count, напротив, затрагивает общий объект.

```mermaid
flowchart LR
    A["Поток T1: ключ K"] --> H["Один Holder"]
    B["Поток T2: ключ K"] --> H
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef shared fill:#fef3c7,stroke:#b45309,color:#78350d,font-size:13px;
    class A,B initial;
    class H shared;
```

Стрелки здесь означают ссылки на объект, не HB. В контролируемом R01 оба фактических потока сохраняют одну ссылку и наблюдают её идентичность без конкурентной записи. Если же оба выполнят holder.count++, чтение и запись одного поля могут конфликтовать; отдельные локальные слоты не исключают потерю обновления. Не запускаем намеренную гонку ради получения определённого результата.

ThreadLocal не является способом хранения произвольного объекта «на стеке» и не гарантирует, что объект недоступен другим участникам. Для thread confinement нужно действительно не передавать изменяемый объект наружу. При передаче между потоками нужна корректная публикация (например, Thread.start, submit через ExecutorService, соответствующий успешный get или подтверждённый join потока в нужном направлении). ThreadLocal сам по себе не создаёт общего межпоточного HB. Поздние несинхронизированные изменения общего объекта не защищены тем, что он был когда-то опубликован. См. [JMM](java-memory-model.md) и [неизменяемость](../01-java-core/immutability.md).

### I05. Почему возникает contamination в пуле

Задача (logical request) имеет начало и конец, а worker может жить дольше неё. Рассмотрим prestarted single-worker ThreadPoolExecutor с AbortPolicy, общий ключ, default initialValue=null и последовательную подачу:

| Событие | Текущий поток | Ассоциация key |
|---|---|---|
| A устанавливает 67 и возвращает результат без remove | worker W | 67 |
| Контроллер устанавливает собственное значение и вызывает remove | controller | Ассоциация контроллера удалена; у W по-прежнему 67 |
| B читает key.get() до установки своего контекста | тот же W | 67 |
| B выполняет remove в своём finally | W | Ассоциация W удалена |

Здесь A намеренно неправильная учебная задача. B проверяет наблюдаемый факт и очищает свой слот на исполняющем потоке. Сначала владелец подтверждает actual Thread W и нормальный результат A, затем B. Имя потока, размер пула, отсутствие ошибки или одинаковые результаты не заменяют проверки идентичности. Обычный пул может заменить worker; не утверждаем, что любые две подачи исполняются одним потоком. Для отдельного теста R02 проверяем это условие на каждой подаче.

Ошибочный контекст возможен даже при строго последовательном исполнении: здесь не нужен data race и вообще не нужен GC. Это нарушение границы запроса, а не само по себе доказательство heap leak. На практике идентификатор, оставшийся от чужого запроса, может привести к неправильной маршрутизации, логированию или применению контекста доступа. Не делаем выводов о конкретном framework без его собственного контракта.

## 3. Владение привязкой и очистка

### I06. Собственная верхнеуровневая граница

Когда задача владеет ключом и на входе по политике не должна сохранять прежнюю привязку, она устанавливает контекст и обязательно удаляет его в finally **в своём теле**:

```java
ThreadLocal<String> request = new ThreadLocal<>();
Runnable owned = () -> {
    try {
        request.set("A");
        if (!"A".equals(request.get())) {
            throw new AssertionError();
        }
    } finally {
        request.remove();
    }
};
owned.run(); // короткий синхронный вызов на текущем потоке
try {
    if (request.get() != null) {
        throw new AssertionError();
    }
} finally {
    request.remove(); // убираем и привязку от проверочного get
}
```

Это самостоятельный прямой вызов; в приложении такую же границу размещают внутри реально исполняемой задачи. Неправильно поставить finally вокруг pool.submit в контроллере и ожидать, что request.remove очистит worker. Он очистит только свой слот, даже если затем выполнит get у полученного Future.

При submit исключение задачи обычно сохраняется в Future. Ошибка не обязана завершать worker и не очищает его контекст автоматически. В R02 после реального броска sentinel внутри owned try/finally наблюдают ExecutionException с причиной sentinel, а затем проверяют отсутствие старого значения на том же фактическом worker. Нельзя считать корректной очисткой исчезновение значения из-за замены потока. Проверка при нормальном исходе тоже нужна. Future.cancel или TimeoutException контроллера не означает, что worker уже дошёл до finally: при отмене нужно отдельно наблюдать фактический выход тела.

В существующем [LimitedServiceTest](../../exercises/concurrency/semaphore-limited-service/src/test/java/edu/labs/semaphore/LimitedServiceTest.java) метод Fixture.start устанавливает current в реально выполняющем дочернем потоке и вызывает current.remove в finally; Fixture.execute читает current при синхронном вызове gateway. Это реальный ранее используемый шаблон очистки (не демонстрация повторного использования worker). Нет основания переписывать SEM в этой теме.

### I07. Вложенная область: restore вместо безусловного remove

Если вложенная операция временно заменяет чужую привязку A на B, ей необходимо вернуть A, в том числе при исключении. Безусловный remove уничтожил бы контекст внешней операции. Для произвольного raw ThreadLocal невозможно прозрачно сохранить различие между физически отсутствующей привязкой и присутствующим null с помощью одного get.

Поэтому введём **собственный** протокол: ключ приватный, обычный raw null означает логическое отсутствие, ненулевой immutable Binding содержит значение, которое само может быть null. Только методы этого владельца записывают ключ; raw set(null) запрещён. Логическая модель не утверждает, что после get, вернувшего null, физически отсутствует запись в таблице.

```java
final class RequestContext {
    record Binding(String value) {}

    private final ThreadLocal<Binding> slot = new ThreadLocal<>();

    Binding current() {
        return slot.get();
    }

    Binding capture() {
        Binding value = slot.get();
        if (value == null) {
            slot.remove(); // логически отсутствующая собственная привязка
        }
        return value;
    }

    private void install(Binding value) {
        if (value == null) {
            slot.remove();
        } else {
            slot.set(value);
        }
    }

    void with(Binding value, Runnable body) {
        Binding previous = slot.get();
        try {
            install(value);
            body.run();
        } finally {
            install(previous);
        }
    }

    Runnable wrap(Runnable body) {
        Binding snapshot = capture();
        return () -> with(snapshot, body);
    }

    void clearOwned() {
        slot.remove();
    }
}
```

with выполняет body синхронно и восстанавливает предыдущую привязку на том же потоке. Здесь нет cross-thread close, произвольных чужих ключей или обещания сохранить физическое отсутствие raw null. Если логически прежней привязки не было, finally делает remove. Захваченная Binding неизменяема, её поле String тоже неизменяемо. Это маленький пример протокола, не универсальная библиотека контекста.

Следующий локальный контроль использует только один поток и два вложенных scope, включая present-null. При ошибке проверяем исходное исключение и возвращённую внешнюю привязку.

```java
RequestContext ctx = new RequestContext();
RequestContext.Binding outer = new RequestContext.Binding("A");
RuntimeException sentinel = new IllegalStateException("inner");
try {
    ctx.with(outer, () -> {
        ctx.with(new RequestContext.Binding("B"), () -> {
            if (!"B".equals(ctx.current().value())) {
                throw new AssertionError();
            }
        });
        if (ctx.current() != outer) {
            throw new AssertionError();
        }
        ctx.with(new RequestContext.Binding(null), () -> {
            try {
                ctx.with(new RequestContext.Binding("B"), () -> {
                    throw sentinel;
                });
                throw new AssertionError("missing failure");
            } catch (RuntimeException ex) {
                if (ex != sentinel || ctx.current() == null
                        || ctx.current().value() != null) {
                    throw new AssertionError(ex);
                }
            }
        });
        if (ctx.current() != outer) {
            throw new AssertionError();
        }
    });
    if (ctx.current() != null) {
        throw new AssertionError();
    }
} finally {
    ctx.clearOwned();
}
```

Внешний владелец отвечает за окончательное удаление. Внутренний scope только восстанавливает, а не решает за владельца, когда его работа закончилась. Если нужен другой контракт, например запрет вложенности, это должно быть явное ограничение, а не следствие ThreadLocal API.

### I08. Можно ли очистить всё в afterExecute

ThreadPoolExecutor.beforeExecute/afterExecute вызываются на пути исполнения worker и могут использоваться для обслуживания **известных принадлежащих** контекстов этого пула. Но afterExecute:

- не вызывается для обычной работы CallerRunsPolicy в вызывающем потоке;
- не знает произвольные ключи других библиотек, не предоставляет их публичного перечисления;
- может удалить нужный внешний контекст при неверном выборе границы;
- при submit может получить null вместо Throwable, хотя Future завершился ошибкой.

Поэтому hook не является универсальной гарантией очистки. Для owned top-level boundary допустим явный remove известных ключей, для заимствованного scope требуется restore. Сам hook тоже не должен произвольно блокироваться или выбрасывать ошибку. См. [EXEC](executors.md). Не делаем утверждения, что любой framework MDC, transaction или security context реализован именно этим способом.

## 4. Явная передача контекста

### I09. Момент capture, установка и восстановление

Обычный ThreadLocal не переносит значения от submitter к worker. Если нужно передать контекст задачи, необходимо выбрать момент capture, безопасно опубликовать snapshot, установить его внутри фактического callback и восстановить прежнее значение после callback.

| Момент | Контроллер | Worker |
|---|---|---|
| До подачи | A; создаёт wrapper с immutable snapshot A | W (собственный baseline) |
| Подача; worker ещё занят отдельной задачей | Контроллер меняет свой контекст на B | W |
| Исполнение wrapper | B | Сохраняет W, устанавливает A, выполняет body |
| Выход body (нормально/с ошибкой) | B | finally восстанавливает W |
| Завершение fixture | Собственный контекст очищается | Реальная последующая owned задача проверяет W и удаляет |

В R03 задержка фактического запуска контролируется реальным bounded разрешением, а не sleep или догадкой о scheduler. Снимок передаётся по обычным гарантиям publication через submit. Не копируем весь набор raw ThreadLocal, а выбираем конкретный известный ключ и immutable данные. Для изменяемого snapshot нужен корректно синхронизированный copy и отсутствие последующих несогласованных изменений. Снимок не обязательно глубокая копия и не подтверждение актуальности прав доступа к моменту выполнения.

No-context также требует явной политики: если capture вернул логическое отсутствие, with временно удаляет W, не передаёт W случайно задаче, а затем возвращает W. Скопированный present-null, напротив, остаётся присутствующей Binding(null). В учебном сценарии W намеренно оставлен как synthetic baseline отдельной задачей владельца, а не рекомендованный постоянно живущий контекст запроса.

Пример wrap из I07 использует момент вызова wrap, который должен быть до submit. Короткий контроль с direct executor показывает, почему restore важен даже без другого потока:

```java
RequestContext ctx = new RequestContext();
Executor direct = Runnable::run;
try {
    ctx.with(new RequestContext.Binding("A"), () -> {
        Runnable captured = ctx.wrap(() -> {
            if (!"A".equals(ctx.current().value())) {
                throw new AssertionError();
            }
        });
        ctx.with(new RequestContext.Binding("B"), () -> {
            direct.execute(captured);
            if (!"B".equals(ctx.current().value())) {
                throw new AssertionError();
            }
        });
        if (!"A".equals(ctx.current().value())) {
            throw new AssertionError();
        }
    });
    if (ctx.current() != null) {
        throw new AssertionError();
    }
} finally {
    ctx.clearOwned();
}
```

Это исполнение на вызывающем потоке и проверка значения A после capture; отдельное реальное исполнение на worker с baseline W входит в R03.

### I10. Отказ, CallerRuns и отмена

В случае direct executor или CallerRunsPolicy тело может выполняться на submitter. Именно поэтому wrapper не должен после работы безусловно удалять чужой B. Async в названии API не обещает новый поток (см. [FUTURE](futures.md)). Restore привязан к фактическому выполнению, а не к имени метода подачи.

Если AbortPolicy отклонил задачу до входа в callback, его install и finally не выполнялись. У контроллера должна сохраниться собственная привязка, у callback — ноль фактических входов/установок/очисток. Snapshot может остаться достижимым, пока живёт wrapper, очередь или внешняя ссылка; это отдельный вопрос владения. Не надо запускать отклонённую/never-started задачу только ради очистки, которой не было необходимости делать.

При отмене уже начатой задачи finally должен выполняться на фактическом actor, когда тело реально выходит. CF.cancel не обязан прерывать supplier, а обычная отмена Future может лишь запросить прерывание. Если задача так и не вышла, нельзя обещать, что контекст очищен. Отказ, отменённый handle, работа тела и termination различны.

### I11. CompletableFuture и parallel stream

Non-async продолжение CF может исполняться в потоке, завершающем источник, или другом допустимом вызывающем completion-метод. Async без явного executor использует default facility; explicit executor подчиняется своему контракту. Ни одна из этих форм не обещает неявную передачу произвольных ThreadLocal.

Если по договорённости context должен быть захвачен при регистрации продолжения, выполняют capture **до** регистрации. Например, контроллер с A захватывает Binding, регистрирует на pending root callback, использующий with(snapshot, body), затем меняет свой контекст на B и завершает root. Явный принадлежащий executor выполняет continuation на W, внутри которой доступно A, после выхода снова W. В R03 проверяется фактическая идентичность потока и результат callback, отдельно от результата stage. При исключении выполняется тот же finally. Для функций с возвращаемым значением нужен аналогичный scoped метод, возвращающий T с restore в finally; не превращаем ошибку в обычное значение.

Если обернуть только Executor.execute так, что capture происходит при его вызове, можно захватить B из потока, который завершает source, а не A автора регистрации. Такая семантика допустима лишь если она явно выбрана. Каждый зависимый stage имеет собственную границу регистрации/исполнения; не предполагаем автоматическое наследование wrapper по всей цепочке. Отказ explicit executor следует учитывать по контракту конкретного API и момента подачи, не обещая единый момент REE для всех методов CF.

У parallel stream нет гарантии, что даже операции над одним элементом выполняются в одном потоке; часть callback может быть оптимизирована. Поэтому схема «set в map, get в filter/forEach» не задаёт надёжный перенос контекста. Вместо этого передавайте неизменяемый контекст как явный параметр либо часть входных данных чистой функции. См. [Stream advanced](../01-java-core/stream-advanced.md) и [Fork/Join](fork-join.md). Не измеряем ненадёжность на намеренно гоняющейся программе и не перенастраиваем commonPool.

## 5. InheritableThreadLocal: наследование при создании Thread

### I12. Создание не равно запуску

InheritableThreadLocal<T> расширяет ThreadLocal. При создании дочернего потока с разрешённым наследованием его начальные inheritable значения вычисляются из соответствующих привязок конструктора. Обычные ThreadLocal не наследуются. Метод childValue выполняется в создающем потоке до запуска ребёнка; по умолчанию возвращает ту же ссылку, а не глубокую копию.

| Действие родителя | Родитель ITL | Дочерний ITL |
|---|---|---|
| Установить A | A | Ребёнка ещё нет |
| Создать unstarted Thread | A | Начальное значение A |
| Поменять на B | B | A |
| Запустить child | B | A (если child сам не менял) |

Пример использует неизменяемую строку. Изменение привязки ребёнка не переписывает привязку родителя. Если значением был общий mutable Holder, default childValue возвращает тот же объект; возможная гонка на его полях не устраняется наследованием. Можно переопределить childValue, вычислить новое неизменяемое значение или выполнить согласованную копию. Например:

```java
InheritableThreadLocal<String> transformed =
        new InheritableThreadLocal<>() {
            @Override
            protected String childValue(String parentValue) {
                return parentValue == null ? null : parentValue + "-child";
            }
        };
```

При создании child под A он получит A-child. Это определение ключа, а не запуск потока; actual parent identity и вызов метода проверяются в R04. Если исходное значение изменяется другими потоками, сама операция копирования не становится автоматически безопасной. Не обещаем вызов initializer у ребёнка при наличии унаследованной привязки; childValue и initialValue — разные методы.

### I13. Пул и отключение наследования

У Thread.Builder (Java 21) есть inheritInheritableThreadLocals(false), по умолчанию наследование разрешено. Можно также использовать пятиаргументный конструктор Thread с явным inheritThreadLocals. Пример создания платформенного потока с opt-out:

```java
Thread child = Thread.ofPlatform()
        .inheritInheritableThreadLocals(false)
        .unstarted(() -> { /* конечная работа владельца */ });
```

unstarted создаёт объект, а не запускает тело. В самостоятельном стенде владелец регистрирует его до start, получает результат ограниченным ожиданием и подтверждает actual join; в этом фрагменте запуск не нужен. Выбор builder/factory — политика при каждом создании потока. Само создание объекта ThreadFactory не фиксирует автоматически все ITL значения: важно, в каком потоке и при каких привязках вызывается newThread, создающий Thread. Статический withInitial, доступный через имя InheritableThreadLocal, всё равно имеет возвращаемый тип ThreadLocal, а не специальную inheritable factory.

Контрпример с пулом:

1. Родитель устанавливает ITL=A, создаёт собственный single-worker TPE с явно наследующей фабрикой и вызывает prestartCoreThread. Проверяет, что worker действительно создан под A.
2. Родитель меняет свою привязку на B, затем подаёт задачу. Поскольку используется уже существующий worker, не происходит нового наследования при submit; фактический worker читает A.
3. Следующая подача с B на тот же worker также может увидеть A, пока он сам не изменит/удалит значение.
4. Владелец выполняет явное удаление на этом worker, затем проверяет значение по default и очищает проверочный get; родитель всё ещё имеет B.

Такое наблюдение не переносится на любой executor: ленивое создание или замена worker может происходить в другом контексте, фабрика может отключать наследование. ThreadFactory с наследованием не превращает pool в request-context propagation. В R04 отдельные actual child и prestarted worker identity обязательны. Все учебные потоки завершаются, соответствующие ключи очищаются на их собственных actor, controller очищает только собственные привязки.

## 6. Удержание памяти: контракт и конкретная реализация

### I14. Weak key не означает weak value

Публичный контракт ThreadLocal описывает ассоциацию, но не требует конкретной таблицы или layout объектов JVM. Далее — узкие утверждения I-L/I-T **для OpenJDK jdk-21+35, commit 890adb6410dab4606a4f26a942aed02fb2f55387**. Это объяснение исходного кода, не измерение heap и не универсальная гарантия всех JDK.

[Thread.java L281–287](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/lang/Thread.java#L281-L287) объявляет поля threadLocals и inheritableThreadLocals. Таблицы создаются по необходимости; не каждый Thread обязательно имеет заполненную или даже созданную таблицу. [ThreadLocal.java L185–230](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/lang/ThreadLocal.java#L185-L230) и [L263–327](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/lang/ThreadLocal.java#L263-L327) показывают доступ через текущий Thread; [L360–389](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/lang/ThreadLocal.java#L360-L389) — ThreadLocalMap.Entry extends WeakReference<ThreadLocal<?>>, но Object value — обычная сильная ссылка. [L496–524](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/lang/ThreadLocal.java#L496-L524) проверяет идентичность ключа.

Ниже схемы достижимости. Сплошная стрелка — сильная ссылка, пунктирная — слабая. Предполагаем живой достижимый worker; «владелец» и «другие roots» условны. Не показываем точный heap layout.

**Случай 1: ключ остаётся сильно достижимым.**

```mermaid
flowchart LR
    T["Живой worker"] --> M["ThreadLocalMap"] --> E["Entry"] --> V["Value / объектный граф"]
    E -. "weak" .-> K["Ключ"]
    O["Достижимый владелец ключа"] --> K
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef retained fill:#fef3c7,stroke:#b45309,color:#78350d,font-size:13px;
    class T,M,E,O,K initial;
    class V retained;
```

Например, static final ключ в достижимом классе продолжает существовать. Пока живёт worker и его запись, value может оставаться сильно достижимым, даже когда бизнес-запрос закончился. Ключ не становится weakly reachable лишь потому, что один локальный метод перестал использовать его. Контекст может загрязнять следующую работу и без сборки мусора.

**Случай 2: внешние сильные ссылки на ключ исчезли.**

Если нет других сильных или мягких путей к ключу, он может стать weakly reachable. Когда GC очищает его слабую ссылку, запись становится stale (referent null). Это не означает, что GC одновременно удаляет сам Entry или value.

```mermaid
flowchart LR
    T["Живой worker"] --> M["ThreadLocalMap"] --> E["Stale Entry: key = null"] --> V["Value"]
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef retained fill:#fef3c7,stroke:#b45309,color:#78350d,font-size:13px;
    class T,M,E initial;
    class V retained;
```

Значение может сохраняться до expunge/replacement или утраты соответствующей достижимости таблицы. Даже после удаления записи у value могут оставаться другие сильные roots. Нельзя обещать момент очистки слабой ссылки, момент GC значения или освобождение некоторого объёма памяти.

**Случай 3: значение само ссылается на ключ.**

```mermaid
flowchart LR
    T["Живой worker"] --> M["ThreadLocalMap"] --> E["Entry"] --> V["Value"]
    E -. "weak" .-> K["Ключ"]
    V -->|"сильный путь, возможно косвенный"| K
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef retained fill:#fef3c7,stroke:#b45309,color:#78350d,font-size:13px;
    class T,M,E initial;
    class V,K retained;
```

Здесь даже без внешней ссылки на ключ сохраняется сильный путь worker→map→entry→value→key. Слабая ссылка Entry не разрывает этот путь. Это условный граф, не обещание, что все значения ThreadLocal ссылаются на ключи. Для такого случая нельзя рассчитывать на очистку weak key как механизм освобождения value.

### I15. Когда очищается запись и почему это не GC-дедлайн

В pinned ThreadLocalMap нет ReferenceQueue для stale entries. Из [ThreadLocal.java L496–585](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/lang/ThreadLocal.java#L496-L585), [L602–655](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/lang/ThreadLocal.java#L602-L655) и [L669–756](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/lang/ThreadLocal.java#L669-L756) следуют разные пути:

- прямое попадание get может вернуть запись без поиска stale; set существующего ключа может заменить value и сразу вернуть управление;
- при промахе lookup может встретить stale и expunge; set может заменить stale, вставка и rehash дают возможности эвристической очистки;
- remove известного ключа очищает referent и вызывает expunge, который обнуляет value/slot и обрабатывает соседний участок поиска.

Ни один произвольный get не обязан выполнить полный скан всех записей. Не обещаем, что каждая stale запись живёт до конца потока: конкретные действия могут её удалить раньше. set(null) устраняет сильную ссылку от этой записи на прежнее значение, но сохраняет ассоциацию и не имеет семантики remove для следующей инициализации. Удаление собственного ключа на текущем worker — способ своевременно завершить именно свою привязку, не способ немедленно собрать объект, если остались другие ссылки.

Для inheritance [Thread.java L747–749](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/lang/Thread.java#L747-L749) и [ThreadLocal.java L453–478](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/lang/ThreadLocal.java#L453-L478) иллюстрируют копирование inheritable map при создании с вызовом childValue для живых ключей. Это не глубокое копирование value. [Thread.java L1601–1608](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/lang/Thread.java#L1601-L1608) показывает clearReferences, обнуляющий обе таблицы при очистке ссылок завершившегося Thread. Согласно API при окончании потока его локальные копии становятся доступными для GC при отсутствии иных удерживающих ссылок. Доступность для GC не равна немедленному освобождению, и размер heap не обязан уменьшаться.

Различайте логический defect и утечку памяти: маленький context может быть неверным для следующего запроса, даже если память ограничена; осознанный ограниченный per-thread cache может быть допустим. Для утверждения о memory leak нужны достижимый граф, длительность жизни и факт ненужного удержания данных. В данной теме нет heap dump, детерминированного GC, System.gc assertion, reflection/Unsafe/add-opens, OOME или искусственного накопления больших объектов. Отдельная диагностика производительности и heap за рамками.

В Java 21 virtual threads поддерживают ThreadLocal и InheritableThreadLocal; локальное значение связано с логическим Thread, а не с его carrier. Кэш крупного ресурса на каждом из множества virtual threads может оказаться дорогим, но virtual thread не означает автоматически утечку или автоматическую очистку всех внешних ресурсов. Подробности оставляем теме CON-VIRTUAL. ScopedValue в Java 21 — preview API с динамически ограниченной областью привязки и вложенным переопределением; это не глубокая неизменяемость самого переданного объекта и не универсальная передача через arbitrary async boundary. Не добавляем preview-код или флаги сборки, не переносим статус других версий Java на SE21.

## Практика, владение и пределы проверки

Один самостоятельный пример планируется в examples/concurrency/thread-local/. Ссылку на фактический README и результаты запуска следует согласовать после интеграции. Ниже критерии, а не результаты нового runner.

| Группа | Проверка |
|---|---|
| R01 | Реальные независимые платформенные потоки, два ключа, actual per-actor init counts, set-before-get/null/remove/reinit, shared Holder identity read-only, own finally и actual join. |
| R02 | Prestarted worker W: stale67, wrong-thread remove, реальная нормальная очистка, реальный sentinel с finally и same-worker probe; не заменять worker. |
| R03 | Owned Binding absent/present-null; normal/failure nested restore; actual worker baseline W, capture A до submit/CF registration, B до выполнения, explicit executor, отсутствие, direct/rejection/failure, restore W и финальное owner-side remove. |
| R04 | Реальное создание child под A и start после B, обычный TL не наследуется, default alias и childValue parent/custom value, opt-out, реальный prestarted inheriting worker при повторной подаче B. |

Для каждой независимой проверки общий монотонный рабочий бюджет 8 секунд и отдельные 3 секунды общей очистки; все положительные timed get, await, latch и join расходуют остаток соответствующего бюджета. Не допускается join(0) после округления исчерпанного времени. Контроллер не использует неограниченный get/join/close, sleep/Thread.State polling для доказательства порядка. Регистрируем actual actors и handles до admission; entry, install, restore/removal, business outcome, body exit и termination учитываются раздельно. Читаем записи после соответствующего HB. У CF actual submitted Runnable может отличаться от handle, не придумываем идентичность returned command.

На аварийном пути abort устанавливается до permission release; прекращаем admission, отменяем pending handles, shutdownNow и сопоставляем известные возвращённые команды, подтверждаем bounded termination и actual joins всех зарегистрированных запущенных потоков (NEW не считается завершившимся). Тело проверяет abort перед разрешённой бизнес-работой; non-business hold оставляют закрытым, когда нужно наблюдать реальный InterruptedException из await. Отмена CF/Future не является очисткой. Worker выполняет own finally, контроллер не может очистить его ThreadLocal. Если при abort не удалось выполнить обычный baseline probe, подтверждаем завершение worker и сообщаем ошибку, а не запускаем фиктивную задачу для имитации remove. Never-started handle получает install/cleanup count0. Не считаем освобождение памяти по termination доказанным.

Сохраняем primary и независимую actual body failure один раз, даже если cancelled handle скрывает её; связываем видимую EE/CE с фактической причиной конкретной задачи, не подавляем её дважды и не создаём self-suppression. Pending interrupt контроллера проверяется до/после ожиданий (fast path тоже) и после последнего ожидания; cleanup фиксирует/временно очищает, делает ограниченные независимые попытки и восстанавливает сигнал. Если termination не подтверждён, это FAIL; watchdog только ограничивает процесс. Нет гарантии hard deadline или завершения произвольного некооперативного тела.

H01–06 проверяют частный стенд: pending до checkpoint/get, уже завершённый handle/worker с pending, реальный живой участник с установленным TL и actual IE из ожидания/собственным finally, поздний флаг после последнего join, видимая и независимая скрытая ошибка с actual finally, abort до разрешения с живым участником и pending/never-started handle без вымышленной установки или очистки. Никаких synthetic success/IE, all-schedules или физического wait-entry claim. N0, новых отдельных упражнений и изменений legacy нет. F03/BARRIER N1 остаются отложенными для общего аудита Concurrency.

## Источники и карта покрытия

Java SE 21: [ThreadLocal](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/ThreadLocal.html), [InheritableThreadLocal](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/InheritableThreadLocal.html), [Thread](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Thread.html), [Thread.Builder](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Thread.Builder.html), [ExecutorService](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ExecutorService.html), [ThreadPoolExecutor](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ThreadPoolExecutor.html), [CompletableFuture](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/CompletableFuture.html), [WeakReference](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/ref/WeakReference.html), [java.lang.ref](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/ref/package-summary.html), [JLS §17.4.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html#jls-17.4.5), [ScopedValue SE21 preview](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/ScopedValue.html).

[План CON-TLOCAL](../../docs/plans/CON-TLOCAL.md) содержит полные loci источников и вопросы. [Baeldung ThreadLocal](https://www.baeldung.com/java-threadlocal), [Chernyshov](https://viacheslavchernyshov.github.io/java-interview-questions-and-answers/questions/03-memory-and-garbage-collection/06-what-is-a-memory-leak-in-java/) и [PracHub](https://prachub.com/resources/java-threadlocal-interview-questions-thread-pool-reuse-cleanup-and-context-leakage) помогают определить набор вопросов, но не являются нормативными; у PracHub другая версия SE, поэтому используем только вопросы с проверкой SE21. Не обещаем универсальную очистку через hooks, гарантированную вечную retention или статическую передачу контекста. Прямой доступ JEP444/446 был ограничен на G1, C-B retrieved gap, B/C mutable; нет выводов о частоте вопросов. I-L/I-T — узкие pinned source claims, остальные внутренности, heap diagnosis, VIRTUAL, внутренности framework context propagation и FAILURES за пределами темы.

> [!note]- Карта соответствия TL01–45
> P0 — обязательное самостоятельное объяснение, P1 — существенная граница, P2 — специальные вопросы. Ссылка на группу практики не означает её выполнение.

>
> | ID | Приоритет | Место |
> |---|---|---|
> | TL01 | P0 | I01 |
> | TL02 | P0 | I01 |
> | TL03 | P0 | I01/I14 |
> | TL04 | P0 | I02 |
> | TL05 | P0 | I02/I03 |
> | TL06 | P0 | I03 |
> | TL07 | P1 | I02 |
> | TL08 | P0 | I03 |
> | TL09 | P0 | I04 |
> | TL10 | P0 | I04 |
> | TL11 | P0 | I05 |
> | TL12 | P0 | I05 |
> | TL13 | P0 | I06 |
> | TL14 | P0 | I06/I10 |
> | TL15 | P0 | I06 |
> | TL16 | P0 | I07 |
> | TL17 | P0 | I07 |
> | TL18 | P0 | I07 |
> | TL19 | P1 | I08 |
> | TL20 | P0 | I09 |
> | TL21 | P0 | I09 |
> | TL22 | P0 | I10 |
> | TL23 | P0 | I09/I10 |
> | TL24 | P0 | I11 |
> | TL25 | P0 | I11 |
> | TL26 | P0 | I11 |
> | TL27 | P0 | I12 |
> | TL28 | P0 | I12 |
> | TL29 | P0 | I12 |
> | TL30 | P0 | I12 |
> | TL31 | P0 | I13 |
> | TL32 | P0 | I13 |
> | TL33 | P1 | I13 |
> | TL34 | P0 | I14 |
> | TL35 | P0 | I14 |
> | TL36 | P0 | I14 |
> | TL37 | P0 | I14 |
> | TL38 | P0 | I15 |
> | TL39 | P0 | I15 |
> | TL40 | P0 | I15 |
> | TL41 | P0 | I05/I14/I15 |
> | TL42 | P1 | I15 |
> | TL43 | P2 | I15 |
> | TL44 | P0 | Практика, I06/I10 |
> | TL45 | P2 | Границы, I08/I15 |
