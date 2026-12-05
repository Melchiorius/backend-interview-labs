# Полный независимый аудит Concurrency — Issue #500

Статус: **A00 COMPLETE (инвентарь), A01 COMPLETE WITH FINDINGS (CHANGES; A01.1–A01.9 complete), A02 COMPLETE WITH FINDING (PASS, P2 OPEN; A02.1–A02.10 complete), A03 COMPLETE WITH FINDING (PASS, P2 OPEN; A03.1–A03.12 complete), A04–A20 NOT STARTED; CON ACTIVE 19/19 Implemented, NOT FINAL GO**. Никаких новых образовательных approvals на A00.

- Frozen source/main: `a6b18b1bd0f7b953dfee02f235b40c3da394262f`, root `70f901ae75a8d7c13c606962c2b63d8191a97455`.
- Задание: [Issue #500](https://github.com/Melchiorius/backend-interview-labs/issues/500), [00 → 04](https://github.com/Melchiorius/backend-interview-labs/issues/500#issuecomment-7429807269).
- Ветка `audit/concurrency-full-500`, один draft PR в main. HEAD определяется при readback GitHub (не самоссылочный SHA в коммите); checkpoint permalink в Issue. Только новые отчёты под этим каталогом. #259 untouched.
- **Следующий курсор A04.1:** CON-MONITOR plan `docs/plans/CON-MONITOR.md` L1–43 + relevant G1 rows, article `knowledge/03-concurrency/monitors.md` L1–94 (I01/methods and blocks; I04 begins95). First substantive A04 cursor L1. A03 COMPLETE PASS bounded/P2 OPEN; [A03.12 synthesis](A03.12.md).
- [A00 — протокол, evidence и открытые точки](A00.md). [Теория A01–05](inventory-A01-A05.md), [A06–10](inventory-A06-A10.md), [A11–15](inventory-A11-A15.md), [A16–19](inventory-A16-A19.md): все exact paths/blob SHA/LF counts, headings, fenced ranges и исходные ID/priority/plan line. [Практика 1](practice-01.md), [2](practice-02.md), [3](practice-03.md), [4](practice-04.md), [5](practice-05.md), [SEM/labs/build](practice-sem-labs.md): exact paths, blob, mode, size, lines, fences. Исправление структурной метрики @Test см. A00 §3; она не число выполненных тестов.

## План работ

| Этап | Тема | G1 lines | Article lines | IDs (P0/P1/P2) | Fences статьи | Практика | Статус |
|---|---|---:|---:|---|---:|---|---|
| A00 | Inventory/freeze | — | — | — | — | evidence policy | COMPLETE |
| A01 | CON-THREAD | 135 | 488 | 38 (26/8/4) | 13 | thread-lifecycle | COMPLETE WITH FINDINGS — CHANGES; 38/38 (33 OK / 4 BOUND / 1 DEPTH), practice 8/8 inspected, full verify PASS with P02, fresh C 2 sources, 2 P1 / 2 P2 OPEN |
| A02 | CON-RACE | 138 | 428 | 34 (24/7/3) | 10 | race-conditions | COMPLETE WITH FINDING — PASS bounded; 34/34 (31 OK / 3 BOUND), full verify PASS, E01–03 3/3, fresh C 3 publishers, 1 P2 OPEN |
| A03 | CON-JMM | 121 | 469 | 40 (32/5/3) | 11 | — | COMPLETE — A03.12 PASS bounded, 40/40 theory (37 OK/3 BOUND), LT01–08/11 fences (3 Java compiled/9 sequential JVM, 8 text), 40/40 relative occurrences, E01–05 5/5, fresh C 3 publishers; P2 N01 OPEN |
| A04 | CON-MONITOR | 144 | 412 | 43 (34/6/3) | 10 | monitors | NOT STARTED |
| A05 | CON-VOLATILE | 119 | 332 | 38 (30/5/3) | 9 | volatile | NOT STARTED |
| A06 | CON-LOCK | 154 | 431 | 48 (39/6/3) | 9 | locks | NOT STARTED |
| A07 | CON-ATOM | 171 | 344 | 50 (41/6/3) | 3 | atomics | NOT STARTED |
| A08 | CON-RWLOCK | 157 | 593 | 48 (40/5/3) | 5 | rwlocks | NOT STARTED |
| A09 | CON-SEM | 174 | 388 | 42 (34/5/3) | 7 | SEM pilot | NOT STARTED |
| A10 | CON-LATCH | 133 | 347 | 38 (30/5/3) | 6 | latch | NOT STARTED |
| A11 | CON-BARRIER | 173 | 390 | 53 (44/6/3) | 6 | barriers | NOT STARTED |
| A12 | CON-PARK | 151 | 396 | 45 (37/5/3) | 9 | lock-support | NOT STARTED |
| A13 | CON-QUEUE | 173 | 451 | 52 (43/7/2) | 8 | blocking-queues | NOT STARTED |
| A14 | CON-EXEC | 174 | 450 | 55 (47/6/2) | 8 | executors | NOT STARTED |
| A15 | CON-FUTURE | 157 | 514 | 57 (50/5/2) | 13 | futures | NOT STARTED |
| A16 | CON-FORKJOIN | 154 | 446 | 50 (43/5/2) | 7 | fork-join | NOT STARTED |
| A17 | CON-TLOCAL | 140 | 521 | 45 (39/4/2) | 11 | thread-local | NOT STARTED |
| A18 | CON-VIRTUAL | 145 | 394 | 49 (42/5/2) | 7 | virtual-threads | NOT STARTED |
| A19 | CON-FAILURES | 145 | 371 | 52 (47/3/2) | 5 | failures | NOT STARTED |
| A20 | Cross-topic + summary | — | — | reconciliation | — | CI/final synthesis | NOT STARTED |
| Всего | 19 G1 / 19 articles | 2858 | 8165 | 877 (722/104/51) | 157 | 17 standalone packages, 1 existing exercise | 2/19 audited (A01 CHANGES; A02 PASS with P2 OPEN) |

Для каждого этапа отдельные отчёты Axx(.n)-...md, не уничтожать предыдущие checkpoints. Разбиение по фактическим заголовкам/границам fences из inventory; ориентир 120–180 строк статьи и 10–15 G1 rows за подэтап, при сложных доказательствах меньше; длинные runner (сотни строк) отдельными смысловыми диапазонами, practice и fresh C sampling отдельными подэтапами. Номера подэтапов не предписывают число ответов. 112/877 rows имеют содержательный theory verdict (101 OK / 10 BOUND / 1 DEPTH), 765 pending; DEPTH не PASS; 3/19 topic audits complete with findings (A01 CHANGES; A02/A03 PASS bounded, P2 OPEN), not educational acceptance. A01–07 не имеют поздней табличной ID/P формы; в A08–19 586 rows совпадают с G1 после нормализации дефиса; это не подтверждает полноту ответов.

## Журнал контрольных точек

| Checkpoint | Что проверено | Что осталось | Отчёт |
|---|---|---|---|
| A00 | frozen tree, структура 19/19 plans/articles, 877 distinct IDs, 157 fenced ranges, 70/70 standalone files, SEM/labs/build inventory, raw published CI and historical SEM provenance | historical checkpoint: содержательно 0/19, fresh C sampling 0/19, local NOT RUN | [A00](A00.md) |
| A01.1 | plan L1–47/article L1–95, TH-01/02/04/05 OK, 2 fences strict compile, 3+3 bounded local runs; new P2 CON-A01-N01 | 4/38 TH, 4/877 rows, 0/19 topics complete; TH-03/06–08 pending, next A01.2 | [A01.1](A01.1.md) |
| A01.2 | plan L48–57 + targeted rows L66/67/69/77, article L96–219, TH-06–09/27/28/30 OK, TH-38 BOUND, TH-03 DEPTH; 2 Java fences strict compile + 6 fresh bounded JVM runs, Mermaid static | 13/38 TH, 13/877 rows, 0/19 topics complete; new CON-A01-P01 mandatory depth gap, N01 extended; next A01.3 | [A01.2](A01.2.md) |
| A01.3 | article L220–319, plan L58–65 + targeted L68/70–71/73–76; TH-10–17/21/29/31/32/34 OK, TH-35–37 BOUND; I-T source; FlagDemo strict compile + 3 fresh bounded JVM runs | 29/38 TH, 29/877 rows, 0/19 topics complete; new CON-A01-N02 P2 scope clarification; next A01.4 | [A01.3](A01.3.md) |
| A01.4 | article L320–425, plan L78–114; TH-18/19/20/25/26/33 OK; 3 positive fences strict compile + 9 local adapter JVMs, 1 negative exact compiler rejection | 35/38 TH, 35/877 rows, 0/19 topics complete; N01 extended L415, no new separate finding; next A01.5 | [A01.4](A01.4.md) |
| A01.5 | article L426–488, plan L115–135; TH-22/23/24 OK, 3 static HB diagrams, 38-ID reconciliation, all 13 fences accounted, 23 relative link occurrences resolve | 38/38 theory, 38/877, 0/19 topics complete; P01 confirmed, N01 extended L468; practice/B1/C pending A01.6 | [A01.5](A01.5.md) |
| A01.6 | practice README/script/fixture/N01 complete, runner L1–135, R01 static + 3 targeted local runs, exact repo N01 reject; 7 relative README links resolve | 38/38 theory unchanged, R01/N01 verified, new P02 duplicate actual failure reproduced 3/3; next R02–05/B1 A01.7 | [A01.6](A01.6.md) |
| A01.7 | runner L136–297, R02–05 static and 3 fresh bounded subset replays; both B1 regressions passed, two separate old-defect mutants rejected exit1 | 5/8 practice scenarios + N01, P02 extended with duplicate-cause diagnostics, R06–08/main/full verify/C pending A01.8 | [A01.7](A01.7.md) |
| A01.8 | runner L298–442, R06–08/main, full exact blob-matched local verify exit0 (3×8), independent secondary actual control 3/3, targeted diagnostic mutant exit1 at R06 | practice 8/8 inspected, P02 confirmed oracle dependency, P01/P02 open; fresh C/synthesis A01.9 | [A01.8](A01.8.md) |
| A01.9 | fresh targeted C sample 2 publishers (Baeldung + new Java-HandsOn), normative correction and mapping, full theory/practice/links/finding synthesis | A01 COMPLETE WITH FINDINGS / CHANGES, 2 P1 + 2 P2 open; 1/19 topics audited, next A02.1 | [A01.9](A01.9.md) |
| A02.1 | plan L1–44 + targeted RC25 L61, article L1–113; RC01–04/08/25 OK, strict Aliases compile + 3 adapter JVMs, HB text static | 6/34 RC, 44/877 overall, RC05–07 partial, no new finding; next A02.2 | [A02.1](A02.1.md) |
| A02.2 | plan L45–56, article L114–196; RC05–07/09–11/18 OK, same-monitor HB proof and legal SC counterexample; 3 Java fences strict compile + 3 sequential adapter JVMs | 13/34 RC, 51/877 overall, RC12/16 partial, no new finding; next A02.3 | [A02.2](A02.2.md) |
| A02.3 | plan L57–70, article L197–258; RC13–15/17/23/26 OK, RC32 BOUND; direct JLS HB/SC/final proof, Message strict compile + 3 bounded adapter JVMs (concurrent null only), HB text static | 20/34 RC, 58/877 overall, no new finding; next A02.4 | [A02.3](A02.3.md) |
| A02.4 | plan L71–110, article L259–386; RC12/16/19–22/27–29/31 OK, RC33 BOUND; direct Java21 contracts, three source fences strict compile + 3 sequential adapter JVMs, E02 bounded source, 12/12 new links | 31/34 RC, 69/877 overall; CON-A02-N01 P2 navigation OPEN; next A02.5 | [A02.4](A02.4.md) |
| A02.5 | plan L111–138/article L387–428; RC24/30 OK, RC34 BOUND; latch/monitor HB proof, limits, consolidated 34-ID ledger; 34/34 relative occurrences | 34/34 theory, 72/877 overall, CON-A02-N01 extended L410; practice/C pending, next A02.6 | [A02.5](A02.5.md) |
| A02.6 | practice README36/script24/fixture4, runner L1–101; ownership/deadlines/dedup/interrupt/TWR, 6 README links; exact prefix strict compile and 3 ScopeAudit JVMs | no new defect, 34/34 theory and 72/877 unchanged; actual business/controls/full verify pending, next A02.7 | [A02.6](A02.6.md) |
| A02.7 | runner L102–197; R01–04 actual HB/monitor/atomic/invariant and slots/gates, strict exact-prefix compile and 3 BusinessAudit JVMs (4×3 scenario executions) | business 4/4 subset verified, no new defect; theory 34/34 and 72/877 unchanged; controls/full verify pending A02.8 | [A02.7](A02.7.md) |
| A02.8 | runner L198–267 controls/main, exact full verify 3 calls/9 JVM, 2 mutants rejected, 3 independent preinterrupted cleanup JVMs | standalone 4/4 files fully inspected, R01–04/controls verified; no new defect, 72/877 unchanged; E01–03/C/synthesis pending A02.9 | [A02.8](A02.8.md) |
| A02.9 | E01–03 actual reuse loci, historical vs hardened E03 provenance, C4 abnormal cleanup boundary | 3/3 reuse, no new confirmed RACE defect; A20 C4 static candidate, 72/877 unchanged; fresh C/synthesis A02.10 | [A02.9](A02.9.md) |
| A02.10 | fresh C 3 publishers (Baeldung + CalliCoder + CodeBegun), direct JLS17.4.5 reconciliation, 34-ID ledger/I01–09/10 fences/practice/reuse/finding synthesis | A02 COMPLETE WITH FINDING / PASS bounded, 1 P2 OPEN, 2/19 topics complete; next A03.1 | [A02.10](A02.10.md) |
| A03.1 | plan L1–47/article L1–70, provenance #432/#440 exact first70 unchanged; JLS17.4.1–5, JM01–07 OK, 2 text fences/finite reachability checks, 7 relative occurrences | 7/40 JM, 79/877 overall, no new finding; next A03.2 | [A03.1](A03.1.md) |
| A03.2 | plan L48–54/article L71–122, JLS17.2–3/17.4.4–5 and API21, JM08–14 OK; wait/volatile/default graph checks, 3 relative occurrences | 14/40 JM, 86/877 overall, CON-A03-N01 P2 OPEN (L90 stale monitor navigation); next A03.3 | [A03.2](A03.2.md) |
| A03.3 | plan L55–57/article L123–136, 8 direct API21 contracts + package, JG08 analytical graphs, C4/SEM/lab scoped reuse, 6 relative occurrences | 17/40 JM, 89/877 overall, no new confirmed finding; next A03.4 | [A03.3](A03.3.md) |
| A03.4 | plan L58–62/article L137–180, JLS17.4.5–8, JG09 six HB candidate checks; JM18–20 OK, JM21/22 definitions checked | 20/40 JM, 92/877 overall, LT04/05 pending for JM21/22, no new finding; next A03.5 | [A03.4](A03.4.md) |
| A03.5 | plan JM21–25/LT01–05 contract, article L181–244, direct JLS examples, actual finite SC/SO/conditional/HB checks | JM21–25 OK, 25/40 JM, 97/877 overall, no new finding; next A03.6 | [A03.5](A03.5.md) |
| A03.6 | plan JM26/27/article L245–300, JG10/11, direct JLS12.4/17.4 and JVMS5.3, exact Holder compile/3 sequential JVM, 2 links, E05 scoped read | 27/40 JM, 99/877 overall, JM36 partial, optional A20 CORE-IMMUTABLE L417 stale future reference; next A03.7 | [A03.6](A03.6.md) |
| A03.7 | plan JM32/article L301–338, JG13 DCL, JLS17.1/17.4/B-D, 14 finite SC traces, exact compile/3 sequential JVM | 28/40 JM, 100/877 overall, no new finding; next A03.8 | [A03.7](A03.7.md) |
| A03.8 | plan JM28/29/33/34/article L339–404, LT06/JG12, JLS17.5/16, freeze/mc/dereferences, exact compile/3 sequential JVM | 31/40 JM, 103/877 overall, JM33 partial pending LT07, no new finding; next A03.9 | [A03.8](A03.8.md) |
| A03.9 | plan JM30/31/33/36/article L405–433, LT07/08, direct JLS17.5/16, final relation predicates and 7 finite SC escape traces | 35/40 JM, 107/877 overall, LT01–08 and 11/11 fences checked, no new finding; next A03.10 | [A03.9](A03.9.md) |
| A03.10 | article L434–469, JM35/37–40, JLS17.4.8–9/17.5.3–4/17.6–7, harness graph, official tool READMEs, full 40-ID ledger and 40 relative occurrences | 40/40 JM (37 OK/3 BOUND),112/877 overall, no new finding; E01–05/C/synthesis pending; next A03.11 | [A03.10](A03.10.md) |
| A03.11 | plan L109–118, actual E01–05 source reconciliation, historical SEM/lab vs hardened test, same-blob A01/A02 evidence | 5/5 scoped reuse, 112/877 unchanged; prior findings retained, fresh C/synthesis pending; next A03.12 | [A03.11](A03.11.md) |
| A03.12 | fresh C Baeldung/CodeBegun/PracHub, direct JLS21 reconciliation, exact ledger/scope/CI synthesis | A03 COMPLETE WITH FINDING / PASS bounded, P2 OPEN, 3/19 topics complete; 112/877 unchanged; next A04.1 | [A03.12](A03.12.md) |

## Независимость, findings, ограничения

Прежние G4/00/G6 — исторические свидетельства, не новые verdict. Собственный существенный авторский вклад 04 в проверяемый учебный артефакт не установлен на A00; на каждом этапе сверить provenance с prior author/G2 и при обнаружении конфликта не сертифицировать свою работу, передать 00. Роли принимают отдельные решения.

CON-A01-N01 P2 OPEN expanded (THREAD L23/L218/L415/L468 stale future references to existing VIRTUAL/FAILURES/FUTURE/JMM/RACE; accurate scope/link). CON-A01-P01 P1 OPEN — TH-03 P0 factory contract omitted (DEPTH confirmed after full article read and fresh C reconciliation; mandatory disposition). CON-A01-N02 P2 OPEN — THREAD L252 clarify separate retained monitor m != worker for join cycle (I-T wait releases receiver monitor). CON-A01-P02 P1 OPEN — Scope.join L63–68 and close L87–91 report same actual child Throwable twice (primary cause and suppressed cause identical, reproduced 3/3); actual primary retained, no false PASS; both B1 mutation failure logs also show duplicate cause; R06 L399 requires suppressed count1, diagnostic-only dedup mutant rejected; independent actual secondary control passes 3/3. Correct mechanism AND oracle, keep distinct Permit failure/interrupt controls. A01 final recommendation CHANGES; all four findings OPEN, no remediation until 00 disposition. A20 hardening candidate: early Scope gate-first cleanup allowed by G1, static possible continuation before request; late flag/first-error boundaries, not new reproduced defect. A20 legacy C4 candidate (A02.9, COL concurrent-tradeoffs L185–190): release before cancel, interrupted awaitTermination can exit cleanup without confirmed termination; N8 synthetic diagnostics, static not reproduced, no automatic reopening of frozen COL acceptance; separate 00 disposition if required. CON-A02-N01 P2 OPEN — RACE L305 stale future CON-LOCK, L362 unlinked existing CON-ATOM, L410 unlinked existing CON-FAILURES; correct local navigation and necessary backlinks, technical claims intact. CON-A03-N01 P2 OPEN — JMM L90 stale future CON-MONITOR; published monitors.md wait/notify/guarded suspension sections, backlink already exists; update wording/local link preserving technical claims. Обязательные открытые точки: CON-A14-P01 (EXEC F03/C4, deferred, static risk); CON-A11-N01 (BARRIER N1, deferred clarification); CON-A00-N01 (COVERAGE L3, confirmed editorial P2). Дополнительно перенести SEM N1/N2 и прежние B1 fixes в A09/A20, не считать их новыми автоматически. A20 сверяет полноту и канонические IDs, не удаляет наблюдения.

Перед новым checkpoint читать live main, exact frozen SHA, current audit branch HEAD, этот index и последний отчёт, actual PR state. При смещении main — остановить перенос findings на новый main, exact diff →00; без решения не менять базу. При ограниченном бюджете commit verified portion, статус IN PROGRESS, exact cursor и self-handoff. При отсутствии local runtime NOT RUN. Не изменять учебные файлы и не начинать remediation или другой раздел. 
