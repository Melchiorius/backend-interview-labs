# CORE-CONTROL — как выполняется программа: условия, циклы и switch (Java 21)

**Главный вопрос:** какой оператор Java выполняется следующим, сколько раз вычисляется условие, что прекращают `break` и `continue`, и чем `switch statement` отличается от `switch expression`? Это связная теория **Java SE 21 без preview**, не список операторов и их полного precedence. Общее устройство [типов и переменных](types.md), [исключений](exceptions.md), [enum](enums.md) полезно знать заранее. Углублённый pattern matching, `when`, record deconstruction, exhaustiveness и dominance — самостоятельная [CORE-PATTERNS](patterns.md), здесь лишь минимально необходимая граница.

Для точных правил приоритета, побочных эффектов и булевых `&`/`|` в выражениях см. [CORE-OPERATORS](operators.md); для структуры файлов, простых/квалифицированных имён и локальной области видимости — [CORE-SYNTAX](syntax.md). Здесь рассматривается, какой оператор управления потоком выполняется дальше, а не полный каталог арифметических операций.

**Основание:** [принятый G1 CORE-ENUMS + CORE-CONTROL](../../docs/plans/CORE-ENUMS-CONTROL.md), Issue [#146](https://github.com/Melchiorius/backend-interview-labs/issues/146), матрица **C-01–C-29 = 19 P0 / 6 P1 / 4 P2**. Норма: JLS Java21 [§14 statements](https://docs.oracle.com/javase/specs/jls/se21/html/jls-14.html), [§15.28 switch expressions](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.28), [§16 definite assignment](https://docs.oracle.com/javase/specs/jls/se21/html/jls-16.html), [§14.22 reachability](https://docs.oracle.com/javase/specs/jls/se21/html/jls-14.html#jls-14.22). Отдельные snippets не считаются проверенными проектной CI лишь потому, что их аналоги есть в исследовательском G1.

## 1. if/else и dangling else: важен синтаксис, а не отступ (C-01)

Условие `if` должно иметь тип boolean или Boolean с соответствующим unboxing; числовое `67` не является истинным значением, как в некоторых других языках. Проверка выполняется перед соответствующей ветвью. При `if (condition) A else B` выполняется **ровно одна** из ветвей, если условие вычислено нормально. Если выражение бросит исключение, ни одна ветвь не начнётся.

При `Boolean b = null; if (b) ...` происходит unboxing **до выбора ветви**, поэтому возникает NPE, а не выполнение else как при primitive false. В Probe проверен точный класс исключения; `Boolean.FALSE` при распаковке даёт false. См. [CORE-TYPES](types.md). Здесь Probe.java и Extra.java — временные самостоятельные программы 02, не опубликованные EnumProbe/ControlProbe и не отдельная сборка встроенных фрагментов; [отчёт 02 с исходниками и командами](https://github.com/Melchiorius/backend-interview-labs/issues/403#issuecomment-7288859706) относится к исходному HEAD `4040849868ad856a954647f13c0b1344b9630c51`.

~~~java
class DanglingElseDemo {
    static String choose(boolean outer, boolean inner) {
        String result = "none";
        if (outer)
            if (inner) result = "inner-true";
            else result = "inner-false";
        return result;
    }
    public static void main(String[] args) {
        System.out.println(choose(false, true)); // none
        System.out.println(choose(true, false)); // inner-false
    }
}
~~~

**Разбор:** `else` относится к ближайшему предшествующему `if`, у которого ещё нет `else`. При outer=false весь внутренний оператор пропускается; при outer=true/inner=false исполняется внутренняя else-ветвь. Отступы не меняют дерево разбора. Чтобы привязать `else` к внешнему if, сделайте границы очевидными фигурными скобками.

~~~java
class ExplicitBracesDemo {
    static String choose(boolean outer, boolean inner) {
        if (outer) {
            if (inner) return "both";
        } else {
            return "outer-false";
        }
        return "other";
    }
}
~~~

На собеседовании полезно сначала мысленно восстановить вложенную структуру, а потом говорить о выполнении. Иначе ответ «outer=false значит inner-false» возникнет из неверного предположения о принадлежности `else`.

## 2. while и do-while: ноль итераций или хотя бы одна (C-02)

`while (test) body` проверяет test **до** каждой итерации. Если test изначально false, тело не исполняется вообще. `do body while (test);` входит в тело до первой проверки test независимо от того, как тело затем завершится; при break/return/exception до условия можно вообще не дойти. Continue с целью этого do-while ведёт к проверке test, а не непосредственно к следующему телу. В Extra `do { x++; break; } while (++x < 2);` при x=0 завершился с x=1 — условие не вычислялось.

~~~java
class WhileOrder {
    public static void main(String[] args) {
        int w = 0;
        while (w < 3) { w++; }
        System.out.println(w);       // 3

        int d = 0;
        do { d++; } while (d < 0);
        System.out.println(d);       // 1

        int untouched = 67;
        while (untouched < 0) untouched++;
        System.out.println(untouched); // 67
    }
}
~~~

**Трассировка while:** w=0, test 0<3 → true, тело →1, затем test 1<3 → true, тело →2, затем →3, test 3<3 → false и выход. **Трассировка do:** тело увеличивает d с 0 до 1, test 1<0 → false, выход. Это принципиально разное число вызовов side-effectful test. Для `while(true)` прекращение может происходить через `break`, `return` либо исключение, а не только изменением boolean-условия.

## 3. Basic for: init, test, body, update и тонкости continue (C-03)

Обычный `for (init; condition; update) body` работает в определённом порядке: **init один раз → condition → body → update → condition → ...**. При первой false-condition тело вообще не выполняется. Пустое condition у basic for эквивалентно `true`. Не путайте update-часть после тела с условием перед телом.

Если init/update содержат список выражений, они выполняются слева направо, пока вычисление завершается нормально. Для объявления нескольких переменных инициализаторы также вычисляются по порядку. В Extra инициализация `i=t.append('i').length(), j=t.append('j').length()`, затем тело добавляет j=2, continue запускает `i++, j=t.append('u').length()`: получается `ij2u`, после этого условие false. В Probe while/do/basic for с continue получили `wwdd01`: while и do повторно вычисляют test, basic for сначала update (порядок k++, l=k). Нельзя гарантировать следующее тело: test может стать false или бросить исключение, update тоже может завершиться abrupt; intervening finally способен заменить continue (§5).

~~~java
class ForOrder {
    public static void main(String[] args) {
        int sum = 0;
        for (int i = 0; i < 4; i++) {
            if (i == 1) continue;
            if (i == 3) break;
            sum += i;
        }
        System.out.println(sum); // 2: i=0 и i=2
    }
}
~~~

**Разбор:** i=0 → sum+=0, update i=1. i=1 → continue **не обрывает весь цикл**: управление проходит к update i++ и очередной проверке condition. i=2 → sum+=2. i=3 → break немедленно завершает цикл **без последующего update**. При использовании списка вызовов с побочными эффектами в `update` это отличие может быть наблюдаемым.

**Scope:** переменная, объявленная `for (int i=... )`, имеет определённую область видимости внутри заголовка и тела цикла, но после цикла обращаться к ней нельзя. Переменная, объявленная до for, продолжает существовать после него. Значение `i` — primitive, его локальное изменение не меняет автоматически другие переменные.

## 4. Enhanced for: значение элемента и ссылочный объект — разные вещи (C-04)

Цикл `for (T element : source)` обходит массив или объект, реализующий `Iterable`. При каждой итерации **переменная цикла** получает очередное значение элемента. В массиве `int[]` это копия числа; присваивание переменной не меняет сам массив. Для массива ссылок копируется ссылка на объект: его состояние можно изменить через эту ссылку, но переназначение переменной не заменит элемент массива.

~~~java
import java.util.Arrays;
import java.util.List;

class EnhancedForDemo {
    public static void main(String[] args) {
        int[] numbers = {1, 2, 3};
        for (int item : numbers) item += 67;
        System.out.println(Arrays.toString(numbers)); // [1, 2, 3]

        int sum = 0;
        for (int item : List.of(1, 2, 3)) sum += item;
        System.out.println(sum); // 6

        StringBuilder[] refs = {new StringBuilder("A")};
        for (StringBuilder sb : refs) sb.append("B");
        System.out.println(refs[0]); // AB
    }
}
~~~

**Трассировка:** временная переменная item принимает 1, 2, 3, но не является «ссылкой на слот int[]»; значит +=67 меняет только item. Переменная sb, напротив, хранит ссылку на тот же StringBuilder, который находится в массиве, поэтому append изменяет достижимый объект. Это не то же самое, что присвоить sb новый StringBuilder. Не сводите enhanced for к «всегда копия объекта» — в Java копируется **значение ссылки**.

**Ограничение:** поведение Iterator для произвольной коллекции и модификация её структуры во время обхода — тема [коллекционных контрактов](../../docs/CURRICULUM.md), а не гарантия именно enhanced for. Здесь достаточно понимать, когда и откуда берётся очередной элемент.

Уточнение JLS §14.14.2: выражение source вычисляется один раз. Для массива модель — сохранить ссылку в скрытой локальной переменной, затем обходить индексы; для Iterable — получить iterator() один раз, проверять hasNext() и читать next(), создавая локальную переменную элемента для каждой итерации. В зависимости от типа элемента выполняются применимые cast/преобразования, в том числе unboxing. Null source приводит к NPE при получении итератора или длины массива, null-элемент при распаковке в int также вызывает NPE. В Probe источник массива вызван один раз, sum=3, arr[0]=1 после переназначения v; mutable StringBuilder в list изменился на AB, переназначение локальной ссылки не заменило элемент; оба NPE проверены. Extra подтвердил один вызов Iterable source и sum=3. Enhanced-for не предоставляет индекс или сам Iterator.remove(); для структурного изменения выбирайте API с подходящим контрактом (Iterator.remove необязателен), см. [COL-CONTRACTS](../02-collections/contracts.md) и [COL-ITER](../02-collections/iteration.md). Не обещаем обязательный CME или универсальную безопасность мутации.

## 5. break, continue, метки и вложенные циклы (C-05, C-06, C-18)

Без метки `break` завершает ближайший содержащий его **loop или switch statement**; `continue` пропускает оставшееся тело текущей итерации ближайшего **loop** и переходит к следующему цикловому шагу. С меткой `break label` завершает соответствующий **помеченный оператор**, если он является допустимой окружающей областью. Для `continue label` цель должна быть именно **помеченным циклом**, а не произвольным блоком.

~~~java
class LabeledBreakDemo {
    static int count() {
        int total = 0;
        outer: for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                if (j == 1) continue;   // только внутренний цикл
                if (i == 2) break outer; // весь внешний for
                total++;
            }
        }
        return total;
    }
    public static void main(String[] args) {
        System.out.println(count()); // 6
    }
}
~~~

