# A00 — инвентарь теории A06–A10

Frozen source `a6b18b1bd0f7b953dfee02f235b40c3da394262f`. Строки: физические строки без конечного пустого элемента после LF; исходные ID сохранены. Файлы получены целиком машинно, структурный разбор НЕ является содержательным чтением/вердиктом. Fences: строка открытия–закрытия и info string; смысл, inline snippets и выполнение проверять на этапах. Все статусы содержательной проверки NOT STARTED.

## A06 CON-LOCK

- План `docs/plans/CON-LOCK.md`, blob `aa86abbde6fa0cd335ed210eabf4b3260df159ee`, L1–154; требования 48 (39/6/3, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/locks.md`, blob `560ed7909f2400ec723ecc93874f977062d6be65`, L1–431; matrix rows 0; совпадение нормализованных ID/priority sequence: нет — сверить на этапе, не считать дефектом автоматически; fences 9: 25–28 (text); 34–37 (text); 45–49 (text); 58–96 (java); 164–169 (text); 209–249 (java); 261–309 (java); 321–364 (java); 405–409 (text).
- Разделы плана: L1 # CON-LOCK — G1: Lock, ReentrantLock, Condition, fairness и управляемое ожидание; L5 ## 1. Обещание и границы; L9 ## 2. Источники и действительные loci; L31 ## 3. Stable matrix P0/P1/P2; L88 ## 4. Existing evidence and reuse; L101 ## 5. Proposed minimal practice; L105 ### R01 — API table: local ownership, reentrancy, interrupt and isolated invalid operations; L111 ### R02 — held lock attempts and partial acquisition; L115 ### R03 — cancel attempted acquisition while owner retains lock; L119 ### R04 — independent predicates/conditions and normal hold-count restoration; L123 ### R05 — Condition cancellation and remaining-budget helper; L127 ### Inline cases I01–14; L144 ### Harness and gate acceptance; L152 ## 6. Gate, limitations and handoff.
- Разделы статьи: L1 # CON-LOCK — Lock, ReentrantLock, Condition; L9 ## 1. Владение и эффекты памяти; L11 ### I01. Интерфейс Lock и конкретная реализация; L41 ### I02. Happens-before через один explicit lock; L55 ### I03. Сначала успешный захват, затем try/finally; L102 ## 2. I04. Способы приобретения ReentrantLock; L126 ### Один бюджет вместо полного timeout на каждую попытку; L132 ## 3. Fairness и диагностика; L134 ### I05. Fair lock — не FIFO выполнения; L140 ### I06. Что показывают методы наблюдения; L156 ## 4. Condition: ожидание с освобождением блокировки; L158 ### I07. Условие, его предикат и принадлежность lock; L173 ### I08. Прерывание ожидания и восстановление глубины; L183 ### I09. Пять вариантов ожидания; L197 ## 5. Guarded protocol: один guard, разные predicates; L199 ### I10. Выбор signal и signalAll; L205 ### I11. Одно место, две очереди ожидания; L257 ### I09 (продолжение). Condition-first и один бюджет времени; L313 ## 6. Несколько ресурсов и выбор механизма; L315 ### I12. Частичное приобретение и исключения; L370 ### I13. Что выбрать; L382 ## 7. I14. Что показывает контролируемая практика; L413 ### Границы безопасного стенда и источников; L419 ## Самопроверка; L429 ## Источники и пределы.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| LK-01 | P0 | 37 | UNMAPPED structurally |
| LK-02 | P0 | 38 | UNMAPPED structurally |
| LK-03 | P0 | 39 | UNMAPPED structurally |
| LK-04 | P0 | 40 | UNMAPPED structurally |
| LK-05 | P0 | 41 | UNMAPPED structurally |
| LK-06 | P0 | 42 | UNMAPPED structurally |
| LK-07 | P0 | 43 | UNMAPPED structurally |
| LK-08 | P0 | 44 | UNMAPPED structurally |
| LK-09 | P0 | 45 | UNMAPPED structurally |
| LK-10 | P0 | 46 | UNMAPPED structurally |
| LK-11 | P0 | 47 | UNMAPPED structurally |
| LK-12 | P0 | 48 | UNMAPPED structurally |
| LK-13 | P0 | 49 | UNMAPPED structurally |
| LK-14 | P0 | 50 | UNMAPPED structurally |
| LK-15 | P0 | 51 | UNMAPPED structurally |
| LK-16 | P0 | 52 | UNMAPPED structurally |
| LK-17 | P0 | 53 | UNMAPPED structurally |
| LK-18 | P0 | 54 | UNMAPPED structurally |
| LK-19 | P0 | 55 | UNMAPPED structurally |
| LK-20 | P0 | 56 | UNMAPPED structurally |
| LK-21 | P0 | 57 | UNMAPPED structurally |
| LK-22 | P0 | 58 | UNMAPPED structurally |
| LK-23 | P0 | 59 | UNMAPPED structurally |
| LK-24 | P0 | 60 | UNMAPPED structurally |
| LK-25 | P0 | 61 | UNMAPPED structurally |
| LK-26 | P0 | 62 | UNMAPPED structurally |
| LK-27 | P0 | 63 | UNMAPPED structurally |
| LK-28 | P0 | 64 | UNMAPPED structurally |
| LK-29 | P0 | 65 | UNMAPPED structurally |
| LK-30 | P0 | 66 | UNMAPPED structurally |
| LK-31 | P0 | 67 | UNMAPPED structurally |
| LK-32 | P0 | 68 | UNMAPPED structurally |
| LK-33 | P0 | 69 | UNMAPPED structurally |
| LK-34 | P0 | 70 | UNMAPPED structurally |
| LK-35 | P0 | 71 | UNMAPPED structurally |
| LK-36 | P0 | 72 | UNMAPPED structurally |
| LK-37 | P0 | 73 | UNMAPPED structurally |
| LK-38 | P0 | 74 | UNMAPPED structurally |
| LK-39 | P0 | 75 | UNMAPPED structurally |
| LK-40 | P1 | 76 | UNMAPPED structurally |
| LK-41 | P1 | 77 | UNMAPPED structurally |
| LK-42 | P1 | 78 | UNMAPPED structurally |
| LK-43 | P1 | 79 | UNMAPPED structurally |
| LK-44 | P1 | 80 | UNMAPPED structurally |
| LK-45 | P1 | 81 | UNMAPPED structurally |
| LK-46 | P2 | 82 | UNMAPPED structurally |
| LK-47 | P2 | 83 | UNMAPPED structurally |
| LK-48 | P2 | 84 | UNMAPPED structurally |

## A07 CON-ATOM

- План `docs/plans/CON-ATOM.md`, blob `80fa9d2f75c6eb61f776f272e30fb028f2c8354c`, L1–171; требования 50 (41/6/3, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/atomics.md`, blob `e978c6d4929dca0769a150b635639ca379251c68`, L1–344; matrix rows 0; совпадение нормализованных ID/priority sequence: нет — сверить на этапе, не считать дефектом автоматически; fences 3: 83–107 (java); 159–177 (java); 183–203 (java).
- Разделы плана: L1 # CON-ATOM — G1: CAS, атомарные классы, ABA, progress и агрегация; L5 ## 1. Обещание и границы; L9 ## 2. Источники и действительные loci; L34 ## 3. Stable matrix P0/P1/P2; L93 ## 4. Exact BASE evidence and reuse; L106 ## 5. Proposed practice: R01–03 / N0 / exercise0; L110 ### R01 — scalar/reference API and controlled stale candidate recomputation; L116 ### R02 — ABA, stamp and mark; L120 ### R03 — exact quiescent aggregation; L124 ### I01–15 analytical/inline acceptance; L142 #### Required memory-effects table (I09, normative mode not implementation); L163 ### Harness and acceptance; L169 ## 6. Gate, limitations and handoff.
- Разделы статьи: L1 # CON-ATOM — атомарные классы, CAS, ABA и агрегация; L9 ## 1. I01. Какое значение атомарно?; L24 ### Старое и новое значение; L49 ### I15 (часть 1). Элементы и поля; L53 ## 2. CAS: условный атомарный переход; L55 ### I02. Boolean или witness; L69 ### I03. Перерасчёт после конфликта и точка линеаризации; L111 ### I04. Функции обновления; L126 ## 3. Составное состояние и однократное право на работу; L128 ### I05. Инвариант одной версии; L134 ### I06. Право выполнить работу (claim) не означает её завершения; L138 ## 4. Эффекты памяти: точный режим важен; L140 ### I08. Access modes Java SE21; L155 ### I07. Как публикуется обычное значение; L207 ### I09. Чтение и запись RMW, включая неуспех; L232 ## 5. ABA: совпадение текущего значения не гарантирует неизменность истории; L234 ### I10. Почему CAS может быть корректным, а протокол — нет; L247 ### I11. Stamp, mark и новая идентичность; L263 ## 6. Прогресс: отличать корректность от завершения; L265 ### I12. Модель и определения; L283 ### I13. Выбирать по инварианту и стоимости конфликтов; L297 ## 7. I14. LongAdder и LongAccumulator — статистика, не резервирование; L317 ## 8. I15 (границы) и практика; L331 ## Самопроверка; L342 ## Источники и пределы.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| AT-01 | P0 | 40 | UNMAPPED structurally |
| AT-02 | P0 | 41 | UNMAPPED structurally |
| AT-03 | P0 | 42 | UNMAPPED structurally |
| AT-04 | P0 | 43 | UNMAPPED structurally |
| AT-05 | P0 | 44 | UNMAPPED structurally |
| AT-06 | P0 | 45 | UNMAPPED structurally |
| AT-07 | P0 | 46 | UNMAPPED structurally |
| AT-08 | P0 | 47 | UNMAPPED structurally |
| AT-09 | P0 | 48 | UNMAPPED structurally |
| AT-10 | P0 | 49 | UNMAPPED structurally |
| AT-11 | P0 | 50 | UNMAPPED structurally |
| AT-12 | P0 | 51 | UNMAPPED structurally |
| AT-13 | P0 | 52 | UNMAPPED structurally |
| AT-14 | P0 | 53 | UNMAPPED structurally |
| AT-15 | P0 | 54 | UNMAPPED structurally |
| AT-16 | P0 | 55 | UNMAPPED structurally |
| AT-17 | P0 | 56 | UNMAPPED structurally |
| AT-18 | P0 | 57 | UNMAPPED structurally |
| AT-19 | P0 | 58 | UNMAPPED structurally |
| AT-20 | P0 | 59 | UNMAPPED structurally |
| AT-21 | P0 | 60 | UNMAPPED structurally |
| AT-22 | P0 | 61 | UNMAPPED structurally |
| AT-23 | P0 | 62 | UNMAPPED structurally |
| AT-24 | P0 | 63 | UNMAPPED structurally |
| AT-25 | P0 | 64 | UNMAPPED structurally |
| AT-26 | P0 | 65 | UNMAPPED structurally |
| AT-27 | P0 | 66 | UNMAPPED structurally |
| AT-28 | P0 | 67 | UNMAPPED structurally |
| AT-29 | P0 | 68 | UNMAPPED structurally |
| AT-30 | P0 | 69 | UNMAPPED structurally |
| AT-31 | P0 | 70 | UNMAPPED structurally |
| AT-32 | P0 | 71 | UNMAPPED structurally |
| AT-33 | P0 | 72 | UNMAPPED structurally |
| AT-34 | P0 | 73 | UNMAPPED structurally |
| AT-35 | P0 | 74 | UNMAPPED structurally |
| AT-36 | P0 | 75 | UNMAPPED structurally |
| AT-37 | P0 | 76 | UNMAPPED structurally |
| AT-38 | P0 | 77 | UNMAPPED structurally |
| AT-39 | P0 | 78 | UNMAPPED structurally |
| AT-40 | P0 | 79 | UNMAPPED structurally |
| AT-41 | P0 | 80 | UNMAPPED structurally |
| AT-42 | P1 | 81 | UNMAPPED structurally |
| AT-43 | P1 | 82 | UNMAPPED structurally |
| AT-44 | P1 | 83 | UNMAPPED structurally |
| AT-45 | P1 | 84 | UNMAPPED structurally |
| AT-46 | P1 | 85 | UNMAPPED structurally |
| AT-47 | P1 | 86 | UNMAPPED structurally |
| AT-48 | P2 | 87 | UNMAPPED structurally |
| AT-49 | P2 | 88 | UNMAPPED structurally |
| AT-50 | P2 | 89 | UNMAPPED structurally |

## A08 CON-RWLOCK

- План `docs/plans/CON-RWLOCK.md`, blob `0467ca78b3e9afed0be28496593c2d907c21c26f`, L1–157; требования 48 (40/5/3, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/read-write-locks.md`, blob `44e644fa5f81c75dbc8955c74524315d8fbbb314`, L1–593; matrix rows 48; совпадение нормализованных ID/priority sequence: да; fences 5: 32–84 (java); 134–169 (java); 186–226 (java); 344–382 (java); 392–396 (text).
- Разделы плана: L1 # CON-RWLOCK — G1: ReadWriteLock, RRWL, StampedLock и optimistic reads; L5 ## 1. Обещание и границы; L9 ## 2. Источники и фактические loci; L32 ## 3. Stable matrix P0/P1/P2; L89 ## 4. Exact BASE evidence and reuse; L102 ## 5. Proposed practice: R01–03 / N0 / exercise0; L106 ### R01 — RRWL mode relationships, release and downgrade; L110 ### R02 — optimistic snapshot: valid path, invalidation and fallback; L114 ### R03 — exact conversions and stamp lifecycle; L118 ### Inline cases I01–15; L136 #### Required conversion table (I11, A-S exact valid matching-state clauses); L149 ### Harness and acceptance; L155 ## 6. Gate, limitations and handoff.
- Разделы статьи: L1 # CON-RWLOCK — ReadWriteLock, ReentrantReadWriteLock и StampedLock; L11 ## 1. ReadWriteLock: пара блокировок и один инвариант; L13 ### 1.1. I01. Совместимость режимов и границы интерфейса (RW-01); L26 ### 1.2. I01. Один guard защищает весь инвариант (RW-02); L88 ### 1.3. I02. Публикация через write → read (RW-03); L94 ### 1.4. I03. Защита действует, пока удерживается lock (RW-04); L106 ## 2. ReentrantReadWriteLock: владение, повторный захват и политика; L108 ### 2.1. I04. Два независимых счётчика удержания (RW-05); L122 ### 2.2. I04. Почему нельзя повысить read lock до write lock (RW-06); L128 ### 2.3. I04. Освободить R, получить W и перепроверить условие (RW-07); L173 ### 2.4. I04. Безопасное понижение W → R (RW-08, RW-09, RW-10); L234 ### 2.5. I05. Fair и non-fair: порядок входа (RW-11, RW-12, RW-13); L250 ### 2.6. I06. Захват, прерывание и диагностика (RW-14, RW-15, RW-41, RW-42); L277 ### 2.7. I06. Condition существует только у write lock (RW-16, RW-17); L289 ## 3. StampedLock: режимы и capability stamp; L291 ### 3.1. I07. Три режима и отличие от владения потоком (RW-18, RW-19, RW-20, RW-21); L309 ### 3.2. I07. Жизненный цикл stamp и освобождение (RW-29, RW-36, RW-37, RW-43, RW-44); L325 ### 3.3. I13. Lock views (RW-38); L329 ## 4. Optimistic read: сначала копия, затем validate; L331 ### 4.1. I08. Правильный порядок (RW-22, RW-23, RW-24); L386 ### 4.2. I09. Почему нельзя сначала validate, а потом читать (RW-24–RW-26); L404 ### 4.3. I10. Условные эффекты памяти StampedLock (RW-27, RW-28); L417 ## 5. Конверсии StampedLock и повторная проверка; L419 ### 5.1. I11. Точная матрица 3 × 3 (RW-30, RW-31, RW-32, RW-33); L434 ### 5.2. I12. Если R → W не получилось: отпустить, получить, перепроверить (RW-34, RW-35, RW-45); L451 ### 5.3. I13. Unlock, классификаторы и диагностика (RW-29, RW-36, RW-37, RW-43, RW-44); L457 ## 6. Выбор механизма и границы доказательства; L459 ### 6.1. I14. Выбирать по инварианту и характеру чтения (RW-39, RW-46, RW-48); L472 ### 6.2. I15. Разделять API-контракт, аналитическое расписание и наблюдение (RW-40, RW-47); L484 ## 7. Карта покрытия RW-01–48; L541 ## 8. Карта I01–I15 и существующие зависимости; L561 ### E01–E06. Что уже существует и что добавляет эта тема; L570 ## Источники и пределы; L572 ### Нормативные источники Java SE 21; L582 ### Объяснительные и интервью-источники.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| RW-01 | P0 | 38 | RW-01 L490 P0 |
| RW-02 | P0 | 39 | RW-02 L491 P0 |
| RW-03 | P0 | 40 | RW-03 L492 P0 |
| RW-04 | P0 | 41 | RW-04 L493 P0 |
| RW-05 | P0 | 42 | RW-05 L494 P0 |
| RW-06 | P0 | 43 | RW-06 L495 P0 |
| RW-07 | P0 | 44 | RW-07 L496 P0 |
| RW-08 | P0 | 45 | RW-08 L497 P0 |
| RW-09 | P0 | 46 | RW-09 L498 P0 |
| RW-10 | P0 | 47 | RW-10 L499 P0 |
| RW-11 | P0 | 48 | RW-11 L500 P0 |
| RW-12 | P0 | 49 | RW-12 L501 P0 |
| RW-13 | P0 | 50 | RW-13 L502 P0 |
| RW-14 | P0 | 51 | RW-14 L503 P0 |
| RW-15 | P0 | 52 | RW-15 L504 P0 |
| RW-16 | P0 | 53 | RW-16 L505 P0 |
| RW-17 | P0 | 54 | RW-17 L506 P0 |
| RW-18 | P0 | 55 | RW-18 L507 P0 |
| RW-19 | P0 | 56 | RW-19 L508 P0 |
| RW-20 | P0 | 57 | RW-20 L509 P0 |
| RW-21 | P0 | 58 | RW-21 L510 P0 |
| RW-22 | P0 | 59 | RW-22 L511 P0 |
| RW-23 | P0 | 60 | RW-23 L512 P0 |
| RW-24 | P0 | 61 | RW-24 L513 P0 |
| RW-25 | P0 | 62 | RW-25 L514 P0 |
| RW-26 | P0 | 63 | RW-26 L515 P0 |
| RW-27 | P0 | 64 | RW-27 L516 P0 |
| RW-28 | P0 | 65 | RW-28 L517 P0 |
| RW-29 | P0 | 66 | RW-29 L518 P0 |
| RW-30 | P0 | 67 | RW-30 L519 P0 |
| RW-31 | P0 | 68 | RW-31 L520 P0 |
| RW-32 | P0 | 69 | RW-32 L521 P0 |
| RW-33 | P0 | 70 | RW-33 L522 P0 |
| RW-34 | P0 | 71 | RW-34 L523 P0 |
| RW-35 | P0 | 72 | RW-35 L524 P0 |
| RW-36 | P0 | 73 | RW-36 L525 P0 |
| RW-37 | P0 | 74 | RW-37 L526 P0 |
| RW-38 | P0 | 75 | RW-38 L527 P0 |
| RW-39 | P0 | 76 | RW-39 L528 P0 |
| RW-40 | P0 | 77 | RW-40 L529 P0 |
| RW-41 | P1 | 78 | RW-41 L530 P1 |
| RW-42 | P1 | 79 | RW-42 L531 P1 |
| RW-43 | P1 | 80 | RW-43 L532 P1 |
| RW-44 | P1 | 81 | RW-44 L533 P1 |
| RW-45 | P1 | 82 | RW-45 L534 P1 |
| RW-46 | P2 | 83 | RW-46 L535 P2 |
| RW-47 | P2 | 84 | RW-47 L536 P2 |
| RW-48 | P2 | 85 | RW-48 L537 P2 |

## A09 CON-SEM

- План `docs/plans/CON-SEM.md`, blob `731a105464b5e42f5eec491ceffa5bed16530edc`, L1–174; требования 42 (34/5/3, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/semaphore.md`, blob `8f09572316cae5c387eee76625479c6c992b36ff`, L1–388; matrix rows 42; совпадение нормализованных ID/priority sequence: да; fences 7: 33–59 (mermaid); 65–80 (java); 149–169 (java); 183–206 (java); 228–233 (text); 269–275 (text); 281–288 (java).
- Разделы плана: L1 # CON-SEM — G1: адресная ревизия существующего пилота Semaphore; L5 ## 1. Обещание, границы и метод аудита; L13 ## 2. Источники и действительные loci; L33 ## 3. Exact current material inventory and dispositions; L46 ## 4. Stable matrix P0/P1/P2 and current audit; L97 ## 5. Historical CI and source-set verification; L111 ## 6. Findings on current exercise: what is proved and what is not; L123 ## 7. Minimal G2 recommendation (requires 00 approval); L130 ### I01–12 (short, bounded, in article rather than new files); L156 ### Existing exercise test strengthening (03, G2 proposal only); L166 ### Harness and cleanup acceptance; L172 ## 8. Gate and handoff.
- Разделы статьи: L1 # Semaphore: как ограничить число одновременно работающих потоков; L7 ## Задача: нельзя обращаться к ресурсу без ограничений; L17 ## Как работает семафор; L29 ### Четыре потока и три разрешения; L63 ## Как это записать на Java; L88 ## I01. Баланс разрешений: ёмкость, остаток и долг; L107 ## I02. Какую часть работы ограничиваем; L115 ## I03. Counting, binary и владение; L129 ## I04. Способы получить разрешение и отмена ожидания; L173 ## I05. Запрос нескольких permits и частичные захваты; L212 ## I06. Fairness и крупные запросы; L222 ## I07. Что гарантируется по памяти; L239 ## I08. Диагностика и изменение счётчика; L255 ## I09. Практика: существующее EX-CON-SEM-01; L263 ## I10. Что именно должна проверять практика; L294 ## I11. Почему cleanup теста тоже важен; L302 ## I12. Выбор механизма и границы свидетельств; L317 ## Первоисточники и границы; L331 ## Самопроверка; L341 ## Карта требований SEM-01–42.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| SEM-01 | P0 | 52 | SEM-01 L347 P0 |
| SEM-02 | P0 | 53 | SEM-02 L348 P0 |
| SEM-03 | P0 | 54 | SEM-03 L349 P0 |
| SEM-04 | P0 | 55 | SEM-04 L350 P0 |
| SEM-05 | P0 | 56 | SEM-05 L351 P0 |
| SEM-06 | P0 | 57 | SEM-06 L352 P0 |
| SEM-07 | P0 | 58 | SEM-07 L353 P0 |
| SEM-08 | P0 | 59 | SEM-08 L354 P0 |
| SEM-09 | P0 | 60 | SEM-09 L355 P0 |
| SEM-10 | P0 | 61 | SEM-10 L356 P0 |
| SEM-11 | P0 | 62 | SEM-11 L357 P0 |
| SEM-12 | P0 | 63 | SEM-12 L358 P0 |
| SEM-13 | P0 | 64 | SEM-13 L359 P0 |
| SEM-14 | P0 | 65 | SEM-14 L360 P0 |
| SEM-15 | P0 | 66 | SEM-15 L361 P0 |
| SEM-16 | P0 | 67 | SEM-16 L362 P0 |
| SEM-17 | P0 | 68 | SEM-17 L363 P0 |
| SEM-18 | P0 | 69 | SEM-18 L364 P0 |
| SEM-19 | P0 | 70 | SEM-19 L365 P0 |
| SEM-20 | P0 | 71 | SEM-20 L366 P0 |
| SEM-21 | P0 | 72 | SEM-21 L367 P0 |
| SEM-22 | P0 | 73 | SEM-22 L368 P0 |
| SEM-23 | P0 | 74 | SEM-23 L369 P0 |
| SEM-24 | P0 | 75 | SEM-24 L370 P0 |
| SEM-25 | P0 | 76 | SEM-25 L371 P0 |
| SEM-26 | P0 | 77 | SEM-26 L372 P0 |
| SEM-27 | P0 | 78 | SEM-27 L373 P0 |
| SEM-28 | P0 | 79 | SEM-28 L374 P0 |
| SEM-29 | P0 | 80 | SEM-29 L375 P0 |
| SEM-30 | P0 | 81 | SEM-30 L376 P0 |
| SEM-31 | P0 | 82 | SEM-31 L377 P0 |
| SEM-32 | P0 | 83 | SEM-32 L378 P0 |
| SEM-33 | P0 | 84 | SEM-33 L379 P0 |
| SEM-34 | P0 | 85 | SEM-34 L380 P0 |
| SEM-35 | P1 | 86 | SEM-35 L381 P1 |
| SEM-36 | P1 | 87 | SEM-36 L382 P1 |
| SEM-37 | P1 | 88 | SEM-37 L383 P1 |
| SEM-38 | P1 | 89 | SEM-38 L384 P1 |
| SEM-39 | P1 | 90 | SEM-39 L385 P1 |
| SEM-40 | P2 | 91 | SEM-40 L386 P2 |
| SEM-41 | P2 | 92 | SEM-41 L387 P2 |
| SEM-42 | P2 | 93 | SEM-42 L388 P2 |

## A10 CON-LATCH

- План `docs/plans/CON-LATCH.md`, blob `936d9e15fa46249f0f703730b442604ea6a4e344`, L1–133; требования 38 (30/5/3, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/countdown-latch.md`, blob `8af6626a4de818948aa43deaf2e934e97d08d6ce`, L1–347; matrix rows 38; совпадение нормализованных ID/priority sequence: да; fences 6: 13–29 (mermaid); 73–96 (java); 106–112 (text); 134–145 (text); 164–208 (java); 230–234 (text).
- Разделы плана: L1 # CON-LATCH — G1: CountDownLatch и одноразовая координация (Java 21); L5 ## 1. Обещание и границы; L9 ## 2. Источники и проверенные места; L30 ## 3. Stable matrix P0/P1/P2; L77 ## 4. Actual BASE inventory, reuse and incremental value; L92 ## 5. Proposed practice — R01–03 / N0 / exercise0; L96 ### R01 — quiescent API matrix, single thread; L100 ### R02 — actual one-shot coordination and results before join; L106 ### R03 — cancelled observer and completed-but-failed attempt; L110 ### I01–12 inline / analytical acceptance; L125 ### Harness and acceptance; L131 ## 6. Gate, limitations and handoff.
- Разделы статьи: L1 # CON-LATCH — CountDownLatch и одноразовая координация; L9 ## 1. I01. Один общий latch, события и наблюдатели; L44 ## 2. I02. Методы, прерывание и таймаут; L98 ## 3. Память: что именно публикуется; L100 ### I03. Все сигналы, уменьшающие счётчик, а не только последний; L118 ### I04. Сигнал после работы, не наоборот; L128 ### I05. Защёлка не сериализует производителей; L149 ## 4. Паттерны и точный смысл события; L151 ### I06. Ready, start, done и исход попытки; L214 ### I07. Потерянные, лишние и чужие сигналы; L226 ### I08. Не начавшаяся задача и зависимость от производителя; L240 ## 5. I09. Как выбрать механизм; L253 ## 6. Свидетельства и границы; L255 ### I10. Ограниченная проверка и очистка; L265 ### I11. Практика и точные ограничения наблюдений; L275 ### I12. Что уже есть в базе; L286 ## Источники; L294 ## Самопроверка; L304 ## Карта CL-01–38.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| CL-01 | P0 | 36 | CL-01 L310 P0 |
| CL-02 | P0 | 37 | CL-02 L311 P0 |
| CL-03 | P0 | 38 | CL-03 L312 P0 |
| CL-04 | P0 | 39 | CL-04 L313 P0 |
| CL-05 | P0 | 40 | CL-05 L314 P0 |
| CL-06 | P0 | 41 | CL-06 L315 P0 |
| CL-07 | P0 | 42 | CL-07 L316 P0 |
| CL-08 | P0 | 43 | CL-08 L317 P0 |
| CL-09 | P0 | 44 | CL-09 L318 P0 |
| CL-10 | P0 | 45 | CL-10 L319 P0 |
| CL-11 | P0 | 46 | CL-11 L320 P0 |
| CL-12 | P0 | 47 | CL-12 L321 P0 |
| CL-13 | P0 | 48 | CL-13 L322 P0 |
| CL-14 | P0 | 49 | CL-14 L323 P0 |
| CL-15 | P0 | 50 | CL-15 L324 P0 |
| CL-16 | P0 | 51 | CL-16 L325 P0 |
| CL-17 | P0 | 52 | CL-17 L326 P0 |
| CL-18 | P0 | 53 | CL-18 L327 P0 |
| CL-19 | P0 | 54 | CL-19 L328 P0 |
| CL-20 | P0 | 55 | CL-20 L329 P0 |
| CL-21 | P0 | 56 | CL-21 L330 P0 |
| CL-22 | P0 | 57 | CL-22 L331 P0 |
| CL-23 | P0 | 58 | CL-23 L332 P0 |
| CL-24 | P0 | 59 | CL-24 L333 P0 |
| CL-25 | P0 | 60 | CL-25 L334 P0 |
| CL-26 | P0 | 61 | CL-26 L335 P0 |
| CL-27 | P0 | 62 | CL-27 L336 P0 |
| CL-28 | P0 | 63 | CL-28 L337 P0 |
| CL-29 | P0 | 64 | CL-29 L338 P0 |
| CL-30 | P0 | 65 | CL-30 L339 P0 |
| CL-31 | P1 | 66 | CL-31 L340 P1 |
| CL-32 | P1 | 67 | CL-32 L341 P1 |
| CL-33 | P1 | 68 | CL-33 L342 P1 |
| CL-34 | P1 | 69 | CL-34 L343 P1 |
| CL-35 | P1 | 70 | CL-35 L344 P1 |
| CL-36 | P2 | 71 | CL-36 L345 P2 |
| CL-37 | P2 | 72 | CL-37 L346 P2 |
| CL-38 | P2 | 73 | CL-38 L347 P2 |

