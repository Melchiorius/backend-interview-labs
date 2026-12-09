# EX-INT-STATE-01 — атомарный пакет перемещений товара

**Задача для самостоятельной реализации.** Вы уже разобрали [одиночный перенос запасов](../../../examples/integration/int-state/README.md). Теперь клиент должен иметь возможность отправить целую последовательность перемещений: например, товар сначала поступает на промежуточный склад, затем уходит дальше. Весь пакет должен быть одной логической операцией. Даже если первые перемещения допустимы, отказ позднего перемещения означает отказ всей заявки.

Вам нужно реализовать объект BatchInventory, соблюдая контракт при обычных и конкурентных вызовах. Не требуется повторять устройство разобранного примера; выбор алгоритма ваш. Тесты проверяют публичное поведение, а не название коллекции, наличие synchronized или конкретную стратегию блокировки.

> Заготовка, эталон, тесты и Gradle-файлы реализованы. Выполнение student-red/reference-green, проверка classpath и мутационные контроли подтверждаются только фактическими результатами ниже.

## Предварительные знания

[Records](../../../knowledge/01-java-core/records.md), [равенство](../../../knowledge/01-java-core/equality.md), [неизменяемость и копирование](../../../knowledge/01-java-core/immutability.md), [целочисленная арифметика](../../../knowledge/01-java-core/numbers.md), [контракты коллекций](../../../knowledge/02-collections/contracts.md), [конкурентные коллекции](../../../knowledge/02-collections/concurrent.md), [составные операции и гонки](../../../knowledge/03-concurrency/race-conditions.md), [JMM](../../../knowledge/03-concurrency/java-memory-model.md), [мониторы](../../../knowledge/03-concurrency/monitors.md), [потоки](../../../knowledge/03-concurrency/threads.md) и [CountDownLatch](../../../knowledge/03-concurrency/countdown-latch.md). Не нужно заново реализовывать эти механизмы.

## Публичный контракт

В пакете edu.labs.stock предоставлены следующие типы:

```java
record StockKey(String location, String product) { /* предоставлен */ }
record Move(StockKey from, StockKey to, int units) { /* предоставлен */ }
enum Outcome { APPLIED, UNKNOWN_KEY, INSUFFICIENT, OVERFLOW }
```

Это краткое описание сигнатур, не код, который следует копировать вместо предоставленных public типов. StockKey состоит из двух non-null, nonblank строк; сравнение по значению обоих компонентов, регистр и пробелы значимы, нормализации нет. Null → NullPointerException, blank → IllegalArgumentException. Move требует оба ключа non-null (NullPointerException), разные по equals, один и тот же product и units >0 (IllegalArgumentException при нарушении). Record equality реализовывать не нужно.

Реализуемый public класс с теми же сигнатурами в student и reference:

```java
public BatchInventory(Map<StockKey, Integer> initial)
public Outcome transferBatch(List<Move> moves)
public Map<StockKey, Integer> snapshot()
```

Конструктор принимает фиксированный набор 1..16 ключей, все ключи/значения non-null, все остатки int >=0. Null map/key/value → NullPointerException; пустая карта, размер >16 или отрицательный остаток → IllegalArgumentException. Нулевой и Integer.MAX_VALUE остатки допустимы. Объект получает собственное состояние: defensive copy до проверки содержимого owned data, дальнейшие изменения исходной карты не влияют на него. Не публикуйте this из конструктора. Клиент передаёт обычную корректную equals-based карту со стабильным содержимым при копировании и обычный стабильный список; конкурентная мутация входа, raw-type или враждебные коллекции, IdentityHashMap с нестандартной уникальностью равных ключей вне контракта.

transferBatch принимает список 1..16 Move, порядок списка и повторения значимы. Null list/element → NullPointerException; empty или >16 → IllegalArgumentException. Вся форма входа должна быть проверена до работы с состоянием; входной список копируется до использования, неизменяемые Move можно разделять. Нельзя проигнорировать поздний null из-за более раннего бизнес-отказа. Не изменяйте список вызывающего.

Для корректного списка рассмотрите каждое перемещение в исходном порядке, применяя его правила к логическому состоянию после всех предыдущих успешных legs этого пакета. Никаких перестановок, дедупликации, netting или проверки только окончательных сумм.

