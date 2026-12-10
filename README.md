# Backend Interview Labs — база знаний Java Backend

Самостоятельная база знаний по Java и backend-разработке: точные, компактные Markdown-статьи со схемами, короткими фрагментами кода и, где это необходимо, большими Java-примерами и упражнениями с JUnit/Mockito. Материалы рассчитаны на использование **без преподавателя или ИИ**.

## Как пользоваться

**Оглавления и рекомендуемый порядок чтения разделов:**

- [Java Core](knowledge/01-java-core/README.md) — начните здесь, если хотите последовательно пройти основы языка.
- [Collections](knowledge/02-collections/README.md) — коллекции и структуры данных.
- [Concurrency](knowledge/03-concurrency/README.md) — многопоточность и Java Memory Model.
- [JVM Internals & Performance](knowledge/04-jvm/README.md) — устройство JVM, память, исполнение и диагностика.
- [I/O & Networking](knowledge/05-io/README.md) — байты, файлы, сеть, HTTP, асинхронный ввод-вывод и ограничения ресурсов.

1. Выберите тему в [каталоге](docs/CURRICULUM.md) либо посмотрите [необязательные маршруты для нескольких проходов](docs/ROADMAP.md).
2. Прочитайте основное определение и объяснение. При необходимости перейдите по ссылке к связанному понятию; дополнительные Obsidian-callout и специализированные статьи можно оставить на потом.
3. Короткий код уже находится в статье. Большой пример или задача, если они созданы, доступны по ссылке.
4. Для самостоятельной задачи откройте её README и запустите **только её** тесты указанной командой. Вернитесь к теории и уточните непонятное.

Интеграционная практика: [Согласованное состояние склада](examples/integration/int-state/README.md), [Конечная группа независимых задач](examples/integration/int-tasks/README.md), [Локальный LRU и конкурентная загрузка](examples/integration/int-cache/README.md).

**Откройте корневую директорию клонированного репозитория как Obsidian vault.** Навигация ведёт к локальным файлам этой же версии проекта; GitHub служит только для хранения версий, PR и получения обновлений. Диаграммы Mermaid в Markdown Preview IntelliJ отображаются при включённом плагине Mermaid (Settings → Plugins); если вместо схемы виден блок `flowchart`, проверьте этот плагин. Компактный вариант схемы Semaphore проверен в IntelliJ; отображение в Obsidian и переходы между локальными файлами проверяются отдельно.

## Текущая техническая база
- Java 21; основной `main` на момент сверки использует Gradle multi-project.
- JUnit Jupiter уже используется в начальных лабораториях; Mockito подключён в отдельном пилотном упражнении PR #6; в корневых модулях не объявляется обязательной зависимостью.
- Исходный код известных лабораторий: `labs/concurrency/`, `labs/collections/`, `labs/jvm/`, `labs/async/`.
- Для первых лабораторий тесты запускаются через Gradle Wrapper (из корня репозитория):

Windows:
```powershell
.\gradlew.bat :labs:concurrency:test
```

macOS / Linux:
```sh
./gradlew :labs:concurrency:test
```

JDK 21 требуется. Первая загрузка Gradle/библиотек может требовать интернет. Эти команды относятся к модулю `labs:concurrency`; самостоятельное упражнение Semaphore запускается по отдельной инструкции ниже. Их актуальную работоспособность на чистом клоне нужно проверять отдельно.