**Ручная проверка G1 C09=6:** при i=0 и i=1 каждый внутренний цикл увеличивает счётчик для j=0,2,3: 3+3. При i=2 и j=0 выполняется `break outer`, больше прибавлений нет. Если ошибочно считать `continue` переходом на следующую *внешнюю* итерацию, получится другое число — это и есть типовая ошибка при чтении кода.

~~~java
class LabeledContinueDemo {
    static int count() {
        int total = 0;
        next: for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                if (j == 1) continue next;
                total++;
            }
        }
        return total;
    }
    public static void main(String[] args) {
        System.out.println(count()); // 3
    }
}
~~~

Здесь при каждом i счётчик увеличится только для j=0, а `continue next` немедленно перейдёт к следующей итерации **внешнего** for, включая его update. Это реальное отличие от `continue;` в первом примере.

**Компиляционные ограничения:** `break;` вне цикла/switch statement (N18), `continue;` вне цикла (N19), `break absent;` без доступной метки (N21) и `continue block;` для обычного помеченного блока (N20) **не компилируются**. Это не `IllegalStateException` во время выполнения: javac знает о неправильной цели до запуска.

Метка имеет лексическую область видимости, не является goto. Помечать можно обычный блок: `block: { n++; if (n==1) break block; n=67; }` при n=0 оставит 1. Нельзя перепрыгнуть границы метода/конструктора/инициализатора/lambda или выйти наружу из switch expression через break/continue/return; разрешены собственные внутренние loop targets в expression (§9). В отдельном LambdaBreak javac отклонил break outer из lambda с undef.label. `break`, `continue`, `return`, `yield` инициируют передачу управления, но intervening finally выполняется на пути выхода из try и может заменить её. В Probe continue в for заменён break в finally (одна итерация), `try{return 1;} finally{return 67;}` дал 67; в Extra finally заменил yield 1 на yield 67. Это намеренные маленькие контрпримеры с локальным подавлением lint finally, не рекомендация писать return в finally; полный набор abrupt/DA-правил не проверялся. См. [CORE-EXCEPTIONS](exceptions.md).

