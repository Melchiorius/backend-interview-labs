# EX-CON-SEM-01 — ограниченный внешний сервис

**Теория:** [Semaphore](../../../knowledge/03-concurrency/semaphore.md) · **уровень:** Middle, нюансы Middle+.

## Условие

Интерфейс `Gateway` описывает внешний вызов `execute()`, который возвращает строку и может завершиться исключением.

Реализуйте класс `LimitedService`:

- `LimitedService(int maxConcurrent, Gateway gateway)` отклоняет `maxConcurrent <= 0` через `IllegalArgumentException` и `gateway == null` через `NullPointerException`.
- `String call() throws Exception` вызывает `gateway.execute()`, но **одновременно внутри `execute()` может находиться не более `maxConcurrent` вызовов**.
- При любом завершении `execute()` — нормальном или исключительном — полученное разрешение возвращается.
- Если поток прерван во время ожидания разрешения, `call()` завершается `InterruptedException`, не выполняя `execute()` и не возвращая разрешения, которого не получил.

**Нужные понятия:** `Semaphore.acquire/release` и `finally` разобраны в [статье](../../../knowledge/03-concurrency/semaphore.md). `InterruptedException` означает прерывание операции, которая допускает прерывание. Для тестов используются JUnit Jupiter (проверки результата), Mockito (подставной Gateway), [`Thread`](../../../knowledge/03-concurrency/threads.md) (запуск рабочих участников) и [`CountDownLatch`](../../../knowledge/03-concurrency/countdown-latch.md) (ожидание наступления события).

## Файлы

- [Заготовка](src/main/java/edu/labs/semaphore/LimitedService.java)
- [Gateway — контракт внешней зависимости](src/common/java/edu/labs/semaphore/Gateway.java)
- [JUnit/Mockito-тесты](src/test/java/edu/labs/semaphore/LimitedServiceTest.java)
- [Эталонное решение](src/reference/java/edu/labs/semaphore/LimitedService.java) — можно открыть после собственной попытки

## Запуск конкретного задания

Из корня репозитория с **JDK 21**. Gradle Wrapper находится в корне; первая загрузка Gradle и зависимостей может требовать интернет.

**Windows — своя реализация:**

```powershell
.\gradlew.bat -p exercises/concurrency/semaphore-limited-service test
```

**Linux/macOS — своя реализация:**

```sh
./gradlew -p exercises/concurrency/semaphore-limited-service test
```

Заготовка пока **не реализована**, поэтому функциональные тесты должны завершаться ошибками. Не нужно менять тесты ради зелёного результата: реализуйте контракт в `src/main/java`.

**Эталон — те же тесты, но другая реализация (Windows):**

```powershell
.\gradlew.bat -p exercises/concurrency/semaphore-limited-service test -Preference=true
```

**Эталон (Linux/macOS):**

```sh
./gradlew -p exercises/concurrency/semaphore-limited-service test -Preference=true
```

Gradle использует **три независимых source sets**: `common` — интерфейс `Gateway`, `main` — заготовка, `reference` — эталон. `main` и `reference` зависят от скомпилированного `common` и не объявляют одну и ту же директорию исходников дважды. Параметр `-Preference=true` запускает те же тесты с эталонными классами вместо ученических. Другие лаборатории для этого запуска не компилируются, хотя нужные зависимости Gradle загрузит.

Если IntelliJ сообщает `Java file outside of source root`, после обновления проекта выполните **Gradle → Reload All Gradle Projects**: корневой `settings.gradle.kts` подключает упражнение через `includeBuild(...)`, а вложенный `build.gradle.kts` объявляет `common`, `main` и `reference` как отдельные source sets с явными зависимостями. Ручная разметка папок не нужна.

Для IntelliJ в корне проекта есть общие конфигурации `.run/Semaphore - student tests.run.xml` и `.run/Semaphore - reference tests.run.xml`, без абсолютных путей. **Их фактический импорт в IDE ещё предстоит проверить**. Если IDE не подхватила их, используйте команды выше из терминала.

## Как интерпретировать тесты

Тесты проверяют аргументы конструктора, значение и делегирование, возврат разрешения после ошибки, ограничение одновременных обращений и прерывание ожидающего вызова. При неуспехе откройте отчёт JUnit и сопоставьте название теста с соответствующим контрактом выше и [объяснением семафора](../../../knowledge/03-concurrency/semaphore.md).

### Что именно проверяют T1–T5

