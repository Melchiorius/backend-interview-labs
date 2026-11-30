# CORE-I18N — локализация, форматы, языковые данные и кодировки в Java 21

**Задача.** В приложении одна величина — `12345.67` — может отображаться как `12,345.67` для англоязычного интерфейса и `12.345,67` для немецкого. При этом байты, отправляемые в API, не обязаны выглядеть как пользовательское представление. Изменение языка **не изменяет само число, момент времени или Unicode-текст**: оно выбирает правила отображения и разбора. Если перепутать эти уровни, данные можно незаметно обрезать при разборе, округлить не по предметному правилу или получить разные результаты на разных JDK.

Материал рассчитан на **Java SE 21**, без preview и без предположения, что система работает на одном языке, часовом поясе или версии CLDR. Нормативные источники: [Locale](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Locale.html), [NumberFormat](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/text/NumberFormat.html), [DecimalFormat](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/text/DecimalFormat.html), [DecimalFormatSymbols](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/text/DecimalFormatSymbols.html), [BigDecimal](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/math/BigDecimal.html), [RoundingMode](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/math/RoundingMode.html), [DateTimeFormatter](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/time/format/DateTimeFormatter.html), [ResourceBundle](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/ResourceBundle.html), [Charset](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/charset/Charset.html). Полные исторически проверенные эксперименты, точные нормативные ссылки и ограничения находятся в [принятом G1-плане](../../docs/plans/CORE-I18N-SERIAL.md) (§2, §3, §5–§7).

