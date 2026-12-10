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

Это схема API, не замена исходников. Capacity положительная (иначе IllegalArgumentException); не требуется заранее выделять память пропорционально capacity. Loader не null. Key не null и не blank (NullPointerException/IllegalArgumentException); сравнивается по String.equals с учётом регистра, без нормализации. Value не null, пустая строка допустима. CacheEntry валидирует key/value так же. До конкурентных вызовов экземпляр безопасно опубликован.

### Что означает доступ

- Попадание в завершённую запись возвращает её значение и переносит в конец порядка доступа (MRU). Снимок не меняет порядок. Отсутствие значения само по себе не вытесняет записи.
- Для отсутствующего ключа атомарно определить: присоединиться к уже зарезервированной активной загрузке либо стать единственным владельцем нового поколения. Владелец вызывает Loader ровно один раз в своём вызывающем потоке. Присоединившийся получает исход именно выбранного поколения, не вызывает Loader, не делает повторный get и не обновляет порядок доступа.
- Успех загрузки публикует значение как MRU **в момент публикации**, при превышении capacity вытесняет самую старую завершённую запись, одновременно выводит поколение из активных. Лимит относится только к завершённым записям, не к активным загрузкам.
- Ошибка завершает и выводит из активных только своё поколение, не меняя готовые значения или их порядок. Более поздний запрос может начать новое поколение. Уведомить прежних участников исходом именно их поколения, без воздействия на новое. Не удалять активную запись до возврата/исключения Loader.
- Возврат прежнего ожидающего после вытеснения его значения или публикации нового поколения не вставляет старое значение и не перемещает новую запись. Два пересекающихся по времени вызова get не обязательно выбирают одно поколение: важно фактическое решение о метаданных.

Snapshot — немодифицируемый, отделённый от дальнейших изменений карты List<CacheEntry> в порядке от самого старого доступа до самого нового, с уникальными ключами, size <= capacity и точными значениями. Ни изменяемые Map.Entry, ни живые представления карты, ни последовательный get для построения снимка не подходят. Промежуточный избыток записей не должен быть наблюдаем.

Короткие решения о метаданных должны быть согласованы. Loader, ожидание исхода и диагностический обратный вызов выполняются вне общего guard. Вызовы загрузки разных ключей могут выполняться одновременно, пока один Loader удерживается на тестовом разрешении, другой клиент может получить готовую запись и снимок. Это не гарантия справедливости или максимального времени захвата блокировки.

### Ошибки и прерывания

До решения о метаданных вызывающий поток проверяет ключ, затем уже установленный флаг прерывания через Thread.interrupted(): для допустимого ключа передаёт checked InterruptedException без резерва, вызова Loader или изменения порядка доступа, очистив прежний флаг. Неверный ключ проверяется первым.

| Событие | Владелец | Присоединившийся |
|---|---|---|
| Loader вернул non-null String | значение | значение того же поколения |
| Loader бросил обычное Exception (включая CompletionException/CancellationException) | новый ExecutionException, immediate cause — исходный объект | новый ExecutionException, immediate cause — тот же объект |
| Loader вернул null | ExecutionException с NPE cause | ExecutionException с тем же NPE cause |
| Loader бросил InterruptedException | исходный IE | ExecutionException с тем же IE cause |
| Loader бросил Error | исходный Error после best-effort settling | ExecutionException с тем же Error cause |

Никаких автоматических повторных попыток внутри get. Прерывание самого ожидающего не равно ошибке Loader. Если присоединившийся клиент прерван в своём ожидании, только его вызов завершается IE; другие участники и Loader не отменяются, метаданные не меняются. Позднее прерывание на быстром попадании или у владельца после проверки входа не обязано получить безусловный приоритет над успехом; Loader отвечает за своё прерывание. Не требуем повторной установки флага при передаче исходного checked IE. Не разворачивать CompletionException до вложенной причины, не путать CancellationException, брошенное самой задачей, с отменой объекта Future.

