# CORE-REFLECTION — динамическая инспекция, вызов и границы доступа в Java 21

**Задача:** понять, какие сведения `Class` и `java.lang.reflect` действительно предоставляют во время выполнения, как они соотносятся с исходным кодом и почему «вижу private Method» ≠ «могу его вызвать». Читатель должен уметь пройти цепочку *получение Class → поиск члена → проверка доступа → вызов/создание → причина исключения*, включая узкую проверку JPMS. Основание — [принятый G1-план](../../docs/plans/CORE-ANNOTATIONS-REFLECTION.md), [Class API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Class.html), [Method](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/Method.html) и [AccessibleObject](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/AccessibleObject.html), все **Java SE 21**.

**Адресная матрица:** RF-01–RF-18 — 18 P0, RF-19–RF-23 — 5 P1, RF-24–RF-28 — 5 P2, всего **28/28**. Вместе с [аннотациями](annotations.md) — **53/53 (35 P0/10 P1/8 P2)**. Точно разграничиваем темы: [классы](classes.md), [видимость](access.md), [инициализация](initialization.md), [generics](generics.md), [erasure](erasure.md), [nested classes](nested-classes.md), [records](records.md). Здесь нет нового полного курса ClassLoader, JPMS, Security Manager, JMM или GC.

## 1. Получение Class — ещё не создание объекта и не обязательно инициализация (RF-01, RF-02, RF-16)

Объект `Class<?>` отражает runtime-класс или interface/primitive/array тип. Он не означает «создан новый объект нужного класса», а ссылка на `Class` — не универсальное доказательство, что выполнен static initializer.

~~~java
class Account {
    Account(int id) { this.id = id; }
    final int id;
}
class ClassLookup {
    void demo() throws ClassNotFoundException {
        Account account = new Account(67);
        Class<?> a = Account.class;
        Class<?> b = account.getClass();
        System.out.println(a == b);                    // true
        Class<?> primitive = int.class;
        Class<?> array = String[].class;
        System.out.println(primitive.isPrimitive());   // true
        System.out.println(array.isArray());           // true
        System.out.println(array.getComponentType());  // class java.lang.String
    }
}
~~~