## 6. Порядок вычисления и короткое замыкание && / || (C-07, C-16)

Java вычисляет выражения в определённом порядке по спецификации: в частности, условный AND `&&` вычисляет правую часть **лишь если** левая true, условный OR `||` — лишь если левая false. Такие «пропущенные» операнды могут содержать изменения состояния, и тогда результат заметен.

~~~java
class ShortCircuitDemo {
    static int andTrace() {
        int x = 0, y = 0;
        if (++x > 0 && ++y > 0) { }
        if (x > 2 && ++y > 0) { }
        return x * 10 + y;
    }
    public static void main(String[] args) {
        System.out.println(andTrace()); // 11
        int[] counter = {0};
        if (true || ++counter[0] > 0) { }
        System.out.println(counter[0]); // 0
    }
}
~~~

**C13=11:** первая левая проверка увеличивает x до 1, затем `&&` действительно вычисляет правую и увеличивает y до 1. Во второй проверке `x>2` ложна, инкремент y пропускается; `x*10+y = 11`. **C21=0:** `true || ...` не вычисляет правую часть. Если на интервью ответить «обе части вычисляются, потому что оператор бинарный», вы перепутаете `&&/||` с другими операторами. Полная таблица операторов, битовые `&/|`, precedence и conversions — отдельная опубликованная тема [CORE-OPERATORS](operators.md).

Операнды проверяются слева направо с необходимым unboxing. Для `Boolean b=null` выражение `false && b` возвращает false, а `true && b` бросает NPE. `false & b` тоже бросает NPE: булевы & и | вычисляют оба операнда, если левый завершился нормально; если левое выражение/распаковка бросили исключение, правое не вычисляется. Практический guard `s != null && s.length()>0` при s=null безопасен, обратный порядок `s.length()>0 && s!=null` падает до проверки. Это наблюдалось в Probe, а не универсальная гарантия порядка для произвольных изменений состояния.

**Selector у switch вычисляется один раз** перед сопоставлением с case labels. Это не список независимых `if (selector()==case)`, где выражение selector вызывается заново для каждой ветви.

~~~java
class SelectorOnceDemo {
    static String select(int[] calls) {
        return switch (++calls[0]) {
            case 1 -> "first";
            default -> "other";
        };
    }
    public static void main(String[] args) {
        int[] calls = {0};
        System.out.println(select(calls) + ":" + calls[0]); // first:1
    }
}
~~~

Если selector вызывался бы дважды, его side effect мог бы изменять результат. По Java21 выражение switch вычисляется однократно; далее определяется matching label.

## 7. Legacy switch statement с colon: fall-through не «падает по значениям» (C-08, C-10)

**Классический switch statement** над примитивным int и обычными константными case labels может быть **неисчерпывающим**. Если ни одна метка не подходит и нет default, выполнение продолжится после switch. В colon-форме выполняются операторы после выбранной метки, и если нет завершающего управления, выполнение **переходит к соседнему case body** — даже если его метка не соответствует selector.

~~~java
class LegacySwitchDemo {
    @SuppressWarnings("fallthrough") // намеренно, чтобы показать trace без javac lint warning
    static String legacy(int n) {
        StringBuilder b = new StringBuilder();
        switch (n) {
            case 1: b.append("one");
            case 2: b.append("two"); break;
            default: b.append("other");
        }
        return b.toString();
    }
    static String withoutDefault(int n) {
        String value = "unchanged";
        switch (n) { case 1: value = "one"; break; }
        return value;
    }
    public static void main(String[] args) {
        System.out.println(legacy(1));         // onetwo
        System.out.println(legacy(2));         // two
        System.out.println(withoutDefault(67)); // unchanged
    }
}
~~~

