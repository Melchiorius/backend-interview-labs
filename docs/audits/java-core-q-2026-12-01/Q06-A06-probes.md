# Q06 — собственное исполнение 04

## Точный runner
Debian OpenJDK21.0.12.1 / javac21.0.12.1, LC_ALL=C, переменные JAVA_TOOL_OPTIONS/JDK_JAVA_OPTIONS/_JAVA_OPTIONS unset. Из GitHub frozen BASE восстановлены 18 входов: все 5 positive source, 12 negative source и runner из examples/core/inheritance; local Git blob SHA для каждого совпал с remote до запуска, READMe blob b983db956f7bcd1cdd137819334eaaf36a8b1888 прочитан отдельно. Remote mode100644 для всех, bash runner mode644 локально. 
```sh
cd /tmp/q06
find examples/core/inheritance -type f -print0 | sort -z | xargs -0 sha256sum > before.sha256
bash -n examples/core/inheritance/verify.sh
bash examples/core/inheritance/verify.sh > runner.stdout 2>runner.stderr
sha256sum -c before.sha256
```
Exit0, stderr0, stdout81 LF/4000 bytes SHA256 e7aca4e31ae238eae6aa7557679f751fe900cfbedc036d98c1ff5d56b283a646, 18/18 before/after. Normalized remove only /tmp/q06/:3883B SHA256 5199940c11f9f56067c0a2902f93396b247e69424d30f09b3180a5e7f2ce4874, FNV1a32 7ca5c7f5; current input CI raw L449–529 (strip timestamps and CI root prefix) also3883B/FNV7ca5c7f5. FNV is non-cryptographic, not byte-equality proof. First ten lines match README:
```text
Base reference + String argument: derived:object
Derived reference + String argument: derived:string
super vs cast: base:object / derived:object
static method: base:static / derived:static
field: 67 / 68 / 67
covariant + throws: 68 / derived:read
private/package: base:private / base:package
private-final=67:68:67:68
foreign_static=67:68
CHECK PASSED
```
12 internal stdout.log files empty, stderr lengths by name: BadCheckedThrows283, BadCovariantReturn472, BadExtendsFinal202, BadHideFinalStatic275, BadInstanceForStatic239, BadNarrowAccess274, BadOverrideFinal264, BadOverrideOverload222, BadOverridePackage212, BadOverridePrivate212, BadReturnOnlyOverload207, BadStaticForInstance289 bytes. All intended diagnostic causes verified, BadCovariantReturn two error lines, remaining11 one each. Runner requires nonzero+English diagnostic grep, not individual numeric exit1; ends ALL EXPECTED OUTCOMES OBSERVED. No JUnit.

## Own additional source set
Each one-line source has terminal LF. Paths relative /tmp/q06/probes. SHA256 recorded from local bytes.

- `api/Origin.java` SHA256 `71bb6d0892b8ac666bc41014273187a30b054fe8a12f585a517ecefd37ad3b4d`:
```java
package api; public class Origin { private int state=67; public int state(){return state;} int hook(){return 1;} public int run(){return hook();} }
```

- `api/Middle.java` SHA256 `4d65c354720948b06915c73b3cc0a5e37f10cd6b726595313e6d1cddcf194d6d`:
```java
package api; public class Middle extends Origin { @Override public int hook(){return 2;} }
```

- `client/Chain.java` SHA256 `bfb5d15860a29fa8d418d7dfc9202318869ce7bc5cd940a26c6590d83a27c3bf`:
```java
package client; public class Chain extends api.Middle { @Override public int hook(){return 67;} }
```

- `client/Transit.java` SHA256 `9227509ab23cf7cba54d3d3d312845002553e5505d69935871d835dc80fa2b06`:
```java
package client; public class Transit extends api.Origin {}
```

- `api/Back.java` SHA256 `9257b53609f477937e6657522c3bd0abb4f2565409ccb8d3b96f710422f8ee03`:
```java
package api; public class Back extends client.Transit { @Override int hook(){return 67;} }
```

- `client/Direct.java` SHA256 `c968c4c51e21bcf49ed9ced4a79532b365d50993766b8865d5c4137e52df0d9a`:
```java
package client; public class Direct extends api.Origin { public int hook(){return 68;} }
```

- `api/Facade.java` SHA256 `d588af0a9970f7082018681a669c44dd98c7f291fa4249c3e1057136f1734724`:
```java
package api; class Hidden { public int code(){return 67;} } public class Facade extends Hidden {}
```