## Где что искать
- [CURRICULUM.md](docs/CURRICULUM.md) — карта всех запланированных тем.
- [COVERAGE.md](docs/COVERAGE.md) — реально существующие материалы и пробелы.
- [SOURCE_REGISTRY.md](docs/SOURCE_REGISTRY.md) — каталог проверенных отправных точек: спецификации, документация и банки вопросов для аудита полноты будущих статей.
- [ROADMAP.md](docs/ROADMAP.md) — рекомендуемые первый, второй и последующие проходы.
- [STUDY_METHOD.md](docs/STUDY_METHOD.md) — короткая справка самостоятельному читателю.
- [AGENTS.md](AGENTS.md) — требования для авторов и ассистентов.
- [ROLE_MODEL.md](docs/ROLE_MODEL.md) и [WORKFLOW.md](docs/WORKFLOW.md) — организация работы ролей 00–06 и последовательность проверки материалов.
- [Стартовые инструкции для ролей 00–06](docs/roles/README.md) — общий текст запуска и актуальные инструкции ролей; действующие поручения восстанавливаются по GitHub.
- [EXERCISE_AND_TESTING_STANDARD.md](docs/EXERCISE_AND_TESTING_STANDARD.md) — действующий технический контракт независимого запуска упражнений.

**Java Core:** [Типы и значения](knowledge/01-java-core/types.md) (подробная статья с [проверяемым примером](examples/core/TypesAndVariablesDemo.java)), [Преобразования типов](knowledge/01-java-core/conversions.md) ([самопроверка](examples/core/ConversionsDemo.java)), [Передача аргументов](knowledge/01-java-core/parameters.md) ([самопроверка](examples/core/ParametersDemo.java)), [Классы и объекты](knowledge/01-java-core/classes.md) ([проверяемый пример](examples/core/ClassesAndObjectsDemo.java)), [Модификаторы доступа и инкапсуляция](knowledge/01-java-core/access.md) ([многофайловый Java 21 пример](examples/core/access/README.md)), [Наследование и переопределение](knowledge/01-java-core/inheritance.md) ([многофайловый Java 21 пример](examples/core/inheritance/README.md)), [Порядок инициализации](knowledge/01-java-core/initialization.md) ([автономный Java 21 пример](examples/core/initialization/README.md)). Общий [запускаемый пример](examples/core/README.md) не требует Gradle: `java examples/core/ValuesAndReferencesDemo.java` (JDK 21).

