# CORE-UTIL — Objects, Comparator, Arrays и представления коллекций в Java 21

**Практический вопрос.** Как сравнить два nullable значения, отсортировать записи по двум ключам, найти элемент массива и вернуть «неизменяемый список»? Подводные камни начинаются с различий: **null-safe ≠ deep**, **unmodifiable ≠ snapshot**, **компараторная эквивалентность ≠ equals**, а **binarySearch требует отсортированного входа**. Эти различия непосредственно меняют данные и результат программы.

Материал относится к **Java SE 21 без preview**. Ранее опубликованы [CORE-EQUALITY](equality.md), [CORE-ARRAYS](arrays.md), [CORE-IMMUTABLE](immutability.md), [CORE-FUNCTIONS](functions.md) и [CORE-EXCEPTIONS](exceptions.md); здесь их контракты сопоставляются на связных примерах. Это не замена отдельных подробных тем: [COL-SORTED](../02-collections/sorted.md), [CORE-I18N](internationalization.md) и [CORE-SERIAL](serialization.md).

**Нормативные источники A:** [Objects API21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Objects.html), [Comparator API21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Comparator.html), [Arrays API21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Arrays.html), [List API21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/List.html), [Collections API21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Collections.html), [TreeSet API21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/TreeSet.html), [JLS 21 §15](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html). Принятый план [CORE-REGEX-UTIL G1](../../docs/plans/CORE-REGEX-UTIL.md), §4–§7, содержит полную историческую `UtilProbe.java` (38 строк stdout) и восемь отдельных компиляционно-отрицательных исходников. **Матрица статьи:** UT-01–UT-29 = 29 P0, UT-30–UT-36 = 7 P1, UT-37–UT-41 = 5 P2. Это вопросы, а не количество JUnit-тестов.