- `api/StaticBase.java` SHA256 `516193df1fdf7cbdc821fb3195b8d331697853c99ceaf3343920b594b8691b77`:
```java
package api; public class StaticBase { static final int code(){return 67;} public int run(){return code();} }
```

- `client/InstanceChild.java` SHA256 `4c9a5aaf262a4f55557573503814b718655ae1d93f63746671e1556d6dc9de14`:
```java
package client; public class InstanceChild extends api.StaticBase { public int code(){return 68;} }
```

- `api/Check.java` SHA256 `841f6d87369bd29b79561360e29b68516985e95f69727535f717ecabe024dbb5`:
```java
package api; public class Check { public static void main(String[] args){ Origin first=new client.Chain(); Origin second=new Back(); client.Direct d=new client.Direct(); if(first.run()!=67 || second.run()!=67 || d.run()!=1 || d.hook()!=68 || first.state()!=67 || new Facade().code()!=67) throw new AssertionError(); System.out.println("chain=67:67:1:68; state=67; facade=67"); } }
```

Probe.java (36 LF/4601 bytes, SHA256 52bae87c179f98a41c3e321b2c33f7651d8572b24049255889f2e12ecfd4fd8c):
```java
import java.io.*;
import java.util.*;
public class Probe {
 static void ck(boolean ok){if(!ok)throw new AssertionError();}
 static void expect(Class<? extends RuntimeException> kind,Runnable r){RuntimeException got=null;try{r.run();}catch(RuntimeException e){got=e;}ck(got!=null&&got.getClass()==kind);}
 static class Parent { int code(){return 67;} }
 static class Child extends Parent { int only(){return 68;} }
 static class Generic { <T> void accept(T v){} }
 static class Erased extends Generic {int count; @Override void accept(Object v){count++;}}
 interface Contract {int value();} static class Origin {public int value(){return 67;}} static class Impl extends Origin implements Contract {}
 static class PrivateBase { private final int a(){return 67;} private static final int b(){return 67;} int ra(){return a();} int rb(){return b();} }
 static class PrivateChild extends PrivateBase {static int a(){return 68;} int b(){return 68;} }
 static class FieldBase {static int value=67; int other=67;}
 static class FieldChild extends FieldBase {int value=68; static String other="sub";}
 static class StaticParent {protected static Number get() throws IOException{return 1;} }
 static class StaticChild extends StaticParent {public static Integer get() throws FileNotFoundException{return 67;} }
 static class StaticClean extends StaticParent {public static Integer get(){return 68;} }
 static class ThrowsBase {void read() throws IOException{}} static class ThrowsChild extends ThrowsBase {@Override void read() throws FileNotFoundException,EOFException{}} static class ThrowsClean extends ThrowsBase {@Override void read() throws IllegalStateException{}}
 interface Hash {@Override int hashCode();} record Rec(int value){@Override public int value(){return value;}}
 abstract static class NoAbstract {int value(){return 67;}}
 interface Default {default int code(){return 1;}} abstract static class AbstractCode {public abstract int code();} static class Concrete extends AbstractCode implements Default {@Override public int code(){return 67;}}
 static class EarlyBase {EarlyBase(){show();} void show(){}} static class EarlyChild extends EarlyBase {int code=67; int observed; @Override void show(){observed=code;}}
 static class Printer {String print(String x){return "String";} String print(Integer x){return "Integer";} }
 static class MessageStore {private final List<String> messages=new ArrayList<>();void save(String message){messages.add(message);}int count(){return messages.size();}}
 static class SilentStore extends MessageStore {@Override void save(String message){}}
 static final class OptionalSaver {private final MessageStore delegate;OptionalSaver(MessageStore delegate){this.delegate=Objects.requireNonNull(delegate);}boolean trySave(String message,boolean enabled){if(!enabled)return false;delegate.save(message);return true;}}
 public static void main(String[] args) throws IOException {
  Parent p=new Child(); ck(((Child)p).only()==68); Parent nil=null; ck((Child)nil==null); expect(NullPointerException.class,()->((Child)nil).only()); expect(ClassCastException.class,()->((Child)new Parent()).only());
  Erased e=new Erased(); Generic g=e;g.accept("67");ck(e.count==1);Contract contract=new Impl();ck(contract.value()==67);
  PrivateChild c=new PrivateChild();ck(c.ra()==67&&PrivateChild.a()==68&&c.rb()==67&&c.b()==68); client.InstanceChild f=new client.InstanceChild();ck(f.run()==67&&f.code()==68);ck(new api.Facade().code()==67);
  FieldBase fb=new FieldChild();ck(FieldBase.value==67&&((FieldChild)fb).value==68&&fb.other==67&&FieldChild.other.equals("sub"));
  ck(StaticParent.get().intValue()==1&&StaticChild.get()==67&&StaticClean.get()==68);new ThrowsChild().read();new ThrowsClean().read();ck(new Rec(67).value()==67);ck(new NoAbstract(){}.value()==67);ck(new Concrete().code()==67);EarlyChild ec=new EarlyChild();ck(ec.observed==0&&ec.code==67);ck(new Printer().print((String)null).equals("String"));
  MessageStore good=new MessageStore();OptionalSaver saver=new OptionalSaver(good);ck(!saver.trySave("67",false)&&good.count()==0);ck(saver.trySave("67",true)&&good.count()==1);MessageStore bad=new SilentStore();ck(new OptionalSaver(bad).trySave("67",true)&&bad.count()==0);expect(NullPointerException.class,()->new OptionalSaver(null));
  System.out.println("casts=68:null:NPE:CCE; erasure=1; inherited=67");System.out.println("private-final=67:68:67:68; foreign=67:68; fields=67:68:67:sub");System.out.println("static=1:67:68; override-record=67; abstract=67:67; early=0:67; null-overload=String");System.out.println("LSP=false:0:true:1:true:0:NPE");
 }
}
```

