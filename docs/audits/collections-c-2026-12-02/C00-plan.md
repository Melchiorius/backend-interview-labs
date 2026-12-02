# C00 — протокол и план
Frozen BASE `77e6252d89b37c6aa42d275698c9846b4d787782`; root `80acdb3bfee7fd3e74527e07a6860384a50460c9`. Поручение #417. Правила из exact BASE: AGENTS, ROLE_MODEL, WORKFLOW, 04 role, EXERCISE_AND_TESTING_STANDARD; SOURCE_REGISTRY/CURRICULUM/COVERAGE получены. В C00 извлечены адресные правила и сведения, не заявляется новая сплошная предметная проверка этих документов. Все 36 файлов получены для структурной инвентаризации, не для завершённой семантической оценки. split_lines включает пустой хвост при LF; last_content_line исключает этот хвост.

| Stage | ID / article | Actual full line scope | Original questions | P0/P1/P2 |
|---|---|---|---:|---|
| C01 | COL-CONTRACTS / contracts.md | 1–202 | 15 CC | 9/4/2 |
| C02 | COL-HASH / hash-collections.md | 1–348 | 16 CH | 9/5/2 |
| C03 | COL-SEQUENTIAL / sequential.md | 1–213 | 16 CS | 10/4/2 |
| C04 | COL-ITER / iteration.md | 1–205 | 16 CI | 9/5/2 |
| C05 | COL-SORTED / sorted.md | 1–177 | 18 CT | 11/4/3 |
| C06 | COL-HEAP / priority-queue.md | 1–166 | 17 CP | 10/4/3 |
| C07 | COL-CONCURRENT / concurrent.md | 1–241 | 27 CCN | 17/7/3 |
| C08 | COL-TRADEOFFS / tradeoffs.md | 1–278 | 19 CTR | 13/4/2 |
| C09 | reconciliation | all evidence | 144 + separate B2 | 88/37/19 + B2 |

Shared practice: contracts-hash at C02; sequential-iter C04; sorted-heap C06; concurrent-tradeoffs C08 (N8 substantive check may begin C07). Each has README, source, two isolated negatives, fixture and executable runner. Verify actual commands/assertions/failure reasons, fixture equality and before/after hashes for exact local replays if available. Four fixtures 71/52/51/71 lines, total245; eight compiler negatives. No conversion to JUnit count.

## Evidence and gate
Before each stage re-read live main and PR HEAD; compare full recursive trees, no source path/hash/mode drift. For incoming exact HEAD CI inspect run, job steps, raw checkout, merge parents/tree. If running, record pending and self-handoff; no pretend success. At every checkpoint publish actual evidence, stage/line cursor, exact ID verdicts and unresolved work. New audit paths only. Do not edit historical records or teaching files; do not merge. No concurrent work. Conflicts of substantial teaching authorship -> report to 00, not self-certification. Prior role04 reviewed/audited, no substantial teaching authorship identified in old report; recheck historical discussions as stages proceed. Shared login not evidence of different humans.

Every article read fully in bounded contiguous ranges, include examples/inline, factual claims, complexity conditions, interview answers, scope and links. Maintain per-article line-coverage records, question verdicts keyed to original G1 and current actual loci, source evidence A (Java21 spec/API), I (pinned OpenJDK implementation and actual execution), B (explanatory), C (fresh real interview questions with precise locator; no frequency inference). Cross-check current Core prerequisite destinations and backlinks; distinguish static file links, rendered anchors/GUI/HTTP. External gaps explicit. Do not treat old GO or headings as current evidence. Compare all historical findings individually including deferred N10. Additional mandatory B2 not counted in 144 or relabeled P0.

Question schema: question_id, stage, curricular_id, original_priority, g1_path/line/blob, original_row_markdown, verdict, article_locus, evidence, limitations, finding_ids. PENDING means unassessed. OK = sufficient own explanation/counterexample for scope; LINK = actual verified substantive destination (P1 allowed, P0 must be self-contained); BOUND = justified narrow P2; DEPTH/PARTIAL/ERROR/UNVERIFIED not equivalent to OK; mandatory deficit blocks GO. Findings separate unique C-new IDs, severity BLOCKER/P1/P2, exact locus/excerpt, affected IDs, normative/observed evidence, educational consequence, acceptance test and suggested owner. Preserve distinction priority vs severity. B2 mandatory separate. C09 reconcile all keys/line coverage, historical 13 keys, shared practices, links, source gaps, new findings, exact head CI; recommend PASS/CHANGES/UNVERIFIED and GO/NO-GO. Only after completion mark Ready, hand to 00 G5,06 G6 and separate 00 decision. CON requires both new GO + explicit operator permission.

C00 NOT RUN: local Java/Gradle/JUnit, full clean clone, fresh external A/I/B/C content reads, GUI/HTTP/anchors, full subject audit. Historical conclusions are baseline only. No tests fabricated. C00 outgoing CI must be checked next checkpoint.
