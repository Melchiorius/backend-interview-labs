# CORE-ANNOTATIONS — метаданные в Java 21: объявление, хранение и чтение

**Назначение.** Аннотация — типизированные метаданные о декларации или использовании типа, а не автоматически исполняемый обработчик. Читатель этой статьи должен уметь предсказать, что проверит компилятор, что окажется в class-файле и что увидит Java Reflection. Норма — [принятый G1 Java 21](../../docs/plans/CORE-ANNOTATIONS-REFLECTION.md), [JLS §9.6](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.6), [§9.7](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.7) и [AnnotatedElement Java SE 21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/AnnotatedElement.html). Исследовательский план — источник G1 evidence; это отдельная учебная статья G2.

**Адресная матрица:** AN-01–AN-17 — 17 P0, AN-18–AN-22 — 5 P1, AN-23–AN-25 — 3 P2, всего **25/25**. В паре с [CORE-REFLECTION](reflection.md) — 53/53. Соседние темы: [интерфейсы и SAM](interfaces.md), [функциональные интерфейсы](functions.md), [наследование классов](inheritance.md), [поля и видимость](access.md), [generics](generics.md), [records](records.md). Аннотации — не замена всем этим контрактам.

## 1. Объявляем тип аннотации: элементы, значения, default (AN-01, AN-02, AN-03, AN-14)

Предположим, архитектура приложения требует маркировать методы как операции определённого уровня доступа. Аннотация описывает **форму данных**, которые автор кода обязан сообщить; отдельная библиотека, компилятор или собственный reflection-код может затем эти данные прочитать.

~~~java
import java.lang.annotation.*;

enum Importance { HIGH, LOW }

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@interface Operation {
    String value();                     // обязательный элемент
    int retries() default 3;           // необязательный элемент
    Importance level() default Importance.HIGH;
    Class<?> resultType() default String.class;
    int[] ports() default {67, 68};
}

class Service {
    @Operation(value = "find", retries = 2, ports = {67})
    String find() { return "found"; }
}
~~~

Синтаксис `@interface` объявляет **annotation interface**; запись `String value();` — **элемент** (метод без параметров), а не поле экземпляра или callback. Обязательному элементу без `default` надо дать значение при использовании. Сокращённая форма `@Operation("find")` допустима, если аннотация имеет элемент `value`, а все остальные элементы (если они есть) имеют значения по умолчанию. `default` — характеристика объявления аннотации, а не вычисляемый конструктор экземпляра.

У annotation interface не тот же набор возможностей, что у обычного интерфейса. Он неявно расширяет `java.lang.annotation.Annotation`; явно задавать extends, параметры типа или объявлять такой интерфейс локально в методе нельзя. Элементы не принимают аргументы или параметры типа, не имеют throws и тела; default methods, static и private methods здесь запрещены. Методы, унаследованные от Annotation, не являются элементами. Нельзя объявлять метод с override-equivalent сигнатурой public/protected метода Object или метода Annotation, например hashCode() или annotationType(). При этом допустимы, в частности, вложенные объявления типов и константы. Пустой annotation interface — marker annotation interface; обычный `interface Marker extends Annotation` сам по себе типом аннотации не становится. Норма — [JLS §9.6 и §9.6.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.6).

Допустимые возвращаемые типы элементов по JLS §9.6.1: примитив, `String`, `Class` (в том числе параметризованный Class), enum, annotation interface либо **одномерный массив** таких типов. Например, `int[]` и `Class<?>[]` подходят, а `Object`, `List<String>`, `String[][]`, `void` и параметр метода — нет. Отсюда compiler-negative G1 `AN_N03` (двумерный массив), `AN_N12` (Object), `AN_N13` (void). **Это ошибки объявления элемента**, а не ошибки reflection или `ClassCastException`.

Нельзя также образовать цикл через типы элементов: `@interface A { A x(); }` или `@interface A { B x(); } @interface B { A[] x(); }` отклонены отдельно с cyclic.annotation.element. Массив не устраняет цикл. В D-A20a отдельные отрицательные компиляции также подтвердили запреты на generic/extends/local annotation interface, параметры/параметры типа/throws методов, default/static/private методы и конфликтующие сигнатуры. Это ограничения именно объявления; обычный [интерфейс](interfaces.md) имеет другой контракт.

Значения элементов подчиняются [JLS §9.7.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.7.1): для примитивов и строк — допустимые константные выражения, для enum — именованные enum constants, для `Class` — class literal, для вложенной аннотации — annotation expression, для массива — соответствующие значения. `Integer.parseInt("2")` и `new String("x")` не станут «константами» только потому, что дадут известный результат: это `AN_N04/AN_N09`, compiler-negative. `@Operation` без обязательного `value` — `AN_N02`; `@Operation(value = null)` — не способ представить отсутствие: G1 `AN_N07` отклоняется компилятором.

Кроме допустимой формы значения требуется совместимость с типом элемента в контексте присваивания. Например, элемент `byte b() default 67;` допустим благодаря сужению константы, тогда как `@A(x=128)` при byte x() отвергнут. Для Class нужен литерал класса, для enum — его константа, а не вычисление метода valueOf; вложенное значение задаётся аннотацией. Для int[] разрешены `@Data(v=67)` (массив из одного значения), `@Data(v={67})` и `@Data(v={})`. Все три формы с корректным типом были проверены.

**Default применяется при чтении**, а не копируется в каждое место использования при компиляции. Он не является default method. В отдельном опыте по [JLS §9.6.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.6.2) объявлен RUNTIME-тип Version с `int value() default 67;`, классы `@Version class Client {}` и `@Version(67) class Fixed {}`. Сначала скомпилированы оба исходника Version.java и Client.java (с Read), затем запущен Read; после изменения default на 68 скомпилирован только Version.java, затем Read запущен в новой JVM. До изменения получено 67:67, после — 68:67. Хеши Client.class, Fixed.class и Read.class остались прежними. Явно указанное значение имеет приоритет. Этот эксперимент не означает, что произвольное изменение контракта аннотации бинарно совместимо.

В принятом `AnnotationsProbe` метаданные `Details` содержат `int[] numbers() default {6,7}`, `Class<?> kind() default String.class`, enum `HIGH` и строковый default. Runtime-строки **AN11–AN14**: `default` / `6:7` / `String` / `HIGH`. Это значения элементов, не доказательство запуска аннотации.

### 1.1 Значения экземпляра аннотации и равенство

Метод annotationType() возвращает именно Class объявленного annotation interface. Вызов getClass() описывает фактический класс объекта, реализация которого не обязана иметь конкретное имя или быть определённым proxy-классом. По [Annotation API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/annotation/Annotation.html) равенство аннотаций определяется одним типом и равными значениями всех элементов: для вложенных аннотаций применяется их equals, для массивов — сравнение содержимого соответствующей перегрузкой Arrays.equals, для остальных — правила соответствующего типа (для float/double — семантика boxed equals). Хеш аннотации — сумма по всем элементам; слагаемое для каждого элемента равно `(127 * name.hashCode()) ^ valueHash`, где name — имя элемента, а valueHash — хеш его значения по контракту Annotation. Для массива используется соответствующая перегрузка Arrays.hashCode. Сравнивать через == или разбирать строку toString как стабильный формат нельзя.

