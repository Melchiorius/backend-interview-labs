# Q25d — A19–A24 exact key join and global A01–A24 disjoint union COMPLETE / Q25 IN PROGRESS

04 / 2026-12-02. Frozen BASE `cba4f3e190f224b614d7f74136b153cbbde1ec44`, incoming audit HEAD `8c792782d62b93a0609b3cdc6d375c7646404be5`. Issue #412 / audit-only draft PR #413. [Incoming handoff](https://github.com/Melchiorius/backend-interview-labs/pull/413#issuecomment-7337746435). Continuation of Q25a–c; global key/owner reconciliation complete, not final Q25 technical recommendation.

## 1. Entry gate

Fresh live main=BASE, PR #413 open/draft exact BASE/HEAD. Full untruncated recursive trees BASE481 and HEAD740 blobs, all481 original path/mode/SHA identical;259 audit-only additions, zero original drift or outside additions. [CI46829581023](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46829581023) completed/success exact incoming HEAD, job143283019911 34/34. Raw1173 split lines: L121 merge checkout, L123 git log -1 --format=%H, L124 full `466772180d1c55dbd95ebe0930bf2b69e929b321`; direct commit GET confirms ordered parents [BASE,HEAD] and root faf7e4cdb7a9d76609a6d8b2cc9ab62afbc05378 == incoming HEAD root. L317 BUILD SUCCESSFUL, later marker evidence L974/989/1004/1019/1034/1049/1064. No fresh local Java execution.

## 2. Exact row and owner reconciliation A19–A24

Own full reads original requirements-A19..24.md and Q19..24 verdict TSVs pinned to BASE and incoming HEAD, canonical R0-12b-OWNERS-A19-A24.md blob63178160f75ce29de012a496c32c5b63f3646860:174 findings,153 mandatory rows. Programmatic join each requirement against original ledger and each finding against canonical map. Checks exact original priority/verdict, mandatory membership from canonical owner map (including P1 ERROR), current Q verdict, finding severity, canonical owner of findings and mandatory requirements, no missing/duplicate/extra keys, TSV column count, nonempty Q loci/evidence (Q19 historical acceptance field also nonempty; Q20–24 do not have that field). Preserve Q original manifest and exact line locator in new normalized maps. Same schema as Q25a–c. Nonmandatory owner labels derived from stage family for DEPTH and Q/04 for OK/BOUND, not separately authoritative; actual Q owner retained. Frozen historical disposition distinguished from final00 accepted FIXED/HIST_FIXED and independent Q RESOLVED_PASS. Q19 header historical_verdict/priority_or_severity/current_locus/own_evidence differs from Q20–24 original_verdict/priority/locus/evidence; explicit aliases. Corrected escaped-pipe-aware Markdown parser from Q25c used throughout. No additional key/owner normalization needed.

| Stage | Original rows | Historical OK | DEPTH | ERROR | BOUND | Q OK-equiv | Q BOUND | Mandatory OK | Historical findings | BLOCKER | P1 | P2 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| A19 | 49 | 16 | 25 | 0 | 8 | 41 | 8 | 18 | 22 | 0 | 18 | 4 |
| A20 | 53 | 13 | 30 | 2 | 8 | 45 | 8 | 22 | 27 | 0 | 23 | 4 |
| A21 | 53 | 15 | 28 | 2 | 8 | 45 | 8 | 18 | 25 | 0 | 21 | 4 |
| A22 | 61 | 14 | 38 | 1 | 8 | 53 | 8 | 29 | 32 | 0 | 28 | 4 |
| A23 | 82 | 29 | 41 | 3 | 9 | 73 | 9 | 34 | 32 | 0 | 28 | 4 |
| A24 | 77 | 22 | 45 | 1 | 9 | 68 | 9 | 32 | 36 | 0 | 32 | 4 |
| Total | 375 | 109 | 207 | 9 | 50 | 325 | 50 | 153 | 174 | 0 | 150 | 24 |

