# Сортированные коллекции Java 21: TreeMap и TreeSet

**Тема:** COL-SORTED. [План C3](../../docs/plans/COL-SORTED-HEAP.md). Предпосылки: [контракты](contracts.md), [хеш-коллекции](hash-collections.md), [равенство](../01-java-core/equality.md), [итераторы](iteration.md). Практика: [SortedHeapProbe](../../examples/collections/sorted-heap/README.md).

Сортированная карта полезна не только для вывода ключей в порядке возрастания. Например, если ключ — момент начала тарифа, то для произвольного момента можно найти ближайший предшествующий тариф без полного обхода. Хеш-карта решает другую задачу: поиск по равенству ключа, а не поиск соседей.

## Правила сравнения (CT-01, CT-02, CT-14)

`Comparable` задаёт естественный порядок через `compareTo`; `Comparator` позволяет передать внешний порядок. Важен знак результата, а не абсолютное значение. `TreeMap.comparator()` возвращает `null` при естественном порядке.

Для корректного `Comparator` необходимы три свойства. Здесь `a > b` означает `compare(a,b) > 0`, а не применение оператора Java к произвольным объектам:
- антисимметрия знака: `sign(compare(a,b)) = -sign(compare(b,a))`;
- транзитивность: если `a > b` и `b > c`, то `a > c`;
- согласованность нулевого сравнения: если `compare(a,b) == 0`, знаки `compare(a,c)` и `compare(b,c)` совпадают для любого допустимого `c`.

Симметрия исключений также обязательна: если compare(a,b) бросает исключение, то compare(b,a) тоже должен его бросать. Аналогичные правила действуют для `Comparable`. Согласованность с `equals` желательна, но не обязательна для самого `Comparator`.

~~~java
Comparator<Integer> broken = (a,b) -> a-b;
System.out.println(broken.compare(Integer.MAX_VALUE,-1)); // MIN_VALUE
System.out.println(broken.compare(-1,Integer.MAX_VALUE)); // MIN_VALUE
Comparator<Integer> safe = Integer::compare;
~~~

Переполнение `int` даёт отрицательный знак в обоих направлениях. Такой компаратор нельзя применять для корректной сортировки. `Integer.compare` сравнивает значения без вычитания. Для обратного порядка используйте reversed() или `Comparator`.reverseOrder(), а не опасное вычитание.

~~~java
record Person(String name, int id) {}
Comparator<Person> order = Comparator.comparing(Person::name)
    .thenComparingInt(Person::id);
~~~

`thenComparing` применяется только при нулевом сравнении по первому критерию. Разные объекты `Person` с одинаковыми `name` и `id` сравниваются как равные. `Comparator.nullsFirst(Comparator.naturalOrder())` позволяет сравнивать `null` с обычными значениями; `nullsLast` помещает его после них.

## Уникальность по сравнению, не по equals (CT-03, CT-04)

~~~java
var a = new java.math.BigDecimal("1.0");
var b = new java.math.BigDecimal("1.00");
System.out.println(a.equals(b)); // false: различный масштаб (scale)
System.out.println(a.compareTo(b)); // 0
System.out.println(new TreeSet<>(List.of(a,b)).size()); // 1
System.out.println(new HashSet<>(List.of(a,b)).size()); // 2
~~~

`TreeSet` считает элемент уже существующим при `compare==0`. `TreeMap` аналогично считает ключи эквивалентными и заменяет значение существующего отображения. Это определённое поведение сортированной структуры, однако при несогласованности порядка с `equals` она не соблюдает общий контракт Set/Map.

~~~java
var m = new TreeMap<String,Integer>(
    Comparator.comparingInt(String::length));
m.put("ab",1);
System.out.println(m.put("cd",67)); // 1
System.out.println(m.size()); // 1
System.out.println(m.get("xy")); // 67
~~~

Если задача требует отдельную запись для каждой строки, одного сравнения длин недостаточно: добавьте `thenComparing`(`Comparator`.naturalOrder()). Обратная ошибка — `equals` считает объекты равными, а компаратор различает их — также нарушает согласованность.

## Навигация (CT-05, CT-06)

`TreeMap` упорядочивает ключи, `TreeSet` — элементы. Это не порядок вставки `LinkedHashMap`. `TreeSet` не имеет метода get(`int`) (отрицательный пример N02); для выбора элемента по рангу стандартное API дерева не предоставляет индексной операции. Фабрики `TreeSet`.of нет.