В Probe объявлен RUNTIME Data с int[] v(), Nested n() default @Nested, byte b() default 67, Class<?> c() default String.class и RetentionPolicy p() default RUNTIME. Nested содержит int v() default 67. У D1 написано @Data(v=67), у D2 — @Data(v={67}), у D0 — @Data(v={}). После получения массива через a.v() его элемент заменён на 0; повторное чтение a.v()[0] осталось 67. Проверены a.equals(b), равенство hashCode, a.annotationType()==Data.class, вложенное значение67, default byte/Class/enum и пустой массив D0. Фактическая метка stdout: `data=67:true:true:67:0`. Это не обещание тождества двух объектов. Возвращаемые значения массива защищены от изменения состояния метаданных. См. [equals/hashCode](equality.md) и [неизменяемость](immutability.md).

## 2. Где аннотация разрешена: @Target и TYPE_USE (AN-04, AN-16; AN-20 P1)

~~~java
import java.lang.annotation.*;
import java.lang.reflect.Field;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE_USE)
@interface NonEmptyText {}

class Order {
    @NonEmptyText String label;
}

class AnnotationLookup {
    static boolean typeAnnotated() throws NoSuchFieldException {
        Field f = Order.class.getDeclaredField("label");
        return f.getAnnotatedType().isAnnotationPresent(NonEmptyText.class);
    }
}
~~~

`@Target` задаёт контексты применения. `ElementType.TYPE` — декларация класса/интерфейса/enum/annotation, `FIELD` — декларация поля, `METHOD` — метод, `PARAMETER` — параметр, `TYPE_USE` — использование типа. Эти понятия **не совпадают**. В данном случае `@NonEmptyText` применяется к *типу поля* `String`, а не обязательно к декларации `Field`. Для аннотации, предназначенной только для `TYPE_USE`, `f.getAnnotatedType().isAnnotationPresent(NonEmptyText.class)` читает нужные метаданные, а `f.getAnnotation(NonEmptyText.class)` может вернуть `null`. Принятый G1 демонстрирует именно это: **AN17=true, AN18=true** (вторая строка — результат сравнения с null).

По [ElementType API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/annotation/ElementType.html) TYPE включает также record и annotation interface; TYPE_USE охватывает контексты использования типа **и** объявления классов/интерфейсов и параметров типа. Это часть контракта, а не исключение для случайного примера. TYPE_PARAMETER отдельно относится к объявлению параметра типа, RECORD_COMPONENT — к объявлению компонента record.

**Ловушка:** выражение `@Target(ElementType.TYPE_USE) @interface A {} @A class SomeClass {}` в G1 **успешно компилировалось на Java 21**. Нельзя объявлять его заведомо invalid: правила применения в декларационных контекстах тоньше упрощённого мнемонического «только перед названием используемого типа». Точная норма — [JLS §9.7.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.7.4); ошибка `AN_N01`, напротив, реальна для `@Target(METHOD)` на декларации класса.

Если @Target отсутствует, по [JLS §9.6.4.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.6.4.1) разрешены все декларационные контексты, включая параметры типа и компоненты record, но ни один контекст использования типа (AN-18 P1). Пустой @Target({}) не разрешает ни одного места непосредственного аннотирования декларации/типа; такой тип можно использовать как вложенное значение другой аннотации. Повтор одной константы в Target запрещён. В Probe компилируется `@UseR class TypeDecl<@UseR T, @DefaultC U> {}`, где UseR — RUNTIME TYPE_USE, а DefaultC не имеет @Target/@Retention; classfile содержит объявление класса с UseR и атрибуты CLASS_TYPE_PARAMETER для T и U. Отдельный Extra с NestedOnly, @Target({}) и `@Outer(@NestedOnly(67))` скомпилирован; применение пустого Target к классу, отсутствие Target на аннотации аргумента `List<@A String>` и дубликат ElementType.TYPE в Target дали ошибки компиляции. [AnnotatedType API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/AnnotatedType.html).

### 2.1 Два места хранения, вложенные типы и record

По JLS §9.7.4 аннотация, разрешённая и для декларации поля, и для TYPE_USE, в позиции перед типом поля применяется к обоим. В отдельной проверке Dual имела оба target и RUNTIME: у `@Dual String field;` вызовы Field.isAnnotationPresent(Dual.class) и Field.getAnnotatedType().isAnnotationPresent(Dual.class) дали true. В javap обнаружены отдельно RuntimeVisibleAnnotations и RuntimeVisibleTypeAnnotations с target FIELD.

~~~java
// UseR — RUNTIME, @Target(ElementType.TYPE_USE)
List<@UseR String @UseR []> @UseR [] nested;
~~~

Здесь внешнее измерение массива помечено UseR, тип его элемента List не помечен, аргумент List — массив String[] с помеченным измерением, тип элемента String также помечен. Для чтения от Field.getAnnotatedType() переходим через AnnotatedArrayType.getAnnotatedGenericComponentType() к AnnotatedParameterizedType, затем через getAnnotatedActualTypeArguments()[0] к внутреннему AnnotatedArrayType и его компоненту. В Probe получены true,false,true,true соответственно; javap показал FIELD без location, FIELD с location=[ARRAY, TYPE_ARGUMENT(0)] и FIELD с location=[ARRAY, TYPE_ARGUMENT(0), ARRAY]. Это разные пути внутри типа, а не четыре аннотации декларации поля.

~~~java
// Prop — RUNTIME, @Target({RECORD_COMPONENT, FIELD, METHOD, PARAMETER})
record Implicit(@Prop int x) {}
record Explicit(@Prop int x) {
    Explicit(int x) { this.x = x; }
    @Override public int x() { return x; }
}
record Compact(@Prop int x) { Compact {} }
~~~

Для компонентов record аннотации распространяются на соответствующие автоматически объявленные элементы только при подходящем target: RECORD_COMPONENT — собственно компонент, FIELD — поле, METHOD — неявный accessor, PARAMETER — параметры неявного канонического конструктора или компактного конструктора. На явно объявленный accessor и параметры явного обычного канонического конструктора аннотация компонента не копируется автоматически; их можно аннотировать самостоятельно. Аннотации типа распространяются на соответствующие употребления типов по отдельным правилам. См. [JLS §8.10.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.10.3), [§8.10.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.10.4), [RecordComponent API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/RecordComponent.html) и [records](records.md).

| Record (фактический Probe) | Component | Field | Accessor | Canonical parameter |
|---|---|---|---|---|
| Implicit | true | true | true | true |
| Explicit | true | true | false | false |
| Compact | true | true | true | true |

Таблица относится к конкретной declaration-аннотации Prop, а не ко всем сочетаниям target и формам record. Для type-use самого компонента есть RecordComponent.getAnnotatedType().