**Историческая практика G2:** [UtilProbe.java](../../examples/core/regex-util/src/UtilProbe.java), [полный эталон вывода — 38 строк](../../examples/core/regex-util/util.expected.stdout) и [инструкция по запуску](../../examples/core/regex-util/README.md). В этом же комплекте [RegexProbe.java](../../examples/core/regex-util/src/RegexProbe.java) выводит 33 строки. Итого **71 строка стандартного вывода двух JVM, а не 71 JUnit-тест**. Исполнимые тела и эталоны перенесены из принятого G1 §6 без изменения логики, кроме одного комментария `// Theory:` перед каждым исходником. [Интегрированный CI #45164089936](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45164089936) завершился SUCCESS на проверенном редактором HEAD `804f4412ad5df1f081cb74e90602bef4fb3d3977`; результат относится к этому историческому HEAD, а не к новой проверке D-A23b.

**Исторические границы проверки:** восемь изолированных отрицательных компиляционных сценариев Util и шесть Regex проверены ролью 03 отдельно, **вне штатного CI**. Проверки не доказывают корректность произвольных компараторов, всех вариантов Unicode, других Java vendors или эффектов параллельной сортировки.

## 1. Objects: null, вложенные массивы и хеши (UT-01–UT-03)

`Objects.equals(a,b)` сначала проверяет тождество ссылок, затем обрабатывает `null`; для разных ссылок при ненулевом `a` вызывает его `equals(b)`. Если два разных `int[]` содержат те же элементы, обычный `equals` остаётся **identity**, так как массивы наследуют реализацию от `Object`. `Objects.deepEquals` умеет сравнивать массивы по элементам, но не отражает все поля произвольных POJO и не является универсальным алгоритмом обхода графов.

~~~java
import java.util.*;

int[] a = {67};
int[] b = {67};
System.out.println(Objects.equals(null, null)); // true
System.out.println(Objects.equals(a, b));       // false
System.out.println(Arrays.equals(a, b));        // true
System.out.println(Objects.deepEquals(a, b));   // true
Object[] left = {new int[]{67}};
Object[] right = {new int[]{67}};
System.out.println(Arrays.equals(left, right));     // false
System.out.println(Arrays.deepEquals(left, right)); // true
~~~

**Тонкость сигнатур:** `Arrays.deepEquals(Object[],Object[])` нельзя вызвать напрямую для двух `int[]` — это ошибка *javac*, а не `false`. Однако `Objects.deepEquals(int[],int[])` допустим, так как параметры типа `Object`, и в runtime он обнаружит массивы. Для циклических структур не объявляйте `deepEquals` универсальным безопасным обходчиком.

Обе операции Objects сначала учитывают тождество ссылок: для одной и той же ссылки, в том числе двух null, результат true; ровно один null даёт false. Для разных ненулевых объектов Objects.equals делегирует equals первого; deepEquals сравнивает массивы с учётом вида массива и вложенности, а для немассивных объектов опирается на equals. Два разных примитивных типа массивов, например int[] и long[] с числом 67, не становятся равными из-за численного совпадения. Для Arrays.deepEquals циклические ссылки массива на себя прямо или через другие массивы не имеют определённого результата по контракту; здесь циклы не запускались. Сравнение содержимого и поверхностные ссылки подробно разобраны в [CORE-ARRAYS](arrays.md).

`Objects.hashCode(obj)` возвращает 0 для null и `obj.hashCode()` для ненулевого объекта. `Objects.hash(values...)` вычисляет хеш **последовательности**, поэтому результаты могут различаться даже для одного элемента:

~~~java
System.out.println(Objects.hashCode(67)); // 67
System.out.println(Objects.hash(67));     // 98 = 31 * 1 + 67
System.out.println(Objects.toString(null, "missing")); // missing
~~~

У varargs различается отсутствующий массив аргументов и массив из одного null-элемента:

~~~java
System.out.println(Objects.hashCode(null));       // 0
System.out.println(Objects.hash((Object[]) null)); // 0
System.out.println(Objects.hash((Object) null));   // 31
~~~

Вторая запись передаёт null вместо всего Object[], третья — массив с одним элементом null, чей вклад равен нулю, но начальное значение хеша последовательности равно 1. В новой пробе Check фактически проверены эти 0:0:31, равные по содержимому и те же ссылки, разные примитивные типы массивов и null-границы.

`Objects.toString(obj,defaultValue)` возвращает *переданную* альтернативу при null; она сама может быть null. `String.valueOf((Object)null)`, напротив, даёт текст `"null"`. Ни один хеш не является уникальным persistent ID или криптографической гарантией; правила согласованности с equals — в [CORE-EQUALITY](equality.md).

## 2. requireNonNull и проверка полуинтервалов (UT-04–UT-07)

`requireNonNull(value)` возвращает ту же ссылку, если value ненулевое, или бросает `NullPointerException`. Перегрузка `requireNonNull(value, String)` использует сообщение, а `requireNonNull(value, Supplier<String>)` вызывает `Supplier.get()` **только при null**, позволяя не формировать дорогое диагностическое сообщение на успешном пути.

~~~java
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

var calls = new AtomicInteger();
String ok = Objects.requireNonNull("ready", () -> {
    calls.incrementAndGet();
    return "missing";
});
System.out.println(ok + ":" + calls.get()); // ready:0
try {
    Objects.requireNonNull(null, () -> {
        calls.incrementAndGet();
        return "missing";
    });
} catch (NullPointerException e) {
    System.out.println(e.getMessage() + ":" + calls.get()); // missing:1
}
~~~

Эта ленивость относится к **вызову Supplier**, а не к вычислению произвольных аргументов Java. `requireNonNullElse` и `requireNonNullElseGet` (UT-32) возвращают *запасное значение*, а не сообщение исключения.

Для ненулевого value обе перегрузки с сообщением возвращают исходную ссылку независимо от null в аргументе сообщения. Если value == null, NPE бросается и при null-строке, и при null supplier, и при supplier, возвращающем null; ненулевой supplier вызывается только на этом пути. В Check наблюдалось null-сообщение у всех трёх вариантов, но из этого не надо выводить переносимый текст исключения. Вызов requireNonNull("ok", null) неоднозначен между String и `Supplier<String>` на этапе компиляции (отдельная ошибка ref.ambiguous); явные приведения (String)null и (`Supplier<String>`)null выбирают перегрузку. Вызов фабрики supplier или вычисление String-выражения происходит до входа в метод, даже если сообщение не понадобится. Если аргумент вычисляется с исключением, вызов не начнётся. В Check factory/get при ненулевом значении = 1:0, после null value = 2:1. См. [CORE-ASSERT](assertions.md), §5.1–5.2, и [CORE-OPTIONAL](optional.md): поставщик сообщения, поставщик ненулевой альтернативы и допустимый nullable результат Optional — разные контракты.

Методы контроля границ проверяют **разные формы одного полуинтервала**: `checkIndex(index,length)` требует `0 ≤ index < length`; `checkFromToIndex(from,to,length)` — `0 ≤ from ≤ to ≤ length`; `checkFromIndexSize(from,size,length)` — неотрицательные from и size и размещение участка в пределах length. Для `[1,3)` size=2, а не 3. Неверные значения приводят к **runtime** `IndexOutOfBoundsException`.

~~~java
System.out.println(Objects.checkIndex(2, 3));             // 2
System.out.println(Objects.checkFromToIndex(1, 3, 3));    // 1
System.out.println(Objects.checkFromIndexSize(1, 2, 3));  // 1
try { Objects.checkIndex(3, 3); }
catch (IndexOutOfBoundsException ex) { System.out.println("outside"); }
~~~

Успех не даёт гарантии, что исходный контейнер потом не изменится конкурентно. А текст исключения не является переносимым API-протоколом.

Пустой полуинтервал [length,length) допустим для checkFromToIndex и checkFromIndexSize (size=0), но index==length не является допустимым индексом отдельного элемента. Отрицательные length, from, to или size нарушают соответствующие условия; в частности checkFromIndexSize должен отвергнуть диапазон, если математическая сумма from+size превосходит length, даже если машинное сложение переполнится. Для int и long есть отдельные перегрузки. В Check проверены возвращаемые 3/3L для пустого диапазона в конце длины 3, оба checkIndex(2,3), а также восемь точных IndexOutOfBoundsException, включая отрицательную длину/размер и (MAX_VALUE,1,MAX_VALUE) для int и long. Не заменяйте такую проверку на from+size <= length без защиты от переполнения; нет гарантии конкурентной неизменности.

## 3. Comparator: лексикографический порядок, reversed и null (UT-08–UT-12)

`Comparator.compare(a,b)` определяет знак отношения; результату не нужно равняться точно `-1/0/1`. `Comparator.comparing` извлекает первый ключ, `thenComparingInt` добавляет второй **только при эквивалентности первых**:

~~~java
import java.util.*;

record User(String name, int rank) {}
Comparator<User> byNameAndRank = Comparator.comparing(User::name)
        .thenComparingInt(User::rank);
var users = new ArrayList<>(List.of(
        new User("bob", 2), new User("anna", 3), new User("bob", 1)));
users.sort(byNameAndRank);
System.out.println(users);
// [User[name=anna, rank=3], User[name=bob, rank=1], User[name=bob, rank=2]]
~~~

`reversed()` разворачивает **всю готовую композицию**, а не лишь второй критерий. Поэтому `byNameAndRank.reversed()` меняет порядок и по name, и по rank. Если нужен обратный rank только при одинаковых именах, задайте для второго ключа отдельный reversed comparator.

`Comparator.nullsFirst(inner)` / `nullsLast(inner)` определяют порядок **самих null-элементов**. Это не то же самое, что `null` у **извлечённого ключа**: `Comparator.comparing(User::name)` без null-aware компаратора ключа при `name == null` может бросить NPE.

~~~java
Comparator<User> byNullableName = Comparator.comparing(
        User::name, Comparator.nullsLast(Comparator.naturalOrder()));
// Здесь nullsLast применён к строке-ключу, а не к User.
~~~

`nullsFirst(naturalOrder()).reversed()` ставит null **последним** вместе с разворотом порядка ненулевых значений. Тонкий, но нормативный случай `Comparator.nullsFirst(null)`: null меньше остальных, а **все ненулевые элементы эквивалентны** между собой, независимо от equals. Это особенно важно при использовании в сортированных множествах.

### 3.1 Разворот вторичного ключа и два уровня null

~~~java
Comparator<User> rank = Comparator.comparingInt(User::rank);
Comparator<User> secondaryOnly = Comparator.comparing(User::name)
        .thenComparing(rank.reversed());
User[] input = {new User("B", 1), new User("A", 1), new User("A", 67)};
Arrays.sort(input, secondaryOnly); // A67, A1, B1
Comparator<User> all = Comparator.comparing(User::name)
        .thenComparing(rank).reversed();
Arrays.sort(input, all); // B1, A67, A1
Comparator<User> safe = Comparator.nullsLast(
        Comparator.comparing(User::name, Comparator.nullsLast(Comparator.naturalOrder())));
~~~

Здесь A67 означает User("A",67). В первом порядке name возрастает, rank убывает только внутри равного name; во втором оба направления обратны. В safe наружная обёртка обрабатывает null вместо User, внутренняя — null вместо name существующей записи. Они независимы: только внутренняя обёртка не спасает от вызова User::name на null User. В Check оба порядка и оба исключения без соответствующей защиты проверены; safe ставит User с null name после обычного имени, а null User — после существующего User. Для сравнения текста по правилам языка нужен отдельный контракт Collator, не эти примеры.

## 4. Comparator-эквивалентность и TreeSet (UT-13, UT-14, UT-27)

`HashSet` использует `equals/hashCode`, `TreeSet` определяет принадлежность через `compare(a,b)==0` (либо `compareTo`). Если сравнение по регистронезависимому порядку считает `"A"` и `"a"` одинаковыми, а `String.equals` — нет, размеры множества отличаются.

~~~java
import java.util.*;
System.out.println(new HashSet<>(List.of("A", "a")).size()); // 2
var sorted = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
sorted.add("A");
sorted.add("a");
System.out.println(sorted.size()); // 1
~~~

Это не ошибка реализации дерева: у порядка и равенства **разные контракты**. Но comparator, несовместимый с equals, может нарушить общий ожидаемый Set semantics при сравнении с другими Set. Полный дизайн контрактов и сортированных структур выходит за границы статьи; [CORE-EQUALITY](equality.md) объясняет математический смысл и инженерные последствия. Для хеш-структур дополнительно доступен [COL-HASH](../02-collections/hash-collections.md): коллизии, поиск через `equals` и контракт стабильного ключа. Механизм сравнения, навигация и сложность операций сортированных структур подробно разобраны в [COL-SORTED](../02-collections/sorted.md).

Например, TreeSet с CASE_INSENSITIVE_ORDER принимает "A", отвергает добавление "a", но contains("a") возвращает true и remove("a") удаляет сохранённое "A". Если до удаления сравнить это множество с HashSet, содержащим только "a", получим:

~~~java
var tree = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
tree.add("A");
var hash = new HashSet<>(List.of("a"));
System.out.println(tree.equals(hash)); // true
System.out.println(hash.equals(tree)); // false
~~~

В первом направлении проверка принадлежности идёт по компаратору дерева; во втором — по equals/hashCode хеш-множества. В Check проверены обе операции equals, схлопывание добавления, contains и remove. Это конкретный контрпример симметрии общего Set-контракта при несогласованном с equals порядке, а не правило для всяких двух множеств. Согласованность с equals отличается от законов самого компаратора (§9).

## 5. Arrays.equals, deepEquals, mismatch и compare (UT-15–UT-18)

`Arrays.equals(int[],int[])` сравнивает элементы по позициям. Для `Object[]` обычный `Arrays.equals` обращается к equals элементов; вложенный `int[]` остаётся identity. `Arrays.deepEquals(Object[],Object[])` рекурсивно использует array-aware сравнение для массивных элементов — это **не клонирование** массива, не рефлексивное сравнение всех полей POJO и не универсальное сравнение произвольных циклов.

`Arrays.mismatch` возвращает **индекс первой разницы**; `-1` при совпадении, а при одинаковом префиксе массивов разной длины — длину короткого массива. `Arrays.compare` реализует **лексикографический порядок**; знак результата, а не его величина, содержит смысл порядка.

~~~java
import java.util.Arrays;
System.out.println(Arrays.mismatch(new int[]{1, 67}, new int[]{1, 68})); // 1
System.out.println(Arrays.mismatch(new int[]{1}, new int[]{1}));         // -1
System.out.println(Arrays.compare(new int[]{1, 67}, new int[]{1, 68}) < 0); // true
~~~

Эти overload зависят от типа массива: нельзя бездумно переносить сравнение `int[]` на `Integer[]` с nullable элементами, где применяются другие правила.

Для одинакового префикса сравнение длин решает порядок: compare(new int[]{67}, new int[]{67,1}) отрицателен. В compare(int[],int[]) и compare(T[],T[]) по естественному порядку null-массив меньше ненулевого, два null равны; у естественной ссылочной перегрузки null-элемент меньше ненулевого, два null-элемента равны. В compare(T[],T[],Comparator) для ссылок на массив действует та же внешняя политика, но порядок элементов задаёт ненулевой comparator: nullsLast ставит null-элемент после строки, naturalOrder при фактическом сравнении null со строкой даёт NPE. Это не политика sort с null comparator. Для byte[] compare использует знаковый порядок, compareUnsigned — диапазон 0–255: -1 как byte меньше 1, но unsigned 255 больше 1. Check получил -2 и 254 соответственно; переносим именно знак, не точную величину. Там же проверены общий префикс и перечисленные различия null (один null array и null element).

## 6. Arrays.sort и binarySearch: предусловие и формула (UT-19, UT-20, UT-28, UT-29)

`Arrays.sort(int[])` сортирует по примитивному порядку, `Arrays.sort(T[],Comparator)` — по переданному comparator. **Объектная сортировка стабильна согласно Arrays API**: элементы, эквивалентные по comparator, сохраняют взаимный порядок. Из этого **не следует** конкретный алгоритм реализации и не требуется понятие «identity стабильности» для примитивов.

~~~java
import java.util.*;
int[] numbers = {67, 1, 9};
Arrays.sort(numbers); // [1, 9, 67]
System.out.println(Arrays.binarySearch(numbers, 9)); // 1
System.out.println(Arrays.binarySearch(numbers, 8)); // -2
String[] words = {"bbb", "a", "cc"};
Arrays.sort(words, Comparator.comparingInt(String::length));
System.out.println(Arrays.toString(words)); // [a, cc, bbb]
~~~

Если ключ не найден, ответ равен **`-(insertionPoint)-1`** (здесь insertion point 1 даёт `-2`). Для hit возвращается один индекс равного элемента, но при нескольких равных конкретный выбор **не гарантирован**. Binary search требует, чтобы массив был **предварительно отсортирован совместимым порядком**. На неотсортированном входе результат API *undefined*: программа может успешно выполниться, но его нельзя интерпретировать как корректное доказательство наличия/отсутствия элемента. Это runtime предусловие, а не ограничение javac.

### 6.1 Диапазон, совпадение по порядку и вещественные числа

Отрицательный код декодируется как insertionPoint = -result-1 (или ~result), только если result < 0. В range-overload индексы абсолютные, не относительно fromIndex. Например:

~~~java
int[] s = {0, 10, 30, 67};
int r = Arrays.binarySearch(s, 1, 3, 20); // -3
int insertion = -r - 1;                   // 2, не 1
String[] desc = {"bbb", "AA", "x"};
Comparator<String> byLen = Comparator.comparingInt(String::length).reversed();
int hit = Arrays.binarySearch(desc, "zz", byLen); // 1: "AA", не equals("zz")
~~~

Участок [1,3) уже отсортирован, поэтому отдельный вызов sort не нужен. Для отсутствующего ключа точка вставки — индекс первого большего элемента в рассматриваемом порядке, либо конец участка; поиск не изменяет массив. Для нисходящего порядка ищем тем же компаратором, и hit означает compare==0, не обязательно equals. При дубликатах не обещан первый/последний индекс. Check проверил код -3, обе формулы декодирования, hit 1 и отсутствие более длинного слова с кодом -1.

Для float и double не переносите примитивный оператор == в Arrays.equals: NaN с NaN по этому API равны, +0.0 и -0.0 различаются; для == наоборот (NaN != NaN, нули равны). Arrays.sort(float[]/double[]) использует специальный полный порядок, в котором -0.0 предшествует +0.0, NaN находится после всех остальных чисел; Arrays.binarySearch использует соответствующую семантику (все NaN эквивалентны для поиска). Comparator.comparingDouble сравнивает извлечённые ключи как Double.compare. Check проверил конкретные float[] и double[]: после sort [-0.0, 0.0, 1.0, NaN], поиск -0.0/+0.0/NaN дал 0/1/3 в обоих массивах, сравнение Double ключей различило знаковые нули и NaN. Это не полный числовой аудит; [CORE-NUMBERS](numbers.md), [CORE-EQUALITY](equality.md).

### 6.2 Естественный порядок и устойчивость

В sort(Object[]) требуется естественная взаимная сравнимость элементов (Comparable); в sort(T[],Comparator) сравнимость определяется переданным компаратором, а null comparator означает естественный порядок. Несравнимые элементы могут вызвать ClassCastException. В Check обе natural-order перегрузки на двух обычных Object дали именно CCE; String[] с null comparator отсортирован как [A,B].

Стабильность нагляднее показать на различимых записях: при сравнении только по name массив A67,B1,A2 становится A67,A2,B1, не A2,A67,B1. Это гарантированное сохранение порядка двух равных по ключу записей; Check подтвердил конкретный пример. Стабильность не обещает алгоритм или время выполнения.

## 7. Arrays.asList: фиксированный размер и двусторонний backing (UT-21–UT-23)

`Arrays.asList(T... a)` возвращает **список фиксированного размера, связанный с исходным массивом**. Дополнительные примеры со связанным представлением, `subList` и независимой изменяемой копией есть в [COL-SEQUENTIAL](../02-collections/sequential.md). `set` меняет соответствующую ячейку исходного массива, а изменение массива видно в List. `add`/`remove`, изменяющие размер, бросают `UnsupportedOperationException`. Слова **fixed-size** и **unmodifiable** означают разные свойства.

~~~java
import java.util.*;
String[] source = {"A", "B"};
List<String> view = Arrays.asList(source);
view.set(0, "C");
System.out.println(Arrays.toString(source)); // [C, B]
source[1] = "D";
System.out.println(view); // [C, D]
try { view.add("E"); }
catch (UnsupportedOperationException e) { System.out.println("fixed-size"); }
~~~

`Arrays.asList(new int[]{1, 67})` — **`List<int[]>` размера 1**, а не `List<Integer>` размера 2, потому что `int[]` — один объект для generic varargs. Вызов `.add(67)` на таком списке **не компилируется** (ожидается `int[]`); это другой тип ошибки, чем `UnsupportedOperationException` от `add` на допустимом `List<String>` в runtime.

Ковариантность массива создаёт дополнительную проверку уже при записи:

~~~java
Object[] source = new String[]{"A", "B"};
List<Object> view = Arrays.asList(source);
view.set(0, "C"); // меняется массив
source[1] = null; // view.get(1) == null
// view.set(0, 67); // компилируется, но ArrayStoreException
List<Object> independent = new ArrayList<>(view);
independent.add(67); // размер копии меняется, исходный массив не меняет размер
~~~

Статический Object[] допускает Integer в сигнатуре `List<Object>`.set, но настоящий массив String[] проверяет тип при сохранении; null разрешён. В Check подтверждены обе стороны связи, точные ArrayStoreException и UOE при add, независимая изменяемая копия, а remove("absent") вернул false без исключения: операции, не меняющие размер, не обязаны бросать UOE.

Для примитивного массива один объект int[] передаётся в varargs ссылочного типа. Если нужны числа по одному, Arrays.stream(ints).boxed().toList() создаёт `List<Integer>` (если нужно изменять размер, оберните в ArrayList). Для ссылочного массива выбор типа определяет, передаётся он целиком или как массив varargs:

~~~java
String[] refs = {"A", "B"};
List<String> spread = Arrays.asList(refs);          // 2
List<String[]> single = Arrays.<String[]>asList(refs); // 1
List<String> ofSpread = List.of(refs);              // 2
List<String[]> ofSingle = List.<String[]>of(refs);  // 1
~~~

В Check все размеры и ссылки single проверены, boxed stream дал [1,67]. Отдельная компиляция попытки присвоить Arrays.asList(new int[]{67}) в `List<Integer>` отклонена по несовместимым границам типов. List.of(null) в отдельной пробе javac21 компилируется с предупреждением inexact.non-varargs.call (null как массив varargs) и при запуске даёт NPE; это не compiler-negative. Явные List.of((String[])null) и List.of((String)null) тоже дали NPE в Check, но в первом случае null — сам массив аргументов, во втором — один элемент. Не смешивайте эти причины; точный текст предупреждения/исключения не нормативен. См. [CORE-GENERICS](generics.md).

## 8. List.of, unmodifiable live view и shallow copyOf (UT-24–UT-26)

`List.of(...)` создаёт unmodifiable list, отвергает null и операции `set/add`. `Collections.unmodifiableList(backing)` — **живая read-only обёртка** над mutable backing: через обёртку нельзя менять, но внешние изменения backing доступны для чтения. `List.copyOf(backing)` — **structural snapshot**: внешние изменения структуры backing не появляются в возвращённом списке. API допускает повторное использование подходящего неизменяемого списка, поэтому утверждение «всегда создаётся новая ссылка» ложно.

~~~java
import java.util.*;
var backing = new ArrayList<>(List.of("A"));
List<String> live = Collections.unmodifiableList(backing);
List<String> snapshot = List.copyOf(backing);
backing.set(0, "B");
System.out.println(live);     // [B]
System.out.println(snapshot); // [A]
try { live.set(0, "X"); }
catch (UnsupportedOperationException e) { System.out.println("read-only"); }
~~~

**Shallow:** `List.copyOf` фиксирует ссылки на элементы, а не копирует их состояние. Если элемент mutable, состояние может измениться после получения списка:

~~~java
var mutable = new StringBuilder("A");
List<StringBuilder> snap = List.copyOf(List.of(mutable));
mutable.append("67");
System.out.println(snap.get(0)); // A67
~~~

Unmodifiable не означает глубоко неизменяемый. Это принцип владения ссылками, разобранный в [CORE-IMMUTABLE](immutability.md). `List.copyOf` и `List.of` не допускают `null` среди элементов. Систематическое сравнение представлений `Map.keySet()`/`entrySet()`, фабрик `List.of` и копий `List.copyOf` — в [COL-CONTRACTS](../02-collections/contracts.md).

Особенно важно скопировать именно живую обёртку: List.copyOf(Collections.unmodifiableList(backing)) не должна отражать последующие изменения backing. В Check после set и add к backing live=[B,C], snapshot=[A]. При copyOf уже подходящего неизменяемого factory-результата реализация может переиспользовать объект; идентичность не гарантирована и не нужна для контракта. Проверены равенство такого результата и NPE при copyOf списка с null-элементом, а также общий mutable StringBuilder, меняющийся через исходную ссылку. Структурная копия не копирует состояние элементов и не гарантирует атомарный снимок при конкурентных изменениях.

## 9. P1: расширенные контракты API (UT-30–UT-36)

**UT-30.** Arrays.parallelSort и parallelPrefix не гарантируют ускорение или фактическое участие нескольких потоков. parallelPrefix изменяет входной массив накопленными значениями, для допустимой операции требуется ассоциативность и отсутствие побочных эффектов. Check фактически получил [1,3,6] для {1,2,3} и Integer::sum. Вычитание не ассоциативно: (1-2)-3 != 1-(2-3), поэтому не надо требовать конкретного результата parallelPrefix с вычитанием. Неверная операция не запускалась. Для float/double округление может нарушать строгую ассоциативность, API прямо допускает отличие результата double prefix от последовательного вычисления. Микробенчмарк/JMM stress NOT RUN.

**UT-31.** Arrays.fill записывает одну и ту же ссылку в ячейки Object[], если передать один изменяемый объект. Arrays.setAll вызывает generator для индекса; если он создаёт новый объект при каждом вызове, ячейки могут хранить независимые объекты. Check проверил тождество ссылок после fill и разные StringBuilder после setAll. parallelSetAll может вычислять элементы параллельно. Если генератор бросает исключение, setAll передаёт исключение вызывающему, parallelSetAll бросает unchecked exception; состояние массива в обоих случаях неопределённо по API (часть записей могла измениться), это не транзакция с откатом. Такой сценарий не исполнялся. Ни глубокая копия, ни потокобезопасность генератора не гарантированы.

**UT-32.** Objects.requireNonNullElse и requireNonNullElseGet возвращают **ненулевой результат при нормальном завершении**, но требуют ненулевую альтернативу только тогда, когда основной объект null. Это не перегрузки, формирующие текст NullPointerException.

| Метод и аргументы | Основной объект non-null | Основной объект null |
|---|---|---|
| requireNonNullElse(obj, validFallback) | Исходный obj | validFallback |
| requireNonNullElse(obj, null) | Исходный obj | NPE |
| requireNonNullElseGet(obj, validSupplier), возвращающий non-null | Исходный obj, get не вызывается | Результат get |
| requireNonNullElseGet(obj, null) | Исходный obj | NPE |
| requireNonNullElseGet(obj, () -> null) | Исходный obj, get не вызывается | NPE |

Выражения аргументов вычисляются до метода: даже при ненулевом obj вызов requireNonNullElse(obj, fail()) может бросить исключение до выбора результата. Фабрика поставщика тоже выполняется заранее, только get откладывается. Check проверил identity исходного объекта, identity выбранной ненулевой альтернативы, ненулевой primary с null fallback/supplier и поставщиком null-результата (get пропущен), все три NPE при выбранном null, eager failure и исключение из выбранного supplier с тождеством FAIL. У поставщика сообщения requireNonNull null-результат может стать сообщением NPE; у Optional.orElseGet внешний null может быть нормальным результатом. Эти различия разобраны в §2 и связанных статьях.

**UT-33.** В §2 показаны условия int/long перегрузок Objects.checkIndex/checkFromToIndex/checkFromIndexSize. Учитывайте переполнение from+size; пустой участок в конце допустим, но неверная длина и отрицательный размер отвергаются. Check подтверждает эти конкретные границы; точные тексты исключений не переносимы.

**UT-34.** Comparator.comparingDouble использует семантику Double.compare: NaN и signed zero отличаются от примитивного ==, §6.1 содержит конкретный проверенный контраст. Locale-sensitive collation для естественного языка — отдельная тема `CORE-I18N`, здесь не проверена.

**UT-35.** Arrays.sort(Object[]) использует контракт естественного порядка Comparable; необязательное IllegalArgumentException относится к обнаруженному нарушению этого контракта. Arrays.sort(T[],Comparator) использует контракт переданного Comparator (null — естественный порядок); для этой перегрузки IAE необязателен при обнаружении нарушения компараторного контракта. Ни одна перегрузка не является гарантированным валидатором порядка. Три закона и проверенные контрпримеры ниже, §9.1.

**UT-36.** Arrays.copyOf и copyOfRange копируют внешний массив, ссылочные элементы остаются общими (shallow). copyOf обрезает до newLength либо дополняет значениями по умолчанию: 0 для int, null для ссылок. copyOfRange копирует [from,to), допускает to за длиной (дополнение), но from должен быть в [0,length], from>to даёт IAE, неверный from — AIOOBE. У двухаргументного copyOf и трёхаргументного copyOfRange ссылочных массивов тип результата во время исполнения совпадает с исходным runtime array type; overload с явным newType задаёт другой тип. В Check Object[] с фактическим String[] дал String[] после copyOf и copyOfRange, null в добавленной позиции при расширении, длину1 при обрезке, [B,null] для [1,3), [67,0] для int[]; отдельно проверены отрицательный/слишком большой from и from>to. Подробнее [CORE-ARRAYS](arrays.md).

### 9.1 Сравнение по законам, а не на удачу

Три требования к Comparator.compare для допустимых сравниваемых значений (sgn обозначает только знак):

- Симметрия знаков: sgn(compare(x,y)) == -sgn(compare(y,x)); если одно направление бросает исключение, другое тоже должно бросать.
- Транзитивность: compare(x,y)>0 и compare(y,z)>0 влекут compare(x,z)>0.
- Согласованность нулевой эквивалентности: compare(x,y)==0 влечёт одинаковый знак compare(x,z) и compare(y,z) для любого z.

Согласованность с equals — отдельное свойство, нужное, например, для общего Set-контракта (§4); сам Comparator допускает явно описанный порядок, несовместимый с equals, если три закона соблюдаются.

~~~java
Comparator<Integer> bad = (x,y) -> x - y;
Comparator<Integer> good = Integer::compare;
// bad.compare(Integer.MIN_VALUE,1) == 2147483647 (неверный знак)
// good.compare(Integer.MIN_VALUE,1) == -1
Comparator<Integer> inconsistent = (x,y) ->
        (x == 0 && y == 2 || x == 2 && y == 0) ? 0 : Integer.compare(x,y);
// compare(0,2)==0, compare(0,1)<0, compare(2,1)>0
~~~

У bad арифметика int переполняется; для MIN_VALUE и 0 оба направления дали отрицательное число, нарушая симметрию. У inconsistent объявленная эквивалентность 0 и 2 противоречит их отношению к 1. Check проверил эти конкретные знаки и значения; ошибочные компараторы не передавались сортировке. Ни отсутствие IAE, ни успешный результат на одном массиве не удостоверяют корректность компаратора. См. [CORE-OPERATORS](operators.md).

## 10. Ошибки Java-компиляции ≠ runtime failure

| Ситуация | Этап и механизм |
|---|---|
| `Arrays.deepEquals(int[],int[])` | Не существует такой перегрузки: `javac`-negative |
| `Arrays.binarySearch(int[],String)` | Неверный тип ключа: `javac`-negative |
| `Objects.checkIndex(1,"3")` | Неверный тип length: `javac`-negative |
| `Comparator<String> c = (a,b) -> a.length() < b.length()` | Lambda возвращает boolean вместо int: `javac`-negative |
| `Arrays.asList(new int[]{1,67}).add(67)` | `List<int[]>` не принимает int: `javac`-negative |
| `Comparator.nullsFirst("A")`, `Arrays.sort(List.of(2,1))`, `requireNonNull("X",()->67)` | Неверные сигнатуры/типы: `javac`-negative |
| `Objects.requireNonNull(null)`, неверный `checkIndex`, `List.of(null)` | Корректно компилируются (bare List.of(null) в новой пробе с предупреждением, см. §7); в runtime исключение |
| `Arrays.asList(new String[]{"A"}).add("B")` | Корректно компилируется; `UnsupportedOperationException` в runtime |
| `Arrays.binarySearch` на неотсортированном массиве | Корректно компилируется; API не определяет результат |

В [G1 §7](../../docs/plans/CORE-REGEX-UTIL.md) находятся **8 изолированных UT_N01–UT_N08** с проверенными содержательными категориями `compiler.err.*`. Исследовательская роль и отдельно роль 03 запускали их на OpenJDK21.0.12.1, **но не стандартный project CI**, и историческая роль 02 не заявляла отдельного прогона полного набора. Диагностические ключи — наблюдения конкретного javac, не вечная строка спецификации.

### 10.1 Вопросы для самостоятельной диагностики

Предположим, что массивы и ключи имеют именно указанные типы, сортировки получают описанный порядок и нет конкурентных изменений. Предскажите ответы, прежде чем раскрыть разбор.

1. В sorted={0,10,30,67} ищем 20 на [1,3): какой код и абсолютная точка вставки?
2. Почему comparator (x,y)->x-y неправилен для MIN_VALUE и 1? Исправит ли проверка исключения sort эту проблему?
3. В массиве A67,B1,A2 сравниваем только name: как изменится порядок при стабильной сортировке?
4. Созданы asList(array), unmodifiableList(view) и List.copyOf(view) из массива {"A","B"}. После array[0]="C" что увидим? Можно ли заменить элемент через view, изменить размер или гарантировать глубокую неизменяемость?
5. При сравнении User с nullable name и nullable самими User достаточно ли nullsLast вокруг компаратора ключа?

> [!note]- Ответы
> 1. -3, точка вставки 2: range-overload возвращает абсолютный индекс; ~(-3)=2.
> 2. Переполнение int даёт положительный знак 2147483647; Integer.compare даёт отрицательный. Сортировка не обязана обнаружить нарушение, см. §9.1.
> 3. A67,A2,B1: различимые записи A сохраняют взаимный исходный порядок.
> 4. View и живая обёртка видят C,B, структурная копия A,B. set через view допустим в пределах типа массива, изменение размера нет; копия поверхностная.
> 5. Нет: отдельно требуется наружная обёртка для null User и внутренняя для null name. Извлечение ключа нельзя выполнять на null User.

Это разобранные задачи на предсказание, а не новые исполняемые тесты или статистика встречаемости вопросов.

## 11. Адресная матрица 29 P0 / 7 P1 / 5 P2

**UT01–UT38 stdout** — помеченные наблюдения исторически выполненного [G1 §6.2](../../docs/plans/CORE-REGEX-UTIL.md), не 38 JUnit-тестов. Знак § ниже обозначает **раздел учебной статьи**, а не номер теста.

| ID | Где дан механизм / граница |
|---|---|
| UT-01 | § 1: Objects.equals/deepEquals, null и массив; same reference/null, mixed array types, cycle boundary |
| UT-02 | § 1: hashCode vs hash(varargs); null array vs single null 0:31 |
| UT-03 | § 1: Objects.toString fallback |
| UT-04 | § 2: requireNonNull сообщение |
| UT-05 | § 2: `Supplier<String>` ленив; nullable message/supplier, eager factory, ambiguous null |
| UT-06 | § 2: checkIndex |
| UT-07 | § 2: checkFromToIndex vs checkFromIndexSize; empty terminal range, int overflow |
| UT-08 | § 3: comparing/thenComparingInt |
| UT-09 | § 3: reversed всей композиции; reverse secondary only vs all |
| UT-10 | § 3: nullsFirst/nullsLast |
| UT-11 | § 3: reverse и null-order |
| UT-12 | § 3: null key в extractor; two null layers |
| UT-13 | § 4: comparator не согласован с equals; equivalence/contains/remove and Set contract |
| UT-14 | § 3–4: Comparator.nullsFirst(null) |
| UT-15 | § 5: Arrays.equals примитивных; float/double equality NaN/signed zero |
| UT-16 | § 1,5: Arrays.deepEquals вложенных |
| UT-17 | § 5: mismatch и индекс |
| UT-18 | § 5: compare лексикографический; prefix/null policies/signed vs unsigned |
| UT-19 | § 6: sort примитивов; floating sort/search order |
| UT-20 | § 6: binarySearch, insertion point; decode and absolute range, comparator hit |
| UT-21 | § 7: backed Arrays.asList aliasing; runtime array type/ArrayStoreException |
| UT-22 | § 7: fixed-size/UOE; actual resizing vs no-op, independent copy |
| UT-23 | § 7,10: int[] varargs → `List<int[]>`; primitive vs reference spread/single, warning vs NPE |
| UT-24 | § 8: List.of null/unmodifiable |
| UT-25 | § 8: unmodifiable live vs copyOf snapshot; copyOf live wrapper, reuse and null |
| UT-26 | § 8: shallow copyOf и mutable item |
| UT-27 | § 4: HashSet vs TreeSet; specific asymmetric equals |
| UT-28 | § 6: sort(T[],Comparator); natural/null comparator and CCE |
| UT-29 | § 6: object stable sort API vs primitive; stable A67,A2,B1 |
| UT-30 | § 9 P1: parallelSort NOT RUN, parallelPrefix bounded; valid sum, associativity and float caveat (only narrow prefix run) |
| UT-31 | § 9 P1: fill/setAll aliasing; fresh generator and exceptional state contract |
| UT-32 | § 9 P1: requireNonNullElse/ElseGet; conditional nonnull result, three selected-null NPE |
| UT-33 | § 9 P1: check* long overloads; int/long overflow and terminal empty range |
| UT-34 | § 9 P1: comparingDouble, NaN/signed zero/locale; bounded Double.compare trace |
| UT-35 | § 9 P1: comparator violations и conditional IAE; exact overloads, three laws and counterexamples |
| UT-36 | § 9 P1 + [CORE-ARRAYS](arrays.md): shallow copyOf; pad/truncate/range/runtime type |
| UT-37 | P2: parallel sorting JMM/performance **NOT RUN** |
| UT-38 | P2: JDK сортировочные алгоритмы/vendor optimizations **NOT RUN** |
| UT-39 | P2: полный `COL-SORTED` **NOT RUN** |
| UT-40 | P2: `CORE-I18N`/Collator/locale sorting **NOT RUN** |
| UT-41 | P2: `CORE-SERIAL`/deep copy циклических графов **NOT RUN** |

## 12. Первоисточники, реальные вопросы C и границы доказанного

**A — спецификация и API:** [Objects](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Objects.html), [Comparator](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Comparator.html), [Arrays](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Arrays.html), [Collections](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Collections.html), [List](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/List.html), [TreeSet](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/TreeSet.html). Нормативные гарантии отделены от данных конкретного Java21 запуска и от бизнес-политик сортировки.

**C — реально существующие интервью-формулировки:** [Q-HRUDAY](https://github.com/Hruday-Boppa/Core-Java-Interview-Questions-List/blob/main/README.md) содержит вопросы `Arrays.sort/binarySearch/asList` и `Comparator/Comparable`; [Q-CHERNYSHOV](https://github.com/ViacheslavChernyshov/java-interview-questions-and-answers/blob/master/eng/README.md) — вопросы про `Collections.unmodifiableList` и естественный порядок. Эти банки подтверждают **общие направления вопросов**, а не точные UT-02/UT-07/UT-14 и не частоту на реальных собеседованиях. Для `Objects.deepEquals`, `Comparator.nullsFirst(null)` и `Arrays.mismatch` точные независимые C-вопросы не подтверждены (**C GAP**): в статье они есть ради корректного объяснения API.

В историческом аудите [A23.2, §4](../../docs/audits/java-core-full-2026-11-24/A23.2-CORE-UTIL.md) дополнительно прочитаны PoolString Q44 (asList vs List.of) и LearnFrenzy Q2/Q5 (фиксированный размер и изменения backing живой обёртки). Они расширяют перечень формулировок для самопроверки, но не подтверждают статистику или вопросы конкретных работодателей. При повторном обращении в [A23.3, §4](../../docs/audits/java-core-full-2026-11-24/A23.3-REGEX-UTIL.md) полные страницы не были доступны; это историческое свидетельство, не новая проверка в D-A23b. Узкие C GAP из предыдущего абзаца остаются; контракты API устанавливаются источниками A, а не банками вопросов.

**Хронология CI для запускаемых примеров:** [технический #45162628699](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45162628699) — SUCCESS на `802a964becbd0933418ec20d61f35e83f0b77749`; [первый интегрированный #45163840909](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45163840909) — SUCCESS на `eb66aaf3baa21f2ed2eaee046622ab51389b09cc`; [интегрированный #45164089936](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45164089936) — SUCCESS на `804f4412ad5df1f081cb74e90602bef4fb3d3977`. В этих прогонах выполнялись общая сборка и положительная проверка двух Java 21 программ: одна чистая компиляция, две отдельные JVM, два полных сравнения stdout и проверка SHA-256. **Успех относится к конкретному SHA**: после редакционных изменений требуется новый CI, его результат фиксируется в PR. Отрицательные компиляционные сценарии G1 §7 в обычный workflow не входят.

**Положительная историческая G1-проверка:** Debian OpenJDK 21.0.12.1, полный `UtilProbe.java` и stdout UT01–UT38 (38 строк), SHA-256 `57cff41cdf848efe2a0092c3fe938efd91e1a3f537adc1213327609253eddbb7`. Совместно с RegexProbe — 33+38=**71 stdout-строка из двух JVM, не JUnit-тесты**. Роль 03 независимо подтвердила полные source SHA, выводы и три fresh-temp повтора [в Issue #196](https://github.com/Melchiorius/backend-interview-labs/issues/196#issuecomment-7098732530), а также 14 отдельных javac-negatives (6 RG+8 UT). **Это локальный G1 evidence, не committed G2 CI**.

**Исторические NOT RUN:** отдельная компиляция всех inline-фрагментов статьи, 8 UT-negatives в штатном CI, другие JDK/OS/vendors, timing/performance и stress, parallel sorting/JMM, гипотетические comparator failures, DB/SERIAL/I18N и locale-sensitive Collator, альтернативные сортировочные алгоритмы, P2, Obsidian/IntelliJ GUI, HTTP/anchors. Реестры [COVERAGE](../../docs/COVERAGE.md) и [CURRICULUM](../../docs/CURRICULUM.md) отражают отдельно принятую степень покрытия, не результаты одного опыта.

**Фактическая проверка D-A23b (02).** [Полное приложение с временными исходниками, командами, stdout, диагностикой и хешами](https://github.com/Melchiorius/backend-interview-labs/issues/393#issuecomment-7256688502). Debian OpenJDK 21.0.12.1; отдельный временный Check.java 33 LF/10638 байт. Строгая компиляция javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics и отдельная JVM exit 0, compiler stdout/stderr и JVM stderr пусты. 16 групповых меток / 510 байт — наблюдения после машинных проверок, не число тестов. Помощник caught исполняет только задачу; ok/expect проверяют вне catch, ошибка проверки — собственный Bad, намеренно отсутствующий AssertionError отвергнут. Точные классы исключений и тождество собственного FAIL проверены там, где передан ожидаемый объект. Контрасты §§1–9 включают обе исправленные ошибки UT-32/35. Две отдельные отрицательные компиляции без Werror exit 1/stdout0: ref.ambiguous (bare null requireNonNull) и prob.found.req/incompatible.bounds (primitive varargs). Отдельный List.of(null) дал exit 0/stdout0 и compiler.warn.inexact.non-varargs.call, затем JVM exit 1 с NPE по прочитанному stderr; это не третий отрицательный javac. Диагностические ключи прочитаны вручную. Исторические14 (6 RG+8 UT), ранее повторённые RG, эти две ошибки и отдельное предупреждение, штатные24 expected-rejection — разные области, не суммируются.

Роль 02 восстановила шесть точных файлов общего Regex/Util пакета (пять execution inputs и README; не clean clone), сверила Git blob/mode до и после, cmp инвентарей exit0. Три окончательных запуска неизменённого bash verify.sh при LC_ALL=C.UTF-8, снятых JAVA_TOOL_OPTIONS/JDK_JAVA_OPTIONS/_JAVA_OPTIONS и временной PATH-обёртке java (один абсолютный JDK, -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8, для en_US/tr_TR дополнительно language/country) завершились exit0, внешний stderr пуст; marker1 строка/106 байт, cmp между режимами exit0. Отдельный Props в той же конфигурации измерил Locale:language:country:file.encoding:stdout.encoding:defaultCharset: default en:en:null:UTF-8:UTF-8:UTF-8, en_US en_US:en:US:UTF-8:UTF-8:UTF-8, tr_TR tr_TR:tr:TR:UTF-8:UTF-8:UTF-8. Default не имеет overrides языка/страны; это три режима JVM одной ОС, не нативные OS locales. Предварительный default имел stdout.encoding ANSI_X3.4-1968, поэтому явное UTF-8 задано в финальном wrapper и все три запуска повторены. Внутри runner один javac --release21 -encoding UTF-8 -Xlint:all (exit/stderr, не -Werror), две JVM -Dfile.encoding=UTF-8, проверки exit/stderr, два diff -u, counts33/38 и SHA-256 actual/fixture против G1, trap и один marker. Инвентарь, cmp marker и Props — внешние проверки. Сами 71 строки не печатаются runner и не сохраняются после trap; отдельный replay не выполнялся. 71 наблюдение двух JVM — не 71 тест. Исторические режимы D-A23a относятся к принятым RG, не новое принятие Regex.

**Независимая практическая проверка D-A23b (03).** На Debian OpenJDK 21.0.12.1 роль 03 использовала собственные временные `Probe.java` (33 строки LF / 7508 байт, SHA-256 `adb3830a21bf564fdc9a23c9e35470bfb2c095a2f1a0e59a52524a307943ce98`) и `Extra.java` (21 строка LF / 5589 байт, SHA-256 `5edf67fc1fac1e81b81f3b0e816b0f154c412857d4fc6d9f2ed8690734353bdf`), а не Check автора. Две отдельные строгие компиляции `javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics` и две JVM завершились с кодом 0; stdout/stderr компилятора и stderr JVM пусты. Получены 11 групповых меток / 379 байт и 6 / 218 соответственно, не число тестов. capture/catchTask захватывают только проверяемую операцию; точный класс и тождество исключения проверяются вне catch, собственный Bad в обеих программах отвергает намеренно отсутствующий AssertionError. Объекты FAIL принадлежат этим пробам (IllegalStateException в Probe, IllegalArgumentException в Extra), не Check роли 02. Предварительная компиляция Probe с `Arrays.<Object>asList(strings)` дала предупреждение под Werror, предварительный запуск без class-файла — class-not-found; после явного приведения `(Object[])strings` итоговая строгая компиляция и запуск успешны. Это исправление временной пробы, не дефект статьи или runner. Источник — [отчёт независимой проверки 03](https://github.com/Melchiorius/backend-interview-labs/pull/394#issuecomment-7257079968).

Для UT-32 роль 03 подтвердила тождество исходной и выбранной запасной ссылок, счётчики factory/get 1:0 → 2:1, три точных NPE при выбранном null, пропуск поставщиков, которые бросили бы исключение или вернули null, при ненулевом основном объекте. Проверены исключение при вычислении аргумента до вызова метода и распространение собственного FAIL из выбранного поставщика; поставщик сообщения проверен отдельно. Для UT-35 подтверждены естественный порядок, явный компаратор, null comparator, CCE обеих natural-order перегрузок, устойчивость различимых равных по ключу записей, переполнение вычитания и нарушение симметрии знаков и согласованности нулевой эквивалентности. Дополнительный контрпример Probe — циклический компаратор с compare(0,1)<0, compare(1,2)<0 и compare(0,2)>0: нарушена транзитивность на конкретных 0/1/2. Это самостоятельная проверка 03, не опыт 02. Ни один неверный компаратор не передавался sort, гарантированное обнаружение нарушения через IAE не проверялось и не следует из контракта.

В Probe/Extra также проверены N16–28: тождество ссылок, null и разные типы примитивных массивов, hash 0:0:31; nullable сообщение и поставщик, вычисление аргумента, пустые/отрицательные диапазоны и переполнение int/long; разворот вторичного ключа и обоих ключей, два уровня null, схлопывание/contains/remove эквивалентного ключа и конкретная асимметрия TreeSet(a).equals(HashSet(A)) true, обратное направление false (регистры противоположны примеру 02). Проверены разные битовые представления NaN, знаковые нули, float/double sort/search и comparingDouble, знаковое и беззнаковое сравнение байтов, префикс и null в естественном сравнении массивов. Полный набор перегрузок compare с компаратором роль 03 не повторяла; для конкретного comparator-specific контраста в §5 имеется отдельное свидетельство 02. Проверены абсолютные коды поиска -4 → 3 и -3 → 2, нисходящий порядок, совпадение по компаратору без equals; двусторонняя связь списка и массива, тип массива при записи, UOE при добавлении элемента, возврат false без исключения при remove отсутствующего элемента, независимая копия, явные single/spread для ссылочных массивов и boxing примитивов. Подтверждены структурная копия живой обёртки, общий изменяемый элемент и отказ при null. Законный parallelPrefix с Integer::sum на {1,2,3,4} дал [1,3,6,10] (у 02 — [1,3,6]); проверены общие ссылки после fill и новые после setAll, поверхностное копирование, дополнение, обрезка, границы и runtime type, включая явный newType. Для N32 проверены предпосылки вопросов §10.1, а не новая исполняемая задача в репозитории.

Два самостоятельных изолированных отрицательных исходника 03 компилировались с `javac --release 21 -encoding UTF-8 -Xlint:all -XDrawDiagnostics T.java` без Werror, каждый дал exit 1 и пустой stdout, JVM не запускалась. Диагностические ключи ref.ambiguous и prob.found.req/incompatible.bounds прочитаны вручную. Отдельный `List.of(null)` дал compiler.warn.inexact.non-varargs.call при exit 0 и пустом stdout, затем JVM завершилась с кодом 1 и пустым stdout, в stderr прочитан NPE. Это не третий отрицательный javac. Исторические 14 случаев (6 RG + 8 UT), прежние RG-повторы, две ошибки и предупреждение роли 02, две ошибки и предупреждение роли 03 и 24 маркера штатного CI — разные области, не суммируются.

Роль 03 восстановила пять точных входов runner и README (не клон); один неверный символ локального переноса README исправлен до совпадения Git blob и финальных запусков, без изменения репозитория. Инвентари Git blob/mode до и после совпали по cmp, `bash -n verify.sh` дал exit 0. Три финальных запуска неизменённого runner выполнены при LC_ALL=C, снятых JAVA_TOOL_OPTIONS/JDK_JAVA_OPTIONS/_JAVA_OPTIONS и временных PATH-обёртках на один абсолютный JDK с явными file.encoding/stdout.encoding UTF-8; в en_US/tr_TR дополнительно заданы язык и страна. Отдельная программа Props измерила Locale|language|country: default en_US|en|US, en_US en_US|en|US, tr_TR tr_TR|tr|TR; defaultCharset, file.encoding и stdout.encoding во всех режимах UTF-8. Default без переопределения языка и страны (у 02 при LC_ALL=C.UTF-8 — en:en:null); это режимы одной JVM-среды, не матрица нативных локалей ОС. Все три запуска exit 0, внешний stderr пуст, маркер 1 строка / 106 байт, cmp между режимами exit 0. Внешние Props, инвентари и сравнение маркеров отделены от внутренних проверок runner: одна компиляция `javac --release 21 -encoding UTF-8 -Xlint:all` (exit/stderr, не Werror), две JVM с явным file.encoding, exit/stderr, два diff -u, числа строк 33/38, SHA-256 actual/fixture относительно G1, trap и один маркер. Фактический stdout программ после trap не сохранялся, отдельного повторного запуска для его получения не было. Роль 03 также самостоятельно сверила четыре исторических блока G1 §6.1/6.2: оба исходника после удаления ровно первого комментария Theory и оба эталона stdout совпали дословно. 71 наблюдение за запуск — не тесты и не 71 строка в логе CI; повторная проверка общего runner не означает повторную приёмку Regex.

Следующий блок NOT RUN сохраняет границы авторской проверки 02. Роль 03 также не выполняла чистый клон, полный локальный Gradle/JUnit, компиляцию всех inline-фрагментов, весь исторический набор 14 отрицательных исходников, полный набор перегрузок, полный числовой аудит или fuzzing компараторов, циклические deep arrays, неверный prefix или сортировку с неверным компаратором, исключительное состояние генератора (описано нормативно), исследования parallel/JMM/производительности/ReDoS/serialization/DB/Collator, другие JDK/ОС/нативные локали, GUI/HTTP/anchors или новое исследование источников C. Независимые точечные проверки не подменяют эти исследования, не выполнялись в штатном CI и не повышают статус P2. При данной редактуре новые эксперименты не проводились.

**NOT RUN в D-A23b:** полный локальный clone/Gradle/JUnit, все inline snippets, полный исторический набор14, циклический deepEquals, некорректный parallelPrefix, намеренный comparator sort failure, exceptional state генератора (нормативная граница, не trace), full numeric/comparator fuzzing/parallel/JMM/performance/ReDoS, serialization/DB/Collator, другие JDK/OS/native locale matrix, P2, Obsidian/IDE GUI, HTTP/anchors. Новых tracked runnable/fixture нет; статусы требований не повышены автором.

**Локализованная сортировка и сравнительные контракты:** [CORE-I18N](internationalization.md) объясняет, почему `Collator`/Locale-порядок — отдельная P1-тема относительно обычных `Comparator`, `String.compareTo` и структуры `TreeSet`.