Вызывающая сторона предоставляет конечный кооперативный Loader, независимый для разных ключей, способный выполняться параллельно; запрещены реентерабельный вызов этого кэша, зависимости между загрузками, внешняя отмена и произвольная несогласованная мутация. Кэш не создаёт executor или потоки, не имеет invalidate/put/close, TTL, refresh, байтового лимита, ограничения числа загрузок, жёсткого срока завершения. Фатальные ошибки VM и нарушение предпосылок вне гарантий. Не нужно ловить произвольные внутренние ошибки метаданных; попытка опубликовать исход при Throwable относится именно к внешнему Loader и проверке результата на null.

### Узкая диагностическая точка

В starter и reference существует также package-private конструктор:

```java
LoadingCache(int capacity, Loader loader, Consumer<String> onJoin)
```

Наблюдатель onJoin не null, не блокируется, не бросает исключений и не входит повторно в кэш. Публичный конструктор использует пустой обратный вызов. Передайте наблюдателю key ровно один раз при **фактическом выборе уже активного поколения не-владельцем**, после захвата его исхода/ссылки, вне guard и до ожидания/возврата исхода. Не сообщайте для попадания или владельца. Не передавайте flight/lock/future и не симулируйте событие по одному лишь старту потока. Наблюдение не требует конкретной реализации протокола и не утверждает физическое состояние ожидания потока.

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

Первая команда должна дать функциональный отказ незавершённой заготовки (student RED, TODO), вторая — успех эталона (reference GREEN) того же набора. Оба результата подтверждены в целевой среде (см. ниже). Не запускайте две clean-команды параллельно в одном рабочем дереве. Первая загрузка зависимостей может требовать интернет. Используйте [IntelliJ student](../../../.run/Loading%20cache%20-%20student%20tests.run.xml) и [reference](../../../.run/Loading%20cache%20-%20reference%20tests.run.xml) с относительным проектным путём. `./gradlew projects` должен показать четыре included builds, выбранный запуск не компилирует другие упражнения. Каталог common подключён один раз; test compile/runtime classpath содержат common и только выбранную реализацию плюс зависимости и test output при запуске. У обеих реализаций одно бинарное имя класса; явно задана зависимость от выбранных classes, строгий compile release21/UTF-8/Xlint:all/Werror.

## Что проверяет набор тестов

T01–07 — группы критериев; в реализованном наборе семь JUnit-методов. Зелёный CI не доказывает правильность произвольной реализации.

| Группа | Наблюдения |
|---|---|
| T01 | Валидация capacity/loader/key/entry, равные отдельные String, case-sensitive, пустое значение, cap1 и большой capacity без eager memory. Null result отдельно в T05. |
| T02 | Hit меняет порядок, snapshot не меняет, eviction/reload и точные detached values, запрет set/add. |
| T03 | A реально вошёл в Loader и удерживается; joiner равного ключа фактически выбрал это поколение; отдельный actor завершил unrelated hit/snapshot до разрешения A; оба исхода и счётчик a=1; второй loader в ошибочной реализации возвращает другой sentinel немедленно. |
| T04 | B загрузился и опубликовался при удерживаемой A (cap1), затем A вытеснил B; старый снимок сохранён. Отдельно failed flight при cap2 не удаляет готовое c. |
| T05 | Общая checked failure с точной cause identity, сохранение порядка b,c, свежий retry и eviction; unchecked CompletionException/CancellationException/IAE не разворачиваются; null return порождает единую NPE cause для owner и joiner, retry успешен. |
| T06 | Owner IE/Error передаётся исходным объектом, joiner EE с той же причиной, retry; один из двух реально присоединившихся прерывается и завершает свой вызов до разрешения Loader, другой получает успех, один loader и фактический выход тела. |
| T07 | Pending IE в отдельном вызывающем потоке для hit и miss не меняет порядок или число загрузок; неверный ключ валидируется до IE; обычные вызовы после этого, eviction и новое поколение. |