## 3. SOURCE, CLASS, RUNTIME: хранение ≠ исполнение (AN-05, AN-06, AN-15; AN-18 P1)

`@Retention` определяет, сохраняется ли конкретное применение аннотации при компиляции и доступно ли оно через соответствующие runtime API. Для таблицы ниже важно правило-исключение из [JLS §9.6.4.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.6.4.2): **аннотация декларации локальной переменной или формального параметра lambda никогда не сохраняется в бинарной форме, независимо от retention**. Аннотация использования типа в этих местах при подходящем retention сохраняется.

| Режим | Смысл для Java 21 | Runtime reflection |
|---|---|---|
| `RetentionPolicy.SOURCE` | Применение аннотации не сохраняется в бинарной форме | Не видна |
| `RetentionPolicy.CLASS` | Применение сохраняется в бинарной форме, кроме указанных declaration-исключений | Не видна стандартным `getAnnotation` |
| `RetentionPolicy.RUNTIME` | Применение сохраняется, кроме указанных declaration-исключений | Доступно через соответствующее runtime API, если такая точка чтения предусмотрена |

~~~java
import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@interface Live {}
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.TYPE)
@interface BinaryOnly {}
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
@interface SourceOnly {}

@Live @BinaryOnly @SourceOnly
class AnnotatedService {}
~~~

Отсюда для `AnnotatedService.class.getAnnotation(Live.class)` ожидается ненулевой объект аннотации, но для `BinaryOnly.class`/`SourceOnly.class` в соответствующем lookup — отсутствие. G1 реально зафиксировал **AN01=parent** для RUNTIME `Family`, **AN09=true** для `SourceMark==null` и **AN10=true** для `ClassMark==null`; оба последних — *значения boolean сравнения*, а не строки ошибок компиляции.

Если @Retention не указан, по [JLS §9.6.4.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.6.4.2) применяется CLASS (AN-18 P1). Метаданные с CLASS могут читать инструменты анализа classfile, но это не доступность через Class.getAnnotation. В историческом G1 отдельный javap -v не выполнялся; теперь есть фактический контраст D-A20a.

### 3.1 Почему RUNTIME недостаточно: декларация против использования типа

В Probe использованы DeclR и DeclC с @Target({LOCAL_VARIABLE, PARAMETER}) и retention RUNTIME/CLASS; UseR, UseC, UseS с TYPE_USE и retention RUNTIME/CLASS/SOURCE. Фрагмент из проверенного метода:

~~~java
@DeclR @DeclC @UseR @UseC @UseS String s = "67";
Function<String,String> f =
    (@DeclR @DeclC @UseR @UseC @UseS String x) -> x + s;
~~~

Временный Probe.java скомпилирован OpenJDK 21.0.12.1 с `javac --release 21 -encoding UTF-8 -g -Xlint:all -Werror -XDrawDiagnostics`, затем запущен; компиляция и JVM завершились с exit 0, оба потока компилятора и stderr JVM пусты. Отдельная команда `javap -v -p -classpath classes Probe D1 TypeDecl` дала exit 0 и пустой stderr. Фрагменты атрибутов из фактического дампа (опущены номера constant pool и диапазоны байткода):

| Место применения | RuntimeVisibleTypeAnnotations | RuntimeInvisibleTypeAnnotations |
|---|---|---|
| Локальная переменная s, target LOCAL_VARIABLE | UseR | UseC |
| Синтетический метод lambda, target METHOD_FORMAL_PARAMETER, param_index=0 | UseR | UseC |

В дампе Probe отсутствовали DeclR/DeclC/UseS и declaration parameter annotation attributes. Номера параметров и диапазоны локальных переменных — наблюдение конкретного javac, не обещание универсальной схемы реализации lambda. В частности, RuntimeVisibleTypeAnnotations у локальной переменной **не означает**, что существует стандартный объект Reflection для произвольной локальной переменной. Синтетический метод также не следует считать стабильным публичным API для чтения lambda.

У класса D1 одновременно стояли @DefaultC (без Retention), @ExplicitC, @ExplicitR и @ExplicitS с явными CLASS, RUNTIME и SOURCE соответственно. В его classfile DefaultC и ExplicitC находятся в RuntimeInvisibleAnnotations, ExplicitR — в RuntimeVisibleAnnotations; ExplicitS не записана как аннотация класса. Ссылка на ExplicitS.class в коде Probe для проверки отсутствия может присутствовать в constant pool — это не сохранённое применение аннотации. Reflection-проверка D1 в порядке ExplicitR/DefaultC/ExplicitC/ExplicitS дала `retention=true,false,false,false`. Исходный пример AnnotatedService выше корректен: для декларации класса исключение о локальных переменных и lambda-параметрах не действует.

**Отдельно:** даже @Retention(RUNTIME) не запускает annotation processor и не выполняет бизнес-логику. Annotation processing (JSR 269) — отдельный API компилятора, а мета-аннотации не являются event listeners и не сканируют classpath. В историческом G1 реальный JSR 269 processor не запускался (AN-22 P1, AN-23 P2). Условное «фреймворк автоматически найдёт @Live» зависит от явно реализованного кода фреймворка.

### 3.2 Минимальный annotation processor: кто и когда читает SOURCE