Dispatch.java and PrivateFinalDemo.java manually transcribed from frozen article L62–93 and L252–270 (including comment in PrivateFinalDemo), terminal LF. Own local SHA256 da52c606414927e9b3791c5dd46812541990b2cb1acce2eff6676a9737bde461 and 1d75519638a84688b14b286030e35245474f832ab13d7bb048e1e5a951ececfd; remote fence content and local both 1149B/FNV15688c02 and 741B/FNVb4de7e3f respectively; not cryptographic source comparison.

```sh
cd /tmp/q06/probes
javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics -d out api/Origin.java api/Middle.java client/Chain.java client/Transit.java api/Back.java client/Direct.java api/Facade.java api/StaticBase.java client/InstanceChild.java api/Check.java Probe.java Dispatch.java PrivateFinalDemo.java
java -cp out Probe
java -cp out api.Check
java -cp out Dispatch
java -cp out PrivateFinalDemo
```
Compile and four JVM exit0, compiler stdout/stderr and JVM stderr empty. Actual Probe stdout:
```text
casts=68:null:NPE:CCE; erasure=1; inherited=67
private-final=67:68:67:68; foreign=67:68; fields=67:68:67:sub
static=1:67:68; override-record=67; abstract=67:67; early=0:67; null-overload=String
LSP=false:0:true:1:true:0:NPE
```
api.Check: chain=67:67:1:68; state=67; facade=67
Dispatch: derived:object / derived:string / base:static/derived:static / 67/68 / base:object/derived:object / 67 (six lines).
PrivateFinalDemo: 67:68:67:68.

Extra.java SHA256 ccb000c728936d98b1a3b9452f87f3c7b9e3101897042e5c0e8d31f03c815a59:
```java
public class Extra {
    interface Exportable { void export(); }
    interface Auditable { void audit(); }
    static class Document {}
    static class Report extends Document implements Exportable, Auditable {
        @Override public void export() {}
        @Override public void audit() {}
    }
    interface Named { default String label() { return "interface"; } }
    static class Parent { public String label() { return "class"; } }
    static class Child extends Parent implements Named {}
    static final class Fixed { int code(){return 67;} }
    public static void main(String[] args) {
        Document ref = new Report();
        if (!(ref instanceof Exportable) || !(ref instanceof Auditable) || Document.class.getSuperclass()!=Object.class || Object.class.getSuperclass()!=null) throw new AssertionError();
        if (!new Child().label().equals("class") || new Fixed().code()!=67) throw new AssertionError();
        boolean rejected=false;
        try { Probe.expect(NullPointerException.class, () -> {}); } catch (AssertionError expected) { rejected=true; }
        if (!rejected) throw new AssertionError("oracle accepts no-op");
        System.out.println("hierarchy=OK; class-default=class; final=67; oracle=OK");
    }
}
```
Separate javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics -cp out -d out Extra.java and java -cp out Extra exit0; stdout hierarchy=OK; class-default=class; final=67; oracle=OK. Oracle no-op rejection confirms test cannot pass silently.

