# CORE-ASSERT — внутренние инварианты, JVM-флаги и обязательная валидация в Java 21

**Граница материала:** Java SE 21, без preview. Основание — [принятый исследовательский план G1](../../docs/plans/CORE-ASSERT-OPTIONAL.md), [поручение G2 #162](https://github.com/Melchiorius/backend-interview-labs/issues/162). Карта ниже: **AS-01–AS-11 (11 P0), AS-12–AS-17 (6 P1), AS-18–AS-20 (3 P2)**. Это самостоятельная статья о механизме `assert`; [CORE-OPTIONAL](optional.md) описывает допустимое отсутствие результата. Уже опубликованные [исключения](exceptions.md), [инициализация](initialization.md), [операторы](operators.md) и [передача аргументов](parameters.md) раскрывают соседние механизмы, но не заменяют отдельный контракт assertions.

Представьте метод, который завершил внутреннее вычисление и ожидает, что индекс всегда неотрицателен. Разработчик может написать `assert index >= 0;`, чтобы искать нарушения **предположения о собственном коде** во время диагностики. Но если этот же метод принимает недоверенное значение извне, такая проверка **не защищает контракт метода**: в обычном режиме JVM assertions по умолчанию отключены, поэтому соответствующее выражение не выполняется. Это различие — исходная точка ответа на собеседовании.

## 1. Что делает `assert`, и почему это не JUnit (AS-01, AS-02, AS-05, AS-10)

У языка есть две формы **оператора** (не метода):

~~~java
assert condition;
assert condition : detail;
~~~

По [JLS Java SE 21 §14.10](https://docs.oracle.com/javase/specs/jls/se21/html/jls-14.html#jls-14.10) `condition` (Expression1) должна иметь тип `boolean` или `Boolean`; сообщение (Expression2) может иметь любой **не-`void`** тип. Деталь может быть числом, строкой или объектом; преобразование в текст сообщения выполняет соответствующий конструктор `AssertionError`. Запись `assert 67;` — ошибка компиляции **A-N01**, а `assert false : System.out.println("oops");` — ошибка компиляции **A-N02**, поскольку `println` возвращает `void`.

Вся семантика зависит от того, **включены ли assertions для данного класса**:

| Режим и значение условия | Expression1 | Expression2 | Результат |
|---|---|---|---|
| Disabled | Не вычисляется | Не вычисляется | Оператор ничего не делает |
| Enabled, условие `true` | Вычисляется один раз | Не вычисляется | Управление идёт дальше |
| Enabled, условие `false` | Вычисляется один раз | Вычисляется, если указано | Выбрасывается `AssertionError` |

Исключение: если вычисление `condition` или `detail` само резко завершается (например, бросает исключение), соответствующее исключение распространяется **вместо нормального завершения оператора**; нельзя утверждать, что *всякое* `assert false : expression` обязательно породит `AssertionError` при бросающем `expression`. `AssertionError` — потомок `Error`, а не `Exception`. [AssertionError API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/AssertionError.html), [иерархия исключений](exceptions.md).

Обычный вызов метода проверки, например assertEquals(expected, actual) в тестовом фреймворке, не является оператором языка: если поток управления дошёл до вызова, JVM-флаг assertions сам по себе не пропускает его. Реализация вызываемого метода имеет собственный контракт, а тестовый runner может дополнительно включать -ea. В отдельной пробе Bound обычный метод ordinary(false), который явно бросает AssertionError, исполнялся в обоих режимах. Это иллюстрация вызова метода, не запуск JUnit и не проверка всех фреймворков.

~~~java
class Invariant {
    static int count;
    static boolean check() {
        count++;
        return false;
    }
    static String explain() { return "condition violated"; }

    static void run() {
        try {
            assert check() : explain();
            System.out.println("continued");
        } catch (AssertionError error) {
            System.out.println(error.getMessage());
        }
        System.out.println("checks=" + count);
    }
}
~~~

При запуске JVM **без** `-ea` вызов `check()` вообще не происходит: будет `continued` и `checks=0`. При **включённых** assertions `check()` вызовется, вернёт `false`, вычислится `explain()`, возникнет `AssertionError`, и после указанного локального `catch` будут `condition violated` и `checks=1`. `catch` нужен лишь для **учебного измерения**; ловить все `Error` и пытаться продолжать работу приложения — не рекомендуемый контракт обработки ошибок.

## 2. Правила включения: не свойство исходного кода (AS-03, AS-04; AS-14 P1)

Для обычной пользовательской программы в новом JVM-процессе assertions по умолчанию **disabled**. Их можно включить или выключить при **запуске** через опции launcher [Java 21 `java`](https://docs.oracle.com/en/java/javase/21/docs/specs/man/java.html):

~~~bash
java AssertProbe
java -ea AssertProbe
java -da AssertProbe
java -ea:AssertProbe AssertProbe
java -da -ea:AssertProbe AssertProbe
java -ea -da:AssertProbe AssertProbe
java -esa AssertProbe
java -ea -dsa AssertProbe
~~~

`-ea` (то же `-enableassertions`) — включение для пользовательских классов; `-da` (`-disableassertions`) — выключение. Суффикс `:имя.Класса` ограничивает настройку классом, суффикс пакета с `...` — пакетом и его подпакетами, при этом есть отдельная форма для безымянного пакета. **Порядок применения нескольких установок имеет значение в пределах одинаковой специфичности.** Проверяя последовательность, запускайте **новую JVM для каждого набора флагов**, а не меняйте аргументы в одном процессе.

`-esa` / `-dsa` управляют assertions **системных классов**, а не просто являются синонимами `-ea` / `-da`. В принятом G1 запуск `java -esa AssertProbe` сохранил обычный пользовательский вывод **A0**; это не эксперимент с исполнением assertions *внутри* системных классов. Сочетание `java -ea -dsa AssertProbe` сохранило пользовательский вывод **A1**. Тонкое class/package matching проверено ниже отдельной пробой D-A19a; взаимодействие со своими загрузчиками классов и JPMS не исследовано.

### 2.1 Какая настройка побеждает

После завершения инициализации класса/интерфейса статус оператора определяется лексически содержащим его top-level типом, в том числе для вложенных типов. JLS §14.10 требует определить этот статус не позднее самого раннего события инициализации top-level типа или любого вложенного в него класса/интерфейса; после определения статус неизменен. Это не правило о моменте загрузки. [Class.desiredAssertionStatus()](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Class.html#desiredAssertionStatus()) возвращает желаемую настройку при гипотетической инициализации в момент вызова, а не гарантированное фактическое состояние уже определённого оператора. AS15 показывает именно desired status, а не опыт с поздней сменой policy.

Для launcher явно заданный класс имеет приоритет над package defaults, среди пакетов выбирается наиболее специфичный; при повторе одной и той же настройки важна последовательность. -ea:p... распространяется на p и подпакеты, -ea:... — на безымянный пакет (форма launcher для unnamed package). Bare -ea/-da не затрагивают системные классы, тогда как формы с именем класса/пакета могут применяться и к ним. -esa/-dsa задают системную настройку. Сравните результаты новых JVM в отдельной пробе: ScopeMain в unnamed package, p.Scope, p.Scope.Nested, p.sub.Child; каждый метод устанавливает локальную переменную через assert и возвращает её.

| Флаги (новая JVM) | ScopeMain | Scope | Nested | Child |
|---|---|---|---|---|
| Без флагов | false | false | false | false |
| -ea | true | true | true | true |
| -esa | false | false | false | false |
| -ea -dsa | true | true | true | true |
| -ea:... | true | false | false | false |
| -ea:p... | false | true | true | true |
| -ea:p... -da:p.Scope | false | false | false | true |
| -da:p.Scope -ea:p... | false | false | false | true |
| -ea:p.Scope$Nested | false | false | false | false |
| -ea:p.Scope -da:p.Scope$Nested | false | true | true | false |
| -ea:p... -da:p.sub... | false | true | true | false |
| -ea:p.Scope -da:p.Scope | false | false | false | false |
| -da:p.Scope -ea:p.Scope | false | true | true | false |

Это фактические 13 отдельных JVM Java21 (одна строка на процесс); при вводе команды в shell имя с $ нужно заключить в одинарные кавычки. Здесь разные последовательности class/package settings не отменяют специфичность, а повтор одной class setting меняет результат. Nested следует лексическому Scope, а не самостоятельной настройке бинарного имени Scope$Nested. Не делаем выводов о фактическом выполнении системных asserts или изменении политики пользовательских ClassLoader во время работы.

**Доказательство требует два разных процесса.** Полный [опубликованный AssertProbe.java](../../examples/core/assert-optional/src/AssertProbe.java) воспроизводит [G1 §6.1](../../docs/plans/CORE-ASSERT-OPTIONAL.md) в двух отдельных JVM: [A0 без `-ea`](../../examples/core/assert-optional/AssertProbe.default.expected.stdout) и [A1 с `-ea`](../../examples/core/assert-optional/AssertProbe.ea.expected.stdout), по **15 подписанных строк** в каждом. [Общий README](../../examples/core/assert-optional/README.md) и [скрипт проверки](../../examples/core/assert-optional/verify.sh) связывают оба режима и отдельный OptionalProbe. Два режима JVM — не два метода JUnit, а независимые процессы.

## 3. Последовательность вычислений и опасный побочный эффект (AS-02, AS-06, AS-15 P1, AS-16 P1)

Рассмотрим выражение `assert ++counter == 1;`. В режиме disabled `counter` не изменится; в enabled — увеличится. В G1 это ровно `AS05=0` в A0 и `AS05=1` в A1. Такая программа меняет прикладное состояние в зависимости от диагностической настройки, поэтому **изменение необходимого состояния внутри `assert` — антипример**, даже если во время разработки тесты проходят.

Вторая тонкость — сообщение. Оно вычисляется **только при enabled + ложном условии**:

~~~java
class SideEffects {
    static int conditionCalls, messageCalls;
    static boolean predicate(boolean ok) {
        conditionCalls++;
        return ok;
    }
    static String description() {
        messageCalls++;
        return "detail";
    }
    static void exercise() {
        assert predicate(true) : description();
        assert predicate(false) : description();
    }
}
~~~

Если assertions выключены, счётчики остаются `0:0`. Если включены, первое условие инкрементирует `conditionCalls`, но `description()` не вызывается. Второе условие инкрементирует `conditionCalls` ещё раз, затем вызывается `description()` и возникает `AssertionError`. **Без перехвата выполнение `exercise()` прервётся**, итог счётчиков перед прерыванием — `2:1`. Именно этот порядок иллюстрируют G1 `AS02/AS04`.

С `Boolean` условием возможно **распаковывание null**: `Boolean flag = null; assert flag;` при включённой проверке приводит к `NullPointerException` во время Expression1, а при выключенной — даже распаковка не исполняется (AS-13 P1, [JLS §5.1.8](https://docs.oracle.com/javase/specs/jls/se21/html/jls-5.html#jls-5.1.8)). В G1 **не было отдельного null-Boolean эксперимента**. Автор 02 дополнительно выполнил временную Java21-пробу `assert flag;` с `Boolean flag=null`: при обычном запуске результат `ok`, при `-ea` — перехваченный runtime `NPE`. Эта проверка **не является частью 15+15 G1 stdout**, технического runner или проектного CI.

Побочные эффекты разрешены синтаксисом в обоих выражениях, но обязательное обновление состояния следует выполнить отдельно: например, сначала counter++, затем assert counter > 0. Иначе логика зависит от режима. Более того, нельзя рассчитывать на definite assignment локальной переменной через assert: изолированный исходник int x; assert (x=67)==67; return x; не компилируется (compiler.err.var.might.not.have.been.initialized), поскольку существует путь без присваивания. См. [JLS §16](https://docs.oracle.com/javase/specs/jls/se21/html/jls-16.html) и [операторы](operators.md). В новом Bound два режима дали counts=0:0 и counts=2:1; null Boolean и бросающие condition/detail/toString пропущены при -da, при -ea получены соответственно NPE и три IllegalStateException. Тождество исходного исключения при abrupt completion проверено, detail после бросившего condition не вызывался.

## 4. Обязательная проверка входных данных — не `assert` (AS-07, AS-08, AS-09, AS-11, AS-16)

Нарушение внутреннего инварианта и неправильный **аргумент публичной операции** — разные ситуации. Для обязательной проверки используйте обычный контроль потока и API, которые работают независимо от флагов JVM:

~~~java
import java.util.Objects;

class Request {
    private boolean ready;

    static String username(String name) {
        return Objects.requireNonNull(name, "name");
    }
    static int age(int age) {
        if (age < 0) {
            throw new IllegalArgumentException("negative-age");
        }
        return age;
    }
    String execute() {
        if (!ready) {
            throw new IllegalStateException("not-ready");
        }
        return "ready";
    }
}
~~~

`NullPointerException` при `null` — контракт конкретной проверки `requireNonNull`; `IllegalArgumentException` осмыслен для **недопустимого параметра**, `IllegalStateException` — для операции, запрещённой **текущим состоянием**. Язык не угадывает бизнес-контракт автоматически: в каждом API нужно явно решить, какое отсутствие или нарушение запрещено. В G1 `AS09=NPE:value`, `AS10=IAE:negative-age`, `AS11=ISE:not-ready` **одинаковы при `java` и `java -ea`**.

С точки зрения безопасности проверять авторизацию выражением `assert userHasPermission();` **недопустимо**: отключение assertions просто пропускает проверку. Это опасность пропущенной валидации, **не** отдельное тестирование security системы и не рекомендация запускать эксплуатационный опыт.

## 5. Почему `Objects.requireNonNull` с сообщением бывает eager или lazy (AS-08; AS-17 P1)

У `Objects.requireNonNull` есть три важные перегрузки Java 21:

~~~java
Objects.requireNonNull(value);
Objects.requireNonNull(value, "value must be present");
Objects.requireNonNull(value, () -> computeMessage());
~~~

Если передан обычный аргумент типа `String`, **выражение для него вычисляется до вызова метода**. Поэтому `Objects.requireNonNull(good, expensiveMessage())` вызовет `expensiveMessage()` даже при ненулевом `good`. Если передан `Supplier<String>`, передаётся сам объект-поставщик, но его `get()` вызывается только при `value == null`. Создание лямбды/ссылки как аргумента **не то же самое**, что вызов поставщика.

В G1 при ненулевом объекте `AS06=1` после String-message, `AS07=1` после Supplier-message, а при `null` `AS08=NPE:required-message:2`. Это воспроизводимая трасса счётчика вызовов, **не** доказательство производительности. Кроме того, `requireNonNullElse` и `requireNonNullElseGet` возвращают допустимый ненулевой fallback, но их null-политика отличается от `Optional.orElse`: `requireNonNullElse(null,null)` не может вернуть `null`, а `Optional.<String>empty().orElse(null)` может ([Objects API Java 21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Objects.html)). Нюансы null-supplier и null-default рассматриваются как P1, а не автоматически пройденный набор runtime-тестов.

### 5.1 Вычисление аргумента и вызов callback — разные этапы

Все три requireNonNull при ненулевом value возвращают ту же ссылку, не создают копию. Даже если get() не нужен, выражение supplierFactory() в requireNonNull(value, supplierFactory()) вызывается до входа в метод. Аналогично вычисляется receiver bound method reference; его вычисление может само завершиться исключением. В Bound с ненулевым объектом factory/get=1:0, после null и второго вызова factory/get=2:1. Это не измерение производительности.

Вызов Objects.requireNonNull("x", null) неоднозначен при компиляции: String и Supplier<String> не являются подтипами друг друга. Явные (String)null и (Supplier<String>)null выбирают разные перегрузки; обе с ненулевым объектом вернули ту же ссылку в Bound. При null value и null message-Supplier или Supplier, вернувшем null, в проверенной OpenJDK21 получена NPE с getMessage()==null в обоих случаях. Это наблюдение конкретной реализации, а не обещание переносимого текста сообщения. Если get() бросает исключение, оно может уйти наружу вместо создаваемой NPE: в Bound проверено тождество IllegalStateException. Не считайте любой Supplier автоматически безопасным или бесплатным.

### 5.2 Ненулевой fallback: Objects против Optional

| Аргументы | requireNonNullElse | requireNonNullElseGet |
|---|---|---|
| obj != null, ненулевой запасной аргумент | Возвращает obj, выражение fallback уже вычислено | Возвращает obj, get не вызывается |
| obj != null, null fallback / null supplier | Возвращает obj | Возвращает obj |
| obj != null, supplier вернул бы null | Не относится к методу | Возвращает obj, get не вызывается |
| obj == null, ненулевой fallback / результат get | Возвращает fallback | Возвращает результат get |
| obj == null, null fallback / null supplier | NPE | NPE |
| obj == null, get вернул null | Не относится к методу | NPE |

В Bound ненулевой obj вернулся по identity во всех present случаях; при eager fallback и создании Supplier счётчик factory стал 4, get остался 1 (после предыдущих опытов). При отсутствующем obj проверены оба ненулевых результата и три отказа. Выражение supplier тоже eager, только get отложен. У Optional.empty().orElse(null) и Optional.empty().orElseGet(() -> null) допустим null как внешнее возвращаемое значение; это не null внутри Optional. Нормативный контракт Objects требует ненулевой успешный результат. См. [CORE-OPTIONAL](optional.md) для существующего разбора nullable fallback; здесь владелец AS-17, а не будущие дополнительные требования Optional.

## 6. Сообщение `AssertionError` и исключения при вычислении (AS-05; AS-15 P1)

`assert false;` при enabled создаёт `AssertionError` без detail; при локальном `catch (AssertionError ex)` вызов `ex.getMessage()` возвращает `null` — этот случай подтверждён G1 строкой `AS12=AssertionError:true`. `assert false : "expected-67";` даёт сообщение `expected-67` (G1 `AS03=AssertionError:expected-67`).

Если при вычислении Expression2 вызванная функция бросает исключение, до создания `AssertionError` с detail дело не доходит; здесь действует обычная семантика резкого завершения выражения. Сообщения и цепочки причин у `AssertionError` зависят от переданного detail и конструктора; не делайте из единичного примера blanket-вывод, что любая строка/Throwable всегда форматируется одинаково.

AssertionError — unchecked Error; catch(Exception) его не перехватывает и объявлять throws не требуется. Без detail конструктор AssertionError() не задаёт сообщение (getMessage()==null), но с явным detail (Object)null получается строка "null", а не null-ссылка. Если detail — Throwable, конструктор AssertionError(Object) использует его как причину; проверяйте getCause(), а не разбирайте текст сообщения. Прямой throw new AssertionError("manual") выполняется при достижении независимо от -ea/-da. Если detail-выражение бросает исключение либо преобразование detail в строку (например, toString) завершается резко, создание AssertionError может не завершиться, и распространяется исходное исключение. Это не совет ловить все Error. Bound в обоих режимах проверил прямые конструкторы/throw, в -ea — также три формы assert (без detail, null Object, Throwable), в -da/-ea — пропуск/распространение исключения из toString и detail. Три enabled обработчика и тождество причины проверены явно.

## 7. Особый случай инициализации класса: правило JLS и наблюдение (AS-12 P1)

JLS §14.10 и [§12.4.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-12.html#jls-12.4.2) предусматривают **специальное правило**: assertion, исполняемый **до завершения инициализации собственного класса**, считается включённым, даже если обычная assertion policy для класса disabled. Это предотвращает нежелательную семантику при рекурсивной/циклической инициализации.

Это утверждение **про нормативную семантику конкретного случая**, а не «`-da` игнорируется всегда» или «после загрузки флаг можно менять без ограничений». В G1 не строился и не исполнялся отдельный cyclic-initialization probe, не исследовались произвольные загрузчики, JVMTI, агенты и JPMS. Пример `AssertProbe` не проверяет этот corner case. [CORE-INIT](initialization.md) описывает обычный порядок инициализации, но не заменяет специальный P1 случай и не закрывает P2 динамической политики загрузчиков.

### 7.1 Циклический пример и наблюдаемая граница реализации

Два отдельных временных исходника, воспроизведённые на OpenJDK 21.0.12.1 (первый файл Direct.java):

~~~java
public class Direct {
    static {
        boolean enabled = false;
        assert enabled = true;
        System.out.println("direct=" + enabled);
    }
    public static void main(String[] args) {}
}
~~~

Второй файл Foo.java использует структуру примера JLS: первый вызов Baz инициирует его инициализацию, прежде требуется инициализация Bar. Bar повторно вызывает Baz в том же потоке, пока инициализация Baz уже начата; рекурсивный запрос не ждёт её завершения.

~~~java
public class Foo {
    public static void main(String[] args) { Baz.testAsserts(); }
}
class Bar {
    static { Baz.testAsserts(); }
}
class Baz extends Bar {
    static void testAsserts() {
        boolean enabled = false;
        assert enabled = true;
        System.out.println("cyclic=" + enabled);
    }
}
~~~

| Отдельные запуски | -da | -ea |
|---|---|---|
| Direct | direct=false | direct=true |
| Foo | cyclic=true, затем cyclic=false | cyclic=true, затем cyclic=true |

Результаты нового временного опыта совпали с [A19.3 §2](../../docs/audits/java-core-full-2026-11-24/A19.3-ASSERT-OPTIONAL.md) (не просто цитата исторического аудита). Компиляция с --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics и четыре JVM завершились с кодом 0, stdout/stderr компилятора и stderr JVM пусты. Отдельный javap -p -c -classpath classes Direct Baz Bar завершился с кодом 0, stderr пуст; дамп 95 строк/3113 байт. В Direct.<clinit> вычисление desiredAssertionStatus (offset 2) и putstatic $assertionsDisabled (13) стоят до пользовательского блока; getstatic/ifne (18/21) пропускают assert при -da. У Baz.testAsserts getstatic/ifne (2/5), Baz.<clinit> записывает флаг лишь в offset 13, тогда как Bar.<clinit> вызывает Baz.testAsserts в offset 0. При первом вызове поле Baz ещё имеет default false, поэтому assert исполняется; после присваивания true при -da — нет. Это фактический способ lowering конкретного javac, не требование к байткоду всех компиляторов.

**Граница:** правило JLS о выполнении до завершения инициализации и наблюдаемое direct=false под -da нельзя молча отождествлять. Циклический пример соответствует спецификации; прямой статический блок даёт указанное наблюдение, несмотря на буквальную формулировку нормы. Причина расхождения на уровне спецификации/реализации окончательно не установлена; не утверждаем, что найден подтверждённый баг JDK или новое исключение из JLS. P1 AS-12 раскрывает именно этот ограниченный случай; полная динамическая политика загрузчиков/JPMS/agents остаётся P2 NOT RUN.

## 8. От `AssertionError` к `Optional.empty()`: выбор API-контракта (AS-11)

| Ситуация | Типичный контракт | Почему |
|---|---|---|
| Внутреннее предположение после корректного вычисления нарушено | `assert invariant;` как диагностическая проверка | Может быть выключена; не является обязательной защитой |
| Параметр обязан быть ненулевым | `Objects.requireNonNull(parameter, "parameter")` | Обязательная NPE независимо от `-ea` |
| Аргумент нарушает объявленные ограничения | `throw new IllegalArgumentException(...)` | Явная ошибка вызова |
| Текущее состояние не допускает операцию | `throw new IllegalStateException(...)` | Явная ошибка состояния |
| Поиск корректно не нашёл результат | `Optional.empty()` по контракту поиска | Отсутствие — нормальный исход, а не нарушение инварианта |

Пустой `Optional` не должен маскировать нарушение обязательной валидации. И наоборот, `AssertionError` — неподходящий способ сообщить о допустимом отсутствии записи. Разбор возвращаемого контейнера — [CORE-OPTIONAL](optional.md).

## 9. Трасса принятого G1: контроль соответствия двух JVM режимов

| Маркер | Запуск без `-ea` (A0) | Запуск с `-ea` (A1) | Причина |
|---|---|---|---|
| AS01 | `false` | `true` | Присваивание в условии пропущено / выполнено |
| AS02 | `0:0` | `1:0` | Условие true, detail не нужен |
| AS03 | `skipped` | `AssertionError:expected-67` | False assertion; сообщение только при enabled |
| AS04 | `0:0` | `2:1` | Счётчики условия и сообщения |
| AS05 | `0` | `1` | Вредный side effect |
| AS06/AS07 | `1` / `1` | `1` / `1` | String eager, Supplier lazy |
| AS08 | `NPE:required-message:2` | То же | Supplier вызван при null |
| AS09/AS10/AS11 | `NPE:value` / `IAE:negative-age` / `ISE:not-ready` | То же | Mandatory validation |
| AS12 | `skipped` | `AssertionError:true` | No-detail error |
| AS13/AS14 | `67` / `ready` | То же | Успешные обычные методы |
| AS15 | `false` | `true` | Desired assertion status класса |

Две группы по 15 подписанных строк взяты из [принятого G1 §6.1](../../docs/plans/CORE-ASSERT-OPTIONAL.md). В G1 исследователь и независимый рецензент 04 собирали полноценный `AssertProbe.java` на OpenJDK 21.0.12.1 с `javac --release 21 -Xlint:all` и сравнивали stdout в **двух отдельных JVM-процессах**. Дополнительно 04 сверил семь scoped конфигураций с надлежащими A0/A1; это историческое G1 evidence, **не** запуск автором 02 и **не** project CI данной статьи.

## 10. Компиляционные контрпримеры — отдельно от runtime

У G1 только **два** `assert` compiler-negative: `A-N01: assert 67;` (не `boolean/Boolean`) и `A-N02: assert false : System.out.println("message");` (`void` detail). В изолированных полных файлах они дали `javac` диагностические категории `int → boolean` и `void not allowed` на Java 21, не в CI проекта.

`assert false;` **компилируется**; при enabled и достижении оператора это runtime `AssertionError`. `Boolean b=null; assert b;` тоже **компилируется**; при enabled может дать runtime `NullPointerException`. Не смешивайте статическую ошибку типов, ошибку времени выполнения и выключенную проверку.

### 10.1 Самопроверка

Предскажите результаты двух независимых JVM с -da и -ea. Внутри метода n=0, m=0; выполнены assert ++n == 1 : ++m; затем assert false : ++m; второе исключение AssertionError локально перехватывается для наблюдения; затем вызывается Objects.requireNonNull(null). Каковы n,m до обязательной проверки и какое исключение даст она? Можно ли заменить обязательную проверку на assert value != null? Почему int x; assert (x=67)==67; return x; не компилируется?

> [!note]- Ответ
> - При -da оба assert пропущены, n=0,m=0. При -ea первое условие увеличивает n до 1 и истинно, detail пропущен; второе ложно и увеличивает m до 1 перед AssertionError. После локального catch n=1,m=1.
> - requireNonNull(null) даёт NPE в обоих режимах. Проверка обязательного аргумента через assert исчезнет при disabled; используйте обычный контроль потока/API.
> - x не определён на пути disabled, компилятор не может считать его definitely assigned.

Ещё вопрос: при present значение передано в requireNonNullElseGet(value, factory()) — вызовется ли factory, get? Ответ: factory вызывается как выражение аргумента, get нет. При отсутствующем значении результат get обязан быть ненулевым. Эти задания предлагают предсказание, а не являются дополнительными исполняемыми тестами.

## 11. Проверка полноты и границы

| ID | Приоритет | Где объяснён механизм и его evidence |
|---|---|---|
| AS-01 | P0 | §1: оператор и skip обеих Expressions, AS01–AS03; отличие обычного вызова метода |
| AS-02 | P0 | §1, §3: две формы/detail только при false; A-N02 |
| AS-03 | P0 | §2: `-ea/-da`, class-target, A0/A1, AS15; лексический top-level, fixed vs desired |
| AS-04 | P0 | §2: `-esa/-dsa` и system vs user, bare/targeted |
| AS-05 | P0 | §1, §6: `AssertionError extends Error` и detail, AS03/12; detail/null/cause и abrupt construction |
| AS-06 | P0 | §3: side effect внутри условного assert, AS05; definite assignment negative |
| AS-07 | P0 | §4: обязательная проверка аргумента/authorization, AS09 |
| AS-08 | P0 | §5: `requireNonNull` String eager / Supplier lazy, AS06–08; eager factory, identity, overload ambiguity |
| AS-09 | P0 | §4: выбор IAE/ISE и runtime evidence AS10/11 |
| AS-10 | P0 | §1, §10: `boolean/Boolean` vs void detail A-N01/02 |
| AS-11 | P0 | §8: assert/invariant vs допустимое отсутствие Optional |
| AS-12 | P1 | §7: ранняя инициализация, JLS и actual Direct/Foo + javap; граница не разрешена |
| AS-13 | P1 | §3: Boolean null/unboxing, G2 локальная отдельная проба (default / `-ea`); не входит в общий runnable |
| AS-14 | P1 | §2: scoped flags и порядок; G1 семь scoped launches; D-A19a 13 scoped JVM |
| AS-15 | P1 | §3, §6: message expression и резкое завершение, cause identity и toString |
| AS-16 | P1 | §4: security precondition anti-pattern |
| AS-17 | P1 | §5: requireNonNullElse/ElseGet, API contract и actual present/absent null matrix |
| AS-18 | P2 | §7: classloader assertion policy / JPMS NOT RUN |
| AS-19 | P2 | §1: test frameworks/JUnit distinct, separate topic NOT RUN |
| AS-20 | P2 | §7: JIT/GC, производительность NOT RUN |

**Нормативные первоисточники:** [JLS §14.10](https://docs.oracle.com/javase/specs/jls/se21/html/jls-14.html#jls-14.10), [§12.4.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-12.html#jls-12.4.2), [§5.1.8](https://docs.oracle.com/javase/specs/jls/se21/html/jls-5.html#jls-5.1.8); [Java 21 launcher](https://docs.oracle.com/en/java/javase/21/docs/specs/man/java.html), [AssertionError API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/AssertionError.html), [Objects API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Objects.html). Интервью-вопросы C1/C2/C3 из [G1 §2](../../docs/plans/CORE-ASSERT-OPTIONAL.md) мотивируют выбор темы, **не** доказывают языковые гарантии или частоту вопросов.

**Что проверено:** 02 использовала **принятое G1 и результаты 04**, а не повторно исполняла каждую короткую Java-программу из текста. Отдельный временный `NullAndAssertProbe.java` был собран на OpenJDK21.0.12.1 командой `javac --release 21 -Xlint:all` без предупреждений; два независимых запуска `java` и `java -ea` подтвердили пропуск/выполнение распаковки null в `assert` (`ok`/`NPE`). Временный файл не публиковался в общем runner. **Общий Java21 runner теперь опубликован**: [два Java-исходника, три stdout-эталона и `verify.sh`](../../examples/core/assert-optional/README.md). [Технический CI #45013874726](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45013874726) **completed/SUCCESS** на exact technical HEAD `1af5db80e394fedb6ed908df83331997b8cbc7b5`. Исторически технический CI не заменял отдельную проверку интегрированного HEAD. [PR #164](https://github.com/Melchiorius/backend-interview-labs/pull/164) опубликован после G3/G4 и [G5 #7078307645](https://github.com/Melchiorius/backend-interview-labs/pull/164#issuecomment-7078307645), итоговый HEAD 8be6b54fb68685e762b2bc9f2a6816d47bb411dd, merge a05ac57f70d906d3679ff36be72470fc7edff06c. На BASE D-A19a 28537cb0f8b483d3f7e6e7a00ed1e0c5122ae0d1 [push CI #46241992958](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46241992958) completed/success. Исторический PASS не переносится на новый HEAD. **Исторические NOT RUN (до D-A19a):** отдельная компиляция всех inline Java-блоков статьи, 11 отрицательных примеров в обычном CI, early/cyclic class initialization, реальный assert системного кода при `-esa`, JPMS/classloaders, JIT/GC/JMH, разные JDK/OS, IDE/Obsidian GUI и якоря; P2 не завершены. Историческое требование обновлять статус после публикации выполняется отдельным G6; эти документы не входят в текущую авторскую правку.

**Фактическая проверка D-A19a (02):** [полное приложение с временными исходниками, командами, диагностикой и хешами](https://github.com/Melchiorius/backend-interview-labs/issues/387#issuecomment-7253223301) и [уточнение oracle временного Bound](https://github.com/Melchiorius/backend-interview-labs/issues/387#issuecomment-7253230230). OpenJDK 21.0.12.1, отдельный временный каталог; строгая компиляция шести исходников, 13 scoped JVM, Direct/Foo/Bound по два режима, отдельный javap; все exit 0, compiler stdout/stderr, JVM и javap stderr пусты. В финальном Bound устранена возможность принять собственный AssertionError проверяющего помощника за ожидаемое исключение, и проверено достижение всех трёх enabled catches; отдельная строгая компиляция и две JVM exit 0 с пустыми указанными потоками, stdout совпал с исходным опытом побайтово (24 строки/520 байт и 24/607). Это наблюдения, не число unit tests. Четыре изолированные отрицательные компиляции без Werror exit 1/stdout пуст: DA, неоднозначная перегрузка, int-condition и void-detail; ключи var.might.not.have.been.initialized, ref.ambiguous, prob.found.req (inconvertible.types), void.not.allowed.here прочитаны из stderr, JVM не запускалась. Исторические 11 G1, эти четыре и 24 expected-rejection маркера штатного CI — отдельные области проверки, не сумма.

Роль 02 воспроизвела общий неизменённый runner на шести восстановленных входах с точными Git blob SHA и режимами (не клон): bash verify.sh exit 0, внешний stderr пуст, stdout только маркер 1 строка/108 байт. Отдельно одна компиляция двух источников с javac --release 21 -Xlint:all, три JVM (default AssertProbe, -ea AssertProbe, default OptionalProbe), все exit 0, compiler stdout/stderr и JVM stderr пусты; три отдельных diff -u с эталонами exit 0, A0 15/190, A1 15/219, OT36/427 (строки/байты), инвентарь до/после совпал. 66 наблюдений в трёх JVM, не тесты. Runner сам проверяет exit/stderr и три diff -u, не отдельные hash/count/encoding/Werror/compiler stdout assertions; CI печатает маркер, не все 66 отдельных строк. Не добавлено runnable или fixture.

**Независимая практическая проверка D-A19a (03).** На Debian OpenJDK 21.0.12.1 роль 03 скомпилировала шесть временных исходников, в том числе адаптированный Boundary.java (27 строк LF / 4710 байт), с флагами `--release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics`; компиляция, шесть отдельных JVM Direct/Foo/Boundary с -da/-ea и отдельный javap завершились с кодом 0, stdout/stderr компилятора и stderr JVM/javap пусты. Boundary дал 27 строк stdout / 516 байт при -da и 27/638 при -ea — наблюдения, не число тестов. Независимый помощник capture только вызывает задачу и возвращает Throwable или null; проверки результата вне catch используют IllegalStateException. В обоих режимах намеренно пустая задача при ожидаемом AssertionError отклонена (oracle=rejects-missing, строки must-not-print нет). При -ea проверены точный класс исключения для plain, nullDetail, causeDetail, отсутствие сообщения, текст "null" и тождество причины исходному FAIL соответственно. Счётчики 0:0 против 2:1, null Boolean даёт NPE только при -ea; бросающие condition/detail/toString при -ea распространяют исходный FAIL, при -da пропускаются, после бросившего condition лишнего вызова detail нет. Прямой throw, обычный метод и обязательная валидация выполнялись в обоих режимах; исключение Error из области catch(Exception) следует из иерархии типов, отдельно не проверялось. Это не запуск JUnit; исправленный Bound роли 02 остаётся отдельным свидетельством. Источник фактических результатов — [отчёт независимой проверки 03](https://github.com/Melchiorius/backend-interview-labs/pull/388#issuecomment-7253437152).

Роль 03 отдельно запустила ScopeMain в 13 JVM (каждая exit 0, stderr пуст). Первые четыре столбца ScopeMain:Scope:Nested:Child совпали с приведённой выше таблицей роли 02; добавлены два столбца Scope.desired:Nested.desired. Полная строка для `-ea:p.Scope$Nested` — false:false:false:false:false:true; для `-ea:p.Scope -da:p.Scope$Nested` — false:true:true:false:true:false. При `-ea:p... -da:p.Scope` получено false:false:false:true:false:true, в том числе желаемый статус Nested true при фактическом false. Это контраст desiredAssertionStatus и лексического статуса оператора, а не эксперимент с поздней сменой политики, исполнением системных asserts или произвольными загрузчиками.

В независимой пробе Direct при -da выдал direct=false (1 строка/13 байт), при -ea direct=true (1/12). Foo при -da выдал cycle=true, затем cycle=false (2/23), при -ea cycle=true, затем cycle=true (2/22). У роли 03 метка cycle= и метод Baz.check, тогда как приведённые выше результаты роли 02 используют cyclic= и Baz.testAsserts. Отдельный `javap -p -c -classpath classes Direct Baz Bar` у 03 дал 95 строк/3087 байт, не 95/3113 роли 02. В фактическом дампе Direct.<clinit> — desiredAssertionStatus в offset 2, putstatic $assertionsDisabled в 13, getstatic/ifne в 18/21; Baz.check — getstatic/ifne в 2/5, Baz.<clinit> — putstatic в 13, Bar.<clinit> — invokestatic Baz.check в 0. Наблюдаемая картина совпадает с опытом 02 и аудитом A19.3. Буквальное правило JLS о включённом assert до завершения инициализации и наблюдаемое direct=false при -da остаются неразрешённой границей спецификации и реализации: это не установленный баг, не поправка к JLS и не универсальный способ lowering. AS-12 остаётся ограниченным P1, AS-18 — P2.

В Boundary роль 03 подтвердила identity ненулевого результата requireNonNull, eager вычисление String и supplier factory при отложенном get (eager=2:0 для present, lazy=3:1 после missing), явные null-casts, NPE с null-сообщением в опытах null supplier и null message, тождество выброшенного supplier исключения исходному FAIL. После eager fallback и создания поставщика при present получено fallback=5:1; проверены present/absent × null fallback/supplier/result и допустимый внешний null у Optional. Receiver связанной ссылки на метод независимо не исследовался; выводов о производительности нет. Четыре отдельных отрицательных исходника 03 компилировались с `--release 21 -encoding UTF-8 -Xlint:all -XDrawDiagnostics` без Werror, для каждого exit 1 и пустой stdout проверены, один тематический diagnostic key в stderr прочитан вручную: var.might.not.have.been.initialized, ref.ambiguous, prob.found.req (inconvertible.types), void.not.allowed.here. JVM не запускалась. Исторические 11 G1, четыре случая 02, четыре случая 03 и 24 маркера штатного CI — разные области проверки, не сумма.

Роль 03 воспроизвела шесть точных входов общего runner (не клон) в одном унаследованном окружении: неизменённый `bash verify.sh` без инструментирования дал exit 0, внешний stderr пуст, stdout только маркер 1 строка/108 байт. Отдельно одна компиляция двух исходников с `javac --release 21 -Xlint:all` и три JVM (default AssertProbe, -ea AssertProbe, default OptionalProbe) завершились с кодом 0, compiler stdout/stderr и JVM stderr пусты. Три отдельных cmp подтвердили точное побайтовое совпадение A0 15/190, A1 15/219, OT36/427 (строки/байты); cmp инвентаря до/после также exit 0. Это отдельные cmp роли 03, в отличие от отдельных diff -u роли 02; внутри runner выполняются три diff -u. 66 наблюдений — не 66 тестов, отдельно захваченные stdout не являются внутренним выводом runner или сырым выводом CI. Runner выполняет одну компиляцию, три JVM, проверяет exit/stderr/diff, использует trap для очистки и печатает маркер; отдельных внутренних проверок Werror/encoding/hash/count/compiler stdout нет. Альтернативные JDK/OS/locale/TZ, полный clone/Gradle/JUnit не проверялись.

**NOT RUN в D-A19a:** полный локальный clone/Gradle/JUnit, все inline snippets, полный исторический набор 11 negatives, реальный assert системного кода, динамическая политика пользовательских загрузчиков, альтернативные JDK/OS/locale/TZ, JPMS/agents, JIT/GC/JMH, IDE/Obsidian GUI, HTTP/anchors. P2 не завершены; новые ограниченные Direct/Foo и launcher наблюдения не означают полноту этих тем.
