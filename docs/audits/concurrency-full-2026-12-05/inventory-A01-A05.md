# A00 — инвентарь теории A01–A05

Frozen source `a6b18b1bd0f7b953dfee02f235b40c3da394262f`. Строки: физические строки без конечного пустого элемента после LF; исходные ID сохранены. Файлы получены целиком машинно, структурный разбор НЕ является содержательным чтением/вердиктом. Fences: строка открытия–закрытия и info string; смысл, inline snippets и выполнение проверять на этапах. Все статусы содержательной проверки NOT STARTED.

## A01 CON-THREAD

- План `docs/plans/CON-THREAD.md`, blob `3e69e3303529b9d77640aa071f92471b9d1c178e`, L1–135; требования 38 (26/8/4, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/threads.md`, blob `0d3dad1d925ea902e354173a61dd36e9b258e626`, L1–488; matrix rows 0; совпадение нормализованных ID/priority sequence: нет — сверить на этапе, не считать дефектом автоматически; fences 13: 33–77 (java); 85–92 (java); 102–127 (java); 150–170 (mermaid); 191–216 (java); 272–296 (java); 326–338 (java); 350–371 (java); 377–384 (java); 394–408 (java); 434–440 (text); 446–452 (text); 458–464 (text).
- Разделы плана: L1 # CON-THREAD — исследовательский план G1: потоки, жизненный цикл, interruption и отмена; L5 ## 1. Обещание читателю и границы; L11 ## 2. Источники и трассировка; L34 ## 3. Матрица вопросов; L81 ## 4. Примеры и проверяемая практика (проект, NOT RUN); L115 ## 5. Межтемные связи и фактический инвентарь BASE; L133 ## 6. Gate G1 и ограничения.
- Разделы статьи: L1 # Потоки Java: запуск, ожидание завершения и кооперативная отмена; L5 ## 1. Задача и поток — разные вещи; L25 ## 2. Создание и запуск: start и run; L96 ### Идентичность и virtual threads в Java 21; L131 ## 3. Жизненный цикл и состояние; L176 ### Daemon и время жизни JVM; L187 ### Если worker завершился с исключением; L220 ## 4. Ожидание: sleep, yield, join и wait; L235 ### Варианты join: тайм-аут не равен завершению; L250 ### Почему join способен зависнуть; L257 ## 5. Interrupt: запрос, флаг и реакция; L302 ### Не все блокирующие операции ведут себя одинаково; L320 ## 6. Кооперативная отмена: закончить работу, а не просто подать сигнал; L344 ### Как обработать InterruptedException; L390 ### Освобождение ресурсов и исход операции; L417 ### Почему нельзя просто остановить поток снаружи; L426 ## 7. Какие гарантии видимости дают start, join и interrupt; L470 ## 8. Самопроверка и переход к практике; L482 ## Источники и границы.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| TH-01 | P0 | 40 | UNMAPPED structurally |
| TH-02 | P0 | 41 | UNMAPPED structurally |
| TH-03 | P0 | 42 | UNMAPPED structurally |
| TH-04 | P0 | 43 | UNMAPPED structurally |
| TH-05 | P0 | 44 | UNMAPPED structurally |
| TH-06 | P0 | 45 | UNMAPPED structurally |
| TH-07 | P0 | 46 | UNMAPPED structurally |
| TH-08 | P0 | 47 | UNMAPPED structurally |
| TH-09 | P0 | 48 | UNMAPPED structurally |
| TH-10 | P0 | 49 | UNMAPPED structurally |
| TH-11 | P0 | 50 | UNMAPPED structurally |
| TH-12 | P0 | 51 | UNMAPPED structurally |
| TH-13 | P0 | 52 | UNMAPPED structurally |
| TH-14 | P0 | 53 | UNMAPPED structurally |
| TH-15 | P0 | 54 | UNMAPPED structurally |
| TH-16 | P0 | 55 | UNMAPPED structurally |
| TH-17 | P0 | 56 | UNMAPPED structurally |
| TH-18 | P0 | 57 | UNMAPPED structurally |
| TH-19 | P0 | 58 | UNMAPPED structurally |
| TH-20 | P0 | 59 | UNMAPPED structurally |
| TH-21 | P0 | 60 | UNMAPPED structurally |
| TH-22 | P0 | 61 | UNMAPPED structurally |
| TH-23 | P0 | 62 | UNMAPPED structurally |
| TH-24 | P0 | 63 | UNMAPPED structurally |
| TH-25 | P0 | 64 | UNMAPPED structurally |
| TH-26 | P0 | 65 | UNMAPPED structurally |
| TH-27 | P1 | 66 | UNMAPPED structurally |
| TH-28 | P1 | 67 | UNMAPPED structurally |
| TH-29 | P1 | 68 | UNMAPPED structurally |
| TH-30 | P1 | 69 | UNMAPPED structurally |
| TH-31 | P1 | 70 | UNMAPPED structurally |
| TH-32 | P1 | 71 | UNMAPPED structurally |
| TH-33 | P1 | 72 | UNMAPPED structurally |
| TH-34 | P1 | 73 | UNMAPPED structurally |
| TH-35 | P2 | 74 | UNMAPPED structurally |
| TH-36 | P2 | 75 | UNMAPPED structurally |
| TH-37 | P2 | 76 | UNMAPPED structurally |
| TH-38 | P2 | 77 | UNMAPPED structurally |

## A02 CON-RACE

- План `docs/plans/CON-RACE.md`, blob `3106e50c7bd0663b83aeab77834670aca602d6ad`, L1–138; требования 34 (24/7/3, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/race-conditions.md`, blob `472d92d80bda036c6a1d7bd243bde53ffcaa25c0`, L1–428; matrix rows 0; совпадение нормализованных ID/priority sequence: нет — сверить на этапе, не считать дефектом автоматически; fences 10: 17–30 (java); 55–63 (text); 120–136 (java); 151–167 (java); 175–187 (java); 207–224 (java); 228–233 (text); 269–303 (java); 311–325 (java); 341–360 (java).
- Разделы плана: L1 # CON-RACE — G1: разделяемое состояние, гонки, атомарность, видимость и порядок; L5 ## 1. Обещание и границы; L11 ## 2. Источники и проверенные места; L31 ## 3. Матрица P0/P1/P2; L74 ## 4. Инвентарь существующей практики — reuse; L86 ## 5. Практика, план NOT RUN; L88 ### R01–R04; L101 ### Inline/аналитические примеры; L113 ### Safety и приемка; L121 ## 6. Реальные связи на BASE; L136 ## 7. Gate и ограничения.
- Разделы статьи: L1 # Гонки данных и логические гонки: как защищать разделяемое состояние; L9 ## 1. Какие данные действительно разделяются; L38 ## 2. Data race и race condition — не синонимы; L69 ### Что даёт последовательная согласованность (SC); L77 ## 3. Атомарность, видимость и порядок; L102 ### Неделимость отдельного чтения или записи; L114 ## 4. Составная операция: защита методов ещё не защита инварианта; L171 ### Когда теряется обновление без data race; L191 ### Два значения — один инвариант; L197 ## 5. Почему другое значение может остаться невидимым; L237 ### Порядок исполнения и наблюдаемые значения; L248 ### Безопасная публикация ссылки; L259 ## 6. Как выбирать механизм; L261 ### Один monitor или явная блокировка; L307 ### Volatile и атомарные классы; L331 ### Убрать разделяемую мутацию или объединить данные в снимок; L364 ### Потокобезопасная коллекция не защищает вызывающий код; L372 ### Выбор по требуемой гарантии; L387 ## 7. Как проверять и доказывать; L408 ### Чего не решает одна блокировка; L414 ## Самопроверка; L424 ## Источники и пределы.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| RC-01 | P0 | 37 | UNMAPPED structurally |
| RC-02 | P0 | 38 | UNMAPPED structurally |
| RC-03 | P0 | 39 | UNMAPPED structurally |
| RC-04 | P0 | 40 | UNMAPPED structurally |
| RC-05 | P0 | 41 | UNMAPPED structurally |
| RC-06 | P0 | 42 | UNMAPPED structurally |
| RC-07 | P0 | 43 | UNMAPPED structurally |
| RC-08 | P0 | 44 | UNMAPPED structurally |
| RC-09 | P0 | 45 | UNMAPPED structurally |
| RC-10 | P0 | 46 | UNMAPPED structurally |
| RC-11 | P0 | 47 | UNMAPPED structurally |
| RC-12 | P0 | 48 | UNMAPPED structurally |
| RC-13 | P0 | 49 | UNMAPPED structurally |
| RC-14 | P0 | 50 | UNMAPPED structurally |
| RC-15 | P0 | 51 | UNMAPPED structurally |
| RC-16 | P0 | 52 | UNMAPPED structurally |
| RC-17 | P0 | 53 | UNMAPPED structurally |
| RC-18 | P0 | 54 | UNMAPPED structurally |
| RC-19 | P0 | 55 | UNMAPPED structurally |
| RC-20 | P0 | 56 | UNMAPPED structurally |
| RC-21 | P0 | 57 | UNMAPPED structurally |
| RC-22 | P0 | 58 | UNMAPPED structurally |
| RC-23 | P0 | 59 | UNMAPPED structurally |
| RC-24 | P0 | 60 | UNMAPPED structurally |
| RC-25 | P1 | 61 | UNMAPPED structurally |
| RC-26 | P1 | 62 | UNMAPPED structurally |
| RC-27 | P1 | 63 | UNMAPPED structurally |
| RC-28 | P1 | 64 | UNMAPPED structurally |
| RC-29 | P1 | 65 | UNMAPPED structurally |
| RC-30 | P1 | 66 | UNMAPPED structurally |
| RC-31 | P1 | 67 | UNMAPPED structurally |
| RC-32 | P2 | 68 | UNMAPPED structurally |
| RC-33 | P2 | 69 | UNMAPPED structurally |
| RC-34 | P2 | 70 | UNMAPPED structurally |

## A03 CON-JMM

- План `docs/plans/CON-JMM.md`, blob `f51b304e524d20b73e8902d1ddcfd48a497b8fd0`, L1–121; требования 40 (32/5/3, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/java-memory-model.md`, blob `207a654ca54815da60939c6146a1bf80fd04211e`, L1–469; matrix rows 0; совпадение нормализованных ID/priority sequence: нет — сверить на этапе, не считать дефектом автоматически; fences 11: 43–50 (text); 58–65 (text); 79–86 (text); 145–148 (text); 265–283 (java); 287–295 (text); 305–331 (java); 359–364 (text); 372–377 (text); 387–401 (java); 409–419 (text).
- Разделы плана: L1 # CON-JMM — G1: Java Memory Model, happens-before и безопасная публикация; L5 ## 1. Обещание и границы; L11 ## 2. Источники и фактическое исследование; L35 ## 3. Stable matrix; L84 ## 4. Analytical litmus and graph contract; L103 ## 5. Existing practice and scope decision; L119 ## 6. Gate, limitations and handoff.
- Разделы статьи: L1 # CON-JMM — Java Memory Model: какие значения разрешено наблюдать; L9 ## 1. Модель исполнения и три разных порядка; L11 ### JG01. Сначала найдите переменную и действие; L29 ### JG02. PO, SO, SW, HB и SC; L54 ### JG03. Data race и SC-DRF; L71 ## 2. Откуда берутся рёбра HB в языке; L75 ### JG04. Один монитор, включая wait; L92 ### JG05. Volatile и цепочка нескольких публикаций; L105 ### JG06. Старт, подтверждённое завершение, interruption; L115 ### JG07. Default initialization и особое правило finalizer; L123 ## 3. JG08 — memory consistency effects библиотек; L137 ## 4. Что именно может прочитать поток; L139 ### JG09. Исполнение, write identity и allowed-to-see; L163 ### Пять условий well-formed execution (§17.4.7); L175 ### Causality: почему самоподтверждающиеся значения недостаточны; L181 ## 5. Аналитические litmus cases: читаем результат, а не угадываем CPU; L187 ### LT01 — read-before-write; L200 ### LT02 — store buffering на обычных полях; L211 ### LT03 — одноразовая публикация сообщения; L226 ### LT04 — volatile store buffering: почему нужен SO; L234 ### LT05 — causality и self-justification; L245 ## 6. Публикация объекта; L247 ### JG10. Выберите канал, а не просто final; L261 ### JG11. Class initialization и static holder; L301 ### JG13. Double-checked locking; L339 ## 7. Final fields — отдельная гарантия initialization safety; L341 ### LT06 — final и обычное поле; L355 ### JG12. Freeze и формальное условие final-field rule; L383 #### Чтение final внутри construction; L405 ### LT07 — состояние, достижимое через final reference; L423 ### LT08 — this escape; L434 ## 8. Границы и проверка понимания; L436 ### JG14. Независимые переменные и специальные случаи; L442 ### JG15. Harness тоже участвует в модели памяти; L455 ### Самопроверка; L465 ## Источники и пределы проверки.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| JM-01 | P0 | 41 | UNMAPPED structurally |
| JM-02 | P0 | 42 | UNMAPPED structurally |
| JM-03 | P0 | 43 | UNMAPPED structurally |
| JM-04 | P0 | 44 | UNMAPPED structurally |
| JM-05 | P0 | 45 | UNMAPPED structurally |
| JM-06 | P0 | 46 | UNMAPPED structurally |
| JM-07 | P0 | 47 | UNMAPPED structurally |
| JM-08 | P0 | 48 | UNMAPPED structurally |
| JM-09 | P0 | 49 | UNMAPPED structurally |
| JM-10 | P0 | 50 | UNMAPPED structurally |
| JM-11 | P0 | 51 | UNMAPPED structurally |
| JM-12 | P0 | 52 | UNMAPPED structurally |
| JM-13 | P0 | 53 | UNMAPPED structurally |
| JM-14 | P0 | 54 | UNMAPPED structurally |
| JM-15 | P0 | 55 | UNMAPPED structurally |
| JM-16 | P0 | 56 | UNMAPPED structurally |
| JM-17 | P0 | 57 | UNMAPPED structurally |
| JM-18 | P0 | 58 | UNMAPPED structurally |
| JM-19 | P0 | 59 | UNMAPPED structurally |
| JM-20 | P0 | 60 | UNMAPPED structurally |
| JM-21 | P0 | 61 | UNMAPPED structurally |
| JM-22 | P0 | 62 | UNMAPPED structurally |
| JM-23 | P0 | 63 | UNMAPPED structurally |
| JM-24 | P0 | 64 | UNMAPPED structurally |
| JM-25 | P0 | 65 | UNMAPPED structurally |
| JM-26 | P0 | 66 | UNMAPPED structurally |
| JM-27 | P0 | 67 | UNMAPPED structurally |
| JM-28 | P0 | 68 | UNMAPPED structurally |
| JM-29 | P0 | 69 | UNMAPPED structurally |
| JM-30 | P0 | 70 | UNMAPPED structurally |
| JM-31 | P0 | 71 | UNMAPPED structurally |
| JM-32 | P0 | 72 | UNMAPPED structurally |
| JM-33 | P1 | 73 | UNMAPPED structurally |
| JM-34 | P1 | 74 | UNMAPPED structurally |
| JM-35 | P1 | 75 | UNMAPPED structurally |
| JM-36 | P1 | 76 | UNMAPPED structurally |
| JM-37 | P1 | 77 | UNMAPPED structurally |
| JM-38 | P2 | 78 | UNMAPPED structurally |
| JM-39 | P2 | 79 | UNMAPPED structurally |
| JM-40 | P2 | 80 | UNMAPPED structurally |

## A04 CON-MONITOR

- План `docs/plans/CON-MONITOR.md`, blob `3fd26fc78332281932f2c6a590d8cee9b1465c8f`, L1–144; требования 43 (34/6/3, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/monitors.md`, blob `f0eb2a0ac79d58a857a3bfdad75b99195cd2b845`, L1–412; matrix rows 0; совпадение нормализованных ID/priority sequence: нет — сверить на этапе, не считать дефектом автоматически; fences 10: 15–20 (text); 26–42 (java); 58–89 (java); 99–131 (java); 143–147 (text); 205–212 (text); 224–228 (text); 255–278 (java); 311–347 (java); 357–360 (text).
- Разделы плана: L1 # CON-MONITOR — исследовательский план G1: synchronized, мониторы, reentrancy, wait/notify; L5 ## 1. Обещание и границы; L11 ## 2. Источники и фактические loci; L32 ## 3. Stable matrix P0/P1/P2; L84 ## 4. Existing practice — readback on exact BASE; L97 ## 5. Proposed practice: R01–04 + N01, no standalone exercise; L101 ### R01 — single-thread identity and error paths (MO02–07/14–16/20/35/37); L105 ### R02 — guarded wait with false notification + normal depth restoration (MO17–19/24/26–28/34); L109 ### R03 — interruption and exceptional depth restoration (MO19–23/30/34); L113 ### R04 — timed guarded wait and already-true fast path (MO15/26/31/34); L117 ### N01 and inline cases; L134 ### Harness safety and acceptance; L142 ## 6. Gate, limitations, links.
- Разделы статьи: L1 # CON-MONITOR — synchronized, мониторы и ожидание условия; L9 ## 1. Какой объект является монитором; L11 ### I01. Идентичность и владение; L46 ### Методы и блоки; L95 ### I04. Вычисление объекта, выход и reentrancy; L137 ## 2. Монитор защищает протокол, а не имя поля; L139 ### I02. Взаимное исключение и happens-before; L153 ### I03. Как выбрать guard; L163 ## 3. Ожидание на мониторе; L165 ### I05. Wait set и entry contention; L181 ### I06. Перегрузки и ошибки; L201 ### Полный release/reacquire при wait; L218 ## 4. Уведомления и прерывания; L220 ### I08. Notify — не накопительный сигнал; L232 ### I07. InterruptedException, preinterrupt и гонка с notify; L249 ## 5. Guarded suspension — правильное ожидание условия; L251 ### I09. Один монитор, один предикат, действие под защитой; L293 ### I10. Разные условия в одном wait set: когда notify опасен; L307 ### Timed guarded wait: один бюджет, проверка под guard; L351 ## 6. Liveness и границы доказательства; L353 ### I11. Reentrant не означает deadlock-free; L366 ### I12. Что реально доказывает контролируемый тест; L386 ## 7. Что говорит JVM, а что остаётся реализацией; L398 ## Самопроверка; L408 ## Источники и пределы.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| MO-01 | P0 | 38 | UNMAPPED structurally |
| MO-02 | P0 | 39 | UNMAPPED structurally |
| MO-03 | P0 | 40 | UNMAPPED structurally |
| MO-04 | P0 | 41 | UNMAPPED structurally |
| MO-05 | P0 | 42 | UNMAPPED structurally |
| MO-06 | P0 | 43 | UNMAPPED structurally |
| MO-07 | P0 | 44 | UNMAPPED structurally |
| MO-08 | P0 | 45 | UNMAPPED structurally |
| MO-09 | P0 | 46 | UNMAPPED structurally |
| MO-10 | P0 | 47 | UNMAPPED structurally |
| MO-11 | P0 | 48 | UNMAPPED structurally |
| MO-12 | P0 | 49 | UNMAPPED structurally |
| MO-13 | P0 | 50 | UNMAPPED structurally |
| MO-14 | P0 | 51 | UNMAPPED structurally |
| MO-15 | P0 | 52 | UNMAPPED structurally |
| MO-16 | P0 | 53 | UNMAPPED structurally |
| MO-17 | P0 | 54 | UNMAPPED structurally |
| MO-18 | P0 | 55 | UNMAPPED structurally |
| MO-19 | P0 | 56 | UNMAPPED structurally |
| MO-20 | P0 | 57 | UNMAPPED structurally |
| MO-21 | P0 | 58 | UNMAPPED structurally |
| MO-22 | P0 | 59 | UNMAPPED structurally |
| MO-23 | P0 | 60 | UNMAPPED structurally |
| MO-24 | P0 | 61 | UNMAPPED structurally |
| MO-25 | P0 | 62 | UNMAPPED structurally |
| MO-26 | P0 | 63 | UNMAPPED structurally |
| MO-27 | P0 | 64 | UNMAPPED structurally |
| MO-28 | P0 | 65 | UNMAPPED structurally |
| MO-29 | P0 | 66 | UNMAPPED structurally |
| MO-30 | P0 | 67 | UNMAPPED structurally |
| MO-31 | P0 | 68 | UNMAPPED structurally |
| MO-32 | P0 | 69 | UNMAPPED structurally |
| MO-33 | P0 | 70 | UNMAPPED structurally |
| MO-34 | P0 | 71 | UNMAPPED structurally |
| MO-35 | P1 | 72 | UNMAPPED structurally |
| MO-36 | P1 | 73 | UNMAPPED structurally |
| MO-37 | P1 | 74 | UNMAPPED structurally |
| MO-38 | P1 | 75 | UNMAPPED structurally |
| MO-39 | P1 | 76 | UNMAPPED structurally |
| MO-40 | P1 | 77 | UNMAPPED structurally |
| MO-41 | P2 | 78 | UNMAPPED structurally |
| MO-42 | P2 | 79 | UNMAPPED structurally |
| MO-43 | P2 | 80 | UNMAPPED structurally |

## A05 CON-VOLATILE

- План `docs/plans/CON-VOLATILE.md`, blob `4399293cd2140094830ec47c0efec64a0d9b811a`, L1–119; требования 38 (30/5/3, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/volatile.md`, blob `966e46f59ebd6f26b1585ae4d3be968f0c9034ce`, L1–332; matrix rows 0; совпадение нормализованных ID/priority sequence: нет — сверить на этапе, не считать дефектом автоматически; fences 9: 17–24 (java); 41–46 (text); 75–78 (text); 96–115 (java); 117–122 (text); 154–162 (text); 168–188 (java); 202–227 (java); 250–274 (java).
- Разделы плана: L1 # CON-VOLATILE — G1: volatile, видимость, порядок и границы атомарности; L5 ## 1. Обещание и границы; L9 ## 2. Источники и действительные loci; L30 ## 3. Stable matrix P0/P1/P2; L77 ## 4. Analytical practice and evidence rules; L98 ## 5. Existing practice inventory and minimum proposed package; L117 ## 6. Gate, limitations and handoff.
- Разделы статьи: L1 # CON-VOLATILE — volatile: видимость, порядок и границы атомарности; L11 ## 1. V01–V03. Что именно объявляется volatile; L13 ### V01. Допустимые объявления и идентичность; L35 ### V02. Ссылка не превращает весь объект в volatile; L52 ### V03. Неделимость отдельного доступа и видимость — не одно и то же; L63 ## 2. V04–V05. Как рассуждать по JMM; L82 ### V04. Два потока-писателя и одно чтение; L92 ### V05. Публикация через один volatile-флаг; L128 ## 3. Границы публикации: порядок, поколения и объекты; L130 ### V06. Две ошибки порядка; L141 ### V07. Повторный сигнал и несколько потоков-писателей; L166 ### V08. Публикация ссылки; L196 ## 4. V09–V11. Согласованный снимок и атомарный переход; L198 ### V09. Одна ссылка на одну версию; L231 ### V10. Несколько volatile полей — не одна переменная; L242 ### V11. Валидный снимок ещё не гарантирует сохранение всех переходов; L246 ## 5. V12. Сигнал остановки — не прерывание и не доставка события; L280 ## 6. V13–V14. Что volatile не делает атомарным; L282 ### V13. Составные операции: чтение–изменение–запись и проверка с последующим действием; L300 ### V14. Выбор протокола; L313 ## 7. API-доступы и границы доказательства; L321 ## Самопроверка; L330 ## Источники и пределы.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| VO-01 | P0 | 36 | UNMAPPED structurally |
| VO-02 | P0 | 37 | UNMAPPED structurally |
| VO-03 | P0 | 38 | UNMAPPED structurally |
| VO-04 | P0 | 39 | UNMAPPED structurally |
| VO-05 | P0 | 40 | UNMAPPED structurally |
| VO-06 | P0 | 41 | UNMAPPED structurally |
| VO-07 | P0 | 42 | UNMAPPED structurally |
| VO-08 | P0 | 43 | UNMAPPED structurally |
| VO-09 | P0 | 44 | UNMAPPED structurally |
| VO-10 | P0 | 45 | UNMAPPED structurally |
| VO-11 | P0 | 46 | UNMAPPED structurally |
| VO-12 | P0 | 47 | UNMAPPED structurally |
| VO-13 | P0 | 48 | UNMAPPED structurally |
| VO-14 | P0 | 49 | UNMAPPED structurally |
| VO-15 | P0 | 50 | UNMAPPED structurally |
| VO-16 | P0 | 51 | UNMAPPED structurally |
| VO-17 | P0 | 52 | UNMAPPED structurally |
| VO-18 | P0 | 53 | UNMAPPED structurally |
| VO-19 | P0 | 54 | UNMAPPED structurally |
| VO-20 | P0 | 55 | UNMAPPED structurally |
| VO-21 | P0 | 56 | UNMAPPED structurally |
| VO-22 | P0 | 57 | UNMAPPED structurally |
| VO-23 | P0 | 58 | UNMAPPED structurally |
| VO-24 | P0 | 59 | UNMAPPED structurally |
| VO-25 | P0 | 60 | UNMAPPED structurally |
| VO-26 | P0 | 61 | UNMAPPED structurally |
| VO-27 | P0 | 62 | UNMAPPED structurally |
| VO-28 | P0 | 63 | UNMAPPED structurally |
| VO-29 | P0 | 64 | UNMAPPED structurally |
| VO-30 | P0 | 65 | UNMAPPED structurally |
| VO-31 | P1 | 66 | UNMAPPED structurally |
| VO-32 | P1 | 67 | UNMAPPED structurally |
| VO-33 | P1 | 68 | UNMAPPED structurally |
| VO-34 | P1 | 69 | UNMAPPED structurally |
| VO-35 | P1 | 70 | UNMAPPED structurally |
| VO-36 | P2 | 71 | UNMAPPED structurally |
| VO-37 | P2 | 72 | UNMAPPED structurally |
| VO-38 | P2 | 73 | UNMAPPED structurally |

