# C03b new findings
Frozen sequential.md blob b6cff948eb5f6156fe120717236e483d99f32035.
| ID | Severity | Requirement/locus | Deficit/evidence | Acceptance |
|---|---|---|---|---|
| C-C03-N02 | P1 | CS-12 DEPTH, L156–158 / G1 L60 | Correct general warning, but explicit backing array resizing structural per A ArrayList class; I L199–245 trim increments even without shrink, ensure only growth branch; cost distinction missing. Actual capacity1→100→1 iterator observations, same size. | 02 add short API vs I contrast, no-op/actual resize, copy old capacity vs size and best effort invalidation, no private reflection or universal CME. 04 reaccept. |
| C-C03-N03 | P2 | CS-16 PARTIAL, L160–162 / G1 L64 | Marker RandomAccess and linked Spliterator addressed, removeIf linked bulk, toArray/sort merely named. A List.toArray/sort, I ArrayList L1742–1775/1802–1818, own concrete probes. | 02 bounded note or actual link: default vs class removeIf, typed array reuse/allocation/terminator and runtime type; stable sort/comparability/optional set; no universal speedup from split. No full algorithms/JMH. May defer by 00. |
