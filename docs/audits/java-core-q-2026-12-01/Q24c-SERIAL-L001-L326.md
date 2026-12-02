# Q24c — CORE-SERIAL L1–326 read complete; Q24 IN PROGRESS

04 / 2026-12-02. #412 / #413, [incoming handoff](https://github.com/Melchiorius/backend-interview-labs/pull/413#issuecomment-7329588637). Frozen source BASE cba4f3e190f224b614d7f74136b153cbbde1ec44; incoming audit HEAD ca05deb368577774f0d08fcf30e24f232fc6eace. No final Q24 verdict.

## Entry and scope

Own GitHub read: latest handoff exact two lines to 04; PR OPEN/DRAFT, branch audit/java-core-q-412; main=BASE. Untruncated recursive trees: original 481/481 blob SHA and modes preserved, 724 total, 243 audit-only additions, zero drift/deletions/outside. CI [46771570416](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46771570416) completed/success exact incoming HEAD, job143086151336 34/34. Raw L121 merge checkout, L124 full SHA 55d15407f699a88f0f6327f3917b53415e670127; ordered BASE/HEAD parents and root 8ead25c27e44c243633e346f9380aa3358f79199 verified, identical incoming HEAD. L317 BUILD SUCCESSFUL, L1064 I18N/SERIAL marker only (not 49 raw stdout lines).

