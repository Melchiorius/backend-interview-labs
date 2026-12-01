# Q10 — own execution 04

Debian OpenJDK/javac21.0.12.1, locale -a C/C.utf8/POSIX. Exact three inputs in /tmp/q10/examples/core/nested-functions; source/fixture/script Git d78dfc3750eeef9003f73d55f7432a10e9d3c778 / 985d51d376f2af622c6013ff75bb4cf36d11f2cb / f10be1ac67ec9cff147820b435d7d5b18701a5e8; chmod +x script; README remote 15f9affdc82cbc605249b554e1f6f7320127f4a6. 
```sh
cd /tmp/q10/examples/core/nested-functions
sha256sum src/NestedFunctionsProbes.java expected.stdout verify.sh > /tmp/q10/before.sha
bash -n verify.sh
unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS
LC_ALL=C bash verify.sh > /tmp/q10/default.stdout 2>/tmp/q10/default.stderr
sha256sum -c /tmp/q10/before.sha
javac --release 21 -Xlint:all -Werror -d /tmp/q10/strict src/NestedFunctionsProbes.java
# exit1, warning [overloads] at L22 (intentional conflict), Werror error
javac --release 21 -Xlint:all,-overloads -Werror -d /tmp/q10/strict src/NestedFunctionsProbes.java
java -cp /tmp/q10/strict NestedFunctionsProbes > /tmp/q10/strict.stdout
cmp expected.stdout /tmp/q10/strict.stdout
```
Uninstrumented runner exit0, stderr0,18LF/194B SHA256 4e98c26a91a6a09c8ffd475e7b54a914edff17d952b1d29199307d4c68de2f1c. Strict all-lint actual:
```text
src/NestedFunctionsProbes.java:22: warning: [overloads] choose(LongUnaryOperator) in NestedFunctionsProbes is potentially ambiguous with choose(IntUnaryOperator) in NestedFunctionsProbes
    static String choose(LongUnaryOperator op) { return "long"; }
                  ^
error: warnings found and -Werror specified
1 error
1 warning
```
All except overload lint success; no claim exact package clean full lint. Runner standard --release21, intentionally demonstrates ambiguous overload N11.

## Locale harness and control
Temporary agent (local SHA256 e8be200a0034fb9e33cc11dc16f70bb1528190786a17bfb3db9a5389a00565ff), compiled with strict lint, packaged with manifest Premain-Class: LocaleAgent. Before main writes actual locale/charset into separate file.
```java
import java.nio.file.*;
import java.util.Locale;
import java.nio.charset.Charset;
public class LocaleAgent { public static void premain(String file) throws Exception { Files.writeString(Path.of(file), "locale="+Locale.getDefault()+";stdout="+System.out.charset()+";default="+Charset.defaultCharset()+";file="+System.getProperty("file.encoding")+";native="+System.getProperty("native.encoding")+"\n"); } }
```
Temporary PATH launcher /tmp/q10/bin/java, local SHA256 98d02e4e927aa1fe80f0dfe2a5a54ccf5893ba7ab5620ab627f433cd8f4df0f8:
```sh
#!/usr/bin/env bash
set -eu
args=()
case "$Q10_LOCALE" in en) args=(-Duser.language=en -Duser.country=US);; tr) args=(-Duser.language=tr -Duser.country=TR);; default) ;; *) exit 99;; esac
exec /usr/lib/jvm/java-21-openjdk-amd64/bin/java "${args[@]}" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -javaagent:/tmp/q10/agent/agent.jar="$Q10_META" "$@"
```
```sh
cd /tmp/q10
javac --release 21 -Xlint:all -Werror -d agent agent/LocaleAgent.java
printf 'Premain-Class: LocaleAgent\n' > agent/MANIFEST.MF
jar cfm agent/agent.jar agent/MANIFEST.MF -C agent LocaleAgent.class
export LC_ALL=C
unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS
for l in default en tr; do
 PATH=/tmp/q10/bin:$PATH Q10_LOCALE=$l Q10_META=/tmp/q10/examples-$l.meta bash examples/core/nested-functions/verify.sh > examples-$l.stdout 2>examples-$l.stderr
 cp examples/core/nested-functions/build/actual.stdout examples-$l.actual
 cmp examples/core/nested-functions/expected.stdout examples-$l.actual
 cmp default.stdout examples-$l.stdout
done
```
All3 exit0/stderr0; agent confirmed locale en_US/en_US/tr_TR respectively, stdout/default/file UTF-8, native ANSI_X3.4-1968 each. Exact actual fixture17LF/149B SHA256 cb62ae550f243ae46665102bed14fc8b9807c04e627f6d5b404f56b73ca2c0c0 and external18LF/194B hash above, all cmp matched. Raw CI L650–667 after timestamp stripping same text/length. Original 3/3 before/after SHA256 intact.

