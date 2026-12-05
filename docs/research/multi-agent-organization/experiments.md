# Реестр проектов экспериментов v0.1 — не разрешение на запуск

[DEC-504](https://github.com/Melchiorius/backend-interview-labs/issues/504#issuecomment-7438928856): EXP-01 existing observational follow-up only, EXP-02/03 **designs only**; EXP-04 retained hypothesis; EXP-05 after #503 independent review/publication; EXP-06 deferred; EXP-07 separate future research. Все будущие эмпирические пилоты требуют отдельного решения 00 после safe point, одинаковых применимых критериев, независимой проверки на exact HEAD, заранее заданных eligibility/follow-up, учёта confounders и negative results. Не вводить обязательную телеметрию и новые gates. При missing mandatory evidence, stale provenance, scope/authority violation, false PASS, recovery degradation — stop, targeted correction/recheck, возврат к предыдущему надёжному способу; не прятать отрицательный исход.

## EXP-01 (FIND-01/02/07) — A10–A20 observational follow-up

Уже разрешено [DEC-E01b](https://github.com/Melchiorius/backend-interview-labs/issues/500#issuecomment-7438592125), не новая задача. A20 должен проверить конкретные старые/новые high-risk coverage/evidence blind spots и все deferred items; не повторять старые темы автоматически. Сравнить checkpoint count, trace, pending, recovery where observed, scope and complexity; не объявлять controlled trial/quality equivalence. Если есть систематический пропуск, адресный revisit по решению00. Независимая дальнейшая выборка только после freeze, отдельно назначается.

## EXP-02 (FIND-03/01/02) — exact-evidence manifest, дизайн

**Гипотеза:** меньше повторных fetch/read неизменившегося факта при прежнем независимом challenge. Сравнение будущих сопоставимых обычных тем или отдельно docs-only packages (не смешивать классы), прежняя процедура как наблюдаемый baseline, без случайного назначения/принудительного redo. 00 до старта фиксирует package, метод, scope, eligible claims, независимую проверку и follow-up (например, до завершения следующего согласованного цикла recheck; конкретная дата/окно до начала). Сохранять отдельные реестры pre/post. Минимальный optional manifest в существующем отчёте или отдельной согласованной записи, не новое обязательное поле handoff.

```text
evidence_id: <stable ID>
package / attempt / claim_id: <...>
kind: static-fact | runtime | normative-source | decision | independent-verdict
artifact + full SHA / locus: <path, version, range>
input dependency fingerprints / tool version: <...>
run / attempt / event / actual checkout: <... or N/A>
observation (command/result/units): <...>
evidence producer / D/R/S / permalink: <...>
applicability, limitations, pending: <...>
reuse decision: fresh | exact-reuse | targeted-recheck | unverified
consumer / distinct independent check (if applicable): <...>
```

Illustration from S05, **historical**: evidence of PR497 plan file SHA11889b0b7b035f87fc247282c14b3eba130ad4db and PR CI47460143329 from [01 G1](https://github.com/Melchiorius/backend-interview-labs/pull/497#issuecomment-7429145882); no claim future runtime covered. Actual G5/G6 must independently check live refs/authority and appropriate published push. Distinct independent substantive 04 verdict not replaceable with 02's manifest. Source title or same root alone insufficient for matching environment/dependencies and event-specific claims. High-risk direct primary verification and fresh C remain applicable.

Procedure: producer records minimal factual artifact once; consumer checks current applicability, fresh/mutable facts and purpose; retain independent judgment; on changed SHA/inputs, missing provenance, new high-risk question or unresolved conflict invalidate and fetch necessary locus. Do not retain privileged data; record source link and minimum facts. Measure optional repeated retrievals by (artifact, SHA, locus, purpose), legitimate independence separately, elapsed event boundaries, actual tool cost/time only if available, recording overhead and downstream rework. Primary outcome same accepted scope/evidence, no stale/unsupported claims; independent validation and comparable follow-up. Falsifier: missing required evidence, false reuse, loss of challenge/recovery, or no net observed benefit; rollback to full applicable fresh retrieval where required. No claim cost saving until actual data.

## EXP-03 (FIND-04/02) — early evidence feasibility, дизайн

**Гипотеза:** early 02/03 contract/availability check reduces late verification gaps without weakening tests. Use next comparable exercise or runnable class; don't rerun SEM to make baseline. 00 approves actual scope/exception, 03 checks evidence feasibility before implementation, 02/03 agree on interfaces and evidence contract. Use ordinary existing report format. Proposed minimal template:

```text
package / accepted scope / exact source BASE: <...>
expected artifacts and public contract: <...>
required proof: compilation / runtime / JUnit / negatives / cleanup (applicable only)
required modes and outcomes: <reference green; student expected red if applicable>
actual execution availability: <JDK/Gradle/deps/CI/permissions; unknown with reason>
planned exact checkout / applicable workflow / commands: <...>
evidence fields: actual task markers, exit, named cases/XML if required, provider
unsupported / mandatory gaps: <...>
fallback and authority: <00-approved evidence-only route if needed; no waiver>
stop criterion / pending and handoff: <...>
```

Historical S04 example: mandatory actual reference and student JUnit, both source providers identified, distinct expected red causes and fresh results; root green cannot supply missing XML/counts or prove actual student execution. [00 HOLD and isolated route](https://github.com/Melchiorius/backend-interview-labs/pull/457#issuecomment-7405654956) exact integrated c1adcaf..., pinned read-only checkout, temporary workflow only, intentional DO NOT MERGE. [Actual evidence](https://github.com/Melchiorius/backend-interview-labs/pull/457#issuecomment-7405820191) resolved gap. Example is not universal requirement for new evidence-only PR or actual JUnit in every standalone runner. No privileged workflow/bypass, no unapproved CI edits. If required mode unavailable, pending/HOLD and explicit decision, not false PASS.

Compare comparable exercise attempts (complexity, test count, tooling availability, existing/new pilot). Record late evidence gaps, rework/decision count, elapsed stage intervals, operator escalation and measured overhead if actually observed; no fixed speed target. Quality same contract including required modes, negative causes, no setup failure counted as success, independent G4, actual applicability. If upfront checklist delays harmless work, adds unneeded rituals, substitutes adapter for required result or fails to predict gap, revise/remove candidate template and retain existing fallback. No new tool/CI action now.

## Other designs

| ID / findings | Intervention and comparison | Acceptance / rollback |
|---|---|---|
| EXP-04 / 07,09 | 02 coherent article+trace blocks, 05 reader-oriented focused checks; comparable topic size/risk | Same G3/G4 independence/coverage, track rework and actual recovery; smaller batches if loss or omissions |
| EXP-05 / 05 | After #503 independent review/publication, authorized read-only synthetic recovery scenarios (accepted G1, stale HEAD, incomplete audit, HOLD, final G6, no incoming) | Correct authority/refs/cursor, no duplicate/wrong route; revise template if ambiguity, no interruption of live roles |
| EXP-06 / 06,08 | Authorized safe-point status/coordination grouping, authoritative current pointer, historical snapshots, optional existing relay records | No lost handoff/stale status/failed applicable CI/actual push; revert current route; policy changes separately |
| EXP-07 / 10 | Separate consented human/AI/hybrid case study, comparable work and quality | Autonomy/privacy/learning/safety, no individual ranking; stop if burden/quality/consent harmed |

Status of all candidate empirical outcomes: UNKNOWN/not run; EXP-01 currently ongoing observational continuation under prior #500 authority, not new independent trial. No measured ROI or causal claims.
