# CORE-INHERITANCE — наследование, перегрузка и переопределение в Java 21

**Java SE 21.** Исследовательская основа: [матрица CORE-INHERITANCE](../../docs/plans/CORE-INHERITANCE.md) (IH-01–IH-25). Для понимания достаточно знать классы, объекты и ссылочные типы: [CORE-CLASSES](classes.md), [CORE-TYPES](types.md).

## Зачем нам наследование и что именно оно обещает

Представим, что сервис работает с объектами разных видов документов. Общий код может принимать базовый тип `Document`, а конкретные объекты по-разному реализуют операцию `render()`. Наследование позволяет определить отношение *подтип — надтип*: там, где контракт требует `Document`, можно передать подходящий `PdfDocument`. Но этот факт сам по себе **не** означает, что любой метод одноимённого подкласса будет вызван автоматически.

Особенно важно различить три вопроса:

1. **Доступно ли объявление и какую перегрузку выбирает компилятор?** Это зависит от типов выражений и аргументов, правил доступа и поиска методов.
2. **Если выбран метод экземпляра, какую переопределяющую реализацию исполнить?** Здесь обычно имеет значение фактический класс объекта во время выполнения.
3. **А если это поле или `static` метод?** Для них нет такого виртуального переопределения: статическая типизация определяет выбранный член.

Смешение этих этапов и порождает ошибочные ответы вроде «Java всегда вызывает метод по классу реального объекта». Точное языковое описание — [JLS 21 §15.12](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.12).

## Иерархия, extends и границы наследования

`extends` у класса объявляет его непосредственный суперкласс. Обычный класс может непосредственно расширять **не более одного класса**, но может реализовывать несколько интерфейсов через `implements`:

```java
interface Exportable { void export(); }
interface Auditable { void audit(); }

class Document { }

class Report extends Document implements Exportable, Auditable {
    @Override public void export() { }
    @Override public void audit() { }
}
```

`Report` является подтипом `Document` и реализует два интерфейсных контракта. Запись `class Report extends Document, Other {}` не допускается: в Java нет двух прямых *классов*-супертипов через `extends`. Правила множественного наследования интерфейсов и их `default`-методов подробно разобраны в [CORE-INTERFACES](interfaces.md).

**Исключение, которое часто забывают:** у самого `java.lang.Object` **нет суперкласса**. Если у обычного объявления класса нет `extends` (и это не `Object`), его непосредственным суперклассом считается `Object`. Следовательно, фраза «каждый класс явно расширяет другой класс» неверна. Например, у `class Document {}` непосредственный суперкласс — `Object` без явной записи `extends Object` ([JLS 21 §8.1.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.1.4)).

Здесь речь об обычных классах; специальные правила enum и record рассмотрены в [CORE-ENUMS](enums.md) и [CORE-RECORDS](records.md).

При наследовании класс получает доступные для наследования члены в соответствии с правилами JLS §8.2: важны модификаторы, пакет и объявления самого подкласса. `private` член родителя **не наследуется**, а package-private член из чужого пакета не становится наследуемым доступным API. **Конструкторы не наследуются вообще**: у подкласса собственные конструкторы, которые вызывают конструктор суперкласса по правилам цепочки создания. Не следует отождествлять наследование и простое копирование текста родительского класса.

