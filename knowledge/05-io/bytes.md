# IO-BYTES — байты, текст, потоки и буферизация

**Java SE 21.** Особенности JDK и OpenJDK указываются отдельно. [Принятый план G1: IB01–40](../../docs/plans/IO-BYTES.md).

Представьте, что программа получает два байта. Это может быть число, часть изображения или закодированная буква. Сами байты не говорят, как их следует понимать. Более того, очередное чтение может вернуть только часть этих двух байтов. Чтобы не потерять данные, нужно различать представление, правила преобразования, границу чтения и границу жизни ресурса.

## S1. Что именно передаётся

### I01. Один текст — разные последовательности

Charset задаёт соответствие между последовательностями кодовых единиц Unicode и байтовым представлением. Encoding — выбранный способ представления текста в байтах; в контексте Java объект Charset описывает правила кодирования и декодирования. Locale отвечает за языковые предпочтения и форматирование, а не определяет автоматически формат входных байтов. См. [CORE-STRINGS §4](../01-java-core/strings.md) и [CORE-I18N §8](../01-java-core/internationalization.md).

Возьмём строку Aé😀. Её части имеют следующие представления (аналитические значения, не вывод терминала):

| Кодовая точка | UTF-16 units (hex) | UTF-8 bytes (hex) |
|---|---|---|
| U+0041 | 0041 | 41 |
| U+00E9 | 00E9 | C3 A9 |
| U+1F600 | D83D DE00 | F0 9F 98 80 |

Строка имеет три code points, четыре UTF-16 units и семь байтов при кодировании UTF-8. Это не три одинаковых по размеру элемента и не универсальный подсчёт визуальных символов. String.length() считает UTF-16 units независимо от внутреннего хранения String. Длина массива байтов после преобразования зависит от charset.

Фрагмент внутри метода, ожидаемые результаты по контракту, не новый запуск:

```java
String text = "A\u00E9\uD83D\uDE00";
byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
int units = text.length();                           // 4
int points = text.codePointCount(0, text.length());  // 3
int size = bytes.length;                            // 7
String decoded = new String(bytes, StandardCharsets.UTF_8);
```

Здесь и далее используем стандартные типы из java.io, java.nio.charset и при необходимости java.nio и java.util; фрагменты предполагают соответствующие imports. Для данной корректной строки decoded.equals(text) истинно. Из [String SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/String.html) не следует, что произвольная Java-строка или любой массив байтов обратимы в любой кодировке (I07).

Почему недостаточно всегда выбирать UTF-8? Если отправитель записал é в UTF-8, это C3 A9. Декодирование тех же байтов в ISO-8859-1 даст две кодовые точки U+00C3 и U+00A9. Обе последовательности формально допустимы в соответствующих кодировках; исключения может не быть, но смысл изменился. Выбираем charset по согласованному формату, а не по тому, удалось ли прочитать данные без ошибки. StandardCharsets.UTF_8 и ISO_8859_1 гарантированно доступны на Java SE ([StandardCharsets](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/charset/StandardCharsets.html)).

Порядок байтов и BOM тоже входят в формат: для U+0041 UTF-16BE даёт 00 41, UTF-16LE — 41 00. По [Charset SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/charset/Charset.html) UTF-16 при декодировании использует начальный BOM для определения порядка, без него предполагает big-endian; при кодировании пишет big-endian с BOM. UTF-16BE/LE имеют заданный порядок и при декодировании начальный BOM трактуют как U+FEFF, не как переключатель порядка. UTF-8 не нуждается в выборе порядка байтов; начальная последовательность EF BB BF представляет U+FEFF и не обязана автоматически удаляться обычным UTF-8 декодером. Решение о допустимости и удалении BOM определяется форматом; отсутствие BOM не устанавливает кодировку.

### I02. Какой default действует в Java 21