Для ключей карты или элементов множества 10,20,30 в естественном порядке:

| Метод `NavigableMap` (ключ / запись) | Метод `NavigableSet` (элемент) | Отношение к 20 | Найденный ключ или элемент |
|---|---|---|---|
| `lowerKey` / `lowerEntry` | `lower` | ближайший строго меньший | 10 |
| `floorKey` / `floorEntry` | `floor` | ближайший меньший либо равный | 20 |
| `ceilingKey` / `ceilingEntry` | `ceiling` | ближайший больший либо равный | 20 |
| `higherKey` / `higherEntry` | `higher` | ближайший строго больший | 30 |

Отношения определяются действующим порядком сравнения, а не числовым смыслом ключа или элемента. Методы поиска соседей возвращают `null` при отсутствии результата. У карты с допустимым `null`-ключом это может быть неоднозначно: используйте entry-вариант, который возвращает `null` при отсутствии записи. У множества такого варианта нет: для компаратора `nullsFirst` и множества `{null, 67}` вызов `lower(67)` находит элемент `null`, а `lower(null)` не находит ничего. Чтобы различить эти ситуации, учитывайте `contains(null)` и отношение искомой границы к `null` по компаратору (при неизменном состоянии множества).

`firstKey/lastKey` и `TreeSet.first/last` на пустой структуре бросают `NoSuchElementException`. `firstEntry`/`lastEntry` и `pollFirstEntry/pollLastEntry` пустой карты возвращают `null`. `pollFirst/pollLast` удаляют и возвращают крайний элемент множества, а на пустом множестве возвращают `null` (если удаление поддерживается). При допустимом `null` результат извлечения тоже неоднозначен: в последовательном сценарии можно проверить пустоту перед удалением. Мутации — необязательные операции интерфейсов; изменяемый `TreeSet` поддерживает эти извлечения. Нормативные контракты: [NavigableMap](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/NavigableMap.html), [NavigableSet](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/NavigableSet.html).

## Диапазонные и обратные представления (CT-07, CT-08, CT-16)

~~~java
var m = new TreeMap<Integer,String>();
m.put(10,"a"); m.put(20,"b"); m.put(30,"c");
var range = m.subMap(10,true,30,false);
range.put(15,"middle");
System.out.println(m.get(15)); // middle
m.put(20,"changed");
System.out.println(range.get(20)); // changed
// range.put(30,"x"); // IllegalArgumentException
~~~

Карта и множество имеют одинаковые правила включения границ диапазона в действующем порядке сравнения.

| Карта / множество без флагов | Вариант с явными флагами | Границы |
|---|---|---|
| `headMap(to)` / `headSet(to)` | `headMap(to,false)` / `headSet(to,false)` | строго до `to` |
| `tailMap(from)` / `tailSet(from)` | `tailMap(from,true)` / `tailSet(from,true)` | начиная с `from` включительно |
| `subMap(from,to)` / `subSet(from,to)` | `subMap(from,true,to,false)` / `subSet(from,true,to,false)` | от `from` включительно до `to` исключительно |

У перегрузок с флагами `true` означает включение соответствующей границы, `false` — исключение. Возвращаемый тип перегрузок без флагов по интерфейсам — `SortedMap` или `SortedSet`; с флагами — `NavigableMap` или `NavigableSet`. Представление `TreeMap` связано с исходной картой: поддерживаются вставка и замена значения в диапазоне, удаление и `clear()` в пределах диапазона; изменения отражаются в обе стороны. Вставка вне диапазона вызывает `IllegalArgumentException`. Допустимый диапазон без элементов не является ошибкой. Если `from` следует после `to` по компаратору либо вложенное представление запрашивает границу вне разрешённого диапазона, создание представления может вызвать `IllegalArgumentException`.

Диапазонные представления `NavigableSet` также связаны с исходным множеством: поддерживаемые изменения отражаются в обе стороны, а операции изменения остаются необязательными согласно контракту исходного множества. В изменяемом `TreeSet` допустимый `add` добавляет элемент в исходное множество; добавление вне диапазона (включая исключённую границу) вызывает `IllegalArgumentException`, даже если элемент уже есть в исходном множестве. `remove` удаляет элемент из исходного множества в пределах представления, а `clear()` удаляет только элементы данного диапазона. Это не независимая копия и не фильтрация с молчаливым игнорированием недопустимой вставки.