Карта темы: **L-01–L-27 = 27 P0**; **L28–L34 = 7 P1**; **L35–L38 = 4 P2**. Два соседних учебных блока: [числа и BigDecimal](numbers.md) и [Instant/ZoneId и DST](datetime.md). Там объясняется значение, здесь — *язык представления*. При написании использовалось опубликованное [исследование G1](../../docs/plans/CORE-I18N-SERIAL.md); исторически к статье интегрирован отдельный запускаемый комплект G2. [Технический CI #45182432517](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45182432517) и [интегрированный CI #45184055313](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45184055313) относятся к разным SHA; именно последний завершился SUCCESS на `95bc9a0b329491a1e8b9670d4636760c88a47d88`.

**Историческая практика G2 и навигация к запускаемому примеру:** [полный I18nProbe.java](../../examples/core/i18n-serialization/src/I18nProbe.java), [UTF-8 эталон stdout (29 строк)](../../examples/core/i18n-serialization/i18n.expected.stdout) и [русская инструкция / verify.sh](../../examples/core/i18n-serialization/README.md). В том же комплекте находится [SerializationProbe.java](../../examples/core/i18n-serialization/src/SerializationProbe.java) с 20 строками: **29+20=49 наблюдений двух JVM, а не 49 JUnit-тестов**. Исполнимые тела и оба эталона совпадают с принятым G1 §6 после удаления одного `// Theory:` в каждом Java source. [Technical CI #45182432517](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45182432517) completed/SUCCESS строго на техническом SHA `648924427813af86c790ea4aaac32ba529b0f86d`; интегрированный [CI #45184055313](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45184055313) completed/SUCCESS на авторском `95bc9a0b329491a1e8b9670d4636760c88a47d88`. Запуск проверяет одну чистую Java 21 компиляцию, две отдельные JVM и полные `diff -u` с SHA-256. I18N вывод использует `-Djava.locale.providers=CLDR` и implementation-specific `-Dsun.stdout.encoding=UTF-8`; другие JDK/версии CLDR в этой исторической проверке **NOT RUN**. 12 отдельных compiler-negative и 2 warning-only `@Serial` проверены ролью 03 отдельно, но **не входят** в позитивный CI.

## 1. Locale — метаданные о языковых предпочтениях, не кодировка (L-01, L-02, L-19, L-20)

`Locale` состоит из языкового тега и необязательных компонентов, таких как письменность, регион, варианты и Unicode-расширения. BCP 47 описывает структурированный язык тега: `sr-Latn-RS` означает сербский язык, латиницу и Сербию. Объект `Locale` **не содержит текст перевода**, не кодирует строку в байты и сам по себе не устанавливает часовой пояс.

~~~java
import java.util.Locale;

Locale sr = Locale.forLanguageTag("sr-Latn-RS");
System.out.println(sr.toLanguageTag()); // sr-Latn-RS
System.out.println(sr.getLanguage() + ":" + sr.getScript() + ":" + sr.getCountry());
// sr:Latn:RS
System.out.println(Locale.US.toLanguageTag() + ":" + Locale.GERMANY.toLanguageTag());
// en-US:de-DE
Locale digits = Locale.forLanguageTag("en-US-u-nu-latn");
System.out.println(digits.toLanguageTag()); // en-US-u-nu-latn
~~~

В теге `u-nu-latn` указывается Unicode-расширение с предпочтением системы записи цифр. **Поддержка и набор локальных символов зависят от поставщика данных**, поэтому сам тег не гарантирует, что любые фабрики на любом JDK нарисуют одинаковую строку. Явные `Locale.US` и `Locale.GERMANY` избавляют код от зависимости от выбранной языковой настройки пользователя, но **не фиксируют версию CLDR**.

В изолированной Java 21 пробе Check при CLDR NumberFormat.getNumberInstance(Locale.forLanguageTag("en-US-u-nu-arab")).format(67.25) дал ٦٧٫٢٥. Кодовые точки: U+0666,U+0667,U+066B,U+0662,U+0665 (цифры и арабский десятичный разделитель). Это применение расширения nu, а не только хранение тега. Синтаксическая корректность и поддержка расширения конкретным сервисом — разные проверки (§10, L30).

Есть три контекста получения default: `Locale.getDefault()`, `Locale.getDefault(Locale.Category.FORMAT)` (форматы дат и чисел) и `Locale.getDefault(Locale.Category.DISPLAY)` (локализованные названия). Они могут различаться. Изменение глобальных defaults затрагивает другой код процесса; библиотечная функция должна принимать Locale явно, а не менять `Locale.setDefault` ради одного пользователя.

~~~java
// Иллюстрация зависимости, а не рекомендация менять default:
Locale userLocale = Locale.GERMANY;
String label = userLocale.getDisplayName(Locale.ENGLISH); // язык подписи выбирается отдельно
// Для форматирования явно передаём userLocale, а не Locale.getDefault().
~~~

**Контрпример:** сервер принимает `"12,345"` и без проверки выбирает формат по `Locale.getDefault()`. Один и тот же ввод может означать совсем разные числа. Для API-значения лучше использовать документированный машинный контракт, а локализованный ввод проверять по явному языку пользователя.

### 1.1 Какой именно default используется

| Вызов без явной локали | Предпочтение |
|---|---|
| NumberFormat.getNumberInstance(), DateTimeFormatter.ofLocalizedDate(...) | FORMAT |
| locale.getDisplayLanguage(), locale.getDisplayName() | DISPLAY |
| text.toLowerCase(), text.toUpperCase() | Общий Locale.getDefault() |
| ResourceBundle.getBundle(baseName) | Общая локаль; при явной requested locale возможен дополнительный fallback по общей локали (§7.1) |

В отдельной JVM Check последовательно заданы Locale.setDefault(Locale.forLanguageTag("tr-TR")), FORMAT=Locale.GERMANY, DISPLAY=Locale.US. Реально получены tr_TR/de_DE/en_US, формат 67.25 → 67,25, "TITLE".toLowerCase() → tıtle, Locale.GERMANY.getDisplayLanguage() → German. Изменение FORMAT не сделало регистр немецким. Передавайте явную локаль пользователя: это убирает неявный выбор аргумента, но не гарантирует независимости от Unicode-расширений, данных провайдера или поиска ресурсов. Не меняйте глобальные настройки в обработчике запроса; конкурентной проверки здесь нет.

## 2. Форматирование чисел: те же данные, разные строки (L-03–L-07, L-11)

`NumberFormat.getNumberInstance(locale)` выбирает форматтер с правилами отображения для Locale. `DecimalFormat` позволяет явно установить шаблон и `DecimalFormatSymbols`; полученный фабричный объект **не обязан для всех Locale/провайдеров иметь конкретный класс DecimalFormat**, поэтому не следует вслепую приводить результат к нему. Форматтер **изменяемый**, в отличие от неизменяемого `BigDecimal`.

~~~java
import java.math.BigDecimal;
import java.text.*;
import java.util.*;

BigDecimal amount = new BigDecimal("12345.67");
NumberFormat us = NumberFormat.getNumberInstance(Locale.US);
NumberFormat de = NumberFormat.getNumberInstance(Locale.GERMANY);
System.out.println(us.format(amount)); // аналог исторического G1 L04: 12,345.67
System.out.println(de.format(amount)); // аналог исторического G1 L05: 12.345,67
// amount остаётся равным 12345.67.
DecimalFormatSymbols usSymbols = DecimalFormatSymbols.getInstance(Locale.US);
System.out.println((int) usSymbols.getGroupingSeparator()); // US grouping: 44 = U+002C
System.out.println((int) usSymbols.getDecimalSeparator());  // US decimal: 46 = U+002E
~~~

Это **иллюстрации конкретной среды Java 21, сопоставленные ниже с G1**, а не обещание одинаковых разделителей для всех JDK, языковых провайдеров и обновлений данных. Даже «пробел» как разделитель может оказаться не U+0020, а иным Unicode code point. Для диагностик полезно выводить символы как `U+XXXX`, а не судить о них только визуально.

Стандартный шаблон DecimalFormat использует свои знаки синтаксиса независимо от локали вывода; группирующие и десятичные символы берутся из DecimalFormatSymbols. Для немецких символов локализованный шаблон передаётся в applyLocalizedPattern, не в applyPattern:

~~~java
DecimalFormatSymbols deSymbols = DecimalFormatSymbols.getInstance(Locale.GERMANY);
DecimalFormat plain = new DecimalFormat("#,##0.00", deSymbols);
DecimalFormat localized = new DecimalFormat("0", deSymbols);
localized.applyLocalizedPattern("#.##0,00");
BigDecimal n = new BigDecimal("12345.67");
// В Check: оба дают 12.345,67, одинаковый toPattern(); n не изменилось.
NumberFormat nf = NumberFormat.getNumberInstance(Locale.US);
if (nf instanceof DecimalFormat df) {
    df.setParseBigDecimal(true);
}
~~~

В Check фабрика US вернула DecimalFormat; не переносим это на все реализации. Проверены US grouping U+002C и decimal U+002E, DE grouping U+002E и decimal U+002C, FR grouping U+202F (узкий неразрывный пробел). Исторический G1 L06/L07 печатает DE decimal, затем DE grouping, не US grouping/decimal; совпавшие кодовые точки имеют противоположные роли. В G1 L04/L05 форматировался double 12345.67 с настроенным минимумом дробных разрядов, выше — BigDecimal; аналогичные демонстрации представления, не буквальное воспроизведение G1.

~~~java
DecimalFormat fixed = new DecimalFormat(
        "0.00", DecimalFormatSymbols.getInstance(Locale.US));
fixed.setParseBigDecimal(true);
Number parsed = fixed.parse("67.25");
System.out.println(parsed.getClass().getSimpleName() + ":" + parsed);
// BigDecimal:67.25
~~~

`DecimalFormat.setParseBigDecimal(true)` выбирает результат типа `BigDecimal` для поддерживаемого числового ввода; метод принадлежит `DecimalFormat`, а `NumberFormat` является абстрактным базовым классом. Фабричный форматтер без этой опции может вернуть другой подкласс `Number`. Для вычислений предпочтительнее хранить точное исходное значение, не делать round-trip через строку ради сложения или сравнения.

При setParseBigDecimal(true) конечные распознанные числа имеют тип BigDecimal, но NaN и положительная/отрицательная бесконечность остаются Double. Символы специальных значений задаются DecimalFormatSymbols. Отрицательный ноль при включённой опции становится BigDecimal.ZERO, при выключенной и обычном дробном разборе — Double -0.0 (при integer-only API предусматривает Long 0). Без этой опции обычный DecimalFormat возвращает Long, когда целое представимо как long, иначе Double; это не обещание точного десятичного значения.

В Check US pattern "#,##0.00": "67.25" и "9007199254740993.25" дали точные BigDecimal; "NaN"/"∞"/"-∞" — соответствующие Double, "-0" — BigDecimal.ZERO. После выключения опции "67" дал Long, "67.25" Double, "-0" -0.0, большое дробное значение — double 9007199254740994. Для точного десятичного контракта сначала проверяйте тип, для допустимого Double — конечность; scale/диапазон определяются отдельно, не приведением типа. См. [CORE-NUMBERS](numbers.md).

**Состояние форматтера:** `setMinimumFractionDigits(2)` и `setMaximumFractionDigits(3)` могут влиять друг на друга согласно контракту их границ. Настраивайте formatters для каждого запроса/контекста или используйте безопасную стратегию владения, а не общее изменяемое поле на множество потоков. `NumberFormat` не предоставляет безусловной гарантии потокобезопасности экземпляра.

Инвариант minimumFractionDigits ≤ maximumFractionDigits: максимум ниже минимума уменьшает минимум; минимум выше максимума увеличивает максимум. Порядок вызовов важен. В Check с явно установленными max=3, min=2 после setMaximumFractionDigits(1) получено min:max=1:1, после setMinimumFractionDigits(4) — 4:4. С четырьмя дробными разрядами и RoundingMode.UNNECESSARY форматирование BigDecimal("67.12345") бросило ArithmeticException; исходное число неизменно. Это параметры отображения, не денежная политика.

## 3. Частичный разбор не равен валидации всего ввода (L-08, L-09, L-22, L-23)

`NumberFormat.parse(String)` может успешно распознать **начало** входа. Это не то же самое, что сказать: «вся строка корректна». Проверить полное потребление позволяет `ParsePosition`: её `getIndex()` показывает позицию окончания распознанного фрагмента.

~~~java
NumberFormat parser = NumberFormat.getNumberInstance(Locale.US);
String input = "12,345.67junk";
ParsePosition pos = new ParsePosition(0);
Number value = parser.parse(input, pos);
System.out.println(value + ":" + pos.getIndex() + ":" + input.length());
// G1: 12345.67:9:13
if (value == null || pos.getIndex() != input.length()) {
    throw new IllegalArgumentException("Некорректное числовое поле");
}
~~~

Вместо подтверждения валидности `"12,345.67junk"` мы получаем **явную ошибку**: после индекса 9 остался суффикс. В отдельной форме `parse("not-a-number")` выбрасывает проверяемое `ParseException` **во время выполнения**, а не при `javac`. Отрицательный компиляционный пример `L_N02_RoundingString.java` не связан с этим runtime-исключением.

Десятичная запятая в немецком интерфейсе **не означает**, что `Double.parseDouble("12.345,67")` становится локализованным парсером: у `Double.parseDouble` своя грамматика, не берущая Locale из системы. В G1 [I18nProbe §6.1](../../docs/plans/CORE-I18N-SERIAL.md) `NumberFormat` для `Locale.GERMANY` разобрал документированную немецкую форму в `12345.67`.

**Важная асимметрия:** `format(parse(text))` не обязательно восстанавливает исходный текст, а `parse(format(x))` — исходную точность x. Округление, удаление группирующих символов, локальная форма и разрешённое неполное потребление разрушают обратимость. Если формат используется в транзакционном API, отдельно задайте договорённость о точности и грамматике.

### 3.1 Полное потребление — ещё не строгая грамматика

US DecimalFormat "#,##0.00", setParseBigDecimal(true), новый ParsePosition(0) для каждой строки, фактический Check:

| Строка | Результат | index | errorIndex |
|---|---|---:|---:|
| 1,2,3 | BigDecimal 123 | 5 | -1 |
| 67.25junk | BigDecimal 67.25 | 5 | -1 |
| x | null | 0 | 0 |

В первом случае все символы потреблены, но для политики «группы по три цифры» ввод неверен. Во втором распознан только префикс, в третьем нет числа. Отдельный parse("x") бросил проверяемое ParseException. Индексы — UTF-16 единицы строки; errorIndex не обязан указывать начало нераспознанного суффикса при успешном частичном разборе. Для поля задайте отдельно допустимую грамматику выбранной локали (группирование, знаки, разделитель, пробелы), полное потребление, тип/конечность, диапазон и scale. Проверка value instanceof BigDecimal и index==length отклоняет специальные Double и неполный разбор, но сама по себе не отклоняет "1,2,3". Нет единого придуманного regex для всех локалей.

## 4. Округление — отдельная бизнес-политика (L-10, L-11, L-21, L-23)

Режим округления влияет на отображение; ограничение количества цифр после запятой не изменяет исходный `BigDecimal`. На половине между двумя целыми различаются `HALF_EVEN` (к ближайшему чётному) и `HALF_UP` (половина от нуля).

~~~java
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;

DecimalFormat fmt = new DecimalFormat(
        "0", DecimalFormatSymbols.getInstance(Locale.US));
fmt.setRoundingMode(RoundingMode.HALF_EVEN);
System.out.println(fmt.format(2.5)); // 2
fmt.setRoundingMode(RoundingMode.HALF_UP);
System.out.println(fmt.format(2.5)); // 3
NumberFormat integers = NumberFormat.getIntegerInstance(Locale.US);
System.out.println(integers.format(67.8)); // G1: 68, не (int)67.8 == 67
~~~

`getIntegerInstance` в данном примере **форматирует** число для показа, а приведение `(int)` отбрасывает дробную часть по правилам Java. Это разные операции. Не выводите обязательную банковскую, налоговую или биржевую политику из default roundingMode JDK. [CORE-NUMBERS](numbers.md) подробно объясняет `BigDecimal.scale`, `RoundingMode` и точную арифметику.

Check отдельно проверил обе операции:

~~~java
NumberFormat integers = NumberFormat.getIntegerInstance(Locale.US);
ParsePosition p = new ParsePosition(0);
Number x = integers.parse("67.8", p);
System.out.println(integers.format(67.8)); // 68
System.out.println(x + ":" + p.getIndex()); // 67:2
~~~

Форматирование округляет, integer-only parse заканчивается перед десятичным разделителем. Получение 67 не доказывает, что ввод целочисленный; нужна политика §3.1.

## 5. Дата/время: Locale выбирает текст, ZoneId выбирает правила смещения (L-12–L-14, L-26)

`DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)` строит форматтер, используемый для вывода даты в выбранной локали. `withLocale` меняет язык/формат, **не изменяя LocalDate**. Это не перенос времени в другой часовой пояс.

~~~java
import java.time.*;
import java.time.format.*;
import java.util.*;

LocalDate day = LocalDate.of(2024, 3, 30);
DateTimeFormatter fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG);
System.out.println(fmt.withLocale(Locale.US).format(day));      // G1: March 30, 2024
System.out.println(fmt.withLocale(Locale.GERMANY).format(day)); // G1: 30. März 2024
Instant instant = Instant.parse("2024-03-30T12:34:56Z");
System.out.println(instant); // 2024-03-30T12:34:56Z
System.out.println(instant.atZone(ZoneId.of("Europe/Berlin")).toInstant().equals(instant));
// true: язык/зона не изменили момент на временной шкале
~~~

`Instant` — точка на UTC-временной шкале, `ZoneId` и `ZoneRules` определяют местные поля даты/времени с учётом DST, а Locale влияет на **локализованное представление**. При попытке форматировать Instant шаблоном локальной даты/времени может потребоваться явно задать зону через `withZone`: Locale **не подставляет её автоматически**. Полный разбор gap/overlap — в [CORE-DATETIME](datetime.md). Точные строки вида «30. März 2024» зависят от данных провайдера и версии JDK.

### 5.1 Неизменяемый форматтер и способы локализации

DateTimeFormatter неизменяем: withLocale, withZone, withChronology, localizedBy возвращают форматтер, не изменяя исходный. withLocale задаёт локаль для текста/локализованного шаблона (расширения могут использоваться при обработке текста), но сам по себе не устанавливает переопределения chronology/zone/decimal style. localizedBy может переопределить календарь (ca), цифры (nu), региональные предпочтения (rg), зону (tz) при поддержке расширений; порядок относительно withZone/withChronology существенен. См. [DateTimeFormatter.localizedBy](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/time/format/DateTimeFormatter.html#localizedBy(java.util.Locale)), [DecimalStyle](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/time/format/DecimalStyle.html).

~~~java
Locale th = Locale.forLanguageTag("th-TH-u-ca-buddhist-nu-thai");
DateTimeFormatter date = DateTimeFormatter.ofPattern("uuuu-MM-dd", Locale.US);
LocalDate day = LocalDate.of(2024, 3, 30);
System.out.println(date.withLocale(th).format(day));   // 2024-03-30
System.out.println(date.localizedBy(th).format(day)); // ๒๕๖๗-๐๓-๓๐
Instant point = Instant.parse("2024-03-30T23:34:56Z");
DateTimeFormatter local = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", Locale.US);
// local.format(point) -> UnsupportedTemporalTypeException
System.out.println(local.withZone(ZoneId.of("Europe/Berlin")).format(point));
// 2024-03-31 00:34
~~~

Check на OpenJDK21/CLDR подтвердил строки, ThaiBuddhistChronology у localizedBy, неизменность исходных Locale/отсутствия зоны, точное исключение без зоны и обратное преобразование в тот же Instant. Numeric pattern отделяет календарь/цифры от названия месяца. Instant не содержит локальных календарных полей: для местного шаблона задаём зону. Исходная LocalDate и момент не меняются. ca/nu проверены, rg/tz — нормативно, не отдельный запуск или матрица календарей/tzdb.

## 6. Locale-sensitive case conversion — не глобальная lowerCase (L-15, L-26)

Буква `I` ведёт себя не одинаково в англоязычном и турецком контексте: турецкая строчная форма может быть **dotless i** (`ı`, U+0131). Поэтому `String.toLowerCase()` без аргумента, зависящий от default Locale, опасен для технических идентификаторов, ключей и протоколов.

~~~java
import java.util.Locale;

System.out.println("TITLE".toLowerCase(Locale.ROOT));             // title
System.out.println("TITLE".toLowerCase(Locale.forLanguageTag("tr-TR")));
// tıtle — вторая буква U+0131
~~~

`Locale.ROOT` устраняет локаль-пользовательскую вариативность для простой технической операции над строкой, но **не является универсальным Unicode case folding или защитой от spoofing**. Для идентификаторов, предназначенных человеку, Unicode normalization, confusables и грамматику допустимых знаков надо определять отдельно.

## 7. ResourceBundle — выбор сообщения, отсутствующий ключ и fallback (L-17, L-18, L-25)

`ResourceBundle` связывает **ключ** с текстом перевода для Locale. Обычно поиск начинается с наиболее подходящей локали и может использовать кандидатов с меньшей спецификой и fallback; правила зависят от имени пакета, `Control`, default Locale и доступных ресурсов. **Нельзя обещать**, что `getBundle("x", locale)` всегда найдёт именно ресурс с таким суффиксом или что «нет языка» равнозначно `null`.

~~~java
import java.util.*;

public class MessagesDemo {
    public static class Messages_en extends ListResourceBundle {
        @Override protected Object[][] getContents() {
            return new Object[][] {{"welcome", "Welcome"}};
        }
    }
    public static class Messages_de extends ListResourceBundle {
        @Override protected Object[][] getContents() {
            return new Object[][] {{"welcome", "Willkommen"}};
        }
    }
    public static void main(String[] args) {
        System.out.println(ResourceBundle.getBundle(
                "MessagesDemo$Messages", Locale.ENGLISH).getString("welcome"));
        // Welcome
        System.out.println(ResourceBundle.getBundle(
                "MessagesDemo$Messages", Locale.GERMAN).getString("welcome"));
        // Willkommen
    }
}
~~~

При отсутствии ключа после поиска по родительской цепочке `getString("missing")` бросит `MissingResourceException` **во время выполнения**. Наличие одного немецкого ресурса не доказывает конкретную цепочку fallback для любого default — полноценная матрица fallback в G1 не запускалась. `ListResourceBundle` показан ради проверяемого примера без внешних property files; в реальном проекте обычно используются именованные ресурсы. Для fallback/кодировки свойств существует отдельная P1-тема (§10).

### 7.1 Кандидаты, выбранный ресурс и родительская цепочка

Check использует два локальных classpath-файла: Msg.properties (root=base) и Msg_de.properties (k=de). Общая Locale.GERMANY установлена в изолированной JVM; запрос Locale.FRANCE. При стандартном Control кандидаты fr_FR, fr, root; найденный root удерживается, пока проверяется общая de_DE и её кандидаты. Выбран Msg_de: getLocale().equals(Locale.GERMAN), getString("k").equals("de"), getString("root").equals("base") из родителя. При ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES) выбран root, getLocale().equals(Locale.ROOT). Этот Control отключает дополнительную общую локаль, не родителя/root. В пробе clearCache перед каждым поиском, не рекомендация для сервиса.

Выбор набора ресурсов и поиск ключа — разные стадии. Отсутствие точного fr_FR не означает отсутствия набора; после поиска ключа по цепочке родителей отсутствие ключа даёт MissingResourceException. Если не найден ни один подходящий набор, getBundle тоже бросает MissingResourceException, но на другой стадии. Если значение не String, getString даёт ClassCastException. Check проверил оба missing-сценария и отдельный ListResourceBundle с {"num",67}, где getString("num") дал CCE. Исторический G1 проверял свой missing key, в A24.1 wrong-type не запускался. Явный Locale не отключает fallback автоматически.

Проверка — безымянный модуль/classpath. Перегрузки getBundle с ResourceBundle.Control при вызове из именованного модуля дают UnsupportedOperationException по API; там действуют модульные правила поиска/провайдеры. См. [CORE-MODULES](modules.md), [ResourceBundle.Control](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/ResourceBundle.Control.html). Именованный модуль, полная матрица кандидатов (особые правила отдельных локалей), конкурентность и кэширование не проверялись.

## 8. Текст ≠ байты: Charset и Locale независимы (L-16, L-27)

Unicode задаёт абстрактные кодовые точки, `String` представляет текст внутри Java, а `Charset` задаёт отображение **текста в последовательность байтов**. Выбор языка форматирования не превращает Unicode в UTF-8.

~~~java
import java.nio.charset.StandardCharsets;

String value = "é";                         // U+00E9
System.out.println(value.getBytes(StandardCharsets.UTF_8).length);    // 2
System.out.println(value.getBytes(StandardCharsets.UTF_16BE).length); // 2
~~~

Одинаковое число байтов здесь **не означает одинаковые байты**. `UTF_8` и `UTF_16BE` не получают свой алгоритм из `Locale.GERMANY` или `Locale.US`. Для файлов и сетевого протокола указывайте кодировку явно, а для пользовательского отображения — нужную Locale. Не путать вывод `System.out` с кодировкой `String`: кодировка консоли/pipe тоже определяется окружением.

Граница наблюдений G1 особенно показательна: для `I18nProbe` на Debian13/OpenJDK21 пришлось запускать `-Dsun.stdout.encoding=UTF-8` вместе с `-Djava.locale.providers=CLDR`. Первое свойство **специфично реализации OpenJDK**, не нормативно для всех JVM. Отсутствие свойства в этой среде заменяло нелатинские знаки знаком `?`. Выводы о byte-for-byte совпадении fixture относятся к закреплённой среде/настройкам, не ко всем компьютерам.

Историческая A24.1 при снятом stdout override (file.encoding оставался UTF-8) получила M?rz вместо März, t?tle вместо tıtle, численные code points не изменились. Не новый запуск и не гарантия JVM. Charset.defaultCharset() и file.encoding относятся к выбору кодировки по умолчанию для соответствующих API, stdout имеет отдельную кодировку; native.encoding описывает окружение реализации, не внутренность String. В новых отдельных Props при LC_ALL=C измерены defaultCharset/file.encoding/stdout.encoding UTF-8, native.encoding ANSI_X3.4-1968. Свойства stdout.encoding/sun.stdout.encoding не универсальная гарантия всех JVM.

### 8.1 Если протокол не разрешает замену

Check подтвердил "é" U+00E9 → UTF-8 c3a9, UTF-16BE 00e9. String может содержать одиночный high surrogate U+D800 (одна кодовая единица, не корректная Unicode scalar value). String.getBytes(Charset) заменяет некорректные/непредставимые последовательности. Для такого String в UTF-8 наблюдался байт 3f, не универсальное обещание replacement.

~~~java
String broken = "\ud800";
StandardCharsets.UTF_8.newEncoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .encode(CharBuffer.wrap(broken)); // MalformedInputException
~~~

Если замена недопустима, явно задавайте REPORT у CharsetEncoder/CharsetDecoder и обрабатывайте CharacterCodingException. Check подтвердил strict UTF-8 encoder с одиночным surrogate, decoder с одиночным байтом e9 (оба MalformedInputException), US_ASCII encoder с "é" (UnmappableCharacterException). Это ограниченные входы, не полный Unicode-аудит/безопасность. См. [CORE-STRINGS](strings.md), [CharsetEncoder](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/charset/CharsetEncoder.html), [CharsetDecoder](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/charset/CharsetDecoder.html).

## 9. Выбирайте явно: данные, представление или протокол (L-20, L-23, L-24, L-26, L-27)

При проектировании API полезно последовательно задать вопросы: *Что хранится?* (например, `BigDecimal`/`Instant`); *кто выбирает Locale?* (пользователь, запрос, ресурс); *какая zone?* (для местной даты/времени); *какая grammar и precision?* (для ввода и вывода); *какая charset?* (для bytes).

В обработчике запроса получение Locale из явной настройки клиента предпочтительнее скрытого глобального default. `NumberFormat` и `DecimalFormat` изменяемы, поэтому один общий экземпляр для параллельных запросов требует отдельной дисциплины синхронизации/владения; **данная статья не проводила concurrency stress**. Для технических токенов важно не сериализовать локализованное представление вместо документированного числа.

**Контрпример:** сервис отдаёт строку `"12.345,67"` и клиент считает, что это синтаксис JSON number. Она не является JSON number, а у разных пользователей она будет различаться. Для машинного контракта передавайте значение по его схеме (тип, точность, временная зона, charset); Locale применяйте на границе UI.

### 9.1 Вопросы для самостоятельного разбора

Предположим Java 21, указанные локали/символы, classpath и фиксированные ресурсы, без конкурентного изменения настроек. Предскажите ответы.

1. US DecimalFormat с setParseBigDecimal читает "1,2,3" до конца. Достаточно ли index==length?
2. Общая de_DE, запрос fr_FR, только Msg.properties и Msg_de.properties. Что вернёт getLocale и откуда root=base? Что изменит noFallback?
3. US currency formatter min/max=2/2. Изменит ли setCurrency(JPY) разряды и сконвертирует ли 67.25?
4. Момент 2024-03-30T23:34:56Z и местный шаблон "uuuu-MM-dd HH:mm". Достаточно ли немецкой Locale без зоны? Почему Berlin даёт 31 марта?
5. Можно ли передать одиночный surrogate в UTF-8 API, если протокол требует отказа вместо замены?

> [!note]- Ответы
> 1. Нет: в данной пробе 123, index=5/errorIndex=-1, грамматика, конечность, диапазон и scale отдельно (§3.1).
> 2. Стандартный поиск выбирает de, root=base от родителя. noFallback в classpath оставляет root (§7.1).
> 3. Нет обоим вопросам: 2/2 остаются, значение не конвертируется, наблюдалось ¥67.25. Разряды/округление — отдельная политика (§10).
> 4. Нет: Instant без зоны не имеет требуемых локальных полей. Berlin даёт 2024-03-31 00:34, момент неизменен (§5.1).
> 5. Не через неявную замену getBytes: в пробе 3f, encoder REPORT дал MalformedInputException; обработайте ошибку (§8.1).

Предпосылки проверены в Check/Prop, это задачи на предсказание, не новые исполняемые упражнения. Для исходных трасс — [README и команда verify.sh](../../examples/core/i18n-serialization/README.md).

## 10. P1 — расширенные контракты и границы проверок (L28–L34)

**L28. PropertyResourceBundle и кодировка.** Нормативный [PropertyResourceBundle Java SE 21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/PropertyResourceBundle.html): InputStream сначала UTF-8; при MalformedInputException или UnmappableCharacterException декодирование повторяется в ISO-8859-1. Свойство java.util.PropertyResourceBundle.encoding=UTF-8 или ISO-8859-1 принудительно выбирает только эту кодировку, другие значения игнорируются. Свойство читается при инициализации класса, дальнейшее изменение не меняет политику. Reader получает уже декодированные символы. Не переносите это на все Properties.load и .properties API. Историческая ссылка [JEP 226](https://openjdk.org/jeps/226) сохранена: A24.1 не открыл обе страницы, A24.3 повторно открыл API и разрешил пробел. В D-A24a API снова доступен, прямой JEP снова HTTP 403, его текст не выдан за прочитанный.

Отдельные JVM Prop: 6b3dc3a90a (k=é UTF-8 с LF), 6b3de90a (Latin1). Default: оба дали é. Forced UTF-8: второй дал MalformedInputException, первый é; изменение свойства на ISO-8859-1 после инициализации не устранило исключение. Forced ISO-8859-1: второй é, первый Ã©. Значение invalid игнорировалось, оба é. Во всех четырёх JVM StringReader("k=é\n") дал é. Это конкретные локальные байты, не все повреждённые файлы или защита от вредоносного ввода.

**L29. Collator и сортировка текста.** [Collator](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/text/Collator.html) задаёт культурно-зависимое сравнение, не String.compareTo по UTF-16. Strength PRIMARY/SECONDARY/TERTIARY/IDENTICAL учитывают разные различия (например, базовые буквы, акценты, регистр; распределение зависит от языка/реализации); decomposition регулирует обработку канонически/совместимо эквивалентных представлений (NO_DECOMPOSITION, CANONICAL_DECOMPOSITION, FULL_DECOMPOSITION). Не универсальная нормализация или защита идентификатора. В Check DE PRIMARY с CANONICAL_DECOMPOSITION дал compare("a","ä")==0 при !"a".equals("ä"); [CollationKey](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/text/CollationKey.html) от того же Collator сравнились как 0. TreeSet принял "a" и отверг добавление "ä"; переход к TERTIARY дал ненулевое сравнение, операций с прежним деревом после изменения Collator не было. Не меняйте компаратор, которым уже упорядочены ключи. Ключи collation сравниваются только от одного Collator с неизменёнными настройками. Если различные строки должны быть разными ключами, выберите явный дополнительный критерий (например, естественный порядок String при равном collation), согласованный с контрактом равенства. Связь с Set-контрактом — [CORE-UTIL](utilities.md). Полная decomposition/strength/provider матрица и скорость не измерялись.

**L30. Проверка тегов.** Check: Locale.forLanguageTag("en-US-abc") отбросил некорректный суффикс и вернул en-US; new Locale.Builder().setLanguageTag("en-US-abc") дал IllformedLocaleException. [Locale.Builder](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Locale.Builder.html) проверяет синтаксис, не существование языка/региона или поддержку расширений каждым сервисом. Не обещайте неизменный round-trip произвольного тега (нормализация/отбрасывание). Проверенные u-nu-arab цифры в §1.

**L31. Formatter.withZone/Chronology.** См. §5.1: locale для текста/шаблона, chronology для календаря, zone для смещения, decimal style для цифр и знаков. Проверены ca/nu, Buddhist year и Berlin date transition, не все календари, rg/tz или версии данных.

**L32. MessageFormat.** [MessageFormat](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/text/MessageFormat.html) разделяет шаблон перевода и аргументы. {0} — позиция аргумента; одинарный апостроф открывает/закрывает буквальный фрагмент, два подряд дают апостроф. Check: "'{0}' / ''{0}''" с 67 дал {0} / '67'. "{0,number}" с Locale.GERMANY и 67.25 дал 67,25; строковый аргумент "{1}" простого "{0}" сохранился буквальным текстом. Доверенный перевод определяет шаблон, пользовательский текст передаётся значением, не частью синтаксиса; это не доказательство безопасности всех инъекций/HTML. Локаль влияет на подформаты чисел/дат. [ChoiceFormat](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/text/ChoiceFormat.html) выбирает текст по диапазонам, не полные ICU plural rules (не проверялись).

**L33. Деньги, проценты и компактное отображение.** NumberFormat.getCurrencyInstance(locale) выбирает формат; setCurrency(Currency.getInstance("JPY")) не конвертирует валюту и не обновляет min/max fraction digits. В Check US currency formatter 2/2 до и после, BigDecimal 67.25 → ¥67.25. Задайте валюту, min/max разряды и режим округления явно по предметному договору, не только Currency.getDefaultFractionDigits. Процентный формат умножает для отображения на 100: US .67 → 67%. US compact SHORT 12345 → 12K: округлённое представление, не изменение числа или точный формат хранения. Строки зависят от локальных данных, никаких конвертаций/банковской/налоговой политики. См. [Currency](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Currency.html).

**L34. Поставщики локальных данных.** [LocaleServiceProvider Java SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/spi/LocaleServiceProvider.html): CLDR — Unicode CLDR, COMPAT — совместимые с прежними JDK данные (устаревший провайдер), SPI — подключённые реализации сервисов, HOST — настройки ОС при наличии поддержки. java.locale.providers задаёт порядок: если нужный сервис недоступен, проверяются следующие подходящие провайдеры/кандидаты. Наличие локали в одном сервисе не доказывает поддержку всех операций; свойство не фиксирует ревизию данных/vendor/OS. Исторически A24.1 COMPAT дал те же 29 строк и exit0, но stderr 148 байт с предупреждением. В D-A24a отдельно скомпилирован неизменённый I18nProbe и запущен с COMPAT (не verify.sh): javac/JVM exit0, diff0 к 29-строчному эталону, stderr 2 строки/148 байт с предупреждением о будущем удалении COMPAT. Этот вывод совпал, но условие пустого stderr штатного runner для отдельной JVM не выполнено. Не доказательство равенства или различия всех локальных данных; канонический runner сохраняет CLDR. Новых поставщиков/версий и HOST/SPI матрицы не исследовали.

## 11. Матрица принятых вопросов: 27 P0 / 7 P1 / 4 P2

В каждой строке дана **точка объяснения**, а не «номер теста». Маркеры `L01–L29` относятся к stdout в [полном принятом G1 §6.1](../../docs/plans/CORE-I18N-SERIAL.md). Обе программы исторически опубликованы в [запускаемом комплекте G2](../../examples/core/i18n-serialization/README.md); интегрированный [CI #45184055313](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45184055313) completed/SUCCESS на `95bc9a0b329491a1e8b9670d4636760c88a47d88`.

| ID | Механизм, пример и граница |
|---|---|
| L-01 | §1 BCP47, script/region, `sr-Latn-RS` |
| L-02 | §1.1, §7.1: три default, category-specific calls и default fallback; отдельная JVM, не конкурентность |
| L-03 | §2 тот же BigDecimal: US/DE вывод L04/L05 |
| L-04 | §2: US grouping/decimal vs G1 DE decimal/grouping, FR U+202F; аналогичные числа, не тот же source |
| L-05 | §2 format value ≠ изменение BigDecimal |
| L-06 | §2: pattern и localized pattern, Symbols, проверка factory subtype |
| L-07 | §2: finite BigDecimal, special Double, signed zero и предел Long/Double |
| L-08 | §3.1: 9/13 исторический partial; полный 1,2,3→123, отдельная grammar policy |
| L-09 | §3 ParseException runtime |
| L-10 | §4 HALF_EVEN 2 vs HALF_UP 3 |
| L-11 | §2, §4: min/max 2:3→1:1→4:4, UNNECESSARY и неизменность исходного значения |
| L-12 | §5 localized DateTimeFormatter US/DE |
| L-13 | §5 LocalDate/Instant не меняются от языка |
| L-14 | §5.1: withLocale vs localizedBy ca/nu, zone/Instant, rg/tz нормативно |
| L-15 | §6 Turkish I/dotless i |
| L-16 | §8 UTF-8/UTF-16BE vs Locale |
| L-17 | §7.1: кандидаты, selected bundle/parent, classpath пример |
| L-18 | §7.1: missing bundle, missing key after parents и wrong-type CCE |
| L-19 | §1: u-nu-latn исторически, arab digits и code points |
| L-20 | §1, §5, §8, §9 provider/CLDR/version drift |
| L-21 | §4: integer format 68 vs parse 67 index2 |
| L-22 | §3 German NumberFormat parse ≠ Double.parseDouble |
| L-23 | §2–§4: precision, special values, whole-input не строгая грамматика, integer parse |
| L-24 | §2, §9 NumberFormat mutability / concurrent NOT RUN |
| L-25 | §7.1: FR→DE before held root, noFallback root, named module boundary |
| L-26 | §5, §6, §9 UI vs wire; Locale.ROOT |
| L-27 | §8.1: actual hex, replacement vs REPORT, defaultCharset/file/stdout/native distinctions |
| L28 | §10: InputStream UTF-8 fallback, forced properties separate JVM, Reader; JEP HTTP403/API доступен |
| L29 | §10: DE PRIMARY/TERTIARY, keys/Set equivalence, decomposition границы |
| L30 | §10: malformed tag truncation vs Builder exception; синтаксис не поддержка |
| L31 | §5.1/10: localizedBy vs withLocale, actual Buddhist digits/zone transition |
| L32 | §10: apostrophe/argument/subformats; ICU NOT RUN |
| L33 | §10: currency retains 2/2, percent67%, compact12K; не FX |
| L34 | §10: provider priority, standalone COMPAT diff0/stderr warning, не vendor matrix |
| L35 | P2 cross-JDK/OS/CLDR matrix **NOT VERIFIED** |
| L36 | P2 Unicode normalization/grapheme/IDNA/spoofing **NOT VERIFIED** |
| L37 | P2 ICU plural rules **NOT VERIFIED** |
| L38 | P2 глобальный setDefault/concurrency **NOT VERIFIED** |

## 12. Источники A/C и честные границы

**A (Java SE 21):** [Locale](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Locale.html), [NumberFormat](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/text/NumberFormat.html), [DecimalFormat](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/text/DecimalFormat.html), [DateTimeFormatter](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/time/format/DateTimeFormatter.html), [ResourceBundle](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/ResourceBundle.html), [StandardCharsets](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/charset/StandardCharsets.html), [JEP 226](https://openjdk.org/jeps/226). Показанные контракты API отделены от региональных строк *конкретного* OpenJDK.

**C — реально подтверждённые широкие интервью-вопросы:** [Q-TEAMLEAD](https://github.com/teamlead/java-interview-questions/blob/main/README.md) о локализации; [Q-CHERNYSHOV-RU](https://github.com/Shell26/Java-Developer/blob/master/core.md) об интернационализации/локализации. Источники не подтверждают, что на собеседованиях обязательно спрашивают `ParsePosition`, CLDR drift или `ResourceBundle`-кодировку; для этих точных вопросов отмечаем **C GAP**, но объясняем их по нормативному API.

В историческом [A24.1, §4](../../docs/audits/java-core-full-2026-11-24/A24.1-CORE-I18N.md) открывались технические обсуждения группирования NumberFormat и ResourceBundle; они подсказывают формулировки, не частоту интервью. Кандидаты узких банков ExamClouds, PoolString, Programmeren тогда не удалось открыть полностью; C GAP остаётся. Нового исследования C в D-A24a не было.

**Исторический G1 evidence роли 01/04, НЕ авторский G2 runner:** Debian GNU/Linux13, OpenJDK 21.0.12.1, CLDR provider, фиксированная UTF-8 консоль; полный `I18nProbe.java` даёт **29 stdout-строк** [G1 §6.1](../../docs/plans/CORE-I18N-SERIAL.md), stdout SHA-256 `620ac75eb8c4baf0366e17ebd89384fd51b1b505007bceabf9b4c7cf9213b332`; source SHA-256 `f44886184d994bcc86842e51d8204619fc152ecb63aa6da435b9053d3706300d`. По G1 отдельно выполнялись **6 истинных javac-negative** (L_N01–L_N06); это не runtime ParseException и не часть stdout. Локальное подтверждение G1 само по себе не подтверждало G2; теперь полные [G2-исходники и fixtures](../../examples/core/i18n-serialization/README.md) отдельно опубликованы и проверены интегрированным [CI #45184055313](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45184055313) на `95bc9a0b329491a1e8b9670d4636760c88a47d88`. Это исторические результаты соответствующих SHA, а не новая проверка D-A24a.

**Исторические NOT RUN (до D-A24a):** все embedded Java fragments как отдельные compilation units; 12 isolated compiler-negative и 2 `@Serial` warning-only в обычном позитивном CI; конкурентное изменение defaults и NumberFormat; property bundle fallback/encoding, Collator, MessageFormat, все P2; другие JDK/vendors/CLDR/OS и точная версия CLDR; реальное банковское округление и production wire protocols; GUI Obsidian/IDE, внешние HTTP/anchors. Статусы [CURRICULUM](../../docs/CURRICULUM.md) и [COVERAGE](../../docs/COVERAGE.md) отражают отдельно принятую степень покрытия, а не результат одной пробы.

**Фактическая проверка D-A24a (02).** [Полное приложение: временные исходники, команды, stdout/stderr и хеши](https://github.com/Melchiorius/backend-interview-labs/issues/396#issuecomment-7261245475). Debian GNU/Linux 13 / OpenJDK 21.0.12.1. Check.java 38 LF/9023 байта, Prop.java 17 LF/1460 байт, Props.java 4 LF/645 байт. Одна строгая компиляция трёх исходников javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics и отдельные JVM Props/Check exit0; compiler stdout/stderr и JVM stderr пусты. Check 15 групповых меток/673 байта после машинных проверок, не тесты. caught захватывает только операцию, точный класс проверяется вне catch; Bad отвергает намеренно отсутствующий AssertionError. Prop также проверяет точный класс вне caught, пустая задача возвращает null; отдельный missing-AssertionError контроль выполнен в Check, не Prop. Четыре отдельные Prop JVM (default/forced UTF-8/forced Latin1/ignored property), все exit0/stderr0, по две строки stdout; проверены локальные bytes, Reader и неизменность настройки после инициализации класса. Новых compiler-negative/warning-only компиляций нет. Исторические 6 L + 6 S, два @Serial warning-only исходника, отдельное историческое предупреждение ExtraSerial и 24 ожидаемых отклонения штатного CI — разные области, не суммируются.

Роль 02 восстановила пять точных входов runner и README (не клон); Git blob/mode до/после совпали, bash -n exit0, G1 §6.1/6.2 — четыре точных совпадения (два исходника после удаления только начального комментария Theory и оба эталона). Перед исполнением прочитан неизменённый SerializationProbe: байты создаются самой программой, никаких внешних сериализованных данных. LC_ALL=C, сняты JAVA_TOOL_OPTIONS/JDK_JAVA_OPTIONS/_JAVA_OPTIONS, временная PATH-обёртка /usr/bin/java добавляет -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8, для двух режимов language/country/timezone, перед неизменёнными аргументами runner. Три bash verify.sh exit0/stderr0, один маркер 1 строка/120 байт, cmp маркеров exit0. В отдельных Props с теми же флагами general/FORMAT/DISPLAY: default en_US/en_US/en_US (без overrides языка/страны/зоны), zone Etc/UTC; en_US/en_US/en_US, Pacific/Honolulu; tr_TR/tr_TR/tr_TR, Asia/Tokyo. Language/country соответственно en/US,en/US,tr/TR; user.timezone совпал с zone. defaultCharset/file.encoding/stdout.encoding/sun.stdout.encoding UTF-8 во всех шести Props, native.encoding ANSI_X3.4-1968. Для I18N java.locale.providers=CLDR, для SERIAL свойство не задано явно (null). Это JVM-конфигурации одной ОС/JDK, не нативная locale matrix; Props — внешние отдельные JVM. Внутри runner один javac --release21 -encoding UTF-8 -Xlint:all (exit/stderr, не Werror или assertion compiler stdout), две JVM с исходными флагами CLDR+sun.stdout.encoding для I18N, sun.stdout.encoding для SERIAL; exit/stderr, два diff -u, wc29/20, SHA-256 actual/fixture против G1, trap/marker. Внешние Props/inventory/cmp отдельно. 49 наблюдений за запуск — не тесты/raw CI; actual stdout после trap не сохранён, отдельного replay трёх режимов не было. Отдельная COMPAT JVM (§10 L34) не канонический runner: exit0/diff0 (29 строк/427 байт), stderr 2 строки/148 байт с предупреждением. Не новая приёмка SERIAL.

**Независимая практическая проверка D-A24a (03).** [Фактический отчёт 03: исходники, команды, вывод и хеши](https://github.com/Melchiorius/backend-interview-labs/pull/397#issuecomment-7261562615). Роль 03 использовала собственные Independent.java (40 строк с LF, 10062 байта, SHA-256 `4d0462ce76064151132390cbba1a4785ac9b7e80d3acfd3c335f2d832471e453`), PropertiesCheck.java (17/1654, SHA-256 `96fee80527510aea073936264600ecc61984767eb7cda7b7a494f8123fc08530`) и EnvProps.java (6/580, SHA-256 `6b607cfee17498ceee7b8f8b1811406048d37e1fd94305433931d321929f657c`) на Debian GNU/Linux 13 / OpenJDK 21.0.12.1. Одна строгая компиляция всех трёх исходников `javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics` завершилась с exit 0, оба потока компилятора пусты; отдельная JVM Independent завершилась с exit 0 и пустым stderr. Её stdout содержит 15 групповых меток / 591 байт, SHA-256 `7e37ef46f5f6f7cfb72868fbbe6743eb6b0a3a28c845a5de0399030ee8b6e9be`, а не 15 тестов. В обеих проверяющих программах capture охватывает только проверяемое действие, точный класс исключения проверяется вне catch, собственный Failure отличен от ожидаемой ошибки; намеренно отсутствующий AssertionError отвергнут в Independent и каждой JVM PropertiesCheck (у 02 такой контроль был только в Check, в Prop проверено возвращение null для пустой задачи). Идентичность исключений не требовалась. EnvProps компилировался в составе этой же строгой компиляции, не отдельно.

В Independent подтверждены ограниченные контрасты N01–N07: общая локаль tr_TR, FORMAT de_DE, DISPLAY en_US, соответствующие вызовы формата числа, регистра и локализованного названия, дополнительно фактическая локаль фабрики DateTimeFormatter равна DE и общий поиск ресурса General выбирает General_tr; пять арабских кодовых точек и отбрасывание ошибочного суффикса против IllformedLocaleException; стандартный/локализованный шаблон, подтип фабричного форматтера, роли US/DE разделителей и FR U+202F; точный BigDecimal, специальные Double и отрицательный ноль, Long/Double и потеря точности большого числа. Дополнительно при выключенном parseBigDecimal и включённом integer-only разборе `-0` дал Long 0 (у 02 это нормативная граница). Проверены полный разбор 1,2,3, частичный и неуспешный разбор с индексами и ParseException. Для границ дробных разрядов проверены исходные min/max 2:3, снижение минимума до 1 при установке максимума 1 и повышение максимума до 4 при установке минимума 4; UNNECESSARY дал ArithmeticException, исходный BigDecimal не изменился. Не утверждается, что 03 отдельно сравнил обе границы после каждого setter. Проверены Thai ca/nu с withLocale и localizedBy, отсутствие локальных полей Instant без зоны, переход на следующий день в Berlin и сохранение момента; rg/tz отдельно не исполнялись.

Для N08–N11, N13–N15 роль 03 независимо использовала Words.properties с parent=root и Words_de.properties с child=de (не Msg из проверки 02): при общей DE, FORMAT US, DISPLAY FR и запросе FR выбран немецкий ресурс с наследованием root, noFallback оставляет root в classpath. Подтверждены отсутствующий ключ, отсутствующий набор и неверный тип значения. Для кодировок проверены c3a9/00e9, точные исключения malformed/unmappable при REPORT; байт замены 3f наблюдался в печати, а не проверялся отдельным assertion значения (02 Check проверял именно 3f). Целочисленный формат даёт 68, разбор — 67 с индексом 2. У DE Collator с PRIMARY и CANONICAL_DECOMPOSITION подтверждены эквивалентность a/ä, равенство порядка ключей одного Collator и отказ добавления второго элемента в TreeSet; TERTIARY проверен на отдельной копии Collator, без изменения компаратора существующего дерева. Подтверждены апострофы шаблона MessageFormat, немецкий числовой подформат и буквальный аргумент с фигурными скобками; JPY сохраняет 2:2 разряда, исходный cash не изменяется, percent даёт 67%, compact — 12K. Это конкретные случаи, в том числе предпосылки пяти вопросов N18, не полный набор API и не новое исполняемое упражнение.

Для N12 четыре отдельные JVM PropertiesCheck (default, UTF-8, ISO-8859-1, invalid) завершились с exit 0 и пустым stderr; stdout каждой — одна строка с LF, соответственно 85/107/93/88 байт. Проверены байты 6b3dc3a90a и 6b3de90a, Reader и изменение свойства после инициализации класса во всех четырёх режимах (у 02 изменение после инициализации проверено только в ветке strict UTF-8). Принудительный UTF-8 дал точный MalformedInputException для Latin1, при принудительном ISO-8859-1 UTF-8 байты дали Ã©, значение invalid игнорировалось. Роль 03 самостоятельно открыла API PropertyResourceBundle Java SE 21 и подтвердила уточнение A24.3 L102; JEP 226 не запрашивался 03, HTTP 403 относится к историческому аудиту и 02. Это не контракт всех Properties.load. Новые отрицательные компиляции и компиляции только с предупреждениями не проводились: исторические 6 L + 6 S, два исходника @Serial warning-only, отдельное предупреждение ExtraSerial и 24 отклонения штатного CI не смешиваются.

Для N16 роль 03 отдельно скомпилировала неизменённый I18nProbe с `javac --release 21 -encoding UTF-8 -Xlint:all -Werror` (без -XDrawDiagnostics) и запустила JVM с COMPAT, затем сравнила stdout через cmp: все exit 0, потоки компилятора пусты, 29 строк / 427 байт точно совпали с G1. Но stderr JVM содержит две строки с LF / 148 байт, SHA-256 `c08f90ad0af4966dd495978a7b0d0aac4d7a8d988b4b89cd9bb0adbd3e000c02`: предупреждение о будущем удалении COMPAT, с собственным временем, не хеш предупреждения 02. Это предупреждение при выполнении, не при компиляции; непустой stderr нарушил бы условие канонического runner, который сохраняет CLDR. Отдельный опыт не является запуском этого runner с COMPAT или доказательством эквивалентности всех поставщиков данных.

Роль 03 самостоятельно восстановила пять точных входов общего runner и README через GitHub connector (прямой raw GitHub DNS недоступен, не чистый клон). Git blob/mode до и после совпали, cmp инвентарей exit 0; в инвентаре 03 есть префикс ./, поэтому его хеш не сравнивается напрямую с инвентарём 02. Четыре блока G1 совпали с исходниками после удаления только первого комментария Theory и с обоими эталонами; bash -n exit 0. При LC_ALL=C, снятых JAVA_TOOL_OPTIONS/JDK_JAVA_OPTIONS/_JAVA_OPTIONS внешняя PATH-обёртка /usr/bin/java добавляет file.encoding/stdout.encoding=UTF-8 и для двух режимов язык/страну/зону перед исходными аргументами runner (CLDR и sun.stdout.encoding для I18N, sun.stdout.encoding для SERIAL). Три запуска неизменённого runner завершились exit 0/stderr 0, маркер 1 строка с LF / 120 байт, SHA-256 `3131a7403003b721426ff98bb047d67ce3f8f245935ce3d522ea0d10e1db2442`, cmp маркеров exit 0. Шесть отдельных EnvProps JVM завершились exit 0/stderr 0, по 10 строк с LF: general/FORMAT/DISPLAY default en_US/en_US/en_US, Etc/UTC без переопределений; en_US/en_US/en_US, Pacific/Honolulu; tr_TR/tr_TR/tr_TR, Asia/Tokyo. Язык/страна en/US либо tr/TR, user.timezone совпал с зоной; vendor Debian, defaultCharset/file.encoding/stdout.encoding/sun.stdout.encoding UTF-8, native.encoding ANSI_X3.4-1968, свойство java.locale.providers CLDR для I18N, null для SERIAL (не означает отсутствие поставщиков). Это три конфигурации JVM одной ОС, не матрица нативных локалей. Внешние инвентари, EnvProps и cmp маркеров отделены от внутренних проверок runner: одна компиляция `javac --release 21 -encoding UTF-8 -Xlint:all` с контролем exit/stderr (не Werror и не проверка compiler stdout), две JVM с контролем exit/stderr, два diff -u, wc 29/20, SHA-256 фактического и эталонного stdout против G1, trap/маркер. Фактический stdout программ после trap не сохранён, отдельного повторного запуска обеих программ для его получения не было. 49 наблюдений за запуск — не тесты и не 49 сырых строк CI. Только оригинальные доверенные байты сериализации, созданные самой программой; новых проб SERIAL или приёмки D-A24b нет.

Следующий неизменённый NOT RUN описывает пределы авторской проверки 02. Отдельные пределы 03: чистый клон, локальный Gradle/JUnit, компиляция всех inline-фрагментов, повтор исторических 12 отрицательных и двух warning-only исходников, именованный модуль с Control, отдельные rg/tz, снятие stdout override, полные матрицы локалей/поставщиков/JDK/CLDR/ОС/Unicode, normalization/graphemes/IDNA/ICU, безопасность/production/финансы, конкурентность/benchmark, GUI/HTTP/anchors, P2 и новое исследование C не проводились. Временные Independent, PropertiesCheck и отдельная COMPAT-проверка не входят в штатный CI. При внесении данного дополнения роль 02 не проводила новых экспериментов.

**NOT RUN в D-A24a:** чистый клон/локальный Gradle/JUnit, все inline-фрагменты, исторические 12 отрицательных и 2 warning-only исходника, именованный модуль с Control, отдельные rg/tz probes, полный набор локалей/провайдеров/CLDR/vendor/OS, новое снятие stdout override, полная Unicode decomposition/normalization/graphemes/IDNA/ICU, безопасность/production/платежи, конкурентность/benchmark, Obsidian/IDE GUI, полный HTTP/anchors, новое исследование C, P2. Сериализация — только оригинальный доверенный совместный runner, новых serial probes или внешних байтов нет. Статусы требований не повышены автором.