До JDK18 выбор default charset зависел от окружения и платформы. Начиная с JDK18 обычный default — UTF-8, если реализация не установила иное. Java SE21 Charset.defaultCharset() описывает эту границу; [Oracle JDK21 Migration Guide](https://docs.oracle.com/en/java/javase/21/migrate/preparing-migration.html) объясняет поддерживаемые варианты запуска file.encoding=UTF-8 и file.encoding=COMPAT (прежний выбор), а native.encoding помогает узнать кодировку, которую определило окружение. Произвольные значения file.encoding не являются поддерживаемым способом настройки. Не рассчитывайте, что изменение свойства через System.setProperty в запущенной JVM перенастроит default или уже созданные кодеры.

Различайте четыре решения:

| Контекст | Что определяет кодировку |
|---|---|
| Чтение данных | Контракт источника и выбранный decoder |
| Default charset | Версия, реализация и поддерживаемая стартовая конфигурация VM |
| Консоль / stdout / stderr | Свойства конкретных потоков и среды; Console может отсутствовать |
| Java-исходник | Кодировка, с которой javac читает файл |

Например, javac -encoding UTF-8 не устанавливает кодировку сетевого сообщения или System.out. Console.charset() относится к конкретной доступной консоли; нельзя без проверки вызывать его у результата System.console(), который может быть null. Конструктор OutputStreamWriter(out) использует default, но если out — PrintStream, выбирает charset этого PrintStream. См. [Console SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/Console.html), [OutputStreamWriter SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/OutputStreamWriter.html), [JDK21 encodings](https://docs.oracle.com/en/java/javase/21/intl/supported-encodings.html).

Условная команда для изучения настроек собственной VM (не выполнена в этой статье):

```bash
java -XshowSettings:properties -version
```

Проверяем реальную версию и свойства file.encoding/native.encoding, но не выводим из них автоматически кодировку внешних данных. JEP400 — изменение с JDK18; прямой текст JEP не был доступен в G1, здесь используем контракт SE21 и доступное руководство JDK21. Для независимого от среды обмена задаём charset явно по формату.

## S2. Чтение и запись: контракт, а не размер запроса

### I03. Четыре базовых типа

| Тип | Что принимает или возвращает |
|---|---|
| InputStream | Байты, один или диапазон byte[] |
| OutputStream | Записывает байты |
| Reader | Кодовые единицы UTF-16, один или диапазон char[] |
| Writer | Записывает кодовые единицы UTF-16, в том числе из String |

Reader может читать уже существующую String, без всякого преобразования из байтов. InputStream может читать массив в памяти, не ожидая внешнего устройства. Поэтому ни обязательное декодирование любого Reader, ни блокирующее ожидание каждого вызова I/O не следуют из иерархии. Потоки java.io описывают последовательность ввода/вывода с текущей позицией; java.util.stream.Stream — абстракция вычислительного конвейера над элементами, не тот же интерфейс.

Для копирования изображения без изменения представления нужен байтовый путь. Для поиска строки в текстовых данных выбирают согласованное декодирование, затем Reader и операции над текстом. Произвольное превращение бинарного содержимого в String может потерять данные.

Почему InputStream.read() возвращает int, хотя читает byte? Он должен передать 256 возможных значений и особый результат конца входа — EOF. Поэтому FF (byte со знаковым значением -1) при успешном одиночном чтении возвращается как 255, а EOF — как -1. Reader.read() аналогично возвращает кодовую единицу 0..65535 либо -1; U+FFFF даёт 65535, не EOF.

Контраст компиляции (внутри метода с throws IOException, не исполненный javac):

```java
byte b = in.read(); // ошибка: int нельзя неявно присвоить byte
```

Исправлять это одним cast неправильно: (byte)255 и (byte)-1 совпадают. Сначала проверяем int на -1, затем при необходимости сужаем до byte. Для Reader проверяем EOF до преобразования в char. Одна единица Reader не обязательно полный code point, см. I01.

У записи другое правило: OutputStream.write(int) использует младшие 8 бит, Writer.write(int) — младшие 16. Значение 0x143 даёт байт 43 hex в первом случае и U+0143 во втором. Ни один метод не возвращает число записанных элементов; при нормальном завершении записан предусмотренный контрактом диапазон, при ошибке часть данных уже может уйти вниз по цепочке. Нет автоматического отката. См. [InputStream](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/InputStream.html), [Reader](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/Reader.html), [OutputStream](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/OutputStream.html), [Writer](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/Writer.html), [JLS §5.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-5.html#jls-5.2).

### I04. Неполное чтение и старые данные в буфере

Пусть источник содержит FF 43 44. В нашей условной модели он отдаёт не более двух байтов за один bulk read. Буфер длиной 4 изначально заполнен AA. Каждый вызов запрашивает 4 байта начиная с индекса 0.

| Вызов | read(buffer) | Буфер после вызова (hex) | Действительные новые данные |
|---|---:|---|---|
| 1 | 2 | FF 43 AA AA | FF 43 |
| 2 | 1 | 44 43 AA AA | 44 |
| 3 | -1 | 44 43 AA AA | Нет |

Положительный результат меньше размера буфера — обычное неполное чтение, не EOF. За пределами фактически записанного префикса могут остаться предыдущие значения. Если каждый раз писать весь buffer, вывод будет FF 43 AA AA 44 43 AA AA вместо FF 43 44. Именно фактический count устанавливает границу.

```java
static void copy(InputStream in, OutputStream out) throws IOException {
    byte[] buffer = new byte[4];
    int n;
    while ((n = in.read(buffer)) != -1) {
        out.write(buffer, 0, n);
    }
}
```

Этот метод заимствует потоки, не закрывает и не flush их: жизненный цикл определяет вызывающий код. Буфер положительной длины, источник в рамках обычного контракта InputStream для положительного запроса возвращает положительное число или EOF (либо бросает исключение). Метод рассчитан на конечный источник; он не задаёт ограничение суммарных байтов и не завершится по границе сообщения, если EOF не поступит. При необходимости ограничения нужен другой протокол цикла (I05). Для Reader/Writer тот же принцип, но буфер char[], а count измеряет units.

Как и при работе с [массивами](../01-java-core/arrays.md), для read(b, off, len) проверяются null и допустимый диапазон: off >= 0, len >= 0, off <= b.length - len. Проверка не должна переполнять int при сложении. При корректных аргументах базовый InputStream.read(b,off,0) возвращает 0 даже у конца входа, не извлекая байт. Reader имеет аналогичный контракт нулевой длины. Есть **документированное исключение**: ByteArrayInputStream.read(b,off,0) в EOF возвращает -1, в отличие от базового метода. [API ByteArrayInputStream](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/ByteArrayInputStream.html) прямо оговаривает это, а [OpenJDK 21 GA, L161–184](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/io/ByteArrayInputStream.java#L161-L184) проверяет EOF раньше нулевой длины. Это свойство конкретного класса, не правило всех overrides. Запрос длины 0 не годится для проверки EOF или цикла копирования.

available() — оценка числа байтов, которые можно прочитать или пропустить без блокировки; базовая реализация возвращает 0. Это не длина данных. У конечного учебного источника можно оставить available() == 0 и успешно прочитать FF 43 44. ByteArrayInputStream.available() даёт оставшиеся байты именно в его массиве, но это особенность класса. Reader.ready() == true гарантирует, что очередное чтение не заблокируется ради ввода; false не гарантирует блокировку и не устанавливает EOF. Не выделяем массив размера available() для чтения всего входа и не завершаем цикл по ready()==false.

### I05. Когда нужен весь вход, а когда ровно N байтов

| Операция InputStream | Нормальное завершение | Ограничение |
|---|---|---|
| readNBytes(n) | Массив длиной до n, короче при EOF | Запрос ограничен n, но размер должен быть разумным |
| readNBytes(b,off,n) | Число прочитанных, не более n | Не гарантирует заполнения диапазона |
| readAllBytes() | Доступные оставшиеся байты до EOF | Может потребовать большую память, не для неопределённого входа |
| transferTo(out) | long — количество переданных байтов до EOF | Ни источник, ни sink автоматически не закрываются |
| skip(n) | Число реально пропущенных, может быть меньше n или 0 | Для базового метода n<=0 даёт 0; overrides могут иначе обрабатывать отрицательные n |
| skipNBytes(n) | При нормальном возврате пропущено ровно n для положительного n | EOFException при недостатке; базовый метод при n<=0 ничего не пропускает |

Reader.transferTo(Writer) передаёт units и также не закрывает участников; Reader.skip(n) при отрицательном n имеет иной контракт — IllegalArgumentException. См. точные методы [InputStream SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/InputStream.html) и [Reader SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/Reader.html).

Если протокол требует ровно четыре байта, а конечный источник содержит три, readNBytes(4) возвращает три. Вызвавшая сторона обязана отклонить неполное поле:

```java
byte[] field = in.readNBytes(4);
if (field.length != 4) {
    throw new EOFException("Incomplete field");
}
```

Предполагаем, что IOException передаётся вызывающему коду; значение 4 — заранее известная безопасная длина. После исключения нельзя считать, что позиция входа восстановлена. Для skipNBytes(4) над свежим источником из трёх байтов точный пропуск завершится EOFException; ранее пропущенные байты не возвращаются. Аналогично transferTo может оставить частичный вывод при IOException. Это не транзакции.

Особый нюанс базового read(b,off,len): его реализация вызывает read() последовательно. Если первый read() бросил IOException, bulk вызов пробрасывает её. Если первый вернул байт 67, а следующий бросил IOException, базовая реализация обрабатывает позднюю ошибку как конец частичного чтения и возвращает 1 с байтом 67. Это **implementation requirements метода InputStream**, не обещание для любого override (например, собственного bulk read или файлового класса). Отрицательный sentinel — штатный конец, исключение — ошибка; из частичного результата не узнаём причину без контракта конкретного источника. Следующее чтение не обязано исправить ошибку.

Memory streams полезны для проверяемых примеров. ByteArrayInputStream не копирует переданный массив: если до чтения заменить его первый байт с 67 на 68, без конкурентного доступа, свежий read() увидит 68. ByteArrayOutputStream накапливает данные в растущем буфере; toByteArray() возвращает новый массив действительных данных. Изменение такого snapshot не изменяет внутренний буфер. reset() обнуляет логическое количество данных, не обещая освобождения ёмкости. У обоих классов close() не мешает дальнейшему использованию их методов; это не универсальный контракт потоков. [ByteArrayInputStream](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/ByteArrayInputStream.html), [ByteArrayOutputStream](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/ByteArrayOutputStream.html). В отличие от [CORE-SERIAL](../01-java-core/serialization.md) здесь нет объекта сериализации, только собственные байты.

Фиксированный буфер ограничивает память одной порции, не общий объём. Если каждую порцию добавлять в BAOS, сумма растёт. Для ограниченного сообщения из недоверенного источника сначала проверяем заявленный размер и верхний предел; при неизвестной длине учитываем фактически прочитанное. Например, для установленной границы 67 байтов можно принимать порции до остатка лимита, а при исчерпании лимита выполнить отдельно согласованную проверку конца или лишнего байта, если формат этого требует. Не выдаём усечение за полное сообщение; не блокируемся на поиске EOF на постоянном соединении. Граница сообщения, ожидание и отмена — последующие IO-NET/IO-ASYNC. Здесь нет практики с бесконечным потоком или давлением на память.

## S3. Переход между байтами и текстом

### I06. Почему граница read не является границей символа

InputStreamReader декодирует байты в units, OutputStreamWriter кодирует units в байты. Это адаптеры, а не просто дополнительная ёмкость. Один read() InputStreamReader может прочитать из исходного InputStream больше байтов, чем потребовалось для возврата одной единицы. Если затем читать напрямую из InputStream, можно пропустить данные, уже взятые адаптером. Аналогично не следует произвольно смешивать запись в Writer и исходный OutputStream. Один владелец, согласованный порядок и одна цепочка преобразования.

Пусть две порции из учебного источника содержат C3 и A9 соответственно. Для UTF-8 это части é. Если сделать два независимых new String(part, UTF_8), первый увидит незавершённую последовательность, второй — байт продолжения без начала. При replacement получим не é. Склеить уже повреждённые строки поздно.

Участники схемы — исходный поток, один декодер на всю последовательность и потребитель текста. Стрелки обозначают передачу данных, не взаимно однозначное соответствие числа вызовов.

```mermaid
flowchart LR
    B1["C3"] --> D["Один декодер UTF-8"]
    B2["A9"] --> D
    D -->|"U+00E9"| R["Потребитель текста"]
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d,font-size:13px;
    class B1,B2 initial;
    class D,R active;
```

Неполная последовательность сохраняется в буфере и/или состоянии механизма декодирования до продолжения. Декодер должен различать «ещё нужны байты» и «вход окончился посреди последовательности». [InputStreamReader SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/InputStreamReader.html) документирует read-ahead, но не точное число внутренних чтений.

На выходе та же проблема с surrogate pair: D83D и DE00 — две units одного U+1F600. Если кодировать их отдельно как две строки, обе содержат незавершённую/неправильную пару. Один OutputStreamWriter может принимать их в отдельных вызовах. Аналитический пример над собственным массивом:

```java
ByteArrayOutputStream sink = new ByteArrayOutputStream();
try (Writer w = new OutputStreamWriter(
        sink, StandardCharsets.UTF_8.newEncoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT))) {
    w.write(0xD83D);
    w.write(0xDE00);
}
byte[] result = sink.toByteArray(); // ожидается F0 9F 98 80
```

Предполагаем нормальное завершение; close завершает преобразование и закрывает owned sink, у BAOS close специально без эффекта. Не требуем, чтобы после первого или второго write все байты уже появились в sink. Состояние кодера может содержать ожидающую unit; flush адаптера не эквивалентен концу ввода кодера. Если осталась незавершённая пара, строгий кодер при завершении может сообщить ошибку. Не разрываем кодер посреди логического текста.

### I07. Восстановление повреждённых данных или отказ?

Malformed input — некорректная последовательность для исходного представления. Unmappable — корректное входное значение, не имеющее представления в целевом charset. Например:

| Вход | Операция | Строгий ожидаемый результат |
|---|---|---|
| Только C3, EOF | UTF-8 decode | MalformedInputException |
| U+00E9 (é) | US-ASCII encode | UnmappableCharacterException |
| Один high surrogate без low | UTF-8 encode, конец | MalformedInputException |

Unmappable не следует путать с повреждённым UTF-8. При наличии полного C3 A9 декодирование é корректно; лишь попытка представить его в ASCII неудачна. Политики отдельно задаются для malformed и unmappable: REPORT сообщает об ошибке (CoderResult при пошаговом API, исключение при convenience API или соответствующем адаптере), REPLACE подставляет replacement, IGNORE пропускает проблемный вход. Две последние теряют информацию; не являются строгой валидацией. Конкретный replacement зависит от кодера и настройки, не всегда '?'.

У String есть разные контракты перегрузок. Конструктор new String(bytes, Charset) заменяет некорректные и непредставимые последовательности; getBytes(Charset) также использует замену. Для перегрузок с именем кодировки или без charset спецификация оставляет поведение на недопустимых байтах (декодирование) либо непредставимых строках (кодирование) неопределённым. В частности, новый String из одного C3 с UTF_8 (Charset) даст replacement U+FFFD в данном стандартном UTF-8 случае, а не ошибку. Обратное кодирование такого String не вернёт исходный C3. См. [String SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/String.html), [CodingErrorAction](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/charset/CodingErrorAction.html).

Charset.newDecoder()/newEncoder() создают кодеры с REPORT по умолчанию. Но convenience методы Charset.encode/decode используют replacement, а не тот же строгий режим. Конструкторы адаптеров тоже не одинаковы: в pinned OpenJDK21 GA [StreamDecoder L285–290](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/sun/nio/cs/StreamDecoder.java#L285-L290) и [StreamEncoder L265–270](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/sun/nio/cs/StreamEncoder.java#L265-L270) путь через Charset строит REPLACE-кодер. Это конкретная реализация GA, не доказательство одинакового поведения всех конструкторов/версий. Для строгого контракта передаём явно настроенный decoder или encoder.

```java
CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT);
try (Reader r = new InputStreamReader(
        new ByteArrayInputStream(new byte[] {(byte) 0xC3}), decoder)) {
    r.read(); // ожидается MalformedInputException: вход завершён на C3
}
```

Это аналитическая трасса с ожидаемым IOException, не выполненная проверка. В вызывающем коде обрабатываем нужную ошибку, а не трактуем её как EOF. Для строгой проверки целого небольшого массива можно использовать decoder.decode(ByteBuffer.wrap(bytes)); при REPORT он бросает CharacterCodingException соответствующего вида. Аналогично US_ASCII.newEncoder().encode(CharBuffer.wrap("é")) со стандартным REPORT должен отклонить é. Валидный контроль, например "C" в ASCII, должен проходить: отклонение всего ввода не является корректной валидацией. Даже REPORT не обнаружит ошибочно выбранный charset, если байты допустимы в нём.

### I08. Что происходит с незавершённой последовательностью

Charset — неизменяемое и безопасное для совместного использования описание; CharsetDecoder и CharsetEncoder — изменяемые автоматы с состоянием операции, не thread-safe. Не используем один такой объект одновременно для разных входов. В обычной программе адаптер из I06 скрывает большую часть управления; низкоуровневый coder нужен, если управляем порциями самостоятельно.

Минимальная модель ByteBuffer: position указывает следующий элемент, limit — границу доступного для чтения диапазона, remaining = limit - position. После частичного декодирования важно сохранить остаток. Например, в буфере доступен только C3. decode(in,out,false) возвращает UNDERFLOW, потому что для UTF-8 не хватает следующего байта; незавершённый вход остаётся непотреблённым. compact() переносит остаток к началу и переводит буфер в режим пополнения; добавляем A9, flip() снова задаёт диапазон чтения. Буфер имеет достаточно места для полной последовательности. Не clear() с потерей C3, не reset() декодера на каждой порции.

Следующая схема показывает состояния управляющего цикла, стрелки — решения по CoderResult. "Конец" устанавливает источник, а не сам UNDERFLOW.

```mermaid
flowchart TB
    I["Свежий или reset coder"] --> D["decode(false), пока возможен ввод"]
    D -->|"OVERFLOW"| O["Забрать выход"]
    O --> D
    D -->|"UNDERFLOW, ввод возможен"| U["Сохранить остаток, пополнить"]
    U --> D
    D -->|"UNDERFLOW, источник завершён"| F["decode(true)"]
    F -->|"OVERFLOW: забрать выход"| F
    F -->|"UNDERFLOW"| L["flush()"]
    L -->|"OVERFLOW: забрать выход"| L
    L -->|"UNDERFLOW"| E["Операция завершена"]
    D -->|"Ошибка при REPORT"| X["Отклонить вход"]
    F -->|"Ошибка при REPORT"| X
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d,font-size:13px;
    classDef release fill:#dbeafe,stroke:#2563eb,color:#1e3a8a,font-size:13px;
    class I initial;
    class D,O,U,F,L active;
    class E release;
```

OVERFLOW означает недостаток места в выходном буфере: забираем уже полученное, освобождаем место и продолжаем с тем же состоянием. UNDERFLOW означает отсутствие достаточного входа для дальнейшего продвижения, не всегда EOF. Для конечной порции передаём true; остаток неполной последовательности при REPORT теперь ошибка. После успешного финального decode(true) с UNDERFLOW вызываем flush для вывода внутреннего состояния; при OVERFLOW flush повторяется после освобождения выхода. Не смешиваем flush coder с flush Writer. Если встречаем ошибку при REPORT, обрабатываем CoderResult (например, throwException()) и завершаем эту операцию. Для другой независимой операции — свежий или корректно reset coder. Аналогично encode с CharBuffer, сохраняя high surrogate при разрыве пары. См. [CharsetDecoder SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/charset/CharsetDecoder.html) и [CharsetEncoder SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/charset/CharsetEncoder.html). Не требуется вручную реализовывать NIO цикл в R01; здесь важно понять модель.

## S4. Буферизация и границы текста

### I09. Зачем нужна дополнительная память

Буфер группирует операции передачи. Представим условный sink, у которого каждый вызов записи имеет фиксированную цену C плюс цену обработки байтов. Четыре одиночных вызова могут иметь цену 4C, один вызов на четыре байта — C при том же объёме. Это модель, не измерение. Реальная цепочка может уже иметь буфер, использовать memory sink, копировать данные или вызывать ОС иначе.

BufferedInputStream получает порции байтов из InputStream и хранит непрочитанные данные. BufferedReader хранит units и добавляет операции со строками. BufferedOutputStream группирует байты, BufferedWriter — units. В цепочке Writer → OutputStreamWriter → OutputStream буфер Writer группирует входные units перед кодированием, а OutputStreamWriter сам буферизует выходные байты; эти буферы решают не одну задачу. Размер задают с учётом допустимой памяти, задержки выдачи и характера запросов. Больший буфер не гарантирует ускорения, может увеличить память и задержать передачу.

У BufferedOutputStream.write(byte[],off,len) при размере запроса не меньше внутреннего буфера накопленные данные передаются вниз, а большой диапазон записывается напрямую. BufferedReader.read(char[],off,len) может читать непосредственно в массив вызывающего, если внутренний буфер пуст, mark недействителен и запрос достаточно велик. BufferedReader при большом readAheadLimit может выделить больший буфер. Не утверждаем, что каждый байт обязательно проходит через каждый буфер или что размер внутреннего массива неизменен. [BufferedOutputStream](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/BufferedOutputStream.html), [BufferedReader](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/BufferedReader.html).

Участники следующей схемы — приложение, BufferedOutputStream и наблюдаемый sink в памяти. Стрелки показывают передачу данных и результат двух последовательных действий. Буфер имеет ёмкость 4. Пишем 67 и 68, вызываем flush(), затем пишем 69 и close(). Ожидаемые байты после flush — 43 44 hex, после close — 43 44 45. Проверять будем фактический результат и факт close у нижнего ресурса, не число внутренних вызовов и не обязательное отсутствие байтов до flush.

```mermaid
flowchart LR
    A["Приложение: 67, 68"] --> B["BufferedOutputStream"]
    B -->|"flush: передача вниз"| C["Sink: 43 44"]
    D["Затем 69 и close"] --> B
    B -->|"завершение"| E["Sink: 43 44 45, закрыт"]
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d,font-size:13px;
    classDef release fill:#dbeafe,stroke:#2563eb,color:#1e3a8a,font-size:13px;
    class A,D initial;
    class B,C active;
    class E release;
```

Стрелки показывают два последовательных действия над одной цепочкой и ожидаемое состояние нижнего owned sink. По контракту OutputStream.flush() передаёт буферизованные данные назначению; когда назначение — абстракция ОС, это не обещание физической записи на накопитель. Базовые flush/close у OutputStream сами по себе ничего не делают; конкретные реализации имеют собственные обязанности. У BufferedOutputStream flush передаёт данные и flush нижнего потока; close через FilterOutputStream выполняет завершение с flush и закрытием. IOException возможен. Это не fsync, не подтверждение получения другой стороной, не гарантия атомарной записи. См. [OutputStream SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/OutputStream.html) и [FilterOutputStream SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/FilterOutputStream.html).

mark/reset — ограниченная возможность повторно прочитать участок, не произвольное перемещение по файлу. Сначала markSupported(); базовый InputStream не поддерживает mark, reset бросает IOException. BufferedInputStream поддерживает mark(readlimit): отметка сохраняет позицию, readlimit — допустимое число байтов до возможной утраты отметки. Например, при mark(4), чтении двух байтов и reset в поддерживающем буфере снова читаем первый. Если прочитать больше лимита, отметка может быть утрачена; не требуем, что ровно на следующем байте reset всегда завершится ошибкой. У BufferedReader лимит измеряется units, а не байтами; его API допускает отказ reset уже при достижении лимита. ByteArrayInputStream поддерживает mark/reset, readAheadLimit не имеет смысла для его доступного массива. [BufferedInputStream](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/BufferedInputStream.html), [BufferedReader](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/BufferedReader.html). Прямой доступ, channels и persistence — IO-FILES.

### I10. Строка без разделителя не сохраняет исходный текст

BufferedReader.readLine() выделяет строку до CR, LF, CRLF или EOF, если были прочитаны units. Разделитель исключается из результата. Условный вход из StringReader: "A\r\n\nB\rC".

| Вызов | Результат | Причина завершения |
|---|---|---|
| 1 | "A" | CRLF |
| 2 | "" | LF |
| 3 | "B" | CR |
| 4 | "C" | EOF после данных |
| 5 | null | EOF без новых данных |

Пустая строка — данные, не конец. После readLine нельзя восстановить точные разделители или узнать, заканчивалась ли последняя строка переводом строки, только по последовательности результатов. Для байтового сохранения используем байтовое копирование; для текстового сохранения разделителей выбираем соответствующий алгоритм вместо readLine. У BufferedWriter.newLine() и PrintWriter.println() разделитель зависит от платформы. Если протокол требует CRLF, записываем согласованные "\r\n"; если требует LF — "\n", а не надеемся на платформенный newLine.

readLine() может накапливать сколь угодно длинную строку до разделителя или EOF. Размер BufferedReader не устанавливает максимальную длину строки. Для входа с пределом 67 units, например, контролируем длину собственной ограниченной сборки строки и отклоняем превышение, а не вызываем неограниченный readLine и проверяем только после большой аллокации. Реализация разбиения должна учитывать CRLF при разрыве порции и контракт формата. Здесь читаем лишь собственную короткую строку.

BufferedReader.lines() создаёт java.util.stream.Stream<String>, чтение производится лениво при terminal operation. IOException оборачивается в UncheckedIOException. Используем Stream, пока Reader открыт, не читаем из Reader параллельно с потреблением конвейера; после terminal operation нельзя полагаться на его конкретную позицию. Само закрытие Stream не имеет документированной гарантии закрыть этот Reader. Ресурс Reader должен иметь собственную область владения. См. [BufferedReader SE21, readLine / lines](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/BufferedReader.html).

## S5. Владение и ошибки записи

### I11. Кто закрывает цепочку?

Владелец ресурса отвечает за его завершение. Если метод получил поток от вызывающего кода на время операции, он заимствует его и не должен закрывать без соглашения. Если метод сам создал поток для полного завершения работы, он обязан освободить ресурс и корректно обработать ошибки. Closeable.close() должен быть без эффекта при повторном закрытии уже закрытого ресурса; AutoCloseable не требует идемпотентности всех реализаций. Нельзя вывести из no-op close BAOS возможность снова использовать произвольный закрытый Writer или InputStream.

Стандартные wrappers из I06/I09 закрывают нижний поток при закрытии верхнего. При передаче владения это удобно, при заимствовании — опасно: закрытие BufferedReader над общим InputStream может сделать вход недоступным другим потребителям. Не закрывать wrapper тоже не универсальное решение, поскольку он может иметь непрочитанные данные или незавершённый кодер. Согласуйте владельца всей цепочки и момент завершения. Пример с отдельным приобретением двух ресурсов:

```java
static void writeOwned() throws IOException {
    try (OutputStream sink = new ByteArrayOutputStream();
         Writer text = new BufferedWriter(
                 new OutputStreamWriter(sink, StandardCharsets.UTF_8))) {
        text.write("C");
    }
}
```

Схема намеренно использует только память. При ошибке создания text ресурс sink уже зарегистрирован в try-with-resources и будет закрыт. В успешной цепочке закрывается text, затем sink; для данного Closeable повторное закрытие после успешного close не имеет эффекта. Для произвольной цепочки и отказа конструктора промежуточного wrapper нужно отдельно установить владение всеми успешно приобретёнными ресурсами; единое вложенное выражение без регистрации нижнего ресурса не даёт общей гарантии cleanup при отказе конструктора. При ошибке тела и последующей ошибке close TWR сохраняет primary и добавляет подходящие ошибки закрытия как suppressed; точная языковая механика и случаи нескольких ошибок уже подробно разобраны в [CORE-RESOURCES](../01-java-core/resources.md) и [CORE-EXCEPTIONS](../01-java-core/exceptions.md), [JLS §14.20.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-14.html#jls-14.20.3). Не заменяем IOException пустым catch или вызовом flush без close. Если close бросил ошибку, не делаем вывод, что все ресурсы гарантированно освобождены или данные сохранены.

Особые типы PrintWriter и PrintStream удобны для форматированного вывода, но обычные операции записи не распространяют IOException так, как Writer и OutputStream. Они предоставляют состояние ошибки и checkError(), который при открытом потоке выполняет flush. В частности, в [pinned OpenJDK21 GA PrintStream.write, L587–591](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/java.base/share/classes/java/io/PrintStream.java#L587-L591) InterruptedIOException обрабатывается восстановлением interrupt status вместо установки обычного error flag. Поэтому checkError не универсальный журнал всех отказов. Конструкторы могут бросить исключение, unchecked failures тоже не исключены.

| Свойство | PrintWriter | PrintStream |
|---|---|---|
| Данные | Текст и форматирование | Форматирование и запись raw bytes |
| При включённом autoFlush | println / printf / format | Запись массива байтов, println или запись newline character/byte |
| Проверка обычного IOException | checkError | checkError |

autoFlush необходимо явно учитывать при выборе конструктора; не означает flush после любого write и не обеспечивает долговечность. Символ LF внутри write у PrintWriter сам по себе не запускает обещанный autoFlush. Для PrintStream печать текста использует кодирование, но write(byte[]) записывает сырые байты. [PrintWriter SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/PrintWriter.html), [PrintStream SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/PrintStream.html).

В R01 проверяется собственный Writer, который намеренно бросает IOException из write. После записи через PrintWriter проверяем checkError()==true, а для обычного StringWriter с тем же текстом — false. Такой контроль показывает контракт ошибки, а не отсутствие проблем во всяком выводе или гарантию сохранения данных. Если требуется надёжно передать причину ошибки вызывающему коду, выбираем API с подходящим контрактом IOException вместо предположения «print завершился, значит запись успешна».

## R01. Проверяем байты и текст на конечном входе

Исполняемый пример: [README и команда запуска](../../examples/io/bytes/README.md). Один [ByteTextProbe](../../examples/io/bytes/src/ByteTextProbe.java) проверяет пять связанных случаев над собственными короткими массивами и строками, без внешнего источника. Проверка строится на действительных read counts, байтах, исключениях и состояниях, не на ожидании таймаута или скорости. [Принятый план §5](../../docs/plans/IO-BYTES.md).

| Case | Проверяемые условия |
|---|---|
| C01 | Собственный cap2 InputStream с проверкой null/range и нулевой длины: FF=255 и отдельный EOF=-1, counts 2/1/-1 на буфере4, available=0 при данных, точный prefix FF4344. Нулевая длина custom в EOF=0, BAIS=-1. Reader U+FFFF=65535 и EOF=-1; write(0x143) даёт 43 hex и U+0143. |
| C02 | readNBytes(4) над свежим входом из трёх байтов даёт 3 и затем EOF; обычный skip до 4 возвращает фактический пропуск в контролируемом helper, отдельный skipNBytes(4) бросает EOFException с уже потреблённым входом. transferTo=3, данные совпадают, tracking source/sink не закрыты до явного close, закрыты после. BAIS alias 67→68, BAOS snapshot не изменяет внутреннее значение 67; no-op close в памяти. |
| C03 | Aé😀 → 41C3A9F09F9880, 4 units/3 points. Cap1 источник фиксирует фактические положительные bulk read sizes, один REPORT Reader восстанавливает текст; не требуем точного числа char reads. Отдельные String из C3/A9 не дают é. Один REPORT Writer принимает два surrogate units разными write, после close результат F09F9880. |
| C04 | String(UTF8 Charset) на C3 заменяет на U+FFFD; REPORT Reader отклоняет тот же вход MalformedInputException; US_ASCII REPORT encoder отклоняет é UnmappableCharacterException. Валидный контроль C03/ASCII67, точные классы исключений, не тексты сообщений. |
| C05 | Буфер4: после flush 4344, после close 434445, actual owned sink closed. Mark/read/reset: восстановлен первый байт 67; базовый reset неподдерживаемого source бросает IOException. readLine: A/пустая/B/C/null. PrintWriter: ошибка deliberate IOException → checkError true, корректный sink → false. |

Для C02 helper реализует skip с явно контролируемым потреблением до оставшегося количества; не требуем универсального точного skip(n). Для C05 первая последовательность mark читается из отдельного свежего входа с первым байтом 67, а после reset проверяем его повторно. Во всех случаях значения для fixture вычисляются из реальных результатов; перед выдачей строки проверяются все соответствующие условия таблицы, включая те, которые не вынесены отдельным полем. Фактический ASCII LF stdout из [CI 48148874820, job 147770242108](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48148874820/job/147770242108) на HEAD `9780de50f1dd4cc704d058052ec86cc429605b7f` (checkout `5b3de0191d8cf450821266ff31f050dea8419548`):

```text
R01-C01=255,-1;2,1,-1;FF4344;0,-1;65535,-1;43,0143
R01-C02=3,-1;3,EOFException;3;false,false;true,true;68,67
R01-C03=41C3A9F09F9880;4,3;1;F09F9880
R01-C04=FFFD;MalformedInputException;UnmappableCharacterException
R01-C05=4344,434445;true;67;IOException;A|""|B|C|null;true,false
```

Поля C01: sentinel, bulk counts, скопированный hex, custom/BAIS zero-at-EOF, Reader sentinel и low bits записи. C02: bounded length/EOF, обычный skip/точный отказ, transfer count, флаги до/после close, alias/snapshot. C03: UTF8 hex, units/points, наблюдённый максимум положительного bulk read=1, surrogate hex. C04: replacement unit и имена реальных исключений. C05: bytes после flush/close, close flag, повторённый mark byte, класс ошибки reset, строки с отдельными обозначениями empty и null, два checkError. Символы для разделителей и hex — только нормализованный вывод, не формат внешних данных. Все пять строк в этом запуске точно совпали с [fixture](../../examples/io/bytes/expected.stdout) (278 байт, включая LF). Любое существенное отклонение согласуется с координатором, не скрывается нормализацией.

Целевая среда [runner](../../examples/io/bytes/verify.sh): Temurin JDK21 Linux x86-64, одна разрешённая установка java/javac, проверка версии/vendor/VM/OS/arch, изолированные temp/classes/cleanup, чистые launcher options и locale. Однократный strict javac --release 21 -encoding UTF-8 -Xlint:all -Werror с изолированным classpath/sourcepath, один java -cp classes ByteTextProbe. Действительные команды, exit0, пустой stderr приложения и компиляции, полный stdout diff с fixture. Версионные сообщения отделены от вывода probe. Таймаут только для нештатного запуска, не oracle. Проверки явные, не зависят от -ea. Положительные буферы и конечные данные, никаких внешних файлов или сетей в probe (временные build artifacts допустимы в runner). В указанном CI фактически проверен Temurin 21.0.13.1+2-LTS Linux x86-64: диагностика версии, одна строгая компиляция и один запуск probe завершились с exit 0; stdout и stderr компиляции и stderr приложения пусты, все C01–05 прошли явные проверки, fixture совпала, приватный временный каталог удалён перед PASS. Это наблюдение конкретной сборки, не гарантия всех реализаций Java или долговечности данных. Подробности и отдельно атрибутированные локальные наблюдения Debian приведены в README. I11/R1/N0/H0/newExercise0; аналитический контрпример I03 не новый compiler-negative.

## S6. Границы и связи

DataInput/DataOutput описывают бинарное представление типов, включая специальный modified UTF в соответствующих методах; это не обычный UTF-8 текст произвольного протокола. Нужна согласованная схема полей. Полный каталог binary formats не входит в эту статью. ObjectInputStream/Java Serialization имеет отдельный контракт и риск обработки недоверенного входа: см. [CORE-SERIAL](../01-java-core/serialization.md), не используем нативную десериализацию внешних данных.

Path/Files, channels, полноценная модель ByteBuffer, mapping и принудительная запись — будущая IO-FILES. Сетевой транспорт, framing и timeouts — IO-NET; HTTP — IO-HTTP; асинхронность и отмена — IO-ASYNC; системные бюджеты и backpressure — IO-PRESSURE. Поток долгоживущего соединения не обязан завершаться после каждого сообщения; readAllBytes/transferTo/readLine без подходящей границы нельзя считать универсальным способом чтения сообщения. Не утверждаем здесь наличие файловой/сетевой реализации, измеренной пропускной способности или гарантий durability.

## Источники и пределы проверки

Нормативные выводы относятся к Java SE21 API/JLS; default charset и инструменты — к руководству JDK21. Пояснения реализации привязаны к OpenJDK jdk-21+35 GA, commit 890adb6410dab4606a4f26a942aed02fb2f55387; не утверждаем идентичность конкретной 21u сборки. [G1](../../docs/plans/IO-BYTES.md) содержит полный перечень A1–9/B1/I1–2/C и E01–05. Предыдущие [I18nProbe](../../examples/core/i18n-serialization/src/I18nProbe.java) и [TWR example](../../examples/core/exceptions-resources/README.md) подтверждают другие контракты, не split decoder или short read. [Исходный BASE push48140903295/job147741924687](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48140903295/job/147741924687) на SHA 2537e347a83b023cb99cab989350336fa325d27c — по G1 E05 57/57 workflow steps success, raw L108 checkout, L1794 BYTECODE, L1900 LOADING, L1932 MEMORY, L2026 GC, L2177 JIT, L2296 DIAG PASS. Это предшествующая регрессия, не новый IO run и не JUnit counts.

Интервью-источники — ориентиры для постановки вопросов, не доказательство частоты и не нормативный контракт: [Chernyshov String Encoding](https://github.com/ViacheslavChernyshov/java-interview-questions-and-answers/blob/597e08112ab6a57d6eac8e3c70c070da606dae73/eng/12.%20String/17.%20What%20is%20String%20Encoding.md), [Interview Stacks I/O Q1/Q6](https://interviewstacks.com/stacks/java/io-strings-serialization), [Java Interview Handbook](https://srisairevanth.github.io/java-interview-handbook/). Уточняем, что Reader работает с units, не обязательно выполняет декодирование; не все I/O calls блокируют, нет универсального выигрыша NIO или BufferedReader над Scanner; корректность UTF-8 зависит от согласованного формата. Q-BACKEND-2026 дал слабое прямое покрытие в выбранной G1 выборке, не доказательство отсутствия вопросов. Прямой доступ к JEP400/JDK-8187041 не удался в G1; доступны version-specific SE21/JDK21 источники. Все числовые трассы собственные и аналитические. Нет новых локальных запусков, GUI, clean clone или benchmark.

## Карта соответствия G1

Места авторского раскрытия, не независимый вердикт.

| ID | Приоритет | Место ответа |
|---|---|---|
| IB01 | P0 | S1 I01: три представления |
| IB02 | P0 | S1 I01: несовпадающий charset |
| IB03 | P0 | S1 I02: default и COMPAT |
| IB04 | P0 | S1 I02: консоль и javac |
| IB05 | P0 | S2 I03: четыре типа |
| IB06 | P0 | S2 I03/R01: int sentinel |
| IB07 | P0 | S2 I04/R01: actual prefix |
| IB08 | P0 | S2 I04/R01: zero-length и BAIS |
| IB09 | P0 | S2 I04/R01: корректный copy |
| IB10 | P0 | S2 I04/R01: available и ready |
| IB11 | P0 | S2 I05/R01: ограниченное чтение |
| IB12 | P0 | S2 I05/R01: transferTo |
| IB13 | P0 | S2 I05/R01: skip vs exact |
| IB14 | P0 | S2 I03/R01: low bits, narrowing |
| IB15 | P0 | S2 I05: default bulk error |
| IB16 | P0 | S2 I05/R01: memory streams |
| IB17 | P0 | S3 I06: adapter и read-ahead |
| IB18 | P0 | S3 I06/R01: split UTF8 |
| IB19 | P0 | S3 I06/R01: split surrogate |
| IB20 | P0 | S3 I07/R01: два вида ошибок |
| IB21 | P0 | S3 I07/R01: String overloads |
| IB22 | P0 | S3 I07/R01: явные policies |
| IB23 | P0 | S3 I08: coder lifecycle |
| IB24 | P0 | S3 I08: состояние и потоки |
| IB25 | P0 | S4 I09: модель стоимости |
| IB26 | P0 | S4 I09/R01: flush vs persistence |
| IB27 | P0 | S4 I09/R01: mark/reset |
| IB28 | P0 | S4 I10/R01: line boundaries |
| IB29 | P0 | S4 I10: line separator |
| IB30 | P0 | S2 I05/S4 I10: суммарная граница |
| IB31 | P0 | S5 I11/R01: ownership |
| IB32 | P0 | S5 I11: close и TWR |
| IB33 | P0 | S5 I11/R01: print error/autoFlush |
| IB34 | P0 | S2 I05/S6: persistent source |
| IB35 | P1 | S1 I01: BOM |
| IB36 | P1 | S2 I05: exact validation |
| IB37 | P1 | S4 I09: bypass и рост буфера |
| IB38 | P1 | S4 I10: lines и lifetime |
| IB39 | P2 | S6: binary/serialization |
| IB40 | P2 | S6: следующие темы |
