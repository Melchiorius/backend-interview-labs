# Q21 execution evidence (04)

Debian OpenJDK/javac21.0.12.1. All local work in /tmp/q21, no full clone. Reconstructed exact31 runner inputs (24 physical Java,6 stdout fixtures,verify.sh mode755, other mode644) with git hash-object each vs pinned tree, pre/post inventory exact. Other six duplicated Java bodies in opened have same SHA as base; only library descriptor differs. Full exact G1 sources and fixtures matched by connector, strip only two initial Theory comments. Input identity not inferred from output. Env unset JAVA_TOOL_OPTIONS,JDK_JAVA_OPTIONS,_JAVA_OPTIONS,JDK_JAVAC_OPTIONS,CLASSPATH; LC_ALL=C or C.utf8, TZ=Etc/UTC. Native locale C/C.utf8/POSIX only; no effective locale measurement within runner.

## Exact runner and direct replay
env -u JAVA_TOOL_OPTIONS -u JDK_JAVA_OPTIONS -u _JAVA_OPTIONS -u JDK_JAVAC_OPTIONS -u CLASSPATH LC_ALL=C TZ=Etc/UTC bash verify.sh; repeat C.utf8. Both exit0/stderr0, 104-byte marker SHA256 2f40eb643683b422fe9e7efe1392aa7424ea44f948d828189cbcbc4f00b1dfb8. Runner four compiles and six JVMs, six full diff -u, exit/stderr checks; no internal Werror/encoding/hash/count/compiler stdout assertions. No raw stdout in CI marker.
Separate strict javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics for base/opened/static module-source-path and classpath six sources. All4 exit0/stdout/stderr0; six separate JVMs exit0/stderr0 and exact cmp:
| Actual stdout | LF/bytes | SHA256 |
|---|---|---|
| base |11/132|baa6e5df7ae0d5785ddb69dbfff909e1cf0ea72363d48e427b606d456f83c165|
| opened |11/123|f7888ae22d0fb4a32adf6caff2a0ca024ab1b4c32eca64a9908952c0a8da724d|
| static absent |2/21|76f7a07110fa295756acffbe733743c9c83717562ec3702b440c62bab2ee146f|
| static present |2/20|fbf6bc72c2cae2d8132f7d331663d8e8047c764f295101c74e725397ee1b02fe|
| loader |21/241|bc14f1d669ab8f992831fcc584d62ef1dd45c3ff941c8a1eeab1d7572eeed73c|
| missing |2/54|32aada973ec545bca57ecb6a49a714053ee784c5a07900e221990d35eafbeb0d|
Static absent copied only compiled m.consumer to distinct path; present original module path plus --add-modules m.opt; extra original module path without added root returned same absent fixture cmp0. LoaderProbe gets exact compiled Token.class path; missing separate runtime copy removes Parent.class only. Mutant separate tree opened/Hidden secret67→68, unchanged runner exit1 diff JM09=67→68 (stdout, stderr0, later phases not reached), original input inventory intact.

## Isolated negatives
24 cases in [manifest](Q21-A21-negatives.tsv), exact local Git SHA218f66b2b5f1df09b66d8feab742d0ab03cf6139, SHA256 91ede7bbde7496f2b4bebc04a3251b53ab2cdad7a5b7403e18b7495b98fae906. Each fresh dir, 14 original and7 adapted JPMS use complete base seven source bodies stripped Theory comments and listed replacements/additions, javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d out --module-source-path src -m m.lib,m.mid,m.client; 3 standalone G1 CL same javac flags no module options. No Werror. All exit1 stdout0, actual diagnostics and per-stderr SHA256 recorded, not full raw stderr. First harness invocation JM_N01 exit1 semantic match but substring oracle failed due to spaces after commas; normalized whitespace and replayed all24, first attempt not counted separately. 22/24 predicted literal substrings matched; JM_N03 actual compiler.misc.not.def.access.not.exported.to.module: lib.api, m.lib, m.client (predicted abbreviated operand list), semantic exact qualifier+recipient; TransitiveBase actual compiler.err.modifier.not.allowed.here: transitive (predicted mod.not.allowed.here), semantic same. Exact G1 primary keys 17/17, reason categories manually verified. JM_N02/N04 two errors each, indirect cycle three; negative invocation count not diagnostics count. Separate 4 module compile-negative variants below not added to this 24-case manifest.

