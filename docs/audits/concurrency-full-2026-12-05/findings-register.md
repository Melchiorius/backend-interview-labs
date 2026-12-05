# Сводный реестр замечаний A20 — frozen CON

Source `a6b18b1bd0f7b953dfee02f235b40c3da394262f`, actual input audit HEAD `d501a1e5a6f1a590543314b2e567faac9aa3b071`. [Summary](summary.md) · [Audit index](README.md) · [Issue #500](https://github.com/Melchiorius/backend-interview-labs/issues/500). All 68 stable IDs from actual index reconciled, no lost IDs, no new severity assignment. **3 P1 OPEN (incl deferred historical C4), 64 P2 OPEN (incl deferred historical BARRIER N1 and COVERAGE editorial), 1 deferred D01 not P2; zero BLOCKER recorded.** Severity is not G1 priority. One DEPTH TH-03 is mapped to P01, not fourth P1. Same mechanism may have multiple distinct loci/IDs; package grouping does not erase any. All proposed roles/fix/recheck criteria require decision00; 04 does not close or waive findings. Existing detailed reports are authoritative for precise original loci/affected rows and runtime boundaries. Latest A08.18 evidence supersedes analytic NOT RUN for N11/12/14 only.

## Индекс по ID (отдельный disposition 00 для каждого)

| ID | Status | Package | Proposed role and recheck | Evidence level |
|---|---|---|---|---|
| [CON-A00-N01](#con-a00-n01) | P2 OPEN | M4 mandatory recorded editorial | 06/00 →04 | exact frozen text |
| [CON-A01-N01](#con-a01-n01) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A01-N02](#con-a01-n02) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A01-P01](#con-a01-p01) | P1 OPEN | M1 mandatory depth | 02/05 →04 | direct SE21 + complete article/plan read |
| [CON-A01-P02](#con-a01-p02) | P1 OPEN | M2 mandatory diagnostics | 03 →04 | actual exact local witness + oracle mutant |
| [CON-A02-N01](#con-a02-n01) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A03-N01](#con-a03-n01) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A04-N01](#con-a04-n01) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A04-N02](#con-a04-n02) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A04-N03](#con-a04-n03) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A05-N01](#con-a05-n01) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A05-N02](#con-a05-n02) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A06-N01](#con-a06-n01) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A06-N02](#con-a06-n02) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A06-N03](#con-a06-n03) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A06-N04](#con-a06-n04) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A06-N05](#con-a06-n05) | P2 OPEN | R2 practice oracle | 03 →04 | static analytic coverage/failure path |
| [CON-A06-N06](#con-a06-n06) | P2 OPEN | R2 practice oracle | 03 →04 | actual controlled witness and/or frozen source |
| [CON-A08-N01](#con-a08-n01) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A08-N02](#con-a08-n02) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A08-N03](#con-a08-n03) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A08-N04](#con-a08-n04) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A08-N05](#con-a08-n05) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A08-N06](#con-a08-n06) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A08-N07](#con-a08-n07) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A08-N08](#con-a08-n08) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A08-N09](#con-a08-n09) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A08-N10](#con-a08-n10) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A08-N11](#con-a08-n11) | P2 OPEN | R2 practice oracle | 03 →04 | actual finite mutant survives / witness |
| [CON-A08-N12](#con-a08-n12) | P2 OPEN | R2 practice oracle | 03 →04 | actual finite mutant survives / witness |
| [CON-A08-N13](#con-a08-n13) | P2 OPEN | R2 practice oracle | 03 →04 | static analytic coverage/failure path |
| [CON-A08-N14](#con-a08-n14) | P2 OPEN | R2 practice oracle | 03 →04 | actual finite mutant survives / witness |
| [CON-A08-N15](#con-a08-n15) | P2 OPEN | R2 practice oracle | 03 →04 | static analytic coverage/failure path |
| [CON-A09-D01](#con-a09-d01) | DEFERRED (not P2) | D scope | 00; 01/02/03 only if authorized | actual contract/oracle; hypothetical broader scope |
| [CON-A09-N01](#con-a09-n01) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A09-N02](#con-a09-n02) | P2 OPEN | R1 causal diagnostic family | 03 →04 | actual selected local fragment/adapter witness; not original fixture failure |
| [CON-A10-N01](#con-a10-n01) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A10-N02](#con-a10-n02) | P2 OPEN | R1 causal diagnostic family | 03 →04 | actual selected local fragment/adapter witness; not original fixture failure |
| [CON-A11-N01](#con-a11-n01) | P2 OPEN | M4 mandatory recorded historical | 02/05 →04 | exact article + direct SE21; deferred by00 |
| [CON-A11-N02](#con-a11-n02) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A11-N03](#con-a11-n03) | P2 OPEN | R1 causal diagnostic family | 03 →04 | actual selected local fragment/adapter witness; not original fixture failure |
| [CON-A12-N01](#con-a12-n01) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A12-N02](#con-a12-n02) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A12-N03](#con-a12-n03) | P2 OPEN | R2 practice oracle | 03 →04 | actual controlled witness and/or frozen source |
| [CON-A12-N04](#con-a12-n04) | P2 OPEN | R1 causal diagnostic family | 03 →04 | actual selected local fragment/adapter witness; not original fixture failure |
| [CON-A13-N01](#con-a13-n01) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source + bounded independent local witness |
| [CON-A13-N02](#con-a13-n02) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A13-N03](#con-a13-n03) | P2 OPEN | R1 causal diagnostic family | 03 →04 | actual selected local fragment/adapter witness; not original fixture failure |
| [CON-A14-N01](#con-a14-n01) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A14-N02](#con-a14-n02) | P2 OPEN | R1 causal diagnostic family | 03 →04 | actual selected local fragment/adapter witness; not original fixture failure |
| [CON-A14-P01](#con-a14-p01) | P1 OPEN | M3 mandatory C4 | 03 →04 | actual frozen source / static admissible schedule |
| [CON-A15-N01](#con-a15-n01) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source + bounded independent local witness |
| [CON-A15-N02](#con-a15-n02) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A15-N03](#con-a15-n03) | P2 OPEN | R1 causal diagnostic family | 03 →04 | actual selected local fragment/adapter witness; not original fixture failure |
| [CON-A16-N01](#con-a16-n01) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source + bounded independent local witness |
| [CON-A16-N02](#con-a16-n02) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A16-N03](#con-a16-n03) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A16-N04](#con-a16-n04) | P2 OPEN | R1 causal diagnostic family | 03 →04 | actual selected local fragment/adapter witness; not original fixture failure |
| [CON-A17-N01](#con-a17-n01) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source + bounded independent local witness |
| [CON-A17-N02](#con-a17-n02) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A17-N03](#con-a17-n03) | P2 OPEN | R1 causal diagnostic family | 03 →04 | actual selected local fragment/adapter witness; not original fixture failure |
| [CON-A18-N01](#con-a18-n01) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A18-N02](#con-a18-n02) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A18-N03](#con-a18-n03) | P2 OPEN | R3 navigation/editorial | 05/02 →04 | static exact article/path/version/trace |
| [CON-A18-N04](#con-a18-n04) | P2 OPEN | R1 causal diagnostic family | 03 →04 | actual selected local fragment/adapter witness; not original fixture failure |
| [CON-A19-N01](#con-a19-n01) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A19-N02](#con-a19-n02) | P2 OPEN | R4 theory/precision | 02/05 →04 | direct contract/source or analytic exact locus; see detailed report |
| [CON-A19-N03](#con-a19-n03) | P2 OPEN | R1 causal diagnostic family | 03 →04 | actual selected local fragment/adapter witness; not original fixture failure |

## Evidence, impact and proposed fix/recheck by ID

### CON-A00-N01

**P2 OPEN; M4 mandatory recorded editorial; 06/00 →04.** exact frozen text.

docs/COVERAGE.md L3 literal CON-TLOCAL CON-VIRTUAL (missing comma); L72 lists them separately; CURRICULUM contains 19 IDs. Nonblocking editorial, not missing coverage. Add separator only, preserve distinct IDs/status and dated history; 06/00 verify. [A00](A00.md) and A20 direct frozen reread.

### CON-A01-N01

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

threads.md L23/L218/L415/L468: stale future references to already published VIRTUAL/FAILURES/FUTURE/JMM/RACE. Reader path missing, not mechanism error. Correct tense and meaningful direct links, preserve historical G1. [A01.9](A01.9.md).

### CON-A01-N02

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

threads.md L252 join-cycle example needs independent retained application monitor m != worker; platform join releases receiver monitor while waiting (pinned implementation in A01.3). Clarify actual dependency without generalizing platform implementation to VT. Related TH34/37, MONITOR N01, not one erased locus. [A01.9](A01.9.md).

### CON-A01-P01

**P1 OPEN; M1 mandatory depth; 02/05 →04.** direct SE21 + complete article/plan read.

TH-03 P0 DEPTH, G1 L42; threads.md L25–31/83–94/129/201–206, whole L1–488 does not explain factory contract; direct SE21 Thread.Builder/ThreadFactory verified A01.2/5, existing R01 builder check is not factory. Add independent self-contained factory creation of unstarted Thread vs separate start/scheduling, builder.factory/newThread example, general ThreadFactory null when rejecting creation, platform/VT choice scoped; compile and independently recheck TH-03. [A01.9](A01.9.md). Mandatory correction/refutation before GO.

### CON-A01-P02

**P1 OPEN; M2 mandatory diagnostics; 03 →04.** actual exact local witness + oracle mutant.

ThreadLifecycleProbe.java L63–68/87–91/390–401 esp L399; actual same child Throwable is both primary cause and suppressed cause, reproduced 3/3, both B1 mutations corroborate. Diagnostic-only dedup mutant rejected by existing incorrect oracle, separate genuine secondary control 3/3. Primary retained, no baseline false PASS of child failure. Correct delivered-error accounting AND R06 oracle (no redundant secondary when already delivered); distinct independent failure once, retain actual Permit cleanup/termination and flag controls, independently recheck full script and B1 controls. [A01.6](A01.6.md), [A01.8](A01.8.md), [A01.9](A01.9.md). Mandatory P1.

### CON-A02-N01

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

race-conditions.md L305 stale future CON-LOCK, L362 unlinked CON-ATOM, L410 unlinked CON-FAILURES; correct current navigation and relevant backlinks, technical claims intact. [A02.10](A02.10.md).

### CON-A03-N01

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

java-memory-model.md L90 stale future CON-MONITOR despite actual published wait/notify/guarded suspension and backlink; L469 unlinked published LOCK/ATOM/EXEC/FUTURE/VIRTUAL/FAILURES. Correct wording/direct relevant links, keep JMM scope and historical G1. [A03.12](A03.12.md), [A06.21](A06.21.md).

### CON-A04-N01

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

monitors.md L364 MO32 BOUND: join-cycle requires separate retained guard m != worker, pinned platform join receiver wait proof. Clarify actual dependency; related but different source locus A01-N02. [A04.7](A04.7.md).

### CON-A04-N02

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

monitors.md L384 describes historical Future.get/executor close as current linked BoundedBlockingQueueTest; actual frozen hardened Thread/latch/join Scope and T01–04/H01–06 (A04.7, A13.2). Update current article or pin historical version; no actual lab defect or historical plan rewrite. Related distinct locus A06-N03. [A04.7](A04.7.md), [A13.2](A13.2.md).

### CON-A04-N03

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

— MONITOR L161/305/364/396 unlinked existing LOCK/FAILURES/ATOM/RWLOCK/QUEUE/VIRTUAL; add correct current local navigation, preserve historical G1 and technical scope. [A04.8](A04.8.md), proposed 05/02, 00 disposition.

### CON-A05-N01

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

volatile.md L244/311 unlinked published CON-ATOM and CON-LOCK; both backlink L3 in current articles. Correct current navigation, preserve historical scope; related VO20/36/38, no verdict downgrade. [A05.5](A05.5.md), [A05.8](A05.8.md).

### CON-A05-N02

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

volatile.md L317 and analogous JMM JG15 L449 omit contributing-positive-count/ corresponding successful await premise of CountDownLatch publication. VO37 BOUND. Zero-count no-op counterexample per Java21 API; JMM L130 and LATCH L102 already correctly scope. Clarify both abbreviated loci, distinguish extra harness HB; no new runner, no separate duplicate JMM ID. [A05.8](A05.8.md), [A10.1](A10.1.md), A20 targeted reread.

### CON-A06-N01

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

— locks.md L13 mentions published CON-RWLOCK without a relative link; actual read-write-locks.md blob 44e644fa5f81c75dbc8955c74524315d8fbbb314 backlink L3. Navigation only; LK01/47 scope unchanged, extend same finding for further current-topic omissions as substantiated. Proposed 05/02, 00 disposition. [A06.1](A06.1.md).

extension (A06.9): locks.md L368 names already published CON-FAILURES without link; actual failures.md blob c0b169d9d9755a55946b6538f07a9411cfe60a7a L1–5 with LOCK backlink. Add meaningful relative link along with L13 RWLOCK; no new finding ID or change of severity. [A06.9](A06.9.md).

extension (A06.10): L380 unlinked current CON-RWLOCK/CON-ATOM/CON-PARK/CON-VIRTUAL, actual targets read-write-locks.md/atomics.md/lock-support.md/virtual-threads.md with LOCK backlinks. Link four topics; optional direct ATOM link in RMW row L377 alongside existing RACE. AQS detailed scope still deferred; do not imply PARK covers entire AQS. No new ID/severity. [A06.10](A06.10.md).

final navigation (A06.21): 53/53 relative occurrences/25 unique across plan/article/README resolved in complete frozen tree; all18 other CON articles checked,27 backlinks from10. Known L13/368/380 omissions confirmed, no new ID.

[A06.1](A06.1.md), [A06.9](A06.9.md), [A06.10](A06.10.md), [A06.21](A06.21.md)

### CON-A06-N02

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

— locks.md L192–195 / LK25–26 BOUND: Java21 Condition interface wording on timed boolean vs actual pinned jdk-21+35 ConditionObject L1786–1813/1829–1858 returns !cancelled after reacquire; awaitNanos L1761–1769 computes remaining after reacquire. Signal may win before deadline but actual return occur after it, with boolean true and comparable awaitNanos estimate nonpositive. Article correctly quotes API and warns predicate/reacquisition limits, but concrete RL table needs explicit A vs I caveat, separate elapsed-budget check where required. No runtime reproduction or existing runner defect established. Proposed 02/05; 00 disposition. [A06.6](A06.6.md).

impact check (A06.8): actual TimedMessage L290–303 independently recomputes elapsed budget, ignores awaitNanos estimate and never uses boolean Condition waits. No concrete misuse in this example; LK34 OK, LK25/26 remain BOUND and N02 OPEN, R05 actual runner still pending.

final R05 impact: actual L432/413 use awaitNanos, ignore estimate and recompute from scenario/common local start; no practical timed boolean misuse in R04/R05/TimedMessage. N02 OPEN as theory wording only. [A06.17](A06.17.md).

### CON-A06-N03

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

— locks.md L255 describes linked current BoundedBlockingQueueTest as timed Future.get/executor.close; actual frozen test blob 67e353310ae8cd2123ec14959b397e63dec319df 454 LF, no Future/Executor references, Thread/CountDownLatch and bounded join/Scope.close L64–114, T02/T03 L173–230. Same legacy-description mechanism as CON-A04-N02 at monitors.md L384, distinct article locus; reconcile together A20, no reopening/remediation of legacy tests. Preserve checkpoint-not-wait-membership and cleanup bounds with accurate current description. Proposed 05/02; 00 disposition. [A06.7](A06.7.md).

### CON-A06-N04

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

— LK44 P1 row BOUND, locks.md L124/160/185–195: actual article states Lock optional ongoing acquisition interrupt, newCondition UOE and Condition special ownership/order, scopes tables to ReentrantLock and lists concrete null cases, but lacks explicit A-C L65–68 qualification that different waiting forms may have different ordering/other guarantees and ongoing suspension interruption need not be supported; general A-L L33/A-C L62 null unless otherwise noted not stated. Add short interface boundary with documentation obligation and general null rule; no arbitrary fake implementation runner. Concrete RL contracts unaffected; proposed02/05; 00 disposition. [A06.10](A06.10.md).

### CON-A06-N05

**P2 OPEN; R2 practice oracle; 03 →04.** static analytic coverage/failure path.

— practice coverage: G1 CON-LOCK §5 harness acceptance explicitly asks for a child failure after acquisition with its own finally releasing; LockProbe.java L177–198 catches guarded sentinel inside R01 worker, whereas failureControl L476–509 throws sentinel from unguarded child L493 and tests Scope failure identity/cleanup. Existing independent components and six controls valuable, but no combined guarded escaping child failure + owner release oracle in these controls. 00 accepted controls at #7391851197 without explicit cancellation of G1 combined criterion; historical G4 #7393551008 tested combined primary/secondary/late interrupt, not this guarded path. Proposed 03/04 with 00 disposition: bounded isolated guard acquisition, sentinel escapes after own finally, confirmed child termination and exact cause/suppression, controller bounded reacquire or uncontended ownership verification, no foreign unlock; retain stable five stdout lines. No proven lock leak, no new theory BOUND, no execution or remediation. [A06.12](A06.12.md).

clarification (A06.13): R01 L177–185 same-sentinel identity/depth checks occur only in catch; literal throw is present in actual source, so no current missing exception established. For correction/control sensitivity explicitly reject normal completion if expected sentinel were absent (analytical removal of throw would bypass catch, no mutation run). Combine with guarded escaping child failure criterion above; no new finding ID/severity/theory verdict. [A06.13](A06.13.md).

final R-group equivalent check: R05 expected IE caught internally; no deliberate guarded escaping sentinel + cause/termination/reacquire oracle, same for R02–04. N05 OPEN P2 practice coverage, no lock leak demonstrated; no new ID. [A06.17](A06.17.md).

### CON-A06-N06

**P2 OPEN; R2 practice oracle; 03 →04.** actual controlled witness and/or frozen source.

— G1 L125 explicitly requires ownedWait preinterrupt policy; LockProbe.java L402–416 condition/deadline-first with no unconditional status check, true or expired false without await leaves pending flag, false with positive remainder invoking awaitNanos gives IE/clear (valid associated RL/no second request); interruptible outer take may fail before helper entry. README L21–25/article L392/402 omit explicit branch-sensitive policy, general TimedMessage L311 not same helper. G2/G4 R05 and accepted G1 scope no explicit waiver identified. Document helper contract, distinguish outer acquire, no unconditional IE claim; R01 already covers target await preinterrupt, no mandatory new runner or fixture. Proposed03/05, 00 disposition. No runtime bug or new theory verdict. [A06.17](A06.17.md).

### CON-A08-N01

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

— read-write-locks.md L88–92/G1 L40/121, RW03 BOUND: correct write→read API guarantee, explicit payload HB graph and no-required-extra-effects for reentrant actions absent in section, LOCK L53 linked caveat. Add same-pair full release→successful acquisition graph x67/no other writers, failed/reentrant qualification; no new runner, proposed02/05, 00 disposition. [A08.1](A08.1.md).

### CON-A08-N02

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

— read-write-locks.md L270–273/G1 L79, RW42 BOUND: protected getOwner lacks explicit non-owner best-effort/null-with-pending-acquirers qualification; queue estimates/order and monitoring caveat correct. Add owner qualification and optionally direct LOCK L148–150 diagnostic link; no subclass runner, proposed02/05, 00 disposition. [A08.5](A08.5.md).

### CON-A08-N03

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

— read-write-locks.md L283–284/G1 L53/125,RW16 BOUND: correct Java21 WriteLock documentation warning but categorical mixed-hold mechanism needs explicit A/I distinction; actual local javap full-state release, not a runtime test or pinned source proof. Advise W-only await, no guaranteed retained global R or inevitable deadlock, no new runner, proposed02/05, 00 disposition. [A08.6](A08.6.md).

### CON-A08-N04

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

— read-write-locks.md L323/455/G1 L80,RW43 BOUND: stamp-less recovery caveat correct, explicit one-R-hold release cardinality and boolean result missing. Clarify tryUnlockRead releases only one R if held, not all, no controller/ordinary cleanup; no new runner, proposed02/05, 00 disposition. [A08.8](A08.8.md).

### CON-A08-N05

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

— read-write-locks.md L394–398/G1 L61,RW24 BOUND: correct copy-before-validate rule but existing late-read trace places both reads after writer, does not exhibit mixed pair. Add validate true→read x67→W writes66,1→read y1, invalid67,1; no new runner, proposed02/05, 00 disposition. [A08.9](A08.9.md).

### CON-A08-N06

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

— read-write-locks.md L449/G1 L72,RW35 BOUND: after R→O only converted hold released, O no hold; another R can remain and exclude W, contrary to local unqualified wording that lock is no longer held. L431 correctly states cardinality, preserve it. Analytic two-R witness only, no runner defect or new runner; proposed02/05, 00 disposition. [A08.12](A08.12.md).

### CON-A08-N07

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

— read-write-locks.md L463/G1 L76,RW39 BOUND: table groups explicit Condition need with synchronized/ReentrantLock without distinguishing monitor wait/notify vs actual Lock.newCondition (incl multiple wait sets). Clarify choices; RRWL W also supports Condition L279–287; context not categorical exclusion. Primary Java21 Condition L13–18/60, LOCK L159–171. No new runner, proposed02/05, 00 disposition. [A08.13](A08.13.md).

### CON-A08-N08

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

— trace precision L309/386/451/518/532–533/552–557: align §3.2 I07/I13, RW29/43/44 §3.2/5.3, RW24 I08/I09 and I11/I13 relationship; bound R coverage RW11–13/16–17/21/24 to actual calls, no contention/await/timed Stamped/mixed-pair proof. ID/P unchanged, no runner expansion, proposed05/02, 00 disposition. [A08.14](A08.14.md).

### CON-A08-N09

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

— E03 L565 groups AtomicReference with AtomicStampedReference as having stamp; only latter has explicit int tag, former may encode version in referent. Actual ATOM L130–132/249–257 and Java21 API, preserve L321 capability distinction, no new theory verdict. Proposed02/05, 00 disposition. [A08.14](A08.14.md).

### CON-A08-N10

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

— L480 links practice to historical G1, L486/593 author-stage evidence language persists after published G6; clarify historical boundary, point actual README/COVERAGE/current bounded evidence, not false local PASS or new G4. Proposed05/02, 00 disposition. [A08.14](A08.14.md).

### CON-A08-N11

**P2 OPEN; R2 practice oracle; 03 →04.** actual finite mutant survives / witness.

— ReadWriteProbe.java L126–137/G1 L108/151: expected sentinel identity+depth0 oracle ignores suppressed cleanup errors; analytic finite mutant early explicit W unlock before sentinel, close IMSE suppressed and checks pass. Baseline not shown failing, mutant NOT RUN; require no suppressed in successful sentinel fixture, report unexpected cleanup error, proposed03/00 disposition. [A08.15](A08.15.md).

 Latest A08.18: actual finite mutant early explicit unlock survived 3/3; diagnostic suppressed IMSE witnessed 3/3. Earlier NOT RUN superseded. [A08.18](A08.18.md), [A08.22](A08.22.md).

### CON-A08-N12

**P2 OPEN; R2 practice oracle; 03 →04.** actual finite mutant survives / witness.

— ReadWriteProbe.java L268–293/344–373/G1 L112: correct baseline helper, single-thread value/final count oracle cannot distinguish always-R or omitted R in fallback; analytic finite mutants NOT RUN. Add bounded route/held-state observation outside speculative section, same helper, no new workers; proposed03/00 disposition. [A08.16](A08.16.md).

 Latest A08.18: always-R and missing-R mutants each survived 3/3 (6 runs), not failing baseline. [A08.18](A08.18.md), [A08.22](A08.22.md).

### CON-A08-N13

**P2 OPEN; R2 practice oracle; 03 →04.** static analytic coverage/failure path.

— ReadWriteProbe.java L383–386/G1 L151: chained expected-zero R/W tries discard hypothetical nonzero stamps and short-circuit; baseline valid W implies zero, failure-path accounting only. Capture and account actual successful stamp before assertion, preserve original W cleanup and independent errors; no invalid stamp or blocking upgrade experiment; proposed03/00 disposition. [A08.16](A08.16.md).

 Extension A08.17: same chained stale-O conversion zero checks at L537–540 discard hypothetical nonzero returned W/R stamp. Analytic only. [A08.17](A08.17.md), [A08.22](A08.22.md).

### CON-A08-N14

**P2 OPEN; R2 practice oracle; 03 →04.** actual finite mutant survives / witness.

— ReadWriteProbe.java L469–513/542–583: isolated conversion fixtures miss independent post-close clear-state checks; analytic O→W mislabel as OPTIMISTIC just before close leaves W and no oracle detects it; baseline valid, mutant NOT RUN. Add controlled held/final-state assertions; proposed03/00 disposition. [A08.17](A08.17.md).

 Latest A08.18: mislabel O→W mutant survived 3/3; residual W witnessed 3/3. Earlier NOT RUN superseded. [A08.18](A08.18.md), [A08.22](A08.22.md).

### CON-A08-N15

**P2 OPEN; R2 practice oracle; 03 →04.** static analytic coverage/failure path.

— ReadWriteProbe.java L425–437/549/564–565/G1 L151: explicit unlock error leaves same lease tracked, automatic close retries same invalid capability, duplicate cleanup attempt; analytic only, baseline not shown failing. Retire attempted cleanup before unlock or terminal FAILED state, propagate primary/independent errors without false recovery; proposed03/00 disposition. [A08.17](A08.17.md).

 Confirmed analytic only in [A08.22](A08.22.md); do not claim invalid-capability runtime.

### CON-A09-D01

**DEFERRED (not P2); D scope; 00; 01/02/03 only if authorized.** actual contract/oracle; hypothetical broader scope.

deferred (prior G4 N2) — T130/137–139/156–170 assumes direct synchronous caller thread identity; if broader delegated synchronous-return architecture in scope, revise public contract/oracle together. Not new P2 or current reference defect; 00 disposition. [A09.2](A09.2.md).

### CON-A09-N01

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

(carried prior G4 N1, extended) — semaphore.md L292/313/343/345, exercise README L16: historical planned integration and future-topic wording despite published revisions/topics. Update current links/tense, preserve historical G1, no runtime claim; proposed05/02, 00 disposition. [A09.1](A09.1.md). Prior G4 N2 now D01 deferred scope clarification (direct synchronous caller identity), not new defect; see A09.2.

### CON-A09-N02

**P2 OPEN; R1 causal diagnostic family; 03 →04.** actual selected local fragment/adapter witness; not original fixture failure.

— actual LimitedServiceTest.java L237–249/317–320/331–336: cleanup-induced worker IE reported as independent secondary worker failure; primary preserved, termination confirmed. Selected exact-region FNV/length-checked local witness3/3, not baseline JUnit failure. Distinguish deliberate abort cancellation vs genuine independent worker defect without suppressing arbitrary IE; proposed03/00 disposition. SEM33 BOUND. [A09.2](A09.2.md).

### CON-A10-N01

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

— countdown-latch.md L246–251/284: Future, CyclicBarrier, Phaser already published at frozen BASE, stale «будущие темы»; add relevant links to futures.md/barriers.md and distinguish out-of-scope detail from missing articles, preserve historical G1. Reader navigation, no mechanism error, proposed05/02/00 disposition. [A10.1](A10.1.md).

### CON-A10-N02

**P2 OPEN; R1 causal diagnostic family; 03 →04.** actual selected local fragment/adapter witness; not original fixture failure.

— LatchProbe.java L21–23/25–33/49–52/75–102 (CL30 BOUND): deliberately requested cleanup interrupt of a registered peer waiting on an unopened non-permission counter is stored and reported as child failure; actual bounded witness3/3, primary preserved, suppressed cause IE, actual termination confirmed, no false green. Distinguish expected cleanup cancellation from independent failure with explicit request/actor provenance, do not globally discard IE, preserve primary, unexpected/independent secondary and late interrupt checks. Proposed03, 00 disposition. [A10.2](A10.2.md).

### CON-A11-N01

**P2 OPEN; M4 mandatory recorded historical; 02/05 →04.** exact article + direct SE21; deferred by00.

/ historical BARRIER N1 deferred by00 (not new defect count): article L217 «Повторный вызов не нужен для восстановления» lacks explicit idempotence. SE21 Phaser.forceTermination L372 guarantees already terminated no effect; L223/258 already rule out reuse. Exact old [G4](https://github.com/Melchiorius/backend-interview-labs/pull/466#issuecomment-7411907903), [00 G5 disposition](https://github.com/Melchiorius/backend-interview-labs/pull/466#issuecomment-7411977468), direct source and independent local witness3/3. BR31 BOUND; preserve mandatory A20/00 disposition, no correction now. [A11.1](A11.1.md).

[A11.1](A11.1.md), [A11.2](A11.2.md), [00 historical](https://github.com/Melchiorius/backend-interview-labs/pull/467#issuecomment-7411977468)

### CON-A11-N02

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

— barriers.md L275–277 and L262: Future and other CON topics called future/left unlinked despite frozen 19/19 published, including futures.md/fork-join.md/lock-support.md and other actual topics. Fix current navigation and distinguish detail out-of-scope from not implemented; preserve historical G1. Reader navigation only. [A11.1](A11.1.md).

### CON-A11-N03

**P2 OPEN; R1 causal diagnostic family; 03 →04.** actual selected local fragment/adapter witness; not original fixture failure.

— BarrierProbe.java L25–37/54–58/81–109 (BR43 BOUND): expected teardown interrupt of a peer awaiting an unopened non-permission counter is captured and reported as an independent child failure; message controller interrupted can misattribute worker. Local witness3/3 on actual L1–111 fragment (length/FNV matched, wrapper closing brace and independent adapter), primary preserved, exactly one suppressed IE cause, counter1, termination confirmed. Baseline CI success, not lost primary or false green. Explicit per-actor cancellation provenance, distinguish independent errors, preserve confirmed termination/late interrupt, no blanket IE suppression. Same class A09-N02/A10-N02, separate artifact; proposed03/00 disposition. [A11.2](A11.2.md).

### CON-A12-N01

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

— lock-support.md L57: comparison with historical suspend/resume race should explicitly say Java SE21 Thread.suspend/resume already unconditionally throw UnsupportedOperationException (direct Thread L903–924); historical comparison correct, no live alternative claim/executable defect, PK09 OK. Clarify historical semantics without runnable deprecated methods. [A12.1](A12.1.md).

### CON-A12-N02

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

— lock-support.md L5/296/325: direct Queue/Future/Virtual/other already implemented reader navigation absent, final «не начинаем» is historical scope language. Link relevant existing sections and distinguish detail out-of-scope from unpublished material. Preserve historical G1, proposed05/02/00 disposition. [A12.1](A12.1.md).

### CON-A12-N03

**P2 OPEN; R2 practice oracle; 03 →04.** actual controlled witness and/or frozen source.

— article L303/README R02, actual ParkProbe.java L221–228/247–254: controller unpark before its await(falseAck) does not order worker falseAck.countDown after that unpark; a 50ms slice or arbitrary return may yield earlier falseAck. Clarify exact two independent facts (false-state signal and post-park false recheck before payload), no inference of temporal signal→ack or cause; bounded independent adapter actual guarded fragment witness3/3, not baseline failure. PK08/19 OK, existing HB and checks adequate. [A12.2](A12.2.md).

### CON-A12-N04

**P2 OPEN; R1 causal diagnostic family; 03 →04.** actual selected local fragment/adapter witness; not original fixture failure.

— ParkProbe.java L22–34/50–54/78–113 (PK42 BOUND): generic Scope diagnostic boundary reproduced3/3 only with additional synthetic prерываемый participant waiting on non-permission counter, not a current PARK scenario failure. Existing guarded/staged R04/H03/H06 correctly report ABORT/CANCELLED, H05 catches IE before independent sentinel. Primary preserved, one suppressed IE cause, counter1, termination confirmed. Same generic helper class A09-N02/A10-N02/A11-N03; A20 consolidate, explicit cancellation/actor provenance, no blanket IE suppression, preserve genuine independent failures and termination. [A12.2](A12.2.md).

### CON-A13-N01

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source + bounded independent local witness.

— blocking-queues.md L17/89/101: explicitly contrast inherited element() with remove() for specialized queues: SQ element() throws NSEE (peek null even if possible handoff); DQ element() can return future head, remove() throws absent expired head. Existing generic inspection table and specific peek/poll examples correct; pedagogical explicit nuance BQ06, no mechanism ERROR. Direct AbstractQueue/DelayQueue/SQ API and bounded local isolated witness3/3. [A13.1](A13.1.md).

### CON-A13-N02

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

— blocking-queues.md L252/316/324–328/370: now-published executors.md/futures.md/failures.md relevant to starvation, Future.get/cancel and cleanup but not directly linked at these loci. Current text correctly limits detailed scope, no claim of unpublished topics; add current reader navigation, preserve historical G1. [A13.1](A13.1.md).

### CON-A13-N03

**P2 OPEN; R1 causal diagnostic family; 03 →04.** actual selected local fragment/adapter witness; not original fixture failure.

— both actual helper copies: BlockingQueueProbe.java L27–39/55–59/83–109/139–143/256–299 and BoundedBlockingQueueTest.java L23–36/52–56/80–106/136–140/179–195/217–228. Scope/Child/check/permission/active code equal after normalizing private and removing JUnit daemon line (runner L16–143 vs test L12–140). Expected teardown interrupt on normal unhandled offer/poll/put/take or abort precheck can appear as independent child failure, actor diagnostic may say controller for worker. H03/H06 explicitly catch expected IE, H05 genuine sentinel and failedBatch permission abort correctly distinguish. Static possible exceptional-path diagnostic, not new reproduced baseline failure; previous A09–A12 witnesses separate artifacts. BQ50 BOUND. Preserve primary, distinct failures, status and termination; distinguish actor/cancellation provenance, no blanket IE suppression, A20 consolidate. [A13.2](A13.2.md).

### CON-A14-N01

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

— executors.md L7/248/326/387 still describes FUTURE/FORKJOIN/TLOCAL/VIRTUAL/FAILURES as separate future publications/no fictitious links despite all published on frozen BASE; link relevant existing articles and retain scope limits. No implementation/content change now. [A14.1](A14.1.md).

### CON-A14-N02

**P2 OPEN; R1 causal diagnostic family; 03 →04.** actual selected local fragment/adapter witness; not original fixture failure.

— both actual helper copies ExecutorProbe.java L121–124/281–283 vs SynchronizedCounterTest.java L123–126/283–285, generic filter `error instanceof InterruptedException && aborted` suppresses every IE caught after abort, not just causally expected cancellation. Local exact submit/Failures/Task/active fragments + independent adapter3/3 reproduce actual earlier independent IE, distinct later teardown IE, cancelled handle, original task.failure identity retained but no unreported entry, actual worker TERMINATED. Not full runner/Scope or baseline R/H/T failure; H05 non-IE and H06 expected IE work. EX53 BOUND. Inverse of A09–A13 generic diagnostic family: distinguish cancellation/actor/independent failure by explicit provenance, neither report all teardown IEs as errors nor suppress all IEs after abort. Preserve known primary, actual termination and independent secondary; consolidate A20, proposed03/00. [A14.2](A14.2.md).

### CON-A14-P01

**P1 OPEN; M3 mandatory C4; 03 →04.** actual frozen source / static admissible schedule.

/ mandatory historical EXEC F03/C4 DEFERRED per00 — actual frozen ConcurrentCollectionsProbe.java blob8f898569057dd2b26bb908dc7bd997c72c1c29ea L92–116/126–152/168–190 reread independently; release start before cancel/explicit abort, one awaitTermination may propagate IE without termination confirmation or retry, late pending status untested. N8 synchronous injected diagnostics preserve primary/suppression, not actual live-worker cleanup. Static admissible risk (not reproduced hang/actual nontermination, no unbounded close), preserve historical COL bounded FINAL GO; no automatic reopening/repair. Exact historical decision [00 #7421148610](https://github.com/Melchiorius/backend-interview-labs/issues/476#issuecomment-7421148610) and COVERAGE L139–153, A02.9 evidence confirmed. Separate scoped disposition by00 at A20/final; criteria abort before permission/cancel, settle actual handles, continue independent bounded phases under shared cleanup budget, verify actual termination, late interrupt/primary/secondary, real isolated controls. No new historical defect ID. [A14.1](A14.1.md).

 A20 direct reread same blob L92–116/126–152/168–190. Keep historical COL bounded GO; correction separately authorized, do not reopen COL. Concrete criteria: abort before releasing start permission; own actual registered actors, independently interrupt and settle handles; cleanup budget across IE/retry and actual termination confirmation, preserve primary/late flag; actual bounded controls with pending controller and closed permissions; no daemon exit as success. Static admissible risk only, no reproduced C4 hang.

[A14.1](A14.1.md), [A14.2](A14.2.md), [00 historical](https://github.com/Melchiorius/backend-interview-labs/issues/476#issuecomment-7421148610)

### CON-A15-N01

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source + bounded independent local witness.

— futures.md L47–54/79/136–149/426: make explicit state vs exception identity boundaries: on tested JDK21 FutureTask.exceptionNow returns the directly thrown CE, CF.exceptionNow returns its cause for CF failed with CE(sentinel), get EE cause same sentinel vs join direct CE; direct completeExceptionally(CancellationException) makes CF CANCELLED, not generic FAILED. Table/CE rules and I18 scoped reconciliation already correct, no universal identity claim or mechanism ERROR. Direct Future/CF API and isolated own local witness3/3, concrete version observation not new pinned I. Proposed05/02/00 clarification, FT05/10 pending actual R01/H05 only. [A15.1](A15.1.md).

### CON-A15-N02

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

— futures.md L212/408/450: FORKJOIN/TLOCAL/VIRTUAL/FAILURES now published on frozen BASE, scoped detail deferred correctly but reader navigation lacks direct links. Add relevant existing links at boundaries, preserve historical G1 and no duplicated detail. [A15.1](A15.1.md).

### CON-A15-N03

**P2 OPEN; R1 causal diagnostic family; 03 →04.** actual selected local fragment/adapter witness; not original fixture failure.

— FutureProbe.java L15–17/56–60/187–206/244–301/500–507/521–542/587. Explicit per-body interruptExpected is narrower than EXEC's all-IE-after-abort filter; actual expected H03/H06/true-cancel hold cases have independent real-IE/abort checks. Ordinary supplier/body with interruptExpected=false interrupted by abort cleanup records actual IE as unexpected independent failure (or active abort check may produce assertion; worker pending message says controller). Local exact fragments length/FNV verified, independent adapter3/3 actual real IE, registry entry, effect0, actual TERMINATED, no actual original close or baseline failure reproduced. FT53 BOUND. Preserve actual body outcome, primary/independent secondary and late status/termination, distinguish expected cancellation provenance; don't globally ignore IE or assume all post-abort IE expected. A20 consolidate A09–A14 diagnostic family. [A15.2](A15.2.md).

### CON-A16-N01

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source + bounded independent local witness.

— fork-join.md L230–275: exact ItemBlocker.isReleasable and block fast path can accept ready item after elapsed budget because remainder checked only after unsuccessful immediate poll. Local exact block witness3/3 expired-ready returns7, expired-empty throws budget exhaustion. This is not a ManagedBlocker contract defect or actual runner failure; clarify waiting budget vs owner-wide deadline, owner pre/post check for stronger fixture policy, no claim hard real-time. FJ30 pending actual R03. [A16.1](A16.1.md).

### CON-A16-N02

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

— fork-join.md L126–131: timed quietlyJoin interruptible success documentation includes not interrupted condition; table compresses true=completed and false=timeout, IE clause separate. Distinguish quietlyJoinUninterruptibly and avoid inferring universal already-completed/pending precedence. Direct SE21 FJT L505–529; no forced runtime race or new mechanism error. FJ13 pending actual R02/H. [A16.1](A16.1.md).

### CON-A16-N03

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

— fork-join.md L389 scope boundary VIRTUAL/TLOCAL/FAILURES are already published on frozen BASE; direct relevant links improve current navigation, retain scope rather than duplicate lessons. [A16.1](A16.1.md).

### CON-A16-N04

**P2 OPEN; R1 causal diagnostic family; 03 →04.** actual selected local fragment/adapter witness; not original fixture failure.

— ForkJoinProbe.java L45–61/132–150/237–281/424–429: explicit Abort excluded, designated expectedInterrupt && aborted excludes IE; ordinary expected teardown IE recorded as unexpected actual failure. Own local Java21 exact five fragment fingerprints matched, independent actual FJP adapter3/3, actual R02-like closed permission, abort/cancel/shutdownNow/actual worker interrupt, real IE, effect0, cancelled handle and actual TERMINATED, false marker emits same registry identity, true marker omits. Not full original Scope.close or baseline failure; local adapter holds permission until termination to select valid cleanup ordering. Static separate propagated CancellationException from a child cancelled during abort can also be classified as independent parent failure; not executed. Avoid both blanket suppression and report-all, distinguish actor/cancellation provenance, preserve actual body/primary/independent secondary and termination. FJ47 BOUND; A20 consolidate A09–A15 diagnostic family. [A16.2](A16.2.md).

### CON-A17-N01

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source + bounded independent local witness.

— thread-local.md L331–352: replace ambiguous «из соответствующих привязок конструктора» by «из привязок потока, создающего Thread»; make explicit inherited present-null vs absent: actual creator childValue called once for explicit null, absent key not inherited and child own initializer runs; local Java21.0.12.1 witness3/3, direct A-I and I-L L453–478. Existing creation-time and default-reference semantics correct, no mechanism ERROR. Optionally mention failed initializer can be retried if it did not itself install a binding (same local witness); no universal claim for overridden/reentrant initializers. TL27–30 pending R04. [A17.1](A17.1.md).

### CON-A17-N02

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

— thread-local.md L444/469 scope boundaries VIRTUAL/FAILURES now published on frozen BASE, add relevant direct reader links rather than duplicate adjacent topics. No claim unpublished. [A17.1](A17.1.md).

### CON-A17-N03

**P2 OPEN; R1 causal diagnostic family; 03 →04.** actual selected local fragment/adapter witness; not original fixture failure.

— ThreadLocalProbe.java L17–19/66–74/207–229/269–338/387–402/484. Actual Body excludes cooperative Abort when aborted and designated interruptExpected && aborted IE; ordinary expected teardown IE still registered as unexpected actual body failure. Own local Java21.0.12.1 six exact source fragments length/FNV verified, independent actual platform-thread FutureTask adapter3/3: real IE after abort+interrupt with closed hold, own TL finally and same-thread absent probe, business0, actual TERMINATED, false marker registry identity once vs true marker omitted. Not original full Scope.close/TWR, no baseline failure/lost primary. Static worker active pending message calls worker controller; assertion after abort separate possible diagnostic. TL44 BOUND. A20 consolidate actor/cancellation provenance, preserve actual body/cleanup/primary/independent secondary and confirmed termination, no suppress-all/report-all. [A17.2](A17.2.md).

### CON-A18-N01

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

— virtual-threads.md L263/300–302: describe explicit shutdown by owner or contained thread and clarify current caller is not interrupted by shutdown (SE21 StructuredTaskScope L394–401); close's missing-join ISE refers to owner not attempting join after fork (L435–438), not any unsuccessful join. Owner/policy examples and early join vs actual close distinction remain correct; no preview experiment or demonstrated failure. Proposed05/02/00, VT43/44. In normal all-results policy preserve successful state checks; direct explicit shutdown is a separate case, not proof all subtasks succeeded. [A18.1](A18.1.md).

### CON-A18-N02

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

— virtual-threads.md L302/338 names FAILURES as separate topic but does not link the already published failures.md at frozen BASE. Add direct reader link at relevant failure/lifetime boundary; keep scope, no duplicate explanation. Proposed05/02/00. [A18.1](A18.1.md).

### CON-A18-N03

**P2 OPEN; R3 navigation/editorial; 05/02 →04.** static exact article/path/version/trace.

— virtual-threads.md L17–26/134–145: I01 marks waiting node B as initial (but its label explicitly says wait); I-E uses custom class risk rather than normative waiting for constraint/risk. AGENTS exact palette row: Ожидание / ограничение; `#fef3c7`; `#b45309`; `#78350f`; `waiting`. Align only semantically appropriate nodes/classes with existing palette, retain distinct accounting vs body-exit branches and understandable labels; no fifth color or required visual change beyond semantics. Static review only, GUI NOT RUN. Proposed05/00. [A18.1](A18.1.md).

 A20 direct reread confirms B assigned initial at L17–26, I-E risk class uses fill/border waiting but text #78350d differs from AGENTS #78350f; custom class name also differs. Align semantic palette where appropriate, not all relation diagrams; no GUI.

### CON-A18-N04

**P2 OPEN; R1 causal diagnostic family; 03 →04.** actual selected local fragment/adapter witness; not original fixture failure.

— VirtualThreadProbe.java L16–18/67–71/76–99/216–234/287–346/375–378/459–469/510–523: Body excludes cooperative Abort when aborted and designated interruptExpected && aborted IE; ordinary expected teardown IE from false-marker permission/acquisition work remains registered as unexpected actual body failure. Own local Java21.0.12.1 exact six fragments length/FNV verified, independent bounded actual virtual Thread/FutureTask adapter3/3: abort+cancel(false)+independent actual interrupt with closed hold, real IE, own finally, effect0, cancelled handle and actual TERMINATED, false marker registry identity once vs true marker omitted. Not original full Scope.close/TWR, no baseline R/H failure, lost primary or universal pinning observation. Worker active pending message calls worker controller; separate post-abort assertion static only. VT47 BOUND. A20 consolidate actor/cancellation provenance, preserve actual body/cleanup, primary and distinct independent failures, late interrupt/termination; neither suppress-all nor report-all. Proposed03/00. [A18.2](A18.2.md).

### CON-A19-N01

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

— failures.md L67, FL25/I06: clarify release all current-thread read holds before reader-only acquisition of RRWL write lock, then revalidate. Single unlock is insufficient for reentrant read hold count>1; do not confuse write-owner reentrancy/downgrade. Link existing RWLOCK contract; not new upgrade experiment or duplicate of any existing runner defect. Proposed02/05/00. [A19.1](A19.1.md).

### CON-A19-N02

**P2 OPEN; R4 theory/precision; 02/05 →04.** direct contract/source or analytic exact locus; see detailed report.

— failures.md L208–224 FL33/35/37: qualify getThreadInfo null cases for valid positive ID (nonpositive → IAE, SE21 ThreadMXBean L285–290); define ownable synchronizer via exclusive ownership and AbstractOwnableSynchronizer, e.g. ReentrantLock/RRWL write lock but not RRWL read lock (LockInfo SE21 L18–19). Current detector limits correct in actual positive-ID scope, no new mandatory diagnostic mechanism or reproduced failure. Proposed02/05/00. [A19.1](A19.1.md).

### CON-A19-N03

**P2 OPEN; R1 causal diagnostic family; 03 →04.** actual selected local fragment/adapter witness; not original fixture failure.

— FailureProbe.java L171–188/228–299/318–327/459–469/542–555: ordinary work with interruptExpected=false that receives a real controller-requested teardown InterruptedException after abort is still recorded as an unexpected actual body failure; H03/H06 deliberately marked true and cooperative Abort excluded. Own independent local Java21.0.12.1 adapter with six exact frozen fragments (length/FNV matched) shows actual platform actor holds X, abort+cancel(false)+independent interrupt of closed latch, actual IE identity, owner release/finally, no effect, actual TERMINATED, false marker registry identity once vs true omitted, 3/3. No original full Scope.close/TWR reproduction, baseline failure, lost primary, or all-schedules claim. FL48 BOUND. A20 consolidate actor/cancellation provenance, preserve actual body/cleanup and independent failures/primary/late flag; no blanket suppress-all or report-all. Proposed03/00. [A19.2](A19.2.md).


## Package acceptance — cross-topic, not replacement of ID-specific criteria

- M1: independently self-contained TH-03 P0 explanation and actual compile/readback; no false P0 PASS by link or unrelated builder demo.
- M2: delivered primary exactly once, genuine distinct secondary exactly once, actual exit/owner release, R06 oracle corrected; preserve original controls and independently run bounded visible/hidden/independent failure cases. Keep A01 P02 separate from later causal classification; no blindly copying TWR or suppressed count.
- M3: mandatory historical F03/C4 repair or independent refutation and explicit00 decision; controlled actor/handle/abort ownership and IE/late/termination confirmation. Prior scoped COL GO remains, no unilateral expansion.
- M4: retain BARRIER N1 and COVERAGE, explicitly disposition. Verify exact Java21 forceTermination no effect after already terminated and new-instance recovery; fix comma only in status mirror.
- R1: one coordinated design decision, then all affected actual loci incl duplicate runner/test copies. Record actor, phase, actual interrupt request, known expected cancellation outcome, unreported genuine error and ambiguous attribution separately. Test expected teardown IE not a fictitious independent error; independent IE before abort and delivered after abort with cancelled handle remains reported exactly once; non-IE genuine secondary still preserved. No blanket suppress-all or report-all, no inference of causation just from flag/type. Explicit controlled protocol or label unknown. Actual owner finally, exit/join and handle settlement, primary identity, late interrupt and bounded failure. Use prior local witness fragments to target bounded controls; do not claim all original fixtures fail or lose primary. A14 is inverse failure family; retain its distinct acceptance.
- R2: fix each actual oracle/lifecycle claim, preserve old G1, bounded controls only; N11/N12/N14 finite mutants must be rejected without changing correct baseline. N13/N15 analytic failure-path review no deliberate unsafe invalid stamp. N05 guarded escaping failure actual release and independent later acquisition. N06 explicit branch-sensitive preinterrupt policy; N03 PARK causal wording distinct from physical wait.
- R3: link meaningful current published prerequisites/follow-up, correct stale current test descriptions/tense and trace/palette. Do not edit historical G1 just because its historical state differs; no blanket reciprocal graph requirement; no assertion of AI authorship; verify actual file existence, rendered check only if performed.
- R4: precise contract/counterexamples and version/scope; no new runner or benchmark merely for textual clarification. Direct A/I, C explanatory only. All BOUND rows retain scoped mechanism and specific limits; 00 dispositions individually.
- D01: explicit direct synchronous caller scope; no new grade or architecture requirement unless00 broadens accepted contract.
- A20 non-counted hardening candidates: older gate-first finite fixtures (actual THREAD/RACE/MONITOR/LOCK) and late/first-failure boundaries at THREAD; applicable older G1 explicitly permitted gate opening then interrupt. Review as bounded fixture protocol improvement alongside M2/R1, not retroactive P1 or reproduced failure. ATOM L319 direct RWLOCK link a navigation candidate from A08.19, not a new formal finding. JMM JG15 abbreviated latch condition same A05-N02. See [summary](summary.md) for cross-topic proof, exact source and scope.
