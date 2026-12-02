# Q04 — local execution record

OpenJDK/javac 21.0.12.1 Debian; LC_ALL=C.UTF-8; temporary /tmp/q04audit. No repo input modifications. Explicit javac counts: demo, Probe, StaticUse ordinary, ArticleAccount four successful; StaticUse Werror and 21 separate negatives rejected. Five successful Java launches. Negative sources and diagnostic keys below; positive probes summarized by exact behavior/hash and actual output, not byte-exact persisted full positive source here. Full exact protected demo in frozen repo.

## Exact demo

git hash-object ClassesAndObjectsDemo.java = 2c40dee06634fe46a3e184dbe12b55afb816deb3; SHA256 e2872dc95f473ee2ada88804239aaaf4f809062b600c60dea9bb18fe306be8c3. javac --release 21 -Xlint:all -d out ClassesAndObjectsDemo.java exit0, streams empty. java -cp out ClassesAndObjectsDemo and java ClassesAndObjectsDemo.java exit0, stderr empty, cmp identical 42 bytes; SHA256 fadef833254485f4f4b825e984654d3f99cf351afb67fbb15f9e99efeebc0073.

~~~text
first=77, second=1
created=3
CHECK PASSED
~~~

10 explicit check calls, 3 expectInvalid calls, not JUnit tests; protected final CreditAccount not the article nonfinal version.

## Probe.java (contextual adaptation)

Local git blob cbc2d864b154c0760b2a2c90e48ebd1dbeb0c57d, SHA256 c085b5c217db5da9bc0a24fea9c32329ec84b916d6492c40d86b70a8ca3ce749. javac --release 21 -Xlint:all -cp out -d out Probe.java exit0, stdout empty, 12 auxiliaryclass warnings on lines38,40,41 due solely to referencing the package-private auxiliary CreditAccount in ClassesAndObjectsDemo.java from a different source file. Do not attribute these warnings to original demo compilation. java -cp out Probe exit0 stderr empty, 40 lines (SHA256 44c1008d7a0980b8ef450bf5955ef0edd20af1b97a16f804b63ca8079a115130):

~~~text
alias=true:true
balance=77:10
null.owner=IllegalArgumentException
blank.owner=IllegalArgumentException
negative.open=IllegalArgumentException
rejected.count=2
zero.deposit=IllegalArgumentException
negative.withdraw=IllegalArgumentException
overdraw=IllegalStateException
balance.unchanged=77
overflow=ArithmeticException
huge.unchanged=9223372036854775807
array.object=true
counter=1:0:2
static.explicit=1
default.field=0
bare.return=67
point=67:0:true:67
zero.actual=00
explicit.super=67
unchecked.default=compiled
inner.param=true
record.canonical=67
initialized=67:69
chain=P0ICD
clone=true:67:1:1
constant=67
constant.trace=
active=68
declaring.trace=A
overload=int:long
factory=67
nest.private=67
factory.blank=IllegalArgumentException
abstract=67:68
final=AB:67:68:2
final.mutable=67
identity=true:false:true:true
escape.exception=IllegalStateException
escape.visible=true
~~~

Logic: exact demo account class initialized two balances67/10, alias deposit10, invalid null/blank/negative start, zero deposit, negative withdraw, overdraw and Long.MAX_VALUE overflow; checks balances/count. Counter two instances independent and static count2; explicit target value increment. EmptyPoint int field default; FixedPoint(67) success. BareReturn has final n assigned67 before return;. Point(int) delegates (x,0), copy ctor delegates (p.x,p.y), copy identity different. Parent(int... values) appends length; implicit and explicit noargs subclass each append0. NeedsInt parent called by Working super(67). CheckedParent throws IOException declared and CheckedChild declares it; UncheckedParent declares IllegalStateException, UncheckedChild implicit constructor compiles and runs, not a normative guarantee overriding literal §8.8.9. Nonprivate Inner on Probe outer: reflection confirms constructor first parameter Probe.class. Record Rec(int value) canonical. Initialized first67 second field/block+1 then ctor+1. Base constructor appends P, invokes overridden show() appending Child.value still0; child field67 then block I then Child(int) C then delegating Child() D. Cloned implements Cloneable, instance block increments static init, constructor increments static ctor; super.clone returns distinct value67 with counts1/1. Active.CONST=67 constant read via Qual has empty trace; Qual.go() declared in Active appends only A via Active static block, not Q in Qual. Converter overload int/long. Token private ctor, factory validation, nested sibling access both private constructor and field permitted. Abstract Shape with constructor/state/concrete accessor, Concrete() super67 and new Shape(68){} anonymous. FinalParent final builder mutable, final read67, static final code68 inherited, private final hidden() separate Child.hidden()=2; final Closed mutable field67. Object a/b new String("67"), runtime class String, identity false/equality true/same hash. Escape local anti-example stores this in static then throws, caught, leaked nonnull; no concurrency experiment.

## ArticleAccount.java

Local Git blob e991fb84865f9910f21c45170030e009fc9daa4b, SHA256 0ae6185f9f4c6fded75568bee59811ddee0a67a1cc012b703ed16f0f64e8296f. Nonfinal nested CreditAccount manually adapted from article L29–64, same checks, Math.addExact assignment and guarded withdraw, no count field. Construct A67/B10, alias A, deposit10 and withdraw3 on B. Catch exact IllegalArgumentException on null owner, blank owner, negative opening, zero deposit, negative withdraw; IllegalStateException on overdraft; ArithmeticException overflow. Assert balances77/7/Long.MAX_VALUE unchanged by rejected actions. Separate Defaults int/boolean/Object checked 0/false/null. VoidNamed class no constructor, method void VoidNamed sets n=67; assert default0 then call method67. javac --release 21 -Xlint:all -d out ArticleAccount.java exit0 empty streams; java -cp out ArticleAccount exit0 stderr empty; SHA256 f7f05143a35635ce0a88a01c53a8cf5b3fda1961650a7426a0e3cf1fda4f3c45:

~~~text
article-account=77:7:9223372036854775807
defaults=0:false:null
void-named=0:67
~~~

## StaticUse.java

Local Git blob 8aa37950262fcab12762604795a5a7f9d65b3af3, SHA256 2d996e4203fa85ca4586d9dc1a59913b5523eb31fde5df1f1d62a23df5126a2c. Exact source:

~~~java
class StaticUse {
 static StringBuilder trace=new StringBuilder();
 static class Marker {static String name(){return "Marker";}static void body(int n){trace.append("S");}}
 static Marker qualifier(){trace.append("Q:");return null;}
 static Marker bad(){trace.append("X");throw new IllegalStateException();}
 static int arg(){trace.append("A");return 67;}
 public static void main(String[] args){Marker absent=null;System.out.println(absent.name());String s=qualifier().name();System.out.println(trace+s);trace.setLength(0);try{bad().body(arg());throw new AssertionError();}catch(IllegalStateException expected){if(!trace.toString().equals("X"))throw new AssertionError(trace);System.out.println(trace+":ISE");}}
}
~~~

javac --release 21 -Xlint:static -XDrawDiagnostics -d out StaticUse.java exit0, stdout empty, stderr three compiler.warn.static.not.qualified.by.type at 7:85,7:114,7:178. Runtime exit0 stderr empty; SHA256 6d5ccf12b62f8d4de749f3f1ec05d205133353ca4124585f3dff9896cfdd3519:

~~~text
Marker
Q:Marker
X:ISE
~~~

Same compile with -Werror exit1, same 3 warnings plus compiler.err.warnings.and.werror, one error. Diagnostic categories compiler-specific.

## Separate language negatives

Each source below written as name.java + LF under neg/, compiled separately with javac --release 21 -XDrawDiagnostics -d neg/name.out neg/name.java. Each exit1, empty stdout, one diagnostic + 1 error summary; compact category extracted from actual stderr, not portable wording. IDs technical only.

### N01

~~~java
class N01 {int value; static void bad(){value++;}}
~~~

Observed compiler.err.non-static.cant.be.ref: kindname.variable, value.

### N02

~~~java
class N02 {int value; static void bad(){this.value++;}}
~~~

Observed compiler.err.non-static.cant.be.ref: kindname.variable, this.

### N03

~~~java
class N03 {N03(int x){} static void bad(){new N03();}}
~~~

Observed compiler.err.cant.apply.symbol / arg.length.mismatch.

### N04

~~~java
class N04 {String read(int x){return "";} int read(int x){return x;}}
~~~

Observed compiler.err.already.defined: kindname.method, read(int).

### N05

~~~java
class N05 {private int n;} class Outside05 {int read(N05 x){return x.n;}}
~~~

Observed compiler.err.report.access: n, private, N05.

### N06

~~~java
class N06 {N06(){this(67);} N06(int x){this();}}
~~~

Observed compiler.err.recursive.ctor.invocation.

### N07

~~~java
class N07 {N07(){int n=67;this(n);} N07(int x){}}
~~~

Observed compiler.err.call.must.be.first.stmt.in.ctor: this.

### N08

~~~java
class Parent08 {Parent08(int x){}} class N08 extends Parent08 {}
~~~

Observed compiler.err.cant.apply.symbol / arg.length.mismatch.

### N09

~~~java
abstract class N09 {static void bad(){new N09();}}
~~~

Observed compiler.err.abstract.cant.be.instantiated: N09.

### N10

~~~java
class N10 {N10(){return 67;}}
~~~

Observed compiler.err.prob.found.req / unexpected.ret.val.

### N11

~~~java
class N11 {int x; N11(){this(x);} N11(int x){}}
~~~

Observed compiler.err.cant.ref.before.ctor.called: x.

### N12

~~~java
final class N12 {} class Child12 extends N12 {}
~~~

Observed compiler.err.cant.inherit.from.final: N12.

### N13

~~~java
class Parent13 {final int read(){return 67;}} class N13 extends Parent13 {int read(){return 68;}}
~~~

Observed compiler.err.override.meth / final.

### N14

~~~java
class Parent14 {static final int code(){return 68;}} class N14 extends Parent14 {static int code(){return 67;}}
~~~

Observed compiler.err.override.meth / static,final.

### N15

~~~java
class Parent15 {private Parent15(){}} class N15 extends Parent15 {}
~~~

Observed compiler.err.report.access: Parent15(), private, Parent15.

### N16

~~~java
class Parent16 {Parent16(int... x){} Parent16(String... x){}} class N16 extends Parent16 {}
~~~

Observed compiler.err.ref.ambiguous.

### N17

~~~java
class Parent17 {Parent17() throws java.io.IOException {}} class N17 extends Parent17 {}
~~~

Observed compiler.err.unreported.exception.default.constructor: java.io.IOException.

### N18

~~~java
class N18 {private N18() {}} class Outside18 {N18 n=new N18();}
~~~

Observed compiler.err.report.access: N18(), private, N18.

### N19

~~~java
class N19 {final int x; N19(){return;}}
~~~

Observed compiler.err.var.might.not.have.been.initialized: x.

### N20

~~~java
class N20 {final StringBuilder b=new StringBuilder();void change(){b=new StringBuilder();}}
~~~

Observed compiler.err.cant.assign.val.to.var: final, b.

### N21

~~~java
record N21(int x) { static N21 bad(){return new N21();}}
~~~

Observed compiler.err.cant.apply.symbol / arg.length.mismatch.