**C03=onetwo:** выбрана метка case 1, после append("one") нет break, поэтому выполняется append("two") под case 2. Это **не** означает, что selector внезапно стал равен 2. **C05=two:** selector 2, вход сразу в case 2, затем break. **C06=unchanged:** n=67 не совпал ни с одной меткой, отсутствие default допустимо именно для такого legacy statement; значение осталось прежним.

Аннотация `@SuppressWarnings("fallthrough")` здесь подавляет предупреждение выбранного компилятора при учебном намеренном fall-through, но **не** отменяет семантику языка и не должна быть общей практикой «скрывать предупреждения».

Colon-метки сами по себе не открывают новый блок: объявленная локальная переменная может находиться в области видимости последующих групп, но ещё не быть определённо присвоенной. Используйте фигурные скобки в case-группе для локальной области, если одинаковые имена или изоляция важны. В традиционном switch default может стоять до обычной case constant label; вход определяется подходящей меткой, а не порядком default (Extra: default перед case K, выбран K=67). Для pattern/null labels действуют ограничения порядка: default не должен предшествовать pattern или null, `case null, default` должен быть последним. См. JLS §14.11.1. Константные метки подробно в §11.

## 8. Arrow switch statement: без fall-through, но это ещё не expression (C-09, C-23, C-24)

Синтаксис стрелок есть и у switch **statement**, и у switch **expression**. В statement стрелочная ветвь может вызывать метод типа `void`, менять переменную или выполняться как блок; **в отличие от expression**, statement не обязан порождать значение, которое присваивается переменной.

Справа от стрелки в **statement** допускается statement expression (например, вызов, присваивание, инкремент, создание объекта), блок или throw statement. Вызов с nonvoid результатом также допустим, результат просто отбрасывается (`case 1 -> call();` в Probe). `case 1 -> 67;` и `case 1 -> n+1;` в statement — не statement expressions, отклонены ArrowLiteral/ArrowCalc (`not.stmt`), хотя в expression соответствующее вычисление допустимо. В Extra присваивание `case K -> n+=1` дало 68.

~~~java
class ArrowStatementDemo {
    static String classify(int n) {
        StringBuilder b = new StringBuilder();
        switch (n) {
            case 1 -> b.append("one");
            case 2 -> b.append("two");
            default -> b.append("other");
        }
        return b.toString();
    }
    static void report(int n) {
        switch (n) {
            case 1 -> System.out.println("one");
            default -> System.out.println("other");
        }
    }
    public static void main(String[] args) {
        System.out.println(classify(1)); // one, не onetwo
    }
}
~~~

**C04=one**: после выполнения стрелочной ветви case 1 в соседнюю ветвь не проваливаемся. Важно: **arrow-форма сама по себе не делает switch enhanced switch statement** и не требует автоматически всех констант. Языковой критерий enhanced включает определённые виды label/selector; подробный контраст §10. Попытка написать внутри *switch expression*, ожидающего int, ветку `case 1 -> System.out.println(n)` даёт compiler-negative **N26**: void expression не даёт нужного значения результата. Смешивание colon и arrow case labels в **одном switch block** компилятор отвергает (**N25**).

## 9. Switch expression: значение, exhaustiveness и yield (C-11, C-12, C-19)

Когда нужно **вычислить результат** по конечному набору состояний, используйте switch expression: `String text = switch (stage) { ... };`. Он обязан быть **exhaustive** — компилятор должен видеть покрытие допустимых значений. Для enum это может быть перечисление всех констант без default, как в примере ниже. Если написать switch expression над int с одним case и без default, javac отвергнет его (N16).

Исчерпываемость — покрытие selector, не гарантия результата каждой ветви. Для enum `E{A,B}` отсутствие B в expression отклонено (MissingEnum); традиционный statement с A возможен, а statement с case null и A без B — enhanced и тоже отклонён (EnhancedMissing, §10). В expression arrow block не может завершиться нормально без результата, последняя colon-группа тоже не может нормально закончиться; нужна хотя бы одна result expression (arrow expression или выражение yield). Поэтому `return switch(n){case 1 -> {} default -> 67;};` отклоняется (MissingYield), и даже exhaustive `return switch(n){default -> throw new IllegalArgumentException();};` без единого result expression — ошибка AllThrow. В Extra `return switch(n){case 1->67;default->throw new IllegalArgumentException();};` дал 67 и точный IAE на другом входе. Это не требование выполнить yield в ветви, которая бросает исключение. Первоначальные отчёты проверяли причины отказов отдельно; точные исправленные return-контексты повторно проверены LiteralProbe02/Repeat03: rule.completes.normally и switch.expression.no.result.expressions соответственно (см. доказательства ниже).

~~~java
enum Stage { NEW, RUNNING, DONE }

class YieldDemo {
    static String evaluate(Stage stage) {
        return switch (stage) {
            case NEW -> "new";
            case RUNNING -> {
                int code = 67;
                yield "run:" + code;
            }
            case DONE -> "done";
        };
    }
    static int colonYield(int n) {
        return switch (n) {
            case 1:
                yield 67;
            default:
                yield 0;
        };
    }
    public static void main(String[] args) {
        System.out.println(evaluate(Stage.RUNNING)); // run:67
        System.out.println(evaluate(Stage.DONE));    // done
        System.out.println(colonYield(1));            // 67
    }
}
~~~

