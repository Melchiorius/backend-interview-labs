# Q15 — own local execution record

Debian OpenJDK/javac 21.0.12.1. Temporary local reconstructions only; all process runs synchronous. Positive standalone strict command `javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics -d out <source>` then `java -cp out <main>` when applicable. Each isolated negative compiled separately with `javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d out <source>` (no Werror), all exit1. 42 adapted (34 first,8 second), 16 exact G1; 16/16 historical predicted keys matched, adapted assessed by actual semantic reason. Duplicate yields two diagnostics; CanonicalThis also recursive constructor diagnostic, LocalStatic two grammar diagnostics; G1 duplicate likewise. 62 error diagnostics across 58 processes, no warnings. Separate Warn generic varargs record compile0 with unchecked warning, not negative. 20 literal standalone fences compiled strict; 4 member fragments in Q15I, body fingerprints checked. Check initial strict compilation failed on 3 auxiliaryclass warnings due to cross-file harness; unchanged code rerun with -Xlint:all,-auxiliaryclass -Werror, compile0 and run0. Not an article defect, retained as execution limitation. All 21 literal-main and adapted/harness launches exit0; observed stdout below and fence table, stderr empty. Packet declaration compile only.

## Adapted stdout (exact lines)

~~~text
Q15A:
state=68,overload=68
equals-name=67,null=allowed
alias=1
early=null:0,parameter=x:67
after=x:67
normal=67,unchecked=IAE
empty=true,delegation=67
implicit-access=public,package,private
Q15B:
class/null/empty/generic=OK
fields-not-accessor=OK
NaN/signed-zero=OK
all-primitives=OK
copy-in-only=false,leak=1
local=67,default=134
annotations=true,true,true,true;true,true,false,false;true,true,true,true
type-use=OK
varargs=alias,empty; safe-copy-in-only
Q15I:
override=67:1
validate-before-copy=-1; owned-first=67
view/set/size/derived=OK; mutators=15
copyOf(snap) identity observation=true
nullable-owned=OK; null-rejections=4
nested-output-alias=1; frozen=67,67; null/write=5
record-list-copy-invariant=OK
list-key-observation=98:32:null
array-key-observation=true:v:1
identity-memo=3,cycle,shared,equal-distinct,null,fresh=OK
array-runtime-class=OK
exact-runtime-rejections=26
Check:
record=final,super=Record,interface=67; Person=0,NPE,IAE; Ratio=67,IAE; Temperature=32
GoodCheck:
copy-in/out=67; reconstruct=true; equal hash/text; empty=0; null=NPE
NestedCheck:
67
box
true
3
~~~

Q15I 26 exact class checks: 1 validation IAE +15 UOE mutators +4 NPE API null +5 nested freeze write/null +1 record output UOE; absence or different class fails. No test framework, no concurrency or arbitrary graph proof. Source bodies and locally measured hashes: [positive sources](Q15-A15-positive-sources.md). The source snippets are independent reviewer experiments, not modifications to educational examples.

## Tracked package

Input Git blob SHA matched via git hash-object: verify.sh f0da4091e94d9d550a0fbf49a1b173ac68f950df; src/RecordsProbe.java 43e0cf2d493377dae806fc28dbaed9d09b1de51c; src/ImmutableProbe.java 2a6384c993d9be79f900324462e18bd22433aa13; records.expected.stdout 116504834fb9a323fb9c0f4ee0fbff0a222386e2; immutable.expected.stdout bcaa9dbc59a6588bf586ecb6c48f0412aeec322b. README remote read 96ec629146f36a057a327defdf53cc9a038873db. Run original verify.sh with env -u JAVA_TOOL_OPTIONS and LC_ALL=C and C.UTF-8; both rc0, external stderr and build/javac.stderr empty; cmp both actual outputs vs fixtures and before/after SHA256 inventory, no source changes. External stdout 27 LF/314 bytes SHA256 38e0ddf952503d6e8adecdf4844b53e70d99428207d0fc61fb63b27ba24bd6ea. Records fixture 16 LF/144 bytes SHA256 c5f849c1fedb4595b3436c9d6622f7c566dd3b5b6a047feb504b6c562c13693d; Immutable 10 LF/94 bytes SHA256 b85fa4156c27e297e618ba31017124cc1020ce6d86d6b86eb7c0deda744d9b96. 26 labels + one marker not 26 tests. G1 source after removing 3 added leading comments each identical; strict compile of both originals and separate java launches, cmp exact fixtures both. Isolated mutant Safe constructor names=names instead of names=List.copyOf(names): runner exit1, stdout diff I02=[A,B] instead of [A], I04=UOE absent, I08=true instead of false; original source verified unchanged. This is a targeted sensitivity demonstration, not mutation coverage. CI prior exact raw fixture trace L875–901, separate from local evidence.