**Член класса, доступ к имени и состояние объекта — разные вещи.** Например, `class Parent { private int code = 67; public int code(){return code;} }` и `class Child extends Parent {}`: поле `Parent.code` не является унаследованным членом Child, но экземпляр Child содержит и состояние Parent; `new Child().code()` возвращает 67. Доступ к private определяется ещё и лексическим контекстом (например, внутри общего охватывающего объявления), а не только отношением подтипов. Другой пример: в пакете api объявлены `class Hidden { public int code(){return 67;} }` и в отдельном Facade.java `public class Facade extends Hidden {}`. Клиент другого пакета может вызвать `new api.Facade().code()`, хотя имя `api.Hidden` ему недоступно: public член унаследован доступным типом Facade. Это уточнение A05-B01 из [CORE-ACCESS](access.md), не правило о доступе к любому private/package-private члену. Норма: [JLS §6.6](https://docs.oracle.com/javase/specs/jls/se21/html/jls-6.html#jls-6.6), §8.2. В самостоятельном многофайловом Probe (см. [фактическое приложение 02 от 30.11.2026 UTC](https://github.com/Melchiorius/backend-interview-labs/issues/406#issuecomment-7292502610)) состояние Origin и доступ через Facade дали по 67; Probe — временный Java-код автора, не опубликованный InheritanceDemo.

Отдельные понятия создания экземпляра и инициализации подробно рассматриваются в [CORE-CLASSES](classes.md); правила `private`, `protected` и пакетов — в [CORE-ACCESS](access.md).

## Одна переменная — два важных типа

```java
Document ref = new Report();
```

**Статический (объявленный) тип** переменной `ref` — `Document`. **Фактический класс** созданного объекта — `Report`. Присваивание ссылки на экземпляр подкласса переменной типа родителя — допустимое расширяющее ссылочное преобразование (*upcast*); оно не создаёт копию объекта.

Статический тип ограничивает **какие члены можно выбрать и вызвать из исходного кода**. Например, если только `Report` объявляет `specialReport()`, строка `ref.specialReport()` не скомпилируется. Компилятор не выводит наличие этого метода из выражения `new Report()`, записанного справа при первоначальном присваивании: значение переменной впоследствии может стать ссылкой на другой допустимый подтип.

Явное приведение `((Report) ref).specialReport()` позволяет компилятору рассматривать выражение как `Report`, если такое преобразование допустимо по статическим типам. При исполнении проверяется фактическая ненулевая ссылка: совместимый объект сохраняется, несовместимый вызывает `ClassCastException`. Приведение `null` к ссылочному типу возвращает `null`; только последующий экземплярный вызов через него приводит к `NullPointerException`. Это не правило о примитивном преобразовании или unboxing. Для обычных классов в Probe `Parent p = new Child();` и вызов после `(Child) p` дали 68, `(Child) nil == null` при `Parent nil = null` истинно, вызов `((Child) nil).only()` дал точный NPE, `((Child) new Parent()).only()` — точный CCE. Напротив, `(Integer) "67"` и вызов `p.only()` при статическом Parent, не объявляющем only, отвергнуты раздельно компилятором (Impossible/ChildOnly). См. [CORE-CONVERSIONS](conversions.md), принятый A02-N06, [JLS §5.1.6.1–3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-5.html#jls-5.1.6.1) и §5.5.

## Главный пример: сначала выбирается метод, потом — реализация

Ниже — **законченное самостоятельное** демо. Сохраните листинг в файл `Dispatch.java`. Здесь показан компактный вариант механизма: в **отдельном многофайловом примере** [CORE-INHERITANCE](../../examples/core/inheritance/README.md) роль 03 использует те же имена `Base`/`Derived`, метод `describe`, статический `kind()` и поле `code`, но размещает классы в двух пакетах и добавляет проверки других правил. Оба примера самостоятельны: не копируйте их классы в одну директорию для общей компиляции.

```java
public class Dispatch {
    static class Base {
        String describe(Object arg) { return "base:object"; }
        static String kind() { return "base:static"; }
        int code = 67;
    }

    static class Derived extends Base {
        @Override
        String describe(Object arg) { return "derived:object"; }

        String describe(String arg) { return "derived:string"; }

        static String kind() { return "derived:static"; }
        int code = 68;

        String throughSuper() { return super.describe("X"); }
        String throughCast() { return ((Base) this).describe("X"); }
        int parentCode() { return super.code; }
    }

    public static void main(String[] args) {
        Base ref = new Derived();
        System.out.println(ref.describe("X"));
        System.out.println(((Derived) ref).describe("X"));
        System.out.println(Base.kind() + "/" + Derived.kind());
        System.out.println(ref.code + "/" + ((Derived) ref).code);
        System.out.println(((Derived) ref).throughSuper()
                + "/" + ((Derived) ref).throughCast());
        System.out.println(((Derived) ref).parentCode());
    }
}
```

Вывод:

```text
derived:object
derived:string
base:static/derived:static
67/68
base:object/derived:object
67
```

После сохранения `Dispatch.java` выполните в каталоге с этим файлом на JDK 21:

```sh
javac --release 21 Dispatch.java
java Dispatch
```

**Почему первая строка — `derived:object`?** Компилятор видит `ref` типа `Base`. Среди доступных ему методов с именем `describe` есть только `describe(Object)`, значит сигнатура выбрана **при компиляции**. Переданный `String` допустимо преобразуется к `Object`. Затем во время выполнения для выбранного экземплярного метода находится переопределение в фактическом объекте `Derived`: возвращается `"derived:object"`.

**Почему вторая — `derived:string`?** Выражение `((Derived) ref)` имеет статический тип `Derived`. Теперь при поиске перегрузок доступны `describe(Object)` и `describe(String)`. Для аргумента `"X"` наиболее специфичен `describe(String)`, поэтому компилятор выбирает **другую сигнатуру**. Искомая реализация уже находится в `Derived`.

Это не два конкурирующих способа виртуального выбора. Последовательность одна: **статический тип → поиск и выбор перегрузки → допустимость вызова → исполнение выбранной реализации**. Простейшие преобразования аргументов и этапы перегрузки изложены в [CORE-CONVERSIONS](conversions.md); подробная спецификация — [JLS 21 §§15.12.1–15.12.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.12).

## Overloading и overriding — различие на уровне объявлений

**Перегрузка (overloading)** — методы с одним именем, но сигнатурами, не являющимися override-equivalent. Она может существовать даже без наследования. Метод `describe(String)` не переопределяет `describe(Object)`, а образует другую перегрузку. Тип результата сам по себе не является новым списком параметров:

```java
// НЕ КОМПИЛИРУЕТСЯ, отдельный самостоятельный пример:
class Wrong {
    int code() { return 67; }
    String code() { return "67"; } // одна и та же сигнатура
}
```

**Переопределение (overriding)** — отношение экземплярного метода, объявленного или унаследованного классом C, к объявлению метода в предке по условиям JLS §8.4.8.1. Среди этих условий: C не наследует именно переопределённое объявление, сигнатура метода C является subsignature сигнатуры метода предка как члена соответствующего супертипа, выполняются условия доступа/цепочки override; затем проверяются совместимость результата, доступа и исключений. `Derived.describe(Object)` — переопределение, а не второй унаследованный `Base.describe(Object)` в Derived. Аннотация `@Override` помогает обнаружить ошибку соответствия.

По [JLS §8.4.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.2) одинаковая сигнатура означает одинаковое имя, параметры типа (если есть) и типы формальных параметров после согласованной адаптации параметров типа; имена формальных параметров, return type и throws в неё не входят. Subsignature метода m1 по отношению к m2 — либо такая же сигнатура, либо сигнатура m1 совпадает со стиранием сигнатуры m2. Направление важно: `class Generic { <T> void accept(T v){} }` и `class Erased extends Generic { @Override void accept(Object v){} }` допустимы, обратное направление не становится override от одного совпадения erasure (ErasureReverse: name.clash.same.erasure.no.override). В Probe вызов через Generic на Erased увеличил счётчик один раз. Глубокие случаи стирания, unchecked и bridge остаются в [CORE-ERASURE](erasure.md).

Не обязательно объявлять реализацию прямо в C. Например, `interface Contract { int value(); }`, `class Parent { public int value(){return 67;} }`, `class Child extends Parent implements Contract {}`: унаследованный конкретный Parent.value реализует Contract.value в контексте Child; `Contract c = new Child();` и `c.value()` дают 67 (Probe). Само абстрактное объявление Contract.value не наследуется Child при наличии подходящего конкретного метода. Основание: [JLS §8.4.8](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8), [§8.4.8.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.1).

## Почему static методы не переопределяются

В примере из `Dispatch` объявления `Base.kind()` и `Derived.kind()` являются `static`. Они **скрывают** одноимённый статический метод (*static method hiding*), но не создают виртуального override.

Правильная, читаемая форма вызова — через имя класса:

```java
System.out.println(Base.kind());    // base:static
System.out.println(Derived.kind()); // derived:static
```

Java допускает и выражение `ref.kind()`, однако выбор статического метода не зависит от фактического объекта `Derived`. Для `Base ref` это будет `Base.kind()`, что легко ошибочно принять за динамическую диспетчеризацию. Предпочитайте `Base.kind()`.

**Совпадения сигнатур в родственных классах недостаточно для ошибки компиляции.** Сначала нужно установить, возникает ли отношение переопределения или скрытия по правилам языка. Экземплярный метод подкласса не может переопределить статический метод, а статический не может скрыть экземплярный. Для обычных необобщённых классов это, например, конфликт с доступным методом непосредственного родителя той же сигнатуры:

```java
// НЕ КОМПИЛИРУЕТСЯ; отдельный файл:
class A { static void act() {} }
class B extends A { void act() {} } // instance вместо static
```

И обратный случай — попытка объявить `static void act()` в подклассе поверх доступного экземплярного `void act()` — также ошибка. Правила установления этих отношений различаются: для override учитываются условия [JLS 21 §8.4.8.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.1) (в том числе цепочки переопределения методов с пакетным доступом), для hiding — доступность метода надтипа и subsignature по [§8.4.8.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.2). При отсутствии override/hide объявления могут быть независимыми, как в примерах с `private` и пакетным доступом ниже. Но это не отменяет иных ограничений объявления: например, два override-эквивалентных метода нельзя объявить в одном классе, а конфликт стирания может запретить объявление и без override ([§8.4.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.2), [§8.4.8.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.3), [CORE-ERASURE](erasure.md)). `static` методы разрешается **перегружать** другими параметрами, но не виртуально переопределять.

## Поля тоже не переопределяются

У `Base` и `Derived` в примере есть собственные поля `code`. При обращении `ref.code` компилятор разрешает имя поля через **статический тип** `Base` и получает `Base.code = 67`. После приведения к `Derived` разрешается другое объявление: `Derived.code = 68`. Здесь нет «виртуального выбора поля» по фактическому классу объекта.

Эти поля хранятся в одном объекте, но представляют **два разных члена**. Скрытие работает даже тогда, когда поля имеют разные типы. Java также допускает скрытие `static` поля экземплярным полем и наоборот — в отличие от запрета смешивать `static` и instance при попытке переопределения или скрытия метода:

```java
class ParentField { static int code = 67; }
class ChildField extends ParentField { int code = 68; }

ParentField ref = new ChildField();
System.out.println(ref.code);                // 67
System.out.println(((ChildField) ref).code); // 68
```

Этот фрагмент следует помещать внутрь метода, а классы объявить отдельно: он показывает правило выбора поля, а не законченный файл программы. Для чтения статических полей лучше использовать имя объявляющего типа; `ref.code` здесь используется только для контраста.

Итого: **экземплярные методы могут переопределяться, поля — скрываются, статические методы — скрываются при совместимых объявлениях**. Основание: [JLS 21 §8.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.3), [§15.11](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.11).

## this, super и приведение к родителю — не одно и то же

В `Derived` из основного примера:

- `super.describe("X")` вызывает реализацию метода суперкласса `Base`, поэтому возвращает `base:object`.
- `((Base) this).describe("X")` **не отключает** динамическую диспетчеризацию; выбранная через тип `Base` сигнатура `describe(Object)` исполняется в объекте `Derived` и возвращает `derived:object`.
- `super.code` обращается к **полю Base**, поэтому возвращает 67; приведение `((Base) this).code` для поля тоже разрешило бы имя по `Base`, но для метода это не эквивалент `super`.

`super` разрешено использовать только в подходящем контексте экземпляра подкласса. Например, `super.describe("X")` внутри `static` метода невозможно. Нельзя вызывать `super` через произвольную внешнюю ссылку как `other.super.describe()`. Это языковая форма обращения из тела текущего класса, а не способ выбрать любой объект «на уровень выше».

Конструкторы применяют `super(...)` иначе: это обращение к конструктору родителя, а не переопределение. Сами конструкторы не наследуются. Порядок инициализации здесь не раскрываем целиком — он разобран в [CORE-INIT](initialization.md).

## private и package-private: одно имя ещё не значит override

Не каждое совпадающее имя метода образует полиморфное переопределение. Например, родительский `private` метод не наследуется подклассом, поэтому одноимённый метод `public` в дочернем типе **не подменяет** вызовы родителя:

```java
class PrivateBase {
    private String step() { return "base-private"; }
    String execute() { return step(); }
}
class PrivateChild extends PrivateBase {
    public String step() { return "child-public"; }
}

// из main:
PrivateChild child = new PrivateChild();
System.out.println(child.execute()); // base-private
System.out.println(child.step());    // child-public
```

При выполнении `execute()` код класса `PrivateBase` вызывает **свой private метод** `step()`; у него нет виртуального override в `PrivateChild`.

Аналогичная ловушка возникает с package-private методом, объявленным в **другом пакете**:

```java
// api/Base.java
package api;
public class Base {
    String internal() { return "base"; } // package-private
    public String run() { return internal(); }
}
```

```java
// client/Child.java
package client;
public class Child extends api.Base {
    public String internal() { return "child"; } // НЕ override Base.internal()
}
```

Вызов `new Child().run()` вернёт `"base"`: в `api.Base.run` выбирается собственный пакетный метод `internal()`, а одноимённый метод из другого пакета его не переопределяет. Это не ошибка при объявлении `Child.internal`. Но если добавить к нему `@Override`, компилятор **отвергнет аннотацию**, обнаружив, что override отсутствует.

Почему типы и пакеты имеют значение, подробно раскрыто в [CORE-ACCESS](access.md), включая ограничения `protected` в другом пакете. Вывод о пакетном методе здесь относится к показанной прямой двухклассовой иерархии. Для более длинной цепочки необходимо учитывать переопределения в промежуточных классах и возвращение в исходный пакет: одного различия пакетов недостаточно для общего вывода об отсутствии override ([JLS 21 §8.4.8.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.1)).

**Две цепочки, в которых пакетный метод всё-таки переопределяется.** В следующих самостоятельных файлах `api/Origin.java` объявляет `public class Origin { int hook(){return 1;} public int run(){return hook();} }`. Для краткости поле состояния из Probe здесь опущено; все классы объявляются в отдельных файлах с указанным package. В начале каждого файла добавьте `package api;` или `package client;` согласно таблице (для Origin.java — `package api;`).

| Файл и пакет | Объявление | Что происходит |
|---|---|---|
| `api/Middle.java`, api | `public class Middle extends Origin { @Override public int hook(){return 2;} }` | Middle объявляет override в том же пакете, расширяя доступ до public. |
| `client/Chain.java`, client | `public class Chain extends api.Middle { @Override public int hook(){return 67;} }` | Chain переопределяет public Middle.hook, а через него — Origin.hook. |
| `client/Transit.java`, client | `public class Transit extends api.Origin {}` | Transit не наследует package-private hook и не объявляет override. |
| `api/Back.java`, api | `public class Back extends client.Transit { @Override int hook(){return 67;} }` | Back снова в пакете Origin и сам объявляет override. |

В `main` отдельного класса `api.Check` (файл api/Check.java с `package api;`) выполните `Origin first = new client.Chain(); Origin second = new Back();`: оба `run()` возвращают 67. Случай Chain удовлетворяет транзитивному условию §8.4.8.1: Chain.hook overrides from Chain метод Middle.hook, который overrides from Middle исходный Origin.hook. Случай Back удовлетворяет отдельному условию same package: Back находится в пакете A и **сам объявляет** mC, хотя mA не является членом прямого суперкласса Transit. В обоих случаях C — подкласс A, не наследует исходное объявление, а сигнатура является subsignature. Отдельный прямой контраст: в файле client/Direct.java с `package client;` объявлен `public class Direct extends api.Origin { public int hook(){return 68;} }`. Его собственный public hook возвращает 68, но `new client.Direct().run()` возвращает 1; добавленный @Override отклонён (DirectOverride). Это не вывод из одной лишь недоступности или ненаследования. Probe проверил обе цепочки и прямой контраст отдельно от прежних `child` результатов [аудита A06](../../docs/audits/java-core-full-2026-11-24/A06-CORE-INHERITANCE.md). В историческом [G1, L53/L71, IH-09](../../docs/plans/CORE-INHERITANCE.md) ответ «нет» сформулирован слишком широко; показанный прямой контраст остаётся верным, но не распространяется на обе приведённые цепочки. См. также пакетный контраст A05-N04 в [CORE-ACCESS](access.md); принятый [G1 #7028108300](https://github.com/Melchiorius/backend-interview-labs/pull/42#issuecomment-7028108300) и исторический план остаются без изменений.

### Когда static и instance с одинаковой сигнатурой допустимы

У `private` метода родителя нет переопределения или скрытия в смысле JLS. Даже `final` у такого метода не запрещает подклассу объявить собственный метод с той же сигнатурой, если нет другого применимого ограничения. Проверим обе стороны: `private final` экземплярный метод и `private static final` метод родителя, а в подклассе — методы противоположной формы.

```java
// PrivateFinalDemo.java — самостоятельный файл
class PrivateFinalBase {
    private final int instanceCode() { return 67; }
    private static final int staticCode() { return 67; }

    int fromInstance() { return instanceCode(); }
    int fromStatic() { return staticCode(); }
}
class PrivateFinalChild extends PrivateFinalBase {
    static int instanceCode() { return 68; }
    int staticCode() { return 68; }
}
public class PrivateFinalDemo {
    public static void main(String[] args) {
        PrivateFinalChild child = new PrivateFinalChild();
        System.out.println(child.fromInstance() + ":" + PrivateFinalChild.instanceCode()
                + ":" + child.fromStatic() + ":" + child.staticCode());
    }
}
```

Ожидаемый вывод: `67:68:67:68`. Оба унаследованных метода `fromInstance()` и `fromStatic()` вызываются на одном объекте `child`, но их тела в `PrivateFinalBase` обращаются к собственным приватным методам. Вызов `PrivateFinalChild.instanceCode()` обращается к отдельному статическому объявлению, а `child.staticCode()` — к отдельному экземплярному. Ни один из этих двух методов подкласса не заменяет приватный метод родителя; поэтому нет нарушения `final`.

Похожий результат возможен при прямом наследовании из другого пакета, если метод родителя имеет пакетный доступ. Разместим следующие два файла в каталогах `api` и `client` соответственно:

```java
// api/StaticBase.java
package api;
public class StaticBase {
    static final int code() { return 67; } // package-private
    public int run() { return code(); }
}
```

```java
// client/InstanceChild.java
package client;
public class InstanceChild extends api.StaticBase {
    public int code() { return 68; }

    public static void main(String[] args) {
        InstanceChild child = new InstanceChild();
        System.out.println(child.run() + ":" + child.code());
    }
}
```

Ожидаемый вывод: `67:68`. Метод `StaticBase.code()` недоступен для подкласса из `client`; в данной прямой иерархии `InstanceChild.code()` не переопределяет его. Унаследованный `run()` вызывает статический метод своего класса `StaticBase`, а `child.code()` вызывает экземплярный метод подкласса. Это не скрытие `final` метода и не override. Если сделать `StaticBase.code()` публичным, конфликт static/instance станет ошибкой компиляции. Не переносите вывод на произвольную цепочку наследования или интерфейсный контракт.

Это самостоятельные учебные фрагменты, а не часть `client.InheritanceDemo`. Прежние отрицательные примеры с доступными методами родителя по-прежнему обязательны: они показывают именно запрещённые отношения, а не просто совпадение имён.

## @Override: проверка, а не переключатель

Аннотация `@Override` проверяется компилятором. Обычный случай — метод действительно переопределяет объявление надтипа или реализует интерфейсный метод. Кроме него есть два специальных условия, описанные ниже. Если ни одно условие не выполняется, возникает **ошибка компиляции**.

```java
class Base { void act(Object arg) {} }
class Derived extends Base {
    @Override void act(Object arg) {} // корректное переопределение
}
```

А следующий пример — **отдельный некомпилируемый вариант**:

```java
class Base { void act(Object arg) {} }
class Derived extends Base {
    @Override void act(String arg) {} // НЕ компилируется: это новая перегрузка
}
```

Без `@Override` такое объявление `act(String)` было бы допустимо как перегрузка. Поэтому аннотация ловит ошибку намерения автора. Она **не меняет** правила динамической диспетчеризации; корректный override работает и без неё. Кроме того, `@Override` допускается при реализации метода интерфейса; полный разбор интерфейсных контрактов приведён в [CORE-INTERFACES](interfaces.md). Источник — [Java SE 21 API Override](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Override.html).

Точные три альтернативы из [JLS §9.6.4.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.6.4.4): действительный override метода надтипа; сигнатура, override-equivalent публичному методу Object; явно объявленный accessor компонента собственного record. Поэтому `interface Hash { @Override int hashCode(); }` допустим, а `interface Bad { @Override Object clone(); }` без подходящего надтипа — нет (Object.clone protected, не public). `record Rec(int value) { @Override public int value(){return value;} }` допустим и `new Rec(67).value()` даёт 67. В Probe Hash компилировался, Rec проверен при исполнении, CloneAnnotation отклонён отдельно. Аннотация имеет SOURCE retention, не runtime переключатель и не обязательное условие override. См. [CORE-RECORDS](records.md) и [CORE-INTERFACES](interfaces.md).

## Ограничения переопределения: final, доступ, результат, исключения

### final — запрещает дальнейшее наследование или переопределение

`final class` нельзя расширить. `final` метод экземпляра нельзя переопределить, `final static` метод нельзя скрыть. Запрет относится именно к отношениям override/hide, а не к любому совпадению сигнатур: выше показаны независимые объявления в подклассе. Это **разные правила** от `final` у поля или локальной переменной, где запрет касается переназначения. При этом наследовать доступный `final` метод как вызываемую операцию можно.

Следующие варианты **не компилируются по отдельности**:

```java
final class Fixed {}
class Child extends Fixed {} // ошибка: final superclass
```

```java
class Base { final void run() {} }
class Child extends Base {
    @Override void run() {} // ошибка: final instance method
}
```

```java
class Base { static final void run() {} }
class Child extends Base {
    static void run() {} // ошибка: нельзя скрыть final static
}
```

Это ограничения языка, **не** обещание конкретного вида байткода или гарантированного JIT-inlining.

### Нельзя уменьшать доступность

Если родительский метод `protected`, переопределение не может стать package-private или `private`. Допустимо расширить доступ до `public`.

[JLS §8.4.8.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.3) устанавливает требования к действительному override **и hiding**: public → public, protected → protected/public, package access → не private (при существовании самого отношения). Для независимых объявлений из предыдущего раздела нельзя механически применять эту таблицу; B2b остаётся отдельным принятым контрастом.

```java
class Base { protected void run() {} }
class Good extends Base {
    @Override public void run() {} // допустимо
}
```

А это **другой, некомпилируемый вариант**:

```java
class Base { protected void run() {} }
class Wrong extends Base {
    @Override void run() {} // ошибка: доступ сужен
}
```

### Ковариантный возвращаемый тип

Для ссылочных результатов подкласс при соблюдении правил [JLS 21 §8.4.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.5) может возвращать более конкретный совместимый тип:

```java
class NumberSource {
    Number read() { return 67; }
}
class IntegerSource extends NumberSource {
    @Override Integer read() { return 68; } // Number → Integer допустимо
}
```

Если переменная объявлена `NumberSource`, статический тип выражения `source.read()` остаётся `Number`, хотя реальный вызов `IntegerSource.read()` вернёт `Integer`. Это ещё одна причина различать *объявленный результат* и *реальный объект*.

Обратный переход `Number → Object` в переопределении при родительском возвращаемом `Number` недопустим:

```java
// НЕ КОМПИЛИРУЕТСЯ:
class Base { Number read() { return 67; } }
class Child extends Base {
    @Override Object read() { return "wrong"; } // более широкий результат
}
```

При примитивных результатах такие «ковариантные» послабления не действуют. И нельзя перегрузить методы **только** различием результата.

Совместимость результата требуется и при static hiding. Для обычных необобщённых методов void должен оставаться void, примитивный результат — тем же типом (не widening/boxing); ссылочный результат может быть более узким совместимым типом. В generics применяются точные правила return-type-substitutability §8.4.5, включая специальные случаи unchecked; см. [CORE-ERASURE](erasure.md).

### Checked throws не разрешается произвольно расширять

Пусть родитель объявляет проверяемое исключение `IOException`. Подкласс может сузить объявленное checked исключение до `FileNotFoundException` или вообще не объявлять проверяемых исключений:

```java
import java.io.FileNotFoundException;
import java.io.IOException;

class NumberSource {
    Number read() throws IOException { return 67; }
}
class IntegerSource extends NumberSource {
    @Override Integer read() throws FileNotFoundException { return 68; }
}
```

Но обратная замена **`throws FileNotFoundException` в родителе на `throws IOException` в override** не компилируется:

```java
// НЕ КОМПИЛИРУЕТСЯ; отдельный файл:
import java.io.*;
class Base { void read() throws FileNotFoundException {} }
class Child extends Base {
    @Override void read() throws IOException {} // новый более широкий checked throws
}
```

Ограничение касается **checked exceptions**. Можно объявлять подходящие unchecked исключения без того же ограничения; это не освобождает от проектного контракта и не означает, что исключение будет обязательно выброшено. Вызвавший метод через ссылку `NumberSource` компилятор проверяет согласно объявлению метода, выбранному **по статическому типу**: даже если конкретный override не бросает `IOException`, вызывающему коду может потребоваться обработать или объявить его. Иерархия исключений и статическая проверка `throws` подробно разобраны в [CORE-EXCEPTIONS](exceptions.md).

Требование не о количестве исключений: для обычного необобщённого метода каждое checked исключение нового объявления должно совпадать с некоторым разрешённым родителем типом или быть его подтипом. Даже два подтипа IOException могут быть допустимы вместо одного IOException, а одно постороннее checked — нет. Для generic throws §8.4.8.3 учитывает erasure и отдельные unchecked warnings. Эти требования распространяются на static hiding: в Probe `protected static Number get() throws IOException` в StaticParent и `public static Integer get() throws FileNotFoundException` в StaticChild компилируются, отдельный StaticNoThrows вовсе не объявляет checked. Вызовы через имена классов дали 1,67,68. Три независимые ошибки: StaticThrows расширяет FileNotFoundException до IOException, StaticAccess снижает public до protected, StaticResult расширяет Number до Object; javac отверг все. CheckedCaller с `P p` и `p.f()` при P.f throws IOException не компилируется без обработки, даже если C.f не объявляет checked. При вызове f() через выражение статического типа C (например, `c.f()` при `C c`) проверяется throws выбранного объявления C.f(), которое в этом примере не объявляет checked исключений. Это проверка языка, а не гарантия фактического поведения реализации.

## Перегрузки в наследовании и неоднозначный null

Подкласс может одновременно **переопределить** одну унаследованную сигнатуру и **добавить** новую перегрузку, не отменяя остальных. Компилятор ищет наиболее подходящий метод среди допустимых кандидатов. Поэтому важно не только родство классов, но и статические типы параметров:

```java
class Printer {
    void print(String value) {}
    void print(Integer value) {}
    void demo() {
        // print(null); // НЕ компилируется: неоднозначность двух несравнимых типов
        print((String) null); // выбирается print(String)
    }
}
```

`String` и `Integer` не находятся в отношении подтипов друг к другу; литерал `null` совместим с обоими. Ни одна перегрузка не становится однозначно более специфичной. Это **ошибка на этапе компиляции**, не `NullPointerException` в процессе вызова.

Полному алгоритму выбора перегрузки, упаковке и преобразованиям аргументов посвящена [CORE-CONVERSIONS](conversions.md); здесь достаточно видеть, что *runtime-класс объекта-получателя не выбирает новый список параметров*.

## abstract и интерфейсы: краткие границы

`abstract class` может содержать реализованные методы, поля и конструкторы, но нельзя напрямую создать его обычным `new AbstractBase()`. `abstract` метод объявляет контракт без реализации; подкласс, который не обеспечивает реализацию применимых абстрактных методов, должен сам быть абстрактным; конкретный подкласс обязан иметь подходящие реализации (в том числе унаследованные).

Абстрактный класс не обязан иметь абстрактные методы: `abstract class NoAbstract { int value(){return 67;} }` корректен. `new NoAbstract()` запрещён, а `new NoAbstract() {}` создаёт экземпляр конкретного анонимного подкласса (Probe получил 67, AbstractNew отвергнут). Не путайте abstract с обязательным отсутствием реализации.

```java
abstract class Formatter {
    abstract String format(int value);
}
class DecimalFormatter extends Formatter {
    @Override String format(int value) { return Integer.toString(value); }
}
```

Сочетание `abstract` и `final` у класса запрещено: abstract запрещает непосредственно создавать экземпляр такого класса, а final запрещает объявлять его подкласс. Это не означает, что abstract class обязательно содержит нереализованные методы. Это не эквивалент `final` метода. Методы `private abstract` также несовместимы по смыслу и правилам языка.

Если у интерфейса есть `default` метод с той же сигнатурой, что унаследованный подходящий метод класса, обычно **метод класса имеет приоритет**:

```java
interface Named { default String label() { return "interface"; } }
class Parent { public String label() { return "class"; } }
class Child extends Parent implements Named {}

// new Child().label() возвращает "class"
```

А два конфликтующих унаследованных `default` метода разных интерфейсов без разрешения конфликта вызывают ошибку компиляции. Возможны тонкие дополнительные ограничения, поэтому эту тему не заменяем здесь упрощённой формулой «интерфейсы никогда не конфликтуют». Подробности — в [CORE-INTERFACES](interfaces.md).

Даже **абстрактный** метод суперкласса может вытеснить подходящий default интерфейса. Если `interface Default { default int code(){return 1;} }`, `abstract class AbstractCode { public abstract int code(); }`, то `class Missing extends AbstractCode implements Default {}` не компилируется: default не предоставляет реализацию вместо абстрактного метода класса. `class Concrete extends AbstractCode implements Default { @Override public int code(){return 67;} }` допустим; вызов даёт 67. Можно также оставить сам подкласс abstract. Probe подтвердил конкретный вариант, AbstractBeatsDefault отклонён отдельно. Норма [JLS §8.4.8.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.4); общую матрицу default-конфликтов см. в CORE-INTERFACES.

## Опасность виртуального вызова из конструктора

Динамическая диспетчеризация действует даже тогда, когда конструирование подкласса **ещё не завершено**. Это важное предостережение:

```java
class EarlyBase {
    EarlyBase() { show(); }
    void show() {}
}
class EarlyChild extends EarlyBase {
    int code = 67;
    @Override void show() { System.out.println(code); }
}
class InitDemo {
    public static void main(String[] args) { new EarlyChild(); }
}
```

Вывод — **`0`**, а не `67`. Конструктор `EarlyBase` вызывает переопределённый `EarlyChild.show()` до того, как инициализатор поля `code = 67` в подклассе был выполнен. На момент вызова поле имеет значение по умолчанию `0`. Это пример риска, а не рекомендация так писать.

Для конструктора безопаснее не вызывать методы, которые могут быть переопределены ещё неинициализированным подклассом. Подробная последовательность создания объектов, риски публикации `this` и порядок инициализации разобраны в [CORE-INIT](initialization.md); спецификация — [JLS 21 §12.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-12.html#jls-12.5).

## Наследование, LSP и хрупкий базовый класс — вопрос дизайна

Законность `extends` **не гарантирует** корректную подстановку объекта подкласса в бизнес-логике. Принцип подстановки Лисков (*LSP*) — проектный критерий: если код ожидает обещанное поведение базового типа, подходящий подкласс не должен неожиданно ломать это обещание. Это **не дополнительная норма компиляции JLS**.

Конкретная ситуация: договоримся, что успешный вызов `MessageStore.save(message)` увеличивает число сохранённых сообщений на один. Следующий наследник формально **компилируется**, но нарушает контракт:

```java
import java.util.ArrayList;
import java.util.List;

class MessageStore {
    private final List<String> messages = new ArrayList<>();
    void save(String message) { messages.add(message); }
    int count() { return messages.size(); }
}

class SilentStore extends MessageStore {
    @Override void save(String message) {
        // тихо игнорирует запись — нарушает обещание базового типа
    }
}
```

Если клиент работает с `MessageStore store = new SilentStore();` и после успешного `save("67")` ожидает увеличения `count()`, его бизнес-предположение окажется неверным. Компилятор этого не обнаружит: сигнатура подходит, но **поведенческий** контракт нарушен.

Композиция позволяет явно **отделить другую политику** от контракта хранения:

```java
final class OptionalSaver {
    private final MessageStore delegate;

    OptionalSaver(MessageStore delegate) {
        this.delegate = java.util.Objects.requireNonNull(delegate);
    }

    boolean trySave(String message, boolean enabled) {
        if (!enabled) return false; // клиент видит, что записи не было
        delegate.save(message);     // рассчитываем на соблюдение контракта делегатом
        return true;
    }
}
```

`OptionalSaver` **содержит** `MessageStore`, но **не выдаёт себя** за такой же подтип; клиент вызывает отдельную операцию `trySave` и проверяет результат. Смысл не в том, что композиция всегда лучше наследования, а в том, что у разных контрактов должны быть разные явные границы.

Предпосылка: делегат ненулевой (конструктор проверяет это) и соблюдает оговорённый контракт MessageStore. `trySave` возвращает true, когда enabled и делегат завершил save нормально, **но не измеряет факт записи**. С обычным `MessageStore good = new MessageStore();` после `new OptionalSaver(good).trySave("67", true)` результат true и count=1; с `MessageStore bad = new SilentStore();` тот же вызов возвращает true, а count=0. Вызов с enabled=false возвращает false без делегирования. В отдельном Probe с упрощённым счётчиком Store/Silent/Saver получены именно true:1/true:0/disabled=false, а null delegate отвергнут NPE. Это не буквальная компиляция листингов MessageStore/OptionalSaver, а проверка того же поведенческого контраста. Композиция сама по себе не восстанавливает нарушенный контракт; клиенту нужна договорённость с зависимостью, либо явная дополнительная проверка/иной контракт. Она также не устраняет всякую связанность.

Связанная проблема — *fragile superclass*: подкласс переопределяет `protected` метод, на частоту/порядок вызова которого полагается. Если родитель позже начинает вызывать этот hook дважды вместо одного раза, поведение наследника неожиданно меняется, хотя его исходник не трогали. При композиции взаимодействия с внедрённым зависимым компонентом формулируются отдельным интерфейсом/контрактом, и изменения внутренней реализации родителя не становятся скрытым расширением точек вызова подкласса. Документированные template-method контракты могут, напротив, оправдывать наследование. Подробный выбор между подходами — в [CORE-COMPOSITION](composition.md).

## Какие ошибки проверить отдельно

Ниже каждый пример — **намеренно некомпилируемый**, и его нужно проверять в отдельном файле/изолированном каталоге, не объединяя все блоки с одинаковыми именами классов:

- `extends` от `final class`; override `final` метода; скрытие `final static` метода.
- `static` метод, пытающийся скрыть экземплярный, или экземплярный, пытающийся переопределить статический; одного совпадения сигнатур недостаточно.
- `@Override` на новый overload `act(String)` при единственном `Base.act(Object)`.
- Переопределение с более широким ссылочным результатом, суженным уровнем доступа или расширенным checked `throws`.
- Два метода только с различным return type.
- Два класса в `extends A, B`, `abstract final class`, конфликт интерфейсных `default`.
- Вызов `super.method()` из статического контекста.
- Неоднозначный вызов `print(null)` при `print(String)` и `print(Integer)`.

Это **разные причины отказа** на этапе компиляции; нельзя трактовать любой ненулевой код завершения `javac` как доказательство нужного правила. Полный рабочий пример роли 03 опубликован в main (историческая интеграция через [PR #43](https://github.com/Melchiorius/backend-interview-labs/pull/43)): [README, исходники и 12 отдельных negative cases](../../examples/core/inheritance/README.md), работа — [Issue #39](https://github.com/Melchiorius/backend-interview-labs/issues/39) / [PR #44](https://github.com/Melchiorius/backend-interview-labs/pull/44). Входная точка — `client.InheritanceDemo`, файлы находятся в `examples/core/inheritance/` и **не входят** в текстовые одноклассовые фрагменты выше.

На JDK 21 из корня репозитория можно запустить все проверки этого многофайлового примера (не все фрагменты статьи):

```sh
bash examples/core/inheritance/verify.sh
```

Скрипт должен вывести `CHECK PASSED`, затем 12 строк `EXPECTED REJECTION` с диагностикой компилятора и закончить `ALL EXPECTED OUTCOMES OBSERVED`. Каждый отрицательный файл компилируется отдельно. Команды для одиночного положительного запуска без Bash, точный stdout и пояснения каждого отрицательного файла даны в [README](../../examples/core/inheritance/README.md). В текущем опубликованном примере 16 исходных check-вызовов + 6 B2b = 22 на успешном пути, не 22 JUnit-теста; 12 отрицательных файлов — отдельная часть runner. `Base.frozenKind()` проверяет вызов final static через объявляющий Base, не доступ через наследника. Другие отрицательные фрагменты статьи не входят автоматически в эти 12. Исторический CI PR #44 относится к другой версии дерева; [публикация #43](https://github.com/Melchiorius/backend-interview-labs/pull/43#issuecomment-7030273603), [B2b final](https://github.com/Melchiorius/backend-interview-labs/pull/272#issuecomment-7155867310) и [push CI #46509712379](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46509712379) на BASE `db40969f60290c83ffd8d563f95f57adeb785d6e` — раздельные свидетельства. Последний job142169412925 завершился success34/34, содержит 9 строк успешной трассы + CHECK PASSED, 12 ожидаемых отказов с причинами и ALL EXPECTED OUTCOMES OBSERVED; 24 отказа workflow-wide не равно 12 inheritance.

## Как отвечать на нестандартный фрагмент кода

Сначала определите **статический тип ссылки** и **типы аргументов**; затем найдите доступные методы и **сигнатуру, выбранную компилятором**. После этого спросите, является ли выбранный член экземплярным виртуально вызываемым методом, `static` методом, полем, `private` методом или особым вызовом `super`. Только для допускающего виртуальную диспетчеризацию вызова переходите к фактическому классу объекта и его override.

Вопрос «что выведет?» не равен вопросу «скомпилируется ли?». При конфликте объявлений сначала установите действительное отношение override/hide (либо его отсутствие) и проверьте `final`, совместимость результата, доступ, `throws` и другие применимые ограничения. Затем проверьте допустимость вызова и выбор сигнатуры; только после этого вычисляйте результат. Помните, что `@Override` помогает обнаружить неверное намерение автора, а отсутствие этой аннотации не отменяет переопределение.

## Границы и дальнейшие темы

- **Действующие локальные материалы:** [классы и конструкторы](classes.md), [доступность членов](access.md), [статический и фактический типы](types.md), [преобразования и перегрузки](conversions.md), [передача аргументов](parameters.md), [порядок инициализации](initialization.md).
- **Объект и равенство:** [CORE-OBJECT](object.md), [CORE-EQUALITY](equality.md).
- **Интерфейсы и композиция:** [CORE-INTERFACES](interfaces.md), [CORE-COMPOSITION](composition.md).
- **Обобщённые типы и стирание:** [CORE-GENERICS](generics.md), [CORE-ERASURE](erasure.md).
- **Исключения и управление ресурсами:** [CORE-EXCEPTIONS](exceptions.md), [CORE-RESOURCES](resources.md).
- **Уже доступные углубления:** [CORE-SEALED — прямые разрешённые наследники и `non-sealed`](sealed.md), [CORE-RECORDS — финальные классы данных](records.md), [CORE-PATTERNS — исчерпывающий switch по sealed hierarchy](patterns.md). **Будущие темы, пока без фиктивных ссылок:** `JVM-BYTECODE`, `JVM-JIT` и особенности фреймворков/прокси.

В этой статье не раскрывается подробно механизм стирания и bridge-методов при переопределении: он разобран в [CORE-ERASURE](erasure.md); не раскрываются подробно sealed/record ограничения (`record` как класс является `final`); не измеряется работа JIT. **JLS 21 не требует конкретной универсальной таблицы vtable или обязательной формы байткода для каждого вызова**: реализацию JVM не подменяем правилами языка. Контракты `Object.equals/hashCode/toString` и взаимодействие proxy/ORM с наследованием требуют отдельного обсуждения.

## Первоисточники Java 21

- [JLS §8.1.4 — superclass](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.1.4), [§8.2 — members/inheritance](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.2), [§8.3 — field hiding](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.3).
- [JLS §8.4.2 — method signatures](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.2), [§8.4.8 — override/hide](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8), [§8.4.8.3 — returns/access/throws](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.3).
- [JLS §15.11 — fields](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.11), [§15.12 — method invocation](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.12), [§12.5 — object construction](https://docs.oracle.com/javase/specs/jls/se21/html/jls-12.html#jls-12.5).
- [Java SE 21 @Override](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Override.html). Нормативная матрица с внешними интервью-подборками — [план исследования](../../docs/plans/CORE-INHERITANCE.md).

Проверки на конкретном JDK помогают ловить ошибки примеров, но не заменяют спецификацию и независимое ревью.

**D-A06: фактическая проверка 02 (I).** [фактическое приложение 02 от 30.11.2026 UTC](https://github.com/Melchiorius/backend-interview-labs/issues/406#issuecomment-7292502610) содержит полные исходники восьми файлов Probe, команды, SHA-256, 11 отдельных отрицательных компиляций и полный локальный runner stdout. BASE `db40969f60290c83ffd8d563f95f57adeb785d6e`; 30.11.2026 UTC, Debian 13.3/OpenJDK21.0.12.1. Probe.java 37 LF/3352 bytes SHA-256 `978218a46e74f944cf0558150b6b4ac3c367dcd86f761c6b13dafb164368bf2f`, stdout6 LF/171 bytes SHA-256 `54d41b778109d0c27b58142cafb4d8d4ceffb465575a2d74b2836d162e4799e7`. Восьмифайловый strict javac release21/UTF-8/Xlint:all/Werror/XDrawDiagnostics и JVM exit0, compiler stdout/stderr и JVM stderr пусты, без suppression/preview. Exact-class oracle проверяет класс вне catch и отдельно no-op failure. Шесть групп наблюдений не JUnit-тесты. Отдельные javac release21/UTF-8/XDrawDiagnostics (без Werror) для 11 negative sources дали exit1/stdout0 и предметные ключи; проверка строк ключей выполнена после запуска, не предварительная автоматическая регистрация. Исторические G1 35 авторских/38 независимых сценариев и аудит A06, B2b, новые 11 и runner12/CI24 не суммируются.

**Runner I:** DNS не позволил clean clone, 18 исполняемых входов восстановлены и сверены по Git blob/mode, README прочитан удалённо. Единственная Java-дельта — сообщение assertion N09, local Git blob `bc4cc9f6d223cd12a7a46bd604740b840086a71b`; предикат, Base.frozenKind() и успешная трасса неизменны. Runner exit0, stdout81 LF/4091 bytes SHA-256 `6d4304f3656dfe652b4a5572ac22cd870bddea5126d291fcf7618bcac65f2591`, external stderr0; все 12 причин и пустые внутренние negative stdout проверены. Перед/после updated inventory совпал; 10 строк положительной трассы совпали с документированным ожидаемым выводом README (внешняя сверка, не fixture runner). Внутри скрипта одна javac release21/-sourcepath/-d без strict lint/Werror/explicit encoding, JVM, отдельные negative javac/grep английских причин, без внутреннего wc/hash/diff stdout. No clean clone/local Gradle/JUnit/all-inline, полная матрица доступов/throws/generics, binary evolution/classloader/JPMS/JIT/JVM/proxy/ORM/bench/stress/другие JDK/ОС/GUI/anchors, новый C-поиск/P2 expansion. Исторические C-источники — происхождение вопросов, не частота и не нормативная гарантия.

## D-A06: независимая практика 03

[независимый отчёт 03 #7292991093](https://github.com/Melchiorius/backend-interview-labs/pull/407#issuecomment-7292991093) относится к исходному HEAD `fdd1efdf3adf92e5eee70b3e99cc68eb4bed73a4` (testmerge `aacc24f4b3f26109482fe550828e83075ddeab4b`), а не к последующим редакциям. В той же версии Debian 13.3/OpenJDK21.0.12.1 самостоятельно собраны восемь файлов (Independent.java и семь файлов p/q). Independent.java: 35 LF/3293 bytes, SHA-256 `c2d8afbd79cdbc074df8cc562505d40f71ff995e84e6366651d8f0d6966ec995`; stdout 5 LF/212 bytes, SHA-256 `830fd2fc6aae27b2737bab88e86731eff19cbf3ff6b209b2e9e215b12036f347`. Отдельные javac `--release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics` и JVM exit0, compiler stdout/stderr и JVM stderr пусты, без preview/подавлений lint. Пять групп наблюдений, не unit-тесты; точный класс исключения проверяется вне catch отдельным Failure, no-op control подтверждает отказ oracle, identity исключений не проверялась.

В собственных исходниках 03: protected override через Bridge/Through дал 30, возврат в пакет через Gap/ReturnHome — 40, Separate.invoke() — 10 и свой mark() — 50; private state и public inherited API через PublicView — 67. Унаследованная реализация интерфейса и erased override дали по 67 (в Probe02 erasure наблюдался как count1). Compatible cast дал 68, cast null — null, затем точные NPE/CCE в соответствующих случаях. StaticNarrow сужает IOException до EOFException (у 02 FileNotFoundException), результаты static 1/67/68. Отдельный static `P.n()` без обработки checked отвергнут, а `cleanCaller()` с `StaticClean.get()` без throws скомпилирован и выполнен: это не успешный повтор отрицательного экземплярного caller02; контраст `c.f()` выше нормативный. Hash проверен только компиляцией, record accessor и обе abstract-проверки дали 67. В адаптированном Sink/Counter/Silent/Optional получены false/count0 без вызова, true/count1 для conforming delegate, true/count0 для silent и точный NPE для null. Это не исходники Store/Saver02 и не буквальная проверка list-based MessageStore/OptionalSaver статьи.

Отдельно 03 компилировал 13 negative sources: javac release21/UTF-8/XDrawDiagnostics без Werror, каждый exit1/stdout0, stderr 2 LF/одна ошибка. Заранее заданные diagnostic substrings совпали 13/13 (Impossible: вложенный inconvertible.types); дополнительные ConstructorNotInherited и PrivateField принадлежат именно 03. Полные исходники, позиции, ключи и SHA-256 stderr в прямом отчёте; число bytes stderr этих 13 компиляций не записано. У 02 было 11 отдельных отказов с сопоставлением точных ключей после запуска. Не суммируем их с историческими 35/38, runner12 или CI24.

**Буквальная проверка N04 (03), отдельно от Independent и Probe.** Пять объявлений Origin/Middle/Chain/Transit/Back из статьи перенесены без изменения, добавлены только строки package согласно таблице и обёртка api.Check с main. Шесть файлов по 2 LF (92/91/98/59/91/257 bytes, SHA-256 каждого в отчёте). Та же строгая компиляция и отдельная JVM exit0 с пустыми compiler streams/JVM stderr; stdout `67:67`, 1 LF/6 bytes, SHA-256 `fb64e4ff3ecc8d175c3af11205f8ddf28c0d9e371b827b92988bc6ad99b5add4`. Direct не входил в этот буквальный запуск: он отдельно проверен в Probe02, а аналогичный Separate — в Independent03. Это проверка двух цепочек в указанном package-контексте, не всех inline.

**Runner 03 и сопоставление свидетельств.** 03 восстановил 18 исполняемых входов из точного HEAD, сверил с удалённым inventory19 (README прочитан отдельно), все mode644; собственный before/after inventory cmp0, DNS блокировал clean clone. 02 восстановил входы BASE и применил точную замену N09. Это разные inventories. У 03 runner exit0, внешний stderr0, stdout81 LF/4039 bytes SHA-256 `99df531b4f238ba45e1143eb906f8dc3ff6588c255e7c265995930255289f22d`, у 02 — 81 LF/4091 bytes (SHA выше). После нормализации только абсолютного префикса пути перед examples/core/inheritance/negative/...java:line: error: — 3883 bytes, FNV-1a/32 `7ca5c7f5`; SHA-256 нормализованного локального вывода 03 в отчёте. Опубликованные полные трассы 02/03 и исходный PR CI после этой нормализации совпали по тексту при сверке 00/05; собственное сравнение 03 локального вывода опиралось на FNV и просмотр причин, не криптографическое доказательство равенства локально сохранённых файлов. Первые десять строк соответствуют документированному выводу README, не fixture. Одна нестрогая javac release21/-sourcepath/-d, JVM и 12 отдельных отрицательных javac с -cp/-d, nonzero и grep английских причин, печать диагностик; без внутреннего diff/wc/hash/strict lint. У 03 все внутренние negative stdout пусты; размеры stderr этих 12 запусков записаны, индивидуальные численные exit codes не записаны (runner проверяет nonzero). BadCovariantReturn — две ошибки, остальные 11 — по одной. 22 check-вызова, не JUnit; Base.frozenKind — проверка вызова через объявляющий класс, не inherited access.

[PR CI #46517992801](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46517992801) на исходном HEAD `fdd1efdf3adf92e5eee70b3e99cc68eb4bed73a4`/testmerge `aacc24f4b3f26109482fe550828e83075ddeab4b`, job142198720453, success34/34: raw inheritance 81 строка (без timestamp-префиксов, L442–522 при нумерации с 1), 12 отказов inheritance с причинами, отдельно 24 отказа workflow-wide. Это исторический точный PR CI, не CI нового редакционного HEAD; опубликованный push выше — отдельный запуск. CI не исполняет временные Probe/Independent/буквальные проверки или все inline. Не повторялись исторические 35/38, clean clone/local Gradle/JUnit/all-inline, полный перебор access/throws/generics/bridge, binary evolution/classloader/JPMS/JIT/JVM/proxy/ORM/bench/stress/other OS/JDK/preview/P2, GUI/HTTP/anchors, полный новый A/C/G4 аудит или новый C-поиск. Данные и хеши приведены по отдельным фактическим отчётам, не пересчитаны редакционной правкой.