Инструмент компиляции должен выбрать реализацию Processor (например, через явную опцию -processor либо поддерживаемый механизм discovery/configuration); поддерживаемые типы аннотаций и версию исходника сообщает процессор. [Processor API](https://docs.oracle.com/en/java/javase/21/docs/api/java.compiler/javax/annotation/processing/Processor.html) описывает раунды обработки, входами которых могут быть исходные и class-файлы; после вызова процессор получает последующие раунды, включая последний. SOURCE-аннотация на исходной декларации может быть доступна компиляторной модели, хотя её нет в итоговом classfile. Это не runtime reflection над загруженным классом.

В отдельном временном Mark.java объявлен `@Retention(RetentionPolicy.SOURCE) @Target(ElementType.TYPE) public @interface Mark {}`, а Input.java содержит `@Mark class Input {}`. Фактически использован P.java:

~~~java
import java.util.Set;
import javax.annotation.processing.*;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
@SupportedAnnotationTypes("Mark")
@SupportedSourceVersion(SourceVersion.RELEASE_21)
public class P extends AbstractProcessor {
    public boolean process(Set<? extends TypeElement> a, RoundEnvironment r) {
        System.out.println("round=" + r.processingOver() + ":" + a.size()
            + ":" + r.getElementsAnnotatedWith(Mark.class).size());
        return true;
    }
}
~~~

Сначала скомпилированы P.java и Mark.java с -proc:none в classes. Затем Input.java скомпилирован с `-cp classes -processorpath classes -processor P -d out`; в обеих командах использованы javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics. Оба вызова завершились с exit 0 и пустым stderr; первый stdout пуст, второй содержит фактический вывод самого процессора:

~~~text
round=false:1:1
round=true:0:0
~~~

В первом раунде один поддерживаемый тип и один найденный элемент; последний раунд имеет processingOver=true, без таких элементов. return true означает, что процессор заявляет обработку переданных типов, не что Input прошёл произвольную бизнес-валидацию. Отдельный javap -v -p -classpath out Input не показал Mark, как и следует из SOURCE. JVM с Input не запускалась. Это минимальная явная обработка декларации, не полная проверка автоматического поиска, всех type-use locations, генерации исходников и интеграции в сборку; эти расширенные вопросы остаются AN-23/P2.

## 4. Инспекция через AnnotatedElement: direct, declared, inherited (AN-06, AN-07, AN-08)

Простейший рабочий маршрут — узнать `Class` и запросить объявленную на нём метку:

~~~java
import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Inherited
@interface Family {
    String value();
}

@Family("parent")
class Parent {}
class Child extends Parent {}

@Family("interface")
interface MarkerInterface {}
class ImplementsMarker implements MarkerInterface {}
~~~

Для `Child.class.getAnnotation(Family.class)` результатом станет аннотация `parent`, **поскольку** `Family` отмечена `@Inherited` и лежит на *суперклассе*. Но `Child.class.getDeclaredAnnotation(Family.class)` даст `null`: у самого Child метки нет. G1 **AN02=parent, AN03=true**. `ImplementsMarker.class.getAnnotation(Family.class)` даёт `null`: `@Inherited` не превращает метку интерфейса в аннотацию реализующего класса (AN04=true).

`@Inherited` работает для **аннотаций классов в цепочке superclass**, а не «аннотаций любых методов, полей, implemented interface». Если аннотация **не** имеет `@Inherited`, даже при фактическом наследовании метода нельзя из этого выводить наследование самой метки. G1 child класса без `@Inherited` на `Tag` — **AN05=true**, т.е. `getAnnotation(Tag.class)==null`.

Различие [AnnotatedElement.getAnnotation/getDeclaredAnnotation](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/AnnotatedElement.html) — источник практической ошибки: `getAnnotation` может увидеть унаследованную присутствующую аннотацию, `getDeclaredAnnotation` ищет непосредственно прикреплённую. При этом `isAnnotationPresent(A.class)` опирается на семантику присутствия, а не на «уже был вызван scanner». G1 **AN20=true** для наличия `Details` на Parent. Для отдельных методов и полей логика inheritance зависит от контракта соответствующего AnnotatedElement; нельзя механически переносить class-inheritance на Method.

В [AnnotatedElement API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/AnnotatedElement.html) важно различать четыре отношения. Directly present — сама метка записана в соответствующем runtime-visible атрибуте элемента. Indirectly present — повторяемая метка находится внутри единственного контейнера своего типа на элементе. Present — непосредственно присутствующая либо, если её тип непосредственно отсутствует на классе и допускает наследование, присутствующая на суперклассе. Associated — непосредственно или косвенно присутствующая либо, если обе формы отсутствуют на классе и тип наследуем, associated на суперклассе. Эти правила не обходят интерфейсы.

| Запрос | Отношение | Когда ничего не найдено |
|---|---|---|
| getDeclaredAnnotation(A.class) | directly present | null |
| getDeclaredAnnotations() | directly present | пустой массив |
| getDeclaredAnnotationsByType(A.class) | directly или indirectly present | пустой массив |
| getAnnotation(A.class), isAnnotationPresent(A.class) | present | null, false соответственно |
| getAnnotations() | present | пустой массив |
| getAnnotationsByType(A.class) | associated | пустой массив |

isAnnotationPresent не раскрывает контейнер: он эквивалентен проверке getAnnotation на ненулевое значение. Наследование метода — иной механизм: в Probe Parent.m() был public и отмечен @ExplicitR, InheritedMethod не переопределял m(), а OverrideMethod переопределял без @ExplicitR. При getMethod("m") первый вернул Method с declaringClass Parent и его меткой, второй — Method с declaringClass OverrideMethod без метки. Фактическая метка `method=Parent:true:OverrideMethod:false`. Не произошло копирования аннотации на override. См. [reflection](reflection.md) и [inheritance](inheritance.md).

## 5. Повторяемые аннотации и содержащий тип (AN-09, AN-10; AN-21 P1)

Повторение `@Tag("alpha") @Tag("beta")` требует **контейнерной** аннотации, способной содержать массив нужного типа:

~~~java
import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Repeatable(Tags.class)
@interface Tag { String value(); }

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@interface Tags { Tag[] value(); }

@Tag("alpha")
@Tag("beta")
class Task {}
~~~

При нескольких повторениях Tag на одном элементе [JLS §9.7.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.7.5) требует логической замены их одним применением Tags с массивом этих меток в исходном порядке. Тип Tags объявляет автор; компилятор создаёт применение контейнерной аннотации, а не её новый тип. Поэтому запросы **различаются**:

| Java reflection запрос | Результат для Task в этом примере |
|---|---|
| `Task.class.getDeclaredAnnotation(Tag.class)` | `null` — напрямую объявленного одиночного Tag нет |
| `Task.class.getDeclaredAnnotationsByType(Tag.class)` | Массив из **2** элементов |
| `Task.class.getAnnotation(Tags.class)` | Ненулевой container с `value().length==2` |
| `Task.class.getAnnotationsByType(Tag.class)` | Массив из **2** элементов, учитывая правила presence/inheritance |

В G1 **AN06=2 / AN07=2 / AN08=true / AN22=alpha** — отсюда и контрпример к ложному утверждению «`getDeclaredAnnotation(Tag)==null` означает, что тега нет». Дополнительные distinctions `getAnnotationsByType` и `getDeclaredAnnotationsByType` раскрыты в [Javadoc AnnotatedElement](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/AnnotatedElement.html). Поведение при одновременном `@Repeatable` и `@Inherited` требует согласованной политики для *самой повторяемой* аннотации и container; не обещайте, что примеры без `@Inherited` автоматически работают одинаково для всех subclass chains (AN-21 P1).

**Условия корректного контейнера** по [JLS §9.6.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.6.3). Для repeatable A и container AC должны выполняться все шесть условий:

1. AC.value() возвращает именно A[].
2. Другие элементы AC имеют default.
3. Retention AC не короче retention A (SOURCE, CLASS, RUNTIME в порядке увеличения времени сохранения).
4. Контексты AC не шире A. Для ANNOTATION_TYPE в AC у A достаточно ANNOTATION_TYPE/TYPE/TYPE_USE, для TYPE — TYPE/TYPE_USE, для TYPE_PARAMETER — TYPE_PARAMETER/TYPE_USE; каждый другой вид контекста, указанный для AC, должен присутствовать и у A. Отсутствующий Target трактуется по общему правилу декларационных контекстов. Более узкая применимость AC может ограничить места, где A разрешено **повторять**, даже если одиночная A там допустима.
5. Если A имеет @Documented, AC тоже должна иметь её.
6. Если A имеет @Inherited, AC тоже должна иметь её. Для двух последних условий обратное требование отсутствует.

Проверены неправильный value, обязательный дополнительный элемент, слишком короткий retention, несовместимый target, отсутствующие Inherited/Documented у контейнера и конфликт нескольких A с явно записанным AC на том же элементе. В Extra у Reduced target TYPE/METHOD, у ReducedContainer — только METHOD. Одиночная Reduced на классе и две на методе компилируются; две на классе отклонены отдельно. Дополнительный положительный контраст: @Inherited/@Documented только на контейнере законны.

### 5.1 Repeatable и Inherited: почему списки не сливаются

Для отдельного Probe оба типа Tag и Tags имеют @Inherited, RUNTIME и TYPE, Tag имеет @Repeatable(Tags.class). Схема:

~~~java
@Tag("a") @Tag("b") class Base {}
class Child extends Base {}
@Tag("c") class Single extends Base {}
@Tags({}) class Empty extends Base {}
~~~

| Класс | getAnnotation(Tag) | isAnnotationPresent(Tag) | getDeclaredAnnotationsByType(Tag) | getAnnotationsByType(Tag) | getAnnotation(Tags).value().length |
|---|---|---|---|---|---|
| Base | null | false | a,b | a,b | 2 |
| Child | null | false | пусто | a,b | 2 |
| Single | c | true | c | c | 2 |
| Empty | null | false | пусто | a,b | 0 |

Все пять столбцов проверены в Probe для четырёх классов. Base имеет непосредственно только Tags; одиночный запрос Tag не раскрывает его. Child получает associated Tag из Base, но не одиночный Tag. Single имеет локальную Tag, поэтому associated-список не сливается с a,b; отдельный запрос контейнера Tags по present всё ещё видит наследуемый контейнер Base. У Empty контейнер непосредственно есть, но в нём нет ни одной Tag, следовательно нет локальной directly/indirectly present Tag, препятствующей наследованию associated tags. При этом запрос самого Tags возвращает собственный пустой контейнер. Порядок элементов ByType соответствует порядку значений контейнера. Эта матрица — часть общей темы presence в [CORE-REFLECTION](reflection.md); здесь не исследуются иные правила reflection или изменения бинарных версий repeatable-типов.

Ошибки повторения могут быть **статическими**: неповторяемую метку нельзя просто повторить (G1 `AN_N05`), неправильный контейнер с `String[] value()` вместо `Tag[]` — `AN_N06`; оба дают тематические diagnostics, а не `getAnnotation()==null`.

## 6. Стандартные аннотации: проверяемый контракт, не runtime hooks (AN-11, AN-12, AN-13; AN-19 P1)

| Аннотация | Фактический эффект / предел |
|---|---|
| `@Override` | Компилятор проверяет, что метод действительно переопределяет/реализует подходящий метод; неверное применение → ошибка javac |
| `@FunctionalInterface` | Компилятор проверяет функциональность интерфейса (контракт SAM), но лямбда возможна и без этой метки |
| `@Deprecated(since="21", forRemoval=false)` | Сообщает о нежелательности использования API; javac/javadoc и конкретные инструменты могут использовать метаданные |
| `@SuppressWarnings("deprecation")` | Предлагает подавить поддерживаемые компилятором предупреждения в пределах допустимой области, но не исправляет программу и не запрещает исключения |
| `@Documented` | Директива инструментам документации включать аннотацию в generated docs, **если** документация генерируется и аннотация применима |
| `@SafeVarargs` | Обещание автора о безопасном использовании varargs из непереопределяемого контракта; специальная компиляторная проверка по JLS, не blanket safety |
 
~~~java
@FunctionalInterface
interface Op { int apply(int value); }

class ParentAction {
    String name() { return "base"; }
}
class ChildAction extends ParentAction {
    @Override
    String name() { return "child"; }
}

@Deprecated(since = "21", forRemoval = false)
class LegacyAction {}

class ApiExample {
    @SuppressWarnings("deprecation")
    static Object legacy() { return new LegacyAction(); }
}
~~~

G1 **AN19=68** после `value -> value + 1` с аргументом 67. При этом `@FunctionalInterface` не трансформирует выполнение лямбды; невалидный двухабстрактный интерфейс с меткой отклоняется компилятором `AN_N11`. G1 `AN16=true` — `getDeclaredAnnotation(Override.class)==null` для метода; это **не** означает, что `@Override` игнорируется компилятором: его назначение статическое (и retention SOURCE). Неверное `@Override` — `AN_N10` с диагностикой `method.does.not.override.superclass`.

**Историческое уточнение G1-N2 (AN-13):** исследовательский Java-source действительно показывал @Documented и @Override, но не выполнял javadoc и не содержал отдельного trace @Deprecated/@SuppressWarnings. Те результаты G1 нельзя считать выводом этих инструментов. В D-A20a отдельные проверки выполнены и описаны ниже.

По [JLS §9.6.4.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.6.4.4) @Override разрешён не только при переопределении метода supertype: подходит также override-equivalent сигнатура public метода Object, например `interface Contract { @Override boolean equals(Object o); }`, и явный accessor record-компонента (`@Override public int x() { return x; }` в §2). Оба положительных контраста проверены в Probe; `interface T { @Override void x(); }` без подходящего метода отклонён.

@SafeVarargs допустим для varargs-конструкторов и varargs-методов, объявленных static, final или private; final у класса сам по себе недостаточен. Probe/Extra скомпилировали допустимые static/constructor/private/final формы, а отдельные отрицательные компиляции — метод без требуемого модификатора в final class и метод без varargs — дали varargs.invalid.trustme.anno с разными причинами. Это утверждение автора, а не проверенное компилятором доказательство отсутствия heap pollution. См. [JLS §9.6.4.7](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.6.4.7), [generics](generics.md) и [функции](functions.md).

Deprecated с forRemoval=true сообщает о намерении удалить API; обычное deprecation и removal — разные категории предупреждений. SuppressWarnings распространяется на отмеченную декларацию и её части; подавление deprecation не подавляет removal и наоборот. В отдельном Warn.java четыре метода вызывали Old.old() (@Deprecated) и Old.gone() (@Deprecated(forRemoval=true)): без подавления, с deprecation, с removal, с обоими ключами. Команда javac --release 21 -encoding UTF-8 -Xlint:all -XDrawDiagnostics без -Werror дала exit 0, пустой stdout и четыре предупреждения:

| Метод | Фактические предупреждения |
|---|---|
| both | has.been.deprecated; has.been.deprecated.for.removal |
| dep | has.been.deprecated.for.removal |
| rem | has.been.deprecated |
| neither | нет |

Это намеренная компиляция с предупреждениями, не отрицательный пример и не доказательство безопасности. JVM для неё не запускалась. См. [JLS §9.6.4.5–6](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.6.4.5).

Аннотация @Documented сама относится к объявлению annotation interface: это не флаг @Retention(RUNTIME) и не JSR269 processor. В отдельном опыте Shown.java содержал public @interface Shown с @Documented и SOURCE, Hidden.java — public @interface Hidden с RUNTIME, но без @Documented, Sample.java — @Shown @Hidden public class Sample. Команда `javadoc -quiet -Xdoclint:none -encoding UTF-8 -d html Shown.java Hidden.java Sample.java` (21.0.12.1) завершилась с exit 0, пустыми stdout и stderr. В class signature сгенерированного Sample.html присутствует @Shown, но нет @Hidden. Это результат чтения HTML-файла, не проверка его отображения в GUI или всех doclet. Retention и Documented отвечают за разные потребители метаданных.

## 7. Compiler-negative ≠ runtime absence (AN-17)

В принятом G1 рецензент 04 воспроизвёл **19/19 изолированных javac-negative** для суммарной пары тем. Из них на аннотации приходятся `AN_N01–N15, AN_N19–N20`, а ещё два — на необработанные checked exception reflection. Это **исторический local G1/04**, не запуск каждого snippet из этой статьи в штатном GitHub CI.

| Контрпример | Что именно отклоняет компилятор |
|---|---|
| `@Target(METHOD)` применён к классу | Target not applicable — `AN_N01` |
| Обязательный элемент пропущен | Missing default/value — `AN_N02` |
| `String[][] value()` / `Object value()` / `void value()` | Invalid element type — `AN_N03/12/13` |
| `Integer.parseInt("2")` / `new String("x")` как annotation value | Not allowable annotation constant — `AN_N04/09` |
| Повторение неповторяемой аннотации / неверный container | `AN_N05/06` |
| `null` / несоответствующий numeric literal / duplicate named values | `AN_N07/08/14/15` |
| Некорректные `@Override` / `@FunctionalInterface` | `AN_N10/11` |
| `@Retention` или `@Inherited` использованы на обычном классе | `AN_N19/20` |

Но `@Retention(CLASS)` на **самой аннотации** и `getAnnotation()==null` во время исполнения — полностью корректны и не являются javac-negative. Аналогично `@Target(TYPE_USE)` на классе в исследованном случае — **compile-positive**, см. §2. Категории диагностик привязаны к G1 изолированным исходникам, а не к необязательному отдельному negative runner.

## 8. Воспроизводимая трасса принятого G1 (23 stdout)

Полный [опубликованный AnnotationsProbe.java](../../examples/core/annotations-reflection/src/AnnotationsProbe.java) воспроизводит [G1 §6.1](../../docs/plans/CORE-ANNOTATIONS-REFLECTION.md), а [точный stdout fixture (23 строки)](../../examples/core/annotations-reflection/annotations.expected.stdout) закрепляет ожидаемые результаты. Исторически программу отдельно исполняла 04 на OpenJDK 21.0.12.1 с `javac --release 21 -Xlint:all` без предупреждений. Теперь [общий Java21/JPMS runnable](../../examples/core/annotations-reflection/README.md) и [verify.sh](../../examples/core/annotations-reflection/verify.sh) действительно опубликованы: AN probe занимает **один из четырёх самостоятельных JVM-процессов**, а 23 строки — не 23 JUnit-теста.

| Наблюдения | Что доказывают в границах примера |
|---|---|
| AN01–AN05 | Видимость `Family` на классе/child и отсутствие наследования через interface/non-Inherited Tag |
| AN06–AN08, AN22 | Repeatable container и различие `ByType` от single `getDeclaredAnnotation` |
| AN09/AN10 | SOURCE/CLASS метки не видны через runtime Class.getAnnotation |
| AN11–AN14 | Default String/int[]/Class/enum annotation elements |
| AN15/AN16 | Declaration annotation на методе vs SOURCE-`@Override` runtime null |
| AN17/AN18 | Type-use annotated Field type vs declaration annotation Field |
| AN19/AN20/AN23 | SAM lambda, isAnnotationPresent, annotationType identity |
| AN21 | Отсутствие declared Tag на child |

Исторические исследования JPMS и reflection представлены в отдельной [CORE-REFLECTION](reflection.md); **не** делайте вывод, что всякий reflection lookup автоматически читает CLASS retention.

## 9. Матрица адресного покрытия 25/25

| ID | P | Раздел и проверяемый механизм |
|---|---|---|
| AN-01 | P0 | §1: `@interface` как annotation interface и элементы без аргументов |
| AN-02 | P0 | §1: разрешённые annotation element types и `AN_N03/12/13` |
| AN-03 | P0 | §1: required/default, compile constants и отрицательные примеры |
| AN-04 | P0 | §2: `@Target` vs `TYPE_USE`, правильный positive/negative |
| AN-05 | P0 | §3: SOURCE / CLASS / RUNTIME по JLS и AN09/10 |
| AN-06 | P0 | §3–4: getAnnotation/isAnnotationPresent runtime annotation |
| AN-07 | P0 | §4: declared vs inherited lookup, AN02/03 |
| AN-08 | P0 | §4: `@Inherited` только по class-superclass, AN04/05 |
| AN-09 | P0 | §5: @Repeatable container type, AN06/07 и AN_N06 |
| AN-10 | P0 | §5: getAnnotationsByType vs getDeclaredAnnotation и container |
| AN-11 | P0 | §6: @Override static checking, AN16/AN_N10 |
| AN-12 | P0 | §6: @FunctionalInterface/SAM, AN19/AN_N11 |
| AN-13 | P0 | §6: @Deprecated/@SuppressWarnings/@Documented и честный N2 |
| AN-14 | P0 | §1: enum/Class/array-valued elements, AN12–14 |
| AN-15 | P0 | §3: RUNTIME ≠ JSR269 processing |
| AN-16 | P0 | §2: AnnotatedType vs Field annotation, AN17/18 |
| AN-17 | P0 | §7: compiler-negative ≠ runtime absent metadata |
| AN-18 | P1 | §2–3: отсутствующие @Target/@Retention и CLASS default |
| AN-19 | P1 | §6: javadoc/@Documented и @Deprecated/@SuppressWarnings — G1 tools NOT RUN; ограниченные фактические проверки D-A20a |
| AN-20 | P1 | §2: TYPE_USE generics/records/arrays beyond single field — G1 NOT RUN; фактические пути и record-контраст D-A20a |
| AN-21 | P1 | §5: inherited repeatable/container semantics — G1 отдельная matrix NOT RUN; матрица четырёх классов D-A20a |
| AN-22 | P1 | §3: JSR269 processors/source retention — G1 не исполнялись; минимальный явный processor D-A20a |
| AN-23 | P2 | §3: G1 реальный annotation processor/сборочные генерации NOT RUN; минимальный processor проверен в D-A20a, полноценная генерация и сборочная интеграция NOT RUN |
| AN-24 | P2 | §3: corrupted metadata/enum/error recovery NOT RUN |
| AN-25 | P2 | §3: библиотеки Spring/AOP/ORM annotation semantics NOT RUN |

## 10. Нормативные источники и честные ограничения

**A:** [JLS21 §9.6](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.6), [§9.7](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.7), [§9.6.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.6.4), [AnnotatedElement API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/AnnotatedElement.html), [@Repeatable](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/annotation/Repeatable.html), [@Inherited](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/annotation/Inherited.html), [@Deprecated](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Deprecated.html), [@SuppressWarnings](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/SuppressWarnings.html), [@Documented](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/annotation/Documented.html). **C:** реальные формулировки вопросов [Q-HRUDAY](https://github.com/Hruday-Boppa/Core-Java-Interview-Questions-List/blob/main/README.md), [Q-TEAMLEAD](https://github.com/teamlead/java-interview-questions/blob/main/README.md), [Q-CHERNYSHOV-RU](https://github.com/Shell26/Java-Developer/blob/master/core.md) мотивируют обучение, **не** гарантии JLS и не частотную статистику.

**Исторически выполнено G1/04:** один `AnnotationsProbe` с **23/23 stdout**, один `ReflectionProbe` с **34/34 stdout**, два отдельных настоящих JPMS module-path запуска по **3/3** (всего **4 JVM / 63 подписанные stdout строки ≠ 63 JUnit-теста**), отдельно **19/19** тематических compiler-negative по `compiler.err.*` **вне обычного CI**. Это исходная исследовательская база, не означает запуск всех иллюстраций этого Markdown автоматически.

**После технической интеграции:** [полный runner](../../examples/core/annotations-reflection/README.md) опубликован с **10 Java21 source** (две classpath-программы и восемь файлов двух настоящих JPMS named-module вариантов), [четырьмя stdout-эталонами](../../examples/core/annotations-reflection/README.md) и [verify.sh](../../examples/core/annotations-reflection/verify.sh). [Технический CI #45020360437](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45020360437) завершился **SUCCESS** на *своём* exact technical HEAD `5c1bb8cbf2fc46d7c9229df9989ce73ca1f4a048`. **[Итоговый CI #45021178223](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45021178223) завершился SUCCESS** на последующем author HEAD `b46335704bfce17b198f64aec68a9ff701bae3ef`: Gradle/JUnit, **3 компиляции** `javac --release 21 -Xlint:all` (classpath + 2 module-path варианта), **4 JVM и 4 точных `diff -u`**. Этот успешный запуск относится **только к указанному SHA**; это не результат последующей редакторской версии. [PR #172](https://github.com/Melchiorius/backend-interview-labs/pull/172) позднее получил [G3 PASS](https://github.com/Melchiorius/backend-interview-labs/pull/172#pullrequestreview-6012288137), [G4 PASS](https://github.com/Melchiorius/backend-interview-labs/pull/172#pullrequestreview-6012334563) на HEAD 7cd3fd90a22eb5c78becf7ba65aad6383e98f5a1 и [решение G5](https://github.com/Melchiorius/backend-interview-labs/pull/172#issuecomment-7079391566); опубликован squash aa183b3b1bdba3c5eed8163e4b10aee82a043092. На исходном для D-A20a main 7e7640b83454168b4eeef607ad61e61b0eca5af7 [CI #46163530712](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46163530712) завершился SUCCESS 34/34; в фактическом логе подтверждены checkout этого коммита и запуск runner с итоговым маркером. Сам runner выводит только маркер, а не 63 строки фактического stdout четырёх JVM. **NOT RUN в этих positive CI:** 19 isolated G1 compiler-negative, компиляция *всех* inline Java snippets статьи, JSR269 processor, `javap -v` class-file investigation, `javadoc` HTML generation, отдельный `javac -Xlint:deprecation` trace, иные JDK/vendor/OS, альтернативные JPMS graphs, classloader/agents, Spring/AOP/ORM, JMH/JIT/GC, GUI/HTTP/Obsidian anchors и P2. Ни один из этих пунктов не объявляется выполненным из-за публикации runner.

**Фактическая проверка D-A20a (02).** На Debian OpenJDK/javac/javap/javadoc 21.0.12.1 проверены два адаптированных временных Java-исходника Probe.java и Extra.java строгой компиляцией и отдельными JVM (12 строк stdout: 11 от Probe и одна от Extra; это не 12 тестов), 32 изолированные отрицательные компиляции (exit 1, stdout пуст, тематические ключи сверены по выводу; число вызовов не равно числу диагностических сообщений), javap с выбранными classfile атрибутами, изменение default при отдельной перекомпиляции, явный JSR269 processor, отдельная компиляция с предупреждениями и генерация HTML javadoc. Это не повтор всех 19 исторических G1 negatives и не запуск каждого фрагмента статьи. Полные временные исходники, команды, реальные результаты, диагностические ключи и SHA-256 — [приложение проверки 02](https://github.com/Melchiorius/backend-interview-labs/issues/381#issuecomment-7242277230). Исторические 19 отрицательных компиляций G1, новые 32 и маркеры EXPECTED REJECTION штатного CI не суммируются.

Общий runner проверен ролью 02 без инструментирования на 15 восстановленных входных файлах с точными Git blob SHA и режимами (не полный клон). В исходном окружении, LC_ALL=C/TZ=Pacific/Honolulu и LC_ALL=C.utf8/TZ=Asia/Tokyo все три запуска exit 0, внешний stderr пуст; скрипт проверяет код завершения и stderr компилятора/JVM, четыре diff -u фактических stdout, печатает только маркер. Для отдельного получения самих трасс при каждом окружении заново выполнены три команды javac --release 21 -Xlint:all и четыре запуска JVM с теми же входами и параметрами, включая два настоящих module-path запуска. Все exit 0, отдельно захваченные compiler stdout/stderr и JVM stderr пусты, все четыре полных stdout побайтно равны эталонам. Измеренные размеры AN23/233, RF34/467, exportonly3/47, opens3/26 байт и SHA-256 приведены в приложении; внешний маркер имеет одну строку (110 байт), это не сами 63 наблюдения. Эффективные locale/zone/charset измерены только в отдельном Probe (en_US/Etc/UTC/UTF-8, en_US/Pacific/Honolulu/UTF-8, en/Asia/Tokyo/UTF-8), не внутри runner JVM. Доступны C, C.utf8, POSIX; не полная матрица окружений.

**Независимая практическая проверка D-A20a (03).** На OpenJDK 21.0.12.1 роль 03 отдельно проверила адаптированный Boundary.java: `javac --release 21 -encoding UTF-8 -g -Xlint:all -Werror -XDrawDiagnostics`, запуск JVM и `javap -v -p` завершились с кодом 0; stdout и stderr компилятора, stderr JVM и javap пусты, stdout JVM — 12 строк / 353 байта. В первом временном варианте вспомогательный класс Inherited затенял одноимённую аннотацию: компиляция завершилась с кодом 1 и двумя ошибками, попытки запуска JVM и javap — с кодом 1 из-за отсутствующего класса. После переименования в InheritedChild получен указанный успешный результат; это не дефект репозитория и не случай из набора отрицательных компиляций. Extra.java и LocalDual.java проверены отдельно строгой компиляцией и запуском: всего 12+1+1 = 14 строк наблюдений, не тестов. Исходники, команды и результаты — [отчёт независимой проверки 03](https://github.com/Melchiorius/backend-interview-labs/pull/382#issuecomment-7242491132).

Для AN05 в Boundary роль 03 проверяла Python-утверждениями конкретные секции атрибутов javap, а не наличие имён в constant pool. Для локальной переменной и формального параметра лямбды отсутствуют применения декларационных DR/DC и SOURCE US; UR/UC представлены видимыми/невидимыми атрибутами типа LOCAL_VARIABLE и METHOD_FORMAL_PARAMETER (у наблюдаемого synthetic-метода param_index=0). У обычного параметра, напротив, есть RuntimeVisibleParameterAnnotations DR и RuntimeInvisibleParameterAnnotations DC наряду с атрибутами типа UR/UC; reflection даёт DR=true, UR=true, DC=false. У Marked видима RM, невидимы DefaultMark (CLASS по умолчанию) и CM, применение SM отсутствует. В отдельном LocalDual аннотация RUNTIME с обоими target LOCAL_VARIABLE и TYPE_USE представлена видимым атрибутом типа LOCAL_VARIABLE, без хранения декларационной аннотации; stdout — 67. Эти наблюдения не гарантируют универсальную раскладку synthetic-метода или наличие стандартного Reflection API для локальной переменной. Дополнительно проверены dual-target и вложенные пути типа, три формы record, равенство/хеш/защитная копия массива, наследуемый и переопределённый методы, отсутствие наследования от интерфейса, Base/Child/Single/Empty, специальные соответствия target и суженная применимость контейнера, SafeVarargs и явный accessor record. Это не полная матрица.

Роль 03 выполнила 33 отдельные отрицательные компиляции разных исходников (один вызов на каждый, exit 1, stdout пуст): 30 с одной ошибкой и три с двумя, всего 36 диагностических сообщений об ошибках. Для первых 28 проверены exit/stdout, сравнение с заранее выбранными ключами вывело 25/28 совпадений; для Computed, FinalClassSafe и NonVarargsSafe фактические тематические ключи сверены вручную без повторного запуска. Для последних пяти проверены exit/stdout и вручную сверены ключи. Не все ключи проверялись машинными утверждениями. Исторические 19 G1, 32 случая 02, 33 случая 03 и 24 маркера EXPECTED REJECTION штатного CI — отдельные наборы, их нельзя складывать; неудачная первая компиляция временного позитивного примера сюда не входит.

В отдельном опыте 03 с изменением default перекомпилирован только тип аннотации, хеши трёх клиентских class-файлов неизменны, результат 67:67 → 68:67; это не доказательство общей бинарной совместимости. Warn скомпилирован без Werror (exit 0, четыре предупреждения deprecation/removal), JVM не запускалась. Первый javadoc завершился с кодом 0 и предупреждением об отсутствующем комментарии конструктора; после добавления документированного конструктора итоговый запуск exit 0 с пустыми потоками вывода. В фактической HTML-сигнатуре видна SOURCE-аннотация Shown с Documented, RUNTIME-аннотация Hidden без Documented не показана; GUI и другие doclet не проверялись. Для явного процессора использованы `-proc:none`, затем `-processor P`, со строгими флагами `--release 21 -encoding UTF-8 -Xlint:all -Werror` (без -XDrawDiagnostics). Обе компиляции завершились с кодом 0 и пустым stderr; stdout первой пуст, stdout второй содержит две строки: false:1:1 и true:0:0 (без префикса round=, в отличие от опыта 02). Отдельный javap также завершился с кодом 0 и пустым stderr; применение Mark в дампе Input отсутствует. JVM, генерация и сборочная интеграция процессора не проверялись.

Роль 03 также выполнила три неизменённых запуска runner без инструментирования на 15 восстановленных точных входах (не клон): исходное окружение, C/Honolulu и C.utf8/Tokyo, все exit 0, внешний stderr пуст, stdout — только маркер (1 строка / 110 байт). Отдельные девять компиляций и двенадцать запусков JVM с теми же входами и флагами дали при каждом окружении четыре точных совпадения stdout с эталонами: AN23/233, RF34/467, exportonly3/47, opens3/26 (строки/байты); stdout/stderr компилятора и stderr JVM пусты, инвентарь входов неизменен, два из четырёх JVM-запусков в каждом окружении — настоящие named-module процессы. Это отдельно захваченные повторные трассы, а не внутренний необработанный вывод runner. Сам runner проверяет коды завершения, stderr компилятора и JVM, четыре diff -u и печатает маркер; внутри нет явной проверки encoding, Werror, количества строк, хешей или пустоты stdout компилятора. Эффективные locale/TZ/charset измерены только в отдельном Boundary; доступные нативные locale ограничены C, C.utf8, POSIX. 63 наблюдения за один набор четырёх stdout — не тесты. Проверка не расширяет scope на Reflection/A20b.

**NOT RUN в D-A20a:** полный локальный clone/Gradle/JUnit, компиляция всех inline snippets и повтор всех исторических negatives, полная target/retention матрица, corrupted metadata, общая бинарная эволюция кроме указанного опыта default, полноценная генерация/сборочная интеграция processor, framework/agents/classloader, альтернативные JPMS graphs и JDK/OS, JIT/GC/JMH, GUI/HTTP/anchors. Никакой новый runnable не добавлен; Reflection и JPMS не объявляются повторно исследованными по всем механизмам.

## Самопроверка

1. Метка с RUNTIME и target LOCAL_VARIABLE стоит перед String s в методе. Будет ли она записана в classfile? А если добавить TYPE_USE и применить её к явному типу String?
2. @Inherited @Repeatable(Tags.class) Tag и её контейнер имеют RUNTIME и TYPE, Base содержит две Tag ("a","b"), Child extends Base имеет только @Tags({}). Что покажут getAnnotation(Tag.class), getDeclaredAnnotationsByType(Tag.class), getAnnotationsByType(Tag.class) и getAnnotation(Tags.class)?
3. Элемент byte n() имеет default 67. Можно ли записать @A(n=128)? Если не указать n и после компиляции поменять только default на 68, какое значение прочитает новая JVM с обновлённым типом аннотации?
4. Достаточно ли @Retention(SOURCE), чтобы автоматически запускался processor? Почему @Documented с SOURCE может появиться в HTML?

> [!note]- Ответы
> 1. Declaration-аннотация не сохраняется при любом retention. Для применимой type-use аннотации RUNTIME type attribute сохраняется, но стандартного объекта Reflection для локальной переменной нет (§3.1).
> 2. null, пустой массив, массив a,b, собственный пустой Tags соответственно (§5.1). Пустой контейнер сам по себе не создаёт косвенно присутствующих Tag.
> 3. 128 несовместимо с byte; отсутствие явного значения позволяет прочитать новый default 68 (§1). Это не общий контракт бинарной эволюции.
> 4. Нет: нужен выбранный инструментом processor и соответствующий контекст обработки. Javadoc читает исходную декларацию, а Documented управляет включением в документацию независимо от runtime retention (§3.2, §6).
