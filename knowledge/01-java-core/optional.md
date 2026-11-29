# CORE-OPTIONAL — отсутствие результата без `null`-контракта в Java 21

**Область:** Java SE 21 API, без preview. [Принятый G1-план](../../docs/plans/CORE-ASSERT-OPTIONAL.md) и [G2 Issue #162](https://github.com/Melchiorius/backend-interview-labs/issues/162). Покрытие: **OT-01–OT-18 (18 P0), OT-19–OT-24 (6 P1), OT-25–OT-29 (5 P2)**. Это не полный курс [generics](generics.md), [functional interfaces](functions.md), [streams](streams.md), [advanced streams](stream-advanced.md) или [exceptions](exceptions.md); связанные гарантии разобраны здесь только применительно к `Optional`. [CORE-ASSERT](assertions.md) объясняет, почему допустимое отсутствие не эквивалентно нарушению инварианта.

Предположим, сервис ищет пользователя по ключу. Корректный запрос может ничего не найти. Возвращать `Optional<User>` позволяет **на уровне типа результата** показать два законных исхода: значение есть или его нет. Но это не новый способ передавать `null` повсюду. У `Optional<T>` собственные контракты создания, преобразования, альтернатив и исключений; знание одного `isPresent()` не позволяет предсказать, сработает ли дорогой fallback или будет ли пропущена функция.

## 1. Создание и два состояния (OT-01, OT-02, OT-03)

~~~java
import java.util.Optional;

class RepositoryExample {
    static Optional<String> findNickname(String key) {
        return "known".equals(key) ? Optional.of("Java") : Optional.empty();
    }
    static void run() {
        Optional<String> present = findNickname("known");
        Optional<String> absent = findNickname("unknown");
        System.out.println(present.isPresent() + ":" + present.isEmpty()); // true:false
        System.out.println(absent.isPresent() + ":" + absent.isEmpty());   // false:true
    }
}
~~~

В `Optional<String>` **может храниться ненулевая строка либо отсутствие строки**. Сам контейнер в корректном API-контракте **не должен быть `null`**: метод, обещающий `Optional<T>`, но возвращающий `null`, нарушает ожидания вызывающей стороны.

Важно различать ссылку на контейнер и его содержимое. Запись `Optional<String> broken = null;` законна для компилятора; вызов `broken.isEmpty()` даст NPE, а не true. Рекомендация API Note держать ссылку ненулевой — соглашение об API, не встроенная в Java проверка nullable-типов. Не следует автоматически преобразовывать ошибочный null wrapper в отсутствие результата. Optional.of("") (пустая строка), Optional.of(0), Optional.of(List.of()) (пустая коллекция) — всё это **present**, поскольку значение существует. В новой временной пробе Bound проверены три случая и точный класс исключения при null wrapper.

Три фабрики различаются:

| Вызов | Результат |
|---|---|
| `Optional.empty()` | Пустой контейнер |
| `Optional.of("Java")` | Присутствующее ненулевое значение |
| `Optional.of(null)` | **Runtime** `NullPointerException` |
| `Optional.ofNullable(null)` | Пустой контейнер |
| `Optional.ofNullable("Java")` | Присутствующее значение |

В принятом G1 `OT01=true:false`, `OT02=false:true`, `OT03=true` и `OT04=NPE`. **`of(null)` компилируется:** ошибка возникает при исполнении вызова; этот случай не входит в 11 compiler-negative.

## 2. Получение значения и граница исключения (OT-04, OT-12; OT-21 P1)

`get()` возвращает T при наличии, но выбрасывает `NoSuchElementException` при пустоте. Современный Java 21 API Note для `get` предпочитает `orElseThrow()` без аргументов, когда требуется строгое получение; это рекомендация API, **не запрет компилятора**.

~~~java
Optional<String> name = Optional.of("Java");
Optional<String> missing = Optional.empty();

System.out.println(name.orElseThrow()); // Java
// missing.get();             // runtime NoSuchElementException
// missing.orElseThrow();     // тот же тип runtime исключения
// missing.orElseThrow(() -> new IllegalStateException("missing"));
//                               runtime IllegalStateException при empty
~~~

Перегрузка `orElseThrow(Supplier<? extends X>)` позволяет **выбрать исключение по контракту приложения**: supplier вызывается только если значение отсутствует. В G1 `OT05=Java`, `OT06=NSEE`, `OT07=NSEE`, `OT08=ISE:missing`, `OT36=Java`. Комментарии с вызовами выше нужно *раскомментировать по одному*: это корректный компилируемый код, но без `catch` программа завершится с runtime исключением.

**Законное отсутствие** не обязано становиться исключением. В API поиска можно вернуть `empty()`; в API «дай существующего пользователя либо ошибка» — `orElseThrow(...)`. Это выбор контракта, не автоматическое правило, что всякое `empty` — авария.

### 2.1 Исключение, тип которого выбирает вызывающий код

Точная сигнатура Java 21: `<X extends Throwable> T orElseThrow(Supplier<? extends X> exceptionSupplier) throws X`. В отличие от варианта без параметров, который при empty бросает NSEE, здесь X выводится из переданного поставщика. Можно вернуть checked exception, например IOException:

~~~java
static String required(Optional<String> value) throws java.io.IOException {
    return value.orElseThrow(() -> new java.io.IOException("missing"));
}
~~~

Даже Optional.of("Java").orElseThrow(IOException::new) без обработки или throws не компилируется в методе, не объявляющем IOException: checked-обязанность следует из типа вызова, не из знания о present. В Bound метод с throws IOException вернул "Java" на present, а при empty выбросил именно переданный объект IOException; отдельный отрицательный исходник на known present дал compiler.err.unreported.exception.need.to.catch.or.throw. Подробнее: [исключения](exceptions.md), [функциональные интерфейсы](functions.md).

Если сам supplier равен null или его get() вернул null, при empty получаем NPE (второй случай — попытка throw null); при present оба варианта не вызываются и значение возвращается. Если supplier сам бросает исключение, оно распространяется без автоматической обёртки; при present его тело не запускается. В Bound проверены все перечисленные ветви, точные классы NSEE/NPE/IOException/IllegalStateException и тождество двух исходных исключений IO/FAIL. Вычисление выражения supplier всё равно происходит до вызова, см. §3.

## 3. Альтернативное значение: eager `orElse` и lazy `orElseGet` (OT-05, OT-06; OT-20 P1)

У метода с параметром `orElse(T other)` **сначала вычисляется аргумент** по обычным правилам Java, независимо от того, будет ли он использован. У метода `orElseGet(Supplier<? extends T>)` сначала передаётся объект supplier, но его `get()` вызывается **только когда Optional пуст**.

~~~java
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

class FallbackDemo {
    static String fallback(AtomicInteger calls) {
        calls.incrementAndGet();
        return "fallback";
    }
    static void run() {
        AtomicInteger count = new AtomicInteger();
        Optional<String> present = Optional.of("Java");
        Optional<String> absent = Optional.empty();
        System.out.println(present.orElse(fallback(count)) + ":" + count.get());            // Java:1
        System.out.println(present.orElseGet(() -> fallback(count)) + ":" + count.get());  // Java:1
        System.out.println(absent.orElseGet(() -> fallback(count)) + ":" + count.get());   // fallback:2
    }
}
~~~

Пошагово: первый вызов передаёт **результат** выполнения `fallback`, поэтому `count` уже равен 1; сам `Optional` содержит `"Java"` и возвращает его, игнорируя готовый запасной результат. Второй вызов получает *функцию*, значение присутствует — функция не запускается. Третий вызов видит пустоту и вызывает функцию — счётчик становится 2. Это принятые G1 `OT09–OT11`.

**Пограничные null-ситуации различаются:** `Optional.<String>of("Java").orElseGet(null)` допустим при present (G1 `OT23=Java`), но `Optional.<String>empty().orElseGet(null)` даёт **runtime NPE** (`OT22=NPE:missing-supplier`). `Optional.<String>empty().orElse(null)` **возвращает `null`** (`OT24=null`) — контейнер остаётся пустым; null здесь лишь внешнее запасное значение типа T, а не содержимое `Optional`. Это не универсальное разрешение на nullable-return из любого метода.

### 3.1 Что действительно откладывается

Если запасное значение уже есть (например, строковая константа), orElse может быть наиболее простым способом его выбрать. Если для вычисления нужны запрос к хранилищу, изменение счётчика или операция, способная бросить исключение, разница существенна. Даже present.orElse(fail()) может бросить исключение ещё до вызова orElse. В Bound fail() бросал исходный IllegalStateException FAIL; present.orElseGet(Bound::fail) вернул "Java", не вызвав fail.

Вызов present.orElseGet(factory()) вычисляет factory() заранее, независимо от presence; лишь get возвращённого Supplier откладывается. При empty get вызывается синхронно в ходе метода (это не async). Ссылка receiver::trim также вычисляется как аргумент: если String receiver = null, present.orElseGet(receiver::trim) бросает NPE уже при создании связанной ссылки, хотя fallback не требуется. См. [JLS §15.13.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.13.3), [параметры](parameters.md). В Bound счётчики factory/get: presentFactory=1:0, затем emptyFactory=2:1; выбранный get проверил выполнение в вызывающем потоке. empty.orElseGet(() -> null) и empty.orElse(null) вернули внешний null. Сравните с принятым разбором ненулевого результата Objects в [CORE-ASSERT, §5.1–5.2](assertions.md): это отдельный контракт, AS-17 уже рассмотрен, здесь Optional-специфическое поведение. Никакой общей гарантии выигрыша в скорости из этих наблюдений не следует.

## 4. Альтернативный контейнер: `or(Supplier<Optional>)` (OT-07; OT-20 P1)

`or` отличается по **типу результата** от `orElse` и `orElseGet`: возвращает `Optional<T>`, а не T. Это удобно для последовательного поиска из двух источников без распаковки контейнера:

~~~java
Optional<String> inCache = Optional.empty();
Optional<String> inStorage = inCache.or(() -> Optional.of("storage"));
System.out.println(inStorage.orElse("none")); // storage
~~~

Если исходное значение присутствует, supplier для `or` не вызывается. Если отсутствует, supplier вызывается и обязан вернуть **ненулевой Optional**; `Optional.<String>empty().or(() -> null)` даёт **runtime NPE** (G1 `OT21`). Важная P1-граница: **сам аргумент supplier у `or(null)` проверяется на null даже при present** (см. [Optional API §or](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Optional.html#or(java.util.function.Supplier))); не переносите сюда поведение `present.orElseGet(null)`. Автор 02 отдельно проверил этот случай во временной Java21-пробе: `present.or(null)` дал NPE, а `present.orElseGet(null)` не бросил исключение. Это не 36 G1 stdout и не проектный CI.

У G1 `OT18=Java` (present оставлен неизменным), `OT19=other` (empty получил новый Optional). Неверная компиляционная запись `empty.or(() -> "B")` — **O-N07**: supplier должен возвращать контейнер, не строку.

### 4.1 Точные типы callback

В сигнатурах ниже T — параметр `Optional<T>`, U — выводимый параметр метода. В отличие от самой обёртки Optional, типы аргументов допускают variance:

~~~java
<U> Optional<U> map(Function<? super T, ? extends U> mapper)
<U> Optional<U> flatMap(Function<? super T, ? extends Optional<? extends U>> mapper)
Optional<T> filter(Predicate<? super T> predicate)
void ifPresent(Consumer<? super T> action)
void ifPresentOrElse(Consumer<? super T> action, Runnable emptyAction)
Optional<T> or(Supplier<? extends Optional<? extends T>> supplier)
T orElseGet(Supplier<? extends T> supplier)
~~~

Это сигнатуры API, не отдельный компилируемый класс. Входной callback может принимать более общий тип, а производитель — возвращать более конкретный. В flatMap и or важен также внутренний wildcard у Optional. При этом сам `Optional<Integer>` не подтип `Optional<Number>`; для чтения может быть полезен `Optional<? extends Number>`, но это другой тип. Пример с target type:

~~~java
Function<Object, Integer> number = x -> 67;
Function<Object, Optional<Integer>> lookupNumber = x -> Optional.of(67);
Optional<String> word = Optional.of("Java");
Optional<Number> a = word.map(number);
Optional<Number> b = word.flatMap(lookupNumber);
Optional<Number> c = Optional.<Number>empty().or(() -> Optional.of(67));
~~~

В Bound все три результата содержали 67, отдельно использованы `Predicate<Object>`, `Consumer<Object>` и Supplier с Integer-результатом в контексте Number. Изолированное присваивание `Optional<Integer>` к `Optional<Number>` отклонено по compiler.err.prob.found.req / inconvertible.types. См. [generics](generics.md) и [функциональные интерфейсы](functions.md).

## 5. `map` и `flatMap`: разные типы и разные правила `null` (OT-08, OT-09, OT-17; OT-19 P1)

`map` (схематично функция T → U) преобразует присутствующее значение и оборачивает его результат через логику `ofNullable`. Если mapper вернул `null`, получаем **empty**, а не присутствующий `null`:

~~~java
Optional<String> word = Optional.of("Java");
Optional<Integer> length = word.map(String::length); // Optional<Integer> с 4
Optional<String> mappedNull = word.map(s -> null);   // Optional.empty()
~~~

`flatMap` (схематично `T → Optional<U>`) ожидает, что mapper *сам* вернёт `Optional<U>`. Это не постобработка вложенного контейнера магией: если функция возвращает `null` вместо `Optional`, будет **runtime NPE**.

~~~java
static Optional<String> lookup(String input) {
    return Optional.ofNullable(input);
}

Optional<String> present = Optional.of("Java");
Optional<String> flat = present.flatMap(s -> lookup(s)); // Optional[Java]
// present.flatMap(s -> null); // компилируется, но при выполнении NPE
~~~


Контраст G1: `OT12=4`, `OT13=true` для `map(s -> null).isEmpty()`, `OT14=Java` для `flatMap`, а `OT20=NPE:flatMap-null` **во время исполнения**. `OT17=true` — **настоящий `absent.map(String::length).isEmpty()`**, а не `empty.filter`; это важное исправление ошибочной подписи G1, см. §6.

При compile-time ошибки другие: `Optional<String> x = Optional.of("A").map(String::length);` невозможно присвоить как `Optional<String>`, поскольку результат `Optional<Integer>` (O-N05). `flatMap(s -> s.length())` вместо Optional-результата не проходит согласование типов (O-N06). Это **compile-negative**, не NPE.

**P1 null-аргументы:** в Java 21 `map(null)`, `flatMap(null)` и `filter(null)` запрещены по контракту и дают runtime NPE **даже у пустого Optional**, потому что сами функции валидируются до ветки о наличии значения. Не путайте **не-вызов правильной функции** при empty и **недопустимость null вместо самой функции**. Это утверждение следует из [Optional API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Optional.html); в G1 отдельного исполнения null-function аргументов не было. Автор 02 дополнительно проверил `empty.map(null)`, `empty.flatMap(null)`, `empty.filter(null)` на OpenJDK21.0.12.1: все три дали runtime NPE. Временный код скомпилировался с `javac --release 21 -Xlint:all` без предупреждений, но не опубликован как часть CI.

### 5.1 Вложенность и время вызова

Если функция уже возвращает Optional, map оборачивает её результат ещё раз:

~~~java
Optional<String> word = Optional.of("Java");
Optional<Optional<String>> nested = word.map(s -> Optional.empty());
Optional<String> flat = word.flatMap(s -> Optional.empty());
~~~

nested.isPresent() == true, nested.get().isEmpty() == true, flat.isEmpty() == true. Внешний контейнер nested содержит ненулевой объект Optional.empty(), а не отсутствующее значение. Это подтверждено в Bound (nested=true:true:true).

При достижении вызова Optional.map с present корректный mapper вызывается сейчас, синхронно; при empty пропускается. В Stream.map построение промежуточной стадии лениво. В Bound счётчик приращений сразу после Optional.map равен 1 относительно исходного состояния, после построения Stream.map остаётся 1, после toList становится 2; проверен вызывающий поток для Optional.map. Использован именно toList, не count, который может обойти mapper. Если mapper выбрасывает исключение, оно распространяется, а не превращается в empty; проверено тождество FAIL. Checked IOException нельзя просто выбросить из тела Function.apply, если она не обработана: изолированный mapper с throw new IOException() отклонён тем же ключом checked exception. См. [streams](streams.md) и [exceptions](exceptions.md).

## 6. `filter`: пустой контейнер не вызывает predicate (OT-10)

`filter(Predicate<? super T>)` возвращает тот же присутствующий элемент при `true`, пустой контейнер при `false` и пустой контейнер **без вызова корректного predicate** при исходном empty. Показать только present-ветви недостаточно: это и стало замечанием N2 независимого G1 review.

~~~java
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

class FilterDemo {
    static void run() {
        Optional<String> value = Optional.of("Java");
        System.out.println(value.filter(s -> s.length() > 4).isEmpty()); // true
        System.out.println(value.filter(s -> s.length() == 4).orElse("none")); // Java

        AtomicInteger predicateCalls = new AtomicInteger();
        Optional<String> missing = Optional.empty();
        Optional<String> filtered = missing.filter(s -> {
            predicateCalls.incrementAndGet();
            return true;
        });
        System.out.println(filtered.isEmpty() + ":" + predicateCalls.get()); // true:0
    }
}
~~~

**Исправление G1-N2 в статье:** `OT15=true` и `OT16=Java` подтверждают две ветви `filter` для present; `OT17` на самом деле относится к **`absent.map(...).isEmpty()`**, а не к `empty.filter`. Поэтому выше приведён отдельный полный `FilterDemo` с `empty.filter` и счётчиком. Автор 02 **локально скомпилировал и запустил** его на OpenJDK21.0.12.1 с `javac --release 21 -Xlint:all` без диагностики: строки `true`, `Java`, `true:0`. Это локальное evidence G2, **не** одна из 36 строк G1 [OptionalProbe](../../examples/core/assert-optional/src/OptionalProbe.java) и **не** часть нового committed runner/CI. Принятый G1-план намеренно не изменён.

Если передать `null` вместо самого predicate, применяется контракт обязательного ненулевого аргумента, см. §5: «empty не вызывает predicate» **не означает**, что `empty.filter(null)` допустим.

## 7. Побочные действия: `ifPresent` и `ifPresentOrElse` (OT-11)

Иногда нужно **сделать действие**, а не получить новое значение. `ifPresent(Consumer<? super T>)` вызывает consumer только при present; `ifPresentOrElse(Consumer<? super T>,Runnable)` вызывает ровно одну соответствующую ветвь. Оба возвращают `void` — ими нельзя присвоить T или Optional:

~~~java
StringBuilder actions = new StringBuilder();
Optional.of("Java").ifPresent(actions::append);
Optional.<String>empty().ifPresentOrElse(actions::append, () -> actions.append("-empty"));
System.out.println(actions); // Java-empty
~~~

Именно это даёт G1 `OT27=Java-empty`. Побочное действие внутри consumer может иметь собственную ошибку, но отсутствие значения **само по себе** не запускает consumer.

Выбор ветви влияет на допустимость null у самого callback. Для ненулевого корректно вычисленного Optional и нормально вычисленных аргументов (остальные callback в строке валидны):

| Вызов | Present | Empty |
|---|---|---|
| ifPresent(null) | NPE | Нормально, действие пропущено |
| ifPresentOrElse(null, validRunnable) | NPE | Выполняется validRunnable |
| ifPresentOrElse(validConsumer, null) | Выполняется validConsumer | NPE |
| map(null), flatMap(null), filter(null), or(null) | NPE для каждого | NPE для каждого |
| orElseGet(null) | Возвращает значение | NPE |

Эти шесть branch-null случаев действий и остальные строки проверены в Bound. При нормальном вычислении аргументов оба выражения actionFactory(), emptyFactory() вычисляются слева направо, даже если метод вызовет лишь один callback: в двух вызовах present/empty четыре создания и два действия (actionFactories=4:actions=2). Если первое выражение бросает, второе не вычисляется и метод не начнётся; если выбранное действие бросает, исключение распространяется. В Bound оба случая проверены на identity FAIL, отсутствие второго вычисления и дополнительного действия при abrupt argument. Не смешивайте проверку аргумента с выбором ветви.

## 8. Мост к потокам: `Optional.stream()` (OT-13)

`stream()` возвращает **`Stream<T>` с нулём или одним элементом**. Это позволяет обрабатывать поток результатов поиска, не писать ручную проверку `isPresent`:

~~~java
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

class StreamBridge {
    static void run() {
        List<String> found = Stream.of(
                Optional.of("A"), Optional.<String>empty(), Optional.of("B"))
                .flatMap(Optional::stream)
                .toList();
        System.out.println(found); // [A, B]
    }
}
~~~

G1 `OT25=[A, B]`, `OT26=1:0` для `present.stream().count()` и `empty.stream().count()`. `stream()` возвращает **Stream**, а не Optional — попытка присвоить `Optional<String> v = Optional.of("A").stream();` проваливает компиляцию (O-N09). Устройство ленивого Stream, encounter order, collector и parallel execution рассматриваются в [CORE-STREAMS](streams.md) и [CORE-STREAM-ADV](stream-advanced.md), не здесь.

Сам Optional.stream() создаёт последовательный поток; это не гарантия, что внешний конвейер последовательный или что любой терминальный метод сохранит порядок. Если внешний источник имеет encounter order и выбранная операция его сохраняет (как toList в показанной последовательной трассе), присутствующие элементы идут в соответствующем порядке. Обязательное предусловие: каждый элемент `Stream<Optional<T>>` — ненулевой контейнер. Если в потоке есть null wrapper, flatMap(Optional::stream) при его фактическом обходе бросит NPE; empty контейнер такого исключения не вызывает. В Bound проверены sequential для present/empty, counts 1/0, [Java, B] после flatten и точный NPE для traversed null wrapper. Это не полный опыт с parallel, findFirst или collectors; [границы потоков](stream-advanced.md).

## 9. `OptionalInt`, `OptionalLong`, `OptionalDouble` (OT-14; OT-23 P1)

Для примитивов есть специальные **value-based** API, которые хранят значения `int`, `long` и `double`. Они не взаимозаменяемы с `Optional<Integer>`, хотя идея пустого/присутствующего состояния сходна:

| Класс | Создание | Получение | Поток / альтернатива |
|---|---|---|---|
| `OptionalInt` | `of(67)` / `empty()` | `getAsInt()` | `IntStream stream()`, `orElse(int)` |
| `OptionalLong` | `of(67L)` / `empty()` | `getAsLong()` | `LongStream stream()`, `orElse(long)` |
| `OptionalDouble` | `of(2.5)` / `empty()` | `getAsDouble()` | `DoubleStream stream()`, `orElse(double)` |

~~~java
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.OptionalDouble;

class PrimitiveOptional {
    static void run() {
        System.out.println(OptionalInt.of(67).getAsInt());   // 67
        System.out.println(OptionalLong.of(67L).stream().sum()); // 67
        System.out.println(OptionalDouble.empty().isEmpty()); // true
    }
}
~~~

G1 `OT28=67`, `OT29=67`, `OT30=2.5`, `OT31=67`, `OT34=NSEE:int` при пустом `getAsInt()`, `OT35=true:true` для двух пустых типов. Имеются `orElseGet`, `orElseThrow` и `stream`, но **нет** generic-операций `map/flatMap/filter` аналогично `Optional<T>` на API этих примитивных классов: `OptionalInt.of(67).map(x -> x+1)` — ошибка метода (O-N08). Не выдавайте отсутствие этих API-методов за отсутствие возможностей преобразовать примитивное значение в прикладном коде.

Примитивные варианты принимают IntSupplier/IntConsumer, LongSupplier/LongConsumer, DoubleSupplier/DoubleConsumer (ifPresentOrElse дополнительно Runnable); orElseThrow с поставщиком исключения остаётся generic по X, но возвращает соответствующий примитив. У этих классов также нет Optional.or. Успешно полученный int/long/double не может быть null; если callback возвращает boxed null в контексте IntSupplier, попытка распаковки бросит NPE. Например, Integer n = null; OptionalInt.empty().orElseGet(() -> n). В Bound проверены все три типа supplier и consumer, null unboxing и отличие OptionalInt.of(0) от empty: ноль присутствует.

~~~java
List<Integer> found = Stream.of(OptionalInt.of(67), OptionalInt.empty())
        .flatMapToInt(OptionalInt::stream)
        .boxed()
        .toList();
~~~

Без boxed() результат flatten — IntStream, а не `Stream<Integer>`; boxing добавляют явно, если нужен список ссылочных значений. В Bound получен [67]. Для OptionalDouble контракт equals сравнивает присутствующие значения через Double.compare(a,b)==0: NaN равны, +0.0 и -0.0 различаются. Проверены две разные NaN bit patterns и signed zero; это узкие наблюдения, не полный numeric P2. См. [числа](numbers.md), [равенство](equality.md). Нельзя обещать отсутствие аллокаций или ускорение только по выбору специализированного API.

Источники: [OptionalInt Java 21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/OptionalInt.html), [OptionalLong](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/OptionalLong.html), [OptionalDouble](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/OptionalDouble.html).

## 10. Равенство, identity и контракт публичного API (OT-15, OT-16, OT-18; OT-22 P1)

`Optional` — **value-based class**. Методы `equals`/`hashCode` опираются на значение и состояние пустоты, а **идентичность ссылки не является контрактом**: даже если в конкретной JVM `Optional.empty() == Optional.empty()` получилось `true`, нельзя полагаться на singleton или синхронизироваться на объекте Optional. `OT32=true` в G1 — результат **`equals`** для двух `Optional.of("same")`, **не** `==`. [Optional API Java 21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Optional.html).

Два пустых Optional равны даже при разных параметрах generic-типа; два present равны по equals их содержимого, а empty и present — нет. hashCode() пустого равен 0, присутствующего — hashCode значения. Поэтому Optional.of(0) и Optional.empty() имеют один hash 0, но не равны. В Bound проверены эти три отношения. Не используйте System.identityHashCode или == как семантический ключ для value-based Optional; это не контракт идентичности.

Неизменяемость обёртки не делает неизменяемым содержимое. Например, `List<Integer> list = new ArrayList<>(List.of(67));` `Optional<List<Integer>> alias = Optional.of(list);` `Optional<List<Integer>> snapshot = Optional.of(List.of(67));` до list.add(68) они равны. После добавления alias.get() по-прежнему возвращает ту же ссылку list, размер 2, equals со snapshot уже false; в Bound hashCode alias тоже изменился. Не каждая мутация меняет hash, но mutable payload делает Optional плохим стабильным ключом хеш-таблицы. Подробнее: [equals/hashCode](equality.md), [immutability](immutability.md), [хеш-коллекции](../02-collections/hash-collections.md). toString годится для диагностики, формат не фиксирован для версий/реализаций; это не формат сериализации.

В API Note рекомендуется использовать `Optional` **преимущественно как тип возвращаемого результата** для ответа «значение может отсутствовать». Это **не запрет языка Java на поле, параметр или вложенную generic-структуру** с `Optional`. Для persistence/serialization/JSON/ORM выбор зависит от конкретной версии и правил инструмента; этот набор интеграций не исследован.

~~~java
import java.util.Optional;

class UserLookup {
    static Optional<String> lookup(String key) {
        if (key == null) throw new IllegalArgumentException("key");
        return "known".equals(key) ? Optional.of("Java") : Optional.empty();
    }
}
~~~

Здесь `null` в **ключе** — ошибка API-контракта, но ненайденная запись — **допустимая пустота**. Если по другому контракту `null` тоже означает «нет запроса», код должен явно так и определять; нет универсального правила, что для всякой функции `null` — IAE. Не скрывайте ошибочное состояние при помощи `Optional.empty()`; [CORE-ASSERT](assertions.md) отдельно разбирает инварианты и обязательные проверки.

### 10.1 Когда допустим get после isPresent

Сохраните один ненулевой результат обращения к источнику и проверяйте именно его. Например, при обязательном поиске:

~~~java
Optional<String> result = repository.find(key);
if (result.isPresent()) {
    return result.get();
}
throw new IllegalStateException("missing");
// альтернативная реализация того же контракта:
// return repository.find(key).orElseThrow(() -> new IllegalStateException("missing"));
~~~

А выражение if (repository.find(key).isPresent()) return repository.find(key).get(); обращается к источнику дважды. Даже без потоков результаты могут отличаться. В Bound Source.find при первом обращении отдаёт Optional.of("Java"), при втором — empty: сохранённый local после проверки дал Java, повторный get — точный NSEE. Это схема контракта метода, не полная реализация репозитория. Для обычного отсутствия используйте orElse/orElseGet, для побочного действия ifPresent, для ошибки orElseThrow; простой if с локальной переменной бывает понятнее длинной цепочки. Сам контейнер при этом обязан быть ненулевым по контракту, а проверки payload имеют собственные правила.

При обязательном параметре обычно яснее принимать T и явно валидировать его, а не заставлять передавать Optional.of(value). При параметре с осмысленным отсутствием Optional может быть уместен; поле, параметр и вложенный контейнер допустимы в языке. Не создавайте два конкурирующих признака отсутствия — null wrapper и empty. Это решение API, не обещание исключить все NPE и не запрет интеграции с фреймворком.

## 11. Матрица выбора: present / empty × вызов × эффект

| Операция | При present | При empty | Важная граница |
|---|---|---|---|
| `orElse(fallback())` | Вызывается `fallback()`, но возвращается T из Optional | Вызывается `fallback()`, возвращается fallback T | Аргумент eager |
| `orElseGet(() -> fallback())` | Supplier **не** вызывается | Supplier вызывается, возвращает T | null supplier при present допустим, при empty — NPE |
| `or(() -> Optional.of("x"))` | Supplier **не** вызывается | Supplier вызывается, возвращается Optional | null *аргумент* supplier недопустим; null result — NPE |
| `map(f)` | f вызывается; null result → empty | f не вызывается | null *аргумент* f → NPE даже empty |
| `flatMap(f)` | f вызывается; null result → NPE | f не вызывается | Ожидает `Optional<U>` |
| `filter(p)` | p вызывается; false → empty | p не вызывается | Пустой `filter` продемонстрирован в §6 |
| `ifPresentOrElse(a,e)` | Выполняется a | Выполняется e | `void`, не `Optional<T>` |
| `stream()` | Stream из 1 элемента | Пустой Stream | Конвейер Stream — другая тема |
| `orElseThrow()` | Возвращает T | Бросает NSEE | Runtime, не compile-negative |

Для ряда методов контракт null **самого callback-аргумента** отличается от его вызова. Не обобщайте таблицу на `null` у всех callback: отдельные Javadoc-предусловия имеют приоритет.

## 12. Воспроизводимая трасса принятого G1: OT01–OT36

В [G1 §6.2](../../docs/plans/CORE-ASSERT-OPTIONAL.md) есть полный, проверенный на OpenJDK21 `OptionalProbe.java` с **36 подписанными строками одного JVM-процесса**. Это **отдельная** программа от двух запусков `AssertProbe`, а не 36 JUnit-тестов. Пример счётчика fallback использует `AtomicInteger` для удобной явной трассы, **не** демонстрирует многопоточность.

| Строки | Ожидаемое | Разобранная причинная связь |
|---|---|---|
| OT01/OT02/OT03/OT04 | `true:false` / `false:true` / `true` / `NPE` | Создание и presence, `of(null)` runtime |
| OT05/OT06/OT07/OT08 | `Java` / `NSEE` / `NSEE` / `ISE:missing` | Строгое извлечение и exception supplier |
| OT09/OT10/OT11 | `Java:1` / `Java:1` / `fallback:2` | Eager `orElse` vs lazy `orElseGet` |
| OT12/OT13/OT14 | `4` / `true` / `Java` | `map`, null→empty и `flatMap` |
| OT15/OT16/OT17 | `true` / `Java` / `true` | present.filter false/true, **absent.map**, НЕ empty.filter |
| OT18/OT19 | `Java` / `other` | `or` present/absent |
| OT20/OT21/OT22/OT23/OT24 | `NPE:flatMap-null` / `NPE:or-null` / `NPE:missing-supplier` / `Java` / `null` | Runtime null contracts |
| OT25/OT26/OT27 | `[A, B]` / `1:0` / `Java-empty` | Stream мост и действия |
| OT28/OT29/OT30/OT31 | `67` / `67` / `2.5` / `67` | Специализированные примитивные контейнеры |
| OT32/OT33/OT34/OT35/OT36 | `true` / `5` / `NSEE:int` / `true:true` / `Java` | Value-based equals, map и API-получение |

**Историческое исправление N2 (отдельно от G1 stdout):** фрагмент `FilterDemo` из §6 действительно вызывает `missing.filter(validPredicate)`. Он **выполнен автором 02** на OpenJDK21.0.12.1: три stdout строки `true` / `Java` / `true:0`. В принятом плане строка `OT17` относится только к `absent.map`. Изменений в принятом G1-файле **нет**. Эта историческая локальная проба не заменяет 36 ранее проверенных строк G1 и не является committed CI.

## 13. Что компилятор отклоняет, а что решается в runtime (OT-08/09/14/17)

В принятом G1 из 11 негативных компиляций **9 относятся к Optional**: O-N01–O-N09. Кратко, не подменяя полные изолированные исходники из [G1 §7](../../docs/plans/CORE-ASSERT-OPTIONAL.md):

| Негативный файл | Категория ошибки компиляции |
|---|---|
| O-N01 | `Optional<int>` невозможен: аргумент generic-типа обязан быть ссылочным |
| O-N02 | У `Optional<Integer>` нет метода `getAsInt()` |
| O-N03 | `Optional<String>` нельзя присвоить результат `ofNullable(67)` |
| O-N04 | `orElseGet("B")`: ожидается Supplier, а не String |
| O-N05 | `map(String::length)` возвращает `Optional<Integer>`, не `Optional<String>` |
| O-N06 | `flatMap(s -> s.length())`: возвращаемый тип не Optional |
| O-N07 | `or(() -> "B")`: supplier должен вернуть Optional |
| O-N08 | У `OptionalInt` нет `map` generic API |
| O-N09 | `stream()` возвращает Stream, не Optional |

Иное дело `Optional.of(null)`, `empty.get()`, `flatMap(s -> null)`, `or(() -> null)`, `empty.orElseGet(null)`: **валидно компилируются**, но при указанном пути выполнения бросают runtime NPE/NSEE. Подменять runtime-проверку отрицательным `javac` нельзя. 04 проверил **11/11 изолированных полных compiler-negative** всего набора G1 с тематическими диагностическими категориями **вне обычного проектного CI**.

### 13.1 Самопроверка: кэш и хранилище

Для двух отдельных сценариев cache = Optional.of("hit") или Optional.empty(), storage() увеличивает счётчик s и возвращает Optional.empty(), missing() увеличивает счётчик m и возвращает IOException. Предскажите результат цепочки cache.or(() -> storage()).orElseThrow(() -> missing()) при исходных s=m=0; метод объявляет throws IOException. Что изменится, если вместо supplier для or передать null, а вместо exceptionSupplier — `(Supplier<IOException>)null`? Что означает отсутствие записи, а что — сбой запроса к хранилищу?

> [!note]- Ответ
> - При hit получим "hit", s=0,m=0. При empty s=1, storage возвращает empty, затем m=1 и исходный IOException выброшен; это два синхронных callback.
> - or(null) даёт NPE в обоих состояниях до orElseThrow. При корректном or и null exceptionSupplier hit возвращается, а при empty после вызова storage (s=1) получаем NPE без missing (m=0).
> - Если отсутствие законно, можно вернуть Optional от or. Если запись обязательна, выбрать исключение по контракту. Если storage само бросит исключение, оно не означает empty и subsequent orElseThrow не начнётся.

Это задача на самостоятельное предсказание, не ещё один исполняемый тест. Счётчики отражают последовательный ход вызовов, не многопоточность.

## 14. Границы P1/P2 и карта полноты OT-01–OT-29

| ID | P | Раздел, механизм и доказательная граница |
|---|---|---|
| OT-01 | P0 | §1: `Optional<T>` non-null value/absence, OT01–03; wrapper vs payload, null-wrapper probe |
| OT-02 | P0 | §1: of(null) NPE runtime vs ofNullable, OT03/04 |
| OT-03 | P0 | §1: isPresent/isEmpty, OT01/02 |
| OT-04 | P0 | §2: get/orElseThrow empty → NSEE, OT05–07 |
| OT-05 | P0 | §3: eager orElse, OT09; abrupt eager argument |
| OT-06 | P0 | §3: lazy orElseGet, OT10/11/22/23; factory/receiver vs synchronous get, nullable result |
| OT-07 | P0 | §4: `or(Supplier<Optional>)`, OT18–21; точная variance сигнатура |
| OT-08 | P0 | §5: map null-return → empty, OT12/13/17/33; variance, nested map, immediate callback |
| OT-09 | P0 | §5: flatMap Optional result and null-return NPE, OT14/20; nested wildcard и flattened empty |
| OT-10 | P0 | §6: present.filter OT15/16 + **new empty.filter true:0 trace**; OT17 is absent.map |
| OT-11 | P0 | §7: ifPresent/ifPresentOrElse, OT27; selected null action и eager argument |
| OT-12 | P0 | §2: orElseThrow custom exception, OT08; checked X, null supplier/result, identity |
| OT-13 | P0 | §8: Optional.stream 0/1, OT25/26; sequential 0/1 и traversed null wrapper |
| OT-14 | P0 | §9: OptionalInt/Long/Double distinct API, OT28–31/34/35; primitive suppliers/consumers, unboxing |
| OT-15 | P0 | §10: value-based equals not identity, OT32; shallow alias, equality/hash |
| OT-16 | P0 | §10: primarily return type API Note, no JLS ban on fields; required vs optional contract |
| OT-17 | P0 | §5, §11: null contracts map/flatMap/or, OT13/20/21 |
| OT-18 | P0 | §10: absence vs invalid input/state, Optional and IAE |
| OT-19 | P1 | §5: null mapper/filter argument, runtime NPE; отдельная локальная G2-проба выполнена, не в CI |
| OT-20 | P1 | §3–4: or(null) vs orElseGet(null), different checks |
| OT-21 | P1 | §2: API Note get vs orElseThrow |
| OT-22 | P1 | §10: equals/hashCode, empty singleton not guaranteed; empty hash0, alias/key risk |
| OT-23 | P1 | §9: primitive API lacks generic map/flatMap; primitive flatten/boxing, bounded double comparison |
| OT-24 | P1 | §2, §11: choose get after isPresent or chain on readability; safe local get vs repeated lookup, §10.1 |
| OT-25 | P2 | §10: ORM/JPA/JSON/serialization integrations NOT RUN |
| OT-26 | P2 | §10: JMM/structured concurrency and synchronization NOT RUN |
| OT-27 | P2 | §9: primitive double NaN/signed-zero edge NOT RUN |
| OT-28 | P2 | §10: scalar replacement/allocation/JIT benchmarks NOT RUN |
| OT-29 | P2 | §8: parallel streams/collectors/null-source edge NOT RUN |

Строки OT-27 и OT-29 сохраняют историческую границу P2: NOT RUN относится к полному соответствующему исследованию. В D-A19b выполнены только два точечных контраста OptionalDouble (NaN/signed zero) и последовательный null-wrapper/flatten опыт из §8–9, без полной numeric/parallel/collector матрицы. OT-25–29 остаются BOUND, не автоматически проверенными требованиями.

**Нормативные Java 21 источники:** [Optional<T> API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Optional.html), [OptionalInt](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/OptionalInt.html), [OptionalLong](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/OptionalLong.html), [OptionalDouble](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/OptionalDouble.html), [JLS §15.7](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.7). Реальные интервью-вопросы C1/C3/C4 см. в [принятом G1 §2](../../docs/plans/CORE-ASSERT-OPTIONAL.md); их роль — подтвердить постановку вопроса, не JLS/API правила или статистику.

**Доказательная граница:** исторически в G1/04 два исходника проверены на OpenJDK 21.0.12.1: 15+15 stdout для `AssertProbe`, 36 для `OptionalProbe`; отдельно проверены **11 compile-negative** вне CI. Теперь [общий committed Java21 runner](../../examples/core/assert-optional/README.md) опубликован с [AssertProbe.java](../../examples/core/assert-optional/src/AssertProbe.java), [OptionalProbe.java](../../examples/core/assert-optional/src/OptionalProbe.java), тремя эталонами и [verify.sh](../../examples/core/assert-optional/verify.sh). [Технический CI #45013874726](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45013874726) завершён **SUCCESS** именно на technical HEAD `1af5db80e394fedb6ed908df83331997b8cbc7b5`; [Исторический G5 PR #164](https://github.com/Melchiorius/backend-interview-labs/pull/164) опубликован после G3/G4 по [решению G5 #7078307645](https://github.com/Melchiorius/backend-interview-labs/pull/164#issuecomment-7078307645), HEAD 8be6b54fb68685e762b2bc9f2a6816d47bb411dd, merge a05ac57f70d906d3679ff36be72470fc7edff06c; технический CI не заменяет проверку нового HEAD. На BASE D-A19b b37383e0a2608b9f9970211bac690cec1bd571e0 [push CI #46253100077](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46253100077) completed/success. Это **66 наблюдений трёх отдельных JVM, не 66 JUnit-тестов**. Историческая отдельная локальная `FilterDemo`-проба §6 успешно вывела `true` / `Java` / `true:0` для исправления G1-N2. Другая временная локальная проба 02 подтвердила null-аргументы mapper/predicate, `or(null)` и `orElseGet(null)`; эти два дополнительных source **не включены** в committed runner. **Исторические NOT RUN в обычном CI:** 11 compiler-negative, компиляция всех Markdown inline-фрагментов, 7 scoped JVM flags, ранняя class initialization, реальные assertions JDK-классов при `-esa`, альтернативные JDK/OS, ORM/JSON/JPMS/JMM/JIT/GC/JMH, IDE/Obsidian GUI, внешние HTTP URL/anchors и P2. Историческое ограничение обновления статуса до публикации не является текущим поручением: COVERAGE/CURRICULUM ведутся отдельным G6.

**Фактическая проверка D-A19b (02).** [Временные исходники, команды, результаты и хеши](https://github.com/Melchiorius/backend-interview-labs/issues/390#issuecomment-7254758656). OpenJDK 21.0.12.1, Debian, отдельный временный Bound.java (34 строки LF / 7512 байт), javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics и отдельная JVM exit 0, compiler stdout/stderr и JVM stderr пусты. 44 строки stdout / 1267 байт — наблюдения с проверками, не 44 теста. Проверяющий помощник вызывает задачу внутри capture, проверяет результат снаружи и использует IllegalStateException для ошибки проверки; намеренный no-op при ожидаемом AssertionError отвергнут, oracle=rejects-missing, must-not-print отсутствует. Проверены точные классы и тождество переданных FAIL/IO, выбранный get и Optional.map в вызывающем потоке, контрасты §§1–10. Три отдельные отрицательные компиляции без Werror exit 1, stdout пуст, одна диагностика каждая: checked IOException даже при present, инвариантность `Optional<Integer> → Optional<Number>`, checked IOException в mapper; ключи compiler.err.unreported.exception.need.to.catch.or.throw и compiler.err.prob.found.req (inconvertible.types) прочитаны вручную, JVM не запускалась. Исторические девять OT и два AS, эти три и штатные 24 CI expected-rejection — разные области, не сумма.

Роль 02 воспроизвела общий неизменённый runner на шести восстановленных входах с точными Git blob SHA и режимами (не клон), bash verify.sh в одном унаследованном окружении exit 0, внешний stderr пуст, stdout только маркер 1 строка/108 байт. Отдельная компиляция двух исходников с javac --release 21 -Xlint:all и три JVM (default AssertProbe, -ea AssertProbe, default OptionalProbe) exit 0, compiler stdout/stderr и JVM stderr пусты, отдельные cmp трёх эталонов exit 0: A0 15/190, A1 15/219, OT36/427 (строки/байты); cmp инвентарей до/после exit 0. Runner сам выполняет одну компиляцию, три JVM, проверки exit/stderr/три diff -u, trap и marker; не отдельные внутренние Werror/encoding/hash/count/compiler stdout assertions. Отдельно захваченные stdout — не внутренний вывод runner или сырые строки CI. 66 наблюдений, не тесты. Исторический аудит A19.2 проверял en/tr через JVM properties, не нативные OS locales; эти режимы не повторялись здесь.

**Независимая практическая проверка D-A19b (03).** На Debian OpenJDK 21.0.12.1 роль 03 использовала собственный временный `Check.java` (39 строк LF / 7248 байт, SHA256 `f61b73b61e560412306debd4f6619f0fa963e3f4a160c8195acefcf179373a4c`), а не Bound роли 02. Фактическая строгая компиляция с `javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics` и отдельная JVM, в том числе повторные, завершились с кодом 0, stdout/stderr компилятора и stderr JVM пусты; cmp исходного и повторного stdout дал exit 0. Получены 13 групповых меток / 189 байт, не число тестов. Помощник caught только исполняет задачу и возвращает Throwable или null; проверка точного класса и тождества исключения выполняется вне catch, ошибка проверки имеет собственный тип Bad. Намеренная пустая задача при ожидаемом AssertionError отвергнута (oracle rejects missing). Проверены тождество собственного IOException IO и IllegalArgumentException FAIL роли 03; последний отличается от IllegalStateException FAIL роли 02. Источник — [отчёт независимой проверки 03](https://github.com/Melchiorius/backend-interview-labs/pull/391#issuecomment-7255432681).

В Check роль 03 подтвердила различие null wrapper и присутствующего пустого/нулевого содержимого; исключение при eager fallback и null receiver связанной ссылки, счётчики factory/get 1:0 → 2:1, допустимый внешний null; checked exception, NSEE и null supplier/result в выбранной ветви, тождество исключений. Проверены variance с результатами 67/67/67, вложенный present с empty inner против flattened empty, синхронный Optional.map и ленивый Stream.map до toList; выполнение в вызывающем потоке проверено только для выбранного get и Optional.map. Проверены 16 null-случаев (8 для map/flatMap/filter/or, 2 для orElseGet, 6 для действий), четыре нормально вычисленных фабрики и два действия, прекращение вычисления после первого бросающего аргумента и распространение исключения выбранного действия с сохранением FAIL. Также проверены последовательный stream 0/1, упорядоченный flatten и NPE при обходе null wrapper, типизированные supplier/consumer всех трёх примитивных вариантов, boxing/unboxing и присутствующий ноль, узкие контрасты NaN/signed zero, равенство и hash при изменении конкретного List через alias, сохранённый локальный Optional против двух обращений к меняющемуся источнику. Это ограниченные наблюдения, не полное numeric/parallel/JMM исследование и не проверка конкурентности.

Локальные пробы §§4/5/6/12, включая слова «new empty.filter» в строке OT-10, относятся к историческим свидетельствам G2 и исправлению G1-N2, а не к текущим Bound или Check. В Check роль 03 отдельно проверила корректный predicate на empty: результат empty, счётчик 0. Это новая точечная проба, не повтор полного исторического FilterDemo, не OT17 absent.map и не основание для нового повышения OT-10. В том же Check проверены предпосылки задания §13.1: при hit возвращён hit, s=m=0; при miss выброшен именно IO, s=m=1; or(null) дал NPE в обоих состояниях. С null exceptionSupplier при hit получен hit, при miss после второго вызова storage получен NPE (накопительно s=2,m=1, то есть приращения 1 и 0 относительно предыдущего miss). При бросающем storage callback распространился собственный FAIL, m остался 1. Счётчики накопительные в одной программе, проверены соответствующие изменения по сценариям, а не отдельные JVM или полный интеграционный тест. §13.1 остаётся задачей на предсказание.

Три самостоятельных изолированных отрицательных исходника роли 03 (checked IOException даже при known present, инвариантность `Optional<Integer>` и `Optional<Number>`, checked IOException в mapper) компилировались с `javac --release 21 -encoding UTF-8 -Xlint:all -XDrawDiagnostics T.java` без Werror. Для каждого получен exit 1, stdout пуст, сравнение stderr исходной и повторной компиляций через cmp дало exit 0. Диагностические ключи `compiler.err.unreported.exception.need.to.catch.or.throw` и `compiler.err.prob.found.req` (inconvertible.types) прочитаны вручную, JVM не запускалась. Исторические девять OT и два AS, три случая роли 02, три случая роли 03 и 24 маркера штатного CI — разные области проверки, не сумма.

Роль 03 восстановила шесть точных входов неизменённого runner (не клон) в одном унаследованном окружении: `bash verify.sh` завершился с кодом 0, внешний stderr пуст, stdout только маркер 1 строка/108 байт; повторный маркер совпал по cmp. Отдельная компиляция двух исходников с `javac --release 21 -Xlint:all` и три JVM (default AssertProbe, -ea AssertProbe, default OptionalProbe) завершились с кодом 0, compiler stdout/stderr и JVM stderr пусты; отдельные cmp подтвердили A0 15/190, A1 15/219, OT36/427 (строки/байты), cmp инвентаря до/после дал exit 0. Обе роли 02 и 03 использовали внешние cmp, внутри runner работают три diff -u; отдельные проверки hash/count/compiler stdout внешние, внутренних Werror/encoding/hash/count/compiler stdout assertions нет. 66 наблюдений — не тесты и не сырые строки CI. Исторические en/tr — JVM properties, не нативные OS locales. Нижеследующая граница NOT RUN относится к авторской проверке 02; роль 03 также не повторяла полный исторический FilterDemo и не выполняла полные исследования из этого перечня. Точечные проверки Check не заменяют их; нового исследования окружений или нового исполнения при этой редактуре не было.

**NOT RUN в D-A19b:** полный локальный clone/Gradle/JUnit, все inline snippets и полный исторический набор11 negatives, отдельный -ea OptionalProbe, повтор исторического FilterDemo (его старое evidence сохранено), полные numeric/parallel/collector/null-source матрицы, ORM/JSON/serialization/framework/JMM/JPMS/agents/JIT/GC/JMH, другие JDK/OS/locale/TZ, IDE/Obsidian GUI/HTTP/anchors. Новых tracked runnable/fixture нет; P2 не повышены.
