# EX-INT-CACHE-01 — кэш с загрузкой по требованию

В [разобранном примере INT-CACHE](../../../examples/integration/int-cache/README.md) клиент сам помещал значения в ограниченный LRU-кэш. Теперь клиент знает только ключ. Если значения нет, его нужно вычислить вызовом Loader, но два клиента, выбравшие одно активное поколение загрузки, не должны запускать это вычисление дважды. При этом медленная загрузка одного ключа не должна удерживать общий доступ к уже готовым записям.

## Предварительные знания

[LinkedHashMap и порядок доступа](../../../knowledge/02-collections/hash-collections.md), [атомарность конкурентных коллекций](../../../knowledge/02-collections/concurrent.md), [контракт equals/hashCode](../../../knowledge/02-collections/contracts.md), [монитор и критическая секция](../../../knowledge/03-concurrency/monitors.md), [CountDownLatch и публикация](../../../knowledge/03-concurrency/countdown-latch.md), [прерывание и join](../../../knowledge/03-concurrency/threads.md), [Future и исключения](../../../knowledge/03-concurrency/futures.md), [исключения](../../../knowledge/01-java-core/exceptions.md), [records](../../../knowledge/01-java-core/records.md), [неизменяемость](../../../knowledge/01-java-core/immutability.md). В [плане INT-CACHE](../../../docs/plans/INT-CACHE.md) есть карта IC01–17 и ссылки на Java SE21 API.

## Публичный контракт

Предоставлены Loader и CacheEntry. Реализуйте LoadingCache, не меняя общие типы, тесты или сборку.

```java
@FunctionalInterface
public interface Loader {
    String load(String key) throws Exception;
}

public record CacheEntry(String key, String value) { /* validation provided */ }
```

Сигнатуры реализуемого класса:

```java
public LoadingCache(int capacity, Loader loader)
public String get(String key) throws InterruptedException, ExecutionException
public List<CacheEntry> snapshot()
```

Это схема API, не замена исходников. Capacity положительная (иначе IllegalArgumentException); не требуется заранее выделять память пропорционально capacity. Loader non-null. Key non-null/nonblank (NullPointerException/IllegalArgumentException); сравнивается по String.equals с учётом регистра, без нормализации. Value non-null, пустая строка допустима. CacheEntry валидирует key/value так же. До конкурентных вызовов экземпляр безопасно опубликован.

### Что означает доступ

- Попадание в завершённую запись возвращает её значение и переносит в конец порядка доступа (MRU). Снимок не меняет порядок. Отсутствие значения само по себе не вытесняет записи.
- Для отсутствующего ключа атомарно определить: присоединиться к уже зарезервированной активной загрузке либо стать единственным владельцем нового поколения. Владелец выполняет Loader ровно один раз в своём вызывающем потоке. Присоединившийся получает исход именно выбранного поколения, не вызывает Loader, не делает повторный get и не обновляет recency.
- Успех загрузки публикует значение как MRU **в момент публикации**, при превышении capacity вытесняет самую старую завершённую запись, одновременно выводит поколение из активных. Лимит относится только к завершённым записям, не к активным загрузкам.
- Ошибка завершает и выводит из активных только своё поколение, не меняя готовые значения или их порядок. Более поздний запрос может начать новое поколение. Уведомить прежних участников исходом именно их поколения, без воздействия на новое. Не удалять активную запись до возврата/исключения Loader.
- Возврат прежнего joiner после вытеснения его значения или публикации нового поколения не вставляет старое значение и не перемещает новую запись. Два пересекающихся по времени вызова get не обязательно выбирают одно поколение: важно фактическое решение о метаданных.

Snapshot — unmodifiable detached List<CacheEntry> в порядке от самого старого доступа до самого нового, с уникальными ключами, size <= capacity и точными значениями. Ни mutable Map.Entry, ни живые views, ни последовательный get для построения снимка не подходят. Промежуточный избыток записей не должен быть наблюдаем.

Короткие решения о метаданных должны быть согласованы. Loader, ожидание исхода и диагностический callback выполняются вне общего guard. Вызовы загрузки разных ключей могут выполняться одновременно, пока один Loader удерживается на тестовом разрешении, hit и snapshot могут продвинуться. Это не гарантия fairness или максимального времени захвата блокировки.

### Ошибки и прерывания