## Module extensions and article fences
Fresh separate source trees in module-q; actual javac flags --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics except explicit warning/negative variants omit Werror. Standard command -d NAME/mods --module-source-path NAME/src -m relevant comma-separated module names, separate java --module-path NAME/mods [flags] -m module/main [args]. All command outputs captured before asserting; 55 commands =24 javac (17 strict successful,3 deliberate warnings successful,4 rejected),4 jar exit0,27 JVM (22 exit0,5 expected exit1); no unexpected return code. Full command-result local TSV SHA256 e2aaf2db70744f72e83bd852cc04d0b12a3f5d1bef7454b2632d3f4fa98c2287; report summarizes exact observed outcomes, not published raw all stderr.
 
- Article-base/opened: split descriptors L39–53/L212–215/L219–223; remove path comments only, other exact G1 four class files. Two strict compiles and two module-path JVMs exact 11+11 fixture lines. Article-static separate descriptors+StaticMain L138–155 and G1 OptionalApi; one compile, two runtime-only/full-rooted JVMs exact 2+2. No double-count as new original requirements.
- Foreign API L88–116, six units split. Transitive strict success api=67; plain bridge remove transitive gives compiler.err.package.not.visible with does.not.read and compiler.warn.leaks.not.accessible.not.required.transitive; add explicit client requires lab.model, compile exit0 with one warning (no Werror), api=67. Internal variant change Bridge method to public static int greeter() { return new Greeter(67).value(); } and client imports only Bridge, prints internal=67. Strict success. Does not conflate warning with client read error.
- Optional L180–190 exact fragment with wrapper package app; import opt.api.OptionalApi; public class Main { public static void main(String[] args) { ... }}. lab.app requires static lab.opt, lab.opt exports opt.api, OptionalApi final class private ctor, public static int value(){return67;} (literal actual source uses return 67). Strict compile two modules. In separate runtime-only path, both modules observable but no additional root, and both modules plus --add-modules lab.opt, respective:
~~~text
observable=false,resolved=false,reads=false
observable=true,resolved=false,reads=false
observable=true,resolved=true,reads=true
~~~
All three no-use JVM exit0. With extra use arg first two print same state and before-call, exit1 NCDFE opt/api/OptionalApi; rooted prints before-call/value=67 exit0. Ordinary requires version compiled separately, runtime-only lab.app path exit1 before main, actual stdout Error occurred during initialization of boot layer / java.lang.module.FindException: Module lab.opt not found, required by lab.app; stderr0. Separate MissingStatic compiler negative. Combined static transitive only normative.
- Qualified/open L250–258 descriptors, [exact Query and friend Main](Q21-A21-positive-sources.md). lib.api.PublicApi final private constructor, public static int value(){return 67;}; lib.hidden.Hidden public constructor, private int secret=67. Alternate open module lab.lib { exports lib.api to lab.friend; }; --add-modules lab.friend resolves lib without client requires. Strict compile both trees; friend launched in each prints friend=67,true,67. Query actual:
~~~text
reads=false:true; api=false:true:false
hidden=false:true:false; opens=false:true:false
descriptor=false:1:1; reflect=false
reads=false:true; api=true:true:true
hidden=true:true:true; opens=true:true:true
descriptor=true:1:0; reflect=true:67
~~~
First qualified, second open. Own Query additionally exact same loader different named modules (Class.forName(lib,"lib.hidden.Hidden") nonnull, self mismatch and reverse mismatch null), constructor/field suppression and IOE in deny case. With --add-opens lab.lib/lib.hidden=lab.client plus friend root and argument added, reads=false:true, api=false:true:false, hidden/opens=false:true:true, descriptor=false:1:1, reflect=true:67. Wrong-recipient and open-only import variants add requires lab.lib to client, Bad.java imports lib.api.PublicApi or lib.hidden.Hidden respectively; compile exit1, actual not.exported.to.module or not.exported. No source import inferred from runtime query.
- Flags: exact same qualified graph, lab.client/client/Call.java = package client; import lib.api.PublicApi; public class Call {public static void main(String[] args){System.out.println("flags="+PublicApi.value());}}. Strict compilation with --add-modules lab.lib --add-reads lab.client=lab.lib --add-exports lab.lib/lib.api=lab.client. Three fresh JVMs with root only exit1 IllegalAccessError does not read; root+reads exit1 IllegalAccessError does not export; root+both exit0 flags=67. Add-opens above separate runtime test, no broad JDK opening.
- lab.rules descriptors: requires java.base; exports rules; opens rules; strict success. exports rules; opens absent.pkg; successful with one package.empty.or.not.found warning. exports rules to absent.friend; opens rules to absent.friend; successful with two module.not.found warnings; both warning experiments without Werror. Marker.java in rules = package rules; public final class Marker {private Marker(){}}. Other grammar negatives separately.
- Automatic Lib exact L294–299, Discover exact L333–353. Actual commands L305–309/L357–358 with same relative paths and strict flags. Manifest has Manifest-Version: 1.0 and Automatic-Module-Name: stable.example, final blank line. Both ordinary JARs lack module-info. Two jar create and two describe exit0. Actual describe outputs exactly article blocks L315–319/L323–327 after omitting final extra LF. Discover exact five lines L362–366, stdout0 stderr0 compile, JVM exit0. No automatic named-consumer launch, no custom layer.
- Named SPI exact L388–396/L400–432 split six files. Strict compile and -m lab.consumer/consumer.Main actual four lines L443–446: provider-resolved=true, loader-created, factory-called, service=67,module=lab.provider. Without uses descriptor, separate strict compile plus --add-modules lab.provider, actual L452–453 handled ServiceConfigurationError exit0. Additional Factory alternative: private static final class Impl implements Service {public int value(){return 67;}} and public static Impl provider(){System.out.println("factory-called");return new Impl();}, other units exact, strict compile/launch same four lines; separate Other.java = package impl; class Other { Factory.Impl x; } gives compiler.err.report.access private exit1. Constructor alternative package impl; import svc.api.Service; public final class Factory implements Service { public Factory(){System.out.println("factory-called");} public int value(){return 67;} } strict compile/launch same trace. No provider ordering/complete topology proof.