Counterfactual copy: exact source except boundRef literal hi instead of abc, fixture P10 HI not ABC, verify.sh exact. Initial copy under /tmp/q10/old/core/nested-functions was incorrect because script root calculation selected original examples/; those 3 nominal control runs excluded (not evidence). Relocated to /tmp/q10/control/examples/core/nested-functions; verified diffs only source L56 and fixture L10. Actual local control blob SHA c41a9409424ef4839b534b33341186f5fcb50a3f/source, 5333f9d759cce585f022ce71ce3d8427d2254ec3/fixture, f10be1ac67ec9cff147820b435d7d5b18701a5e8/script. Run same PATH/agent with Q10_META=control-$l.meta and bash control/examples/core/nested-functions/verify.sh, capture exit/status and copy actual. Corrected control default/en exit0 stdout18LF/193B SHA256 f3d2c585ccb60b50c14faeabfb09c13187b685db1328098c3d45334b4860f061; actual17LF/148B SHA256 6c057eab2c37fa6bd0d086d3f408b5d6011a3dd2c2ab965a353f365b8f0c79e4. tr exit1 stdout11LF/326B (diff report includes path/timestamps), SHA256 afa8b08670d1a2661566b3dd108069aa459ef3a326eed398cc390e9074e86a0c; actual17LF/149B SHA256 275499eeb895cb37e4e372e5a4507bac645282454805005f3458a813b8109d51. stderr0 all3. Only P10 differs, no success marker in tr. P10 bytes 50 31 30 3d 36 37 2c 48 c4 b0 2c 32 2c 36 37 0a (Hİ, U+0048/U+0130). This is not a claim of exact old tracked package. 
Separate G1 historical source by tail -n +6 control source (remove 5 theory comments); independent Git hash of G1 fence bytes matches d0dceb608e53fcfa08561707e8edf0ca8d62f96c. javac --release21 -d historical/out historical/NestedFunctionsProbes.java, direct java with launcher/agent all3; exact historical default/en fixture, tr differs only P10, actual bytes match control. Historical ledger unchanged.

## Three exact article sources
Independently extracted Git fence SHA vs local git hash-object: F325–346 LocaleCaseProbe.java 54fbbf310b8e706e577be6335ae5c1df14395532; F289–305 References.java 319713d0ef47afaddcf5b350384982ec4ff4ca1c; F408–430 ReceiverTiming.java c707bf13d6f3d2a039930423ca29a4004359b425. Each javac --release 21 -encoding UTF-8 -Xlint:all -Werror -d out NAME.java, each java via launcher in default/en/tr; 3 compiles +9 JVM exit0/stderr0. LocaleCaseProbe output9 lines en_US/en_US/tr_TR, stdout/encoding=UTF-8, original=HI/HI/Hİ, sample=ABC, technical/bound-root/unbound-root=HI. SHA256 8174a7457fc25b4d7a168301881cbd0c53def45d46305838291b6a20ad302755 (default/en) and b16174470230a56939d50da8c89e2b0b5a757284f47c6216b0eeaceb1b2d0770 (tr). References exact 67/ABC/2/67 SHA256 8b3a00cb67f9f57cb03b836e87d2f4a2896da52cc63e13f6a9e2ab6b264049ac; ReceiverTiming1/3 SHA256 8391e9ff91c3c6402f9596a8c9e82d4ceaa7815687f5854f7e1a23b194be4968; cmp exact expected in all3.