До решения о метаданных проверить ключ, затем pending interrupt через Thread.interrupted(): для допустимого ключа передать checked InterruptedException без резерва/вызова Loader/изменения recency, очистив прежний флаг. Неверный ключ проверяется первым.

| Событие | Владелец | Присоединившийся |
|---|---|---|
| Loader вернул non-null String | значение | значение того же поколения |
| Loader бросил обычное Exception (включая CompletionException/CancellationException) | новый ExecutionException, immediate cause — исходный объект | новый ExecutionException, immediate cause — тот же объект |
| Loader вернул null | ExecutionException с NPE cause | ExecutionException с тем же NPE cause |
| Loader бросил InterruptedException | исходный IE | ExecutionException с тем же IE cause |
| Loader бросил Error | исходный Error после best-effort settling | ExecutionException с тем же Error cause |

Никакого автоматического retry внутри get. Ошибка/отмена самого ожидающего не равна ошибке Loader. Если joiner прерван в своём ожидании, только его вызов завершается IE; другие участники и Loader не отменяются, метаданные не меняются. Поздний interrupt на быстром hit или у владельца после проверки входа не обязан получить безусловный приоритет над успехом; Loader отвечает за своё прерывание. Не требуем повторной установки флага при передаче исходного checked IE. Не разворачивать CompletionException до вложенной причины, не путать task-thrown CancellationException с отменой handle.

Caller предоставляет конечный кооперативный Loader, независимый для разных ключей, способный выполняться параллельно; запрещены реентерабельный вызов этого кэша, зависимости между загрузками, внешняя отмена и произвольная несогласованная мутация. Кэш не создаёт executor или потоки, не имеет invalidate/put/close, TTL, refresh, байтового лимита, ограничения числа загрузок, hard deadline. Фатальные VM failures и нарушение предпосылок вне гарантий. Не нужно ловить произвольные внутренние ошибки метаданных; settle best effort при Throwable именно внешнего Loader/проверки non-null результата.

### Узкая диагностическая точка

В starter и reference существует также package-private конструктор:

```java
LoadingCache(int capacity, Loader loader, Consumer<String> onJoin)
```

Observer non-null, nonblocking/nonthrowing, без reentry; публичный конструктор использует no-op. Сообщите ровно один раз key при **фактическом выборе уже активного поколения не-владельцем**, после захвата его исхода/ссылки, вне guard и до ожидания/возврата исхода. Не сообщайте для hit или владельца. Не передавайте flight/lock/future и не симулируйте событие по одному лишь старту потока. Наблюдение не требует конкретной реализации протокола и не утверждает физическое состояние ожидания потока.

Подумайте, какие данные должны обновляться вместе, какие уже опубликованы, где проходит граница внешнего вызова, и как каждому старому участнику сохранить доступ к его исходу. Нельзя считать два отдельно потокобезопасных Map единым атомарным протоколом. Полный алгоритм оставлен для самостоятельного решения.

## Где писать и как запускать

| Файл | Назначение |
|---|---|
| [Loader.java](src/common/java/edu/labs/cache/Loader.java), [CacheEntry.java](src/common/java/edu/labs/cache/CacheEntry.java) | Предоставленный контракт |
| [LoadingCache.java](src/main/java/edu/labs/cache/LoadingCache.java) | Ученическая заготовка — реализуйте её |
| [LoadingCacheTest.java](src/test/java/edu/labs/cache/LoadingCacheTest.java) | Единый контрактный набор |
| [Reference](src/reference/java/edu/labs/cache/LoadingCache.java) | Эталон после собственной попытки |
| [settings.gradle.kts](settings.gradle.kts), [build.gradle.kts](build.gradle.kts) | Изолированная сборка |

Из корня репозитория (JDK21, Gradle wrapper8.8, JUnit BOM5.11.4):

```bash
./gradlew -p exercises/integration/loading-cache clean test --rerun-tasks --no-daemon
./gradlew -p exercises/integration/loading-cache clean test -Preference=true --rerun-tasks --no-daemon
```

Windows PowerShell:

```powershell
.\gradlew.bat -p exercises/integration/loading-cache clean test --rerun-tasks --no-daemon
.\gradlew.bat -p exercises/integration/loading-cache clean test -Preference=true --rerun-tasks --no-daemon
```

