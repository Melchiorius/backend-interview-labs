# Q25b — exact global key reconciliation A07–A12 COMPLETE / Q25 IN PROGRESS

04 / 2026-12-02. Frozen BASE `cba4f3e190f224b614d7f74136b153cbbde1ec44`, incoming audit HEAD `3d4d7fa12fa45d2bb319041995f510242c9cb656`. Issue #412 / audit-only draft PR #413. [Incoming handoff](https://github.com/Melchiorius/backend-interview-labs/pull/413#issuecomment-7330126982). Continuation of [Q25a](Q25a-STRUCTURE-KEYS-A01-A06.md), not a new subject audit or final content recommendation.

## 1. Entry gate

Fresh live main=BASE, PR #413 open/draft exact BASE/HEAD. Full untruncated recursive trees BASE481 and HEAD734 blobs, all481 original path/mode/SHA identical;253 audit-only additions, zero original drift or outside additions. [CI46775645562](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46775645562) completed/success exact incoming HEAD, job143100279955 34/34. Raw1178 split lines: L121 merge checkout, L123 git log -1 --format=%H, L124 full `48c618f47786bc7b2b2229aff9fddd36088e4fc4`; direct commit GET confirms ordered parents [BASE,HEAD] and root e75fc5639087f69a6bad1ae501c57f79108e0c6a == incoming HEAD root. L322 BUILD SUCCESSFUL, later marker evidence L979/994/1009/1024/1039/1054/1069. Initial extraction matched BASE at end of merge-description line rather than git log output; corrected by direct L124 and independent commit GET, no inference of failed CI. No fresh local Java execution.

## 2. Exact row and owner reconciliation

Own full reads of original requirements-A07..12.md and Q07..12 verdict TSVs pinned to BASE and incoming HEAD, canonical R0-12b-OWNERS-A07-A12.md (blob c79c6694192dae03e62ef12ed1efaf6c6fdffe93:101 non-blocker findings,57 mandatory rows) and three relevant blocker entries from R0-12b-OWNERS-B-A01-A06.md. Programmatic keyed join of each requirement against original ledger, each finding against canonical map including three blockers. Checks: original priority/verdict, mandatory membership from canonical owner map (including P1 ERROR), current Q verdict, finding severity, canonical owner of findings and mandatory requirements, no missing/duplicate/extra keys. Preserve original Q manifest and exact line locator in new normalized maps. Same schema as Q25a. Nonmandatory owner labels in normalized column are derived stage family for DEPTH and Q/04 for OK/BOUND, not a separately authoritative owner assignment; actual Q owner retained. Frozen historical disposition distinguished from final00 accepted FIXED and independent Q RESOLVED_PASS.

| Stage | Original rows | Historical OK | DEPTH | ERROR | BOUND | Q OK-equiv | Q BOUND | Mandatory OK | Historical findings | BLOCKER | P1 | P2 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| A07 | 20 | 8 | 7 | 1 | 4 | 16 | 4 | 5 | 11 | 1 | 8 | 2 |
| A08 | 26 | 11 | 9 | 0 | 6 | 20 | 6 | 5 | 15 | 0 | 10 | 5 |
| A09 | 30 | 9 | 13 | 2 | 6 | 24 | 6 | 9 | 16 | 1 | 11 | 4 |
| A10 | 30 | 8 | 15 | 1 | 6 | 24 | 6 | 11 | 18 | 1 | 14 | 3 |
| A11 | 30 | 6 | 19 | 0 | 5 | 25 | 5 | 11 | 21 | 0 | 18 | 3 |
| A12 | 30 | 5 | 21 | 0 | 4 | 26 | 4 | 16 | 23 | 0 | 20 | 3 |
| Total | 166 | 47 | 84 | 4 | 31 | 135 | 31 | 57 | 104 | 3 | 81 | 20 |

New [A07–A09 normalized join](Q25b-join-A07-A09.tsv) 118 rows and [A10–A12 normalized join](Q25b-join-A10-A12.tsv) 152 rows, total270. Both batches zero missing/duplicate/priority/verdict/mandatory/owner mismatches after explicit normalization. Every historical finding RESOLVED_PASS; all57 mandatory rows OK. 31 historical BOUND remain BOUND (not implemented). Subject reports and tests not repeated. The three blocker finding rows with mandatory flag YES in Q manifests are findings, not counted as requirement rows.