New [A19–A21 join](Q25d-join-A19-A21.tsv) 229 rows, [A22–A24 join](Q25d-join-A22-A24.tsv) 320 rows, total549. Zero missing/duplicate/metadata/owner/verdict/evidence-field mismatches. Every historical finding RESOLVED_PASS, all153 mandatory OK, 50 BOUND retained, not implemented. All nine original ERROR rows remain mandatory incl P1 DT-22, UT-32, UT-35; AN-05, RF-15, JM-17, CL-08, RG-21 and S-10 P0. S-10 distinct from G2 stdout marker S10. No new substantive finding established in structural join.

Exact input blobs:
| Stage | Q manifest blob | Requirements ledger blob |
|---|---|---|
| A19 | d2f5a53f5fe4c1b47438d9e74f420b7d579a9aa7 | 9493825efc257b03cad971f888fb5da71470f7a6 |
| A20 | 0faf561ba8271e101227a7afefdf870284419ade | a2bfec3cbadf194300b449ac493d01c5e780d106 |
| A21 | bf211893db4f389408705179ffed706c7ec56541 | 7758bc982e80245721642197e8d08d6fae5b201d |
| A22 | 4ddfb4328dfca55555f9c001147cdfd6043c6dd4 | aa7f56f068913f79be2d87249c81aae06060794a |
| A23 | 508f86a46cf0dd6e66ba38a500c89502f51a384b | 06ad3a45ecb3d715a15ef9a775ada68df399c408 |
| A24 | 6cf0130705419d1de6eee3723de8f644b9dbe66e | 45807e911a01bba6b8eac0a0995f57d667d404ab |

## 3. Global disjoint union and canonical package totals

Fresh read of all six previously committed normalized TSVs and newly created two blob objects by exact SHA (not a sum of reported numbers). Eight lengths61+91+118+152+218+235+229+320=1424; 1424 distinct canonical keys, 0 duplicates or wrong TSV column count. Partition by kind and canonical mandatory flag:
| Scope | Count |
|---|---:|
| Original requirements | 925 |
| Original OK / DEPTH / ERROR / BOUND | 265 / 506 / 25 / 129 |
| Q OK-equivalent / BOUND | 796 / 129 |
| Mandatory requirement OK | 375 |
| Mandatory DEPTH / ERROR | 350 / 25 |
| ERROR priority P0 / P1 / literal P0/P1 | 17 / 7 / 1 |
| Historical findings RESOLVED_PASS | 499 |
| BLOCKER / P1 / P2 | 7 / 410 / 82 |

Aggregate by exact canonical final owner for all findings and mandatory requirement rows; compare three counts per package to R0-12b-FINAL-RECONCILIATION.md all45 rows. [Per-package reconciliation](Q25d-package-counts.tsv) 45/45 MATCH for findings, mandatory and ERROR subset; no extra owner or missing package. This reuses the individually joined Q25a–d key records, not another reread of all925 questions and technical proofs. Source protected history, original ledger and Q manifests remain unchanged; shared prerequisite contributions counted once. Earlier normalization notes retained in prior reports. No claim different humans or new delivery chain review. The normalized union consists of the eight linked maps (no redundant monolithic copy). 499/925/375 independently rejoined; this is **not the final Q25 verdict**.

## 4. Remaining work / exact cursor

Q25a–d structural and keyed reconciliation complete. Subject Q01–Q24 results unchanged. Next Q25e: full new Q findings inventory across all Q01–Q24 reports and related manifests, distinguish actual new stable JC-Qxx-Bnn/Nnn from historical references and mention-only records, preserve exact severity/evidence/scope and unresolved P2 disposition (at minimum Q09-N01 and Q15-N01, do not assume exhaustive until scan). Reconcile actual content coverage by article/source SHA and practice manifests, report real vs marker-only CI/NOT RUN and original G1 coverage. Read remaining historical A25.1/A25.2 and #210/#212 comparisons, substantive cross-topic/Collections boundary and published BASE raw CI; final recommendation only after completed scope. No fresh local Java/Gradle/JUnit or external web source review, GUI/HTTP/anchor NOT RUN; not fresh reread of every technical proof or all historical delivery decisions. Verify exact outgoing CI/raw checkout parents/tree/no drift before next substantive work. PR draft, Core NO-GO, C/CON HOLD; no merge/ready/source edits.