**C07/C08:** переключение по Stage exhaustiveness доказано тремя константами NEW/RUNNING/DONE. В arrow block для RUNNING `yield "run:"+code` возвращает **значение из switch expression**, а не из окружающего метода. **C16:** в colon-форме switch expression значение тоже отдаётся через `yield 67`. Внутри выражения это **не** старый `break 67` из исторических preview-версий языка.

**Нельзя пересекать границу switch expression оператором break/continue/return:** G1 N30 — `break;` в switch-expression body с попыткой выйти наружу, N31 — `continue;` без допустимого loop в этой конструкции; компилятор отвергнет эти изолированные исходники. При этом внутренний loop в блоке expression может иметь собственные break/continue: в Probe счётчик увеличился для k=0, continue при k=1, break внутреннего for при k=2, затем yield 1. `yield` относится к ближайшему содержащему switch expression, не к окружающему методу; yield вне expression — compiler-negative N17, nonlocal return — NonlocalReturn. `throw` в Java — **оператор**, не выражение: switch rule допускает `-> throw ...` непосредственно по грамматике, а вычисление выражения может завершаться abruptly из-за исключения. `return throw ...` отклонено ThrowExpr. Подробнее [CORE-EXCEPTIONS](exceptions.md).

## 10. Null selector, enhanced statement и набор допустимых типов (C-14, C-15, C-20–C-22)

В Java21 switch над ссылочным типом может **явно** обрабатывать null через `case null`. Если null selector не обрабатывается подходящей null-меткой, будет **NullPointerException**; обычный `default` не служит универсальным null-handler. Это **runtime exception**, не компиляционная ошибка. Для простого legacy enum switch без case null это особенно заметно.

~~~java
class NullSwitchDemo {
    static String classify(String value) {
        return switch (value) {
            case null -> "missing";
            case "A" -> "A";
            default -> "other";
        };
    }
    static String noNullHandler(String value) {
        return switch (value) {
            case "A" -> "A";
            default -> "other";
        };
    }
    public static void main(String[] args) {
        System.out.println(classify(null)); // missing
        try {
            noNullHandler(null);
        } catch (NullPointerException ex) {
            System.out.println("NPE");      // NPE
        }
    }
}
~~~