[Current article](https://github.com/Melchiorius/backend-interview-labs/blob/cba4f3e190f224b614d7f74136b153cbbde1ec44/knowledge/01-java-core/serialization.md#L1-L326) blob 1fa1b476286417da83346db3e1a17134e4dfc643 read in three ranges L1–110,111–220,221–326. G1 L104–130, Q00c.42-D-A24b.md L1–55, A24.2 L105–120 read; remaining G1 and full historical owner/row/package reconciliation still pending. Both teaching articles now read end-to-end across Q24a–c. Eight Java fences L19–37,45–54,64–76,88–103,119–130,142–157,169–173,183–192 reviewed statically. Adapted probe is not isolated compilation of all literal fences.

## Independent observations (not yet final row/finding verdicts)

| Current loci | Technical review and evidence |
|---|---|
| L1–39,111 | S-01/02/07/13/22/27; N19: actual reachable runtime state, marker/no method, read returns Object; Box null/String round-trip succeeds, Box with locally constructed Object throws NotSerializableException; not an error merely because field declared Object. Article correctly excludes external bytes. |
| L41–58,221,235 | S-03/04/23/24; N20/N32: explicit UID vs computed ordinary UID, adding fields versus incompatible primitive type changes, no blanket compatibility; own ObjectStreamClass lookup Node67/Rec0/enum0; record waiver and array waiver normative. No new two-build runtime UID test. |
| L60–82,113–134 | S-05/06/15–17/26; N21/N24/N25: own Parent constructor twice, Child constructor and field initializer once, Parent.p reset to67, Child.n restored11, transient 0/false/null and static global67. Negative first nonserializable ancestor lacking no-arg yields exact InvalidClassException on read. Canonical record constructor twice, component back-reference null for record root, reconstructed holder distinct. Record hook-ignore and versioned component defaults normative, not separately executed. |
| L84–111,175,229,237,256,296 | S-08/09/10/22/29/33; N22/N23/N31: ordinary cyclic Node fresh, cycle preserved, repeated write after mutation uses same handle/old value, reset restores distinct snapshot67. Two writeUnshared/readUnshared roots distinct yet share nested Node. Canon.readResolve returns preexisting ONE: directly contradicts historical universal identity claim S-10, current text correctly distinguishes. Previously resolved graph references not retroactively replaced per spec §3.7. Full proxy, writeReplace, negative readUnshared and all replacements not executed. |
| L136–163,206–223,231–235 | S-14/25/27/30/31/32; N26/N27/N34: paired private hooks, default fields then extra int, callback order local/high/low, invalid own state rejected with exact InvalidObjectException. @Serial SOURCE retention and warning/build policy distinct. Historical negatives and warning evidence not yet replayed. Persistent fields explicit schema/defaulted and factory rules normative, not a local version/factory test. |
| L165–175 | S-18/N33: enum name rather than ordinal/fields, fixed UID0 and ignored hooks; own enum constant identity in same loaded class. Not another-loader identity experiment. |
| L177–204,231 | S-11/12/19–21/N28/N29: same small self-generated Node bytes checked with three distinct filter status results; ALLOWED and UNDECIDED each restore 67, REJECTED gives exact InvalidClassException; confirm filter called each time. This is not a security-policy validation or a test of evasion. Metrics/factory and merge precedence normative. Type check after read not protection; no external input. |
| L225–239,291–298 | P1 externalization and transfer tasks, N30/N36: own Ext ctor twice, explicitly restored n=67,p=99; prediction questions grounded in concrete mechanisms, historical UID mismatch still normative. Other P1 bounds explicit. |
| L241–326 | N35/N36: full S matrix 27 P0/7 P1/5 P2, explicit scope and history, observed vs NOT RUN; exact G1/G2 and historical evidence attribution to be reconciled in next checkpoint. |

No new technical defect established by this bounded review. No N19–N36 or S row keys formally closed before final Q24 reconciliation; old dispositions untouched. In particular S-10 has a corroborated technical correction but is not yet a counted final verdict.

## Fresh normative and interview evidence

Java SE21 [serialization architecture](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/serial-arch.html) §§1.1–1.2,1.12–1.14 (web lines17–41,213–221); [input](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/input.html) §§3.1,3.7 (L187–188,260–269); [ObjectInputStream](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/ObjectInputStream.html) class warning and registerValidation L457–466; [ObjectInputFilter](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/ObjectInputFilter.html) class/factory and merge L253–274; [versioning](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/version.html) §§5.1–5.4; [class descriptors](https://docs.oracle.com/en/java/javase/21/docs/specs/serialization/class.html), [ObjectOutputStream](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/ObjectOutputStream.html), [Serial](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/io/Serial.html) L9–12. Targeted reads, not full source/anchor scan. Fresh [Java67 interview questions](https://www.java67.com/2020/05/15-java-serialization-interview-questions-answers.html) L31–38 actual marker and Externalizable comparison prompts; their answers not treated as normative, no frequency inference. [Skilled Coder](https://theskilledcoder.com/java-interview/serialization-interview-questions) returned 403; not claimed read. Dedicated narrower C refresh remains pending.

## Own local evidence

Debian OpenJDK/java/javac 21.0.12.1. Exact adapted [Q24c source](Q24c-local-source.md), local git hash-object 68548a86280a70d263b1f1ab79a161811a461a5b, SHA256 31abdced44ff6d11296cb72b240b2a8525fdfbe4a6bae61be87b9d0043735631. Executed in /tmp/q24c, not repository clone:
```sh
javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics Q24c.java > compile.out 2> compile.err
java Q24c > run.out 2> run.err
wc -c compile.out compile.err run.out run.err
git hash-object Q24c.java
sha256sum Q24c.java
```
Actual javac exit0, JVM exit0. Byte counts 0/0/15/0. stdout exact one line with LF: `PASS checks=44`. 40 value/identity/counter checks and 4 exact exception-class checks (one NotSerializableException, one InvalidObjectException, two distinct InvalidClassException scenarios). Assertions compare outside catch; no global suppression, only field-level intentional serial warning suppression on Box. All data generated locally by own ByteArrayOutputStream and fixed small own classes; no external file/network/deserialization input, security attacks, oversized graphs, or filter evasion. Own test, not JUnit, not committed G2 runner.

## Limits and next exact cursor

Q01–Q23 totals unchanged 463/499 findings RESOLVED_PASS, 848/925 original requirements assessed, 343/375 mandatory OK. Both I18N and SERIAL teaching texts fully read; Q24 remains IN PROGRESS. Next Q24d: remaining G1 L85–103,131–506 (including both exact source/fixtures and all negatives/warnings), historical A24.2 remaining L1–104 and A24.3, owner/requirements/findings ledgers and Q00c.42 remaining lines, final00 decisions. Read six package files including trusted-input safety before running; reconstruct exact Git blobs/modes and reconcile original G1 source/fixtures; complete runner/negative/warning/fence manifests, link targets, C refresh and row/finding reconciliation. No own G2 run, literal fence replay, full local clone/Gradle/JUnit, actual UID mismatch, record hook-ignore, full proxy/factory/migration matrix, untrusted input or GUI/HTTP/anchor coverage claimed. Exact outgoing HEAD CI/raw evidence and source drift check before continuation. Core NO-GO, C/CON HOLD. No edits to teaching files.