`Foo.class` — class literal, `obj.getClass()` — класс *реального объекта* (может быть subclass объявленного типа переменной), `Class.forName(String)` — поиск класса по имени с инициализацией в условиях указанной перегрузки. Перегрузка `Class.forName(name, false, loader)` позволяет загрузить/связать класс **без запроса его инициализации**; инициализация может произойти позднее по другой причине. Не смешивайте **loading**, **linking** и **initialization** (JLS [§12.2–12.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-12.html#jls-12.4)).

В G1 `RF17b=true` говорит о совпадении Class после `Class.forName(Lazy.class.getName(), false, loader)`; лишь следующий активный запрос через `Class.forName(name)` инициировал печать **RF18=static-init**, затем **RF17c=Lazy**. Это реальный stdout-порядок, а не предположение, что вызов `Class.forName(false)` «всегда обходится без loading». Границы: уже инициализированный класс не запускает статический блок повторно, пользовательские ClassLoader и сложная динамическая загрузка тут не исследованы.

Для примитивов `int.class.isPrimitive()==true` (RF25), для массива `String[].class.isArray()==true` (RF26), `String[].class.getComponentType().getSimpleName()=="String"` (RF27), а `Class.forName("java.lang.String")==String.class` (RF28). Получение Class для массива не означает создание всех его элементов.

### 1.1 Идентичность, проверка типа и способы поиска

Для обычного ссылочного класса или интерфейса одного binary name недостаточно: идентичность определяется также defining loader; классы массивов создаёт JVM, их идентичность зависит от типа компонента, включая его загрузчик. Примитивы и void не определяются пользовательским загрузчиком. См. [CORE-CLASSLOADER](classloaders.md) и [JVMS §5.3](https://docs.oracle.com/javase/specs/jvms/se21/html/jvms-5.html#jvms-5.3). `void.class.isPrimitive()` истинно; `int.class != Integer.class`. `String[][].class.getComponentType() == String[].class`: снимается одно измерение. Вызов getClass на null приводит к NPE.

`Number.class.isInstance(67)` истинно (аргумент здесь boxed Integer), `int.class.isInstance(67)` ложно; isInstance проверяет объект, для null возвращает false, для primitive Class (включая void) всегда false. `Number.class.isAssignableFrom(Integer.class)` истинно, обратное — ложно: слева тип назначения, справа тип источника. Для primitive Class isAssignableFrom истинно только при совпадении токенов; это не проверка boxing/widening при вызове. В Bound эти контрасты и размерность массива проверены утверждениями.

| Способ | Имя и загрузчик | Инициализация / отсутствие типа |
|---|---|---|
| Class.forName(name) | Binary name, определяющий загрузчик вызывающего класса | Запрашивает инициализацию; отсутствие — ClassNotFoundException |
| Class.forName(name, initialize, loader) | Явный loader; null означает bootstrap loader | false не инициирует initialization, не гарантирует завершения всех стадий linkage; отсутствие — ClassNotFoundException |
| Class.forName(module, name) | Binary name класса в заданном Module | Не запрашивает linking или initialization; возвращает null, если класс не найден в этом модуле |

Вложенный обычный класс ищут по binary name (например Outer$Inner), массивы в строковых перегрузках — по именам вида [I или [[Ljava.lang.String; (не String[][]). Module-перегрузка не поддерживает массивы. Имя int не заменяет int.class: поиск не возвращает primitive Class; в опыте получен CNFE. Возможны LinkageError при загрузке/связывании, ExceptionInInitializerError при инициализации (если исходное исключение не Error), NoClassDefFoundError при последующем активном использовании ошибочного класса. Само получение Method не инициирует static initializer; вызов static метода, создание объекта и чтение/запись static Field при необходимости инициируют его. В Bound фактически `inspect=Lazy` предшествует `init=Lazy`; первый reflective static вызов BadInit дал ExceptionInInitializerError с причиной IllegalStateException, следующий — NoClassDefFoundError. Это конкретный сценарий, не универсальный порядок внутренних проверок; см. [инициализация](initialization.md).

## 2. «Public/inherited» и «declared» — разные наборы (RF-03, RF-04, RF-05, RF-06)

Отражение типов отвечает на разные вопросы, поэтому методы поиска нельзя использовать взаимозаменяемо:

| API Class | Какие элементы включает | Что не обещает |
|---|---|---|
| `getMethods()` / `getMethod(name, types...)` | Public methods, в том числе публичные inherited по правилам API | Не содержит произвольные private methods из superclass |
| `getDeclaredMethods()` / `getDeclaredMethod(...)` | Методы, **объявленные в этом классе**, независимо от public/private | Не включает просто унаследованные методы |
| `getFields()` / `getField(...)` | Public поля, включая допустимые inherited | Не получает все declared private поля |
| `getDeclaredFields()` / `getDeclaredField(...)` | Поля, объявленные именно классом | Не собирает поля всех superclasses |
| `getConstructors()` / `getConstructor(...)` | Public constructors этого класса | Конструкторы не наследуются |
| `getDeclaredConstructors()` / `getDeclaredConstructor(...)` | Конструкторы всех видимостей, объявленные классом | Наличие `Constructor` ещё не разрешает `newInstance` |

~~~java
import java.lang.reflect.*;

class Base {
    public int inheritedValue = 7;
    public void inherited() {}
}
class Child extends Base {
    private int secret = 67;
    private void hidden() {}
    public Child(int value) { secret = value; }
}

class Lookups {
    static void inspect() throws ReflectiveOperationException {
        Class<?> c = Child.class;
        Method publicInherited = c.getMethod("inherited");   // найден
        Method declaredPrivate = c.getDeclaredMethod("hidden"); // найден
        Field privateField = c.getDeclaredField("secret");
        System.out.println(publicInherited.getDeclaringClass()); // class Base
        System.out.println(declaredPrivate.getModifiers()); // флаги private (числовой бит)
        System.out.println(Modifier.isPrivate(privateField.getModifiers())); // true
    }
}
~~~

Реальная G1 `ReflectionProbe` содержала **отдельный top-level ReflectTarget**, наследующий Parent. Вывод: `RF02=true` унаследованный public method через `getMethods`; `RF03=false` тот же метод **не объявлен** в ReflectTarget; `RF04=true` private hidden присутствует в `getDeclaredMethods`. `RF05=true / RF06=false / RF07=true` аналогично разделяют inherited public field и собственный private field. `RF08=1:2` — один public constructor против двух declared; это **счёт для этого конкретного класса**, не универсальная формула.

**Важное:** `getDeclaredMethod("hidden")` успешно возвращает объект `Method`; право вызвать его проверяется отдельно, см. §3. `getMethod("missing")` — checked `NoSuchMethodException` при исполнении (RF17), а не compiler-negative, если исключение обработано.

### 2.1 Точные токены, мосты и скрытие полей

При поиске getMethod/getDeclaredMethod указываются точные Class формальных параметров после erasure: `getMethod("widen", long.class)` найдёт widen(long), Integer.class или int.class не заменяют long.class. Это не разрешение перегрузки Java и не invocation conversions. У интерфейса наследуются подходящие public instance методы, но static interface methods не наследуются; Class для интерфейса не добавляет Object.toString, для массива getMethod не обнаруживает clone (хотя массив имеет специальный clone в языке). Массив length также не Field. Plural API могут включать несколько методов с одинаковым именем и параметрами, разными return types (bridge/covariant). getDeclaredMethod при нескольких подходящих выбирает метод с наиболее специфичным возвращаемым типом, если такой есть, иначе произвольно; getMethod объединяет подходящие public методы текущего типа, superclass и superinterfaces (из superinterfaces только instance), группирует по VM-сигнатуре с return type; внутри группы приоритет у объявления класса перед интерфейсом и у более специфичного declaring type среди классов или среди интерфейсов. Затем выбирается метод с максимально специфичным return type среди оставшихся; при нескольких несравнимых или равноправных кандидатах допустим произвольный выбор по контракту Class API. Не обещайте порядок массивов или доступность каждого найденного public члена.

Bound: Child переопределяет Parent.value():Number с Integer. Два declared value — Integer (bridge=false, synthetic=false) и Number (true,true); оба одиночных поиска вернули Integer. Вызов Parent.class.getMethod("value").invoke(child) дал 67. Отдельно подтверждено наследование default-метода интерфейса. Поиск у Child статического метода интерфейса, у Api — Object.toString, у String[] — clone завершился NoSuchMethodException в каждом случае; поиск поля length у String[] дал NoSuchFieldException.

Поле выбирается по объявляющему классу, не по динамическому dispatch: если Parent.field=6, Child.field=7, чтение найденных через эти два Class полей на одном child даёт 6 и 7. getField ищет public поле: сначала среди объявленных текущим типом, затем рекурсивно прямые superinterfaces в порядке объявления, затем superclass. getDeclaredField не обходит иерархию. В Bound FieldOrder extends Parent implements Api без собственного field: getField("field").getDeclaringClass() == Api.class. Это отличается от вызова переопределённого метода. См. [Field API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/Field.html).

Field.get упаковывает primitive значение, getLong для int допустим (widening), set допускает unboxing и widening, но не narrowing; статические операции get/set игнорируют receiver. Для instance необходим объект подходящего типа (null → NPE, неподходящий → IllegalArgumentException). В Bound set(byte67) на int и getLong дали 67; set(long67) отклонён. Доступ к полю и право записи final — разные вопросы (§8).

## 3. Наличие private члена, caller access и nestmates (RF-06, RF-07, RF-13, RF-18; RF-23 P1)

Обычные проверки доступа не исчезают, когда мы получаем `Field` или `Method`:

~~~java
import java.lang.reflect.*;

class Vault {
    private int secret = 67;
    private String hidden() { return "hidden"; }
}

class ExternalReader {
    static void inspect() throws ReflectiveOperationException {
        Vault vault = new Vault();
        Field field = Vault.class.getDeclaredField("secret");
        System.out.println(field.canAccess(vault));  // false в этом top-level примере
        System.out.println(field.trySetAccessible()); // true для этих двух классов в unnamed module
        System.out.println(field.getInt(vault));     // 67

        Method m = Vault.class.getDeclaredMethod("hidden");
        // m.invoke(vault); // без открытия здесь IllegalAccessException
        if (m.trySetAccessible()) {
            System.out.println(m.invoke(vault));   // hidden
        }
    }
}
~~~

`canAccess(receiver)` спрашивает, способен ли конкретный caller законно получить доступ при текущем режиме (для non-static поле нужен корректный instance receiver; для static — null). `trySetAccessible()` пытается подавить стандартные Java access checks и возвращает `true`/**`false`** в зависимости от правил доступа и модулей. `setAccessible(true)` на запрещённом deep access может выбросить runtime `InaccessibleObjectException`. **Не** путайте `IllegalAccessException` при вызове неразрешённого члена с `InaccessibleObjectException` при попытке сделать его доступным. [AccessibleObject API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/AccessibleObject.html).

**Критический контрпример G1 RF_NEST:** первоначально target был static nested class внутри ReflectionProbe. Тогда caller и target оказались **nestmates**: private access оказался допустим, `canAccess=true`, ожидаемой `IllegalAccessException` не было. Это **реально проверенная отрицательная проверка гипотезы**, а не теория. Из-за неё финальный G1 вынес `ReflectTarget` в **отдельный top-level класс** (в том же Java source, но не в том же nest). Это обеспечило в данном сценарии `RF09=false` и **RF19=IllegalAccessException** до открытия, после `trySetAccessible` — `RF10=true`, `RF20=true` и `RF21=hidden:67`.

Поэтому фраза «private всегда недоступен из reflection без setAccessible» **неверна**. Более того, «trySetAccessible всегда откроет private» тоже неверна, особенно при named modules.

### 3.1 Что именно проверяет canAccess

| Член | Допустимый аргумент canAccess |
|---|---|
| Instance method / field | Ненулевой экземпляр объявляющего класса или его подтипа |
| Static method / field | null |
| Constructor | null |

Нарушение этих требований даёт IllegalArgumentException, в том числе null для instance. Не переносите этот контракт на invoke/get/set: у static операций receiver игнорируется, null у instance invoke вызывает NPE. canAccess проверяет доступ текущего caller с учётом флага подавления проверок; deprecated isAccessible сообщает о флаге, а не о возможности доступа. Успешный trySetAccessible меняет флаг конкретного reflected object, не открывает весь Class, не делает все будущие Method/Field доступными. setAccessible(false) восстанавливает обычные проверки, не гарантирует canAccess=false для изначально доступного члена. При настроенном legacy SecurityManager проверки ReflectPermission("suppressAccessChecks") могут привести к SecurityException (включая trySetAccessible); это нормативное ограничение, не проверялось.

В отдельном top-level Child получены два Field для private secret: оба canAccess=false, исходное чтение IllegalAccessException, открытие первого даёт true, второй остаётся false; setAccessible(false) восстанавливает false. Bound также подтвердил IllegalArgumentException при static canAccess(c), instance canAccess(null), неподходящем receiver и constructor.canAccess(non-null). Исторический RF_NEST сохраняет противоположный допустимый случай, а не универсальное правило.

## 4. Настоящая модульная граница: exports против opens (RF-08, RF-13, RF-18; RF-23 P1)

Начиная с модульной Java, простое наличие `Method`/`Field` не даёт обхода инкапсуляции. В узком, **фактически проверенном G1** сценарии два named modules: `m.target` с публичным классом `api.Vault` и `m.client` с reflective caller `client.Inspect`. В обоих вариантах клиент требует target: `module m.client { requires m.target; }`. Отличается **только** дескриптор target.

~~~java
// exports-only: m.target/module-info.java
module m.target {
    exports api;
}
~~~

В отдельном дереве исходников, для эксперимента с deep reflection, target объявлен так:

~~~java
// exports+opens: m.target/module-info.java
module m.target {
    exports api;
    opens api to m.client;
}
~~~

Это **альтернативные module-info.java**, а не два объявления одного module в одном source tree. Клиент вызывает публичный метод `Vault.read()` и пытается получить доступ к приватному полю `secret` через `trySetAccessible`. Отдельные компиляции:

~~~bash
javac --release 21 -Xlint:all -d mods --module-source-path src -m m.target,m.client
java --module-path mods -m m.client/client.Inspect
~~~

| Вывод отдельного JVM запуска | Только exports | exports + opens api to m.client |
|---|---|---|
| JM01 (публичный read) | `67` | `67` |
| JM02 (trySetAccessible private) | `false` | `true` |
| JM03 (field.getInt) | `IllegalAccessException` | `67` |

В G1 **оба варианта действительно скомпилированы и запущены** с `--module-path`: отдельный output 3+3 и сравнение с двумя эталонами, а не «module-info написан — значит работает». `exports api` разрешил публичный API клиента; `opens api to m.client` в конкретной графовой конфигурации разрешил deep reflection. У `api.Vault` был добавлен явный public constructor, потому что исходная версия порождала `[missing-explicit-ctor]` при `-Xlint:all` — этот warning был реально устранён. [JLS §7.7](https://docs.oracle.com/javase/specs/jls/se21/html/jls-7.html#jls-7.7), [AccessibleObject Java21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/AccessibleObject.html).

Для отдельного разбора реального графа из **трёх** named modules, `requires transitive/static`, qualified exports и runtime `Module.isExported` см. [CORE-MODULES](modules.md); для defining vs initiating loader, child-first identity и runtime CNFE/NCDFE — [CORE-CLASSLOADER](classloaders.md). Наш прежний двухмодульный RF runnable остаётся самостоятельным узким case и не засчитывается за новые JM/CL эксперименты.

**Это не завершённый курс JPMS:** не тестировали `open module`, `--add-opens`, другие module graphs, автоматические модули, custom classloaders, dynamic readability, agents/security. Практический вывод — не «откройте все пакеты в production», а «по публичному API и deep reflective access действуют разные контракты».

### 4.1 Условия подавления проверок в Java SE 21

Для caller C и declaring class D, согласно AccessibleObject.setAccessible(true), достаточно одного из условий:

- C и D в одном модуле;
- член public, D public, пакет D экспортирован как минимум модулю C;
- член protected static, D public, пакет D экспортирован модулю C и C — subclass D;
- пакет D открыт как минимум модулю C (включая открытые пакеты unnamed/open module).

В разных модулях без нужного opens нельзя этим API подавить проверки для private, package-private, protected instance members и protected constructors. Особые ограничения, например запрет сделать доступным constructor Class, остаются; разрешение подавления проверок не гарантирует write access. Обычные отражательные Java access checks предполагают readability (не требуют отдельного read edge), но это не делает модуль читаемым для обычного исходного кода. Exports разрешает обычный доступ к доступному public API при выполнении прочих условий; opens допускает deep reflection в адресованный модуль и сам по себе не разрешает обычный import. У qualified opens адресат важен. Дополнительные варианты здесь нормативны, не исполнялись; два существующих named-module дерева проверены заново без изменения конфигурации. Каноническая тема — [CORE-MODULES](modules.md), не расширяем scope на новый граф.

## 5. Метод и конструктор: динамический вызов, типы и причинившее исключение (RF-09, RF-10, RF-11, RF-12; RF-21 P1)

~~~java
import java.lang.reflect.*;
import java.util.List;

class Calculator {
    public Calculator(int start) { this.start = start; }
    private final int start;
    public int add(int x) { return start + x; }
    public void fail() { throw new IllegalArgumentException("boom"); }
    public List<String> names() { return List.of("A", "B"); }
}

class ReflectCall {
    static void run() throws ReflectiveOperationException {
        Calculator value = Calculator.class.getConstructor(int.class).newInstance(67);
        Method add = Calculator.class.getMethod("add", int.class);
        Object result = add.invoke(value, 5);  // boxing → Object(Integer)
        System.out.println(result);            // 72
        try {
            Calculator.class.getMethod("fail").invoke(value);
        } catch (InvocationTargetException ex) {
            System.out.println(ex.getCause().getClass().getSimpleName()); // IllegalArgumentException
        }
    }
}
~~~

`Method.invoke(receiver, args...)` возвращает `Object` (или `null` для void), применяет документированные dynamic invocation conversions; если тело вызываемого метода выбросило Throwable (включая Error), он **оборачивает именно этот Throwable** в checked `InvocationTargetException`, причину ищите в `getCause()`. Ошибка доступа или подбора аргументов возникает на **другом этапе** и не обязана превращаться в `InvocationTargetException`. G1 `RF12=72`, `RF16=IllegalArgumentException:boom`. Не утверждайте, что unchecked target exception пробрасывается напрямую из `Method.invoke`.

`Constructor.newInstance(args...)` действительно создаёт объект (если access checks/аргументы допустимы), и тоже может оборачивать исключения constructor. В G1 public constructor `newInstance(67)` + `add(1)` дал **RF13=68**; private constructor стал вызываем после `trySetAccessible()=true` (**RF14=true, RF15=1**). Проверка доступа, достижимость конструктора и его фактический вызов — разные операции.

### 5.1 Аргументы, dispatch и создание экземпляра

Method.invoke выполняет unboxing и widening допустимых primitive значений, не narrowing и не произвольное преобразование строки в число. Для widen(long) вызов с Integer 67 возвращает Long 67, с byte 6 — Long 6, с Double 67.0 — IllegalArgumentException. Instance dispatch остаётся динамическим; static receiver игнорируется; void → null; примитивный результат упаковывается, но массив int[] не превращается в Integer[]. Неверный receiver/число аргументов дают IllegalArgumentException, null для instance — NPE.

Target varargs фактически объявлен как массив: для count(String... a) поиск через String[].class. `m.invoke(child, (Object) new String[]{"a", "b"})` передаёт один аргумент String[]; `m.invoke(child, "a", "b")` пытается передать два аргумента и здесь отклоняется. Cast к Object нужен из-за собственной сигнатуры invoke(Object, Object...), иначе String[] может быть интерпретирован как массив аргументов самого invoke. Для int[] такого преобразования в Object[] нет. Bound подтвердил packed=2:1:void-null и отказ spread, а не автоматическую упаковку целевого varargs.

Constructor<T>.newInstance возвращает T и использует допустимые invocation conversions. Для нестатического inner class требуется enclosing instance в первом параметре: в Bound `Inner.class.getConstructor(Bound.class, int.class).newInstance(new Bound(),67)` успешен, без enclosing instance — IllegalArgumentException. Абстрактный класс не создаётся (InstantiationException), enum-конструктор запрещён (IllegalArgumentException даже после успешного trySetAccessible), тело конструктора может выбросить Throwable. Deprecated Class.newInstance ищет nullary constructor и может пропустить наружу checked exception тела без обёртки, обходя обычную compile-time проверку; используйте getDeclaredConstructor().newInstance() с осознанной обработкой причин. Это сравнение API, deprecated вызов отдельно не исполнялся.

Контрпример с исключениями:
- `getMethod("missing")` на существующем Class при выполнении → checked `NoSuchMethodException` (G1 **RF17=NoSuchMethodException**), если обработано.
- Тот же вызов в исходнике **без `catch` или `throws`** → статическая ошибка компиляции **RF_N17**, потому что checked exception необработан.
- Аналогично `Method.invoke` без обработки checked `IllegalAccessException` → **RF_N18** с `compiler.err.unreported.exception.need.to.catch.or.throw`.

В обычном CI это **не два JUnit failure tests**: G1/04 проверял отдельные compiler-negative через изолированные javac запуски, вне общего positive runner.

| Этап | Типичный результат / исключение |
|---|---|
| Поиск сигнатуры | NoSuchMethodException / NoSuchFieldException (checked) |
| Проверка разрешения операции | IllegalAccessException (checked) |
| Попытка подавления запрещённых проверок | trySetAccessible=false или setAccessible(true) → InaccessibleObjectException (unchecked); legacy policy отдельно |
| Некорректный receiver / аргументы | IllegalArgumentException; null instance при invoke → NPE |
| Неудачная инициализация до тела static метода | ExceptionInInitializerError / последующий NoClassDefFoundError (Error); не InvocationTargetException |
| Тело вызванного метода или конструктора выбросило Throwable | InvocationTargetException (checked), getCause() — исходный Throwable, включая Error |
| Попытка создать abstract class | InstantiationException (checked) |

В Bound targetError и ctorTarget оба дали InvocationTargetException:AssertionError, initFailure — напрямую ExceptionInInitializerError:IllegalStateException. Не путайте IllegalArgumentException из тела (обёрнут) и ошибку аргументов самого API. Это диагностика этапов, не обещание порядка проверок при нескольких одновременных нарушениях. Не поглощайте причину широким catch; обрабатывайте ожидаемую ошибку поиска отдельно от сбоя бизнес-операции.

## 6. Raw Class против generic Type: метаданные декларации (RF-14, RF-15)

Метод может объявить `List<String> names()`, но его runtime return-Class после erasure — просто `List.class`. Декларация generic signature часто доступна через отдельный reflection API:

~~~java
import java.lang.reflect.*;
import java.util.List;

class GenericRepository {
    public List<String> names() { return List.of("Java"); }
}

class GenericIntrospection {
    static void run() throws ReflectiveOperationException {
        Method m = GenericRepository.class.getMethod("names");
        Class<?> erased = m.getReturnType();
        Type declared = m.getGenericReturnType();
        System.out.println(erased.getSimpleName());           // List
        System.out.println(declared instanceof ParameterizedType); // true
        if (declared instanceof ParameterizedType p) {
            System.out.println(p.getActualTypeArguments()[0].getTypeName()); // java.lang.String
        }
    }
}
~~~

G1 **RF22=List, RF23=true, RF24=java.lang.String**. Это говорит о **сохранённом объявленном generic return type**, но не доказывает, что у произвольного `List` при выполнении «все элементы String» или что JVM reifies `List<String>`. [Type](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/Type.html), [ParameterizedType](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/ParameterizedType.html), [erasure](erasure.md).

Для корректных Java-деклараций формальный результат getGenericReturnType() представлен Class, ParameterizedType, TypeVariable или GenericArrayType. WildcardType не является самостоятельным возвращаемым типом метода; он может встречаться внутри type arguments параметризованного типа. Возможны ошибки metadata (см. ниже). Дальнейшие generic bounds и inference — в [generics](generics.md), [erasure](erasure.md), а не притворно «полностью разобраны reflection».

### 6.1 Матрица формального возвращаемого типа

Для следующих легальных деклараций в Generic<T> фактический Bound получил:

| Декларация | getReturnType() | Вид getGenericReturnType() |
|---|---|---|
| T one() | Object | TypeVariable (T) |
| T[] array() | Object[] | GenericArrayType (T[]) |
| List<T> list() | List | ParameterizedType |
| List<? extends Number> wild() | List | ParameterizedType |
| List<String>[] nestedArray() | List[] | GenericArrayType |
| int[] rawArray() | int[] | Class |
| void none() | void | Class (void.class) |

Для wild() реально проверено, что `((ParameterizedType) m.getGenericReturnType()).getActualTypeArguments()[0]` — WildcardType с верхней границей Number. Отдельный временный исходник с формальным результатом `? extends Number result()` отклонён javac (illegal.start.of.type). Нормативное основание — [JLS §8.4.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.5) и [§4.5.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-4.html#jls-4.5.1): wildcard допустим как type argument, не самостоятельный result. javap подтвердил Signature для T, T[], List<T>, List<? extends Number> и List<String>[]; это метаданные декларации, не восстановление конкретного T из произвольного экземпляра Generic или содержимого List. Для разрешения T в контексте наследования нужна дополнительная информация о декларациях/подстановках, не универсальная runtime reification.

По Method API при чтении generic return type возможны GenericSignatureFormatError (невалидная сигнатура), TypeNotPresentException (ссылка на отсутствующий тип) и MalformedParameterizedTypeException (тип невозможно инстанцировать как параметризованный). Эти ошибки нормативно описаны; повреждённые метаданные не создавались и не исследовались.

## 7. Нестабильный порядок членов, модификаторы и параметры (RF-17; RF-19 P1)

Методы `getDeclaredMethods` возвращаются **в неоговорённом порядке**; нельзя строить тест, сравнивающий прямой `Arrays.toString(getDeclaredMethods())` с одним фиксированным порядком. Явно сортируйте по нужному стабильному ключу:

~~~java
import java.lang.reflect.Method;
import java.util.Arrays;

class StableList {
    static void print(Class<?> type) {
        System.out.println(Arrays.stream(type.getDeclaredMethods())
                .map(Method::getName)
                .sorted()
                .toList());
    }
}
~~~

G1 **RF32=[add, fail, hidden, names]**, причём **порядок создан явной `sorted()`**, а не задан Java Reflection. При перегруженных методах одного имени сортировка только по `getName()` не различает сигнатуры; для полноценного deterministic dump нужен ключ *declaring type + name + parameter types + return type* и контроль synthetic/bridge members (RF-19 P1, исторически без отдельного эксперимента; проверка D-A20b ниже).

`getModifiers()` возвращает битовую маску; `Modifier.isPrivate(mask)` более осмысленно, чем hardcoded число (G1 RF29=true). `Method.getParameters()` даёт `Parameter` объекты, но **реальные source names** могут не сохраниться без `javac -parameters`. Нельзя обещать `"userId"` вместо `"arg0"`, не проверив flags и соответствующий class-файл. Bridge и synthetic методы связаны с компиляцией generics и могут появиться в declared arrays; отсутствие проверки не даёт права утверждать, что рефлексия всегда показывает «только написанные руками методы». [Parameter Java21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/Parameter.html).

Проверяйте `Parameter.isNamePresent()` прежде, чем использовать имя для сопоставления данных: при отсутствии метаданных getName синтезирует argN (N — индекс). Для Names.find(int userId) выполнены две отдельные строгие компиляции `javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics -d without Names.java` и с `-parameters -d with` вместо -d without. Два JVM дали false:arg0:false:false и true:userId:false:false (isNamePresent, getName, isImplicit, isSynthetic). Отдельный javap показал MethodParameters только в варианте with (userId и args). Не обещаем одинаковую форму implicit/synthetic параметров всех компиляторов. Bridge и synthetic флаги Method — не флаги Parameter; в Bound два value с разными return types подтверждены reflection и ACC_BRIDGE/ACC_SYNTHETIC в javap. При унаследованном дампе включайте declaring type в ключ name + parameter types + return type; если возможны разные loader, учитывайте идентичность типов, а не только строковые имена. Bridge/synthetic фильтровать только по задаче, не автоматически удалять все.

## 8. JDK strong encapsulation: две разные неудачи (RF-13, RF-18; RF-23 P1)

Для конкретной версии G1 на OpenJDK21 поле `String.value` существует, но попытка deep reflection из unnamed module наблюдала:

~~~java
import java.lang.reflect.Field;

class JdkPrivate {
    static void probe() throws NoSuchFieldException {
        Field field = String.class.getDeclaredField("value");
        System.out.println(field.trySetAccessible()); // false в проверенной конфигурации
        try {
            field.setAccessible(true);
        } catch (java.lang.reflect.InaccessibleObjectException ex) {
            System.out.println(ex.getClass().getSimpleName()); // InaccessibleObjectException
        }
    }
}
~~~

Фактические G1 **RF30=false / RF31=InaccessibleObjectException**. Это контрпример к убеждению, что `setAccessible(true)` гарантированно может открыть любую private реализацию JDK. Но нельзя обещать наличие внутреннего поля `String.value` у абсолютно всех Java vendors/versions — это **деталь выбранной JDK21 реализации**, а не обязательная спецификация внутренней структуры String. В отличие от того, `IllegalAccessException` в RF19 возникло при **вызове** private метода top-level-класса до открытия.

Не предлагайте «отключать encapsulation» как общую практику production: публичный API, инъекция зависимостей и явные contracts обычно лучше неустойчивого доступа к внутренностям JDK. Корректность reflection зависит от модуля вызывающего кода, целевого пакета, вида члена и действующих access rules.

Даже после подавления проверок доступа Field API не разрешает запись non-modifiable final fields: static final в любом классе, final поля hidden class и record. Для них подавление проверок даёт лишь возможность чтения при остальных допустимых условиях. В Bound static final FIXED и record Pair.n успешно прошли trySetAccessible, но setInt дал IllegalAccessException. Hidden class — нормативная граница, не эксперимент. Другие final поля также не следует менять как общий приём, семантика final/JMM имеет отдельные ограничения; см. [immutability](immutability.md).

## 9. API-соседи: AnnotatedElement, records/sealed, исключения (RF-20 P1, RF-22 P1)

`Class`, `Method`, `Field`, `Constructor` и `Parameter` предоставляют metadata, но разные контрактные методы. `getAnnotationsByType` может разворачивать повторяемый контейнер, тогда как `getDeclaredAnnotation` возвращает только directly present метку: подробно — [CORE-ANNOTATIONS §5](annotations.md). Из `Class.getDeclaredAnnotationsByType` не следует generic policy для получения методов, и наоборот. В G1 отдельная P1 матрица inherited repeatable/canonical container не запускалась. Теперь принятая [CORE-ANNOTATIONS §5.1](annotations.md) содержит матрицу Base/Child/Single/Empty: для Tag одиночный запрос null/null/c/null, declared ByType [a,b]/[]/[c]/[], associated ByType [a,b]/[a,b]/[c]/[a,b], длина отдельно найденного Tags 2/2/2/0. Источники: [опыт 02 A20a](https://github.com/Melchiorius/backend-interview-labs/issues/381#issuecomment-7242277230), [независимый опыт 03 A20a](https://github.com/Melchiorius/backend-interview-labs/pull/382#issuecomment-7242491132), [решение final00](https://github.com/Melchiorius/backend-interview-labs/issues/381#issuecomment-7251837759). Собственный Bound D-A20b подтвердил ту же матрицу (InheritedChild вместо Child), случаи интерфейса и overriding Method не перепроверялись в Bound (границы разобраны в принятой A20a). Нового finding N09 нет. RF-22 относится к D-A20b; механизм presence объяснён в принятой статье.

Java21 также содержит `Class.isRecord()`, `getRecordComponents()`, `isSealed()`, `getPermittedSubclasses()`. Они полезны для introspection, но запись «существуют в API» **не равна** исполнению всех record/sealed cases. Их собственные ограничения разбираются в [records](records.md) и [sealed](sealed.md). `MethodHandles`, `VarHandles`, dynamic proxies, bytecode tools — другие API с иными permissions/performance models, не закрываются этим введением.

getRecordComponents возвращает компоненты в порядке объявления, null для nonrecord, пустой массив для record без компонентов. Bound: record Pair(int n,String name) → n,name, EmptyRecord() → пусто, Child → null. getPermittedSubclasses возвращает null для nonsealed, иначе массив непосредственно разрешённых классов/интерфейсов в неоговорённом порядке; попытка получения Class для каждого разрешённого типа может пропустить недоступное для загрузки определение (API допускает silently ignored). В Bound для sealed interface Shape permits Dot, Line сравнивалось множество, не порядок, nonsealed Child → null. Не проверялась отсутствующая/повреждённая classfile metadata.

## 10. G1 positive trace: четыре отдельных JVM, 63 наблюдения

Принятый [G1 §6](../../docs/plans/CORE-ANNOTATIONS-REFLECTION.md) содержит два полных исходника и два отдельных JPMS source trees. **Независимая роль 04 действительно собрала и выполнила** их на Debian OpenJDK21.0.12.1 с `javac --release 21 -Xlint:all` без предупреждений, затем сверила stdout:

| Программа | JVM запусков | Подписанный stdout | Основные наблюдения |
|---|---:|---:|---|
| AnnotationsProbe | 1 | **23** | RUNTIME, @Inherited, repeatable, TYPE_USE |
| ReflectionProbe | 1 | **34** | declared/inherited, caller access, invoke, generics, ordered members |
| JPMS exports-only | 1 | **3** | JM01=67, JM02=false, JM03=IllegalAccessException |
| JPMS exports+opens | 1 | **3** | JM01=67, JM02=true, JM03=67 |
| **Итого** | **4** | **63** | **Не 63 JUnit-теста** |

**Важно:** у ReflectionProbe есть не только RF01–RF32, но и RF17b, RF17c, RF18 (порядок статической инициализации). Всего по эталону именно **34 stdout строки**. Результат RF32 сортировался явно; top-level ReflectTarget не был nestmate.

**19 compiler-negative** из G1 проверены отдельно через независимые source и компиляции с `-XDrawDiagnostics`, а не как штатный GitHub Actions JUnit negative runner. Ненадёжный тест «private всегда недоступен» был опровергнут реально исполненной промежуточной RF_NEST версией. Исторический G1 workflow **не запускал** эти исходники из Markdown в CI. Теперь роль 03 опубликовала [ReflectionProbe.java](../../examples/core/annotations-reflection/src/ReflectionProbe.java) и [stdout-эталон 34 строки](../../examples/core/annotations-reflection/reflection.expected.stdout) в [общем G2 runner](../../examples/core/annotations-reflection/README.md), который был сначала интегрирован в авторскую ветку, а затем опубликован в main через PR #172. Отдельные 19 compiler-negative не добавлены в positive runner.

### 10.1 Самопроверка: сначала предскажите результат

1. Есть только widen(long). Что произойдёт при getMethod("widen", Integer.class), а затем при корректном поиске и invoke(obj,67)?
2. Parent.value возвращает Number, Child.value переопределяет его и возвращает Integer 67; Parent.field=6, Child.field=7. Что даст Method из Parent на Child и Field из Parent на Child?
3. private Field найден, canAccess=false. Достаточно ли это для вывода, что trySetAccessible обязательно false? Почему IllegalArgumentException из тела метода не диагностируется как неверный receiver?
4. Что вернёт getGenericReturnType для List<? extends Number>, где искать wildcard и можно ли из этого вывести тип всех элементов произвольного списка?

> [!note]- Ответы
> 1. Поиск Integer.class не найдёт сигнатуру (NoSuchMethodException); long.class найдёт, invoke с boxed Integer выполнит unboxing+widening, результат Long 67.
> 2. Динамический dispatch метода даёт 67; найденный Field принадлежит Parent и даёт 6.
> 3. Нет, suppression зависит от caller, модуля и пакета; в same module может сработать. Исключение из тела обёрнуто в InvocationTargetException, причина отличается от IllegalArgumentException самого invoke.
> 4. ParameterizedType, wildcard внутри getActualTypeArguments; это метаданные объявления, не проверка содержимого объекта.

Практический пример применения: инструмент диагностики плагинов может собрать публичные методы и их сигнатуры в стабильном порядке, валидировать ожидаемую сигнатуру до вызова и отдельно показать причину ошибки. Для обычной бизнес-операции лучше общий интерфейс Plugin с типизированным execute и явная регистрация/DI; это переносит многие ошибки из runtime в компиляцию и не требует deep reflection. Не подменяйте это утверждением о performance.

## 11. Адресная матрица 28/28

| ID | P | Раздел и evidence / граничный случай |
|---|---|---|
| RF-01 | P0 | §1: Foo.class vs obj.getClass, RF01 |
| RF-02 | P0 | §1: Class.forName(name,false,loader) vs initialization, RF17b/RF18/RF17c |
| RF-03 | P0 | §2: getMethods/getDeclaredMethods, RF02–04 |
| RF-04 | P0 | §2: getFields/getDeclaredFields, RF05–07 |
| RF-05 | P0 | §2: getConstructors/getDeclaredConstructors, RF08/13–15 |
| RF-06 | P0 | §2–3: finding private Method ≠ right to invoke, RF04/RF19 |
| RF-07 | P0 | §3: canAccess/trySetAccessible + RF_NEST counterexample, RF09/10/20 |
| RF-08 | P0 | §4: named JPMS exports vs opens, two real module-path runs JM01–03 |
| RF-09 | P0 | §5: Method.invoke conversions/receiver/result, RF12 |
| RF-10 | P0 | §5: Constructor.newInstance and access, RF13–15 |
| RF-11 | P0 | §5: InvocationTargetException.getCause, RF16 |
| RF-12 | P0 | §5: NoSuchMethodException runtime vs unhandled checked compiler negative |
| RF-13 | P0 | §3/8: IllegalAccessException vs InaccessibleObjectException |
| RF-14 | P0 | §6: getReturnType vs getGenericReturnType, RF22/23 |
| RF-15 | P0 | §6: Type/ParameterizedType is declaration metadata, RF24; legal return Type matrix, nested wildcard и actual Bound |
| RF-16 | P0 | §1: primitive/array Class and component type, RF25–28 |
| RF-17 | P0 | §7: method order unspecified; explicit sorted RF32 |
| RF-18 | P0 | §8: JDK21 strong encapsulation String.value, RF30/31 |
| RF-19 | P1 | §7: Parameter/-parameters and synthetic/bridge — исторически not independently run; D-A20b Bound и Names в двух режимах |
| RF-20 | P1 | §9: record/sealed reflection API, own courses elsewhere; Bound: порядок/null/empty и множество permits |
| RF-21 | P1 | §5: varargs/invoke conversions & receiver edge — исторически beyond example NOT RUN; D-A20b bounded Bound: conversions/packing/receiver/cause |
| RF-22 | P1 | §9: declaredAnnotationsByType vs annotationsByType исторически complex inheritance NOT RUN; accepted A20a §5.1 + Bound D-A20b |
| RF-23 | P1 | §3–4/8: setAccessible vs trySetAccessible, specific cases observed, no full graph; D-A20b per-object flag/receiver/final; дополнительные module conditions нормативны |
| RF-24 | P2 | §1/4: classloader identities, service loaders, JPMS full graph NOT RUN |
| RF-25 | P2 | §8: JIT/JMH/GC reflection performance internals NOT RUN |
| RF-26 | P2 | §8: agents/instrumentation/security historical access NOT RUN |
| RF-27 | P2 | §9: proxies/MethodHandles/VarHandles/framework integration NOT RUN |
| RF-28 | P2 | §9: concurrency/JMM/serialization independent topics NOT RUN |

## 12. Источники и пределы проверки

**Нормативные A (Java SE 21):** [Class](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Class.html), [AccessibleObject](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/AccessibleObject.html), [Field](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/Field.html), [Method](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/Method.html), [Constructor](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/Constructor.html), [Parameter](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/Parameter.html), [Type/ParameterizedType](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/Type.html), [InvocationTargetException](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/InvocationTargetException.html), [JLS §12.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-12.html#jls-12.4), [§6.6](https://docs.oracle.com/javase/specs/jls/se21/html/jls-6.html#jls-6.6), [§7.7](https://docs.oracle.com/javase/specs/jls/se21/html/jls-7.html#jls-7.7). **Интервью C:** [Q-HRUDAY](https://github.com/Hruday-Boppa/Core-Java-Interview-Questions-List/blob/main/README.md), [Q-TEAMLEAD](https://github.com/teamlead/java-interview-questions/blob/main/README.md), [Q-CHERNYSHOV-RU](https://github.com/Shell26/Java-Developer/blob/master/core.md) — подтверждают постановку вопросов, **не** технические нормы или frequency.

**Опубликованный G2 runnable:** [10 Java21-исходников (2 обычных и 8 JPMS) с четырьмя stdout-эталонами](../../examples/core/annotations-reflection/README.md), [verify.sh](../../examples/core/annotations-reflection/verify.sh), два настоящих module descriptors: [exports-only](../../examples/core/annotations-reflection/jpms/exportonly/src/m.target/module-info.java) и [exports+opens](../../examples/core/annotations-reflection/jpms/opens/src/m.target/module-info.java). [Технический GitHub CI #45020360437](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45020360437) завершился **SUCCESS на техническом HEAD** `5c1bb8cbf2fc46d7c9229df9989ce73ca1f4a048`. **[Итоговый авторский CI #45021178223](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45021178223) завершился SUCCESS** на другом, точно указанном HEAD `b46335704bfce17b198f64aec68a9ff701bae3ef`: штатный Gradle/JUnit плюс **3 компиляции** `javac --release 21 -Xlint:all`, **4 отдельных JVM** (2 classpath + 2 `--module-path`), **4 точных сравнения `diff -u`**. Исторически после редакторского коммита требовался его собственный CI; [PR #172](https://github.com/Melchiorius/backend-interview-labs/pull/172) позднее получил [G3 PASS](https://github.com/Melchiorius/backend-interview-labs/pull/172#pullrequestreview-6012288137), [G4 PASS](https://github.com/Melchiorius/backend-interview-labs/pull/172#pullrequestreview-6012334563) на HEAD 7cd3fd90a22eb5c78becf7ba65aad6383e98f5a1 и [G5](https://github.com/Melchiorius/backend-interview-labs/pull/172#issuecomment-7079391566), squash aa183b3b1bdba3c5eed8163e4b10aee82a043092 в main. На BASE D-A20b 95cf2f19a69c3b31c8fc9d0b9a9a1fade2f5b7c4 [push CI #46231633177](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46231633177) completed/success 34/34, фактический checkout этого SHA и команда runner с маркером подтверждены. Исторические PASS не переносятся на новый HEAD; CI runner показывает маркер, не полный stdout четырёх JVM. **NOT RUN в positive CI:** 19 compiler-negative, отдельная компиляция каждого inline Java snippet, dynamic proxy/ClassLoader/Agent/JSR269, другие JPMS graphs, `--add-opens`, `javadoc`/`javap -v`, другие JDK/vendors/OS, Spring/AOP/JPA/ORM, JIT/GC/JMH, IDE/Obsidian GUI/anchors/HTTP и P2. Статусы [CURRICULUM](../../docs/CURRICULUM.md) и [COVERAGE](../../docs/COVERAGE.md) обновляются в G6 после G5.

**Фактическая проверка D-A20b (02).** В отдельном временном каталоге, не в репозитории, OpenJDK 21.0.12.1: Bound.java скомпилирован `javac --release 21 -encoding UTF-8 -g -Xlint:all -Werror -XDrawDiagnostics`, запущен одной JVM, отдельный javap -v -p для Child/Generic; все exit 0, compiler stdout/stderr, JVM stderr и javap stderr пусты. 48 строк stdout / 1867 байт — наблюдения с проверками утверждений, не 48 тестов. Отдельный Names.java с двумя режимами компиляции и JVM (1+1 строки), два javap; два изолированных compiler-negative (wildcard result и unhandled lookup) exit 1, stdout пуст, диагностические ключи прочитаны из stderr. Исторические 19 G1, эти два negatives и 24 маркера штатного CI не суммируются. Полные временные исходники, команды, результаты, хеши — [фактическое приложение 02](https://github.com/Melchiorius/backend-interview-labs/issues/384#issuecomment-7251943374).

Роль 02 проверила неизменённый общий runner на 15 восстановленных входах с точными Git blob SHA и режимами (не полный клон), один запуск exit 0, внешний stderr пуст, stdout только маркер 1 строка/110 байт. Отдельно повторены три команды javac --release 21 -Xlint:all и четыре JVM с теми же входами/параметрами, включая два named-module процесса: все exit 0, отдельно захваченные compiler stdout/stderr и JVM stderr пусты, четыре diff -u успешны, AN23/233, RF34/467, exportonly3/47, opens3/26 (строки/байты); инвентарь входов неизменен. Это отдельно захваченные реальные stdout, не внутренний вывод runner. Runner проверяет exit, compiler/JVM stderr, четыре diff -u, не отдельные внутренние hash/count/encoding/Werror/compiler stdout проверки. Один набор 63 наблюдения, не тесты.

**Независимая практическая проверка D-A20b (03).** На Debian OpenJDK 21.0.12.1 роль 03 отдельно проверила адаптированный временный Boundary.java (42 строки LF / 9593 байта): `javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics`, JVM и отдельный javap завершились с кодом 0; stdout/stderr компилятора, stderr JVM и javap пусты. stdout JVM — 44 строки / 1491 байт: 25 меток проверенных точных классов исключений и 19 других наблюдений, не 44 теста. Для исключений проверялся точный класс; для target method и constructor проверено тождество причины исходному объекту Error FAIL, а при null в аргументе ожидаемой причины помощник не проверял её. В javap (330 строк / 10610 байт) исследованы выбранные Signature и флаги ACC_BRIDGE/ACC_SYNTHETIC. Полные исходники, команды и результаты — [отчёт независимой проверки 03](https://github.com/Melchiorius/backend-interview-labs/pull/385#issuecomment-7252177553).

Boundary подтвердил контрасты Class/void/primitive/array, поиск и инициализацию, exact lookup и bridge, скрытие полей и dispatch, отдельные флаги доступа, отказы записи static final и record, упаковку varargs, ограничения конструкторов, порядок record components и множество permits без утверждения о порядке последнего. Метка invokeNarrow в Boundary означает несовместимость Integer[] с int[], а не скалярное сужение. Отдельный Extra.java с теми же строгими флагами компиляции и запуском JVM дал exit 0 для обеих команд, compiler stdout/stderr и JVM stderr пусты; stdout — одна строка / 48 байт, объединяющая наблюдения, включая три проверки точных классов исключений. Здесь отдельно проверены скалярное сужение long → int (IllegalArgumentException), недопустимый ненулевой receiver constructor.canAccess, тождество причины ExceptionInInitializerError исходному объекту, доступ к собственному private без подавления проверок и игнорирование receiver статического метода. Новых проверок nestmates и legacy security policy не было.

Для RF-15 роль 03 проверила восемь легальных формальных результатов: T, T[], List<T>, List<? extends Number>, Map<String,List<? super Integer>>, List<String>[], int[], void. Утверждения проверяли erased Class и категории Type; среди формальных результатов нет WildcardType. Для верхнего wildcard проверены upper Number и пустой lower, для вложенного нижнего — lower Integer и upper Object. Выбранные Signature подтверждены фактическим javap; отдельная компиляция с wildcard как самостоятельным result отклонена. Повреждённые метаданные и вывод конкретного T из произвольного экземпляра не исследовались. Для RF-22 независимая матрица использует целые 67/68/69 и четыре столбца в порядке single Tag, declared ByType, associated ByType, длина Tags: Base — null/[67,68]/[67,68]/2; Sub — null/[]/[67,68]/2; Single — 69/[69]/[69]/2; Empty — null/[]/[67,68]/0. Это не отдельная проверка пятого столбца isAnnotationPresent и не повтор опытов interface/override; пятистолбцовая матрица A20a и опыт Bound роли 02 остаются отдельными свидетельствами. N09 — принятая предпосылка, не новый finding; RF-22 учитывается только в A20b.

Роль 03 также отдельно скомпилировала Names.java с `--release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics` без и с `-parameters`, выполнила по одному JVM и javap для каждого варианта. Все шесть команд exit 0, compiler stdout/stderr, JVM и javap stderr пусты; stdout JVM по одной строке: без флага false:arg0:false:false, с флагом true:userId:false:false. MethodParameters с userId и args наблюдался только с флагом. Это не общая гарантия формы synthetic parameters. Два отдельных отрицательных исходника (wildcard result и unhandled lookup) скомпилированы по одному разу без Werror, оба exit 1, stdout пуст, JVM не запускалась. Фактические ключи compiler.err.illegal.start.of.type и compiler.err.unreported.exception.need.to.catch.or.throw сверены вручную. Исторические 19 G1, два случая 02, два случая 03 и 24 маркера штатного CI — разные наборы, не сумма.

Роль 03 выполнила три запуска неизменённого runner без инструментирования на 15 восстановленных точных входах (не клон): исходное унаследованное окружение, LC_ALL=C/TZ=Pacific/Honolulu и LC_ALL=C.utf8/TZ=Asia/Tokyo. Все exit 0, внешний stderr пуст, stdout только маркер (1 строка / 110 байт). Отдельные девять компиляций и двенадцать JVM с теми же входами и флагами дали exit 0, compiler stdout/stderr и JVM stderr пусты. В каждом режиме четыре полных stdout побайтово совпали с эталонами при сравнении Python equality (не отдельный вызов diff, в отличие от опыта 02; внутри runner действительно четыре diff -u): AN23/233, RF34/467, exportonly3/47, opens3/26 (строки/байты). Инвентарь входов неизменен, два настоящих named-module процесса в каждом режиме, 63 наблюдения на набор, не тесты. Это отдельные захваченные трассы, не внутренний stdout runner или сырой вывод CI. Runner проверяет exit, compiler/JVM stderr и четыре diff -u, печатает только маркер, не выполняет отдельных внутренних проверок Werror/encoding/hash/count/compiler stdout. Нативные locale C, C.utf8, POSIX; указанные переменные окружения заданы, но эффективные locale/charset/TZ JVM в опыте 03 не измерялись, измерения A20a сюда не переносятся. Это не полная матрица окружений и не новый модульный граф.

**NOT RUN в D-A20b:** полный локальный clone/Gradle/JUnit, все inline snippets и исторические negatives, повреждённые generic signatures, hidden-class final write, legacy SecurityManager policy, альтернативные module graphs/loader/JDK/OS, полная матрица locale/TZ и измерение эффективных настроек JVM в отдельных запусках 03, agents/JSR269/framework/proxy/JIT/GC/JMH, GUI/HTTP/anchors. Не заявляем полную матрицу reflection или новую проверку A21, новых runnable/fixture нет.