**Усиленный оператор `switch` (`enhanced switch statement`) в Java 21:** согласно [JLS §14.11.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-14.html#jls-14.11.2), он возникает, если **хотя бы одно** из условий выполнено: (1) тип выражения выбора не входит в традиционный набор `char`, `byte`, `short`, `int` и их обёрток, `String`, enum; (2) есть метка `case` с шаблоном сопоставления (`pattern`); (3) есть метка `case null`. Поэтому даже оператор `switch` над `String` с `case null` относится к усиленной форме. **Такой оператор обязан охватывать все допустимые варианты**. G1 N24 с одной меткой `case String s -> ...` для `Object` без `default` или полного покрытия не компилируется; обычный `switch` над `int` из §7 без `default` по-прежнему допустим. Наличие `default` само по себе не означает обработку `null` — для неё нужна соответствующая метка. Подробнее о шаблонах и их покрытии — [CORE-PATTERNS](patterns.md).

**Поддерживаемые типы selector в Java21 (C-20 P1):** классические `byte/short/char/int` и их обёртки, `String`, enum; плюс допустимые reference types для pattern switch с правилами §14.11. Java21 без preview **не** позволяет просто написать `switch(long)`, `switch(boolean)`, `switch(float)` или `switch(double)`. Это отличается от возможностей отдельных более поздних preview. Не переносите возможности новых релизов в Java SE21 задним числом.

Примитивный тип selector и ссылочный boxed-тип не одно и то же: `Long n=67L; int numberResult = switch(n){case Long x -> x.intValue();};` законно, как и `Boolean b=true; int booleanResult = switch(b){case Boolean x -> x?1:0;};`. В исходном Probe механизм дал 67 и 1; точные приведённые присваивания позднее проверены LiteralProbe02 и Repeat03 (см. доказательства ниже). Это reference pattern switch, не разрешение case 67L или primitive long selector и не доказательство одинакового покрытия null.

**String switch (C-21 P1):** метки сопоставляют значения строк по определённой языком семантике, а не сравнивают их адреса `==`. Однако default всё равно не обязан перехватывать null; нужен отдельный `case null`, если это ожидаемый вход. Глубокий pattern switch по String и guards уже есть в CORE-PATTERNS.

Сопоставление String constant label использует равенство строк по содержимому: `String s = new String("A"); int stringResult = switch(s){case "A"->67;default->0;};` даёт 67, несмотря на отдельный объект (исходный Probe проверял механизм, LiteralProbe02/Repeat03 — точное приведённое присваивание). Объединённая `case null, default -> 0` в reference switch законна и обрабатывает null и остальные непокрытые значения; она должна быть последней. Отдельная default без case null не делает null обработанным.

**Квалифицированные enum case (C-22 P1):** в Java21 `case Status.NEW` **компилируется** — реальный положительный результат G1 EnumProbe **E26**. Его нельзя включать в список compile-negative как «N27». В некоторых более старых заметках по Java приведён иной запрет: здесь ориентируемся на [JLS Java21 §14.11](https://docs.oracle.com/javase/specs/jls/se21/html/jls-14.html#jls-14.11) и на успешную пробу конкретного `--release 21`.

Квалифицированное имя полезно, когда selector имеет более общий тип: `interface Mark {}; enum Tagged implements Mark { A,B }`, `Mark m=Tagged.A; int qualifiedResult = switch(m){case Tagged.A->67;case null, default->0;};` допустим в SE21; исходный Probe проверял механизм, LiteralProbe02/Repeat03 — точное присваивание (null отдельно проверен в исходных Probe/Independent и адаптированном LiteralProbe02, но не Repeat03), поскольку enum-константа совместима с типом Mark; это не разрешение любой несвязанной константы. Подробнее [CORE-ENUMS](enums.md).

## 11. Статические проверки компилятора: reachability и definite assignment (C-13, C-17, C-25)

Есть два разных вопроса, которые компилятор проверяет **до исполнения**: *можно ли достичь оператора* и *обязательно ли переменная получает значение перед чтением*.

~~~java
class DefiniteAssignmentGood {
    static int value(boolean chooseFirst) {
        int result;
        if (chooseFirst) {
            result = 67;
        } else {
            result = 0;
        }
        return result;
    }
}
~~~

Здесь любой путь, доходящий до return, присвоил `result` значение, значит чтение корректно. Если переменная присваивалась лишь внутри `if (b)` **без else**, путь b=false оставил бы её неинициализированной: javac отклоняет *всю программу* (G1 N23). Это не runtime «случайное значение в стеке».

**Reachability:** безусловный `return 67;` завершает выполнение метода. Следующий оператор в обычном последовательном блоке после него недостижим и отвергается компилятором: в G1 N22 это отдельная корректно оформленная *отрицательная* проба `return 67; System.out.println(1);`. Но в switch block новая case label является самостоятельной точкой входа: `switch(x){case 1:return 1;case 2:return 67;default:return 0;}` допустим, при x=2 Probe получил 67. Это техническая статическая проверка JLS §14.22, а не общий анализ всех невозможных runtime paths. В частности, `if(false){...}` допускается, `while(false){...}` отклоняется (FalseWhile), `boolean b=false; while(b){...}` допускается, поскольку b не constant variable. Положительный вариант с ранним возвратом из одной ветви:

~~~java
class ReachabilityPositive {
    static int answer(boolean ok) {
        if (ok) return 67;
        return 0;
    }
}
~~~

Требования к меткам switch тоже статические: два `case 1` в одном switch (N14), два `default` (N28) или `case dynamicVariable`, где требуется constant expression (N15), — compiler errors. Употребление `return` и `throw` ведёт к abrupt completion, но не заменяет объяснение типов исключений: [CORE-EXCEPTIONS](exceptions.md).

Для обычной constant label требуется константное выражение допустимого типа, совместимое с selector: `final int K=67; byte b=67; int constantResult = switch(b){case K->67;default->0;};` допустимо (исходный Extra проверял механизм, LiteralProbe02/Repeat03 — точное приведённое присваивание). `final Integer K=67` не constant variable, динамическое int значение также не подходит (исторический N15, новый BoxedConstant); `case 128` при byte selector отклонён ByteRange, даже если значение — compile-time constant. DA локальной переменной — отдельное правило: local int без присваивания нельзя читать; поля получают default при создании/подготовке, а blank final требует определённого присваивания и неприсвоенности по JLS §16. Не переносить это объяснение на все графы путей finally; см. [CORE-TYPES](types.md) и [CORE-SYNTAX](syntax.md).

## 12. Предметная программа G1: C01–C21 без догадок

В [принятом плане G1 §7.2](../../docs/plans/CORE-ENUMS-CONTROL.md) описана самостоятельная Java 21-программа `ControlProbe.java` с **21 подписанной строкой вывода**. Сейчас доступны [сам исходник](../../examples/core/enums-control/src/ControlProbe.java), [ожидаемый вывод](../../examples/core/enums-control/control.expected.stdout) и [инструкция к общему запускаемому примеру](../../examples/core/enums-control/README.md). Вывод этой программы проверяется отдельно от 30 строк `EnumProbe`; Java-фрагменты, встроенные в статью, не становятся автоматически выполненными проверками.

| Метки G1 | Дословные значения | Причина |
|---|---|---|
| C01–C02 | `none` / `inner-false` | dangling else §1 |
| C03–C06 | `onetwo` / `one` / `two` / `unchanged` | colon fall-through, arrow statement, legacy без default §§7–8 |
| C07–C08 | `run:67` / `done` | исчерпывающий switch expression с `yield` §9 |
| C09–C12 | `6` / `3` / `1` / `6` | labelled break, while/do, enhanced for §§2–5 |
| C13–C15 | `11` / `null-explicit` / `NPE` | short circuit, case null, runtime null §6/10 |
| C16–C18 | `67` / `2` / `[1, 2, 3]` | colon yield, continue, копия primitive element §3/4/9 |
| C19–C21 | `first:1` / `3` / `0` | selector once, labelled continue, OR skips RHS §5/6 |

**Читательская проверка:** C09=6 можно получить ручным счётом в двух первых i-итерациях; C20=3 — по одному увеличению в каждой внешней итерации; C13=11 — по двум коротким замыканиям; C03=onetwo — без ошибочного «selector сменился». Это 21 stdout-строка **одного Java-процесса**, а в связанной программе enum — 30 строк **второго** процесса; **51 наблюдение ≠ 51 unit-тест**.

**Задача на прогноз.** Пусть n=0, обходим массив `{null,"A","B","C",""}`. В теле сначала `if (s==null || s.isEmpty()) continue;`, затем традиционный switch: `case "A": n+=1; break; case "B": continue; default: n+=67;`. После switch внутри цикла `n+=10;`. Каков итог? Null и пустая строка пропущены (OR не обращается к null); A добавляет 1 и 10 (break выходит лишь из switch), B ничего не добавляет (continue пропускает остаток тела цикла), C добавляет 67 и 10. Итого 88, что подтвердил Probe 02. Это самостоятельная задача, а не переименованная строка G1.

## 13. P2: где мы намеренно останавливаемся (C-26–C-29)

**C-26 P2 — вложенные try/finally, сложный DA и reachability:** спецификация имеет дополнительные ограничения для abrupt completion и definite assignment сквозь finally и вложенные циклы. Проверенные N22/N23 *не* доказывают все эти комбинации. Отдельные ограниченные контрасты D-A17 приведены в §§2–5/9/11, полный набор combinations не выполнялся.

**C-27 P2 — separate compilation/binary evolution:** изменение набора permitted/enum-констант после компиляции старого клиента может влиять на фактическое поведение exhaustive switch. **Двухверсионный JVM эксперимент не проводился**. Не выдавайте P20 из [CORE-PATTERNS](patterns.md) за доказательство бинарной эволюции enum.

**C-28 P2 — pattern switch:** специализированные правила `when`, record patterns, nested null, `MatchException` и dominance уже изложены в [CORE-PATTERNS](patterns.md). Здесь нужна граница между базовым управляющим механизмом и отдельной развитой темой, а не декларация повторного полного покрытия.

**C-29 P2 — JPMS, JVM internals, JIT/GC/JMH, alternative JDK:** не выполнены модульный запуск, измерения производительности, байткод-анализ и сравнения реализаций. **CORE-OPERATORS, CORE-SYNTAX и COL-CONTRACTS остаются отдельными curricular ID**, хотя их частные сюжеты пересекаются с условными выражениями и обходом коллекций.

## Карта покрытия C-01–C-29

| ID | Приоритет | Объяснение, трасса, compile-negative или честная граница |
|---|---|---|
| C-01 | P0 | §1 dangling else, G1 C01/C02 |
| C-02 | P0 | §2 while-before vs do-after, C10/C11 |
| C-03 | P0 | §3 basic for init/test/body/update, continue/break |
| C-04 | P0 | §4 enhanced for local copy, C12/C18 |
| C-05 | P0 | §5 break nearest vs labelled outer, C09/N18/N21 |
| C-06 | P0 | §5 continue loop/label, C17/C20/N19/N20 |
| C-07 | P0 | §6 selector evaluated once, C19 |
| C-08 | P0 | §7 colon fall-through C03/C05, suppress intentional lint |
| C-09 | P0 | §8 arrow statement, C04, no fall-through |
| C-10 | P0 | §7 legacy statement no default, C06/N16 contrast |
| C-11 | P0 | §9 exhaustive expression / enum, C07/C08/N16 |
| C-12 | P0 | §9 yield arrow-block/colon form C07/C16, N17 |
| C-13 | P0 | §11 duplicate/default/nonconstant labels N14/N15/N28 |
| C-14 | P0 | §10 case null vs default, C14/C15 runtime NPE |
| C-15 | P0 | §10 enhanced statement exhaustive, N24 |
| C-16 | P0 | §6 short circuit &&/|| and side effects, C13/C21 |
| C-17 | P0 | §11 unreachable/definite assignment compiler errors N22/N23 |
| C-18 | P0 | §5 labels, legal loop target, N20/N21 |
| C-19 | P0 | §9 break/continue cannot exit switch expression, N30/N31 |
| C-20 | P1 | §10 Java21 selector types; long/boolean/float/double unsupported |
| C-21 | P1 | §10 String selector compares values, null handling |
| C-22 | P1 | §10 qualified case Status.NEW legal Java21 E26, N27 excluded |
| C-23 | P1 | §8 void arrow statement vs invalid expression result N26 |
| C-24 | P1 | §8 mixed colon/arrow forbidden, N25 |
| C-25 | P1 | §11 return/throw abrupt completion; exceptions backlink |
| C-26 | P2 | §13 complicated DA/finally NOT RUN |
| C-27 | P2 | §13 binary evolution / separate compilation NOT RUN |
| C-28 | P2 | §13 CORE-PATTERNS already covered elsewhere; no duplication |
| C-29 | P2 | §13 JPMS/JVM/JMH/JIT/GC/preview/other JDK NOT RUN |

## Первоисточники, доказательства и границы

**Нормативные спецификации Java21:** [JLS §14.9/§14.12–14.14](https://docs.oracle.com/javase/specs/jls/se21/html/jls-14.html), [JLS §14.7/§14.15–14.17](https://docs.oracle.com/javase/specs/jls/se21/html/jls-14.html), [JLS §14.11 switch](https://docs.oracle.com/javase/specs/jls/se21/html/jls-14.html#jls-14.11), [JLS §14.22 reachability](https://docs.oracle.com/javase/specs/jls/se21/html/jls-14.html#jls-14.22), [§15.28 switch expression](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html#jls-15.28), [§16 definite assignment](https://docs.oracle.com/javase/specs/jls/se21/html/jls-16.html), [§15.7/§15.23/§15.24 evaluation/short circuit](https://docs.oracle.com/javase/specs/jls/se21/html/jls-15.html). [Oracle Java21 switch guide](https://docs.oracle.com/en/java/javase/21/language/switch-expressions-and-statements.html) поясняет, не заменяет JLS. C1–C4 из [G1 §3](../../docs/plans/CORE-ENUMS-CONTROL.md) — реальные вопросы, **не** нормативные гарантии.

**Подтверждение G1 и независимая проверка 04:** на OpenJDK `javac/java 21.0.12.1` оба полных исходника собирались через `javac --release 21 -Xlint:all`, их вывод **30+21 строк** совпал с эталонами. Отдельно проверены **31 изолированный отрицательный пример компиляции** N01–N26/N28–N32 по ожидаемым диагностическим категориям; N11 — намеренная синтаксическая ошибка `enum extends` с каскадным сообщением о конце файла, N27 исключён как допустимый `case Status.NEW`. **Интегрированный G2 CI** [#44978108366](https://github.com/Melchiorius/backend-interview-labs/actions/runs/44978108366) на HEAD `c6c4bfe822130db220aeffd390798a52e2cc9992` успешно скомпилировал два опубликованных Java-файла и сравнил два вывода по [скрипту проверки](../../examples/core/enums-control/verify.sh). Это исторический CI на указанном HEAD, не свидетельство для последующих редакций. Все отдельные Java-блоки статьи **не** компилируются автоматически, 31 отрицательный пример **не** входит в штатный CI.

**NOT RUN:** компиляция всех отдельных Java-блоков этой статьи в CI, 31 отрицательный пример в CI, многопоточные проверки, бинарная эволюция enum после раздельной компиляции, внутренние механизмы Reflection/Serialization, реальный запуск JPMS, GC/JIT/JMH, другие JDK/ОС, GUI Obsidian/IntelliJ и Markdown-якоря. Отдельные опубликованные CORE-OPERATORS, CORE-SYNTAX и COL-CONTRACTS не проверяются заново в этой статье. Исторические статусы реестров не подтверждают выполнение этих примеров.

**Actual D-A17 (02):** в [отчёте #403](https://github.com/Melchiorius/backend-interview-labs/issues/403) полный Probe.java и Extra.java, SHA-256/команды/выводы приведены также в [CORE-ENUMS](enums.md). В отдельных строгих javac SE21 и двух JVM exit0 проверены восемь и две группы наблюдений, включая short-circuit/null, loop transfer, once source, labelled block, internal loop, reference switch, constant label, yield/finally и комбинированную задачу; это не JUnit-тесты. 21 новый compiler-negative в свежих отдельных каталогах — exit1/stdout0, начальное совпадение ключей 20/21 (MissingYield: ожидался switch.rule.completes.normally, фактически rule.completes.normally), не повтор 31 G1 negatives, исторических A17.1/2 negative probes или 24 CI rejections. В исходном отчёте 02 runner 3/3 default/en_US/tr_TR на точных пяти исполняемых входах, README проверен удалённо, чистый clone блокирован DNS. Runner — одна javac release21/Xlint:all без Werror/explicit encoding/compiler stdout assertion, две JVM exit/stderr/diff, trap, marker; внешняя сверка fixture count/hash/Props отдельно, не raw51. Исторические [A17.2](../../docs/audits/java-core-full-2026-11-24/A17.2-CORE-CONTROL.md) и G1 C-источники — происхождение вопросов, не новые исследования работодателей. Не выполнялись новые binary evolution, JPMS, JMM/bench, полная DA/finally/preview/другие JDK/ОС, GUI/HTTP/anchor matrix и отдельные inline в целом.

**Раздельные свидетельства.** [первоначальный отчёт 03](https://github.com/Melchiorius/backend-interview-labs/pull/404#issuecomment-7289236538) на исходном HEAD `4040849868ad856a954647f13c0b1344b9630c51` подтверждает самостоятельные механизмы, но фиксирует CHANGES B-03-1: всего четыре контекстных файла (BareBoxed, BareString, BareQualified, BareConstant). В первом файле bare Long с вызовом метода допустим как statement с отброшенным результатом, а bare Boolean недопустим; в трёх остальных файлах недопустимы bare String, qualified enum и constant switch. Итого четыре некорректных фрагмента, а не пять контекстных компиляций. Первоначальные 26 compiler-negative, 25/26 совпадений ключей, затем отдельная EnhancedMissing2 с правильным ключом not.exhaustive.statement; все 27 компиляций exit1, не 27 новых механизмов. На исправленном HEAD `8a84c95f62975fa422d7912a71fd988c55af0f45` [LiteralProbe 02](https://github.com/Melchiorius/backend-interview-labs/pull/404#issuecomment-7289485363) и [Repeat03](https://github.com/Melchiorius/backend-interview-labs/pull/404#issuecomment-7289680920) (bounded PASS) отдельно строго собрали и выполнили точные пять positive snippets: каждый одна JVM, 67/1/67/67/67; только LiteralProbe02 дополнительно проверил адаптацию null=0, исходные Probe/Independent проверяли null в своих вариантах, Repeat03 null NOT RUN. Два исправленных отрицательных return в каждом отчёте дали точные ключи compiler.err.rule.completes.normally и compiler.err.switch.expression.no.result.expressions. Полные исходники, SHA-256, FNV-1a/32 соответствий, команды, oracle, разные stdout, отдельные первоначальные diagnostic mismatches и ограничения — в доказательном разделе CORE-ENUMS по ссылке выше и в прямых отчётах. Исходный 03 также отдельно выполнил runner 3/3; его среда/Props и результаты не суммируются с 02, поздние targeted repeats runner не запускали. [CI #46495311626](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46495311626) на исправленном HEAD — отдельное свидетельство, E/C marker-only, не raw51, не временные probes или all-inline. Исторический CI выше сохранён. NOT RUN и границы обоих акторов подробно перечислены в CORE-ENUMS; новой практики, HTTP/A/C аудита или изменения runnable при редакционной правке нет.
