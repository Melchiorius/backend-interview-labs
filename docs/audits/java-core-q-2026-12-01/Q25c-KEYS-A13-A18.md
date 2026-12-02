# Q25c — exact global key reconciliation A13–A18 COMPLETE / Q25 IN PROGRESS

04 / 2026-12-02. Frozen BASE `cba4f3e190f224b614d7f74136b153cbbde1ec44`, incoming audit HEAD `f9eb1a527e754b42fb9f401139d4e437233f2946`. Issue #412 / audit-only draft PR #413. [Incoming handoff](https://github.com/Melchiorius/backend-interview-labs/pull/413#issuecomment-7337523305). Continuation of Q25a/b, not a new subject audit or final content recommendation.

## 1. Entry gate

Fresh live main=BASE, PR #413 open/draft exact BASE/HEAD. Full untruncated recursive trees BASE481 and HEAD737 blobs, all481 original path/mode/SHA identical;256 audit-only additions, zero original drift or outside additions. [CI46828064655](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46828064655) completed/success exact incoming HEAD, job143277990167 34/34. Raw1177 split lines: L121 merge checkout, L123 git log -1 --format=%H, L124 full `b947d661ffc7c0b90e6eade8d613cf076c81df90`; direct commit GET confirms ordered parents [BASE,HEAD] and root 3b9b2d2826d8099cad2c83c5df2d1a7aac92bef4 == incoming HEAD root. L321 BUILD SUCCESSFUL, later marker evidence L978/993/1008/1023/1038/1053/1068. No fresh local Java execution.

## 2. Exact row and owner reconciliation

Own full reads of original requirements-A13..18.md and Q13..18 verdict TSVs pinned to BASE and incoming HEAD, canonical R0-12b-OWNERS-A13-A18.md (blob 12d8644e7e89f60de6edb3668f6b1c0dca64ebdf:165 non-blocker findings,139 mandatory rows) and A17 blocker from R0-12b-OWNERS-B-A01-A06.md. Programmatic keyed join of each requirement against original ledger and each finding against canonical map including blocker. Checks: original priority/verdict, mandatory membership from canonical owner map (including P1 ERROR), current Q verdict, finding severity, canonical owner of findings and mandatory requirements, no missing/duplicate/extra keys. All Q current_locus, own_evidence, historical_acceptance fields nonempty; independent second pass with corrected parser additionally checks TSV column count and global uniqueness within A13–18, and exact Q OK/BOUND mapping. This checks recorded evidence, not a fresh execution of that evidence. Preserve original Q manifest and exact line locator in new normalized maps. Same schema as Q25a/b. Nonmandatory owner labels in normalized column are derived stage family for DEPTH and Q/04 for OK/BOUND, not separately authoritative owner assignment; actual Q owner retained. Frozen historical disposition distinguished from final00 accepted FIXED and independent Q RESOLVED_PASS.

| Stage | Original rows | Historical OK | DEPTH | ERROR | BOUND | Q OK-equiv | Q BOUND | Mandatory OK | Historical findings | BLOCKER | P1 | P2 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| A13 | 36 | 7 | 23 | 2 | 4 | 32 | 4 | 17 | 30 | 0 | 26 | 4 |
| A14 | 51 | 10 | 34 | 2 | 5 | 46 | 5 | 30 | 37 | 0 | 31 | 6 |
| A15 | 42 | 9 | 27 | 0 | 6 | 36 | 6 | 17 | 22 | 0 | 18 | 4 |
| A16 | 48 | 10 | 31 | 0 | 7 | 41 | 7 | 21 | 24 | 0 | 20 | 4 |
| A17 | 54 | 15 | 32 | 0 | 7 | 47 | 7 | 25 | 26 | 1 | 21 | 4 |
| A18 | 56 | 12 | 33 | 4 | 7 | 49 | 7 | 29 | 27 | 0 | 23 | 4 |
| Total | 287 | 63 | 180 | 8 | 36 | 251 | 36 | 139 | 166 | 1 | 139 | 26 |

New [A13–A15 normalized join](Q25c-join-A13-A15.tsv) 218 rows and [A16–A18 normalized join](Q25c-join-A16-A18.tsv) 235 rows, total453. Both batches zero missing/duplicate/priority/verdict/mandatory/owner mismatches after parser correction. Every historical finding RESOLVED_PASS; all139 mandatory rows OK. 36 historical BOUND remain BOUND (not implemented). Subject reports and tests not repeated.

**Parser correction:** initial split on every vertical bar incorrectly treated escaped Markdown pipes in original question text as delimiters, affecting A16 S-04/PM-03, A17 C-16, A18 OP-10/OP-11. Exact original rows reread; replaced delimiter pattern with negative lookbehind for escaped pipes. Second full pass used corrected parser on all six original ledgers and canonical maps. All five formerly mismatching rows and all remaining rows matched, no ledger edits. This was an audit-parser flaw, not a repository finding.