Сценарии используют недемонические тестовые потоки, зарегистрированные до start, положительные причинные события входа и выбора поколения, единый монотонный бюджет 8 с на сценарий и отдельные 3 с на очистку. Реальные join(Duration) и !isAlive, передача Throwable в тест, аварийное освобождение разрешающих защёлок только после abort, независимые interrupt/join, сохранение исходной ошибки и suppressed-диагностики очистки. Не применяются sleep, polling Thread.State или успех по отсутствию события за короткое время. Обычная разрешённая загрузка проверяет abort; аварийное разрешение не считается нормальным продвижением. Если код некооперативен или завис на мониторе, таймаут — отказ, не принудительное прекращение.

IC09: присоединившийся клиент возвращает захваченный исход, даже если его значение уже вытеснено. Разбор такой истории в [I03 разобранного примера](../../../examples/integration/int-cache/README.md) и обязательная статическая G4 проверка; обычный T03 не отличает лишнее обновление порядка уже MRU во всех расписаниях. Дополнительной точки управления поздним возобновлением нет. Конечные тесты и мутационные проверки не доказывают линеаризуемость всех историй, справедливость, производительность, жёсткий срок завершения или безопасность произвольного захваченного состояния.

## Фактические проверки G2

[Первый целевой root run48453039771/job148833836929](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48453039771/job/148833836929) exact HEAD `458c8d2a735342c072aa50628c809874590a1852`, combined checkout `c8cec914af6c64239a64f9c8cdde052e048d62d5` L124, ordered BASE/HEAD parents and matching root, SUCCESS69/69 workflow steps. X step65 selected reference L3473, task graph3474, compile/runtime classpaths3475/3481, actual Temurin21.0.13.1+2-LTS L3482, CodeSource reference3485. T04 actual bPublishedBeforeReleaseA=true L3488, T06 interruptedWaiterJoinedBeforeRelease=true survivingLoadCount=1 L3499, T03 actualJoin=true unrelatedHitSnapshotBeforeRelease=true loads=1 L3506. Все семь named cases PASSED L3487–3508, XML-derived names L3509–15, **7 tests / 0 failures / 0 errors / 0 skipped** L3516, BUILD SUCCESSFUL3525. Это finite causal observations, а не физическое состояние ожидания или все расписания. [Первый SEM pilot48453039728/job148833836851](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48453039728/job/148833836851) SUCCESS11/11 на том же combined checkout; projects L258–62 четыре included builds, reference compile287/290, test319/328.

### Однократная серверная проверка: заготовка, три мутации, восстановленный эталон