| Тест | Наблюдаемый контракт |
|---|---|
| T1 / validatesArguments | Три исходные проверки конструктора. |
| T2 / delegatesAndReturnsResult | Исходное делегирование и результат 67. |
| T3 / releasesPermitWhenGatewayThrows | То же исключение Gateway, затем два последовательных положительных входа в одной capacity1 fixture: holder и probe. Пока holder удерживается, наблюдаем отсутствие преждевременного входа probe, после release — его реальный вход/результат. |
| T4 / neverRunsMoreThanTwoGatewayCallsConcurrently | A и B реально вошли, у каждого отдельный release gate; C сообщает intent. После ограниченного отрицательного окна открывается только A, затем подтверждаются вход C и совместное присутствие B+C; все три результата и termination, peak=2. |
| T5 / interruptionOfWaitingCallerDoesNotConsumePermit | При занятом A прерываем B после intent; явный CANCELLED_IE, ноль входов B, подтверждённое завершение до release A. Probe C при удерживаемом A, затем положительный вход после release. После нормального окончания — повторная capacity1 saturation на том же сервисе, без reset. |

Mockito подставляет только внешний Gateway; рабочие потоки вызывают реальный публичный LimitedService.call(). Роли различаются локальным для потока идентификатором, счётчиками входов и независимыми gates, а не порядком вызовов mock. Отдельный entry-or-done checkpoint позволяет немедленно извлечь ошибку завершившегося работника, не выдавая завершение за реальный вход: например, student TODO не должен превращаться в таймаут ожидания Gateway. Intent перед call не доказывает начало acquire, состояние WAITING или членство в очереди. B может увидеть interrupt до acquire или при ожидании; не требуем точного флага на границе call или отдельного preinterrupt/free-capacity случая. Окно 250 ms — ограниченное наблюдение, не доказательство отсутствия входа при всех расписаниях и не измерение длительности ожидания. Positive entry/reuse обязательны; timeout означает FAIL.

Один монотонный рабочий бюджет 8 s на тест, остаток пересчитывается перед ожиданиями; отдельный общий cleanup budget 3 s. При выходе scope сначала открывает все release gates (не подделывает intent/entry checkpoints), затем прерывает живых зарегистрированных workers и подтверждает termination через bounded join(Duration). Результаты и ошибки читаются после termination; независимая ошибка cleanup сохраняется suppressed без повторного сообщения уже выданной ошибки. Interrupt контроллера проверяется до/после ожиданий, включая завершённый join; поздний interrupt в cleanup восстанавливается и приводит к отказу. Три дополнительных JUnit-метода проверяют только обвязку (одиночная/двойная ошибка, interrupt await/completed join, late cleanup с primary и без него), не расширяют контракт упражнения. Нет sleep, polling WAITING, unbounded join/Executor.close или daemon escape. Внешний job watchdog — 15 min, его timeout также FAIL; завершение любого ошибочного student-кода не гарантируется.

Для свежего запуска добавьте `--rerun-tasks` к командам выше; `./gradlew -p exercises/concurrency/semaphore-limited-service compileReferenceJava --rerun-tasks` отдельно компилирует reference. Student-red должен быть вызван TODO/нарушениями контракта, а не setup/timeout. [Отдельный pilot workflow](../../../.github/workflows/semaphore-pilot.yml) запускает reference; корневой Java-build не заменяет этот результат. Исторические и текущие результаты разделяются в отчётах G1/G2. Даже многократный успешный тест **не доказывает корректность для всех расписаний**, fairness, HB или детерминированное обнаружение каждого mutant.

Это отдельный Gradle-проект с намеренно незавершённой заготовкой: стандартная корневая CI-сборка не должна запускать её как эталон.


**R1 — причинная диагностика обвязки (03).** В закрытом fixture роли, для которых единственный источник interrupt — собственный cleanup, регистрируются явно (startControlled); перед реальным запросом фиксируется принадлежность конкретному actor. В месте конкретной interruptible операции сохраняется identity actual IE (отдельно возможен IE от обнаружения pending-флага, не от блокирующего вызова). Cleanup не дублирует этот известный cancellation как независимую ошибку; при обычном join с требованием успеха cancellation не маскирует отсутствие нормального завершения. Прочие IE сохраняются с точной причиной и actor: независимость отмечается только при известном месте возникновения; если происхождение не установлено, диагностика говорит «interruption attribution unknown», а не обещает определить причину по abort/типу/времени. Три тихих контроля используют действительных участников: закрытое ожидание и собственный запрос cleanup; отдельное реальное IE до abort, доставленное после второго реального IE из закрытого ожидания при cleanup; такой же IE без отметки происхождения. Проверяются точная identity primary/cause, число suppressed (0/1/1), фактический finally/termination, закрытые разрешения и флаг контроллера. Старые проверки не заменены. Это ограниченный протокол, не универсальная атрибуция interrupt в Java.

В SEM публичный LimitedService.call (включая код ученика) не зачисляется целиком в cleanup-only: источник IE пользовательского кода может быть неизвестен; контролируемые служебные peer-ожидания зачисляются явно. Новый harness @Test не меняет контракт LimitedService/Gateway или требования к student/reference; отдельные JUnit-прогоны обязательны.