| Порядок проверки одной leg | Результат при отказе |
|---|---|
| Оба ключа должны существовать | UNKNOWN_KEY |
| Источник должен содержать не меньше units | INSUFFICIENT |
| У получателя после прибавления остаток должен помещаться в int | OVERFLOW |

Если все legs допустимы, метод возвращает APPLIED, и состояние соответствует их последовательному применению. При первой недопустимой leg вернуть её Outcome, не изменив реестр ни на одну leg. Не возвращать null. Непредвиденная ошибка не считается бизнес-успехом. Не требуем rollback после фатальной ошибки VM или аварийного завершения процесса.

Для любого результата набора ключей нельзя добавлять/удалять позиции, все остатки остаются в [0, Integer.MAX_VALUE], суммы каждого товара и общая сумма сохраняются (проверять через long, не int). Склад может иметь разные товары; независимые равные по значению ключи находят ту же позицию.

snapshot возвращает полную unmodifiable map, отделённую от будущих изменений объекта. Ключи и значения immutable, равенство карт по содержимому, порядок обхода не важен. Запись через put или существующий Map.Entry.setValue недопустима. Сохранённый snapshot не меняется при следующих успешных или отклонённых вызовах. Каждая операция transferBatch и snapshot должна быть линейризуемой: существует допустимый порядок **целых** операций, согласованный с тем, что завершившийся до начала другого вызов предшествует ему. Наблюдатель не видит промежуточного состояния отдельной leg; два разных snapshot могут относиться к разным моментам. Нет обещания, что snapshot остаётся актуальным, и нет требований к идентичности экземпляров возвращённых карт.

## Примеры ожидаемого поведения

Пишем A,B,C для трёх складов одного товара P. Все примеры с отдельным начальным состоянием, если не сказано иначе.

| Начальное A,B,C | Список в порядке вызова | Outcome | Итог A,B,C |
|---|---|---|---|
| 67,0,0 | A→B40; B→C30; A→B7; A→B7 | APPLIED | 13,24,30 |
| 67,0,0 | B→C30; A→B40 | INSUFFICIENT | 67,0,0 |
| 67,0,0 | A→B40; B→C41 | INSUFFICIENT | 67,0,0 |
| 67,0,0 | A→B40; B→missing1 | UNKNOWN_KEY | 67,0,0 |
| 2,0,MAX | A→B1; B→C1; C→A1 | OVERFLOW | 2,0,MAX |

В последнем примере итоговые net deltas могли бы поместиться в int, но вторая leg уже недопустима. Пакет должен быть отклонён. Порядок — часть контракта, а не оптимизация, которую можно заменить итоговыми суммами. В первой строке одинаковый перенос на 7 встречается дважды и должен учитываться дважды.

Если два пакета конкурируют за один остаток A67, каждый требует 40, оба не могут быть успешны. При A67,B=C=D0:

- X=[A→B40,B→D5], Y=[A→C40,C→D7].
- Если X APPLIED и Y INSUFFICIENT, итог (27,35,0,5).
- Если Y APPLIED и X INSUFFICIENT, итог (27,0,33,7).

Допускаются обе истории, но outcome каждого потока должен соответствовать итоговой карте. Snapshot в ходе этого выполнения может содержать только исходное состояние или одну из указанных полных карт. В проверке не требуется заставить наблюдателя увидеть каждый вариант.

## Где писать и как запускать

Файлы относительно этой папки:

| Путь относительно этой папки | Назначение |
|---|---|
| [StockKey.java](src/common/java/edu/labs/stock/StockKey.java), [Move.java](src/common/java/edu/labs/stock/Move.java), [Outcome.java](src/common/java/edu/labs/stock/Outcome.java) | Предоставленные типы |
| [src/main/java/edu/labs/stock/BatchInventory.java](src/main/java/edu/labs/stock/BatchInventory.java) | Ученическая заготовка — редактируйте её |
| [src/test/java/edu/labs/stock/BatchInventoryTest.java](src/test/java/edu/labs/stock/BatchInventoryTest.java) | Один общий набор контрактных тестов |
| [src/reference/java/edu/labs/stock/BatchInventory.java](src/reference/java/edu/labs/stock/BatchInventory.java) | Доступный эталон — открывайте после собственной попытки |
| [settings.gradle.kts](settings.gradle.kts), [build.gradle.kts](build.gradle.kts) | Изолированный Gradle build |