~~~java
var set = new TreeSet<>(List.of(10, 20, 30));
System.out.println(List.of(set.lower(20), set.floor(20), set.ceiling(20), set.higher(20))); // [10, 20, 20, 30]
System.out.println(set.headSet(20) + ":" + set.tailSet(20)); // [10]:[20, 30]
System.out.println(set.subSet(10, 30)); // [10, 20]
var range = set.subSet(10, true, 30, false);
range.add(15);
set.add(25);
System.out.println(set + ":" + range); // [10, 15, 20, 25, 30]:[10, 15, 20, 25]
try { range.add(30); }
catch (IllegalArgumentException e) { System.out.println("range: IAE"); }
range.remove(20);
System.out.println(set); // [10, 15, 25, 30]
range.clear();
System.out.println(set); // [30]
~~~

Пустой допустимый диапазон `set.subSet(20,20)` и недопустимые границы `set.subSet(30,10)` при естественном порядке — разные случаи: первый возвращает пустое представление, второй вызывает `IllegalArgumentException`. Для вложенных представлений действуют границы внешнего. В закреплённом OpenJDK 21 (I) [TreeSet.java L324–378](https://github.com/openjdk/jdk21/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/util/TreeSet.java#L324-L378) создаёт такие представления на основе представлений внутренней карты, а [L398–447](https://github.com/openjdk/jdk21/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/util/TreeSet.java#L398-L447) делегирует навигацию карте. Это механизм I, а правила границ и связанности — A.

`descendingMap/descendingSet` и reversed() в Java 21 предоставляют обратный порядок и связанное представление. При использовании `descendingMap` границы задаются уже относительно обратного компаратора: descending.subMap(30,true,10,false) допустим для исходных возрастающих ключей 10..30. Для `TreeSet` с исходными элементами 10,20,30 аналогично: `descendingSet().lower(20)` возвращает 30, `higher(20)` — 10, а `subSet(30,true,10,false)` на обратном представлении содержит 30,20 в этом порядке. Эквивалентность по нулю сравнения при развороте не меняется.

`TreeMap.putFirst/putLast` и `TreeSet.addFirst/addLast` бросают `UnsupportedOperationException`: произвольное позиционирование противоречит порядку сравнения. Удаление первого/последнего элемента при этом поддерживается.

## Снимки записей и изменяемые ключи (CT-11, CT-12)

~~~java
var m = new TreeMap<Integer,String>();
m.put(1,"old");
var entry = m.firstEntry();
m.put(1,"new");
System.out.println(entry.getValue()); // old
// entry.setValue("x"); // UnsupportedOperationException
~~~

Навигационные записи `TreeMap` (`firstEntry`, `lastEntry`, `lowerEntry`, `floorEntry`, `ceilingEntry`, `higherEntry` и методы `pollFirstEntry`/`pollLastEntry`) представляют снимок отображения на момент получения и не поддерживают `setValue`: вызов приводит к `UnsupportedOperationException`. Это не глубокая копия ключа и значения. Запись из итератора `entrySet()` связана с картой только во время соответствующей итерации. После изменения карты её поведение не определено, кроме изменения через собственный поддерживаемый `setValue`; за пределами итерации нельзя полагаться на сохранение связи.

Если ключ — объект с изменяемым полем ранга `rank`, а сравнение опирается на `rank`, его положение в дереве рассчитано по старому значению. Изменение поля не уведомляет дерево. Нельзя обещать успешный `get/remove` или определённый результат обхода после нарушения инварианта. Предпочтительны неизменяемые ключи и стабильный компаратор. Если изменение неизбежно, сначала найдите нужное отображение при ещё корректном порядке, удалите его до изменения **реально хранимого ключа**, затем измените ключ и вставьте запись снова. Равенство по сравнению (`compare(a,b)==0`) может объединять разные экземпляры. Нельзя предполагать, что вызов `put` с эквивалентным новым ключом обязательно заменил сам объект ключа: в закреплённой реализации при совпадении обновляется значение существующего узла. Поэтому сначала установите, какой объект связан с записью.

~~~java
final class Ranked {
    int rank;
    Ranked(int rank) { this.rank = rank; }
}
var a = new Ranked(1);
var b = new Ranked(1);
var m = new TreeMap<Ranked, String>(Comparator.comparingInt(k -> k.rank));
m.put(a, "first");
m.put(b, "second"); // одна запись: сравнение равно нулю
var entry = m.firstEntry();
Ranked stored = entry.getKey();
String value = entry.getValue();
m.remove(stored); // пока порядок ещё корректен
stored.rank = 67;
m.put(stored, value);
~~~

Это иллюстрация последовательного сценария; при добавлении могут существовать другие ключи с новым эквивалентным рангом, и нужно заранее выбрать политику конфликта. Фрагмент отдельно не запускался. Если компаратор читает изменяемое внешнее состояние (например, режим сортировки или таблицу приоритетов), его изменение способно нарушить порядок сразу многих ключей, даже если сами ключи неизменяемы. Нужен стабильный порядок или перестроение структуры с новым компаратором. В многопоточной программе удаление, изменение, вставка и чтение должны быть согласованы общим протоколом; сортированность не гарантирует атомарности. Если инвариант уже нарушен, может требоваться перестроение из достоверных данных, а не попытка удалить запись с изменённым ключом.

## null и типы (CT-10, CT-18)

При естественном порядке попытка вставить ключ `null` в `TreeMap` или элемент `null` в `TreeSet` вызывает `NullPointerException`. Переданный компаратор может разрешить `null`; `TreeMap` может хранить значения `null` независимо от политики ключей.

~~~java
var set = new TreeSet<Integer>(
    Comparator.nullsFirst(Comparator.naturalOrder()));
set.add(null);
set.add(67);
System.out.println(set.first()); // null
~~~

Несовместимые ключи могут вызвать `ClassCastException` во время сравнения. Однако new `TreeMap`<Integer,String>().put("x","y") не компилируется (N01): generics обнаруживают ошибку раньше. Использование необобщённых типов (raw types) обходит часть проверок компилятора и не обеспечивает взаимную сравнимость; `ClassCastException` при несовместимом типе отличается от `NullPointerException` при запрещённом `null`.

## Стоимость и устройство дерева (CT-09, CT-13, CT-17)

Javadoc `TreeMap` гарантирует логарифмическую стоимость `containsKey/get/put/remove`, `TreeSet` — `add/remove/contains`. Цена одного сравнения не обязательно постоянна: сравнение длинных строк может потребовать обхода общего префикса. В модели стоимости сравнений O(log n) сравнений с ценой C дают O(C log n).

[TreeMap API Java 21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/TreeMap.html) прямо описывает реализацию на красно-чёрном дереве (A). Конкретные поля и операции балансировки рассматриваемой версии OpenJDK 21 (I) — следующий уровень детализации. Узлы хранят ключ, значение, ссылки `left/right/parent` и цвет. Поиск идёт налево или направо по сравнению; вставка сначала добавляет узел как в обычном дереве поиска. Затем повороты и перекрашивание восстанавливают баланс: красные узлы не имеют красных детей, а пути от узла до пустых листьев имеют одинаковое число чёрных узлов. Это ограничивает высоту O(log n). Поворот меняет локальные связи без изменения отсортированного порядка. `TreeSet` использует `NavigableMap` в качестве хранилища.

Конкретные повороты, цвет узлов и их размещение в памяти не являются обещанием API. Сериализация не гарантирует восстановления той же внутренней формы. Обход в порядке ключей определяется контрактом, механизм переходов по узлам — реализацией. Итераторы `TreeMap`/`TreeSet` обнаруживают несовместимые изменения по возможности; `ConcurrentModificationException` не обеспечивает синхронизацию.

## Выбор структуры (CT-15)

| Структура | Уникальность | Порядок | Типичная задача |
|---|---|---|---|
| `HashMap`/`HashSet` | `equals` и согласованный `hashCode` | не гарантирован | поиск точного соответствия, ожидаемо O(1) при хорошем хешировании |
| `TreeMap`/`TreeSet` | `compare==0` | порядок сравнения | соседи, диапазоны, логарифмические операции |
| `LinkedHashMap` | `equals`/`hashCode` | заданный порядок обхода | предсказуемый обход, в том числе порядок доступа при соответствующей настройке |

Стоимость, политика `null` и требования к изменяемости ключа отличаются. Для повторного извлечения наиболее приоритетного элемента с дубликатами см. [PriorityQueue](priority-queue.md).

Если необходим сортированный порядок при конкурентном доступе, см. списки с пропусками в [COL-CONCURRENT](concurrent.md). Выбор между хешированием, деревом и другими структурами с учётом нагрузки и методики измерений разобран в [COL-TRADEOFFS](tradeoffs.md).

## Вопросы для самопроверки

1. Почему вычитание в компараторе может нарушить антисимметрию знака?
2. Почему `TreeSet` и `HashSet` дают разные размеры для `BigDecimal` с разным масштабом?
3. Как отличаются `floorKey` и `lowerKey`, а также пустой и недопустимый диапазоны?
4. Почему изменение поля ключа после вставки не исправляет положение узла?
5. Чем навигационный снимок записи отличается от записи итератора?

## Источники и проверяемость

A — Java SE 21: [Comparable](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/Comparable.html), [Comparator](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Comparator.html), [TreeMap](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/TreeMap.html), [TreeSet](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/TreeSet.html), [NavigableMap](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/NavigableMap.html), [NavigableSet](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/NavigableSet.html), [Map.Entry](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Map.Entry.html), [BigDecimal](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/math/BigDecimal.html). I — [TreeMap.java](https://github.com/openjdk/jdk21/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/util/TreeMap.java), [TreeSet.java](https://github.com/openjdk/jdk21/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/util/TreeSet.java).

Матрица CT-01–18 размечена в заголовках. Интервью-источники C и их ограничения зафиксированы в принятом плане; повторная выборка приведена ниже. Практика роли 03 интегрирована: 51 строка вывода и N01/N02 по её локальному отчёту; [технический CI](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45364703998) успешен на `d95c974c88cfdc416bdcaf9ab9b7afac209d6bac`. [Интегрированный CI #45366063904](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45366063904) завершился успешно на прежнем HEAD `1618a4aa234a02b070092be87e2a90508ddb1fbe`. 51 строка — наблюдения одной программы, не 51 тест JUnit; N01/N02 компилировались отдельно и ожидаемо завершились ошибкой по отчёту 03. Новый SHA требует отдельной проверки CI. Отдельная компиляция всех фрагментов статьи, локальный запуск автором, GUI Obsidian и измерения — NOT RUN.


**Повторная C-выборка:** [teamlead](https://github.com/teamlead/java-interview-questions/blob/4c0784024412904625e1455189d3c05cba07bebf/README.md) — вопросы TreeSet/HashSet, null, TreeMap, Comparable, PriorityQueue; [in28minutes](https://github.com/in28minutes/JavaInterviewQuestionsAndAnswers/blob/master/src/main/java/com/in28minutes/java/collections/CollectionHierarchy.java) — выбор HashMap/TreeMap и HashSet/TreeSet; наличие декларации PriorityQueue не считается самостоятельным вопросом. [Chernyshov, фиксированная ревизия](https://github.com/ViacheslavChernyshov/java-interview-questions-and-answers/blob/597e08112ab6a57d6eac8e3c70c070da606dae73/eng/README.md) — вопросы 432, 434, 436, 437, 449, 450 о деревьях и сравнении. Исторический C4 GAP принятого G1 сохраняется; повторная выборка закрывает его для CT, но отдельный вопрос PriorityQueue у Chernyshov не подтверждён. Baeldung — источник первоначальной G1 выборки, повторно в данном проходе не прочитан. Новых обязательных вопросов вне CT/CP по прочитанным трём источникам не выявлено. C не доказывает корректность ответа или частоту вопросов. B — [dev.java Collections Framework](https://dev.java/learn/api/collections-framework/), объясняющий материал, не замена A21.

**Дополнение C-R (#419).** Роль 02 отдельно проверила новый фрагмент CT-06/CT-07 и контрасты обратного порядка, пустых/недопустимых границ и nullable-навигации во временном `SortedCR.java` (обёртка `main`, `import java.util.*`) на Debian OpenJDK/javac 21.0.12.1. Строгая компиляция `javac --release 21 -Xlint:all -Werror`, запуск и сравнение всех 16 строк stdout с эталоном — exit 0; stderr пуст. Исторический статус проверки прежних фрагментов не меняется; это отдельные однопоточные пробы, не полный runner/JUnit и не измерения. Адресные результаты — в отчёте C05 PR #420.
