# Q00 — план поэтапного независимого повторного аудита

[Issue #412](https://github.com/Melchiorius/backend-interview-labs/issues/412); fixed source BASE `cba4f3e190f224b614d7f74136b153cbbde1ec44`. Рабочая карта, а не доказательство прохождения этапов. Scope не уменьшается до удобных фрагментов.

## Q00 continuation (before Q01)

| Checkpoint | Scope | Acceptance / output |
|---|---|---|
| Q00a DONE (только структура) | [Inventory](Q00-inventory.md) + [source blobs](Q00-source-blobs.tsv) + [DAG](Q00-package-map.tsv) | exact source,42 ID/41 articles,24 G1, cardinalities499/925/375, frozen136, current CI metadata, last final00; no substantive verdict |
| Q00b DONE | A01–A24; six Q00b.4 partition reports and 19 persisted maps | Global exact union verified: 925/925 requirement keys, 499/499 finding IDs, 375/375 mandatory keys; unique original locators/map-row refs; 726 associations, 0 unresolved; all 1424 Q verdicts NOT_ASSESSED. Primary locators and exact historical owners retained; no subject Q verdict. See [Q00b.4e-GLOBAL](Q00b.4e-GLOBAL.md). |
| Q00c ACTIVE / after position2 B2a | 45 accepted packages in DAG order; positions1–2 B1/B2a delivery chains reconciled; exact next position3 B2b, then B2c…B4b; 8–17,18–27,28–37,38–45 separate checkpoints, smaller if needed | Fetch actual package final00/G4/G6 and delivery/author records; verify linked PRs merged, reviewed/published SHA, changed material vs current snapshot, exact dispositions per ID and shared rows. Establish author/reviewer independence per artifact; conflicts return00. A05 final00 verified existence/state in Q00a, still join it to maps in position45. No pending delivery state treated as current OPEN. |
| Q00d PENDING | Full source inventory and G1 practice mapping: examples/core, directly linked external examples/tests, workflows/build scripts, fixtures and historical evidence, current CI raw | Complete runner/source/fixture/test inventory per stage; compare actual CI logs vs exact fixture blocks and markers, document diagnostic cause and which checks executed, distinguish local from CI, preserve historical actor limitations. Full actual local run is not claimed in Q00; stage-specific actual planned for Q01–24 and integration Q25. Audit-only branch guard, all Q00 maps/readback complete; only then Q01. |

Each checkpoint persists actual ranges/IDs/evidence, exact audit HEAD and scope before/after, cumulative unique counts and next unread cursor. If main changes or conflict/blocker appears stop and return00. No arbitrary stage completion on count only, no automatic continuation. Q00b completed: [global exact union report](Q00b.4e-GLOBAL.md), all 925 requirement keys/499 finding IDs/375 mandatory keys unique and cross-joined. Q00c position1 B1 delivery chain is reconciled in Q00c.1-B1.md; [00 adjudication #7306084105](https://github.com/Melchiorius/backend-interview-labs/issues/412#issuecomment-7306084105) accepts historical G4 at process level, without claiming distinct GitHub identities. Q verdicts JC-A02-B01/JC-A02-R11 remain NOT_ASSESSED. Position2 B2a delivery chain and published-content continuity are reconciled in [Q00c.2-B2a.md](Q00c.2-B2a.md); next exact cursor is position3 B2b. Then positions3–7 B2b…B4b, then 8–17,18–27,28–37,38–45. Q00b historical acceptance is not a current Q PASS.

## Q00c.1 — B1 / JC-A02-B01 (DAG position 1)

[Detailed evidence report](Q00c.1-B1.md). Delivery chain is verified: #257/#258 closed; #260 internal author-branch integration; #261 G4/G5 merged; #262 G6 status-only merge; final00 #7154384017; exact published B1 blobs match current source BASE cba4f3e. Push CI #45557291371 completed/success 34/34 on G6 SHA 8312d4e.

**Author/reviewer independence remains UNVERIFIED.** Roles 02/03/04 are separately assigned, and G4 claims independent review, but GitHub records the same login for author and reviewer; ROLE_MODEL explicitly says roles are functions, not separate accounts, and forbids author self-review. No evidence proves different underlying agents/persons, and no evidence proves actual self-review. Return to 00 for an explicit decision before DAG position2 / B2a. Do not treat historical FIXED as Q PASS; B01 and R11 Q verdicts remain NOT_ASSESSED. B1 package-map row contains the exact final00/G4/G6 links and the unresolved independence status.

## Q00c.2 — B2a / JC-A05-B01 (DAG position 2)

[Detailed evidence report](Q00c.2-B2a.md). B2a delivery chain is verified: #263/#264 closed; #265 internal author-branch integration under explicit 00 exception for technical CI NOT OBSERVED; #266 G3/G4/G5 merged into main; #267 G6 status-only merge; final00 #7155224420; exact PR and postmerge push CI logs read. Current Q BASE retains all 19 executable package blobs; later README/article changes are attributable to D-A05 and do not erase the B2a AC-03 section. B2a historical finding is FIXED; Q verdict remains NOT_ASSESSED. B1 process-level G4 adjudication #7306084105 is recorded separately; no B1 Q PASS.

## Q01–Q24 subject stage map

Ranges below refer to full article physical lines on pinned BASE; read every line including intro, links, citations, tables, evidence, and code. Per checkpoint choose contiguous coherent section (target ~150–220 lines, do not split code fence or argument); large Q07 1269 lines must be subdivided, paired stages sequentially finish each article and then shared runner/cross-topic. Exact actual ranges and next unread line persisted, not assumed complete due connector truncation. For each stage complete original requirement rows and old findings individually; B in counts are previously accepted blockers, still independently tested. Counts derive from Q00a frozen ledger scan.

| Stage | Article scope, full L1–end | Old findings incl B | Original rows | Mandatory | Existing practice | Risk focus (not scope filter) |
|---|---|---:|---:|---:|---|---|
| Q01 | types.md L1–387 | 9 | 12 | 2 | TypesAndVariablesDemo.java; ValuesAndReferencesDemo.java | Примитивы, числовое представление, переменные, идентичность, var, DA |
| Q02 | conversions.md L1–661 | 10 | 11 | 4 | ConversionsDemo.java | Приведения, числовые контексты, narrowing и перегрузка; B1 |
| Q03 | parameters.md L1–461 | 7 | 12 | 1 | ParametersDemo.java | Pass-by-value, alias, mutation/reassignment, arrays, varargs |
| Q04 | classes.md L1–485 | 9 | 17 | 4 | ClassesAndObjectsDemo.java | Объект/класс, this, static, конструкторы, инварианты |
| Q05 | access.md L1–531 | 9 | 20 | 6 | access/ | Доступность типа/члена, protected, private, constructor, alias; B2a |
| Q06 | inheritance.md L1–624 | 11 | 25 | 9 | inheritance/ | Override/hide/overload, package chain, access/throws, LSP; B2b |
| Q07 | initialization.md L1–1269 | 11 | 20 | 5 | initialization/ | Инициализация класса/объекта, порядок, varargs/default, abrupt; B3 |
| Q08 | object.md L1–310; equality.md L1–573 | 15 | 26 | 5 | equality/ (Object: отдельного runner по R0 нет) | Object contracts, equals/hashCode, ordering, mutable keys, records |
| Q09 | interfaces.md L1–623; composition.md L1–379 | 16 | 30 | 9 | interfaces-composition/ | Интерфейсные правила, default/conflicts, private, delegation; B2c |
| Q10 | nested-classes.md L1–310; functions.md L1–543 | 18 | 30 | 11 | nested-functions/ | Enclosing instance, captures, lambda, target typing/method refs; B4a locale |
| Q11 | generics.md L1–565; erasure.md L1–653 | 21 | 30 | 11 | generics-erasure/ | Variance, bounds, inference, erasure, bridge, heap pollution |
| Q12 | exceptions.md L1–649; resources.md L1–594 | 23 | 30 | 16 | exceptions-resources/ | Checked/unchecked, abrupt, finally, TWR, suppressed, ownership |
| Q13 | streams.md L1–578; stream-advanced.md L1–495 | 30 | 36 | 17 | streams/ | Lazy pipeline, reduction/collector, order, parallel, noninterference |
| Q14 | arrays.md L1–514; strings.md L1–631 | 37 | 51 | 30 | arrays-strings/ | Ковариантность, копии, представления, Unicode, String identity, BUILDERS, atomicity |
| Q15 | records.md L1–402; immutability.md L1–478 | 22 | 42 | 17 | records-immutability/ | Record constructor/accessor/equality, snapshot/alias, shallow/deep, publication |
| Q16 | sealed.md L1–299; patterns.md L1–584 | 24 | 48 | 21 | sealed-patterns/ | Permits, closure, dominance/exhaustiveness, guards, null, record patterns |
| Q17 | enums.md L1–399; control-flow.md L1–477 | 26 | 54 | 25 | enums-control/ | Enum init/identity, control transfers, switch, DA, locale B4b |
| Q18 | syntax.md L1–317; operators.md L1–394 | 27 | 56 | 29 | syntax-operators/ | Lexical rules, scope, compilation units, eval order, promotion, compound assignment |
| Q19 | assertions.md L1–339; optional.md L1–468 | 22 | 49 | 18 | assert-optional/ | Assertions enablement, invariants, Optional contract/laziness/identity |
| Q20 | annotations.md L1–459; reflection.md L1–452 | 27 | 53 | 22 | annotations-reflection/ | Retention/target/repeatable, access, invocation, JPMS, metadata vs behavior |
| Q21 | modules.md L1–570; classloaders.md L1–385 | 25 | 53 | 18 | modules-classloader/ | Readability/exports/opens, loader identity/linking/init, runtime package |
| Q22 | numbers.md L1–317; datetime.md L1–350 | 32 | 61 | 29 | numbers-datetime/ | IEEE754, BigDecimal, overflow, time/zone/DST, chronology, no business policy |
| Q23 | regex.md L1–465; utilities.md L1–464 | 32 | 82 | 34 | regex-util/ | Matcher states, replacement, Unicode, bounded safe regex, Comparator/Arrays/Objects |
| Q24 | internationalization.md L1–424; serialization.md L1–326 | 36 | 77 | 32 | i18n-serialization/ | Locale/categories/fallback/encoding, serialization identity/hooks/filters, trusted-only |
| TOTAL | 41 articles /42 ID /20 204 LF | 499 | 925 | 375 | — | — |

For each Qxx:
1. Read exact article ranges, original G1 and primary criteria, adjacent dependencies, each claim and code example. Direct Java SE21 normative JLS/JVMS/API A and precise sections; separate I (pinned implementation, actual compiler/runtime), B explanation/design, C independently refreshed bounded real interview questions/follow-ups from registry and direct relevant sources. Record source access failures rather than invent frequency or conclusions. No external survey claims without retrieval.
2. Maintain per-row map: original stable key, original question/priority/verdict, final owner and accepted historical evidence, current exact source locus, mechanism/conditions/counterexample, source locator, actual check or NOT RUN, Q verdict OK/LINK/BOUND/DEPTH/ERROR/MISSING/UNVERIFIED; evaluate even historical OK/BOUND. Maintain per-finding map: stable ID, original severity, historical accepted disposition/link, original criterion, current locus/evidence, Q confirmation/regression/still unresolved/insufficient evidence, remedy if needed. Preserve original IDs/denominators and final owner; shared contribution not second row. Unknown mandatory criterion blocks unconditional GO.
3. Full article code inventory with exact literal vs adapted, required context, valid/negative/warning/runtime cases. Design own safe Java21 probes and isolated negatives with planned reasons/actual diagnostics, commands/env/streams/exits/hashes; runner exact input/source/fixture/README and CI evidence. Avoid artificial all-inline executability, no untrusted serialization, unbounded resources, destructive or hazardous experiments. If unavailable, exact limitation/UNVERIFIED. Distinguish actor outputs, raw fixtures and marker-only checks. Full G1 questions/follow-ups and lecture depth, natural Russian and local path/actual Obsidian limitations, no AI-authorship guesses.
4. New findings separate namespace JC-Qxx-Bnn/Nnn with severity, affected original rows, precise location, mechanism/cause, evidence, impact, verifiable correction criterion and proposed owner. Do not repair content directly. If blocker or independence conflict, return00; otherwise self-handoff exact cursor until stage all article ranges, rows, findings, shared runner, sources and limitations reconciled. Record completed IDs so no duplicate count across Qxx or Q25. No claim of complete stage until evidence exists.

## Q25 — cross-topic, historical reconciliation and independent recommendation

Use A25.1/A25.2 and old #252 as minimum depth: compare all42 ID/41 articles,24 G1 + inherited audit, exact925 original keys/375 mandatory and499 old IDs across completed Qxx, owner/DAG/history and current source. Cross-topic Core/Collections boundaries and actual local paths, check consistent vocabulary/claims, original C source gaps, independent final exact CI and local reproducibility where available; do not start full Collections C. Separate historical decisions from new Q findings/risks; unresolved mandatory ERROR/P0/blocker or mandatory UNVERIFIED prevents unconditional PASS/GO. Document actual counts and evidence, no requirement to invent failures or force GO.

Only one audit branch/one draft PR, only new documents in this directory; existing teaching/code/tests/CI/old ledgers/status files/main untouched. Every checkpoint commit exact HEAD and readback all changes authorized. Draft→ready only when Q00–25 actually complete or explicit bounded unresolved verdict per scope, report CI and actual evidence. Final recommendation PASS/CHANGES/UNVERIFIED to00, not self-merge or final GO. 00 G5,06 G6,00 separate Core GO/NO-GO. C/CON HOLD; after new Core GO separate C; CON only after both GO and explicit operator approval.