В заготовке незавершённая логика, включая конструктор, обозначена TODO/UnsupportedOperationException, не фиктивным APPLIED. Локальная изолированная компиляция common/student прошла; функциональный red той же JUnit suite ещё не наблюдался. Не изменяйте предоставленные типы, тесты или Gradle, чтобы обойти требования.

Команды из корня репозитория (JDK21, wrapper Gradle8.8, JUnit Jupiter с BOM5.11.4; первая загрузка зависимостей может требовать интернет):

```bash
./gradlew -p exercises/integration/stock-batch clean test --rerun-tasks --no-daemon
# После собственной попытки: те же тесты, но с reference.
./gradlew -p exercises/integration/stock-batch clean test -Preference=true --rerun-tasks --no-daemon
```

PowerShell в корне:

```powershell
.\gradlew.bat -p exercises/integration/stock-batch clean test --rerun-tasks --no-daemon
.\gradlew.bat -p exercises/integration/stock-batch clean test -Preference=true --rerun-tasks --no-daemon
```

Не запускайте обе clean-команды параллельно в одном working tree. Ожидается, что starter компилируется и падает именно на функциональном TODO/нарушенном контракте, а не на настройке, компиляции или таймауте; тот же набор тестов проходит с reference. Целевой reference прошёл восемь тестов; результаты и ограничения ниже. Другие упражнения не должны компилироваться в этом запуске. Реализованы common, main, reference и test source sets, каждый каталог один раз; test compileClasspath и runtimeClasspath содержат common и только выбранную реализацию BatchInventory с одним binary name. Не полагаемся на перекрытие одного класса другим во время запуска. Для подтверждения нужны фактические task graph, обе classpath и CodeSource загруженного класса, а не просто dry-run или BUILD SUCCESSFUL корневой сборки.

Конфигурации IntelliJ в корне: [student](../../../.run/Stock%20batch%20-%20student%20tests.run.xml) и [reference](../../../.run/Stock%20batch%20-%20reference%20tests.run.xml), без абсолютных путей. После обновления Gradle используйте Reload All Gradle Projects, если IDE не видит source roots; `./gradlew projects` должен показать оба composite builds. Фактический импорт IDE, clean clone и рендеринг Obsidian пока NOT RUN; при проблеме используйте явные CLI-команды выше. Не изменяйте вручную общие source roots ради теста одного варианта.

## Что проверят тесты

В каждой группе — свежие небольшие fixtures, публичный API, точные карты, expected exception types и enum values, long суммы, повторное успешное использование после отказа где указано. Не проверяются сообщения исключений, порядок Map, lock class, идентичность возвращаемой карты или порядок планирования. Обозначения T01–08 — группы требований, не число JUnit-методов.

| Группа | Проверяемые условия |
|---|---|
| T01 | Конструктор: ноль/MAX, разные экземпляры равных ключей, разные товары на одном складе. Null map/key/value → NPE (для null entries используем mutable HashMap, чтобы ошибку не бросила фабрика Map.of раньше конструктора); empty/17 keys/negative → IAE. Key blank/null и Move null keys/self by equals/cross-product/zero/negative проверяют предоставленные типы отдельно от поведения BatchInventory. |
| T02 | A67 B0: A→B7 даёт A60 B7; оставшиеся 60 дают A0 B67. Unknown source/destination → UNKNOWN_KEY без добавления ключа, insufficient → INSUFFICIENT без изменения. Unknown destination при insufficient source всё равно UNKNOWN_KEY; insufficient source при full destination — INSUFFICIENT. Равные отдельные экземпляры ключей, unrelated product остаётся неизменным. |
| T03 | Упорядоченная цепочка и повторная leg: первая строка таблицы примеров (13,24,30). На fresh initial B→C30 до A→B40 отвергается, а не переставляется, состояние прежнее. |
| T04 | Valid prefix A→B40 и поздние B→C41 / B→missing1: соответствующий отказ всей заявки, сравнить полный initial, затем успешный допустимый batch. Null list/element (mutable list для null), empty/17 valid legs — исключения без изменения, включая проверку всей формы при более ранней бизнес-ошибке. |
| T05 | Fresh A2 B0 CMAX: [A→B1,B→C1] → OVERFLOW; с добавленной C→A1 тоже OVERFLOW, несмотря на допустимые net deltas. Полное исходное состояние в обоих случаях. Отдельно A1 C(MAX-1) → APPLIED на MAX, обратный перенос → APPLIED; long totals без wrap. |
| T06 | Изменить original Map после конструктора (replace/add/remove); snapshot не меняется. put существующего ключа и entry.setValue → UOE; сохранить S0, выполнить успешный batch, проверить новый S1 и неизменность S0. Mutable list используется как обычный стабильный вход, без конкурентной мутации. |
| T07 | X/Y из примера конкуренции: два actors и observer с общей готовностью/gate; один APPLIED/один INSUFFICIENT, полная outcome-matched final map, набор ключей и суммы. Observer реально сохраняет 64 snapshots, каждый равен одной из трёх полных допустимых карт. Контроллер отдельно проверяет snapshot до и после выполнения. |
| T08 | A=B67,C0; X=[A→B10,B→C3], Y=[B→A7,A→C2]. В обоих последовательных порядках оба APPLIED, итог A62 B67 C5 (sum134). Два actors должны фактически завершиться, независимо от порядка их старта. |