Exact input blobs:
| Stage | Q manifest blob | Requirements ledger blob |
|---|---|---|
| A13 | e3d596734629804dfc561df39fa4e5afc05fa095 | 2ca7a93bf0febf9703ba2f88c1986d2f5056224c |
| A14 | 70afeec51824e1eb3f897485424d4f39d7930f94 | 96756aa5542524a8a0cdd4ad63d55952cdf2e58f |
| A15 | 077be19c8ef49bd143a5564a5e1dc1a46aaeb189 | e80935694ec1c0644f82b8146129ad4a1370f8a9 |
| A16 | 7935ae50a7f8beaa497ba15bbd7d4826d3841d04 | 63319d847445e72404b9270e09b38570e795d8d0 |
| A17 | c9ba4dc86892dc2e4a1d65d8616e304ebe95cd03 | 727f660aa4c4e8e3825ee6e1e07900f927470439 |
| A18 | 93230f3e1d8c0d865950b49d51524a4ec4dc6973 | 0e3763b814bcef1248e3a6099cd2466c72b40a55 |

## 3. Shared responsibility, mandatory errors and package cross-check

I-12 P0 DEPTH final owner D-A15b, prior contribution D-A15a explicitly retained in join_note; counted once. A17 B4b blocker severity is BLOCKER independent of original requirement priority; E-03 belongs to B4b and is mandatory DEPTH, not ERROR. All eight original ERROR rows remain mandatory including P1 ST-25 and SY-21. Canonical owners and Q OK confirmed individually:
| Original key suffix | Priority | Final owner |
|---|---|---|
| ST-03 | P0 | D-A13a |
| ST-25 | P1 | D-A13b |
| AR-14 | P0 | D-A14a |
| TX-09 | P0 | D-A14b |
| SY-10 | P0 | D-A18a |
| OP-06 | P0 | D-A18b |
| OP-10 | P0 | D-A18b |
| SY-21 | P1 | D-A18a |

Additional own second-pass aggregation of exact finding and mandatory-row owners compared against matching canonical R0-12b-FINAL-RECONCILIATION.md DAG entries for all12 packages in this subset:
| Package | Findings | Mandatory | ERROR subset |
|---|---:|---:|---:|
| D-A13a | 15 | 10 | 1 |
| D-A13b | 15 | 7 | 1 |
| D-A14a | 14 | 15 | 1 |
| D-A14b | 23 | 15 | 1 |
| D-A15a | 13 | 10 | 0 |
| D-A15b | 9 | 7 | 0 |
| D-A16a | 11 | 9 | 0 |
| D-A16b | 13 | 12 | 0 |
| D-A17 | 25 | 24 | 0 |
| B4b | 1 | 1 | 0 |
| D-A18a | 12 | 13 | 2 |
| D-A18b | 15 | 16 | 2 |
| Total | 166 | 139 | 8 |

Exact 12/12 package count match, no double count. This is not a new delivery-chain review. No new Q finding registered by this structural reconciliation. Earlier new Q P2 findings not dispositioned here.

## 4. Progress and next cursor

Q25a+b+c independent keyed reconciliation subtotal A01–A18:325/499 findings RESOLVED_PASS (7 BLOCKER/260 P1/58 P2),550/925 requirements assessed (471 OK-equivalent+79 BOUND),222/375 mandatory OK. Original 156 OK/299 DEPTH/16 ERROR/79 BOUND. This is sum of independently joined stage subsets; whole A01–A24 disjoint union and all45 package aggregate reconciliation pending. Subject totals Q01–Q24 remain499/499,925/925,375/375. No final Q25 recommendation or Core GO.

Next Q25d A19–A24, analogous fresh key joins against original requirements ledgers, R0-12b-OWNERS-A19-A24 and current Q19..24 manifests; account for differences in manifest schema (Q24 explicit kind/stable_key/priority/original_verdict/q_verdict/mandatory/owner/locus/evidence), preserve literal keys, parse escaped Markdown pipes correctly, canonical owner and original priorities/verdicts, all P1 ERROR mandatory. Then full disjoint union and per-owner/45-package count, new findings inventory, actual article coverage/practice/links, historical A25 sections, #210/#212 comparisons, cross-topic and Collections boundary, published BASE raw CI and final recommendation. No source changes, no new local Java/Gradle/JUnit, no fresh web source review, GUI/HTTP/anchor NOT RUN; no fresh read of all technical claims or all historical delivery decisions. Exact outgoing CI/raw and no drift before next substantive work. PR draft, Core NO-GO, C/CON HOLD.