## Separate negative sources
Each source saved neg/NAME.java with terminal LF. Separate output directory negative-out/NAME; javac --release 21 -encoding UTF-8 -XDrawDiagnostics -cp out -d negative-out/NAME neg/NAME.java. All22 exit1, empty stdout, one diagnostic error each, expected substring matched 22/22 (predeclared strings, no changes after run). Actual relevant diagnostic keys/causes:
| Name | Source | Observed key |
|---|---|---|
| Impossible | `class Impossible { Object f(){return (Integer) "67";} }` | inconvertible.types |
| ChildOnly | `class ChildOnly { int f(Probe.Parent p){return p.only();} }` | cant.resolve.location.args |
| ErasureReverse | `class ErasureReverse { static class P{void f(Object x){}} static class C extends P{<T> void f(T x){}} }` | name.clash.same.erasure.no.override |
| DirectOverride | `package client; class DirectOverride extends api.Origin {@Override public int hook(){return 68;}}` | method.does.not.override.superclass |
| StaticThrows | `class StaticThrows {static class P{static Number f() throws java.io.FileNotFoundException{return 67;}} static class C extends P{static Integer f() throws java.io.IOException{return 68;}}}` | override.meth.doesnt.throw |
| StaticAccess | `class StaticAccess {static class P{public static int f(){return 67;}} static class C extends P{protected static int f(){return 68;}}}` | override.weaker.access |
| StaticResult | `class StaticResult {static class P{static Number f(){return 67;}} static class C extends P{static Object f(){return 68;}}}` | override.incompatible.ret / cant.hide |
| CheckedCaller | `class CheckedCaller { void f(Probe.ThrowsBase p){p.read();}}` | unreported.exception.need.to.catch.or.throw |
| CloneAnnotation | `interface CloneAnnotation {@Override Object clone();}` | method.does.not.override.superclass |
| AbstractNew | `class AbstractNew { Object f(){return new Probe.NoAbstract();}}` | abstract.cant.be.instantiated |
| AbstractBeatsDefault | `class AbstractBeatsDefault extends Probe.AbstractCode implements Probe.Default {}` | does.not.override.abstract |
| ConstructorNotInherited | `class ConstructorNotInherited {static class P{P(){} P(int n){}} static class C extends P{} Object f(){return new C(67);}}` | cant.apply.symbol / arg.length.mismatch |
| PrivateField | `class PrivateField {int f(){return new api.Origin().state;}}` | report.access private |
| NullAmbiguous | `class NullAmbiguous {String f(){return new Probe.Printer().print(null);}}` | ref.ambiguous |
| SuperStatic | `class SuperStatic extends Probe.Parent {static int f(){return super.code();}}` | non-static.cant.be.ref |
| AbstractFinal | `abstract final class AbstractFinal {}` | illegal.combination.of.modifiers |
| PrivateAbstract | `abstract class PrivateAbstract {private abstract void f();}` | illegal.combination.of.modifiers |
| DefaultConflict | `class DefaultConflict {interface A{default int f(){return 67;}} interface B{default int f(){return 68;}} static class C implements A,B{}}` | types.incompatible / incompatible.unrelated.defaults |
| MultipleExtends | `class MultipleExtends extends Probe.Parent, Probe.Child {}` | expected '{' |
| PrimitiveReturn | `class PrimitiveReturn {static class P{int f(){return 67;}} static class C extends P{long f(){return 68;}}}` | override.incompatible.ret |
| PrivateStaticConflict | `class PrivateStaticConflict {static class P{public final int f(){return 67;}} static class C extends P{static int f(){return 68;}}}` | override.static |
| ForeignPublicConflict | `class ForeignPublicConflict {static class P{public static final int f(){return 67;}} static class C extends P{public int f(){return 68;}}}` | override.meth static,final |

Exact runner and separate probes are distinct. Fresh extra javac counts:24 (2 exit0,22 expected exit1),5 JVM exit0; runner separately13 javac and1 JVM. No unit-test equivalence, no local Gradle/JUnit/clean clone/all inline, no exhaustive generics/JPMS/classloader/binary evolution/JIT/GUI/HTTP/rendered anchor tests.