T02–06 специально различают важные неправильные реализации (ошибочная идентичность ключей, частичное изменение при отказе, утечка mutable view). T07/T08 проверяют реальные конечные конкурентные истории, но могут не обнаружить ошибку на конкретном расписании. Никакого требования воспроизвести uninstrumented race на каждом запуске.

## Самопроверка и границы свидетельств

Перед запуском сформулируйте инвариант и аргумент, почему любая разрешённая операция сохраняет его. Укажите, где у вашего метода логическая граница изменения, почему отклонённая заявка ничего не меняет и почему snapshot не наблюдает части операции. Объясните, как исключаются замкнутые зависимости и как безопасно публикуется результат. Тесты не заменяют эти рассуждения.

Проверка T07/T08: actual non-daemon actors, bounded ready/start gate и joins, observer ровно 64 записи, без sleep/проверок мгновенного отсутствия сигнала. Общий монотонный рабочий бюджет 8 s на тест, отдельный 3 s cleanup budget; после фактического termination читаем результаты и ошибки. При failure контроллер открывает gate с abort, прерывает started live actors, предпринимает bounded joins для всех, сохраняет primary/suppressed и interrupt status. Если ошибочное решение навсегда захватило монитор, interrupt не гарантирует завершение: фиксируем FAIL, внешнее ограничение времени процесса/job необходимо, не daemon escape. Не утверждаем, что такой контроль доказывает отсутствие deadlock для всех возможных алгоритмов.

Для автора/ревью: отдельно подтвердить student functional red и reference green тем же набором тестов, реальную изоляцию compile/runtime, тестовые имена/counts/XML без skipped. Три временных semantic mutation controls на отдельной копии (ошибка identity lookup, частичный prefix commit, live mutable-backed view) с actual contract failures, восстановлением эталона и повторной зелёной проверкой; не оставлять мутанты в репозитории. Это проверка дискриминирующей силы тестов, не дополнительное задание ученику. Обычная зелёная CI должна запускать выбранный reference в изоляции и worked runner, плюс сохранять регрессии; незавершённая student не должна делать её красной. Отдельная применимая проверка существующего semaphore pilot при изменении корневых settings не заменяется root build. Reference и применимый pilot фактически прошли; student-red и временные мутации пока NOT RUN.

Не требуются Mockito, новые зависимости, внешние сервисы, БД, платежи, распределённые транзакции или измерения масштабируемости. Контракт намеренно ограничен корректным стабильным входом и конечным реестром. [План INT-STATE](../../../docs/plans/INT-STATE.md) задаёт критерии IS01–18 и точную область работ; это одно упражнение, не новый curricular ID.


### Фактические результаты G2: one-off hosted validation

Координатор разрешил одну временную проверку в существующем `.github/workflows/java-build.yml`, только при `github.event.pull_request.number == 574`. Дополнительных workflow, скриптов/файлов репозитория и зависимостей не добавлялось. Проверка выполнена на GitHub-hosted Ubuntu с Temurin **21.0.13.1+2-LTS** и Gradle **8.8**. Временный условный шаг после получения свидетельств удалён; workflow возвращён побайтно к согласованному варианту с двумя постоянными INT-STATE шагами.

Полный [one-off hosted run 48329894926 / job 148395143035](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48329894926/job/148395143035), временный HEAD `9bdd14c1ac99bd4988fee9f150b4a2addc01a3fe`, лог step 62 (L3422–4626). Весь root job: **66/66 workflow steps SUCCESS**; сама проверка закончилась `STOCK_BATCH_ONE_OFF_VALIDATION=PASS` (L4626). Отдельный [Semaphore pilot 48329895102 / job 148395143587](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48329895102/job/148395143587): **11/11 SUCCESS**.