## Own adapted Probe.java
Local SHA256 aacec0f9590b937080bb292cdb01e7a8707ccd274cc0d5dd09f65f3f299d27a8, Git bf116d1c66110d68fa75605a80392d3ae5485cc4. Manual source transfer below; no post-transfer byte hash claimed. javac --release21 -encoding UTF-8 -Xlint:all -Werror -d out Probe.java; java -cp out Probe. Both exit0; compile stdout/stderr and JVM stderr empty. 
```java
import java.io.*;
import java.util.*;
import java.util.function.*;
public class Probe {
 static void ck(boolean ok){if(!ok)throw new AssertionError();}
 interface Action { void run() throws Throwable; }
 static void expect(Class<? extends Throwable> type, Action a){Throwable got=null;try{a.run();}catch(Throwable t){got=t;}ck(got!=null&&got.getClass()==type);}
 interface Types {class Member{}}
 enum E{X} record R(int n){}
 int id; Probe(int id){this.id=id;}
 class Parent {int parent(){return Probe.this.id;}}
 class Child extends Parent {int id=68;Child(Probe other){other.super();}int own(){return Probe.this.id;}int shadow(int id){return id+this.id+Probe.this.id;}}
 static class Sub extends Parent {Sub(Probe owner){owner.super();}}
 static int branch(boolean flag){int x;if(flag)x=67;else x=68;class Local{static int n=67;int read(){return x;}Local self(){return this;}}Local l=new Local();ck(l.self()==l&&Local.n==67);return l.read();}
 static Object anon(){return new Object(){};}
 static class Box {static int created; int n; Box(int n){this.n=n;created++;}int read(){return n;}}
 Box field=new Box(1);
 Supplier<Parent> inner(){return Parent::new;}
 interface Generic {<T> T id(T t);}
 static <T> T identity(T t){return t;}
 static class Super {int f(){return 67;}} static class Desc extends Super {int f(){return 68;}IntSupplier base(){return super::f;}}
 interface Checked {int get()throws IOException;} interface Wide {int get()throws Exception;} interface Narrow {int get()throws IOException;} interface Merged extends Wide,Narrow{}
 static int checked() throws IOException {throw new IOException("target");}
 static Box factory()throws IOException {throw new IOException("receiver");}
 static class Over {static int f(Over o){return 1;}int f(){return 67;}}
 static int statCalls;static int staticTarget(int n){statCalls++;return n;}
 public static void main(String[] args)throws Exception {
   enum LocalEnum{X} interface LocalInterface{} record LocalRecord(int n){}
   ck(new Types.Member()!=null&&E.X!=null&&new R(67).n()==67&&LocalEnum.X!=null&&new LocalRecord(67).n()==67&&LocalInterface.class.isInterface());
   Probe a=new Probe(67),b=new Probe(68);Child c=a.new Child(b);ck(c.own()==67&&c.parent()==68&&c.shadow(69)==204&&a.new Parent(){}.parent()==67&&new Sub(b).parent()==68&&a.inner().get().parent()==67);System.out.println("nested=67:68:204; owner-constructor=67:68; implicit-static=OK");
   ck(branch(true)==67&&branch(false)==68);List<IntSupplier> suppliers=new ArrayList<>();for(int n:new int[]{67,68})suppliers.add(()->n);ck(suppliers.get(0).getAsInt()==67&&suppliers.get(1).getAsInt()==68);int[] box={67};IntSupplier arr=()->box[0];box[0]=68;ck(arr.getAsInt()==68);System.out.println("capture=67:68; array=68");
   var explicit=new Supplier<Integer>(){public Integer get(){return 67;}public int extra(){return 68;}};Supplier<Integer> diamond=new Supplier<>(){private int helper(){return 67;}public Integer get(){return helper();}};Object aa=anon(),bb=anon();ck(explicit.extra()==68&&diamond.get()==67&&aa!=bb&&aa.getClass()==bb.getClass());System.out.println("anonymous=extra:68/helper:67/distinct:true/same-class:true");
   Generic g=Probe::identity;ck(g.id(67)==67&&g.id("67").equals("67"));int[] count={0};Runnable r=(Runnable & Serializable)()->count[0]++;r.run();ck(count[0]==1&&r instanceof Serializable);Function<Integer,Integer> plus=x->x+1,twice=x->x*2;ck(plus.compose(twice).apply(33)==67&&plus.andThen(twice).apply(33)==68);BiFunction<Integer,Integer,Integer> sum=(var x,var y)->x+y;ck(sum.apply(33,34)==67);System.out.println("sam=generic:67/67; intersection:true; compose=67:68; var=67");
   Runnable voidBody=()->{throw new IllegalStateException();};IntSupplier valueBody=()->{throw new IllegalStateException();};expect(IllegalStateException.class,voidBody::run);expect(IllegalStateException.class,valueBody::getAsInt);Runnable discarded=()->List.of(67).size();discarded.run();System.out.println("bodies=void/value throw; expression discard");
   IntSupplier bound=a.field::read,late=()->a.field.read();a.field=new Box(67);ck(bound.getAsInt()==1&&late.getAsInt()==67);IntUnaryOperator s=Probe::staticTarget;ck(statCalls==0&&s.applyAsInt(67)==67&&statCalls==1);int before=Box.created;IntFunction<Box> constructor=Box::new;ck(Box.created==before&&constructor.apply(67).read()==67&&Box.created==before+1);IntFunction<int[]> arrays=int[]::new;ck(arrays.apply(67).length==67&&new Desc().base().getAsInt()==67);System.out.println("references=bound:1/late:67; static:deferred; ctor:deferred; array:67; super:67");
   ToIntFunction<Over> stat=x->Over.f(x),inst=x->x.f();ck(stat.applyAsInt(new Over())==1&&inst.applyAsInt(new Over())==67);Function<Over,Integer> boxed=inst::applyAsInt;ToIntFunction<Over> unboxed=boxed::apply;List<Integer> out=new ArrayList<>();Consumer<Integer> add=out::add;add.accept(67);ck(boxed.apply(new Over())==67&&unboxed.applyAsInt(new Over())==67&&out.equals(List.of(67)));System.out.println("adaptation=static:1/instance:67/box:67/unbox:67/discard:67");
   Checked check=Probe::checked;Merged m=Probe::checked;expect(IOException.class,check::get);expect(IOException.class,m::get);boolean early=false;try{IntSupplier bad=factory()::read;throw new AssertionError("receiver not evaluated");}catch(IOException e){early=e.getMessage().equals("receiver");}ck(early);System.out.println("checked=target:io; merged:io; creation:io");
   Locale prev=Locale.getDefault();try{Locale.setDefault(Locale.US);Supplier<String> ref="hi"::toUpperCase;Function<Locale,String> bl="hi"::toUpperCase;BiFunction<String,Locale,String> ul=String::toUpperCase;ck(ref.get().equals("HI"));Locale.setDefault(Locale.forLanguageTag("tr-TR"));ck(ref.get().equals("H\u0130")&&bl.apply(Locale.ROOT).equals("HI")&&ul.apply("hi",Locale.ROOT).equals("HI")&&"abc".toUpperCase().equals("ABC"));}finally{Locale.setDefault(prev);}System.out.println("locale=invocation-time; root:HI; sample:ABC; restored");
 }
}
```
Output9 lines SHA256 634b15cbafce7eb93eca99e510ef86e4041ea79a69d8980fc2f76c598b589f9a:
```text
nested=67:68:204; owner-constructor=67:68; implicit-static=OK
capture=67:68; array=68
anonymous=extra:68/helper:67/distinct:true/same-class:true
sam=generic:67/67; intersection:true; compose=67:68; var=67
bodies=void/value throw; expression discard
references=bound:1/late:67; static:deferred; ctor:deferred; array:67; super:67
adaptation=static:1/instance:67/box:67/unbox:67/discard:67
checked=target:io; merged:io; creation:io
locale=invocation-time; root:HI; sample:ABC; restored
```
This is one independently compiled grouped probe with sequential assertions, not 9 tests. Locale.setDefault only here in separate process, restored in finally; other runs do not set JVM locale dynamically. Serializable membership only, no actual serialization. No allocation/GC/thread-safety claim.