**Числа и дата/время Java 21:** [CORE-NUMBERS — overflow, IEEE754, BigDecimal, scale/precision и округление](knowledge/01-java-core/numbers.md); [CORE-DATETIME — Instant, ZoneId/ZoneRules, DST gap/overlap, Period/Duration и Clock.fixed](knowledge/01-java-core/datetime.md). Обе самостоятельные статьи опираются на [принятый G1-план](docs/plans/CORE-NUMBERS-DATETIME.md): **61 ID = 42 P0 / 11 P1 / 8 P2**, **33+38=71 строк исторического G1 stdout, не 71 JUnit-тест**. **Интегрирован runnable G2:** [две самостоятельные Java 21 программы, полные stdout-эталоны и команды](examples/core/numbers-datetime/README.md); запуск из корня: `bash examples/core/numbers-datetime/verify.sh`. Проверка выполняет одну чистую `javac --release 21 -Xlint:all`, две отдельные JVM, два полных `diff -u` и проверку SHA-256 для **33+38=71 строк stdout (не JUnit-тестов)**. На интегрированном author HEAD `4410bf7b374dbce6edafbb5d07328405125b3f3c` [CI #45150568904](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45150568904) завершился успешно; для любого следующего HEAD требуется собственный CI. Выводы с DST зависят от фактической версии tzdb.

**Регулярные выражения и утилиты Java 21:** [CORE-REGEX — Java escaping, Pattern/Matcher, группы, замены, UTF-16 и ReDoS](knowledge/01-java-core/regex.md); [CORE-UTIL — Objects, Comparator, Arrays и представления List](knowledge/01-java-core/utilities.md). Две самостоятельные статьи опираются на [принятый G1-план](docs/plans/CORE-REGEX-UTIL.md), матрица **60 P0 / 13 P1 / 9 P2**. **Интегрирован запускаемый комплект G2:** [два исходника Java 21, два полных эталона стандартного вывода и инструкции](examples/core/regex-util/README.md), воспроизведение из корня — `bash examples/core/regex-util/verify.sh`: одна чистая компиляция `javac --release 21 -encoding UTF-8 -Xlint:all`, две JVM, два полных сравнения `diff -u` с SHA-256 для **33+38=71 stdout-строки (не JUnit-тестов)**. [Технический CI #45162628699](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45162628699) был SUCCESS на `802a964becbd0933418ec20d61f35e83f0b77749`; [первый integrated CI #45163840909](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45163840909) завершился SUCCESS на `eb66aaf3baa21f2ed2eaee046622ab51389b09cc`; [проверка интегрированного авторского HEAD #45164089936](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45164089936) завершилась SUCCESS на `804f4412ad5df1f081cb74e90602bef4fb3d3977`. Эти исторические результаты относятся к указанным SHA; последующие изменения и принятие зафиксированы в [PR #197](https://github.com/Melchiorius/backend-interview-labs/pull/197) (merged). Текущий статус материала — в COVERAGE. 14 compiler-negative из G1 выполнялись ролью 03 отдельно, не в позитивном CI; ReDoS benchmark/timeout NOT RUN.

**Интернационализация и безопасные границы нативной сериализации Java 21:** [CORE-I18N — Locale, BCP47, NumberFormat/DecimalFormat, ParsePosition, даты, ResourceBundle и Charset](knowledge/01-java-core/internationalization.md); [CORE-SERIAL — Serializable, UID, объектный граф, record/enum, readObject и ObjectInputFilter](knowledge/01-java-core/serialization.md). Принятый [G1-план CORE-I18N-SERIAL](docs/plans/CORE-I18N-SERIAL.md) задаёт **54 P0 / 14 P1 / 9 P2 = 77 требований**; локальный G1-код включает **29+20=49 строк stdout двух JVM, а не 49 JUnit-тестов**. **Интегрирован запускаемый комплект G2:** [два Java 21 исходника, два точных stdout-эталона и инструкция](examples/core/i18n-serialization/README.md); запуск из корня — `bash examples/core/i18n-serialization/verify.sh` (одна чистая компиляция, две JVM, два полных `diff -u`, сверка 29+20 строк и G1 SHA-256). [Technical Actions #45182432517](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45182432517) completed/SUCCESS на SHA `648924427813af86c790ea4aaac32ba529b0f86d`; [интегрированный GitHub Actions #45184055313](https://github.com/Melchiorius/backend-interview-labs/actions/runs/45184055313) завершился SUCCESS на авторском HEAD `95bc9a0b329491a1e8b9670d4636760c88a47d88`. Это историческое свидетельство на указанном SHA; последующие изменения и принятие зафиксированы в [PR #205](https://github.com/Melchiorius/backend-interview-labs/pull/205) (merged). Текущий статус материала — в COVERAGE. 12 изолированных ошибок javac и 2 предупреждения `@Serial` в позитивный CI не входят; код не читает недоверенные сериализованные данные. Демонстрация сериализации использует только собственные доверенные локальные байты; не предназначена для недоверенного ввода.

**Объекты и равенство Java 21:** [java.lang.Object, identity и основные методы](knowledge/01-java-core/object.md); [equals/hashCode, контракты и коллекции](knowledge/01-java-core/equality.md) с [воспроизводимым Java-примером](examples/core/equality/README.md).

**Интерфейсы и композиция Java 21:** [интерфейсные контракты и `default`-методы](knowledge/01-java-core/interfaces.md), [композиция, делегирование и выбор архитектуры](knowledge/01-java-core/composition.md) с [общим многофайловым примером](examples/core/interfaces-composition/README.md).

**Вложенные классы и функциональные выражения Java 21:** [static nested, inner, local и anonymous классы](knowledge/01-java-core/nested-classes.md), [SAM, лямбды и ссылки на методы](knowledge/01-java-core/functions.md) с [одним общим запускаемым примером](examples/core/nested-functions/README.md) и сравнением 17 наблюдений.

**Обобщённые типы и стирание Java 21:** [параметры типов, инвариантность, PECS и wildcard](knowledge/01-java-core/generics.md), [стирание типов, raw/unchecked и проверки при выполнении](knowledge/01-java-core/erasure.md) с [одним 18-строчным дидактическим runnable](examples/core/generics-erasure/README.md).

**Исключения и управление ресурсами Java 21:** [иерархия `Throwable`, checked/unchecked, распространение и `finally`](knowledge/01-java-core/exceptions.md), [try-with-resources, порядок закрытия и suppressed-исключения](knowledge/01-java-core/resources.md) с [единым 20-строчным запускаемым примером](examples/core/exceptions-resources/README.md).

**Stream API Java 21:** [источники, промежуточные и терминальные операции, Optional](knowledge/01-java-core/streams.md), [редукции, Collector, parallel и закрытие Stream](knowledge/01-java-core/stream-advanced.md), а также [один воспроизводимый пример с двумя Java-программами](examples/core/streams/README.md) — 44 наблюдения P01–P33 и C01–C11 за два запуска.

**Массивы, строки и буферы Java 21:** [типы массивов, ковариантность, копирование и `Arrays.asList`](knowledge/01-java-core/arrays.md), [String, UTF-16, Unicode и StringBuilder/StringBuffer](knowledge/01-java-core/strings.md) с [общим запускаемым примером на двух Java-программах](examples/core/arrays-strings/README.md) — A01–A24 и S01–S28 (52 наблюдения за два запуска).

**Record и неизменяемость в Java 21:** [компоненты record, конструкторы, `equals` и copy invariant](knowledge/01-java-core/records.md), [владение изменяемым состоянием, defensive copy, `List.copyOf` и live view](knowledge/01-java-core/immutability.md) с [общим запускаемым примером Records + Immutable](examples/core/records-immutability/README.md) — R01–R16 и I01–I10 (26 наблюдений двух запусков).

**Sealed types и pattern matching Java 21:** [разрешённые прямые подтипы, `permits`, `final/sealed/non-sealed`](knowledge/01-java-core/sealed.md) и [flow scoping, `switch`, `when`, record patterns и `MatchException`](knowledge/01-java-core/patterns.md). [Общий запускаемый пример Sealed + Patterns](examples/core/sealed-patterns/README.md) содержит два полноценных Java 21 исходника G1: S01–S11 (11 строк) и P01–P20 (20 строк) — 31 наблюдение двух процессов, не 31 JUnit-тест.

**Enums и управление потоком Java 21:** [enum, конструкторы, `name/ordinal/toString`, идентичность констант и `EnumSet`/`EnumMap`](knowledge/01-java-core/enums.md), [условия, циклы, метки, `switch` и `yield`](knowledge/01-java-core/control-flow.md) и [общий запускаемый пример](examples/core/enums-control/README.md). Две программы дают 30+21 подписанную строку вывода двух отдельных JVM-процессов, а не 51 JUnit-тест.

**Синтаксис и операторы Java 21:** [структура исходного файла, пакеты, импорты, области видимости и `var`](knowledge/01-java-core/syntax.md) и [приоритет, порядок вычисления, `++`/`+=`, переполнение, сдвиги, булевы и условные операторы](knowledge/01-java-core/operators.md). Самостоятельные статьи с матрицей 26+30 вопросов по принятому G1; четыре G1-исходника дают 14+27+3 наблюдения трёх Java-процессов при отдельном запуске, не 44 JUnit-теста. Опубликован [общий runnable Syntax + Operators](examples/core/syntax-operators/README.md): четыре Java 21 исходника, три stdout-эталона и проверка 14+27+3 строк трёх JVM-процессов, а не 44 JUnit-теста. Запуск: `bash examples/core/syntax-operators/verify.sh`.

**Проверки инвариантов и отсутствие результата Java 21:** [языковой оператор `assert`, JVM-флаги `-ea/-da/-esa/-dsa` и обязательная валидация](knowledge/01-java-core/assertions.md); [контейнер `Optional<T>`, eager/lazy fallback, `map/flatMap/filter`, null-контракты и примитивные варианты](knowledge/01-java-core/optional.md). Две самостоятельные статьи с матрицей 49/49 вопросов принятого G1, включая отдельную фактическую проверку `empty.filter` без вызова predicate. Опубликован [общий Java 21 runnable](examples/core/assert-optional/README.md): две программы из [принятого G1 §6](docs/plans/CORE-ASSERT-OPTIONAL.md), три независимых JVM-запуска (AssertProbe без `-ea` и с `-ea`, затем OptionalProbe), три stdout-эталона **15+15+36=66 строк**, не 66 JUnit-тестов. Запуск из корня: `bash examples/core/assert-optional/verify.sh`.

**Аннотации и Reflection в Java 21:** [@interface, типы элементов, @Target/TYPE_USE, SOURCE/CLASS/RUNTIME, @Inherited и @Repeatable](knowledge/01-java-core/annotations.md); [Class, get* vs getDeclared*, вызовы Method/Constructor, InvocationTargetException, nestmates и реальный JPMS exports/opens](knowledge/01-java-core/reflection.md). Две самостоятельные статьи с адресной матрицей **53/53 вопросов принятого G1** (35 P0/10 P1/8 P2). [G1-план исследования и локально воспроизведённые четыре JVM-прогона](docs/plans/CORE-ANNOTATIONS-REFLECTION.md) содержит 23+34+3+3=63 подписанные строки; **это не 63 JUnit-теста**. Опубликован [общий Java 21 и JPMS runnable](examples/core/annotations-reflection/README.md): две самостоятельные Java-программы, два варианта настоящих named modules и **четыре независимых JVM-запуска** (23+34+3+3 stdout). Воспроизведение из корня: `bash examples/core/annotations-reflection/verify.sh`.

**JPMS и ClassLoader Java 21:** [module-info, requires/transitive/static, readability, exports/opens и настоящие named modules](knowledge/01-java-core/modules.md); [ClassLoader delegation, defining-loader identity, child-first, TCCL и CNFE/NCDFE](knowledge/01-java-core/classloaders.md). Две самостоятельные статьи с полной **G1-матрицей 53/53** (33 P0/12 P1/8 P2), опираются на [принятый G1-план](docs/plans/CORE-MODULES-CLASSLOADER.md) с исторически выполненными **4 javac / 6 JVM / 6 stdout diff = 49 строк**, **не 49 JUnit-тестов**. Опубликован [общий Java 21 / JPMS / ClassLoader runnable](examples/core/modules-classloader/README.md) из [technical PR #180](https://github.com/Melchiorius/backend-interview-labs/pull/180): **24 Java исходника** в четырёх компиляционных контекстах, **шесть JVM** (4 named module-path и 2 classpath), шесть независимых stdout-эталонов **11+11+2+2+21+2=49 строк**, не 49 JUnit-тестов. Запуск из корня: `bash examples/core/modules-classloader/verify.sh`.

**Semaphore — первоначальный инфраструктурный пилот Concurrency:** [Semaphore — теория](knowledge/03-concurrency/semaphore.md) и [упражнение с JUnit/Mockito](exercises/concurrency/semaphore-limited-service/README.md). Эталон прошёл отдельные тесты GitHub Actions. Исходники и компактная диаграмма проверены пользователем в IntelliJ. Запуск общих `.run`-конфигураций и отображение в Obsidian остаются отдельными проверками. Другие темы и их фактическое состояние см. в [каталоге](docs/CURRICULUM.md) и [COVERAGE](docs/COVERAGE.md).

Не размещайте в репозитории секреты, пароли или конфиденциальные рабочие данные.