[Разрешение координатора 00](https://github.com/Melchiorius/backend-interview-labs/pull/582#issuecomment-7572460346) на точный PR582/HEAD и [preflight с anchors](https://github.com/Melchiorius/backend-interview-labs/pull/582#issuecomment-7572404822). Одна временная команда в существующем java-build.yml, только pull_request PR582. [Полный лог run48454356728/job148838371939](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48454356728/job/148838371939), temporary HEAD `2e086f6ef81c59253b918204f063fd5599ee8851`, combined checkout `4fbeb831c591bd886f2ca92d26271a9f764ed4e4` L124, ordered BASE/HEAD parents, root `d2e55e42cefa75aa7de7b259cec3556162ec5798`. Root SUCCESS70/70 workflow steps; временный step66 SUCCESS. Temurin21.0.13.1+2-LTS, Gradle8.8 L3737–38. Каждый variant — свежая команда `./gradlew -p exercises/integration/loading-cache clean test --rerun-tasks --no-daemon`, для reference/mutants добавлено `-Preference=true`. Реально прочитаны JUnit XML в runner (не отдельно скачанные XML), exact семь имён и no skips, actual selected/task graph/both classpaths/CodeSource/JDK/exit status. Один и тот же suite и предоставленные типы, без тестовых подгонок.

| Вариант | Фактический результат | Лог |
|---|---|---|
| Student RED | exit1, 7/7/0/0 (tests/failures/errors/skipped); все T01–T07 реально выполнились и завершились UnsupportedOperationException: TODO: get, не compile/dependency failure | L3739–3829, отказы L3767–98 |
| M1 insertion-order map | temporary blob `d49f2f9e285bf0db6f8876c9b4cdfd9c2d7d1410`, exit1, 7/1/0/0; T02 access order after hit: expected [b=b2,a=a1], actual [a=a1,b=b2] | L3834–3920, assertion L3871 |
| M2 duplicate loader after genuine join | temporary blob `779d2f241dd64c87f2a5021cc60f7faaf17699de`, exit1, 7/3/0/0; T03 duplicate loader result expected 67 actual DUPLICATE; T05/T06 также обнаружили нарушение sharing failure | L3925–4021, targeted assertion L3986 |
| M3 retained failed generation | temporary blob `527741039182b1337ebdbaeeada6f686d2a08030`, exit1, 7/2/0/0; T05 failed flight must retire: fresh retry неожиданно бросил EE с прежним IOException: checked; T06 retry также бросил прежний owner IE в EE | L4026–4129, targeted assertion L4061 |
| Restored reference | exit0, 7/0/0/0; все семь PASSED, actual causal markers, XML summary L4189, validator result L4207 | L4132–4210 |

Student actual selected main/graph L3753–54, compile/runtime L3755/3761, JDK3762, CodeSource main3765. M1, M2, M3, restored reference соответственно selected/graph/compile/runtime/JDK/CodeSource L3849–61, 3940–52, 4041–53, 4146–58. Все варианты содержали только selected variant/common/test dependencies и test output при runtime, без противоположного варианта и других упражнений. Actual XML counts L3824/3915/4016/4124/4202; all five variant validators PASS L3829/3920/4021/4129/4207. Все три мутации обнаружены specific functional assertions (не watchdog/timeout). M2 сохранял исходный фактический onJoin после выбора captured generation; вместо await повторно вызывал loader. M1 менял только accessOrder, M3 — только retirement при failure. Это targeted mutant evidence, не универсальная mutation adequacy.

Точный исходный reference blob `c00f380e204d014014cee0764c92c4c6b4cad63c` проверен перед student/мутациями и после каждого восстановления, L3735/3830/3832/3921/3923/4022/4024/4130/4208. Тот же test blob `b404fd1f0f5cf347698f0768e48a099c0777fabf`, student `6fa235a309f54f2d01c42b1bc0e2bcd85f29e307`, Loader `383ad11a469d10b275cf5f3b960f1a61929bb319`, CacheEntry `6452d9e2605e67282d0bba85c6edf04d675cd21f`, build `121f23d8e9b097d9982fbf79d5ae177b2200859c`: фактические отметки неизменности входов после каждого assert_original. Временная закрытая резервная копия, восстановление через trap и чистый git diff; `LOADING_CACHE_ONE_OFF_VALIDATION=PASS` L4210. Ни один мутант не коммитился. Временный шаг удалён отдельным cleanup commit, workflow восстановлен побайтно к `db97127f4c48b38e36e5e39a8cd63f9d25a1068c`. Все Java/fixture/test/build inputs идентичны исходным; относительно временного HEAD изменены только две README и восстановленный workflow. [SEM pilot на временном HEAD48454356670/job148838371582](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48454356670/job/148838371582) SUCCESS11/11, тот же temporary combined checkout.

На итоговом G2 HEAD `8a7413237dd0b1590a7026c21d146903ee47f41e` [root run48455129473/job148841090335](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48455129473/job/148841090335) SUCCESS69/69: checkout `4024780321e16baefe1523428605163bd25ec14d` L124, выбор reference и граф задач L3475–3476, compile/runtime L3477/3483, JDK L3484, CodeSource L3487, T04 L3490, T06 L3501, T03 L3508, XML names L3511–3517, **7/0/0/0** L3518, BUILD SUCCESSFUL L3527. [Отдельный SEM pilot48455129477/job148841090321](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48455129477/job/148841090321) SUCCESS11/11 на том же checkout, четыре included builds L262–265, проекты/компиляция/тесты L271/293/331. Это исторические результаты, а не результат будущего CI. Локально Debian JDK21 доступен, Gradle/JUnit и DNS для загрузки зависимостей недоступны; локальные compile/test X не заявляются. Чистый клон, IntelliJ, Obsidian не проверены. IC09 остаётся статическим/аналитическим разбором и предметом обязательного независимого G4; не проверены все возможные чередования операций, не заявляется производственная гарантия, жёсткий срок завершения или универсальная линеаризуемость.