## ClassLoader extensions and article bodies
Exact contextual LoaderProbe (Git ab243735940e2c88e81e922c479e17948d82e77c) + article Token/Lazy/Parent/Dependent/MissingProbe source bodies. Strict compile six units; separate JVM with Token.class arg, 12 LF/109 bytes SHA256 fae3831db5cfca30d03a3142202d39d8da8b585b6e2f6da966237bf4e52b54d4:
~~~text
CL04=sample.Lazy
CL05=true
CL06=initialized
CL07=Lazy
true
false
true
ClassCastException
true
true
true
true
~~~
Last two from TCCL setter; explicit finally verified restored. MissingProbe exact article body, separate runtime-copy remove Parent.class, exit0 two fixture rows. Separate Probe (Git529126fed5c7ee4f3c9edbebf51d3605cc77e13d, SHA256 7bc22370c4f0e2a58bd7676d4d7781787418e37d3889c203b9f5a4ff9655d3d8) + default Token.java public class Token {}, exact api/Svc.java in app, separate strict provider-src/impl/Provider.java with -cp app -d provider, META-INF/services/api.Svc one line impl.Provider LF. No provider directory on app classpath. java -cp app Probe app/Token.class provider exit0/stderr0, 27 LF/796 bytes SHA256 6f11348ccb7916a5a858180801f62e7142473dfa6891fdc24d83c2023bc60823, actual:
~~~text
true
true
true
true
true
true
initiating=direct absent, VM recorded, intermediate absent
own=distinct class/module, repeat identity, duplicate LinkageError, CCE
arrays=loader/component/dimension/length/primitive OK
bootstrap/platform/system/null-parent contrast
TCCL=inheritance without start, explicit lookup unchanged, restored
false
false
67
67
SPI=context captured, explicit parent empty, child provider/shared interface, null fallback, restored
broken.0=ExceptionInInitializerError:IllegalStateException
broken.1=NoClassDefFoundError:ExceptionInInitializerError
original Error identity, then NCDFE
module.wrong=true
module.absent=true
module.found=true
lookup=CNFE
module:before-explicit-init
module:init
module:after-explicit-init
module array null, repeat init suppressed, null module NPE
~~~
Independent assertions verify exact exception class, identity where required, no swallowed failure: helper checks outside catch. Thread created not started. No package-private cross-loader/constraint-violation/security/concurrency experiment. Cause.java Git5062ddced7672dfbea4cb6cadeb26bce86edb152, separate strict compile, two JVMs against bad and good compiled paths: direct=CNFE / missing=NCDFE:CNFE and direct=CNFE / with parent=OK respectively, exit0/stderr0. Total classloader extension 4 strict compiles and5 JVM all exit0. Five own exact source units in [artifact](Q21-A21-positive-sources.md). Other contextual body text from pinned article and stated wrappers. 
All 30 Java +7 output text local body fingerprints FNV1a32 UTF16 with final LF matched connector source; multi-file path comments and separators reconstructed for fingerprint, compiler uses separate files. Five shell groups reproduced with appropriate paths and strict flags (not a byte-identical literal shell replay for each); one conceptual graph not executed. No claim every inline fragment, no full clone or exhaustive alternative environments. Source files untouched.
