# Синтез и findings register v0.1

[Первичный отчёт](https://github.com/Melchiorius/backend-interview-labs/issues/504#issuecomment-7438893756) §6, [DEC-504](https://github.com/Melchiorius/backend-interview-labs/issues/504#issuecomment-7438928856) принимает FIND-01–10 как механизмы с ограничениями, не measured prevalence/bottleneck. Приоритеты исследовательские, не severity учебных дефектов.

| ID | Наблюдение / интерпретация | Сила / приоритет / проверка |
|---|---|---|
| FIND-01 | OBS-E01: 22→3 commit events; категории coverage в итоговых реестрах сохранены, equivalence неизвестна | Strong counts / moderate transfer, P1; A20 и later comparable sample, rollback при утрате evidence/recovery |
| FIND-02 | OBS-01/02/04: G3 catches semantic errors, later full audit NO-GO, green CI без required proof | Strong counterexamples, P1; preserve gates, не сокращать независимое суждение |
| FIND-03 | OBS-03/05/E02: повторные trees/links/log reads тех же или совпадающих roots | Moderate cost candidate, P1; manifest exact provenance, fresh authority/actual push отдельно |
| FIND-04 | OBS-04: late feasibility gap, separate pinned evidence job разрешил HOLD без merge | Strong mechanism, P1; early evidence design, не заменить JUnit adapter |
| FIND-05 | OBS-E02/01: drift и старые шаблоны, recovery ambiguity; no actual delivery fault rate | Strong wording / moderate mechanism, P1; после #503 safe point сценарии восстановления |
| FIND-06 | OBS-05/01/02: separate status and CI add events; ~12 min after G5 S05 not measured avoidable time | Moderate, P2; prospective authorized status grouping, no recursion |
| FIND-07 | OBS-03/E01: self-checkpoints/durable cursor; optimal batch/recovery cost unknown | Moderate count / H, P2; adaptive coherent batches, no quotas |
| FIND-08 | OBS-02/04/05/E02: 00 authority and relay dependencies, staged HOLD protects freeze | Structural fact / queue H, P2; measure stage events, no authority redistribution |
| FIND-09 | OBS-01/05: G3 independent reader value and real semantic corrections | Strong value / speculative savings, P2; targeted author/editor checks preserve 05/04 |
| FIND-10 | Human transfer, learning and correlated-model failures unidentifiable here | H only, separate research; consented validation, no surveillance |

## Traceability

| RQ / HYP | OBS | FIND | EXP | DEC |
|---|---|---|---|---|
| RQ1/H1 | OBS-01,03,05,E01,E02 | 01,03,04,06,07 | 01,02,03,04,06 | DEC-E01a/b, DEC-504 |
| RQ2/H2 | OBS-E01,02,04 | 01,02,03,07,09 | 01,02,03,04 | DEC-E01a/b, DEC-504 |
| RQ3/H3 | OBS-03,04,05,E02 | 03,04,05,06,08 | 02,03,05,06 | DEC-E02, DEC-504 |
| RQ4 | OBS-E01,E02 and limits across S01–07 | 10 | 07 | DEC-504 (deferred) |
| RQ5/H5 | OBS-E02,01,05 | 05,06,07,08 | 04,05,06 | DEC-E02, DEC-504 |

Numbers in FIND/EXP columns expand to stable prefixes FIND-xx/EXP-xx; OBS abbreviations 01–05 expand to OBS-xx. See [cases](cases.md), [experiments](experiments.md), [decisions](decisions-and-literature.md).

## Interpretation and limitations

Distinguish repeated acquisition of an immutable observation from an independent attempt to challenge a claim. A SHA match can justify a bounded factual reuse only with matching input dependencies and applicable contract. It cannot itself prove completeness, sensitivity, independent judgment, actual later publication or authorization. Strong counterexamples in S01/S02/S04 rule out simplistic removal of control; they do not prove every control universally optimal. Evidence saving is candidate mechanism, not quantified total cost. No active-time/token/tool/operator/recovery telemetry; calendar spans include waiting and overlap. Purposeful overlapping sample with heterogeneous task types, no randomization/counterfactual; selection, learning, order, model/tool changes, source availability, shared-model correlated errors and reporting bias possible. E01 A20 check remains pending, no claim of escaped-defect equivalence. Human-team functional analogy requires autonomy/trust/motivation/learning/fatigue and privacy constraints, not ranking people. Keep current authorized #500 method and #503 HOLD; no new experiments.