## 35 isolated negatives
[Registry](Q10-A10-negatives.tsv): exact 20 G1 table sources (remote Git hash calculated on exact LF-terminated string, matches local 20/20) +15 adapted, each saved as NAME.java + trailing LF in distinct directory, own out/; javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d out NAME.java, LC_ALL=C. Local script negatives.py SHA256 1754fbcc4a950a2175604003c2107b0fa128cc40073285ba1352234ac34f9840, expectations.json 8c4d261d95762848350519295ba89ef179761ac0217583e85c8e20bea46b6ed9, results.json 0b894e62d4aa391302d76ebc1e8d7449d940dbfce26574e8a95c9d66f25750f2. All exit1 stdout empty; N18 two parser diagnostics; 34 others one. Predeclared key33/35, N12 expected incompatible.ret.type.in.lambda, actual prob.found.req/stat.expr.expected; DiamondExtra expected cant.override, actual anonymous.diamond.method.does.not.override.superclass. All35 semantic rejection causes verified, no modification of expectations. No strict lint assertion for isolated negatives; sources and abbreviated actual diagnostics reproduced; not all literal snippets tested. Full Gradle/JUnit/clean clone, native OS locale matrix, all JDK/Unicode, serialization, bytecode, concurrent tests, JIT/benchmark, GUI/HTTP not run.