#### 1. Student RED — ожидаемый функциональный отказ

Команда `./gradlew -p exercises/integration/stock-batch clean test --rerun-tasks --no-daemon --stacktrace`, без `-Preference=true`. В логе: `STOCK_BATCH_SELECTED=main` (L3438), task graph содержит `:compileJava`, `:compileTestJava`, `:test`, но не `:compileReferenceJava` (L3439). Compile/runtime classpaths содержат `build/classes/java/main`, common и JUnit/test dependencies, без `build/classes/java/reference` (L3440, L3447). Фактически загруженный `BatchInventory` имеет CodeSource `.../build/classes/java/main/` (L3450). Компиляция тестов состоялась; затем все восемь тестов выполнились и завершились ожидаемым `UnsupportedOperationException: TODO: constructor`, а не compile/task/timeout ошибкой (L3452–3492). JUnit XML: **tests=8, failures=8, errors=0, skipped=0** (L3671–3678). Student RED подтверждён.

#### 2. Mutation controls — временные копии reference, не коммиты

Каждый мутант создавался на рабочей копии точного reference source; после запуска файл восстанавливался из исходной копии и Git blob SHA снова проверялся. Все три mutant SHA отличались от оригинала, но ни один мутант не опубликован.

| Мутация | Временный blob SHA | Обнаружение | Фактический результат |
|---|---|---|---|
| Identity lookup: `HashMap` → `IdentityHashMap` | `59f9fcccfb06ba9b02a3813323327974602f1ae2` | T02 | 8 tests, 1 assertion failure: ожидался APPLIED, получен UNKNOWN_KEY; errors=0, skipped=0 (L3680–3982) |
| Prefix commit: публикация candidate после каждой leg | `d3f55dc265a6c0d5f520d94e7a03d9728406a92b` | T04 и T05 | 8 tests, 2 assertion failures: обе проверяют неизменность полного состояния после отказа/overflow; errors=0, skipped=0 (L3983–4238) |
| Live mutable-backed snapshot: `unmodifiableMap(state)` + in-place update | `b53964338cfe997732dfe6f44678ac6ffa8a74bf` | T06 и T07 | 8 tests, 2 assertion failures: ранее полученный snapshot меняется после публикации; errors=0, skipped=0 (L4239–4547) |

Для каждого mutant фактически выбран `reference`; task graph включает common/reference/test и не включает main, compile/runtime classpaths используют reference+common и test dependencies без main, CodeSource указывает на `.../build/classes/java/reference/` (identity L3695–3706; prefix L3998–4010; live L4254–4266). Во всех трёх случаях это были JUnit assertion failures после успешной компиляции и запуска той же suite, а не инфраструктурные ошибки.

#### 3. Byte-for-byte restoration и GREEN

Исходный reference blob `5396a00373854181ff595df9c5d3aea39a52a557` подтверждён перед student run и после каждого шага: L3422, L3679, L3926, L4239, L4548 и L4625. После последней мутации восстановлен именно этот blob. Повторный запуск той же команды с `-Preference=true` прошёл: selected=reference, compile/runtime classpaths reference+common+test deps без main, CodeSource `.../build/classes/java/reference/` (L4562–4574); все T01–T08 PASSED, XML **8/0/0/0**, `BUILD SUCCESSFUL` (L4576–4614), итоговый restoration check PASS (L4617–4626).

В проверочном шаге не менялись Java sources, тесты, Gradle build, exercise configuration или fixture. В опубликованном дереве reference остаётся исходного SHA `5396a00373854181ff595df9c5d3aea39a52a557`, тестовый файл — `c8ade84a107e358803296d4bb2cf541943ae3516`. Никакие мутанты или дополнительные файлы не попали в git.

#### 4. Оставшиеся ограничения

Clean clone, ручной запуск IntelliJ IDEA и проверка отображения в Obsidian не выполнялись; это остаётся явно непроверенным. Hosted validation подтверждает описанные конечные тестовые контракты, но не доказывает все возможные interleavings, универсальную liveness или отсутствие дефектов вне проверенных сценариев. G2 передан 00 для проверки свидетельств; PR остаётся Draft, не Ready и не merged. Независимое G4 остаётся обязательным.
