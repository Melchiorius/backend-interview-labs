# Протокол исследования и словарь данных v0.1

Источник: [charter](https://github.com/Melchiorius/backend-interview-labs/issues/504), [diagnostic v0.1](https://github.com/Melchiorius/backend-interview-labs/issues/504#issuecomment-7438893756), [DEC-504](https://github.com/Melchiorius/backend-interview-labs/issues/504#issuecomment-7438928856). Единица наблюдения — пакет работы с заранее определёнными входом, областью, методом, результатом и критерием принятия. Событие (commit/checkpoint/comment/run) не единица продуктивного труда.

## Вопросы и гипотезы

| ID | Вопрос | Проверяемая гипотеза / конкурирующее объяснение |
|---|---|---|
| RQ1/H1 | Где существенные накладные расходы? | Повторное получение exact evidence, мелкие checkpoints и recovery дают устранимую стоимость; возможно повторная проверка необходима для защиты от stale state |
| RQ2/H2 | Как группировать контроль без потери качества? | Batching/reuse при совпадающем SHA снижает стоимость; конкурирующая гипотеза — нагрузка контекста/потеря восстановления и пропуск дефектов |
| RQ3/H3 | Как authority, durable state и handoff влияют на систему? | Локальная оптимизация может увеличить downstream rework/queue; наличие hub не доказывает bottleneck |
| RQ4 | Какие механизмы переносимы на людей/AI/hybrid? | Только функциональные аналогии до отдельной эмпирической проверки |
| RQ5/H5 | Как обнаруживать drift и остановить избыточный контроль? | Единый authority pointer и bounded checkpoints снижают неоднозначность; новая бюрократия может увеличить cost |

## Выборка и качество свидетельств

Purposeful stratified S01–S07 выбрана для механизмов, обычных/исключительных маршрутов и отрицательных случаев до чтения подробных последовательностей. E01/E02 заранее известны из charter. Включены earlier Core, mature CON, nested remediation, отдельная evidence-only попытка, full audit и ops. S02 включает S03, S04 связан с S06, поэтому не считать независимыми репликами. Первоначальное предположение о #458 как неудачной интеграции исправлено: intentional closed/unmerged, а G2 gap — реальный negative case. Не включать #259 или другие проекты; не подменять отрицательные случаи. Неполные S06 и S07 publication right-censored. Не оценивать частоты по нерепрезентативной выборке. Время среза — последняя сверка v0.1, API reads не атомарны.

D — direct metadata/compare/selected raw log/direct report text (прочитанный отчёт не равен независимо повторенной технической проверке). R — role-reported exact execution/analysis; S — 06 self-evidence; H — hypothesis; P — proposal. В CSV D06/D00 обозначают первичные direct reads в исходной диагностике/решении 00; R04/S06 и т.п. автора evidence, CALC — вычисление из указанных входных записей, UNKNOWN — отсутствующая величина. Данные не получены новым локальным запуском. 06/00 не независимы от собственных действий. Никаких выводов о реальной личности или отдельных логинах.

## Схема и словарь

[baseline.csv](baseline.csv): UTF-8, long format, header, decimal point, одна запись на metric_id; package_id = Sxx или E01-A08/E01-A09/E01-COMP/E02; metric, value (число либо UNKNOWN), unit, evidence_class, provenance (permalink или идентификаторы входных metric/event rows), definition, limitation. COUNTS — не quality score. [events.csv](events.csv): event_id, package_id, event_type, utc (ISO 8601 Z), evidence_class, provenance, limitation. Это выбранные события, не полная последовательность. Дополнительные package attributes (class, source/HEAD, completion/overlap) в [cases.md](cases.md). Parent/attempt relation explicit: S03 parent S02; E01-A08/A09 child S06; E02 child S07; S04 evidence attempt #458 child S04, не отдельный content delivery; S01 technical #198 child S01. Никакого суммирования вложенных наблюдений.

| Поле (логическое) | Единица / определение | Источник и missingness |
|---|---|---|
| package_id, attempt_id, task_class, parent | stable IDs, scope/criterion for attempt | Issue/PR and decision, not inferred actor identity |
| norm/source BASE, work HEAD, tested checkout/event, published ref | full SHA, actual ref kind | metadata and selected raw log, reported evidence distinguished |
| requirements/priority, article/practice LF, artifact/fence counts, complexity | count / LF; separate scope proxy, not productivity score | G1/reports; unknown complexity and no arbitrary composite index |
| entry/end, elapsed | UTC events and delta seconds; explicit kinds | GitHub created_at; not active compute, mixed boundaries |
| active work, wait/block, human time | seconds measured only; overlap separate | UNKNOWN (no telemetry); no subtraction to guess waiting |
| accepted/rework/reopened/pending/censored | exact decision for defined scope, observation cutoff | accepted topic ≠ section GO; later new broader audit not automatically reopened same scope |
| commit/checkpoint/comment/CI events | distinct events within specified range | selected counts; CI job/attempt and actual result distinct from tests |
| tool requests/read volume/tokens/cost | actual counters/units, cache/retry semantics | UNKNOWN, no estimates from prompt length |
| operator actions/delivery/retry/recovery | actual attempt denominator and outcome | UNKNOWN, no private relay logs; not infer from comment count |
| quality | required coverage/evidence, independent findings and severity, escaped material defects over fixed window | initial selected reports/decisions; comparable independent follow-up UNKNOWN |
| provenance, missing_reason, confounders | exact locator, direct/reported/self/calculated | every quantitative row includes provenance or reason |

## Analysis and decision rules

For each prospective comparison predeclare task class, comparable scope/risk, method version, acceptance and entry/end event types, follow-up window and exclusions. Counts/elapsed proxies descriptive; compare matched or repeated within-role tasks when feasible, not redoing work solely for counterfactual. Record complexity, source access, tool/model/version/order/learning, parallel work, interruptions, operator constraints and missing fields. Report raw data, median/range if sample adequate, normalization sensitivity, negative outcomes; no significance test without suitable design. Current E01 has two unlike tasks, not randomized. Primary outcome = accepted scope and mandatory evidence with independent assessment and escaped defects/reopen over comparable window; raw finding count is not quality. Preserve independent review and required high-risk primary evidence.

Useful prospective denominators: eligible started packages by class (censored separately); resolved/mandatory G1 rows; actual reset/delivery attempts; repeat retrieval events of same artifact+SHA+locus+purpose (legitimate independent challenge tagged separately). Measure recording overhead; use existing records and optional compact fields, never make missing telemetry a new gate. Consent for human measures, aggregate system outcomes, no individual ranking. Stop diagnostic investigation when decision-ready mechanism coverage reached and unresolved validity explicitly recorded; technical audit retains original gates. No current authorization to run experiments beyond existing A10–A20 observational follow-up. See [experiments](experiments.md).
