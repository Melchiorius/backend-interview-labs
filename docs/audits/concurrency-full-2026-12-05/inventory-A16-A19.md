# A00 — инвентарь теории A16–A19

Frozen source `a6b18b1bd0f7b953dfee02f235b40c3da394262f`. Строки: физические строки без конечного пустого элемента после LF; исходные ID сохранены. Файлы получены целиком машинно, структурный разбор НЕ является содержательным чтением/вердиктом. Fences: строка открытия–закрытия и info string; смысл, inline snippets и выполнение проверять на этапах. Все статусы содержательной проверки NOT STARTED.

## A16 CON-FORKJOIN

- План `docs/plans/CON-FORKJOIN.md`, blob `2f103fb9bfd2deaeaf0e4618bac1548c21f17427`, L1–154; требования 50 (43/5/2, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/fork-join.md`, blob `c3e5dc2e9183b845d0dd954b683fd8e5ace538e4`, L1–446; matrix rows 50; совпадение нормализованных ID/priority sequence: да; fences 7: 37–47 (mermaid); 51–85 (java); 141–153 (java); 169–174 (text); 232–273 (java); 287–303 (java); 321–333 (java).
- Разделы плана: L1 # CON-FORKJOIN — ForkJoinPool, work stealing, parallel streams: G1; L5 ## 1. Обещание и границы; L9 ## 2. Источники и доверие; L38 ## 3. Stable matrix FJ01–FJ50; L95 ## 4. Trace inline / analytic; L105 ## 5. Exact BASE reuse inventory; L121 ## 6. Proposed G2 scope and checks; L142 ### 6.1 Harness, bounds, actual failures; L152 ## 7. Disposition.
- Разделы статьи: L1 # ForkJoinPool, work stealing и parallel streams; L9 ## 1. Пул, задача, поток; L11 ### I01. Чем ForkJoinPool отличается от ThreadPoolExecutor; L17 ### I02. RecursiveTask и RecursiveAction; L29 ## 2. Divide-and-conquer: конечный граф; L31 ### I03. Инвариант разбиения; L93 ### I04. fork, compute, join, invoke и внешний submit; L109 ### I05. Почему fork одной части и compute другой; L117 ## 3. Состояние, исключения, отмена; L119 ### I06. Получение результата ForkJoinTask; L135 ### I07. Видимость и cancellation; L159 ## 4. Work stealing и состояние пула; L161 ### I08. Локальные очереди, поиск работы; L180 ### I09. Параллелизм, worker и диагностика; L197 ### I10. commonPool и собственный пул; L212 ## 5. Блокировки и ManagedBlocker; L214 ### I11. Когда work stealing не помогает; L222 ### I12. ManagedBlocker: протокол, а не гарантированный новый поток; L279 ## 6. Parallel stream: семантика независимо от исполнителя; L281 ### I13. Режим и Spliterator; L307 ### I14. Неинтерференция, порядок и побочные эффекты; L315 ### I15. Ассоциативность, identity, collect; L337 ## 7. Общие ресурсы и границы проверяемого результата; L339 ### I16. Куда попадает parallel stream, и как завершать owned граф; L355 #### Учёт задач и ограниченная очистка; L372 ## Практика и границы; L385 ## Источники и карта покрытия.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| FJ01 | P0 | 44 | FJ01 L397 P0 |
| FJ02 | P0 | 45 | FJ02 L398 P0 |
| FJ03 | P0 | 46 | FJ03 L399 P0 |
| FJ04 | P0 | 47 | FJ04 L400 P0 |
| FJ05 | P0 | 48 | FJ05 L401 P0 |
| FJ06 | P0 | 49 | FJ06 L402 P0 |
| FJ07 | P0 | 50 | FJ07 L403 P0 |
| FJ08 | P0 | 51 | FJ08 L404 P0 |
| FJ09 | P0 | 52 | FJ09 L405 P0 |
| FJ10 | P0 | 53 | FJ10 L406 P0 |
| FJ11 | P0 | 54 | FJ11 L407 P0 |
| FJ12 | P0 | 55 | FJ12 L408 P0 |
| FJ13 | P0 | 56 | FJ13 L409 P0 |
| FJ14 | P0 | 57 | FJ14 L410 P0 |
| FJ15 | P0 | 58 | FJ15 L411 P0 |
| FJ16 | P0 | 59 | FJ16 L412 P0 |
| FJ17 | P1 | 60 | FJ17 L413 P1 |
| FJ18 | P1 | 61 | FJ18 L414 P1 |
| FJ19 | P0 | 62 | FJ19 L415 P0 |
| FJ20 | P0 | 63 | FJ20 L416 P0 |
| FJ21 | P0 | 64 | FJ21 L417 P0 |
| FJ22 | P0 | 65 | FJ22 L418 P0 |
| FJ23 | P0 | 66 | FJ23 L419 P0 |
| FJ24 | P1 | 67 | FJ24 L420 P1 |
| FJ25 | P0 | 68 | FJ25 L421 P0 |
| FJ26 | P0 | 69 | FJ26 L422 P0 |
| FJ27 | P0 | 70 | FJ27 L423 P0 |
| FJ28 | P0 | 71 | FJ28 L424 P0 |
| FJ29 | P0 | 72 | FJ29 L425 P0 |
| FJ30 | P0 | 73 | FJ30 L426 P0 |
| FJ31 | P0 | 74 | FJ31 L427 P0 |
| FJ32 | P1 | 75 | FJ32 L428 P1 |
| FJ33 | P0 | 76 | FJ33 L429 P0 |
| FJ34 | P0 | 77 | FJ34 L430 P0 |
| FJ35 | P0 | 78 | FJ35 L431 P0 |
| FJ36 | P0 | 79 | FJ36 L432 P0 |
| FJ37 | P0 | 80 | FJ37 L433 P0 |
| FJ38 | P0 | 81 | FJ38 L434 P0 |
| FJ39 | P0 | 82 | FJ39 L435 P0 |
| FJ40 | P0 | 83 | FJ40 L436 P0 |
| FJ41 | P0 | 84 | FJ41 L437 P0 |
| FJ42 | P0 | 85 | FJ42 L438 P0 |
| FJ43 | P0 | 86 | FJ43 L439 P0 |
| FJ44 | P0 | 87 | FJ44 L440 P0 |
| FJ45 | P0 | 88 | FJ45 L441 P0 |
| FJ46 | P0 | 89 | FJ46 L442 P0 |
| FJ47 | P0 | 90 | FJ47 L443 P0 |
| FJ48 | P1 | 91 | FJ48 L444 P1 |
| FJ49 | P2 | 92 | FJ49 L445 P2 |
| FJ50 | P2 | 93 | FJ50 L446 P2 |

## A17 CON-TLOCAL

- План `docs/plans/CON-TLOCAL.md`, blob `98b19b2977cb3cabadfabfa5c228c5a49ce6b5a0`, L1–140; требования 45 (39/4/2, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/thread-local.md`, blob `5cfa687de64358a38a4a1bee39156bda43a99f1c`, L1–521; matrix rows 45; совпадение нормализованных ID/priority sequence: да; fences 11: 38–71 (java); 87–95 (mermaid); 122–142 (java); 156–201 (java); 207–244 (java); 279–305 (java); 342–350 (java); 358–362 (java); 387–396 (mermaid); 404–411 (mermaid); 417–426 (mermaid).
- Разделы плана: L1 # CON-TLOCAL — ThreadLocal, контекст, cleanup и удержание памяти: G1; L5 ## 1. Обещание и границы; L9 ## 2. Источники и доверие; L35 ## 3. Matrix TL01–TL45 (stable IDs); L87 ## 4. Trace inline / analytic; L95 ## 5. Exact BASE reuse inventory; L111 ## 6. Proposed G2 scope; L130 ### 6.1 Harness and acceptance; L138 ## 7. Disposition.
- Разделы статьи: L1 # ThreadLocal: контекст потока, очистка и удержание памяти; L9 ## 1. Модель ассоциации и инициализация; L11 ### I01. Один ключ, разные потоки; L24 ### I02. Когда вызывается initialValue; L75 ### I03. null — не способ обнаружить отсутствие привязки; L81 ## 2. Объектная модель и переиспользование потоков; L83 ### I04. Два локальных значения могут ссылаться на один объект; L101 ### I05. Почему возникает contamination в пуле; L116 ## 3. Владение привязкой и очистка; L118 ### I06. Собственная верхнеуровневая граница; L150 ### I07. Вложенная область: restore вместо безусловного remove; L248 ### I08. Можно ли очистить всё в afterExecute; L259 ## 4. Явная передача контекста; L261 ### I09. Момент capture, установка и восстановление; L309 ### I10. Отказ, CallerRuns и отмена; L317 ### I11. CompletableFuture и parallel stream; L327 ## 5. InheritableThreadLocal: наследование при создании Thread; L329 ### I12. Создание не равно запуску; L354 ### I13. Пул и отключение наследования; L375 ## 6. Удержание памяти: контракт и конкретная реализация; L377 ### I14. Weak key не означает weak value; L430 ### I15. Когда очищается запись и почему это не GC-дедлайн; L446 ## Практика, владение и пределы проверки; L465 ## Источники и карта покрытия.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| TL01 | P0 | 41 | TL01 L477 P0 |
| TL02 | P0 | 42 | TL02 L478 P0 |
| TL03 | P0 | 43 | TL03 L479 P0 |
| TL04 | P0 | 44 | TL04 L480 P0 |
| TL05 | P0 | 45 | TL05 L481 P0 |
| TL06 | P0 | 46 | TL06 L482 P0 |
| TL07 | P1 | 47 | TL07 L483 P1 |
| TL08 | P0 | 48 | TL08 L484 P0 |
| TL09 | P0 | 49 | TL09 L485 P0 |
| TL10 | P0 | 50 | TL10 L486 P0 |
| TL11 | P0 | 51 | TL11 L487 P0 |
| TL12 | P0 | 52 | TL12 L488 P0 |
| TL13 | P0 | 53 | TL13 L489 P0 |
| TL14 | P0 | 54 | TL14 L490 P0 |
| TL15 | P0 | 55 | TL15 L491 P0 |
| TL16 | P0 | 56 | TL16 L492 P0 |
| TL17 | P0 | 57 | TL17 L493 P0 |
| TL18 | P0 | 58 | TL18 L494 P0 |
| TL19 | P1 | 59 | TL19 L495 P1 |
| TL20 | P0 | 60 | TL20 L496 P0 |
| TL21 | P0 | 61 | TL21 L497 P0 |
| TL22 | P0 | 62 | TL22 L498 P0 |
| TL23 | P0 | 63 | TL23 L499 P0 |
| TL24 | P0 | 64 | TL24 L500 P0 |
| TL25 | P0 | 65 | TL25 L501 P0 |
| TL26 | P0 | 66 | TL26 L502 P0 |
| TL27 | P0 | 67 | TL27 L503 P0 |
| TL28 | P0 | 68 | TL28 L504 P0 |
| TL29 | P0 | 69 | TL29 L505 P0 |
| TL30 | P0 | 70 | TL30 L506 P0 |
| TL31 | P0 | 71 | TL31 L507 P0 |
| TL32 | P0 | 72 | TL32 L508 P0 |
| TL33 | P1 | 73 | TL33 L509 P1 |
| TL34 | P0 | 74 | TL34 L510 P0 |
| TL35 | P0 | 75 | TL35 L511 P0 |
| TL36 | P0 | 76 | TL36 L512 P0 |
| TL37 | P0 | 77 | TL37 L513 P0 |
| TL38 | P0 | 78 | TL38 L514 P0 |
| TL39 | P0 | 79 | TL39 L515 P0 |
| TL40 | P0 | 80 | TL40 L516 P0 |
| TL41 | P0 | 81 | TL41 L517 P0 |
| TL42 | P1 | 82 | TL42 L518 P1 |
| TL43 | P2 | 83 | TL43 L519 P2 |
| TL44 | P0 | 84 | TL44 L520 P0 |
| TL45 | P2 | 85 | TL45 L521 P2 |

## A18 CON-VIRTUAL

- План `docs/plans/CON-VIRTUAL.md`, blob `31719e9f86c047b41e83b5c16c2836f85ae1b96b`, L1–145; требования 49 (42/5/2, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/virtual-threads.md`, blob `703650c025c734af491797a9c3fa15b3eb552433`, L1–394; matrix rows 49; совпадение нормализованных ID/priority sequence: да; fences 7: 17–27 (mermaid); 68–89 (java); 134–145 (mermaid); 161–173 (java); 216–247 (java); 265–276 (mermaid); 281–289 (text).
- Разделы плана: L1 # CON-VIRTUAL — virtual threads, pinning, structured concurrency: G1; L5 ## 1. Обещание и границы; L9 ## 2. Источники и доверие; L39 ## 3. Stable matrix VT01–VT49; L95 ## 4. Trace inline / analytic; L101 ## 5. Exact BASE reuse inventory; L118 ## 6. Proposed G2 scope and evidence; L135 ### 6.1 Harness; L143 ## 7. Disposition.
- Разделы статьи: L1 # Virtual threads: жизненный цикл, ресурсы и structured concurrency; L9 ## 1. Модель выполнения и область применения; L11 ### I01. Logical Thread и carrier; L31 ### I02. Когда virtual threads полезны; L39 ### I03. Версии JDK; L49 ## 2. Создание, идентичность и жизненный цикл; L51 ### I04. Stable Thread API; L93 ### I05. Daemon, priority, мониторинг; L101 ### I06. Прерывание и видимость; L109 ## 3. Executor на задачу, cancellation и независимый учёт; L111 ### I07. Per-task executor не является fixed thread pool; L124 ### I09. Четыре разных исхода и pinned accounting hazard; L151 ### I10. CompletableFuture не переключается на VT автоматически; L157 ## 4. I08. Ограничение ресурса не равно ограничению Thread; L181 ## 5. Pinning, блокировки и диагностика; L183 ### I11. Не все операции ожидания одинаковы; L198 ### I13. Как исследовать pinning без ложных выводов; L212 ## 6. I12. ThreadLocal и InheritableThreadLocal в virtual threads; L257 ## 7. Structured Concurrency и ScopedValue — только preview Java 21; L259 ### I14. Связанные подзадачи и область жизни; L291 ### I15. Политика ошибки и фактическое закрытие; L306 ### I16. ScopedValue: отличие от изменяемого TL; L310 ## Практика, владение и пределы проверки; L334 ## Источники и карта покрытия.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| VT01 | P0 | 45 | VT01 L346 P0 |
| VT02 | P0 | 46 | VT02 L347 P0 |
| VT03 | P0 | 47 | VT03 L348 P0 |
| VT04 | P0 | 48 | VT04 L349 P0 |
| VT05 | P1 | 49 | VT05 L350 P1 |
| VT06 | P0 | 50 | VT06 L351 P0 |
| VT07 | P0 | 51 | VT07 L352 P0 |
| VT08 | P0 | 52 | VT08 L353 P0 |
| VT09 | P0 | 53 | VT09 L354 P0 |
| VT10 | P0 | 54 | VT10 L355 P0 |
| VT11 | P1 | 55 | VT11 L356 P1 |
| VT12 | P1 | 56 | VT12 L357 P1 |
| VT13 | P0 | 57 | VT13 L358 P0 |
| VT14 | P0 | 58 | VT14 L359 P0 |
| VT15 | P0 | 59 | VT15 L360 P0 |
| VT16 | P0 | 60 | VT16 L361 P0 |
| VT17 | P0 | 61 | VT17 L362 P0 |
| VT18 | P0 | 62 | VT18 L363 P0 |
| VT19 | P0 | 63 | VT19 L364 P0 |
| VT20 | P0 | 64 | VT20 L365 P0 |
| VT21 | P0 | 65 | VT21 L366 P0 |
| VT22 | P0 | 66 | VT22 L367 P0 |
| VT23 | P0 | 67 | VT23 L368 P0 |
| VT24 | P0 | 68 | VT24 L369 P0 |
| VT25 | P0 | 69 | VT25 L370 P0 |
| VT26 | P0 | 70 | VT26 L371 P0 |
| VT27 | P0 | 71 | VT27 L372 P0 |
| VT28 | P0 | 72 | VT28 L373 P0 |
| VT29 | P0 | 73 | VT29 L374 P0 |
| VT30 | P0 | 74 | VT30 L375 P0 |
| VT31 | P0 | 75 | VT31 L376 P0 |
| VT32 | P0 | 76 | VT32 L377 P0 |
| VT33 | P1 | 77 | VT33 L378 P1 |
| VT34 | P0 | 78 | VT34 L379 P0 |
| VT35 | P0 | 79 | VT35 L380 P0 |
| VT36 | P0 | 80 | VT36 L381 P0 |
| VT37 | P0 | 81 | VT37 L382 P0 |
| VT38 | P0 | 82 | VT38 L383 P0 |
| VT39 | P0 | 83 | VT39 L384 P0 |
| VT40 | P0 | 84 | VT40 L385 P0 |
| VT41 | P0 | 85 | VT41 L386 P0 |
| VT42 | P0 | 86 | VT42 L387 P0 |
| VT43 | P0 | 87 | VT43 L388 P0 |
| VT44 | P0 | 88 | VT44 L389 P0 |
| VT45 | P1 | 89 | VT45 L390 P1 |
| VT46 | P0 | 90 | VT46 L391 P0 |
| VT47 | P0 | 91 | VT47 L392 P0 |
| VT48 | P2 | 92 | VT48 L393 P2 |
| VT49 | P2 | 93 | VT49 L394 P2 |

## A19 CON-FAILURES

- План `docs/plans/CON-FAILURES.md`, blob `11889b0b7b035f87fc247282c14b3eba130ad4db`, L1–145; требования 52 (47/3/2, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/failures.md`, blob `c0b169d9d9755a55946b6538f07a9411cfe60a7a`, L1–371; matrix rows 52; совпадение нормализованных ID/priority sequence: да; fences 5: 53–59 (mermaid); 85–142 (java); 172–177 (mermaid); 240–247 (text); 253–259 (text).
- Разделы плана: L1 # CON-FAILURES — deadlock, starvation, livelock, lock convoy, диагностика: G1; L5 ## 1. Обещание и границы; L9 ## 2. Источники и доверие; L34 ## 3. Stable matrix FL01–FL52; L93 ## 4. Trace inline / analytic; L99 ## 5. Exact BASE reuse inventory; L116 ## 6. Proposed G2 scope and evidence; L135 ### 6.1 Harness; L143 ## 7. Disposition.
- Разделы статьи: L1 # Нарушения прогресса: deadlock, starvation, livelock, lock convoy; L7 ## 1. Что перестало работать; L9 ### I01. Safety и liveness; L24 ### I02. Starvation и livelock: конечный след против «никогда»; L30 ### I03. Convoy и длительное удержание; L36 ## 2. Модель ресурсов и замкнутых зависимостей; L38 ### I04. Условия Coffman; L49 ### I05. Resource-allocation graph и wait-for graph; L65 ### I06. Reentrancy, monitor и собственные зависимости; L73 ## 3. Проектирование исправления; L75 ### I07. Единый строгий порядок ресурсов; L81 ### I08. Частичное владение и изменение состояния; L150 ### I09. Open calls и инвариант; L154 ### I10. Fairness и starvation; L160 ### I11. Retries и конечная асимметрия; L166 ## 4. Зависимости без цикла Java lock; L168 ### I12. Занятый слот executor; L185 ### I13. Другие ресурсы и асинхронность; L191 ## 5. Диагностика средствами Java SE 21; L193 ### I14. Что означает Thread.State; L206 ### I15. ThreadMXBean: область применимости; L222 ### I16. Как подтвердить контролируемый разрываемый цикл; L234 ## 6. Thread dump, JFR и пределы наблюдения; L236 ### I17. Как читать сведения о зависимостях; L276 ## 7. I18. От симптома к проверяемому исправлению; L287 ## Практика, владение и пределы проверки; L308 ## Источники и карта покрытия.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| FL01 | P0 | 40 | FL01 L320 P0 |
| FL02 | P0 | 41 | FL02 L321 P0 |
| FL03 | P0 | 42 | FL03 L322 P0 |
| FL04 | P0 | 43 | FL04 L323 P0 |
| FL05 | P0 | 44 | FL05 L324 P0 |
| FL06 | P0 | 45 | FL06 L325 P0 |
| FL07 | P0 | 46 | FL07 L326 P0 |
| FL08 | P0 | 47 | FL08 L327 P0 |
| FL09 | P0 | 48 | FL09 L328 P0 |
| FL10 | P0 | 49 | FL10 L329 P0 |
| FL11 | P0 | 50 | FL11 L330 P0 |
| FL12 | P0 | 51 | FL12 L331 P0 |
| FL13 | P0 | 52 | FL13 L332 P0 |
| FL14 | P0 | 53 | FL14 L333 P0 |
| FL15 | P0 | 54 | FL15 L334 P0 |
| FL16 | P0 | 55 | FL16 L335 P0 |
| FL17 | P0 | 56 | FL17 L336 P0 |
| FL18 | P0 | 57 | FL18 L337 P0 |
| FL19 | P0 | 58 | FL19 L338 P0 |
| FL20 | P0 | 59 | FL20 L339 P0 |
| FL21 | P0 | 60 | FL21 L340 P0 |
| FL22 | P0 | 61 | FL22 L341 P0 |
| FL23 | P0 | 62 | FL23 L342 P0 |
| FL24 | P0 | 63 | FL24 L343 P0 |
| FL25 | P0 | 64 | FL25 L344 P0 |
| FL26 | P0 | 65 | FL26 L345 P0 |
| FL27 | P0 | 66 | FL27 L346 P0 |
| FL28 | P0 | 67 | FL28 L347 P0 |
| FL29 | P0 | 68 | FL29 L348 P0 |
| FL30 | P0 | 69 | FL30 L349 P0 |
| FL31 | P0 | 70 | FL31 L350 P0 |
| FL32 | P0 | 71 | FL32 L351 P0 |
| FL33 | P0 | 72 | FL33 L352 P0 |
| FL34 | P0 | 73 | FL34 L353 P0 |
| FL35 | P0 | 74 | FL35 L354 P0 |
| FL36 | P0 | 75 | FL36 L355 P0 |
| FL37 | P0 | 76 | FL37 L356 P0 |
| FL38 | P0 | 77 | FL38 L357 P0 |
| FL39 | P0 | 78 | FL39 L358 P0 |
| FL40 | P0 | 79 | FL40 L359 P0 |
| FL41 | P0 | 80 | FL41 L360 P0 |
| FL42 | P0 | 81 | FL42 L361 P0 |
| FL43 | P0 | 82 | FL43 L362 P0 |
| FL44 | P0 | 83 | FL44 L363 P0 |
| FL45 | P1 | 84 | FL45 L364 P1 |
| FL46 | P0 | 85 | FL46 L365 P0 |
| FL47 | P0 | 86 | FL47 L366 P0 |
| FL48 | P0 | 87 | FL48 L367 P0 |
| FL49 | P1 | 88 | FL49 L368 P1 |
| FL50 | P1 | 89 | FL50 L369 P1 |
| FL51 | P2 | 90 | FL51 L370 P2 |
| FL52 | P2 | 91 | FL52 L371 P2 |

