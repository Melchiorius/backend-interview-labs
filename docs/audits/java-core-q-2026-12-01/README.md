# Java Core Q — независимый повторный аудит после B/D

**Статус:** Q ACTIVE; Q00a/Q00b завершены; Q00c ACTIVE / positions1–6 B1/B2a/B2b/B2c/B3/B4a delivery chains verified; следующий курсор — B4b (DAG position 7). Q00d и Q01–Q25 PENDING. Java Core NO-GO.  
**Source BASE:** [cba4f3e190f224b614d7f74136b153cbbde1ec44](https://github.com/Melchiorius/backend-interview-labs/commit/cba4f3e190f224b614d7f74136b153cbbde1ec44), tree 6000d1d8dc0128c7610bb86599d946ae0232fdd0.  
**Scope:** [Issue #412](https://github.com/Melchiorius/backend-interview-labs/issues/412), [00 authorization](https://github.com/Melchiorius/backend-interview-labs/issues/412#issuecomment-7297088592), [program #254](https://github.com/Melchiorius/backend-interview-labs/issues/254).  
**Branch:** audit/java-core-q-412, audit-only draft PR. HEAD checkpoint проверяется отдельным GitHub readback/комментарием (не включаем самоссылочный SHA в коммит).

## Артефакты и состояние

- [Q00-inventory.md](Q00-inventory.md) — actual structural verification, exact article blob/line count, original ledger counts and CI baseline.
- [Q00-source-blobs.tsv](Q00-source-blobs.tsv) — full481 source blobs path/mode/SHA/bytes.
- [Q00-package-map.tsv](Q00-package-map.tsv) — original45 DAG positions; B1/B2a/B2b/B2c/B3/B4a delivery links reconciled, positions7–45 pending; not updated source ledger.
- [Q00-plan.md](Q00-plan.md) — bounded stages Q00b–d/Q01–Q25, acceptance conditions and exact cursor.
- [Q00c.1-B1.md](Q00c.1-B1.md) — B1 delivery chain and shared-row reconciliation; subsequent process-level G4 adjudication is recorded in Q00c.2.
- [Q00c.2-B2a.md](Q00c.2-B2a.md) — B1 coordination adjudication and B2a provenance/delivery chain, exact G2–G6/CI and current-snapshot continuity.
- [Q00c.3-B2b.md](Q00c.3-B2b.md) — B2b provenance/delivery chain, exact G2–G6/CI and current-snapshot continuity.
- [Q00c.4-B2c.md](Q00c.4-B2c.md) — B2c provenance/delivery chain, exact G2–G6/CI and current-snapshot continuity.
- [Q00c.5-B3.md](Q00c.5-B3.md) — B3 provenance/delivery chain, exact G2–G6/CI, G4 identity caveat and current-snapshot continuity.
- [Q00c.6-B4a.md](Q00c.6-B4a.md) — B4a provenance/delivery chain, exact G2–G6/CI, G4 identity caveat and current-snapshot continuity.
- [Q00b.4e-GLOBAL.md](Q00b.4e-GLOBAL.md) — global exact union across all six Q00b.4 checkpoints and 19 persisted maps.
- Q00b.4 partition reports: [4a A01–A06](Q00b.4a-A01-A06.md), [4b A07–A12](Q00b.4b-A07-A12.md), [4c1 A13–A15](Q00b.4c1-A13-A15.md), [4c2 A16–A18](Q00b.4c2-A16-A18.md), [4d1 A19–A21](Q00b.4d1-A19-A21.md), [4d2 A22–A24](Q00b.4d2-A22-A24.md).

499/499 historical accepted FIXED per final00; frozen R0 baseline remains 2 FIXED / 497 OPEN (separate status systems). Independent Q counters:0/499 finding verdicts,0/925 requirement verdicts,0/375 mandatory assessed,0/41 full article substantive reviews,0/24 subject groups. Do not infer zero new findings. Q00a no new local execution or subject verdict.

**Next exact cursor:** B1 / JC-A02-B01 delivery chain is reconciled in [Q00c.1-B1.md](Q00c.1-B1.md); [00 adjudication #7306084105](https://github.com/Melchiorius/backend-interview-labs/issues/412#issuecomment-7306084105) accepts its historical G4 at process level, without claiming distinct GitHub identities. B2a / JC-A05-B01 delivery chain and current published-content continuity are reconciled in [Q00c.2-B2a.md](Q00c.2-B2a.md). B2b / JC-A06-B01 delivery chain and current published-content continuity are reconciled in [Q00c.3-B2b.md](Q00c.3-B2b.md); G4 is recorded as process-level accepted by 00 at G5, without claiming distinct GitHub identities. B2c / JC-A09-B01 delivery chain and current published-content continuity are reconciled in [Q00c.4-B2c.md](Q00c.4-B2c.md); G4 is recorded as process-level accepted by 00 at G5, without claiming distinct GitHub identities. B3 / JC-A07-B01 delivery chain and current published-content continuity are reconciled in [Q00c.5-B3.md](Q00c.5-B3.md); G4 is recorded as process-level accepted by 00 at G5, without claiming distinct GitHub identities. D-A07 later separately fixed N05 and accepted the full CI-08 row; this is not a second B3 finding. B4a / JC-A10-B01 delivery chain and current published-content continuity are reconciled in [Q00c.6-B4a.md](Q00c.6-B4a.md); G4 is recorded as process-level accepted by 00 at G5, without claiming distinct GitHub identities. Historical B4a FIXED is bounded final-00 disposition only; the Q verdict for JC-A10-B01 and NF-12 remains NOT_ASSESSED. Q verdicts for B1, B2a, B2b, B2c and B3, plus shared CI-08, also remain NOT_ASSESSED; no subject Q PASS is implied. The next exact cursor is B4b, DAG position 7. Then 8–17,18–27,28–37,38–45. Continue Q00c, Q00d and only afterward Q01–Q25. Original teaching/source docs, code, tests, CI, old ledgers/owners, COVERAGE/CURRICULUM and main remain untouched.
