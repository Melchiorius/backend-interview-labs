# Java Core Q — независимый повторный аудит после B/D

**Статус:** Q ACTIVE; Q00a завершён как инвентаризация, Q00 ещё не завершён; Q01–Q25 PENDING. Java Core NO-GO.  
**Source BASE:** [cba4f3e190f224b614d7f74136b153cbbde1ec44](https://github.com/Melchiorius/backend-interview-labs/commit/cba4f3e190f224b614d7f74136b153cbbde1ec44), tree 6000d1d8dc0128c7610bb86599d946ae0232fdd0.  
**Scope:** [Issue #412](https://github.com/Melchiorius/backend-interview-labs/issues/412), [00 authorization](https://github.com/Melchiorius/backend-interview-labs/issues/412#issuecomment-7297088592), [program #254](https://github.com/Melchiorius/backend-interview-labs/issues/254).  
**Branch:** audit/java-core-q-412, audit-only draft PR. HEAD checkpoint проверяется отдельным GitHub readback/комментарием (не включаем самоссылочный SHA в коммит).

## Артефакты и состояние

- [Q00-inventory.md](Q00-inventory.md) — actual structural verification, exact article blob/line count, original ledger counts and CI baseline.
- [Q00-source-blobs.tsv](Q00-source-blobs.tsv) — full481 source blobs path/mode/SHA/bytes.
- [Q00-package-map.tsv](Q00-package-map.tsv) — original45 DAG positions with historical link verification explicitly pending except last direct references, not updated source ledger.
- [Q00-plan.md](Q00-plan.md) — bounded stages Q00b–d/Q01–Q25, acceptance conditions and exact cursor.

499/499 historical accepted FIXED per final00, frozen2/497 unchanged. Independent Q counters:0/499 finding verdicts,0/925 requirement verdicts,0/375 mandatory assessed,0/41 full article substantive reviews,0/24 subject groups. Do not infer zero new findings. Q00a no new local execution or subject verdict.

**Next exact cursor:** Q00b.1, original CORE-TYPES.md L9–20 / TYPES-01–12 first, findings-A01 and requirements-A01 + owner map, verify original row identity on original source f04f1eb5ee3a400a988757414bcae09113bd885b; continue A02/A03 and A04–A08 before b.2. Then complete key joins, package final00/G4/G6 evidence and independence, runner/test/CI mapping. Q01 only after actual Q00 completion. No background continuation. No edits to existing repository documents/teaching code/status/main.