Первая команда должна дать functional RED незавершённого starter (TODO), вторая — GREEN эталона того же набора. Не запускайте две clean-команды параллельно в одном working tree. Первая загрузка зависимостей может требовать интернет. Используйте [IntelliJ student](../../../.run/Loading%20cache%20-%20student%20tests.run.xml) и [reference](../../../.run/Loading%20cache%20-%20reference%20tests.run.xml) с относительным проектным путём. `./gradlew projects` должен показать четыре included builds, выбранный запуск не компилирует другие упражнения. Common directory подключён один раз; test compile/runtime classpath содержат common и только выбранную реализацию плюс зависимости и test output при запуске. У обеих реализаций одно binary name; явные dependencies selected classes, строгий compile release21/UTF-8/Xlint:all/Werror.

## Что проверяет suite

T01–07 — группы критериев, не утверждение, что любая реализация с зелёной CI верна.

| Группа | Наблюдения |
|---|---|
| T01 | Валидация capacity/loader/key/entry, равные отдельные String, case-sensitive, пустое значение, cap1 и большой capacity без eager memory. Null result отдельно в T05. |
| T02 | Hit меняет порядок, snapshot не меняет, eviction/reload и точные detached values, запрет set/add. |
| T03 | A реально вошёл в Loader и удерживается; joiner равного ключа фактически выбрал это поколение; отдельный actor завершил unrelated hit/snapshot до разрешения A; оба исхода и счётчик a=1; второй loader в ошибочной реализации возвращает другой sentinel немедленно. |
| T04 | B загрузился и опубликовался при удерживаемой A (cap1), затем A вытеснил B; старый снимок сохранён. Отдельно failed flight при cap2 не удаляет готовое c. |
| T05 | Общая checked failure с точной cause identity, сохранение порядка b,c, свежий retry и eviction; unchecked CompletionException/CancellationException/IAE не разворачиваются; null return порождает единую NPE cause для owner и joiner, retry успешен. |
| T06 | Owner IE/Error передаётся исходным объектом, joiner EE с той же причиной, retry; один из двух реально присоединившихся прерывается и завершает свой вызов до разрешения Loader, другой получает успех, один loader и фактический выход тела. |
| T07 | Pending IE в отдельном вызывающем потоке для hit и miss не меняет порядок или число загрузок; неверный ключ валидируется до IE; обычные вызовы после этого, eviction и новое поколение. |

Сценарии используют non-daemon test actors, зарегистрированные до start, положительные причинные события входа и выбора поколения, monotonic 8 s scenario budget и отдельные 3 s teardown. Реальные join(Duration) и !isAlive, передача Throwable в тест, аварийное освобождение permission только после abort, независимые interrupts/joins, primary/suppressed cleanup diagnostics. Не применяются sleep, polling Thread.State или успех по отсутствию события за короткое время. Обычная разрешённая загрузка проверяет abort; emergency release не считается нормальным продвижением. Если код некооперативен или завис на мониторе, timeout — отказ, не принудительное прекращение.

IC09: joiner возвращает захваченный исход, даже если его поколение уже вытеснено. Разбор такой истории в [I03 worked example](../../../examples/integration/int-cache/README.md) и обязательная статическая G4 проверка; обычный T03 не отличает лишний touch уже MRU во всех расписаниях. Дополнительного late-wake seam нет. Finite tests и mutation controls не доказывают linearizability всех историй, fairness, производительность, hard termination или безопасность произвольного captured state.

## Фактические проверки G2

Реализация и тесты опубликованы; целевой runner/reference CI, student RED и три мутации ещё не подтверждены фактическим выполнением. Local Gradle/JUnit и сетевой доступ к зависимостям недоступны; временная hosted validation требует отдельного решения координатора по точным SHA. Не считать план проверки результатом. Авторские controls: M1 insertion order вместо access order (T02), M2 повторный Loader после реального join selection (T03), M3 сохранение failed flight (T05). Тот же named suite без skips, фактические compile/runtime/task graph/CodeSource/JDK/XML, точный исходный reference blob восстановить после каждой мутации и финальный GREEN. Если discriminator не сработал, зафиксировать, не менять время ради удачного расписания. После разрешённого hosted episode удалить временный шаг и восстановить постоянный workflow. Clean clone, IntelliJ, Obsidian и независимое G4 пока NOT RUN.
