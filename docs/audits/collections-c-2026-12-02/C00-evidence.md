# C00 — исторический baseline и CI
BASE 77e6252d89b37c6aa42d275698c9846b4d787782. Main confirmed; only unrelated draft #259 open before creation. Open issues #254/#417 plus #259. Old source snapshot f04f1eb5ee3a400a988757414bcae09113bd885b: 36/36 profile paths/blob SHA/mode identical, neither additions nor deletions (previous independent tree comparison; size implied by identical blob). Current untruncated tree 923 entries /757 blobs.

## Verified history
Direct PR metadata retrieved (all seven merged):
| PR | role in history | reviewed HEAD | published merge |
|---|---|---|---|
| #221 | C1 | f25b76e0c27e691b5a3d0d8ec20a91bc3390c435 | 49c6d281005edac614d6d3a66f868f6132337b66 |
| #229 | C2 | 474357a2e206792dd4fb1a06cd1cd89fa027091b | 86b7e8d745351b041ed2d43bf2c252ed5237dc71 |
| #236 | C3 | 8e3eac88fa7e7e7aaf3b95374e5cea055b78faad | 5dbf84fc8d64c34412c87a04de572f0a3c7488ed |
| #243 | C4 | 53ddd7fc190cefccbd0b6a0cd134412f94019780 | b3f3dd8c43756ca8a9445e47d79bec181165f553 |
| #246 | old full audit CHANGES | 170df7b5c68ab7b03fdbcd749b955996ea1eb1c4 | 3fabdc0c3514370280707d9760be3877367db034 |
| #250 | remediation | f79c78c192533d6cb5a04c26dc2ae7adba1a7df6 | 009dd4d67b8ea9207aab534076d9931a4d529cd0 |
| #251 | historical G6 | 1e1db2d3401cbe2e8f77f76e6a8c7c376ecc28a5 | f04f1eb5ee3a400a988757414bcae09113bd885b |

[Old report](../COLLECTIONS_FINAL_COVERAGE_2026-11-24.md) L29–212 matrix, L215–237 B1/B2, L255–264 N1–10, L266–350 old runtime evidence, L351–381 history/normative limits. Historical matrix 119 OK/3 LINK/18 BOUND/3 DEPTH/1 PARTIAL; not new C verdicts. [G4 targeted #7130897952](https://github.com/Melchiorius/backend-interview-labs/pull/250#issuecomment-7130897952) read: B1/B2/N1–9/R1 accepted; N10 deferred. R1 pinned OpenJDK 890adb6410dab4606a4f26a942aed02fb2f55387 and previously observed [a,b]/[a,b]/[b,a], not universal contract; previous review explicitly NOT RUN fresh R1. [Old GO #7131098906](https://github.com/Melchiorius/backend-interview-labs/issues/213#issuecomment-7131098906) read: historical GO only. Detailed G1/G3/G4 and issues #245/#247/#248/#249/#250/#251 discussions to be read stage-wise; C00 did not exhaustively replay them.

## Actual current push CI
[46858704392](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46858704392), event push, exact BASE, completed/success; job143381940754 34/34. Raw 1246 split lines L94–108 checkout exact BASE, L302/L1191 BUILD SUCCESSFUL, L1049 I18N/SERIAL, L1070/1091/1112/1133 four Collections PASS markers 71/52/51/71, 2 isolated negatives each. Marker/count evidence only, not independent full raw fixture equality. Actual runner and negative reason checks at shared practice stages. No local rerun at C00. Prior historical results not reattributed. Fresh external evidence stage-wise, initial registry references OFF-API21/OFF-JLS21/OFF-DEVJAVA, OFF-JMH B; Q-BAELDUNG-COL/Q-IN28/Q-TEAMLEAD/Q-CHERNYSHOV etc C. No source frequency claim.
