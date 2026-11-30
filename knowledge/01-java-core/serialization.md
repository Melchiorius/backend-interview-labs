# CORE-SERIAL — сериализация Java 21: граф объектов, версии, инварианты и безопасность

**Что решаем.** Программа сохраняет объект и связанные с ним объекты в последовательности байтов, а затем восстанавливает граф. Нативная сериализация Java — не копирование участка памяти: поток хранит описания классов, значения полей и ссылки; при чтении выполняются специальные правила создания экземпляров. Два одинаково выглядящих объекта не обязаны иметь одинаковую идентичность, а повторное упоминание **одного** объекта внутри потока может сохранить разделяемую ссылку.

**Важное ограничение безопасности:** все приведённые примеры десериализуют **только байты, созданные тем же примером из собственных доверенных объектов** через `ByteArrayOutputStream` → `byte[]` → `ByteArrayInputStream`. Никаких публичных или сетевых десериализаторов, чтения внешних файлов, чужих сериализованных байтов, gadget payloads и попыток обойти фильтры. Нативную Java-десериализацию **не следует применять к недоверенным данным**: корректный локальный учебный запуск не доказывает безопасность production-системы.

Нормативные источники **Java SE 21 (A)**: [Serializable](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/Serializable.html), [ObjectOutputStream](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/ObjectOutputStream.html), [ObjectInputStream](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/ObjectInputStream.html), [ObjectInputFilter](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/ObjectInputFilter.html), [@Serial](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/Serial.html); [спецификация сериализации: архитектура](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/serial-arch.html), [вход](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/input.html), [протокол](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/protocol.html), [версии](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/version.html); [рекомендации Oracle по безопасному коду](https://www.oracle.com/java/technologies/javase/seccodeguide.html). Полные локально проверенные G1-программы и отрицательные компиляционные случаи — в [принятом плане G1](../../docs/plans/CORE-I18N-SERIAL.md) (§4, §6–§7). Действующие соседние темы: [CORE-RECORDS](records.md), [CORE-EXCEPTIONS](exceptions.md), [CORE-RESOURCES](resources.md), [CORE-IMMUTABLE](immutability.md), [CORE-REFLECTION](reflection.md), [CORE-CLASSES](classes.md) и [CORE-I18N](internationalization.md).

**Карта:** S-01–S-27 = **27 P0**; S28–S34 = **7 P1**; S35–S39 = **5 P2**. P2 — исследовательские границы, **не подтверждённое исполнение**. Количество пунктов не равно количеству тестов: исторический `SerializationProbe` напечатал **20 строк S01–S20**, не 20 JUnit-тестов. Запускаемый комплект G2 интегрирован: [CI #45184055313](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45184055313) completed/SUCCESS на авторском `95bc9a0b329491a1e8b9670d4636760c88a47d88`, отдельно от технического CI и его SHA.

**Практика G2:** [полный SerializationProbe.java](../../examples/core/i18n-serialization/src/SerializationProbe.java), [полный stdout-эталон (20 строк)](../../examples/core/i18n-serialization/serial.expected.stdout) и [инструкция с безопасным verify.sh](../../examples/core/i18n-serialization/README.md). Вместе с [I18nProbe.java](../../examples/core/i18n-serialization/src/I18nProbe.java) получаем **20+29=49 строк стандартного вывода двух отдельных JVM, не 49 JUnit-тестов**. Оба Java body побайтово совпадают с принятым G1 §6 после удаления одного комментария `// Theory:`; оба эталона совпадают с G1. [Technical Actions #45182432517](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45182432517) completed/SUCCESS **на `648924427813af86c790ea4aaac32ba529b0f86d`** (отдельный technical HEAD); интегрированный [CI #45184055313](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45184055313) completed/SUCCESS именно на авторском `95bc9a0b329491a1e8b9670d4636760c88a47d88`. Проверяются одна чистая Java 21 компиляция, **две JVM**, два полных сравнения stdout/числа строк/SHA-256. `SerializationProbe` принимает **только собственные доверенные локально записанные ByteArray-байты**, не читает внешние файлы/сеть/пользовательский ввод. `UNDECIDED` не эквивалентен запрету, `S10=InvalidClassException:filter` — следствие **REJECTED**, а не UID mismatch. **12 compiler-negative и 2 `@Serial` warning-only — только отдельная локальная проверка 03, не штатный CI**; production security/two-build UID/другие JDK NOT RUN.

## 1. Serializable, потоки и тип возвращаемого значения (S-01, S-02, S-13, S-27)

`Serializable` — **маркерный интерфейс** без требуемого метода `serialize()`. `ObjectOutputStream.writeObject` записывает сериализуемый объект и достижимое состояние его графа по правилам протокола; его возвращаемый тип — `void`. `ObjectInputStream.readObject` возвращает `Object`: нужный тип программы следует проверять отдельно, а не присваивать результат непосредственно `String` без приведения.

По умолчанию для обычного Serializable-класса записываются нестатические, нетранзиентные поля каждого сериализуемого класса иерархии. Явный список `serialPersistentFields`, специальные методы, замещения, record/enum и Externalizable меняют эту модель. Проверяется фактическое достижимое состояние, а не только объявленные типы. Например, поле `Object value` может содержать `null` или `String`, и это не препятствует стандартной записи; значение `new Object()` в том же поле без специального исключения или замещения вызывает ошибку записи. См. §4 и §11.

~~~java
import java.io.*;

record Message(String text, int count) implements Serializable { }

ByteArrayOutputStream bytes = new ByteArrayOutputStream();
try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
    out.writeObject(new Message("ready", 67));
}
byte[] ownBytes = bytes.toByteArray(); // создано самим примером
try (ObjectInputStream in = new ObjectInputStream(
        new ByteArrayInputStream(ownBytes))) {
    Object restored = in.readObject();
    if (!(restored instanceof Message message)) {
        throw new IOException("Unexpected trusted object type");
    }
    System.out.println(message.text() + ":" + message.count()); // ready:67
}
~~~

Все фрагменты Java в статье — контекстные учебные фрагменты, а не восемь отдельно собранных программ. Полный запускаемый исходник и команды приведены выше. Это **учебный код для заранее доверенных данных**, не API для произвольного `byte[]` извне. Операции записи и чтения могут порождать `IOException` и `ClassNotFoundException`; `NotSerializableException` — разновидность `ObjectStreamException` и возникает **при исполнении**, когда граф не соответствует требованиям сериализации. `new Object()` нельзя записать обычным `writeObject`, хотя соответствующий Java source прекрасно компилируется. В отличие от этого `String x = in.readObject();` — **ошибка типов во время javac**, пока нет приведения.

## 2. serialVersionUID, дескрипторы классов и версия (S-03, S-04, S-23, S-24)

Дескриптор обычного `Serializable`-класса содержит информацию о его структуре и идентификаторе версии `serialVersionUID`. Явное объявление `private static final long serialVersionUID = 67L;` делает UID предсказуемым, но **не превращает произвольные изменения класса в совместимые**: допустимость добавления/удаления полей и изменение иерархии регулирует спецификация версионирования. Если UID не объявлен, он вычисляется на основе деталей определения класса (имя, интерфейсы, поля, методы и другие элементы согласно [спецификации §4.6](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/class.html)); даже изменение деталей компиляции может повлиять на результат. Для обычного класса предпочтительно явно задать именно `private static final long`: UID относится к объявляющему классу, а не наследуется как общий номер версии.

~~~java
import java.io.*;

class Entry implements Serializable {
    @Serial private static final long serialVersionUID = 67L;
    String name;
}
System.out.println(ObjectStreamClass.lookup(Entry.class).getSerialVersionUID());
// 67
~~~

При обычной проверке UID несовпадение UID потока и локального класса вызывает `InvalidClassException`. Совпадение необходимо для этой проверки, но не гарантирует совместимость полей, иерархии или инвариантов. Например, в версии 1 класс Entry с UID 67 содержит `String name`, в версии 2 с тем же UID добавляется `int priority`: при чтении старого потока новое поле по умолчанию равно 0, а не значению его инициализатора. Если предметная область требует иной default, понадобится явное правило миграции (§11). Замена существующего primitive-поля на другой primitive-тип — несовместимое изменение, которое нельзя исправить одним сохранением UID. **Отдельный two-build/two-version опыт не выполнялся**: это нормативный пример по §5, не наблюдение. `InvalidClassException` также возникает при отклонении `ObjectInputFilter`; причина и контекст важнее одного класса исключения.

**У record специальные правила.** Serializable record использует компоненты и канонический конструктор; спецификация не накладывает на него те же требования совпадения UID, что на обычные классы. В [G1 §6.2](../../docs/plans/CORE-I18N-SERIAL.md) `ObjectStreamClass.lookup(Receipt.class).getSerialVersionUID()` дал `0`, а у обычного `Node` — `67`. Это наблюдение не доказывает, что любая смена record-компонентов остаётся совместимой. UID record по умолчанию 0L, но явное объявление допустимо; требование совпадения UID для record снято. Для enum UID фиксирован 0L, его собственное объявление игнорируется (§7); массивы не могут объявить UID, а требование совпадения их вычисленных UID также снято. Эти исключения не распространяются на произвольный обычный класс.

## 3. transient и static: что оказывается в потоке (S-05, S-06)

По умолчанию сохраняются нестатические и нетранзиентные поля обычного Serializable-класса (с оговорками §1). `transient` исключает поле из стандартного списка. При восстановлении обычного экземпляра не выполняются его конструкторы и инициализаторы полей: без явного восстановления transient-ссылка равна null, числовое primitive-поле — нулю, boolean — false. Static-поле остаётся состоянием конкретного загруженного класса, а не состоянием объекта в потоке.

~~~java
import java.io.*;

class Session implements Serializable {
    @Serial private static final long serialVersionUID = 67L;
    static String category = "before";
    String name = "node";
    transient String token = "local-session";
}
// После записи собственного Session, смены category на "after" и чтения:
// "node".equals(restored.name); restored.token == null;
// "after".equals(Session.category) — текущее значение класса.
~~~

Важно не сделать неверный вывод о безопасности: `transient` исключает поле из **стандартного** сохранения, но не запрещает программе явно вывести секрет в лог или записать его в другом hook-методе. Это не механизм аутентификации или полного стирания секрета.

В полном G1 `S04=true` означает восстановленный `transient session == null`; `S05=after` показывает, что static-поле после записи осталось текущим значением класса. Ни одно наблюдение не требует вызова конструктора `Session` при чтении.

Новый ограниченный локальный опыт 02 (далее «probe 02», полный источник и фактические команды в [Issue #400](https://github.com/Melchiorius/backend-interview-labs/issues/400)): Child при создании имеет transient int 67, boolean true и String "local", обычное поле перед записью равно 11; после записи static global меняется на 67. При чтении: `ctor=2:1:67:11:0:false:null:67` (два вызова Parent, один Child, состояние Parent 67, Child 11, transient 0/false/null, static 67). Выбор — либо оставить default, либо явно восстановить локальное состояние из доверенного контекста; `transient` не шифрует и не гарантирует секретность.

## 4. Граф ссылок, циклы, повторная запись и идентичность (S-07–S-10, S-22)

`ObjectOutputStream` отслеживает ранее записанные объекты с помощью handles (идентификаторов ссылок в потоке). Когда два поля ссылаются на один экземпляр, обычный протокол сохраняет разделяемую ссылку. Для обычных объектов handle выделяется до чтения полей, поэтому обычные циклы могут быть восстановлены: например, `root.next.next == root`. У record есть особый порядок восстановления (§5).

~~~java
import java.io.*;
class Node implements Serializable {
    @Serial private static final long serialVersionUID = 67L;
    String name;
    Node next;
    Node(String name) { this.name = name; }
}
Node root = new Node("root"), child = new Node("child");
root.next = child;
child.next = root;
// В полном G1-примере root записывается дважды В ОДИН ObjectOutputStream:
// copy.next.next == copy        → true (цикл);
// first == second              → true (handle одного stream);
// first != root                → true (именно обычный Node без замещения).
~~~

Это схема графа, а не исполняемый фрагмент чтения: полноценная последовательность записи и чтения приведена в [G1 §6.2](../../docs/plans/CORE-I18N-SERIAL.md). **Не переносить** факт сохранения identity на два разных потока, разные процессы или `writeUnshared`: эти случаи имеют отдельные контракты.

**Свежий снимок или ссылка?** В probe 02 обычный Plain с n=1 записан, изменён до 67 и снова записан в тот же поток. Повторный `writeObject` создаёт ссылку на ранее записанный объект, не новый снимок изменённых полей. После `reset()` состояние handles очищается, последующая запись заново сохраняет n=67. При чтении получаем `handles=true:1:false:67`: первые две ссылки одинаковы, значение 1; третья ссылка отличается, значение 67. `reset()` также обозначает сброс состояния для читающей стороны. `writeUnshared` и `readUnshared` рассмотрены отдельно в §11.

**Идентичность при восстановлении.** Обычный Node без замещения из G1 даёт S09=true (новый объект). Это не общий закон. Согласно [спецификации §3.7](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/input.html#the-readresolve-method), `readResolve` может вернуть уже существующий экземпляр. В probe 02 класс Canon содержит static final ONE и `private Object readResolve() { return ONE; }`: после локальной записи и чтения `restored == Canon.ONE`, тогда как для Plain `restored != plain`. Наблюдение `identity=fresh:true,singleton:true`. Уже установленные ссылки внутри восстанавливаемого графа не обязаны быть ретроактивно заменены. Enum имеет отдельный механизм (§7).

Если фактически сохраняемая ссылка ведёт к неподдерживаемому объекту, возникает `NotSerializableException` во время записи. В G1 отдельный вложенный случай не запускался; S11 показывает прямую запись new Object(). В историческом аудите A24.2 ExtraSerial отдельно получено `nested=java.lang.Object` с предупреждением о поле объявленного типа Object. Новый probe 02 проверил Box с Object value: null и String "ok" записались и восстановились; собственный new Object() вызвал точно NotSerializableException; холостой отрицательный контроль не дал исключения (`graph=null:string:NotSerializableException:negative-control`). Локальный `@SuppressWarnings("serial")` в этом probe относится только к намеренно объявленному полю Object, не меняет правила записи и не отключает общую строгую компиляцию.

## 5. Конструкторы обычного класса и record — принципиально разные пути (S-15–S-17, S-26)

При восстановлении обычного Serializable-класса конструкторы и инициализаторы сериализуемых классов в цепочке не выполняются. Вызывается доступный конструктор без аргументов первого несериализуемого суперкласса (с обычным вызовом его предков); его поля инициализируются этим путём, а не восстанавливаются по умолчанию из потока. Отсутствие доступного no-arg конструктора ведёт к `InvalidClassException` (нормативно, отдельный отрицательный запуск не выполнялся). В probe 02 Child наследует Parent: Parent.p при создании 67, перед записью 99, после чтения 67; обычное поле Child.n=11 восстановлено; счётчики Parent=2, Child=1. См. §3 и [обычную инициализацию](initialization.md). G1 не имел отдельной трассы такого предка. Для Externalizable публичный no-arg конструктор самого класса вызывается (§11).

Для сериализуемого `record`, напротив, механизм сначала читает значения компонентов (при отсутствии значения в потоке — default соответствующего типа), затем передаёт их каноническому конструктору. Именно здесь проверяются инварианты record.

~~~java
import java.io.Serializable;
record Receipt(String label, int value) implements Serializable {
    Receipt {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("label");
        }
    }
}
// На десериализации доверенного Receipt вызывается canonical constructor;
// special readObject/writeObject у record не работают как у ordinary class.
~~~

В полном безопасном G1-примере счётчик конструктора record до записи равен 1, а после чтения восстановленного экземпляра — 2 (`S13=1`, `S14=2`). `S15=invoice:67` подтверждает значения компонентов, `S16=true` — новый экземпляр после чтения. Это отдельное поведение record, а не универсальное правило для всех Java-классов. Вызовы record-specific `readObject` и `writeObject` игнорируются механизмом сериализации компонентов; отдельная проверка hook-ignore **NOT RUN**.

Нормативно (спецификация §§1.13–1.14) игнорируются также readObjectNoData, writeExternal/readExternal и serialPersistentFields record; writeReplace/readResolve могут применяться. Отдельная проверка этих hooks не выполнялась. Record, который ещё не сконструирован, не может служить уже готовой ссылкой компонента на себя: когда рекурсивно восстанавливается его компонент, обратная ссылка может оказаться null. В новом probe 02 `record Rec(Holder holder)` и `Holder.rec` образуют цикл, записывается корень Rec. Восстановление вызывает канонический конструктор второй раз, но `restored.holder().rec == null`, trace `record=2:true`. Это контраст с обычным Node (S07=true), а не утверждение, что всякое использование record в цикле обязательно теряет все ссылки. Подробнее [record](records.md) и [неизменяемость](immutability.md).

## 6. private readObject и валидация инвариантов (S-14, S-25, S-27)

Для обычного сериализуемого класса допустим **специальный приватный** метод с точной сигнатурой `private void readObject(ObjectInputStream) throws IOException, ClassNotFoundException`. Он **не переопределяет интерфейс Serializable**; это соглашение механизма объектной сериализации. В методе нужно прочитать поля (например, `defaultReadObject()`), затем проверить инварианты.

Парный специальный метод записи — `private void writeObject(ObjectOutputStream out) throws IOException`. Для обоих hooks важны private, void и соответствующий единственный тип параметра; throws не входит в Java-сигнатуру. `defaultWriteObject`/`defaultReadObject` вызываются в активном контексте соответствующего специального метода для текущего класса, иначе возможен NotActiveException. Если после стандартных полей записать дополнительный int, прочитать его нужно в том же порядке и типе. Это не override интерфейса и не публичный API.

~~~java
import java.io.*;

class CheckedEntry implements Serializable {
    @Serial private static final long serialVersionUID = 67L;
    String name;
    @Serial
    private void readObject(ObjectInputStream in)
            throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (name == null || name.isBlank()) {
            throw new InvalidObjectException("invalid name");
        }
    }
}
~~~

Зачем нужна повторная проверка: поток может содержать состояние, которое не прошло обычный конструктор класса. `InvalidObjectException` при некорректном состоянии возникает **во время чтения**, не при `javac`. В G1 `S12=InvalidObjectException:validation` получено на собственных локально записанных доверенных байтах, где тест специально сформировал объект с пустым именем. Это **проверка инварианта**, а не эксперимент с вредоносным payload.

Корректная сигнатура принципиальна. `@Serial` помогает компилятору сообщать о подозрительных декларациях специальных членов, но **не гарантирует**, что каждый неправильный `@Serial` всегда приводит к фатальной ошибке компиляции: см. §10.

Локальный инвариант поля проверяется после восстановления полей самого объекта; проверку согласованности нескольких узлов лучше отложить до готовности всего графа. `ObjectInputStream.registerValidation(ObjectInputValidation, int)` регистрирует callback в ходе чтения; `validateObject()` вызывается после восстановления графа и до возврата корневого readObject. Больший priority выполняется раньше меньшего, порядок одинаковых приоритетов не гарантирован; некорректное состояние можно обозначить InvalidObjectException. В probe 02 Custom сначала читает default fields и добавочный int, проверяет n=67, регистрирует callback с priority 1 (проверяет extra=1) и 2. Получено `hooks=67:1:[local, high, low]`. Это ограниченное наблюдение порядка, не полный тест матрицы callback и не доказательство безопасности: чтение уже выполняло код.

## 7. Enum и собственная идентичность при чтении (S-18)

У `enum` сериализуется имя константы (`name()`), не ordinal и не значения её instance fields; чтение использует Enum.valueOf для локального enum-типа. Все enum имеют UID 0L; их serialPersistentFields, собственные UID, readObject/writeObject/readObjectNoData и replacement hooks игнорируются (спецификация §1.12). Переупорядочение констант само по себе не меняет их имена; переименование/удаление имени нарушает возможность найти прежнюю константу.

~~~java
enum Kind { ACTIVE }
// В G1 собственный Kind.ACTIVE записан в локальный byte[] и прочитан;
// restoredEnum == Kind.ACTIVE    → true (S17=true).
~~~

S17=true относится к той же константе того же загруженного enum-класса; одинаковое имя класса в другом classloader не гарантирует identity ([классы и загрузчики](classloaders.md), [идентичность и равенство](equality.md)). Обычный Node без замещения в S09 восстановлен как новый экземпляр, но замещающий `readResolve` может вернуть существующий экземпляр (§4).

## 8. ObjectInputFilter: REJECTED, ALLOWED, UNDECIDED и ограничения (S-11, S-12, S-20, S-21)

`ObjectInputFilter` позволяет принять решение по сведениям об обрабатываемом объекте/графе и ограничить ресурсы чтения. В частности, решение фильтра может быть `ALLOWED`, `REJECTED` или `UNDECIDED`. **UNDECIDED не означает автоматический запрет**: последующая политика/обработка важна. Фильтр **не является самодостаточной гарантией безопасности** и не заменяет архитектурный запрет на недоверенную нативную десериализацию.

`FilterInfo` сообщает serialClass (может быть null, например при проверке ссылки без новой информации о классе), arrayLength (для не-массива -1), depth, references, streamBytes. Это сведения в момент вызова фильтра, а не проверка каждого значения поля или точная глобальная квота на все прочитанные байты. ALLOWED означает согласие данной проверки, REJECTED останавливает чтение с InvalidClassException, UNDECIDED — нет решения у данного фильтра. В новом probe 02 на собственных байтах Plain отдельно получено `filter=ALLOWED:UNDECIDED:REJECTED/InvalidClassException`: первые два случая прочитались, последний дал точно InvalidClassException. Это не обход фильтра и не production policy.

~~~java
import java.io.*;
ObjectInputFilter denyNode = info ->
        info.serialClass() == Node.class
            ? ObjectInputFilter.Status.REJECTED
            : ObjectInputFilter.Status.UNDECIDED;
// Только для ObjectInputStream, читающего собственный локальный byte[]:
// in.setObjectInputFilter(denyNode);
// in.readObject(); // Node отвергнут: InvalidClassException (filter rejection).
~~~

В проверенной программе `S10=InvalidClassException:filter` получено именно из-за **REJECTED на доверенном локально созданном Node**, а не из-за UID mismatch. Другой фильтр в программе возвращал `UNDECIDED` при разрешённых ограничениях; это **не** положительный результат производственного allowlist, а демонстрация, что UNDECIDED нельзя прочитать как deny.

Ограничения глубины, числа ссылок и объёма данных сами по себе не доказывают безопасность приложения: специальные методы могут выполнять код уже во время восстановления объектов, а риски отказа в обслуживании и цепочек вызовов остаются предметом отдельной оценки. **Недоверенный ввод и атаки не воспроизводились по соображениям безопасности.** Для внешних систем предпочтителен строго определённый DTO/wire-контракт с проверками типов, размеров и схемы, а не приём стороннего `ObjectInputStream`.

## 9. Native serialization не равна DTO/JSON и не является интерфейсным контрактом (S-19, S-20, S-21)

У Java-объектного потока свой протокол, связанный с метаданными классов и правилами версионирования. `JSON`, `Avro`, `Protobuf` и другие схемные форматы имеют собственные гарантии и ограничения; **Java Serialization не превращается в них** при переименовании `writeObject`. Выбор wire-протокола должен быть частью архитектуры: явная схема, совместимость, размер, кодировка, разрешённые типы и проверка доверенности данных.

Контрпример: разработчик принимает байты из HTTP-body и просто вызывает `new ObjectInputStream(...)`, считая, что потом проверит тип возвращённого объекта. Вредоносное поведение может начаться **во время** восстановления графа, то есть проверка после `readObject` уже слишком поздняя, чтобы считать сам процесс безопасным. Такой обработчик **не создаём**.

[CORE-IMMUTABLE](immutability.md) объясняет защитные копии и контроль инвариантов; [CORE-I18N](internationalization.md) — перевод Unicode-строк в bytes через Charset. Ни тот, ни другой материал не превращает Java native stream в безопасное внешнее API.

## 10. Ошибки javac, предупреждения @Serial и runtime — три группы (S-13, S-14, S-25, S-27)

| Ситуация | Что на самом деле происходит |
|---|---|
| `class C implements Externalizable { }` без обязательных методов | **Ошибка javac**: класс не реализовал контракт Externalizable |
| `@Override public void writeObject(...)` у Serializable | **Ошибка javac**: метод интерфейса не существует, переопределять нечего |
| `byte[] b = out.writeObject("x")` | **Ошибка javac**: `writeObject` возвращает `void` |
| `String x = in.readObject()` | **Ошибка javac** без явного приведения/проверки `Object` |
| `ObjectInputFilter f = "maxdepth=5"` | **Ошибка javac**: строка не реализует интерфейс фильтра |
| `new ObjectInputStream(new ByteArrayOutputStream())` | **Ошибка javac**: нужен `InputStream`, не `OutputStream` |
| `@Serial private static final String serialVersionUID = "67"` | **Предупреждение** при `javac -Xlint:serial`, exit=0 в G1/03 |
| `@Serial private int readObject(ObjectInputStream)` | **Предупреждение**, не обязательный compiler-negative, exit=0 в G1/03 |
| `writeObject(new Object())` | Компилируется; **NotSerializableException** во время выполнения |
| Проверка инварианта после `defaultReadObject()` | Компилируется; **InvalidObjectException** во время выполнения |
| Фильтр `REJECTED` | Компилируется; **InvalidClassException** при чтении (filter rejection) |
| Обычный UID несовместим с дескриптором класса | **InvalidClassException** при чтении, но two-version test **NOT RUN** |

В [принятом G1 §7](../../docs/plans/CORE-I18N-SERIAL.md) перечислены **шесть независимых S_N01–S_N06 compiler-negative**, по одному самодостаточному Java-файлу. Роль 03 независимо проверила их локально с `javac --release 21 -XDrawDiagnostics`: каждый завершился с exit 1 и соответствующей тематической `compiler.err.*` категорией. Ещё **шесть L_N01–L_N06** относятся к CORE-I18N. Два отдельно скомпилированных ошибочных `@Serial`-случая завершились **exit 0 с предупреждениями** `compiler.warn.long.SVUID` и `compiler.warn.serial.method.unexpected.return.type` (во втором также предупреждение об отсутствии UID). Эти ключи — наблюдение **OpenJDK 21.0.12.1**, не переносимый текст ошибки для всех компиляторов. **12 отдельных компиляций с ошибками, две успешные компиляции с предупреждениями (1 + 2 диагностики) и исключения во время выполнения — разные категории**; такие случаи не входят в положительный runner, если не создан отдельный доказанный negative harness.

## 11. P1: следующие механизмы и честные ограничения (S28–S34)

**S28. Externalizable.** [Externalizable](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/Externalizable.html) расширяет Serializable, требует public writeExternal(ObjectOutput) и readExternal(ObjectInput). При чтении вызывается public no-arg самого класса, затем readExternal; разработчик задаёт формат, порядок и восстановление состояния предков вручную. В probe 02 Ext extends Parent сохраняет два int n=67 и p=99 в этом порядке, читает их тем же порядком; `external=2:67:99`: конструктор Ext вызван при создании и чтении, восстановлено и явно записанное поле предка. В G1 runtime round-trip не было, был компиляционный контрпример. Исторический A24.2 отдельно имел `external=2:67`.

**S29. Замещение и serialization proxy.** `writeReplace` выбирает объект, который будет записан, `readResolve` — объект, который вернётся при чтении; это ещё не полноценный proxy pattern. В proxy-дизайне вместо внутреннего объекта сохраняют отдельно определённое представление его значений, а при восстановлении строят допустимый объект через валидирующий путь, например конструктор. Один singleton readResolve лишь восстанавливает каноническую identity; не гарантирует замену всех уже размещённых ссылок (§4). Полный serialization-proxy с проверками и отдельный writeReplace round-trip **NOT RUN**; не приём недоверенных байтов.

**S30. ObjectInputValidation / factory фильтров.** Callback проверяет целый восстановленный граф (§6), фильтр принимает решения в процессе чтения (§8). JVM-wide factory из [ObjectInputFilter.Config](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/ObjectInputFilter.Config.html) вызывается при создании ObjectInputStream (current=null, requested=статический JVM-wide filter) и при setObjectInputFilter (current=текущий фильтр, requested=запрошенный). Factory определяет результирующий фильтр; один вызов setObjectInputFilter не является общей политикой композиции. По [API ObjectInputFilter.merge](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/ObjectInputFilter.html#merge(java.io.ObjectInputFilter,java.io.ObjectInputFilter)) REJECTED имеет приоритет, иначе ALLOWED если хотя бы один фильтр согласен, иначе UNDECIDED. Это нормативное описание механизма JEP 415, не рецепт настройки защиты. [JEP 415](https://openjdk.org/jeps/415) и [JEP 290](https://openjdk.org/jeps/290) как самостоятельные страницы на данном проходе недоступны (403); контракт проверен по Java21 API. Отдельный factory runtime и production configuration **NOT RUN**.

**S31. @Serial warnings.** [@Serial](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/Serial.html) имеет SOURCE retention, применяется к полям/методам. В осмысленном Serializable-контексте это serialVersionUID, serialPersistentFields, readObject, writeObject, readObjectNoData, writeReplace, readResolve; enum и Externalizable имеют ограничения на неиспользуемые члены. Аннотация не делает неверный hook работающим. Исторические WarnUID/WarnHook: exit 0 с одним и двумя предупреждениями соответственно (§10); ExtraSerial — одно отдельное предупреждение о поле, не третий случай @Serial. При `-Werror` предупреждения могут сделать сборку неуспешной; это политика компиляции, не безусловная ошибка языка. Новые warning-only прогоны не выполнялись.

**S32. serialPersistentFields / миграции.** Обычный класс может объявить `private static final ObjectStreamField[] serialPersistentFields`, задав имена и типы сохраняемых полей независимо от физического представления. В writeObject используют `putFields()` → `PutField.put(name, value)` → `writeFields()`, а в readObject — `readFields()` и `GetField.get(name, defaultValue)`; `defaulted(name)` отличает отсутствующее поле от сохранённого значения, равного default. Например, сохранить логическое поле `name` типа String после переименования внутреннего поля в label; добавить логическое int priority, для старого потока выбрать 67 при defaulted("priority"), а для нового восстановить реально сохранённое значение (включая 0). Сохранение UID=67 при совместимом изменении полей — осознанное решение; изменение типа существующего primitive-поля несовместимо, требуется явная стратегия версии/миграции. Нормативно [архитектура §1.5–1.7](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/serial-arch.html), [GetField](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/ObjectInputStream.GetField.html), [ObjectStreamField](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/ObjectStreamField.html), [выход §2.2](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/output.html), [версии §5](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/version.html). Отдельная страница PutField вернула 503, контракт сверялся по спецификации выхода и ObjectOutputStream. Two-build compatibility matrix **NOT RUN**.

**S33. writeUnshared/readUnshared/reset.** `reset()` сбрасывает состояние ранее записанных объектов (§4). `writeUnshared` заставляет записать новый объект на верхнем уровне вызова, но не запрещает ссылкам его полей использовать общие handles. В новом probe 02 один Pair с одним Plain внутри записан дважды через writeUnshared; чтение двумя readUnshared дало `unshared=true:true` (корни различны, вложенная ссылка общая). `readUnshared` отвергает back-reference как свой непосредственный результат и инвалидирует handle прочитанного объекта для будущих back-reference (ObjectStreamException по контракту); замещение readResolve, enum, Class и другие случаи не гарантируют глобальной уникальности результата. Специально для массива, возвращённого readResolve, API оговаривает shallow clone. Отдельный отрицательный readUnshared и полная матрица замещений **NOT RUN**.

**S34. Несериализуемый предок.** Сравните счётчики Parent/Child и сохранение состояния из §3/§5 с публичным no-arg Externalizable из S28. В первом случае Parent.p восстанавливается обычной инициализацией, во втором поле предка было явно включено в формат. Нормативная ошибка недоступного конструктора в новой трассе не исполнялась.

## 12. Прослеживаемость G1: 27 P0 / 7 P1 / 5 P2

В таблице указан **раздел объяснения и граница доказательства**, не «номер теста». Реальные метки stdout `S01–S20` описаны в принятом [G1 §6.2](../../docs/plans/CORE-I18N-SERIAL.md) и воспроизводятся уже опубликованным [SerializationProbe.java](../../examples/core/i18n-serialization/src/SerializationProbe.java) с [20-строчным эталоном](../../examples/core/i18n-serialization/serial.expected.stdout). Его интегрированный [CI #45184055313](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45184055313) completed/SUCCESS на `95bc9a0b329491a1e8b9670d4636760c88a47d88`.

| ID | Раздел, механизм и/или граница |
|---|---|
| S-01 | §1, §4 marker и стандартные поля, runtime graph и исключения |
| S-02 | §1 trusted local ByteArray streams |
| S-03 | §2 computed UID, явный UID 67 |
| S-04 | §2 ordinary UID mismatch и миграция; two-build NOT RUN |
| S-05 | §3 transient primitive/reference defaults и bypass initializer; probe 02 |
| S-06 | §3 static не в потоке |
| S-07 | §4 достижимый граф, child, null/String/unsupported runtime value |
| S-08 | §4 обычный цикл, §5 record cycle exception; probe 02 |
| S-09 | §4 общий handle, mutation/reset; probe 02 |
| S-10 | §4, §7 обычный Node без замещения — новый; readResolve может вернуть существующий singleton; probe 02 |
| S-11 | §8 метрики, nullable class и три статуса; probe 02 |
| S-12 | §8 InvalidClassException:filter |
| S-13 | §1, §10 NotSerializableException runtime |
| S-14 | §6, §10 paired private hooks, local/graph validation |
| S-15 | §5 first nonserializable superclass no-arg; probe 02 |
| S-16 | §5 record canonical constructor 1→2 |
| S-17 | §5 record components/defaults, canonical и ограничение обратной ссылки |
| S-18 | §7 enum name, UID0/hooks, same loaded class |
| S-19 | §9 native object stream != DTO/JSON |
| S-20 | §8, §9 запрет недоверенного deserialization |
| S-21 | §8, §11 filter status/factory, не доказательство безопасности |
| S-22 | §4 вложенный Object: null/String/NotSerializableException; probe 02 |
| S-23 | §2 record UID waiver, не универсальная совместимость; two-build NOT RUN |
| S-24 | §2 UID ordinary/record (67/0) |
| S-25 | §6, §10–11 @Serial SOURCE, paired hooks и предупреждения |
| S-26 | §5 record hooks ignored, replacement permitted; hook matrix NOT RUN |
| S-27 | §1, §6, §10 readObject возвращает Object |
| S28 | §11 P1 Externalizable public noarg и явный формат; probe 02 |
| S29 | §4, §11 P1 замещения и proxy; singleton actual, full proxy NOT RUN |
| S30 | §6, §11 P1 validation callbacks actual / factory нормативно |
| S31 | §10–§11 P1 @Serial warning-only, SOURCE, -Werror distinction |
| S32 | §2, §11 P1 persistent fields/version migrations; two-build NOT RUN |
| S33 | §4, §11 P1 writeUnshared/readUnshared/reset; bounded actual |
| S34 | §5, §11 P1 nonserializable superclass; actual Parent/Child |
| S35 | P2 hostile gadget chains **NOT CONSTRUCTED** |
| S36 | P2 public endpoints/untrusted serialized files **NOT CONSTRUCTED** |
| S37 | P2 cross-version/classloader compatibility matrix **NOT VERIFIED** |
| S38 | P2 JSON/Avro/Protobuf/Jackson integration **NOT VERIFIED** |
| S39 | P2 huge graph DoS/performance/JMH **NOT VERIFIED** |

## 13. Самопроверка перед собеседованием

| Условие | Ответ и причина |
|---|---|
| Parent.p=99 перед записью, initializer 67; Child.n=11, transient int=67. Каково состояние после чтения? | Parent.p=67, Child.n=11, transient=0; Parent ctor сработал, Child ctor/initializer нет (§3/5). |
| Plain.n=1 записали, изменили до 67, снова записали в тот же поток, затем reset и записали. | Первые два чтения: одна ссылка и 1; третье: новая ссылка и 67 (§4). |
| Rec(Holder) записан как корень, Holder.rec указывает на Rec. | При чтении Holder создаётся до канонического конструктора Rec; в этой схеме обратная ссылка null (§5). |
| InvalidClassException при чтении: обязательно UID? | Нет: UID mismatch обычного класса и REJECTED фильтра — разные причины; первая проверена нормативно, вторая actual (§2/8). |
| Неправильный тип UID с @Serial, присваивание Object в String без cast, поле Box с new Object(). | Соответственно предупреждение в историческом javac (при -Werror сборка может упасть), ошибка типов javac, runtime NotSerializableException (§1/10/11). |
| Обычный Plain и Canon с readResolve, возвращающим ONE: оба восстановятся новыми? | Нет. Plain — новый в этом примере, Canon — существующий ONE (§4). |

Полная исходная практика: [runner](../../examples/core/i18n-serialization/README.md), [G1 §6–7](../../docs/plans/CORE-I18N-SERIAL.md). Новые ограниченные наблюдения 02 и их исходник/команды — в [#400](https://github.com/Melchiorius/backend-interview-labs/issues/400); это не новые tracked упражнения и не JUnit-тесты.

## 14. Источники и границы доказательства

**A:** [Serializable API21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/Serializable.html), [ObjectInputStream API21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/ObjectInputStream.html), [ObjectInputFilter API21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/ObjectInputFilter.html), [Serialization spec: serial-arch](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/serial-arch.html), [input](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/input.html), [versioning](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/version.html), [security](https://www.oracle.com/java/technologies/javase/seccodeguide.html). Эти документы определяют обязательный Java SE21 контракт; строка конкретной ошибки или специфическая сборка не заменяют их.

**C — реально прочитанные широкие вопросы:** [Q-HRUDAY, Serialization & Deserialization](https://github.com/Hruday-Boppa/Core-Java-Interview-Questions-List/blob/main/README.md), [Q-TEAMLEAD](https://github.com/teamlead/java-interview-questions/blob/main/README.md) и [Q-CHERNYSHOV](https://github.com/ViacheslavChernyshov/java-interview-questions-and-answers/blob/master/eng/README.md) охватывают `Serializable`, UID, `transient`, кастомизацию и общий риск десериализации. **Точные вопросы** о waiver UID для record, `UNDECIDED`, JEP 415 и constructor-counters в проверенных банках **не подтверждены (C GAP)**; эти механизмы разобраны по спецификации, а не выданы за цитаты реальных интервью.

Исторический независимый аудит [A24.2](../../docs/audits/java-core-full-2026-11-24/A24.2-CORE-SERIAL.md) дополнительно прочитал [Java67](https://www.java67.com/2020/05/15-java-serialization-interview-questions-answers.html) и доступную часть [Skilled Coder](https://theskilledcoder.com/java-interview/serialization-interview-questions): широкие вопросы о полях, UID, Externalizable, конструкторах и валидации. Не считаем невидимый premium-текст прочитанным; не переносим ответ Java67 о declared type как норму. Это исторические C-свидетельства, не новые источники 02 и не оценка частоты. Исторические ExtraSerial наблюдения аудита: `ctor=2:1:67:67:0`, `resolve=true`, `external=2:67`, `nested=java.lang.Object`, `handles=true:1:false:67:false`, `recordCycle=2:true`, `undecided=ok`; один ожидаемый serial warning. Они не являются новым запуском автора.

**Граница проверенного G1:** на Debian GNU/Linux 13/OpenJDK 21.0.12.1 роль 01/04 выполнила [полный `SerializationProbe.java` §6.2](../../docs/plans/CORE-I18N-SERIAL.md): **20 stdout-строк S01–S20**, SHA-256 source `294a30fccdb899c1471d8fb38bd7ec74cf3aad32b493927dd47459d234d978a3`, output `fa00d160ce87c1c241f42948140086edd43636e3b30949e27de97affb6535608`. Позже роль 03 **независимо** воспроизвела полные исходники и 3/3 локальных positive runs, 12/12 отдельные compiler-negative и 2/2 предупреждения `@Serial` ([Issue #203, отчёт 03](https://github.com/Melchiorius/backend-interview-labs/issues/203#issuecomment-7101919732)). Отдельные локальные G1/03-прогоны **не являются** GitHub CI G2. Технический [PR #206](https://github.com/Melchiorius/backend-interview-labs/pull/206) уже интегрирован в авторскую ветку; [интегрированный CI #45184055313](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45184055313) completed/SUCCESS на `95bc9a0b329491a1e8b9670d4636760c88a47d88`. Это исторические результаты на указанных SHA, а не подтверждение последующих редакций.

**Actual 02 D-A24b (I):** Debian GNU/Linux 13 / Debian OpenJDK 21.0.12.1+1-1-deb13u1, строгая отдельная компиляция Probe.java `javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics`, exit 0, stdout/stderr пусты; JVM exit 0, девять stdout-строк (286 bytes), stderr пуст. SHA-256 source `fdc94ec00732393ec3396b5455af5908881dc20ac413c02609dfd736d8d039af`, stdout `859f6f2f66ccdb0507b56706d7ab60111b8675d3c9e05a2933ab5e3ec8e2e9f0`. Исходник и trace в Issue #400. Отдельно неизменённый joint verify.sh из пяти точно восстановленных по Git blob входов прошёл default (en_US/Etc/UTC), en_US/Pacific/Honolulu, tr_TR/Asia/Tokyo; каждая конфигурация exit 0, маркер и пустой внешний stderr. Это три JVM-конфигурации одной ОС, не три ОС и не широкий vendor matrix. Runner проверил 29/20 строк и исходные SHA-256; временный stdout удалён trap, отдельно не сохранялся. Нормативные ссылки (A) не равны actual I, интерпретации и примеры (B) не заменяют спецификацию.

**Атрибуция фактических проверок D-A24b.** В [отчёте 02 (Probe.java)](https://github.com/Melchiorius/backend-interview-labs/issues/400#issuecomment-7284281859) исходник имеет 137 LF-строк / 7102 bytes, его хеш и хеш вывода приведены выше. Отдельный холостой отрицательный контроль 02 возвращает false при отсутствии ожидаемого исключения, и это проверяется; он не демонстрирует тот же механизм ошибки, что собственные проверки 03. Исторические два случая warning-only в G1 — две успешные компиляции, всего три диагностики (1 + 2); предупреждение ExtraSerial отдельно, 24 ожидаемых отклонения workflow — другая группа.

**Actual 03 (I), отдельно от автора.** [Own.java](https://github.com/Melchiorius/backend-interview-labs/pull/401#issuecomment-7284667635): 130 LF / 7584 bytes, SHA-256 исходника `ba0a0323da7843cfccdc6d648aa9e28c7ce49079457d756e2c4d9e7cfe7a15b0`; stdout 9 LF / 450 bytes, SHA-256 `275ac09b4ce628cd426125197e17634d64f168852af96905c620c8adc041b8a8`. [Verify.java](https://github.com/Melchiorius/backend-interview-labs/pull/401#issuecomment-7284698386): 32 LF / 5340 bytes, SHA-256 исходника `ac2d8a484d95b56c8d39b2053cb0d0665f94d881b1e75eecfffd618330df6481`; stdout 9 LF / 349 bytes, SHA-256 `c44d537f4db635e9404dbe3ad1aa3de9faf8573dc41d47017a474ea6a146f1e0`. Это два разных опубликованных исходника одной роли, не два независимых ревью; Verify — более поздний сигнал передачи, не доказательство порядка реальных запусков или сохранности чужих временных файлов. Результаты не суммируются. В каждом отчёте Debian 13 / Debian OpenJDK 21.0.12.1, отдельный строгий javac `--release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics` exit 0 с пустыми stdout/stderr и JVM exit 0 с пустым stderr, одно локальное подавление serial warning для поля Box, не глобальное. Девять групп наблюдений в каждом отчёте — не девять JUnit-тестов. Собственные проверки Own/Verify ловят исключение только от проверяемой операции, сравнивают точный класс вне catch и отдельно подтверждают ошибку Failure/Fail при отсутствии ожидаемого исключения; это не сравнение identity объектов исключений.

В обоих опытах 03 Box с null/String проходит запись и чтение, а неподдерживаемый объект вызывает NotSerializableException: Own проверяет цепочку Box→Box→Object, Verify — Box→Object. Счётчики Parent/Child/initializer = 2/1/1, состояние p=67, n=11, transient 0/false/null, static 67; повторная запись через handle сохраняет 1, после reset — 67. Unshared-корни различны, вложенная ссылка общая; Own дополнительно проверяет nested.n=67, Verify — только общность ссылки. Обычный объект свежий с тем же значением, singleton с readResolve — существующий экземпляр. Для record, записанного корнем, обратная ссылка null и canonical count=2; Own дополнительно проверяет различие исходной и восстановленной identity record и holder. Verify этого отдельного условия не проверяет.

В Own парные hooks записывают int 11 и UTF ready, приоритеты callback 10/1; в Verify — int 19, приоритеты 5/1 (в Probe 02 — extra=1 и 2/1). Оба отчёта 03 подтверждают порядок local/high/low, а не все ограничения целого графа. Три статуса фильтра проверены на своих данных, при REJECTED точный класс InvalidClassException; Own дополнительно проверяет сам факт вызова фильтра, Verify отдельно этого не утверждает. Externalizable: два вызова конструктора, n=67 и явно восстановленное p=99; Own также проверяет приращение счётчика Parent на 2. Шесть вопросов §13 опираются на эти ограниченные предпосылки: конструкторы, handles, record, UID mismatch (нормативно) в отличие от отказа фильтра (actual), предупреждение компилятора в отличие от ошибки типов и исключения выполнения, обычная identity в отличие от singleton. Нормативные альтернативы при JEP 290/415 (403) и PutField (503) относятся к доступу 02 по Spec/API21; 03 сверял нормативное описание, не открывал новые HTTP-источники и не добавлял C-утверждений.

**Граница повторов runner и среды.** По отчёту 02 пять исполняемых входов восстановлены точно перед первым запуском; локальная транскрипция README исправлена до финальных повторов с полной шестипозиционной сверкой. В каждом отчёте 03 все шесть файлов сверены по Git blob и mode до/после запуска. Это реконструкция из коннектора при DNS-ошибке, не чистый clone. В каждом отчёте отдельно — default en_US/Etc/UTC, en_US/Pacific/Honolulu, tr_TR/Asia/Tokyo; прогоны не суммируются. В 02 wrapper передаёт JVM overrides языка, страны и часового пояса для en/tr; в обоих отчётах 03 дополнительно `LC_ALL=C`, native.encoding ASCII, wrapper `-Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8`, сняты JAVA_TOOL_OPTIONS/JDK_JAVA_OPTIONS/_JAVA_OPTIONS. Исходные флаги runner сохранены: I18N `-Djava.locale.providers=CLDR -Dsun.stdout.encoding=UTF-8`, SERIAL `-Dsun.stdout.encoding=UTF-8`. Свойство java.locale.providers равно CLDR/null соответственно; null не означает отсутствия провайдеров. Это JVM-конфигурации одной ОС, не матрица нативных локалей, поставщиков или версий.

В Own первоначальный Props.java (9 LF / 604 bytes) после runner дополнили измерением System.out.charset: финальный 10 LF / 676 bytes, SHA-256 `40efbf98c51e6cc61a550f3cdd6b651fe34229895635a5cfc8ed1d49e8fcb442`; повторили только его строгую компиляцию и шесть вспомогательных JVM, не runner. В Verify собственный Props.java (6 LF / 577 bytes, SHA-256 `0532bb80dbdd7720e66bc045685e0e559019ec931840584a9cbb2492056a5678`) измеряет свойства и Charset.defaultCharset, но не System.out.charset; результат Own сюда не переносится. В каждом отчёте runner завершился exit 0, внешний stderr пуст, marker 1 LF / 120 bytes, cmp успешен. Источники и fixtures совпали с G1 (у Java-исходников исключён только первый комментарий Theory). Внутри неизменённого verify.sh одна компиляция javac release21/UTF-8/Xlint:all проверяет exit и stderr, не Werror или compiler stdout; две JVM проверяются по exit/stderr, diff, wc 29/20 и SHA-256 actual + fixture против G1, затем trap удаляет временные результаты. Внешние Props, inventory и cmp — отдельные проверки. Полный фактический stdout отдельно не сохранён, повторного воспроизведения для его сохранения не было; 49 наблюдений на проход — не тесты и не 49 строк raw CI. Только небольшие собственные объекты и свежие доверенные локальные in-memory bytes; внешние/недоверенные входы исключены, безопасности приложения это не доказывает.

**NOT RUN ролью 03 (оба отчёта):** чистый clone, локальные Gradle/JUnit, все inline-фрагменты, повтор исторических 6 L + 6 S compiler-negative, двух warning-only случаев @Serial (3 диагностики) и отдельного ExtraSerial warning (не workflow24); runtime UID mismatch, полные матрицы UID/version/classloader/record hooks/replacement/proxy/callback/graph-validation/factory/negative readUnshared/locale/provider/vendor/OS, внешние форматы и frameworks, security/production/stress/DoS, GUI/HTTP/anchors, новое C research и P2. Это границы ранее опубликованной независимой практики; новых экспериментов или tracked упражнений при редакционном уточнении нет.

**NOT RUN автором 02:** чистый clone/Gradle/JUnit, все inline-фрагменты по отдельности, повтор всех 12 compiler-negative/двух warning-only, полный two-build/version/classloader/provider/vendor/OS matrix, UID mismatch runtime, отдельная проверка record hook-ignore, full proxy/validation callback matrix, filter factory runtime, отрицательный readUnshared, внешние форматы и framework integration, stress/DoS/production-hardening, GUI Obsidian/IDE, исчерпывающие внешние HTTP и anchors, новые C-утверждения. **Намеренно НЕ ВЫПОЛНЯЛИСЬ** десериализация внешних/недоверенных файлов или HTTP/сетевых байтов, gadget payloads и обходы фильтров. Исторические планы [CURRICULUM](../../docs/CURRICULUM.md) и [COVERAGE](../../docs/COVERAGE.md) не являются результатом этих запусков.
