# CORE-INTERFACES — интерфейсы Java 21, контракты и выбор методов

**Java SE 21 · Issue [#70](https://github.com/Melchiorius/backend-interview-labs/issues/70).** Основа: принятый [исследовательский план](../../docs/plans/CORE-INTERFACES-COMPOSITION.md) (IC-01–IC-30); решение [G1 ACCEPTED 00](https://github.com/Melchiorius/backend-interview-labs/issues/64#issuecomment-7049387322). Статья о **правилах языка**; о замене наследования делегированием и стоимости такого выбора — самостоятельная [CORE-COMPOSITION](composition.md).

## Что обещает интерфейс

Представим сервис, который получает число 67 и применяет к нему одну из политик расчёта. Код сервиса должен знать, **какую операцию вправе потребовать**, а не **какой конкретный класс её исполняет**. Интерфейс задаёт ссылочный тип и набор условий, которым обязуются соответствовать реализации. Интерфейс нельзя создать через `new Policy()`; создаются экземпляры классов-реализаторов.

Интерфейс Java 21 — не «класс без реализации»: интерфейс может объявлять abstract, default, static и private методы, но не может хранить instance fields или иметь конструкторы экземпляров. Правила: [JLS 21 §9.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.1), [§9.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.3), [§9.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.4).

## Центральный проверяемый пример: кто исполняет метод

Ниже отдельный **диагностический листинг** для правил интерфейсов. Помимо него [общий запускаемый пример CORE-INTERFACES + CORE-COMPOSITION](../../examples/core/interfaces-composition/README.md) показывает взаимодействие `api.Policy`, `client.Service` и реализаций из пакета `impl` с проверяемым выводом. Этот листинг не следует выдавать за исходник общего проекта: он отдельно проверяет более широкий набор правил разрешения методов.

Сохраните в `InterfaceMechanics.java`:

```java
import java.io.IOException;

public class InterfaceMechanics {
    interface Policy {
        int apply(int value);

        default String label() {
            return helper() + "/" + apply(67);
        }

        private String helper() {
            return "policy";
        }

        static String kind() {
            return "interface";
        }
    }

    static class Standard implements Policy {
        @Override public int apply(int n) { return n + 1; }
    }

    interface Left { default String name() { return "left"; } }
    interface Right { default String name() { return "right"; } }
    static class Both implements Left, Right {
        @Override public String name() {
            return Left.super.name() + "+" + Right.super.name();
        }
    }

    interface Welcome { default String hello() { return "interface"; } }
    static class Parent { public String hello() { return "class"; } }
    static class Descendant extends Parent implements Welcome { }

    interface A { default String value() { return "parent"; } }
    interface B extends A {
        @Override default String value() { return "child"; }
    }
    static class Specific implements A, B { }

    interface AbstractStatus { String status(); }
    interface DefaultStatus {
        default String status() { return "default"; }
    }
    static class Resolved implements AbstractStatus, DefaultStatus {
        @Override public String status() {
            return DefaultStatus.super.status();
        }
    }

    @FunctionalInterface
    interface Operation {
        int calculate(int n);
        boolean equals(Object other);
        default int twice(int n) { return 2 * calculate(n); }
        static int identity(int n) { return n; }
    }

    interface NumberSource { Number get() throws Exception; }
    static class IntegerSource implements NumberSource {
        @Override public Integer get() throws IOException { return 67; }
    }

    public static void main(String[] args) throws Exception {
        Policy policy = new Standard();
        System.out.println(policy.apply(67));
        System.out.println(policy.label());
        System.out.println(Policy.kind());
        System.out.println(new Both().name());
        System.out.println(new Descendant().hello());
        System.out.println(new Specific().value());
        System.out.println(new Resolved().status());
        Operation operation = n -> n + 1;
        System.out.println(operation.twice(67));
        System.out.println(new IntegerSource().get());
    }
}
```

Запуск из папки файла с JDK 21:

```sh
javac --release 21 InterfaceMechanics.java
java InterfaceMechanics
```

Ожидаемый полный stdout:

```text
68
policy/68
interface
left+right
class
child
default
136
67
```

**Порядок девяти строк:**

1. `68` — компилятор допускает `policy.apply(int)` по статическому типу `Policy`, а во время выполнения по фактическому классу объекта `Standard` выбирается его реализация. Проверка допустимости вызова и выбор реализации во время выполнения — разные этапы ([JLS 21 §15.12](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.12)).
2. `policy/68` — унаследованный экземплярный default `label()` вызывает вспомогательный `private`-метод и виртуальную операцию `apply(67)`. Default имеет тело, но это не означает статическое связывание всех вызовов внутри него.
3. `interface` — метод `kind()` статический: здесь используется `Policy.kind()`. Вызов через имя реализующего класса `Standard` или через переменную недопустим; простое имя допустимо в подходящей лексической области или после статического импорта (см. ниже).
4. `left+right` — при двух независимых default класс `Both` **явно разрешает конфликт** и вызывает две допустимые реализации через `InterfaceName.super`.
5. `class` — совместимый публичный экземплярный метод, унаследованный от класса `Parent`, реализует контракт `Welcome`; default его не подменяет.
6. `child` — подинтерфейс `B extends A` более специфичен, чем `A`; переопределив default, он выбирает своё поведение. Порядок перечисления интерфейсов не является алгоритмом «первый побеждает».
7. `default` — конфликт независимых `abstract`- и `default`-деклараций разрешён объявлением собственного метода `Resolved.status()`; внутри него автор явно вызывает default.
8. `136` — функциональный интерфейс имеет один абстрактный метод `calculate`. Объявление `equals(Object)`, соответствующее публичному методу Object, а методы `default` и `static` не создают вторую абстрактную операцию. Лямбда даёт 68, default удваивает результат.
9. `67` — реализация `NumberSource.get()` сужает return type с `Number` до `Integer` и checked throws с `Exception` до `IOException`. Это допустимый случай, а не разрешение менять сигнатуры как угодно.

Общая механика dispatch/override — [CORE-INHERITANCE](inheritance.md); в этой статье рассматривается именно **дополнительный конфликт нескольких интерфейсных контрактов**.

## Как расширяются типы: `extends` и `implements`

`interface Extended extends First, Second` может наследовать несколько интерфейсов, если их методы совместимы. `class Worker extends Base implements First, Second` наследует **один** непосредственный класс и реализует несколько интерфейсов. Класс не может перечислить два прямых superclass. Интерфейсное множественное наследование **не** копирует множество полей состояния разных классов. См. [JLS 21 §9.1.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.1.3) и [§8.1.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.1.5).

Одна реализация удовлетворяет двум совместимым abstract требованиям:

```java
interface First { String name(); }
interface Second { String name(); }

class Employee implements First, Second {
    @Override public String name() { return "employee"; }
}
```

Но наличие общего имени **не означает** совместимость произвольных возвращаемых типов, уровня доступа и checked exceptions.

## Поля интерфейса — не поля каждого объекта

Любое поле интерфейса неявно `public static final` и обязано иметь инициализатор. Например:

```java
interface Settings {
    int LIMIT = 67;           // public static final int
    int[] VALUES = {67};      // public static final int[] reference
}
```

`Settings.LIMIT = 68` — ошибка компиляции: поле final. `Settings.VALUES[0] = 68` — **допустимое присваивание элементу массива** внутри метода: final запрещает переназначить ссылку, но не делает содержимое массива неизменяемым. Публичный изменяемый массив — потенциально плохой контракт API, даже когда формально соответствует JLS. В интерфейсе нет отдельных для каждого объекта полей, `private int state = 67` тоже нельзя ([JLS 21 §9.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.3)).

Два разных объявления поля с одинаковым именем могут быть унаследованы без ошибки, пока обращение не становится неоднозначным:

~~~java
interface A { int X=1; }
interface B { int X=2; }
interface Fields extends A,B { int SUM=A.X+B.X; int N=Integer.parseInt("67"); }
class FieldsDemo { public static void main(String[] args){System.out.println(A.X+","+B.X+","+Fields.SUM+","+Fields.N);} }
~~~

Сохраните пример в отдельном файле `FieldsDemo.java`; `javac --release 21 FieldsDemo.java`, `java FieldsDemo` — ожидается `1,2,3,67`. Если вместо `SUM` написать `int SUM = X;`, компилятор не сможет выбрать между `A.X` и `B.X`. Два пути наследования одного и того же объявления поля, напротив, не создают неоднозначности. Похожее правило действует для унаследованных вложенных типов (§9.5). Поле `N` тоже имеет модификатор `final`, но его инициализатор не является константным выражением: константная переменная должна иметь примитивный тип или тип `String` и быть инициализирована константным выражением. См. [JLS 21 §9.3–9.3.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.3).

### Инициализация интерфейса

Чтение константной переменной `Settings.LIMIT` не запускает инициализацию интерфейса. Чтение неконстантного статического поля или вызов статического метода запускает инициализацию того типа, который объявляет это поле или метод, если он ещё не инициализирован. При инициализации интерфейса его суперинтерфейсы не инициализируются лишь в силу отношения `extends`. При инициализации класса, напротив, инициализируются его суперкласс и рекурсивно найденные суперинтерфейсы, **объявляющие** методы по умолчанию (`default`), в том числе синтетические методы по умолчанию, созданные компилятором. Одного наследования такого метода недостаточно.

Сохраните отдельно `InitDemo.java`:

~~~java
class InitDemo {
    static int mark(String name){System.out.println(name);return 67;}
    interface Anc { int N=mark("Anc"); }
    interface D extends Anc { int N=mark("D"); default void f(){} }
    static class C implements D {}
    interface U { int N=mark("U"); }
    interface V extends U { int N=mark("V"); }
    public static void main(String[] args){new C();System.out.println(V.N);}
}
~~~

При `javac --release 21 InitDemo.java` и `java InitDemo` ожидаются строки `D`, `V`, `67`. Создание экземпляра `C` запускает инициализацию интерфейса `D`, который объявляет метод по умолчанию, но не интерфейса `Anc`. Чтение поля `V.N` запускает инициализацию объявившего его интерфейса `V`, но не его суперинтерфейса `U`. Полный протокол, порядок и исключения — [CORE-INIT](initialization.md), [JLS 21 §12.4.1–2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-12.html#jls-12.4.1).

## Четыре вида методов

| Декларация | Непосредственный смысл | Как используется |
|---|---|---|
| `void run();` | Неявный `public abstract`, тела нет | Конкретный класс обязан удовлетворить требование |
| `default void run() { ... }` | Публичный экземплярный метод с телом | В наследовании, override и dispatch |
| `static void help() { ... }` | Метод самого интерфейса, не наследуется реализацией | `Api.help()` |
| `private void help() { ... }` или `private static ...` | Вспомогательный метод с телом, не наследуется и не входит в публичный API | Доступ в пределах объемлющего верхнеуровневого типа; для экземплярного метода нужен экземпляр |

Отсутствие ключевого слова `public` перед обычным абстрактным методом интерфейса **не делает метод package-private**. Попытка `class X implements Api { void run(){} }` при `interface Api { void run(); }` — ошибка компиляции: реализация снижает видимость public-контракта. Не компилируются и `protected void run();` в интерфейсе, `private abstract void run();`, `static default void run() {}` и `default void run();` без тела.

Вызов `Standard.kind()` из центрального примера отвергается не из-за недоступности, а потому что static-методы интерфейсов **не наследуются классами**. Для private-методов нужно различать доступность объявления, наследование и форму вызова. Основание — [JLS 21 §6.6.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-6.html#jls-6.6.1), [§9.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.4), [§9.4.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.4.1), [§9.4.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.4.3) и [§15.12](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.12).

Статический метод не наследуется также подинтерфейсом. Однако отсутствие наследования не означает запрета простого имени. В файле `Api.java`:

~~~java
package demo;
public interface Api { static int kind(){return 67;} default int inside(){return kind();} }
~~~

В отдельном файле `StaticScope.java`:

~~~java
package demo;
import static demo.Api.kind;
class StaticScope implements Api { public static void main(String[] args){System.out.println(kind()+","+new StaticScope().inside());} }
~~~

Из каталога обоих файлов: `javac --release 21 -d out Api.java StaticScope.java`, затем `java -cp out demo.StaticScope` — ожидается `67,67`. В теле `Api` простое имя `kind` доступно в области видимости объявления самого интерфейса. В классе `StaticScope` простое имя доступно благодаря статическому импорту, а не наследованию. Вызов `Api.kind()` также допустим. Без импорта или другого подходящего объявления `kind()` не становится доступным в реализующем классе только благодаря `implements`. Вызов через имя реализующего класса, например `StaticScope.kind()`, недопустим, как и `api.kind()`, где `api` — переменная типа `Api`. В отдельной проверке 03 без импорта использован класс `Standard`, реализующий `Api`: компилятор отклонил `Standard.kind()` с ключом `cant.resolve.location.args`, а вызов через переменную `api` — с `illegal.static.intf.meth.call`. Оба отказа имеют код завершения 1 и по одной ошибке; подробности в [README общего примера](../../examples/core/interfaces-composition/README.md). См. [JLS 21 §7.5.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-7.html#jls-7.5.3), [§15.12.1–3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.12.1).

### Private-метод: кто может вызвать и нужен ли экземпляр

`private` не означает «доступен только внутри текста данного интерфейса». При обычном обращении из тела типа JLS разрешает доступ к private-члену из тела верхнеуровневого класса или интерфейса, объемлющего его объявление, при соблюдении остальных правил доступности. Для вложенного интерфейса это может быть и код объемлющего класса, и код других вложенных типов того же верхнеуровневого типа. Самостоятельный соседний верхнеуровневый класс не получает такого права даже в том же пакете. См. также [CORE-ACCESS](access.md).

При этом private-метод не наследуется ни подинтерфейсом, ни реализующим классом; он не становится публичной операцией клиента. Доступность не требует наследования. Экземплярный private-метод вызывается на экземпляре (в том числе через переменную интерфейсного типа), а не через имя интерфейса. Private static helper не требует экземпляра; модификатор private по-прежнему ограничивает его доступность.

В центральном листинге `helper()` вызывается внутри `Policy.label()`. Если добавить прямой вызов `policy.helper()` в `InterfaceMechanics.main`, он также будет допустим: `Policy` вложен в тот же верхнеуровневый класс. Не меняя центральный листинг и его девять строк вывода, покажем этот случай отдельным примером. Файл `InterfacePrivateAccessDemo.java`:

~~~java
public class InterfacePrivateAccessDemo {
    public interface Policy {
        int apply(int value);
        private String helper() { return "policy"; }
    }

    public static void main(String[] args) {
        Policy policy = value -> value;
        System.out.println("nestPrivate=" + policy.helper());
    }
}
~~~

~~~sh
mkdir -p out
javac --release 21 -d out InterfacePrivateAccessDemo.java
java -cp out InterfacePrivateAccessDemo
~~~

Ожидаемый stdout: `nestPrivate=policy`. Даже из `static`-метода объемлющего класса допустимо вызвать экземплярный вспомогательный метод, если есть выражение, задающее экземпляр, — здесь переменная `policy`.

**Два независимых отрицательных контраста.** Сохраните их в отдельных файлах рядом с положительным примером. Первый файл `BadExternalPrivateAccess.java` использует доступный тип `InterfacePrivateAccessDemo.Policy` и экземпляр, но расположен в другом верхнеуровневом классе:

~~~java
class BadExternalPrivateAccess {
    static String read(InterfacePrivateAccessDemo.Policy policy) {
        return policy.helper();
    }
}
~~~

Второй файл `BadTypeQualifiedInstance.java` помещает интерфейс и вызов в один верхнеуровневый класс. Даже в экземплярном методе `read()` обращение `Policy.helper()` недопустимо: имя типа перед точкой не предоставляет экземпляр интерфейса.

~~~java
class BadTypeQualifiedInstance {
    interface Policy {
        private String helper() { return "policy"; }
    }

    String read() {
        return Policy.helper();
    }
}
~~~

После компиляции положительного примера выполните по отдельности:

~~~sh
mkdir -p bad-private bad-type
javac --release 21 -XDrawDiagnostics -cp out -d bad-private BadExternalPrivateAccess.java
javac --release 21 -XDrawDiagnostics -d bad-type BadTypeQualifiedInstance.java
~~~

Оба вызова `javac` должны завершиться ненулевым кодом, но по разным причинам: в первом случае — недоступный `private`-член, во втором — попытка вызвать экземплярный метод через имя типа ([JLS 21 §15.12.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.12.3)). **Фактическая локальная проверка роли 02:** три учебных листинга выше (без объявления пакета и дополнительной проверки с `AssertionError`) проверены по отдельности на Debian OpenJDK/javac 21.0.12.1; см. [отчёт 02 с командами и диагностикой](https://github.com/Melchiorius/backend-interview-labs/issues/274#issuecomment-7155944932). Компиляция и запуск положительного примера завершились с кодом 0, stdout — `nestPrivate=policy`. Обе отрицательные компиляции завершились с кодом 1, пустым stdout и одной ошибкой: `compiler.err.report.access: helper(), private, InterfacePrivateAccessDemo.Policy` и `compiler.err.non-static.cant.be.ref: kindname.method, helper()` соответственно. Это результаты учебных листингов, не проверка многофайлового примера роли 03. Конкретные диагностические ключи принадлежат `javac`, а не JLS. Самостоятельные ограничения из раздела «Четыре вида методов» остаются в силе: нельзя сочетать `private abstract` или `static default`, а `default`-метод должен иметь тело.

## Разрешение default/abstract: пять разных ситуаций

### 1. Метод класса и default интерфейса

В центральном примере `Descendant extends Parent implements Welcome` получает `Parent.hello()`, возвращающий `"class"`. Правило «class wins» не означает, что любое совпадение имени и параметров законно. Унаследованный экземплярный метод должен удовлетворять публичному контракту интерфейса: быть `public`, иметь совместимый возвращаемый тип и не расширять множество допустимых проверяемых исключений. Метод суперкласса с модификатором `private` не наследуется. Статический метод класса не реализует экземплярный метод интерфейса.

Два отдельных отрицательных примера (не компилировать вместе):

~~~java
interface Api { default int f(){return 67;} }
class Base { protected int f(){return 68;} }
class ProtectedWins extends Base implements Api {}
~~~

~~~java
interface Api { default int f(){return 67;} }
class Base { public static int f(){return 68;} }
class StaticWins extends Base implements Api {}
~~~

В первом случае недостаточна видимость (`ProtectedWins.java`), во втором статический метод не может реализовать экземплярную операцию (`StaticWins.java`). Если метод `Base` имеет модификатор `private`, он не наследуется; через переменную типа `Api`, ссылающуюся на экземпляр наследника, можно вызвать метод по умолчанию (при отсутствии другого конфликта). Именно эта форма проверена ролью 02 в `PrivateBase.java`. Отдельная разведочная проба прямого вызова `new PrivateBase().f()` на Debian OpenJDK/javac 21.0.12.1 скомпилировалась с кодом 0, но завершилась с кодом 1 и `IllegalAccessError`, stdout пуст. Причина не установлена; это наблюдение конкретного запуска, не часть успешной серии и не общее языковое правило. Независимая проверка роли 04 обязательна. См. [JLS 21 §8.4.8.1–4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.1).

**Опасное упрощение:** «любой метод суперкласса, даже абстрактный, уже реализует метод по умолчанию». Нет: абстрактный метод класса не даёт готового тела.

```java
abstract class Parent {
    public abstract String text();
}
interface Welcome {
    default String text() { return "default"; }
}
class Child extends Parent implements Welcome { } // N03: ошибка javac
```

Несмотря на `Welcome.text()`, конкретный `Child` обязан предоставить реализацию унаследованного абстрактного метода суперкласса. Если `Child` сам абстрактный, это обязательство можно отложить, но создать его экземпляр нельзя. Причина в правилах наследования классов, а не в «малой приоритетности» абстрактного метода ([JLS 21 §8.4.8.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.4)).

### 2. Два независимых default

```java
interface Left  { default int count() { return 67; } }
interface Right { default int count() { return 68; } }
class Broken implements Left, Right { } // N01: конфликт defaults
```

В обычном случае двух независимых методов по умолчанию, без исключения для абстрактного метода суперкласса, класс должен объявить собственное переопределение. Он может вызвать `Left.super.count()`, `Right.super.count()`, обе реализации либо написать новый алгоритм. В центральном примере `Both` вызывает обе. Никакого правила «победит первый/последний в implements» нет.

Есть исключение из правила конфликтов: если абстрактный метод **объявлен в суперклассе и унаследован**, а его сигнатура эквивалентна по переопределению конфликтующим методам, абстрактный промежуточный класс может наследовать оба метода по умолчанию без собственного объявления. Например, отдельный файл `DeferredDemo.java`:

~~~java
abstract class Base { public abstract int f(); }
interface Left { default int f(){return 1;} }
interface Right { default int f(){return 2;} }
abstract class Deferred extends Base implements Left, Right {}
class Finished extends Deferred { public int f(){return 67;} }
class DeferredDemo { public static void main(String[] args){System.out.println(new Finished().f());} }
~~~

`javac --release 21 DeferredDemo.java`, `java DeferredDemo` — ожидается 67. Абстрактный метод суперкласса не предоставляет тела и не переопределяет эти методы по умолчанию. Специальное правило разрешает наследование конфликтующих объявлений при выполнении условий, включая совместимость возвращаемых типов. Конкретный наследник `Finished` всё равно обязан предоставить совместимую реализацию. Исключение не действует, если все унаследованные абстрактные методы объявлены только в интерфейсах ([JLS 21 §8.4.8.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.4)).

Иное положение, если два пути **ведут к одному исходному методу по умолчанию**:

```java
interface Root { default int count() { return 67; } }
interface First extends Root { }
interface Second extends Root { }
class Diamond implements First, Second { }
// new Diamond().count() -> 67
```

Одна реализация унаследована двумя путями — это не два независимо объявленных метода по умолчанию. Ср. [JLS 21 §9.4.1.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.4.1.3), [§8.4.8.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.4).

### 3. Независимые abstract и default — тоже конфликт

```java
interface Required { String label(); }
interface Provided { default String label() { return "default"; } }
class Broken implements Required, Provided { } // N02: нужен override
```

В `Resolved` центрального примера этот случай разрешён явно: `public String status() { return DefaultStatus.super.status(); }`. Метод по умолчанию не устраняет автоматически конфликт с независимо унаследованным абстрактным методом другого интерфейса. Это другая причина ошибки, чем N03 с абстрактным методом **суперкласса**. Нельзя сводить оба механизма к одной схеме приоритетов. Описанное выше исключение для унаследованного абстрактного метода суперкласса применимо и к паре абстрактного метода и метода по умолчанию при соблюдении его условий. Сам подинтерфейс, наследующий два конфликтующих объявления, может разрешить конфликт собственной абстрактной декларацией: `interface Combined extends Required, Provided { @Override String label(); }`. Конкретный класс, реализующий `Combined`, должен предоставить тело; это переобъявление в подинтерфейсе, а не действие исключения для суперкласса.

### 4. Более специфичный подинтерфейс

`B extends A` может переопределить default из `A`. Поэтому `new Specific().value()` возвращает `"child"`: класс реализует более специфичный `B`.

Подинтерфейс также может переобъявить унаследованный default **абстрактным**:

```java
interface Base { default String token() { return "base"; } }
interface MustImplement extends Base {
    @Override String token();
}
class Concrete implements MustImplement {
    @Override public String token() { return "implemented"; }
}
```

У `Concrete` реализация обязательна: более специфичный контракт `MustImplement` требует её. Это не конфликт двух независимых методов по умолчанию ([JLS 21 §9.4.1.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.4.1.1)). Положительный контраст проверен отдельно в `Reabstract.java`.

### 5. Квалифицированный `InterfaceName.super.method()`

Такая форма вызывает конкретную реализацию метода по умолчанию **подходящего непосредственного суперинтерфейса**. Она не равна приведению типа: `((Left) this).name()` выполняет обычный виртуальный вызов и может снова попасть в переопределение класса.

Два отдельных отрицательных фрагмента:

```java
interface A { default void run() {} }
interface B extends A {}
class N11_NonDirectSuper implements B {
    void test() { A.super.run(); } // N11: A не direct superinterface
}
```

```java
interface A { default void run() {} }
interface B extends A {}
class N12_RedundantSuper implements A, B {
    void test() { A.super.run(); } // N12: A redundant через B
}
```

В первом фрагменте `A` не является непосредственным суперинтерфейсом класса. Во втором `A` указана напрямую, но одновременно является суперинтерфейсом более специфичного `B` — такой квалификатор тоже запрещён. Каждую отрицательную программу компилируйте в **отдельном файле**, чтобы повторные объявления `A/B` не скрыли истинную причину отказа. См. [JLS 21 §15.12.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.12.1).

Аналогичная ошибка возникает через непосредственный суперкласс, который уже реализует `A`. Отдельный файл `BadSuper.java`:

~~~java
interface A { default void f(){} }
class Base implements A {}
class BadSuper extends Base implements A { void test(){A.super.f();} }
~~~

Компилятор отклоняет `A.super.f()` в `BadSuper.java`: суперкласс уже реализует `A`. Запрещено также обходить отличное переопределяющее объявление из другого непосредственного суперкласса или суперинтерфейса (§15.12.3). Даже допустимый по структуре квалификатор не позволяет вызвать абстрактный метод без тела. Это отдельные проверки, не выбор виртуальной реализации при обычном вызове. См. [JLS 21 §15.12.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.12.3).

## Возвращаемые типы и проверяемые исключения: ещё одно измерение конфликтов

Переопределение должно иметь совместимый возвращаемый тип (return-type-substitutability), соблюдать ограничения на объявляемые проверяемые исключения и сохранять достаточную видимость. **Допустимое сужение**:

```java
import java.io.IOException;
interface Source { Number get() throws Exception; }
class Good implements Source {
    @Override public Integer get() throws IOException { return 67; }
}
```

`Integer` — подтип `Number`, `IOException` — подтип `Exception`. Это соответствует последней строке центральной программы.

**Недопустимое расширение возвращаемого типа:**

```java
interface Source { Integer get(); }
class Bad implements Source {
    @Override public Number get() { return 67; } // compile-time error
}
```

**Недопустимое расширение множества проверяемых исключений в `throws`:**

```java
import java.io.IOException;
interface Source { int get() throws IOException; }
class Bad implements Source {
    @Override public int get() throws Exception { return 67; } // compile-time error
}
```

Эти фрагменты намеренно самостоятельны: их типы не должны смешиваться с другими примерами в одной компиляции. Совпадения имени и параметров недостаточно: несовместимый возвращаемый тип или расширение множества проверяемых исключений может сделать конкретное переопределение незаконным. При этом различия в `throws` сами по себе не запрещают наследование совместимых объявлений абстрактных методов. Точная основа: [JLS 21 §8.4.8.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.3), [§8.4.8.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.4), [§9.4.1.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.4.1.2). Это отдельный контрпример для IC-21, не только переобъявление метода абстрактным из плана G1.

Одна реализация может удовлетворить независимым контрактам с разными совместимыми возвращаемыми типами и непересекающимися множествами проверяемых исключений. Сохраните `CovariantDemo.java`:

~~~java
import java.io.IOException;
import java.sql.SQLException;
interface R1 { Number get() throws IOException; }
interface R2 { Integer get() throws SQLException; }
@FunctionalInterface interface R3 extends R1,R2 {}
class Good implements R3 { public Integer get(){return 67;} }
class CovariantDemo { public static void main(String[] args){R3 lambda=()->68;System.out.println(new Good().get()+","+lambda.get());} }
~~~

`javac --release 21 CovariantDemo.java`, `java CovariantDemo` — ожидается `67,68`. `Integer` совместим с обоими возвращаемыми типами; реализация не объявляет проверяемых исключений. Если добавить к `Good.get()` `throws IOException`, компилятор отвергнет реализацию по контракту `R2` (отдельная отрицательная проба `BadThrows.java`). Объявляемое проверяемое исключение должно быть допустимо по **каждому** переопределяемому контракту; можно не объявлять ни одного. Если у двух абстрактных методов с одинаковыми параметрами несовместимые возвращаемые типы (например, `Number` и `String`), уже само наследование обоих в подинтерфейсе без разрешения незаконно (`BadReturn.java`). Функциональный тип `R3` здесь не содержит проверяемых исключений ([JLS 21 §9.4.1.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.4.1.3), [§9.9](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.9)).

## Интерфейс и методы `Object`

Интерфейс не наследует `java.lang.Object` как класс. Но JLS задаёт специальные правила для публичных экземплярных методов `Object` ([§9.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.2)). Правило §9.4.1.2 **запрещает** метод по умолчанию, сигнатура которого эквивалентна по переопределению сигнатуре метода `Object`, не объявленного `private`:

```java
interface Broken {
    default String toString() { return "bad"; } // N04
}
```

Аналогично нельзя объявить `default boolean equals(Object other)` (N17). Однако **абстрактное** `boolean equals(Object other);` допустимо: тип может требовать этот контракт, и такая декларация не добавляет вторую абстрактную операцию для SAM. Утверждение «в интерфейсах вообще нельзя объявлять equals» неверно. Подробный контракт identity и value-equality — [CORE-OBJECT](object.md), [CORE-EQUALITY](equality.md). Правила: [JLS 21 §9.4.1.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.4.1.2).

**Граница нормы и реализации.** Буквальное правило §9.4.1.2 относится к методам `Object`, не объявленным `private` (non-private), включая `protected clone()`. Роль 02 на Debian OpenJDK/javac 21.0.12.1 выполнила `javac --release 21 -XDrawDiagnostics CloneDefault.java` для отдельного файла `interface CloneDefault { default Object clone(){return null;} }`: компиляция завершилась с кодом 0 без диагностики, запуска не было. Отдельная отрицательная проба с обычным `default equals` завершилась с кодом 1 (`default.overrides.object.member`). Это наблюдение конкретного компилятора, не опровержение JLS и не гарантия переносимости `default clone()`. Причина расхождения здесь не установлена. Не путайте его с допустимым абстрактным `clone()` при определении SAM; независимая проверка 04 обязательна.

## Functional interface, marker и abstract class

**Функциональный интерфейс (SAM)** в Java 21 — интерфейс, который **не объявлен с модификатором `sealed`** и имеет одну логическую абстрактную операцию. Не считаются самостоятельными SAM-операциями его методы `default`, `static` и `private`, а также объявления абстрактных методов, совпадающие с публичными методами `Object`. В центральном примере `Operation` допускает лямбду, хотя содержит `equals(Object)`, `twice()` и `identity()`. Аннотация `@FunctionalInterface` проверяет правильность объявления, но не изменяет его типовую семантику.

Формально из множества абстрактных методов исключаются методы с сигнатурами публичных экземплярных методов `Object`; среди оставшихся должен существовать метод, сигнатура которого является подсигнатурой (subsignature) сигнатуры каждого метода этого множества, а возвращаемый тип допустим для замены возвращаемого типа каждого из них (return-type-substitutable). Поэтому две унаследованные декларации `R1.get` и `R2.get` в примере выше образуют одну логическую операцию `R3`. Защищённый `Object.clone()` не является публичным, поэтому абстрактный `clone()` **не исключается**:

~~~java
@FunctionalInterface interface CloneSam { Object clone(); }
class CloneSamDemo { public static void main(String[] args){CloneSam c=()->67;System.out.println(c.clone());} }
~~~

`javac --release 21 CloneSamDemo.java`, `java CloneSamDemo` — ожидается 67. Если добавить `void run();` в `CloneSam`, компилятор отвергнет аннотацию: остаются две операции (`BadCloneSam.java`). Аннотация необязательна. Обобщённый абстрактный метод `interface Generic { <T> T id(T x); }` может образовать функциональный интерфейс, однако `Generic g = x -> x;` не компилируется (`BadGenericLambda.java`): функциональный тип с собственными параметрами типа не подходит для лямбды. Это не запрет на лямбды для всех параметризованных интерфейсов. См. [JLS 21 §9.8–9.9](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.8), [§15.27.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.27.3), [CORE-GENERICS](generics.md).

Даже одна abstract-операция не делает `sealed`-интерфейс функциональным. Такой интерфейс не может быть целью lambda expression:

```java
sealed interface ClosedPolicy permits ClosedPolicyImpl {
    int apply(int value);
}
final class ClosedPolicyImpl implements ClosedPolicy {
    public int apply(int value) { return value; }
}
class Probe {
    ClosedPolicy policy = value -> value + 1; // compile-time error
}
```

Это нормативное условие SAM, а не подробный разбор `sealed`/`permits`: ограничения прямых подтипов и запрет lambda-target для sealed interface разобраны отдельно в [CORE-SEALED](sealed.md). **IC-25 остаётся границей данной статьи**, не утверждением, что вся тема sealed раскрыта внутри CORE-INTERFACES.

```java
@FunctionalInterface
interface Broken {
    void first();
    void second(); // N13: две независимые abstract-операции
}
```

**Интерфейс-маркер (marker interface)** служит смысловой меткой типа: он не вводит обязательных для реализации операций, в том числе через наследование. Это соглашение о назначении интерфейса, а не отдельная категория JLS. Оно не означает отсутствия неявных публичных методов, соответствующих методам `Object` (§9.2):

```java
interface Marker {}
class Tagged implements Marker {}
// new Tagged() instanceof Marker -> true
```

Такую метку может интерпретировать конкретный API или пользовательский код; сама метка не даёт объекту нового алгоритма. Пустое тело интерфейса ещё не делает его маркером: `interface Task extends Runnable {}` наследует обязательную операцию `run()`, хотя собственных методов не объявляет. `Task` остаётся функциональным интерфейсом. См. [JLS 21 §9.8](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.8). Лямбды и основные формы ссылок на методы разобраны в [CORE-FUNCTIONS](functions.md); сложные случаи intersection types и generics остаются границей отдельного углубления.

**Интерфейс и абстрактный класс — не взаимозаменяемые декларации.**

| Характеристика | Интерфейс | Абстрактный класс |
|---|---|---|
| Непосредственное наследование | Несколько superinterfaces | Один superclass |
| Instance fields / конструктор | Нет | Да |
| Реализация | Default, static, private при ограничениях §9 | Обычные public/protected/private/final методы, abstract и шаблонные методы |
| Shared invariant / защищённый шаг | Нет собственного instance state | Может иметь protected state и final template |
| Типовой контракт | Многие несвязанные классы могут его реализовать | Участвует в одной цепочке наследования классов |

```java
abstract class Counter {
    protected final int initial;
    Counter(int initial) { this.initial = initial; }
    protected abstract int delta();
    public final int value() { return initial + delta(); }
}
class PlusOne extends Counter {
    PlusOne(int initial) { super(initial); }
    @Override protected int delta() { return 1; }
}
// new PlusOne(67).value() -> 68
```

Здесь состояние и конструктор являются частью реализации абстрактного класса. Интерфейс не хранит поле `initial` для каждого объекта. Но это не означает, что абстрактный класс *всегда лучше*: когда требуется комбинировать независимые политики, бывает удобнее [CORE-COMPOSITION](composition.md). Основание: [JLS 21 §8.1.1.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.1.1.1), [§8.1.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.1.5), [§9.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.3).

## Как правильно проверять отрицательные примеры

Все отрицательные фрагменты сохраняются в **разных** файлах (например, `N02.java` или `N03.java`). У них могут повторяться имена `A/Left/Bad`. Выполняйте:

```sh
javac --release 21 -d out N02.java
```

Ожидается **ненулевой exit code именно по нужной причине**. Ошибка «duplicate class» после склейки фрагментов не является доказательством abstract/default conflict. Текст диагностики зависит от компилятора; нормативен механизм JLS, не конкретные слова сообщения. Полный исследовательский комплект N01–N19 приведён в [плане G1 §5.2](../../docs/plans/CORE-INTERFACES-COMPOSITION.md), где роль 01 зафиксировала 19 независимых отказов. Это не означает, что автор данной статьи прогнал все 19 случаев повторно на её HEAD.

В [отчёте роли 02 #7164948377](https://github.com/Melchiorius/backend-interview-labs/issues/295#issuecomment-7164948377) приведены исходники, команды, результаты и диагностические ключи изолированных проб обеих статей на авторском коммите `4eb7b28fe36aefe949bf5837fcc0f3ee6957a8ce` (Debian OpenJDK/javac 21.0.12.1). Общий объём для двух статей: 23 отдельные компиляции, из них 12 с кодом 0 и 11 с ожидаемым кодом 1, и 11 успешных запусков JVM. Отдельно зафиксирована разведочная проба прямого вызова `new PrivateBase().f()` (компиляция 0, выполнение 1 с `IllegalAccessError`, stdout пуст); она не входит в успешную серию. Эти числа не означают количество тестов и не являются повторным запуском B2c или полного скрипта общего примера.

## Матрица CORE-INTERFACES

| ID | P | Раскрытие |
|---|---|---|
| IC-01 | P0 | «Что обещает интерфейс», центральный пример |
| IC-02 | P0 | «extends и implements» |
| IC-03 | P0 | «Четыре вида методов» |
| IC-04 | P0 | «Поля интерфейса» |
| IC-05 | P0 | Центральный пример, строка 1; CORE-INHERITANCE |
| IC-06 | P0 | «Метод класса и default»; N03 |
| IC-07 | P0 | «Два независимых default»; N01 |
| IC-08 | P0 | «Abstract и default»; N02 |
| IC-09 | P0 | «Более специфичный подинтерфейс» |
| IC-10 | P0 | «InterfaceName.super.method»; N11/N12 |
| IC-11 | P0 | «Интерфейс и методы Object»; N04/N17 |
| IC-12 | P0 | «Интерфейс и абстрактный класс» |
| IC-13 | P0 | «Functional interface, marker» |
| IC-17 | P1 | «Четыре вида методов», static/private |
| IC-18 | P1 | Совместимые abstract contracts, marker |
| IC-19 | P1 | Выбор метода, class/default/specific override |
| IC-20 | P1 | Инициализация и CORE-INIT |
| IC-21 | P1 | Return-type и checked throws; два отрицательных контрпримера |
| IC-25 | P2 | Sealed interfaces — граница CORE-SEALED |
| IC-26 | P2 | Основы обобщённых типов и стирания — [CORE-GENERICS](generics.md), [CORE-ERASURE](erasure.md); детали bridge-байткода — граница |
| IC-27 | P2 | Лямбды и ссылки на методы — [CORE-FUNCTIONS](functions.md); intersection types — граница углубления |
| IC-28 | P2 | Source/binary API compatibility — отдельное исследование |

Оставшиеся **IC-14–IC-16 P0** (strategy/delegation/decorator), **IC-22–IC-24 P1** и **IC-29–IC-30 P2** раскрыты в [CORE-COMPOSITION](composition.md). Не нужно переписывать содержание соседней статьи здесь.

## Ограничения и источники

- **Языковые гарантии:** [JLS 21 §9.1–§9.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html), [§9.8](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.8), [§8.4.8](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8), [§15.12](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.12), [§12.4.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-12.html#jls-12.4.1).
- **Java SE 21 API:** [Runnable](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Runnable.html), [Comparator](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Comparator.html), [Function](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/function/Function.html).
- **Независимые интервью-вопросы:** [in28minutes](https://github.com/in28minutes/JavaInterviewQuestionsAndAnswers), [Hruday-Boppa](https://github.com/Hruday-Boppa/Core-Java-Interview-Questions-List), [Chernyshov RU](https://github.com/ViacheslavChernyshov/java-interview-questions-and-answers), [teamlead](https://github.com/teamlead/java-interview-questions). Это источники формулировок вопросов, **не** доказательство гарантий JLS или частоты на рынке.

**Границы P2.** Sealed/permits (IC-25), продвинутые SAM/lambda (IC-27) и бинарная совместимость API при добавлении default/abstract (IC-28) — отдельные темы. Основы generics и erasure (IC-26) разобраны в [CORE-GENERICS](generics.md) и [CORE-ERASURE](erasure.md). В частности, добавление default к существующему интерфейсу **не** обещает отсутствия source-level конфликтов при множественном наследовании. Полная модель class initialization — в [CORE-INIT](initialization.md), composition/LSP/design — в [CORE-COMPOSITION](composition.md). Успешная компиляция одного сценария не доказывает отсутствие конфликтов во всех реализациях.

## Связь с единым многофайловым примером роли 03

[README, команды и источники](../../examples/core/interfaces-composition/README.md) · [код интерфейса Policy](../../examples/core/interfaces-composition/src/api/Policy.java) · [точка входа Java-программы](../../examples/core/interfaces-composition/src/client/InterfaceCompositionDemo.java) · [expected.stdout](../../examples/core/interfaces-composition/expected.stdout).

Это **одна** группа примеров с реальными пакетами. Контракт `api.Policy` имеет единственную абстрактную операцию `int apply(int)`, default `describe(int)` и закрытый вспомогательный метод форматирования `private static`. Клиентский `Service` принимает политику через конструктор; классы-реализаторы и декоратор живут в `impl`. Для проверки разрешения методов в entry point используются две отдельные небольшие иллюстрации:

- `Resolved implements LeftOrigin, RightOrigin` явно вызывает `LeftOrigin.super.origin()` и `RightOrigin.super.origin()` → `left|right`;
- `ClassWins extends OriginBase implements LeftOrigin` использует конкретный метод родителя вместо default → `class`.

Строки наглядно подтверждают случаи class precedence и default/default с явным override, но **не покрывают автоматически** N02 (abstract/default), N03 (abstract superclass), N11 (non-direct) и N12 (redundant). Эти отдельные отрицательные случаи разобраны выше и должны проверяться отдельными вызовами javac; общий положительный проект не смешивает их с валидными исходниками.

Для проверки из корня репозитория:

```sh
bash examples/core/interfaces-composition/verify.sh
```

Скрипт компилирует Java 21, запускает `client.InterfaceCompositionDemo` и сравнивает десять строк stdout этой программы с `expected.stdout` через `diff -u`. Затем отдельно проверяет B2c (положительный пример и две намеренно некомпилируемые программы) и печатает итоговый маркер. Полный вывод скрипта отличается от эталона основной программы. Успешное сравнение — доказательство **конкретного сценария**, но не всей таблицы IC-01–IC-30. Разница между допустимым API и качеством делегирования разобрана в [CORE-COMPOSITION](composition.md).
