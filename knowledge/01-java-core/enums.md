# CORE-ENUMS — перечисления как типы, экземпляры и состояния (Java 21)

**Вопрос для собеседования:** чем enum в Java отличается от набора `public static final int`, как устроены его экземпляры и поведение, и какие гарантии действительно дают `EnumSet`, `EnumMap` и `switch`? Здесь используется **Java SE 21 без preview**. Предварительно полезны [классы и конструкторы](classes.md), [наследование](inheritance.md), [интерфейсы](interfaces.md), [сравнение объектов](equality.md), [неизменяемость](immutability.md). Управляющие конструкции и `yield` разбираются отдельно в [CORE-CONTROL](control-flow.md); типовые patterns — в [CORE-PATTERNS](patterns.md).

**Основание:** [принятый исследовательский G1 CORE-ENUMS + CORE-CONTROL](../../docs/plans/CORE-ENUMS-CONTROL.md), Issue [#146](https://github.com/Melchiorius/backend-interview-labs/issues/146), **E-01–E-25 = 17 P0 / 5 P1 / 3 P2**. Нормы: [JLS Java21 §8.9](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.9), [§8.9.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.9.1), [§8.9.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.9.2), [java.lang.Enum API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Enum.html), [EnumSet API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/EnumSet.html), [EnumMap API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/EnumMap.html). Учебный текст отличается от полной автономной G1-программы: отдельные snippets здесь не считаются автоматически выполненными только на основании G1.

## 1. Почему enum — настоящий тип, а не числовые константы (E-01, E-02, E-07)

Когда состояние заказа кодируется значениями `int`, метод, принимающий `int state`, может получить любое целое число — в том числе бессмысленное. С enum набор допустимых *именованных экземпляров* задаётся в объявлении типа, а компилятор различает, например, `Status` и `Priority`. Каждый объявленный элемент — объект собственного enum-типа и неявное `public static final` поле. Enum-класс непосредственно наследует специализированный `java.lang.Enum<E>`; он не является record, не наследуется произвольно от другого класса и не разрешает создавать новые значения через `new`, Reflection-обход или произвольное наследование.

Закрыт именно набор **экземпляров**, а не множество всех значений переменной ссылочного типа: `Status s = null` законно. Пустое перечисление `enum Empty {}` также допустимо: `Empty.values().length == 0`, создать ненулевой экземпляр обычным способом невозможно. Вложенное перечисление (в том числе локальное) неявно static, не требует экземпляра внешнего класса. См. [CORE-TYPES](types.md) и JLS §8.9.

~~~java
enum Status { NEW, PAID, SENT, DONE }
enum Priority { HIGH, LOW }

class EnumIdentityDemo {
    static void inspect() {
        Status status = Status.NEW;
        System.out.println(status == Status.valueOf("NEW")); // true
        System.out.println(status.equals(Status.NEW));       // true
        // status = Priority.HIGH; // ошибка типов при компиляции
        // Status another = new Status(); // создать новую enum-константу нельзя
    }
}
~~~

`==` сравнивает здесь идентичность заранее определённой enum-константы. В `java.lang.Enum` методы `equals` и `hashCode` финальны: невозможно переопределить их для сравнения по изменяемым полям. В отличие от объекта с произвольным изменяемым состоянием, **каждая объявленная enum-константа — единственный экземпляр своего значения в пределах соответствующей загрузки типа**. Это не делает её изменяемые поля автоматически неизменяемыми или потокобезопасными (§7).

При `Status s = null` сравнение `s == Status.NEW` даёт false, а `s.equals(Status.NEW)` бросает NPE. Оператор `==` требует совместимых ссылочных типов (JLS §15.21.3): прямое `Status.NEW == Priority.HIGH` не компилируется. Вызов `Status.NEW.equals(Priority.HIGH)` компилируется благодаря параметру Object и даёт false. Финальный hashCode не обещает уникального численного хеша для разных констант. В локальном Probe 02 эти контрасты проверены отдельно от исторического G1 (полный отчёт в [#403](https://github.com/Melchiorius/backend-interview-labs/issues/403)). Здесь и далее Probe.java и Extra.java — две временные самостоятельные программы автора 02, не опубликованные EnumProbe/ControlProbe и не отдельно собранные фрагменты статьи. Их полный [отчёт 02 с исходниками и командами](https://github.com/Melchiorius/backend-interview-labs/issues/403#issuecomment-7288859706) относится к исходному HEAD `4040849868ad856a954647f13c0b1344b9630c51`.

**Порядок объявления имеет значение** для ряда API. Метод, синтезируемый компилятором для каждого enum-типа, `values()` возвращает массив констант в порядке объявления. `valueOf(String)` распознаёт *точное имя*, а не отображаемую строку. Эти два метода относятся к конкретному объявленному enum-типу, в отличие от generic `Enum.valueOf(Class<T>, String)`.

Каждый вызов values() даёт массив с теми же ссылками на константы, а не копии самих объектов: если `Status[] a = Status.values(); a[0] = Status.DONE;`, то следующий `Status.values()[0] == Status.NEW`. Это изоляция структуры массива, не глубокое копирование изменяемого состояния. Естественный порядок Comparable/compareTo — порядок объявления: NEW.compareTo(PAID) отрицателен, PAID.compareTo(NEW) положителен; требовать конкретную величину ненулевого результата не нужно. Ни business code, ни текст toString не определяют этот порядок. Механизм не требует знать имя сгенерированного компилятором поля `$VALUES`. В G1 E27 и в новом Probe проверена изоляция массива.

## 2. Конструкторы и инициализация: от аргумента константы к инварианту (E-05, E-06, E-22)

У констант могут быть параметры, которые при инициализации передаются в конструктор. У enum-конструктора **нет общедоступной формы для клиентского `new`**: разрешён `private` либо отсутствие модификатора доступа, причём последний случай по семантике также private. `public` и `protected` запрещены **на этапе компиляции** (исследовательские N01/N02), а не скрываются только от IDE.

Если нет ни одного объявления конструктора, JLS §8.9.2 неявно объявляет private default-конструктор без формальных параметров и throws clause. Это правило уровня языка; скрытые параметры конкретного class-file (имя и ordinal) не являются обязательной формой Java-конструктора. При явных конструкторах применяются обычные правила [разрешения перегрузок](conversions.md), включая varargs: `A(67), B; E(){this(1);} E(int n){...}` выбирают соответственно int- и no-arg-перегрузку. Отсутствие аргументов у константы означает пустой список **фактических** аргументов, но подходящий конструктор может быть `E(int... xs)` — массив пуст. В Probe E.A.n=67/E.B.n=1 и в Extra V.A.count=0 наблюдались именно эти случаи. Явный вызов `super(...)` в enum-конструкторе запрещён, даже при protected конструкторе Enum; `this(...)` к собственной перегрузке допустим. См. [CORE-INIT](initialization.md), [CORE-ACCESS](access.md).

~~~java
enum Status {
    NEW(67), PAID(80), SENT(90), DONE(100);

    private final int businessCode;
    Status(int code) { this.businessCode = code; }
    int code() { return businessCode; }

    boolean mayAdvanceTo(Status target) {
        return switch (this) {
            case NEW -> target == PAID;
            case PAID -> target == SENT;
            case SENT -> target == DONE;
            case DONE -> false;
        };
    }
}

class OrderLifecycle {
    public static void main(String[] args) {
        System.out.println(Status.NEW.code());                 // 67
        System.out.println(Status.NEW.mayAdvanceTo(Status.PAID)); // true
        System.out.println(Status.NEW.mayAdvanceTo(Status.DONE)); // false
    }
}
~~~

**Трассировка:** при создании объекта константы `NEW` её аргумент `67` сохраняется в `businessCode`. Это **явный код бизнеса**, который не зависит от позиции константы в исходном файле. Правило перехода — обычный доменный метод над состояниями, не автоматическая способность всех enum. Он возвращает false при запрещённом перескоке NEW→DONE. Наличие такого метода **не делает** сам заказ с полем Status неизменяемым; присваивание нового состояния в обычном объекте заказа остаётся задачей его владельца.

**Тонкая ошибка порядка инициализации (E-22):** enum-конструктор инициализирует каждую константу во время class initialization. Компилятор запрещает прямо обращаться из enum-конструктора к не являющемуся constant variable статическому полю того же enum (N09), поскольку оно ещё может быть не инициализировано. Это отдельное правило JLS §8.9.2, а не общий запрет статических методов в enum или «любое поле static всегда null». Обычное `static final int`, инициализированное константным выражением, имеет иную категорию.

Запрет прямой ссылки действует также в instance initializer и initializer поля экземпляра. Constant variable — final primitive или String с константным выражением, не `static final Integer BOX = 67`. Например, `enum Bad { A; static final Integer X=67; int n=X; }` отклоняется. Косвенный вызов статического helper, читающего это поле, может скомпилироваться и увидеть default null: в Probe `Init.A.seen=helper()` при создании A сохранил null, а после инициализации класса `Init.BOX=67`. Это демонстрация порядка, а не обход защиты или гарантия безопасной инициализации. Изолированные StaticCtor/StaticInit/StaticField получили `compiler.err.illegal.enum.static.ref`.

## 3. name, ordinal, toString и опасность «сохранить ordinal в БД» (E-02–E-04, E-13, E-14)

Три внешне похожих API означают разные вещи. `name()` возвращает **точное имя** в исходном объявлении и не может быть переопределён. `ordinal()` возвращает индекс этой константы в порядке объявлений **с нуля**; он также не переопределяется. `toString()` по умолчанию возвращает имя, но его можно переопределить, например для удобного чтения диагностических сообщений или отображения человеку. Эти строки могут намеренно отличаться. См. [Enum API Java 21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Enum.html) и [JLS §8.9.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.9.3).

~~~java
import java.util.Locale;

enum DisplayState {
    NEW(67), PAID(80);
    private final int code;
    DisplayState(int code) { this.code = code; }
    int code() { return code; }

    @Override public String toString() {
        return "status-" + name().toLowerCase(Locale.ROOT);
    }
}

class EnumNameDemo {
    public static void main(String[] args) {
        System.out.println(DisplayState.NEW.name());       // NEW
        System.out.println(DisplayState.NEW.ordinal());    // 0
        System.out.println(DisplayState.NEW.toString());   // status-new
        System.out.println(DisplayState.NEW.code());       // 67
        System.out.println(DisplayState.valueOf("NEW"));   // status-new
    }
}
~~~

Последняя строка особенно показательна: `valueOf("NEW")` нашёл enum-константу по имени, а печать **найденного объекта** вызвала её переопределённый `toString()`. Поэтому `DisplayState.valueOf("status-new")` не сработает: Java ищет имя `NEW`, а не строку, которую возвращает `toString()`. Неизвестное имя вызывает `IllegalArgumentException`, `valueOf(null)` — `NullPointerException`. В обоих случаях код компилируется, а исключение возникает при выполнении.

**Почему `ordinal()` не подходит для бизнес-идентификатора:** если вставить новую константу перед `PAID`, её порядковый номер изменится. Для хранения в БД или обмена через API используйте явный код (например, `code=67`) либо отдельное документированное сопоставление. Закрепите правила уникальности кодов и сохранения совместимости при изменениях. Переопределённый `toString()` сам по себе такого контракта не обеспечивает. `name()` точно отражает *текущее* объявление, но при переименовании константы в новом релизе потребуется учесть ранее сохранённые значения и совместимость с существующими клиентами.

### Техническое представление и локаль

В примере `status-new` и `status-paid` — технические строки. Метод [`String.toLowerCase()`](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/String.html#toLowerCase()) без параметров применяет правила `Locale.getDefault()`. Для `NEW` это не выявляет проблему, но для `PAID` при `en_US` получается `paid`, а при `tr_TR` — `paıd` (U+0131, строчная i без точки). Различие возникает при преобразовании регистра, а не из-за кодировки вывода. Перегрузка [`toLowerCase(Locale)`](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/String.html#toLowerCase(java.util.Locale)) с явно заданной [`Locale.ROOT`](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Locale.html#ROOT) использует нейтральные языковые правила вместо локали по умолчанию. Именно поэтому в листинге и [запускаемом примере CORE-ENUMS](../../examples/core/enums-control/README.md) выбран `name().toLowerCase(Locale.ROOT)`.

Это решение для технического формата, а не для перевода пользовательского интерфейса. Если пользователю нужна локализованная подпись состояния, её выбирают по требуемому языку (например, из ресурсов переводов). Даже с нейтральной локалью результат `toString()` может измениться при переименовании константы или изменении реализации метода. `Locale.ROOT` также не гарантирует неизменность всех преобразований произвольных строк Unicode между версиями JDK.

Чтобы воспроизвести различие, сохраните предыдущий листинг как `EnumNameDemo.java`, а следующую программу — как `EnumLocaleProbe.java` в том же каталоге:

~~~java
import java.util.Locale;
import java.nio.charset.Charset;

class EnumLocaleProbe {
    public static void main(String[] args) {
        DisplayState paid = DisplayState.PAID;
        System.out.println("locale=" + Locale.getDefault());
        for (String key : new String[]{"user.language", "user.country",
                "stdout.encoding", "file.encoding", "native.encoding"}) {
            System.out.println(key + "=" + System.getProperty(key));
        }
        System.out.println("stdout.charset=" + System.out.charset());
        System.out.println("default.charset=" + Charset.defaultCharset());
        System.out.println("name=" + paid.name());
        System.out.println("ordinal=" + paid.ordinal());
        System.out.println("code=" + paid.code());
        System.out.println("valueOf=" + (DisplayState.valueOf("PAID") == paid));
        System.out.println("default=" + "status-" + paid.name().toLowerCase());
        System.out.println("root=" + "status-" + paid.name().toLowerCase(Locale.ROOT));
        System.out.println("toString=" + paid);
    }
}
~~~

Для сравнения подготовьте два отдельных каталога: исходную версию листинга (без импорта `java.util.Locale`, с `name().toLowerCase()`) и исправленную (как напечатано выше). В каждом используйте одну и ту же программу `EnumLocaleProbe.java`. Команды Bash для каждого каталога:

~~~sh
export LC_ALL=C
unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS
mkdir -p out
javac --release 21 -encoding UTF-8 -Xlint:all -d out EnumNameDemo.java
javac --release 21 -encoding UTF-8 -d out -cp out EnumLocaleProbe.java
for cls in EnumNameDemo EnumLocaleProbe; do
    java -Dstdout.encoding=UTF-8 -cp out "$cls"
    java -Duser.language=en -Duser.country=US -Dstdout.encoding=UTF-8 -cp out "$cls"
    java -Duser.language=tr -Duser.country=TR -Dstdout.encoding=UTF-8 -cp out "$cls"
done
~~~

**Фактическая локальная проверка роли 02:** [отчёт о проверке двух учебных файлов](https://github.com/Melchiorius/backend-interview-labs/issues/289#issuecomment-7163012185) для авторской версии `3665ebcad9ca27a034b361634b25bdaa4205a400`. На Debian с OpenJDK/javac 21.0.12.1 четыре компиляции и двенадцать запусков JVM завершились с кодом 0. Вывод компилятора и потоки ошибок всех процессов пусты. Фактические значения `Locale.getDefault()` — `en_US`, `en_US`, `tr_TR`; `user.language`/`user.country` — `en/US`, `en/US`, `tr/TR`. Во всех запусках проверочной программы `System.out.charset()`, `stdout.encoding`, `file.encoding` и кодировка по умолчанию равны `UTF-8`, а `native.encoding` — `ANSI_X3.4-1968` при `LC_ALL=C`. Здесь меняются параметры отдельных процессов JVM для эксперимента, а не глобальная локаль приложения.

| Конфигурация JVM | Исходный `PAID.toString()` | Исправленный `PAID.toString()` | Явное преобразование с `Locale.ROOT` |
|---|---|---|---|
| По умолчанию (фактически `en_US`) | `status-paid` | `status-paid` | `status-paid` |
| `en_US` | `status-paid` | `status-paid` | `status-paid` |
| `tr_TR` | `status-paıd` | `status-paid` | `status-paid` |

Пять строк исходного листинга с `NEW` совпали побайтно во всех шести запусках. Во всех запусках дополнительной программы сохранены `name=PAID`, `ordinal=1`, `code=80`, `valueOf=true`. Сравнение полного вывода дополнительной программы между версиями дало код 0 для локали по умолчанию и `en_US`, код 1 для `tr_TR`: единственное различие — `toString=status-paıd` вместо `toString=status-paid`. В UTF-8 кодовая точка U+0131 занимает байты `C4 B1`, а U+0069 (обычная i) — `69`. Отдельный вызов метода без локали по-прежнему даёт `status-paıd` при `tr_TR` даже после исправления `toString()`.

Это проверки двух учебных файлов, а не полный запуск общего `verify.sh`. Они не доказывают переносимость для всех локалей, ОС и версий JDK.

Нельзя объявить в перечислении собственный `values()` или `valueOf(String)` с конфликтующей сигнатурой (N06/N07). Компилятор также отвергнет попытку переопределить финальные методы `name()` и `ordinal()` (N04/N05). Вспомогательный статический метод с другим именем допустим.

## 4. Тела отдельных констант: один enum, разные реализации (E-08, E-09, E-10, E-16, E-21)

Иногда константы должны выполнять одну операцию по-разному. Длинная цепочка `if (op==PLUS)` не обязательна: enum может объявить абстрактный метод, а каждая константа реализует его в **собственном теле класса конкретной enum-константы**. Далее будем называть его «телом константы». Enum также может реализовать обычный интерфейс, но не может явно написать `extends ArbitraryBase` или объявить параметры типа как `enum E<T>`.

~~~java
interface Arithmetic {
    int apply(int a, int b);
}

enum Operation implements Arithmetic {
    PLUS {
        @Override public int apply(int a, int b) { return a + b; }
    },
    TIMES {
        @Override public int apply(int a, int b) { return a * b; }
    };

    // Дополнительно можно объявить abstract метод здесь и потребовать
    // реализацию у всех констант; достаточно метода из интерфейса.
}

class EnumOperationDemo {
    public static void main(String[] args) {
        System.out.println(Operation.PLUS.apply(6, 7));  // 13
        System.out.println(Operation.TIMES.apply(6, 7)); // 42, арифметический результат
        System.out.println(Operation.PLUS.getDeclaringClass() == Operation.class); // true
        System.out.println(Operation.PLUS.getClass() == Operation.class);          // false
    }
}
~~~

Первые две операции имеют разное поведение, хотя обе константы имеют объявленный enum-type Operation. В примере вторая арифметическая операция действительно равна 42: это **произведение 6×7**, а не условное число-заглушка. Если одна константа не реализует абстрактную обязанность, как в G1 N08, исходник отклоняется до выполнения.

**Неявные `final` и `sealed` (E-10):** enum без тел отдельных констант **неявно `final`**, поскольку для его значений не создаются дополнительные подклассы. Enum хотя бы с одним телом константы **неявно `sealed`**: такие тела задают особые классы, допустимые как его непосредственные подклассы по JLS. При этом явное объявление `final enum E` запрещено (N13). Это не разрешает внешнему классу написать `extends Operation`.

Явные модификаторы abstract, final, sealed и non-sealed запрещены для объявления enum. Тело константы — анонимный final непосредственный подкласс; оно не может объявить конструктор или абстрактный метод. Дополнительный метод только тела константы не становится методом объявленного enum-типа: `A.f()` не разрешится, если f отсутствует в доступном контракте enum. Для вызова снаружи нужны переопределённые доступные методы. Если сам enum имеет абстрактный метод как член, требуется хотя бы одна константа и конкретная реализация у каждой. Например, `enum Abstract { A { int code(){return 67;} }; abstract int code(); }`. Альтернатива — интерфейс с default-методом code()=67, enum с A, переопределяющей code()=1, и B без тела: B наследует default, абстрактной обязанности не осталось. В Probe получены 1/67 и Abstract.A.code()=67; BodyCtor/BodyAbstract/ExtraMethod отклонены отдельно. См. [CORE-SEALED](sealed.md).

**getClass vs getDeclaringClass (E-16):** `getClass()` у константы с собственным телом описывает её actual runtime class, отличающийся от самого Operation. `getDeclaringClass()` возвращает именно объявленный enum type Operation. Для обычной константы без собственного тела эти классы совпадают. G1 E21=true для Status.NEW, E22=false для Operation.PLUS при сравнении actual и declaring classes.

## 5. EnumSet — специализированное множество именованных вариантов (E-11, E-18)

`EnumSet<Status>` хранит значения **одного конкретного enum-типа**, имеет API множества (добавление, проверка, удаление), а при обходе использует **порядок объявления констант**, не hash order и не отсортированный `toString`.

~~~java
import java.util.EnumSet;

enum Step { NEW, PAID, SENT, DONE }

class SetDemo {
    public static void main(String[] args) {
        EnumSet<Step> s = EnumSet.of(Step.DONE, Step.NEW, Step.SENT);
        System.out.println(s);                  // [NEW, SENT, DONE]
        System.out.println(s.contains(null));   // false
        System.out.println(s.remove(null));     // false
        try {
            s.add(null);
        } catch (NullPointerException ex) {
            System.out.println("NPE");          // NPE
        }
    }
}
~~~

**Разбор:** объявление задаёт NEW, PAID, SENT, DONE, поэтому даже при добавлении DONE первой обход начинается с NEW. `contains(null)` и `remove(null)` не выбрасывают исключение — они возвращают false; но `add(null)` запрещён и бросает NPE. Попытка `EnumSet<Step>.add(OtherEnum.VALUE)` с несовместимым типом — статический **compiler-negative N29**, а не штатный false. Type erasure и raw types в этой статье отдельно не изучаются; при нарушении типовых контрактов небезопасными raw-приведениями возможны другие ошибки, не доказанные здесь.

**Откуда берётся тип пустого множества?** `EnumSet.noneOf(Step.class)` создаёт пустой набор нужного enum-типа, `allOf(Step.class)` — набор всех констант (у пустого enum он пуст). `copyOf(EnumSet)` сохраняет тип даже пустого исходного набора; `copyOf(Collection)` с пустой обычной коллекцией не может определить тип и бросает IllegalArgumentException, даже если generic-параметр исходной List — Step. Если переданная в перегрузку Collection коллекция фактически EnumSet, API специально сохраняет тип. Probe проверил typed empty, allOf и `EnumSet.copyOf(List.<E>of())` — runtime IAE, не compiler-negative.

**Итератор EnumSet — weakly consistent (E-18, P1).** По API он не выбрасывает `ConcurrentModificationException` и может, но не обязан, отражать изменения во время обхода. Это **не обещание снимка**, не гарантия детерминированного порядка наблюдения конкурентных вставок и не означает автоматически thread-safe коллекцию для всех операций. Гонки и память Java Memory Model — отдельная тема; эксперимент со стресс-нагрузкой не выполнялся.

По Java21 API EnumSet использует битовое представление; документация в implementation note указывает константное время базовых операций и bulk-операций с другим EnumSet. Это не результат бенчмарка и не гарантия всех операций/реализаций или выигрыша относительно HashSet. EnumSet не синхронизирован; при конкурентном доступе, если хотя бы один поток изменяет набор, нужна внешняя синхронизация. Weakly consistent не отменяет это требование.

## 6. EnumMap: ключи по объявлению, null value и неоднозначность get (E-12, E-19)

`EnumMap<Step, String>` использует **enum-ключи** и при итерировании обходит их в порядке объявления, независимо от того, в какой последовательности были вызваны `put`. **Null key не допускается** для записи, но **null value допускается**. Поэтому `map.get(k)==null` само по себе не позволяет выяснить, был ли ключ отсутствующим или ему явно сопоставили null. Для этого нужен `containsKey(k)`.

~~~java
import java.util.EnumMap;

enum Step { NEW, PAID, SENT, DONE }

class MapDemo {
    public static void main(String[] args) {
        EnumMap<Step, String> m = new EnumMap<>(Step.class);
        m.put(Step.SENT, "sent");
        m.put(Step.NEW, "new");
        m.put(Step.DONE, null);
        System.out.println(m);                       // {NEW=new, SENT=sent, DONE=null}
        System.out.println(m.containsKey(Step.DONE));  // true
        System.out.println(m.get(Step.DONE) == null);  // true
        System.out.println(m.containsKey(null));       // false
        try {
            m.put(null, "bad");
        } catch (NullPointerException ex) {
            System.out.println("NPE");                // NPE
        }
    }
}
~~~

**Контраст с EnumSet:** там null вообще не может быть *элементом*; здесь null может быть *значением*, но не ключом. У EnumMap weakly consistent iterators и специализированная реализация, но нельзя из этого делать гарантии времени O(1) на всех JVM, точной структуры памяти, атомарности всей карты или необходимости synchronizing на mutable enum. Полные контракты Map и выбор специализированных enum-коллекций сопоставлены с другими реализациями в [COL-CONTRACTS](../02-collections/contracts.md) и [COL-TRADEOFFS](../02-collections/tradeoffs.md).

Для пустой карты тип ключей можно задать через `new EnumMap<Step,String>(Step.class)`. Copy-конструктор из EnumMap сохраняет тип ключей даже при пустом источнике; обычная Map должна быть непустой для вывода типа (если фактически это не EnumMap), иначе IAE. Например, после создания m из Step.class `m.get(Step.NEW)==null` и `m.containsKey(Step.NEW)==false`; после `m.put(Step.NEW,null)` get по-прежнему null, но containsKey уже true. Probe проверил оба состояния исходной карты, IAE для пустой обычной Map и наличие ключа A в копии заполненного EnumMap (`containsKey`), но не значение через get в копии. Для пустой типизированной копии отчёт 02 опирается на нормативный контракт API, а не на отдельный эксперимент; в Independent.java роль 03 отдельно проверила `copy.isEmpty()` для пустой EnumMap, а absent/present null — на исходной карте. API EnumMap описывает массивное представление и константное время базовых операций как implementation note; это не универсальный benchmark. EnumMap тоже не синхронизирован; concurrent mutation требует внешней синхронизации, weakly consistent итераторы не являются snapshot.

## 7. Состояния, единственность констант и изменяемость — где ловушка (E-06, E-15)

Для управления заказом enum удобен как **тип состояния**: сервис хранит текущее значение `Status` и проверяет разрешённость перехода. При данной загрузке enum-типа **каждая его константа — единственный общий экземпляр соответствующего значения**, но весь enum-тип не является одним объектом. Если добавить изменяемый счётчик запросов в `Status.NEW`, он будет общим для всех обращений к этой константе. Счётчик *не* становится потокобезопасным только из-за того, что он находится внутри enum.

~~~java
enum MutableState {
    NEW;
    private int visits;

    void recordVisit() { visits++; }
    int visits() { return visits; }
}

class MutableEnumDemo {
    public static void main(String[] args) {
        MutableState.NEW.recordVisit();
        System.out.println(MutableState.NEW.visits()); // 1 в отдельном процессе
        System.out.println(MutableState.NEW == MutableState.valueOf("NEW")); // true
    }
}
~~~

`visits++` — составное чтение, изменение и запись. Без необходимой синхронизации несколько потоков могут терять обновления; это **не** результат эксперимента с гонкой, а следствие отсутствия гарантии атомарности для обычного поля. Единственность экземпляра каждой enum-константы предотвращает создание дополнительных значений, но **не** обеспечивает атомарности обращений к её изменяемым полям. Подробнее — [CORE-IMMUTABLE](immutability.md); проверка JMM и многопоточных гонок вне охвата этой темы.

**Проектное решение:** используйте enum для *перечня состояний и поведения над ними*, а динамическое состояние конкретного заказа храните в отдельном объекте или хранилище заказа. В G1 вызов `Status.NEW.visit()` демонстрирует общий изменяемый счётчик (`E20=1`) в одном процессе, а не рекомендуемую реализацию счётчика для разных заказов внутри общей константы.

## 8. Enum и switch: исчерпываемость не равна «default обязателен» (E-17, C-22)

Для switch-expression над enum все допустимые константы могут быть перечислены как ветви, и тогда `default` **не требуется**. В **Java21** даже квалифицированная constant label `case Status.NEW` **законна**: это подтвердил положительный G1 E26. Старое правило из шпаргалки «в case enum разрешено только NEW без квалификации» нельзя использовать как универсальное Java21 compiler error.

~~~java
enum Status { NEW, PAID, DONE }

class EnumSwitchDemo {
    static String format(Status status) {
        return switch (status) {
            case Status.NEW -> "new";
            case Status.PAID -> "paid";
            case Status.DONE -> "done";
        };
    }
    public static void main(String[] args) {
        System.out.println(format(Status.PAID)); // paid
    }
}
~~~

Компилятор проверяет полноту возможных значений enum при текущей компиляции; неполный switch-expression над иным selector без соответствующего coverage — compiler-negative (N16). Но legacy switch-statement не обязан быть исчерпывающим (§ CORE-CONTROL). **Null selector** при отсутствии `case null` приводит к NPE: обычный `default` не служит универсальным обработчиком null. Эволюция enum после отдельной компиляции старого клиента и добавления значения **не тестировалась** (E-23/P2); не выводите наблюдённый `MatchException` из примеров CORE-PATTERNS автоматически для этой ситуации.

Представим `enum Stage { A, B }`. Обычный statement `switch (stage) { case A: break; }` допускает B без действия; выражение `return switch (stage) { case A -> 67; };` отклоняется как not.exhaustive. Добавление case null к такому неполному statement делает его enhanced и требует полного покрытия: MissingEnum/EnhancedMissing — отдельные ошибки javac. Для selector интерфейса `Mark`, реализованного `enum Tagged implements Mark { A, B }`, в switch expression допустима квалифицированная метка `case Tagged.A -> 67`, если константа совместима с типом selector; требуется покрыть остальные варианты (например `case null, default -> 0`). В Probe legacy B=0, Mark/Tagged.A=67 и null=0. Это не перенос запрета на старые версии, а правила SE21; подробнее [CORE-CONTROL](control-flow.md). Это наблюдения исходного Probe о механизме; независимый Independent.java также проверил legacy и qualified/null. Точный исправленный фрагмент с присваиванием результата в соседней статье проверили позднее [LiteralProbe 02](https://github.com/Melchiorius/backend-interview-labs/pull/404#issuecomment-7289485363) и [Repeat03](https://github.com/Melchiorius/backend-interview-labs/pull/404#issuecomment-7289680920) на HEAD `8a84c95f62975fa422d7912a71fd988c55af0f45`; отдельно адаптированный null-вход проверял только LiteralProbe, в Repeat03 он NOT RUN.

## 9. Границы специальных механизмов (E-20, E-23–E-25)

**E-20 P1 — enum и сериализация.** Java Serialization сохраняет идентичность конкретной enum-константы по её имени и объявленному типу, а не создаёт обычный независимый экземпляр по набору полей. Однако здесь не рассматриваются детально `readResolve`, графы сериализации, отражение и эволюция формата. Особое правило следует из [JLS §8.9](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.9) и [Enum API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Enum.html), **не** из E01/E25 или локального эксперимента с `ObjectInputStream`.

По [спецификации сериализации §1.12](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/serial-arch.html) записывается имя константы, а её instance fields не сохраняются и не восстанавливаются как поля обычного объекта; читающая сторона получает константу по имени в разрешённом enum-классе. UID enum фиксирован 0L, собственные serialVersionUID/serialPersistentFields и специальные hooks (readObject/writeObject/readObjectNoData/writeReplace/readResolve) игнорируются. Это означает identity той же константы **того же загруженного класса**, не тождество классов одного имени из разных defining loaders. Изменяемый счётчик не станет новым восстановленным снимком. Финальный Enum.clone отвергает клонирование с CloneNotSupportedException; reflective construction запрещён. См. [CORE-SERIAL](serialization.md), [CORE-REFLECTION](reflection.md), [CORE-CLASSLOADER](classloaders.md). Норма, не новый запуск сериализации или клонирования; не читаем недоверенные байты.

**E-23 P2 — отдельная бинарная эволюция:** добавление/переименование enum-константы после раздельной компиляции клиента и библиотеки, поведение старых exhaustive switch, возможные runtime exceptions. **NOT RUN**, даже если JLS [§13](https://docs.oracle.com/javase/specs/jls/se21/html/jls-13.html) описывает варианты совместимости.

**E-24 P2 — Reflection, cloning и serialization internals:** enum имеет особые ограничения, но обойти/измерить Reflection/JVM-границы отдельными experiments здесь не пытались. Не объявлять этот абзац реализацией самостоятельного курса CORE-SERIAL.

**E-25 P2 — внутренности EnumSet/EnumMap и производительность:** API определяет *наблюдаемый* порядок, допустимые значения и характеристики итераторов; **не обещаем** фиксированного layout памяти, количества аллокаций, выигрыша в JIT, thread-safety или конкретных результатов benchmark. Другие JDK и GC/JMH не проверены.

## 10. Сценарий G1: что означают E01–E30

В принятом [плане G1 §7.1](../../docs/plans/CORE-ENUMS-CONTROL.md) приведена полная Java 21-программа `EnumProbe.java` с 30 строками вывода. Она уже опубликована как [исходный файл](../../examples/core/enums-control/src/EnumProbe.java) вместе с [эталонным выводом](../../examples/core/enums-control/enum.expected.stdout) и [инструкцией запуска общего примера](../../examples/core/enums-control/README.md). Это отдельная исполняемая программа, а не автоматическая компиляция всех Java-фрагментов этой статьи.

| Строки G1 | Наблюдение | Что проверяем |
|---|---|---|
| E01–E06 | список в порядке объявления; `name=NEW`, `ordinal=0`, `toString=status-new`; поиск PAID; business-code 67 | §1–3 |
| E07–E10 | true/false для state transitions; PLUS 6+7=13, символ TIMES `*` | §2/4 |
| E11–E14 | set/map в порядке объявления; DONE присвоено null при `containsKey=true` | §5–6 |
| E15–E19 | `false, NPE, NPE, IAE, NPE` | null-контракты и `valueOf` |
| E20–E25 | visits=1, getClass/declaring true/false, sealed false/true, equals true | §4/7 |
| E26–E30 | `paid, true, false, false, false` | qualified case, `values`, null keys, name≠toString |

**Подписи и количество:** E01–E30 — **30 stdout-строк одного** процесса; связанный `ControlProbe.java` — 21 строка **другого** процесса. Это **51 наблюдение двух запусков, не 51 unit-тест**. Не путать обнаруженную локально возможность компиляции `case Status.NEW` с намеренно исключённым ошибочным кандидатом **N27**, отсутствующим среди 31 compiler-negative.

## Карта покрытия E-01–E-25

| ID | Приоритет | Конкретное раскрытие, пример или честная граница |
|---|---|---|
| E-01 | P0 | §1 enum как класс, Enum base, static final instances; N03/N32 |
| E-02 | P0 | §1/3 values/valueOf и порядок; E01/E05/E27 |
| E-03 | P0 | §3 name vs overridden toString; E02/E04/E30 |
| E-04 | P0 | §3 ordinal vs explicit businessCode 67; E03/E06 |
| E-05 | P0 | §2 constructor access/arguments/initialization; N01–N03 |
| E-06 | P0 | §2/7 доменная state machine NEW→PAID→SENT→DONE, E07/E08 |
| E-07 | P0 | §1/7 identity, final equals/hashCode, E05/E25 |
| E-08 | P0 | §4 constant-specific bodies/interface operations; E09/E10/N08 |
| E-09 | P0 | §4 implements interface, cannot extends arbitrary/generic; N11/N12/N32 |
| E-10 | P0 | §4 implicit final/sealed, no explicit final enum; E23/E24/N13 |
| E-11 | P0 | §5 EnumSet order/type/null semantics; E11/E15/E16/E29/N29 |
| E-12 | P0 | §6 EnumMap key order/null-key/null-value; E12–E14/E17/E28 |
| E-13 | P0 | §3 valueOf exact name, IAE/NPE runtime; E05/E18/E19 |
| E-14 | P0 | §3 generated values/valueOf and final methods; N04–N07 |
| E-15 | P0 | §7 общий экземпляр конкретной константы и изменяемый счётчик не дают гарантий потокобезопасности; E20 |
| E-16 | P0 | §4 getClass vs getDeclaringClass; E21/E22 |
| E-17 | P0 | §8 exhaustive enum switch/case Status.NEW; E26/C07/C08 |
| E-18 | P1 | §5 weakly consistent EnumSet iterator, no snapshot/thread safety |
| E-19 | P1 | §6 EnumMap iteration/null-value/containsKey distinction |
| E-20 | P1 | §9 special enum serialization contract, no full serialization experiment |
| E-21 | P1 | §4 abstract per-constant implementation vs N08 |
| E-22 | P1 | §2 early static non-constant field reference N09 |
| E-23 | P2 | §9 separate compilation/binary evolution — NOT RUN |
| E-24 | P2 | §9 reflection/serialization/cloning internals — NOT RUN |
| E-25 | P2 | §9 memory/layout/JMM/JIT/benchmark — NOT RUN |

**Вопросы для самопроверки.** Может ли Empty иметь 0 констант и переменную, равную null? Да: экземпляров нет, а null — значение ссылки. Если A(67) объявлена до B(1), почему A.compareTo(B) отрицателен? Сравнивается объявленный порядок, не код; даже если заменить элемент массива values(), следующая выдача массива и порядок констант не меняются. Как выбрать пустой EnumSet? Указать Class или скопировать существующий EnumSet; пустой обычный List не несёт runtime type token. Эти ответы подтверждают механизмы, а не частоту вопроса на собеседованиях.

## Источники, доказательства и не проведённые проверки

**Норма A:** [JLS §8.9](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.9), [Enum API](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Enum.html), [EnumSet](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/EnumSet.html), [EnumMap](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/EnumMap.html), [JLS switch §14.11](https://docs.oracle.com/javase/specs/jls/se21/html/jls-14.html#jls-14.11). Интервью-банки C1–C4 из [G1 §3](../../docs/plans/CORE-ENUMS-CONTROL.md) дают реальную форму вопросов, но **не доказывают** ни язык Java21, ни частоту вопросов. Статус заголовка \`G1 PROPOSED\` в историческом файле устарел: решение [00 G1 ACCEPTED](https://github.com/Melchiorius/backend-interview-labs/pull/145#issuecomment-7072342456) принято **после** [независимого G1 PASS 04](https://github.com/Melchiorius/backend-interview-labs/pull/145#pullrequestreview-6009419489).

**Исследование G1 и независимая проверка 04:** на OpenJDK 21.0.12.1 два полных Java-исходника с `javac --release 21 -Xlint:all` были собраны и запущены; вывод **30+21 строк** сверялся с эталонами. Отдельно проверены **31/31 отрицательных примеров компиляции** N01–N26/N28–N32 по диагностическим категориям; N11 — преднамеренная ошибка грамматики, а N27 исключён, так как `case Status.NEW` допустим в Java 21. **В интегрированном G2** [GitHub Actions #44978108366](https://github.com/Melchiorius/backend-interview-labs/actions/runs/44978108366) успешно проверил оба опубликованных исходника и их эталонный вывод на HEAD `c6c4bfe822130db220aeffd390798a52e2cc9992` через [workflow](../../.github/workflows/java-build.yml). Это исторический CI на указанном HEAD, не проверка последующих версий; ни этот запуск, ни G1 не означают, что все встроенные Java-фрагменты статьи компилировались или что 31 отрицательный пример запускается в CI.

**NOT RUN без дополнительного свидетельства:** компиляция всех самостоятельных Java-фрагментов статьи в CI, 31 отрицательный пример в обычном CI, многопоточные проверки JMM, раздельная компиляция и бинарная эволюция, внутренние механизмы сериализации и Reflection, выполнение с JPMS, JMH/JIT/GC, другие JDK/ОС, Obsidian/IntelliJ GUI и Markdown-якоря. Исторические статусы реестров не являются доказательством выполнения примеров этой статьи.

**D-A17 actual 02 (I):** [отчёт #403](https://github.com/Melchiorius/backend-interview-labs/issues/403) содержит Probe.java (39 LF, 5027 bytes, SHA-256 e31ea6f726160ad13ae76fe37cdcc93a67c72edb9ccea7766cc10271d4c624b2; stdout 8 LF/396 bytes, ba45d0aa54d8855feda725d7afc87b5924b529efe5e0a2d8ae0ca9ff11ded48c) и Extra.java (20 LF/1652 bytes, daf35c9e90b0faca238d87cf258d6e233cacadda4f989de499bb2631d9d7618c; stdout 2 LF/108 bytes, f60f406033fd517da87781ad4122d26fd98b95e517a6d42d293ac34ba2800d9d). Debian 13 / OpenJDK 21.0.12.1, отдельные strict javac release21/UTF-8/Xlint:all/Werror/XDrawDiagnostics и JVM exit0 с пустыми compiler streams и JVM stderr; suppress finally только в намеренно abrupt finally-примерах. В обоих standalone точный класс исключения проверяется вне catch, отдельный Fail и намеренный no-op подтверждают отказ oracle при отсутствии исключения. 21 изолированный compiler-negative D-A17: javac release21/UTF-8/XDrawDiagnostics без Werror, exit1/stdout0; начальное совпадение ключей 20/21: MissingYield ожидался switch.rule.completes.normally, фактически rule.completes.normally, причина совпала. Пустые обычные EnumSet/EnumMap copy дают runtime IAE, не ошибки компиляции. Это не исторические 31 G1 negatives (N27 исключён, E26 positive), A17.1 P01–15/A17.2 или CI24. Новый runner 3/3 в default/en_US/tr_TR JVM, LC_ALL=C, явный UTF-8 stdout/file, пять входов по Git blob+mode до/после; README прочитан удалённо, clean clone недоступен из-за DNS. Это не новая матрица ОС/JDK, не raw51, не повтор исходных 31 negatives или всех inline. Исторический B4b до/после и его ссылки сохранены. [A17.1](../../docs/audits/java-core-full-2026-11-24/A17.1-CORE-ENUMS.md) — историческое исследование, C-вопросы об empty enum и natural ordering, не новые интервью или статистика.

**Независимая практика 03 (I), исходный HEAD `4040849868ad856a954647f13c0b1344b9630c51`.** [первоначальный отчёт 03](https://github.com/Melchiorius/backend-interview-labs/pull/404#issuecomment-7289236538) — CHANGES из-за контекста учебных switch, при успешных самостоятельной программе и runner. Independent.java final 40 LF/6801 bytes, SHA-256 `36c130bb498165f1146ee0962718a7f0084bad1cc1167e9c200c720398605742`, stdout 8 LF/433 bytes, `93cc95682177618667f7ffe3a1331e6cd5ab86b0c9838f04064e7937a6073a3b`; предыдущий вариант 6814 bytes тоже exit0, затем упрощена лишняя булева тавтология и повторена сборка. Отдельные javac `--release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics` и JVM exit0, compiler streams и JVM stderr пусты; локальные finally suppressions только replace/replaceContinue, собственный Failure и no-op control, точный класс вне catch. Здесь Mode codes99/2 и оба знака compareTo, пустая типизированная EnumMap copy, abrupt left в `|` пропускает right, wwddij6u, foreach source2/iterator1/sum14, внутренний loop2 и combined88 — собственные наблюдения 03, не результаты Probe/Extra. 26 первоначальных изолированных компиляций (22 предметных и 4 контекстных) и отдельная исправленная EnhancedMissing2: все exit1/stdout0, команда release21/UTF-8/XDrawDiagnostics без Werror. Начальное совпадение ключей 25/26: EnhancedMissing с объединённой null,A дал invalid.case.label.combination; исправленный отдельный случай с двумя метками — not.exhaustive.statement. Это 27 компиляций, не 27 самостоятельных механизмов. Старый bare Long с вызовом допустим как statement с отброшенным значением; bare Boolean/String/qualified/constant с вычисляемыми значениями были некорректны как statements. Исправление и последующий ограниченный PASS приведены ниже, исходный CHANGES не становится безусловным PASS.

**Проверка точного контекста B-03-1 (I), HEAD `8a84c95f62975fa422d7912a71fd988c55af0f45`.** [LiteralProbe 02](https://github.com/Melchiorius/backend-interview-labs/pull/404#issuecomment-7289485363): 14 LF/1187 bytes, SHA-256 `4b0f37511f76936cc2888efc84396ea4a9cd5c5383499db7ee6115e2f1d233c0`, stdout 1 LF/60 bytes, `9f167cb93f5b86bbb5edbd8207dbf0f7018f87df75f438cb8c0f2f52f0524e24`; [Repeat03](https://github.com/Melchiorius/backend-interview-labs/pull/404#issuecomment-7289680920) — независимый bounded PASS, Repeat03.java 11 LF/1118 bytes, SHA-256 `bebdef7413895b65221a002fc82b5083e480c9d1c12f0e94af99dc59e4fc403d`, stdout 5 LF/85 bytes, `5a99dab7c5f15369ac3b2e93e40668ea0262b855feb1e3538f82b13b81cdc2fd`. Каждый отдельно извлёк пять положительных фрагментов, объявления типов и два отрицательных return; восемь соответствий подтверждены FNV-1a/32 `7f894b8d dcc9738a 6aad302c a9202fa7 77171f52 42b85a27 14ef30d7 05602953` (не SHA-256). Каждый positive javac release21/UTF-8/Xlint:all/Werror/XDrawDiagnostics и одна JVM exit0, compiler streams/JVM stderr пусты, без preview и подавлений lint; пять результатов 67/1/67/67/67, дополнительно только LiteralProbe проверил адаптированный null=0. Исходные Probe и Independent проверяли null отдельно; Repeat03 null NOT RUN. У каждого две изолированные компиляции отрицательных return (те же строгие флаги, exit1/stdout0, без JVM): точные ключи compiler.err.rule.completes.normally и compiler.err.switch.expression.no.result.expressions. NoYield03 1 LF/95 bytes, ThrowOnly03 1 LF/118 bytes. Повторы не добавляют новых механизмов и не суммируются с 21/27 прежними компиляциями, G1 31, историческим аудитом или CI24. Числа stdout не число unit-тестов.

**Общий runner и среда.** В исходных отчётах 02 и 03 — у каждого собственные 3/3 конфигурации JVM default/en_US/tr_TR на одной Debian/OpenJDK21.0.12.1, пять исполняемых входов восстановлены и сверены по Git blob/mode, README прочитан удалённо; clean clone блокирован DNS. У каждого собственный wrapper/Props: LC_ALL=C, явные file/stdout UTF-8, язык/страна en/US или tr/TR, native.encoding ANSI_X3.4-1968, System.out.charset и defaultCharset UTF-8. Это не системные локали разных ОС; свойство provider=null в отчёте 03 не означает отсутствия провайдеров. Отдельные inventory/Props/count/hash/cmp принадлежат соответствующим отчётам. Каждый runner exit0/stderr0, одинаковый marker 1 LF/72 bytes SHA-256 `26afdccc3f89bfa75dd8a442e00264f47f1a043b8a4c27e67173e94eb50f2b54`. Внутри неизменённого verify.sh одна javac release21/Xlint:all проверяет exit и stderr, не Werror/explicit encoding/compiler stdout; две JVM проверяются по exit/stderr и двум diff, затем trap/marker. Внутренних wc/hash нет; внешний подсчёт эталонов и SHA-256 отдельно. Полный фактический stdout после trap не сохранён, прямой replay не делали. G1 source сравнивается после исключения двух Theory comments у обоих исходников, у EnumProbe дополнительно учитываются import Locale и Locale.ROOT (намеренная B4b delta), оба fixtures точны. Старый Turkish E01 с status-paıd до B4b — исторический результат, не новый запуск старой версии. LiteralProbe/Repeat03 общий runner и старые полные suites не повторяли. [CI #46495311626](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46495311626) на исправленном HEAD `8a84c95f62975fa422d7912a71fd988c55af0f45` (testmerge `56f07232998b2f066aaff90d5a8c42e0403546f7`) — 34/34 success, E/C marker-only, 30+21 stdout observations двух JVM, не raw51 и не unit-тесты; временные probes и все inline в CI не компилируются. Исторический CI выше остаётся отдельным свидетельством.

**Оставшиеся границы.** Ни эти исходные и ограниченные повторные опыты, ни редакционное уточнение не означают новую полную проверку A/C/HTTP, clean clone/local Gradle/JUnit/all-inline, повтор всех G1 31/A17.1/A17.2, полный перебор compiler/modifier/DA/label/finally/primitive selectors, binary evolution/classloader/JPMS/JMM/bench/stress/serialization/cloning/reflective construction/other JDK/OS/native locale/preview/GUI/anchors/P2. Новых C-утверждений и tracked упражнений нет.