Exact input blobs:
| Stage | Q manifest blob | Requirements ledger blob |
|---|---|---|
| A07 | 87349b0e8b0625402661dbf66a542ef82290aa52 | 8c7a992810e186ee100c0b34ad59834216330fb8 |
| A08 | 7dba11d5bae2d302625f770244e0c49eda64b6e4 | 8a6cd71eefef4918028d9265a818de0c5c789c32 |
| A09 | af407d229691db516bce01b2b9ab7d2cf64a1091 | f142b04b1fc687dd8780547e11f106b068e1452d |
| A10 | 995ba81c75a0b47783e9dfe23c1bb3c5d24dd308 | 3841b25e6b445f22c8eb782957a7823bfcddb7f1 |
| A11 | 5c590b3bd7be26cfbe8d8f6914b4de3db8e41609 | 45c1ae3b43e79eb7b6ed950fc021215e6884e03e |
| A12 | acf0f18a91df05a466b6fd9abe3082291c1d5bff | dc4dfd8c5c42a60d148ae90434634243ff7392b7 |

## 3. Shared responsibility and mandatory errors

Canonical owner and predecessor contribution checked directly against R0 map and original Q row evidence/acceptance metadata. Exactly these three composite owner labels normalized for mandatory rows: CI-08 `B3+D-A07` → D-A07 with B3 contribution, IC-17 `B2c+D-A09` → D-A09 with B2c contribution, GE-02 `D-A11a/b` → D-A11b with D-A11a contribution. No row duplication, no new substantive claim. Remaining shared entries have final owner already recorded in Q; predecessors remain in canonical R0 and original evidence.

| Original key suffix | Priority / original verdict | Final owner | Prior contribution | Q |
|---|---|---|---|---|
| CI-08 | P0 ERROR | D-A07 | B3 | OK |
| IC-17 | P1 ERROR | D-A09 | B2c | OK |
| NF-12 | P0 ERROR | B4a | — | OK |
| NF-13 | P0 DEPTH | D-A10 | B4a | OK |
| NF-14 | P0 DEPTH | D-A10 | B4a | OK |
| GE-02 | P0 DEPTH | D-A11b | D-A11a | OK |
| ER-03 | P0 DEPTH | D-A12b | D-A12a | OK |
| ER-10 | P0 DEPTH | D-A12b | D-A12a | OK |
| ER-13 | P0 DEPTH | D-A12b | D-A12a | OK |

P1 ERROR must remain mandatory independent of priority; IC-17 explicitly checked. All four original ERROR rows in this subset mandatory and OK by joined evidence. No new Q finding registered by this structural reconciliation. Earlier new Q P2 findings not dispositioned here.

## 4. Progress and next cursor

Q25a+b independent keyed reconciliation subtotal A01–A12:159/499 findings RESOLVED_PASS (6 BLOCKER/121 P1/32 P2),263/925 requirements assessed (220 OK-equivalent+43 BOUND),83/375 mandatory OK. Original 93 OK/119 DEPTH/8 ERROR/43 BOUND. This is sum of independently joined stage subsets; global disjoint union and per-package aggregate reconciliation pending. Subject totals Q01–Q24 remain499/499,925/925,375/375. No final Q25 recommendation or Core GO.

Next Q25c A13–A18, analogous fresh key joins against original requirements ledgers, R0-12b-OWNERS-A13-A18 and relevant B registry (A17 blocker), current Q13..18 manifests. Preserve shared a/b canonical owner including I-12 and explicit P1 ERROR, normalize only verified aliases; all rows included. Then A19–24, global disjoint union and per-owner/45-package count, new findings inventory, actual article coverage/practice/links, historical A25 sections, #210/#212 comparisons, cross-topic and Collections boundary, published BASE raw CI and final recommendation. No source changes, no new local Java/Gradle/JUnit, no fresh web source review, GUI/HTTP/anchor NOT RUN; no fresh read of all technical claims or all historical delivery decisions. Exact outgoing CI/raw and no drift before next substantive work. PR draft, Core NO-GO, C/CON HOLD.
