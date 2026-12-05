# A00 — инвентарь теории A11–A15

Frozen source `a6b18b1bd0f7b953dfee02f235b40c3da394262f`. Строки: физические строки без конечного пустого элемента после LF; исходные ID сохранены. Файлы получены целиком машинно, структурный разбор НЕ является содержательным чтением/вердиктом. Fences: строка открытия–закрытия и info string; смысл, inline snippets и выполнение проверять на этапах. Все статусы содержательной проверки NOT STARTED.

## A11 CON-BARRIER

- План `docs/plans/CON-BARRIER.md`, blob `e6f9067b91e392b0b3611fff8d16ffcb474f9129`, L1–173; требования 53 (44/6/3, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/barriers.md`, blob `95fad5ef1050df744967b0dc3ffe3b7e11b7efe4`, L1–390; matrix rows 53; совпадение нормализованных ID/priority sequence: да; fences 6: 13–30 (mermaid); 75–80 (text); 86–125 (java); 174–178 (java); 198–211 (java); 231–236 (text).
- Разделы плана: L1 # CON-BARRIER — G1: CyclicBarrier, Phaser и циклическая координация (Java SE21); L5 ## 1. Обещание и границы; L9 ## 2. Источники и проверенные места; L34 ### Critical contract boundaries (must retain in G2); L44 ## 3. Stable matrix P0/P1/P2; L106 ## 4. Actual BASE inventory and reuse; L121 ## 5. Proposed practice: R01–06 / N0 / exercise0; L125 ### R01 — CyclicBarrier quiescent API and recovery; L129 ### R02 — CyclicBarrier actual two generations and action publication; L133 ### R03 — CyclicBarrier shared abnormal outcomes and coordinated reset; L137 ### R04 — Phaser quiescent count/phase/lifecycle and hook boundaries; L141 ### R05 — Phaser actual multiple phases with changing party set; L145 ### R06 — Phaser wait failures, status boundaries and abort; L149 ## 6. Inline cases I01–15 and evidence/cleanup; L167 ### Harness design and acceptance; L171 ## 7. Gate, limitations and handoff.
- Разделы статьи: L1 # CON-BARRIER — CyclicBarrier, Phaser и циклическая координация; L9 ## 1. I01. CyclicBarrier: фиксированное число участников; L36 ## 2. Исключения и поколения CyclicBarrier; L38 ### I02. Нормальный и аварийные исходы; L52 ### I03. Сброс, диагностика и гонки с прерыванием; L69 ## 3. Память CyclicBarrier; L71 ### I04. Два ребра через action; L133 ### I05. Фаза не является mutex; L139 ## 4. I06. Phaser: регистрация, прибытие и счётчики; L161 ## 5. I07. Phaser: arrival и wait — разные действия; L190 ## 6. Жизненный цикл Phaser; L192 ### I08. onAdvance, прекращение фаз и аварийный выход; L219 ### I09. Phase number, возврат из методов и терминальный знак; L227 ## 7. I10. HB Phaser: до arrival, через соответствующий advance; L244 ## 8. Восстановление и ответственность приложения; L246 ### I11. Учёт обязательств и восстановление поколения работы; L260 ### I12. Почему барьеры тоже могут зависнуть; L264 ## 9. Выбор, практика и ограничения; L266 ### I13. Сравнение по назначению; L279 ### I14. Практика, результаты проверки и ограниченная очистка; L294 ### I15. Иерархия Phaser и диагностика; L302 ### Уже принятые материалы; L311 ## Источники и пределы; L321 ## Самопроверка; L332 ## Карта BR-01–53.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| BR-01 | P0 | 50 | BR-01 L338 P0 |
| BR-02 | P0 | 51 | BR-02 L339 P0 |
| BR-03 | P0 | 52 | BR-03 L340 P0 |
| BR-04 | P0 | 53 | BR-04 L341 P0 |
| BR-05 | P0 | 54 | BR-05 L342 P0 |
| BR-06 | P0 | 55 | BR-06 L343 P0 |
| BR-07 | P0 | 56 | BR-07 L344 P0 |
| BR-08 | P0 | 57 | BR-08 L345 P0 |
| BR-09 | P0 | 58 | BR-09 L346 P0 |
| BR-10 | P0 | 59 | BR-10 L347 P0 |
| BR-11 | P0 | 60 | BR-11 L348 P0 |
| BR-12 | P0 | 61 | BR-12 L349 P0 |
| BR-13 | P0 | 62 | BR-13 L350 P0 |
| BR-14 | P0 | 63 | BR-14 L351 P0 |
| BR-15 | P0 | 64 | BR-15 L352 P0 |
| BR-16 | P0 | 65 | BR-16 L353 P0 |
| BR-17 | P0 | 66 | BR-17 L354 P0 |
| BR-18 | P0 | 67 | BR-18 L355 P0 |
| BR-19 | P0 | 68 | BR-19 L356 P0 |
| BR-20 | P0 | 69 | BR-20 L357 P0 |
| BR-21 | P0 | 70 | BR-21 L358 P0 |
| BR-22 | P0 | 71 | BR-22 L359 P0 |
| BR-23 | P0 | 72 | BR-23 L360 P0 |
| BR-24 | P0 | 73 | BR-24 L361 P0 |
| BR-25 | P0 | 74 | BR-25 L362 P0 |
| BR-26 | P0 | 75 | BR-26 L363 P0 |
| BR-27 | P0 | 76 | BR-27 L364 P0 |
| BR-28 | P0 | 77 | BR-28 L365 P0 |
| BR-29 | P0 | 78 | BR-29 L366 P0 |
| BR-30 | P0 | 79 | BR-30 L367 P0 |
| BR-31 | P0 | 80 | BR-31 L368 P0 |
| BR-32 | P0 | 81 | BR-32 L369 P0 |
| BR-33 | P0 | 82 | BR-33 L370 P0 |
| BR-34 | P0 | 83 | BR-34 L371 P0 |
| BR-35 | P0 | 84 | BR-35 L372 P0 |
| BR-36 | P0 | 85 | BR-36 L373 P0 |
| BR-37 | P0 | 86 | BR-37 L374 P0 |
| BR-38 | P0 | 87 | BR-38 L375 P0 |
| BR-39 | P0 | 88 | BR-39 L376 P0 |
| BR-40 | P0 | 89 | BR-40 L377 P0 |
| BR-41 | P0 | 90 | BR-41 L378 P0 |
| BR-42 | P0 | 91 | BR-42 L379 P0 |
| BR-43 | P0 | 92 | BR-43 L380 P0 |
| BR-44 | P0 | 93 | BR-44 L381 P0 |
| BR-45 | P1 | 94 | BR-45 L382 P1 |
| BR-46 | P1 | 95 | BR-46 L383 P1 |
| BR-47 | P1 | 96 | BR-47 L384 P1 |
| BR-48 | P1 | 97 | BR-48 L385 P1 |
| BR-49 | P1 | 98 | BR-49 L386 P1 |
| BR-50 | P1 | 99 | BR-50 L387 P1 |
| BR-51 | P2 | 100 | BR-51 L388 P2 |
| BR-52 | P2 | 101 | BR-52 L389 P2 |
| BR-53 | P2 | 102 | BR-53 L390 P2 |

## A12 CON-PARK

- План `docs/plans/CON-PARK.md`, blob `e693c760f62271f01d6cfae622a6874245f2ec3a`, L1–151; требования 45 (37/5/3, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/lock-support.md`, blob `f26bca4b05f862ed10eb86b81ca2cf0bb3e0822e`, L1–396; matrix rows 45; совпадение нормализованных ID/priority sequence: да; fences 9: 25–42 (mermaid); 50–53 (text); 80–88 (text); 94–99 (text); 109–115 (text); 131–137 (text); 143–188 (java); 200–206 (text); 264–272 (java).
- Разделы плана: L1 # CON-PARK — LockSupport, park/unpark и permit: G1; L5 ## 1. Обещание, границы; L11 ## 2. Источники и доверие; L36 ## 3. Матрица вопросов и ожидаемых ответов; L88 ## 4. Структура и inline/аналитические примеры; L98 ## 5. Повторное использование — exact BASE inventory; L115 ## 6. Proposed practice (G2 acceptance by 00); L135 ### 6.1 Harness requirements and verification; L147 ## 7. Acceptance / status.
- Разделы статьи: L1 # CON-PARK — LockSupport, park/unpark и семантика permit; L9 ## 1. I01. Один permit на поток; L46 ### I02. Ранний и поздний unpark; L59 ## 2. Предикат приложения, регистрация и потерянное уведомление; L61 ### I03. Guarded loop, а не один park; L76 ### I04. Два окна гонки и промежуточный park; L105 ### I05. Почему порядок state → signal важен; L119 ## 3. Память: уведомление не равно публикации; L121 ### I06. Plain flag и точная граница API; L127 ### I07. Полный одноразовый протокол с volatile; L196 ### I08. Другие HB в тестовом стенде; L212 ## 4. Interrupt и отмена; L214 ### I09. Чтение и очистка флага; L227 ### I10. Выбрать контракт ожидания; L233 ## 5. Время и диагностика; L235 ### I11. Шесть форм park; L248 ### I12. Общий elapsed budget, а не новый timeout после каждого возврата; L256 ### I13. Blocker как диагностический объект; L276 ## 6. Выбор примитива и пределы расширения; L278 ### I14. Не путать разные виды ожидания; L292 ### I15. Несколько producers/waiters — другой протокол; L298 ## 7. Практика, проверяемые утверждения и очистка; L314 ### Уже принятые материалы; L327 ## Источники и пределы; L335 ## Самопроверка; L346 ## Карта PK01–45.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| PK01 | P0 | 42 | PK01 L352 P0 |
| PK02 | P0 | 43 | PK02 L353 P0 |
| PK03 | P0 | 44 | PK03 L354 P0 |
| PK04 | P0 | 45 | PK04 L355 P0 |
| PK05 | P0 | 46 | PK05 L356 P0 |
| PK06 | P0 | 47 | PK06 L357 P0 |
| PK07 | P0 | 48 | PK07 L358 P0 |
| PK08 | P0 | 49 | PK08 L359 P0 |
| PK09 | P0 | 50 | PK09 L360 P0 |
| PK10 | P0 | 51 | PK10 L361 P0 |
| PK11 | P0 | 52 | PK11 L362 P0 |
| PK12 | P0 | 53 | PK12 L363 P0 |
| PK13 | P0 | 54 | PK13 L364 P0 |
| PK14 | P0 | 55 | PK14 L365 P0 |
| PK15 | P0 | 56 | PK15 L366 P0 |
| PK16 | P0 | 57 | PK16 L367 P0 |
| PK17 | P0 | 58 | PK17 L368 P0 |
| PK18 | P1 | 59 | PK18 L369 P1 |
| PK19 | P0 | 60 | PK19 L370 P0 |
| PK20 | P0 | 61 | PK20 L371 P0 |
| PK21 | P0 | 62 | PK21 L372 P0 |
| PK22 | P0 | 63 | PK22 L373 P0 |
| PK23 | P0 | 64 | PK23 L374 P0 |
| PK24 | P0 | 65 | PK24 L375 P0 |
| PK25 | P0 | 66 | PK25 L376 P0 |
| PK26 | P0 | 67 | PK26 L377 P0 |
| PK27 | P0 | 68 | PK27 L378 P0 |
| PK28 | P0 | 69 | PK28 L379 P0 |
| PK29 | P0 | 70 | PK29 L380 P0 |
| PK30 | P1 | 71 | PK30 L381 P1 |
| PK31 | P0 | 72 | PK31 L382 P0 |
| PK32 | P1 | 73 | PK32 L383 P1 |
| PK33 | P1 | 74 | PK33 L384 P1 |
| PK34 | P0 | 75 | PK34 L385 P0 |
| PK35 | P0 | 76 | PK35 L386 P0 |
| PK36 | P0 | 77 | PK36 L387 P0 |
| PK37 | P0 | 78 | PK37 L388 P0 |
| PK38 | P0 | 79 | PK38 L389 P0 |
| PK39 | P0 | 80 | PK39 L390 P0 |
| PK40 | P1 | 81 | PK40 L391 P1 |
| PK41 | P0 | 82 | PK41 L392 P0 |
| PK42 | P0 | 83 | PK42 L393 P0 |
| PK43 | P2 | 84 | PK43 L394 P2 |
| PK44 | P2 | 85 | PK44 L395 P2 |
| PK45 | P2 | 86 | PK45 L396 P2 |

## A13 CON-QUEUE

- План `docs/plans/CON-QUEUE.md`, blob `890d0414a58b2685a4d2a0de620b087a7c96c721`, L1–173; требования 52 (43/7/2, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/blocking-queues.md`, blob `680fbbcdec76b7fff3fc522dc096b507a0a36a44`, L1–451; matrix rows 52; совпадение нормализованных ID/priority sequence: да; fences 8: 31–48 (java); 77–81 (text); 127–145 (mermaid); 151–194 (java); 247–250 (text); 260–268 (java); 274–298 (mermaid); 353–355 (bash).
- Разделы плана: L1 # CON-QUEUE — BlockingQueue, bounded buffers, producer–consumer: G1; L5 ## 1. Обещание и границы; L9 ## 2. Источники и доверие; L39 ## 3. Матрица (stable BQ01–BQ52); L98 ## 4. Inline cases and structure; L110 ## 5. Exact BASE reuse inventory and legacy findings; L127 ### Legacy concrete findings (F01–F05); L139 ## 6. Proposed G2 scope, trace and controls; L161 ### 6.1 Shared budgets and controls; L171 ## 7. G1 disposition.
- Разделы статьи: L1 # CON-QUEUE — BlockingQueue, bounded buffers и producer–consumer; L7 ## 1. Контракт операций; L9 ### I01. Queue и BlockingQueue; L23 ### I02. Аргументы, interrupt, timeout и статический тип; L52 ## 2. Вместимость и выбор реализации; L54 ### I03. Снимок состояния не резервирует место; L60 ### I04. drainTo и частичный эффект; L66 ### I05. ArrayBlockingQueue и LinkedBlockingQueue; L85 ### I06. SynchronousQueue — встреча, а не буфер из одного элемента; L93 ### I07. PriorityBlockingQueue; L99 ### I08. DelayQueue, TransferQueue и соседние API; L119 ## 3. Память и владение данными; L121 ### I09. HB для того же элемента; L198 ### I10. Что публикация не гарантирует; L206 ## 4. Существующая учебная очередь на мониторе; L208 ### I11. Инвариант и while; L216 ### I12. notifyAll и HB; L222 ### I13. Pending interrupt: специфический fast path; L235 ## 5. Bounded buffer и перегрузка; L237 ### I14. Вместимость очереди не равна всему outstanding work; L243 ### I15. Зависимость, которая мешает освобождению места; L254 ## 6. Протокол завершения и учёт работы; L256 ### I16. Typed STOP только после завершения производства; L304 ### I17. Извлечение не равно обработке; L318 ## 7. I18. Ограниченная проверка, legacy repair и границы свидетельств; L320 ### Исходные тесты и утверждённые исправления; L337 ### Standalone runner; L343 ### Общий бюджет и две независимые проверки harness; L359 ### Переиспользуемые материалы; L372 ## Источники и пределы; L382 ## Самопроверка; L394 ## Карта BQ01–52.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| BQ01 | P0 | 45 | BQ01 L400 P0 |
| BQ02 | P0 | 46 | BQ02 L401 P0 |
| BQ03 | P0 | 47 | BQ03 L402 P0 |
| BQ04 | P0 | 48 | BQ04 L403 P0 |
| BQ05 | P0 | 49 | BQ05 L404 P0 |
| BQ06 | P0 | 50 | BQ06 L405 P0 |
| BQ07 | P0 | 51 | BQ07 L406 P0 |
| BQ08 | P1 | 52 | BQ08 L407 P1 |
| BQ09 | P0 | 53 | BQ09 L408 P0 |
| BQ10 | P0 | 54 | BQ10 L409 P0 |
| BQ11 | P0 | 55 | BQ11 L410 P0 |
| BQ12 | P0 | 56 | BQ12 L411 P0 |
| BQ13 | P0 | 57 | BQ13 L412 P0 |
| BQ14 | P0 | 58 | BQ14 L413 P0 |
| BQ15 | P1 | 59 | BQ15 L414 P1 |
| BQ16 | P0 | 60 | BQ16 L415 P0 |
| BQ17 | P0 | 61 | BQ17 L416 P0 |
| BQ18 | P0 | 62 | BQ18 L417 P0 |
| BQ19 | P0 | 63 | BQ19 L418 P0 |
| BQ20 | P0 | 64 | BQ20 L419 P0 |
| BQ21 | P1 | 65 | BQ21 L420 P1 |
| BQ22 | P0 | 66 | BQ22 L421 P0 |
| BQ23 | P0 | 67 | BQ23 L422 P0 |
| BQ24 | P0 | 68 | BQ24 L423 P0 |
| BQ25 | P1 | 69 | BQ25 L424 P1 |
| BQ26 | P0 | 70 | BQ26 L425 P0 |
| BQ27 | P1 | 71 | BQ27 L426 P1 |
| BQ28 | P1 | 72 | BQ28 L427 P1 |
| BQ29 | P0 | 73 | BQ29 L428 P0 |
| BQ30 | P0 | 74 | BQ30 L429 P0 |
| BQ31 | P0 | 75 | BQ31 L430 P0 |
| BQ32 | P0 | 76 | BQ32 L431 P0 |
| BQ33 | P0 | 77 | BQ33 L432 P0 |
| BQ34 | P0 | 78 | BQ34 L433 P0 |
| BQ35 | P0 | 79 | BQ35 L434 P0 |
| BQ36 | P0 | 80 | BQ36 L435 P0 |
| BQ37 | P1 | 81 | BQ37 L436 P1 |
| BQ38 | P0 | 82 | BQ38 L437 P0 |
| BQ39 | P0 | 83 | BQ39 L438 P0 |
| BQ40 | P0 | 84 | BQ40 L439 P0 |
| BQ41 | P0 | 85 | BQ41 L440 P0 |
| BQ42 | P0 | 86 | BQ42 L441 P0 |
| BQ43 | P0 | 87 | BQ43 L442 P0 |
| BQ44 | P0 | 88 | BQ44 L443 P0 |
| BQ45 | P0 | 89 | BQ45 L444 P0 |
| BQ46 | P0 | 90 | BQ46 L445 P0 |
| BQ47 | P0 | 91 | BQ47 L446 P0 |
| BQ48 | P0 | 92 | BQ48 L447 P0 |
| BQ49 | P0 | 93 | BQ49 L448 P0 |
| BQ50 | P0 | 94 | BQ50 L449 P0 |
| BQ51 | P2 | 95 | BQ51 L450 P2 |
| BQ52 | P2 | 96 | BQ52 L451 P2 |

## A14 CON-EXEC

- План `docs/plans/CON-EXEC.md`, blob `37ed4eaa13311bb71ee6aa879d2ebc6ef9b4c030`, L1–174; требования 55 (47/6/2, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/executors.md`, blob `115ab26cf4f660726c2dcbdcd7a36eaa49cfe086`, L1–450; matrix rows 55; совпадение нормализованных ID/priority sequence: да; fences 8: 23–32 (java); 40–43 (java); 89–94 (java); 96–106 (java); 112–122 (mermaid); 132–138 (java); 263–272 (java); 318–324 (mermaid).
- Разделы плана: L1 # CON-EXEC — ExecutorService, ThreadPoolExecutor, rejection/backpressure: G1; L5 ## 1. Обещание и границы; L11 ## 2. Источники, loci и доверие; L40 ## 3. Матрица (EX01–EX55); L102 ## 4. Inline/analytic trace and structure; L114 ## 5. Exact BASE reuse inventory and findings; L131 ### F01–F04: concrete legacy analysis and disposition; L141 ## 6. Proposed G2 deliverables and checks; L160 ### 6.1 Harness proposal (R and T independently); L172 ## 7. Disposition.
- Разделы статьи: L1 # ExecutorService и ThreadPoolExecutor; L9 ## 1. Задача, исполнитель и результат; L11 ### I01. Иерархия и прямое исполнение; L36 ### I02. Runnable, Callable и Future; L65 ### I03. Что означает результат ожидания; L81 ## 2. Публикация данных через executor; L83 ### I04. Два направления happens-before; L126 ## 3. ThreadPoolExecutor: параметры и приём задач; L128 ### I05. Конфигурация; L156 ### I06. Почему сначала core, потом очередь, потом max; L178 ### I07. Что дополнительно делает конкретная реализация; L191 ## 4. Очереди, фабрики и размер пула; L193 ### I08. Выбор очереди; L206 ### I09. Фабрики Executors; L221 ### I10. Как выбрать размер пула; L227 ## 5. RejectedExecutionHandler и перегрузка; L229 ### I11. Четыре стандартные политики; L244 ### I12. CallerRuns — обратное давление, но не глобальный лимит; L250 ### I13. Потерянная команда и зависший Future; L278 ## 6. Исключения в задачах; L280 ### I14. execute, submit и UncaughtExceptionHandler; L288 ### I15. afterExecute не заменяет проверку результата; L294 ## 7. Жизненный цикл, отмена и проверка завершения; L296 ### I16. shutdown, shutdownNow и результат; L310 ### I17. Почему close и cancel не обеспечивают дедлайн; L328 ### I18. Владелец, учёт исходов и ограниченная очистка; L357 ### Существующий счётчик и границы повторного использования; L365 ## Практика и границы проверки; L384 ## Источники и карта покрытия.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| EX01 | P0 | 46 | EX01 L396 P0 |
| EX02 | P0 | 47 | EX02 L397 P0 |
| EX03 | P0 | 48 | EX03 L398 P0 |
| EX04 | P0 | 49 | EX04 L399 P0 |
| EX05 | P0 | 50 | EX05 L400 P0 |
| EX06 | P0 | 51 | EX06 L401 P0 |
| EX07 | P1 | 52 | EX07 L402 P1 |
| EX08 | P0 | 53 | EX08 L403 P0 |
| EX09 | P0 | 54 | EX09 L404 P0 |
| EX10 | P0 | 55 | EX10 L405 P0 |
| EX11 | P0 | 56 | EX11 L406 P0 |
| EX12 | P0 | 57 | EX12 L407 P0 |
| EX13 | P0 | 58 | EX13 L408 P0 |
| EX14 | P0 | 59 | EX14 L409 P0 |
| EX15 | P1 | 60 | EX15 L410 P1 |
| EX16 | P1 | 61 | EX16 L411 P1 |
| EX17 | P0 | 62 | EX17 L412 P0 |
| EX18 | P0 | 63 | EX18 L413 P0 |
| EX19 | P0 | 64 | EX19 L414 P0 |
| EX20 | P0 | 65 | EX20 L415 P0 |
| EX21 | P0 | 66 | EX21 L416 P0 |
| EX22 | P0 | 67 | EX22 L417 P0 |
| EX23 | P0 | 68 | EX23 L418 P0 |
| EX24 | P0 | 69 | EX24 L419 P0 |
| EX25 | P0 | 70 | EX25 L420 P0 |
| EX26 | P1 | 71 | EX26 L421 P1 |
| EX27 | P2 | 72 | EX27 L422 P2 |
| EX28 | P0 | 73 | EX28 L423 P0 |
| EX29 | P0 | 74 | EX29 L424 P0 |
| EX30 | P0 | 75 | EX30 L425 P0 |
| EX31 | P0 | 76 | EX31 L426 P0 |
| EX32 | P0 | 77 | EX32 L427 P0 |
| EX33 | P0 | 78 | EX33 L428 P0 |
| EX34 | P0 | 79 | EX34 L429 P0 |
| EX35 | P0 | 80 | EX35 L430 P0 |
| EX36 | P0 | 81 | EX36 L431 P0 |
| EX37 | P0 | 82 | EX37 L432 P0 |
| EX38 | P0 | 83 | EX38 L433 P0 |
| EX39 | P0 | 84 | EX39 L434 P0 |
| EX40 | P0 | 85 | EX40 L435 P0 |
| EX41 | P0 | 86 | EX41 L436 P0 |
| EX42 | P1 | 87 | EX42 L437 P1 |
| EX43 | P1 | 88 | EX43 L438 P1 |
| EX44 | P0 | 89 | EX44 L439 P0 |
| EX45 | P0 | 90 | EX45 L440 P0 |
| EX46 | P0 | 91 | EX46 L441 P0 |
| EX47 | P0 | 92 | EX47 L442 P0 |
| EX48 | P0 | 93 | EX48 L443 P0 |
| EX49 | P0 | 94 | EX49 L444 P0 |
| EX50 | P0 | 95 | EX50 L445 P0 |
| EX51 | P0 | 96 | EX51 L446 P0 |
| EX52 | P0 | 97 | EX52 L447 P0 |
| EX53 | P0 | 98 | EX53 L448 P0 |
| EX54 | P2 | 99 | EX54 L449 P2 |
| EX55 | P0 | 100 | EX55 L450 P0 |

## A15 CON-FUTURE

- План `docs/plans/CON-FUTURE.md`, blob `76fcda716878e75ff6da74e1f57b80cadbde218e`, L1–157; требования 57 (50/5/2, P0/P1/P2), duplicates 0; fences 0: нет.
- Статья `knowledge/03-concurrency/futures.md`, blob `60eade8870057ec78daf161987a0891ee9f3322f`, L1–514; matrix rows 57; совпадение нормализованных ID/priority sequence: да; fences 13: 24–35 (java); 56–66 (java); 93–103 (mermaid); 113–126 (java); 138–147 (java); 157–168 (java); 194–208 (java); 228–242 (java); 259–277 (java); 281–291 (mermaid); 310–320 (java); 342–357 (java); 385–396 (java).
- Разделы плана: L1 # CON-FUTURE — Future, CompletableFuture, композиция, отмена и ошибки: G1; L5 ## 1. Обещание и границы; L9 ## 2. Источники и доверие; L35 ## 3. Матрица (stable FT01–FT57); L99 ## 4. Trace inline and analytic; L109 ## 5. Exact BASE reuse inventory; L125 ## 6. Proposed G2 scope and evidence; L143 ### 6.1 Shared budgets and harness; L155 ## 7. Disposition.
- Разделы статьи: L1 # Future и CompletableFuture; L9 ## 1. Типы и получение результата; L11 ### I01. Задача, объект результата (handle) и этап; L41 ### I02. Состояние Future; L70 ### I03. get, join и исключения; L85 ## 2. Публикация результата; L87 ### I04. Два направления happens-before; L107 ## 3. Отмена и владение; L109 ### I05. FutureTask: отмена до и после входа в тело; L134 ### I06. CompletableFuture — завершение обещания; L153 ### I07. Что отменяется в графе; L172 ## 4. Создание этапов и выбор потока; L174 ### I08. Создание или выполнение; L186 ### I09. Как выбирается исполнитель; L214 ### I10. Отказ executor; L220 ## 5. Композиция графа; L222 ### I11. thenApply и thenCompose; L246 ### I12. Два источника и независимые ветви; L295 ### I13. Both и either при ошибках; L301 ### I14. allOf и anyOf; L330 ## 6. Восстановление и наблюдение ошибок; L332 ### I15. exceptionally, handle, whenComplete; L365 ## 7. Время, владение и завершение работы; L367 ### I16. Три разных тайм-аута; L381 ### I17. Изолированный handle и специальные методы; L404 ### I18. Границы графа и ограниченная очистка; L430 ## Практика и пределы проверки; L446 ## Источники и карта покрытия.
- Cursor: сначала plan L1, article L1; далее по заголовкам, максимум примерно 120–180 строк статьи/подэтап или меньший смысловой диапазон, 10–15 вопросов/подэтап; полный runner/README отдельно. Все ranges пока UNREVIEWED.

| G1 original ID | Priority | Plan line | Article matrix ID/line (not answer locus) |
|---|---|---:|---|
| FT01 | P0 | 41 | FT01 L458 P0 |
| FT02 | P0 | 42 | FT02 L459 P0 |
| FT03 | P0 | 43 | FT03 L460 P0 |
| FT04 | P0 | 44 | FT04 L461 P0 |
| FT05 | P0 | 45 | FT05 L462 P0 |
| FT06 | P0 | 46 | FT06 L463 P0 |
| FT07 | P0 | 47 | FT07 L464 P0 |
| FT08 | P0 | 48 | FT08 L465 P0 |
| FT09 | P0 | 49 | FT09 L466 P0 |
| FT10 | P0 | 50 | FT10 L467 P0 |
| FT11 | P0 | 51 | FT11 L468 P0 |
| FT12 | P0 | 52 | FT12 L469 P0 |
| FT13 | P0 | 53 | FT13 L470 P0 |
| FT14 | P0 | 54 | FT14 L471 P0 |
| FT15 | P0 | 55 | FT15 L472 P0 |
| FT16 | P0 | 56 | FT16 L473 P0 |
| FT17 | P0 | 57 | FT17 L474 P0 |
| FT18 | P0 | 58 | FT18 L475 P0 |
| FT19 | P0 | 59 | FT19 L476 P0 |
| FT20 | P0 | 60 | FT20 L477 P0 |
| FT21 | P0 | 61 | FT21 L478 P0 |
| FT22 | P0 | 62 | FT22 L479 P0 |
| FT23 | P0 | 63 | FT23 L480 P0 |
| FT24 | P0 | 64 | FT24 L481 P0 |
| FT25 | P0 | 65 | FT25 L482 P0 |
| FT26 | P0 | 66 | FT26 L483 P0 |
| FT27 | P0 | 67 | FT27 L484 P0 |
| FT28 | P0 | 68 | FT28 L485 P0 |
| FT29 | P0 | 69 | FT29 L486 P0 |
| FT30 | P0 | 70 | FT30 L487 P0 |
| FT31 | P0 | 71 | FT31 L488 P0 |
| FT32 | P0 | 72 | FT32 L489 P0 |
| FT33 | P0 | 73 | FT33 L490 P0 |
| FT34 | P0 | 74 | FT34 L491 P0 |
| FT35 | P0 | 75 | FT35 L492 P0 |
| FT36 | P0 | 76 | FT36 L493 P0 |
| FT37 | P1 | 77 | FT37 L494 P1 |
| FT38 | P0 | 78 | FT38 L495 P0 |
| FT39 | P0 | 79 | FT39 L496 P0 |
| FT40 | P0 | 80 | FT40 L497 P0 |
| FT41 | P0 | 81 | FT41 L498 P0 |
| FT42 | P1 | 82 | FT42 L499 P1 |
| FT43 | P0 | 83 | FT43 L500 P0 |
| FT44 | P0 | 84 | FT44 L501 P0 |
| FT45 | P0 | 85 | FT45 L502 P0 |
| FT46 | P0 | 86 | FT46 L503 P0 |
| FT47 | P1 | 87 | FT47 L504 P1 |
| FT48 | P1 | 88 | FT48 L505 P1 |
| FT49 | P2 | 89 | FT49 L506 P2 |
| FT50 | P0 | 90 | FT50 L507 P0 |
| FT51 | P0 | 91 | FT51 L508 P0 |
| FT52 | P0 | 92 | FT52 L509 P0 |
| FT53 | P0 | 93 | FT53 L510 P0 |
| FT54 | P0 | 94 | FT54 L511 P0 |
| FT55 | P1 | 95 | FT55 L512 P1 |
| FT56 | P2 | 96 | FT56 L513 P2 |
| FT57 | P0 | 97 | FT57 L514 P0 |

