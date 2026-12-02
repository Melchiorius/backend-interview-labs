# Q03 — own Java21 execution record

Debian OpenJDK/javac 21.0.12.1, LC_ALL=C, /tmp/q03audit temporary only. Local source hashes from git hash-object and sha256sum. Sources below transcribed into the audit record; not repo teaching/CI inputs. One compilation for each named source (except Warn twice with different flags). Each negative file independently compiled; no grouping as one negative test. 

## Exact ParametersDemo

git hash-object ParametersDemo.java = aa16e7151e27e5aea2f6ec1f8ad68bf489e6b95d (matches BASE), SHA256 c6a22fd12e008a24c779861f2b0ca16a0b1731d106d011bfbf774b87fea04fed. javac --release 21 -Xlint:all -d out ParametersDemo.java exit0, stdout/stderr empty. java -cp out ParametersDemo and java ParametersDemo.java both exit0/stderr empty, cmp identical. stdout SHA256 7d98e7a0876560ae4afb00534379a4fba31f45e23adf3a9aac6715d5874467d3:

~~~text
number=67, text=AB, array[0]=67
varargs original array[0]=67, overload=Object
CHECK PASSED
~~~

Shared ValuesAndReferencesDemo exact source read; retained Q01 local blob hash rechecked 66502911896d6801fccbdda7ab0b5f49e93316e7. No fresh local shared execution in Q03; current CI raw L337–343 observed. 

## Contextual adaptation Probe.java

Local Git blob c4b5952dee22a1db04f06a94118f9330393a9eba; SHA256 410f54294af9a3ea8c70d3ae967bbee95ff787115bfc3cade89cc51dbfeef19f. Class-level helpers and main statements, independent contexts grouped with renaming and explicit expected assertions, not exact standalone article fences. replaceNull observation denotes successful completion, not a proof of allocated object's state. Expanded changeFirst(1,2) completion distinguished from pack identity assertion. 

~~~java
class Probe {
 static void eq(String id, Object actual, Object expected){if(!java.util.Objects.equals(actual,expected))throw new AssertionError(id+":"+actual);System.out.println(id+"="+actual);}
 static void change(int n){n=100;}
 static void append(StringBuilder t){t.append("B");}
 static void replace(StringBuilder t){t=new StringBuilder("C");t.append("D");}
 static void swap(StringBuilder a,StringBuilder b){StringBuilder t=a;a=b;b=t;}
 static void aliases(StringBuilder a,StringBuilder b){a.append("B");eq("alias.identity",a==b,true);eq("alias.visible",b.toString(),"AB");a=new StringBuilder("C");b.append("D");}
 static void swapSlots(StringBuilder[] a){StringBuilder t=a[0];a[0]=a[1];a[1]=t;}
 static void changeElement(int[] a){a[0]=67;}
 static void replaceArray(int[] a){a=new int[]{100};}
 static void changeText(String s){s+="B";}
 static void increase(Integer n){n++;}
 static void replaceNull(StringBuilder t){t=new StringBuilder("N");}
 static void primitive(int n){throw new AssertionError("body reached");}
 static void primitivePair(int a,int b){throw new AssertionError("body reached");}
 static String m(String s){return "String";}
 static String m(Integer i){return "Integer";}
 static void changeFirst(int... a){if(a.length>0)a[0]=67;}
 static int[] pack(int... a){return a;}
 static String shape(Object... a){return a==null?"null-array":a.length+":"+(a.length==0?"empty":a[0]==null?"null-element":a[0].getClass().getSimpleName());}
 static String pair(int a,int b){return a+", "+b;}
 static class Target{final String name;Target(String name){this.name=name;}void call(int a,int b){trace.append(name);}static void stat(int a){trace.append("S");}}
 static Target receiver;static StringBuilder trace=new StringBuilder();
 static Target target(){trace.append("R");return receiver;}
 static Target failTarget(){trace.append("X");throw new IllegalStateException();}
 static int switchReceiver(){trace.append("1");receiver=new Target("B");return 67;}
 static int later(){trace.append("2");return 68;}
 static int fail(){trace.append("!");throw new IllegalStateException();}
 static String describe(Object o){return "Object";}static String describe(String s){return "String";}
 static class Base{String describe(Object x){return "Base:Object";}}
 static class Child extends Base{@Override String describe(Object x){return "Child:Object";}String describe(String x){return "Child:String";}}
 static int increment(int n){return n+1;}
 static int[] changedCopy(int[] source){int[] c=source.clone();c[0]=67;return c;}
 static void finalAppend(final StringBuilder b){b.append("B");}
 static Runnable capture(StringBuilder b){return ()->b.append("B");}
 static void expect(String id,Class<? extends Throwable> t,Runnable r){try{r.run();throw new AssertionError(id);}catch(Throwable e){if(e.getClass()!=t)throw new AssertionError(id,e);eq(id,e.getClass().getSimpleName(),t.getSimpleName());}}
 public static void main(String[] args){
  int n=67;change(n);eq("primitive",n,67);
  StringBuilder a=new StringBuilder("A"),b=new StringBuilder("B");append(a);eq("append",a.toString(),"AB");a=new StringBuilder("A");replace(a);eq("replace",a.toString(),"A");swap(a,b);eq("swap",a+":"+b,"A:B");aliases(a,a);eq("alias.caller",a.toString(),"ABD");
  a=new StringBuilder("A");StringBuilder[] slots={a,b};swapSlots(slots);eq("slots",(slots[0]==b)+":"+a+":"+b,"true:A:B");
  int[] ar={1,2};changeElement(ar);eq("array.change",ar[0],67);replaceArray(ar);eq("array.replace",ar[0]+":"+ar.length,"67:2");
  String s="A";changeText(s);eq("String",s,"A");Integer boxed=67;increase(boxed);eq("Integer",boxed,67);expect("Integer.null",NullPointerException.class,()->increase(null));
  replaceNull(null);eq("replaceNull","ok","ok");expect("body.null",NullPointerException.class,()->append(null));Integer missing=null;expect("unbox",NullPointerException.class,()->primitive(missing));
  eq("null.casts",m((String)null)+":"+m((Integer)null),"String:Integer");
  changeFirst(1,2);int[] input={1,2};changeFirst(input);eq("varargs.change",input[0],67);eq("varargs.identity",(pack(input)==input)+":"+(pack(67)!=pack(67))+":"+pack().length+":"+(pack((int[])null)==null),"true:true:0:true");expect("varargs.null",NullPointerException.class,()->changeFirst((int[])null));
  eq("shape.empty",shape(),"0:empty");eq("shape.arraynull",shape((Object[])null),"null-array");eq("shape.elementnull",shape((Object)null),"1:null-element");eq("shape.primitivearray",shape(new int[]{67,68}),"1:int[]");String[] strings={"A","B"};eq("shape.refarray",shape((Object[])strings),"2:String");eq("shape.refelement",shape((Object)strings),"1:String[]");Object[] cov=strings;expect("covariance",ArrayStoreException.class,()->cov[0]=67);
  int counter=0;eq("pair",pair(counter++,counter++),"0, 1");eq("counter",counter,2);
  receiver=new Target("A");trace.setLength(0);target().call(switchReceiver(),later());eq("receiver.capture",trace.toString(),"R12A");
  receiver=null;trace.setLength(0);expect("receiver.null",NullPointerException.class,()->target().call(later(),later()));eq("receiver.null.trace",trace.toString(),"R22");
  trace.setLength(0);expect("arg.failure",IllegalStateException.class,()->target().call(fail(),later()));eq("arg.failure.trace",trace.toString(),"R!");
  trace.setLength(0);expect("receiver.failure",IllegalStateException.class,()->failTarget().call(later(),later()));eq("receiver.failure.trace",trace.toString(),"X");
  trace.setLength(0);expect("unbox.first",NullPointerException.class,()->primitivePair(missing,later()));eq("unbox.first.trace",trace.toString(),"");
  Object arg="Java";eq("overload",describe(arg)+":"+describe("Java"),"Object:String");Base rec=new Child();eq("dispatch",rec.describe(arg)+":"+rec.describe("Java")+":"+((Child)rec).describe("Java"),"Child:Object:Child:Object:Child:String");
  int count=67;count=increment(count);eq("return",count,68);int[] original={1,2},copy=changedCopy(original);eq("defensive",original[0]+":"+copy[0]+":"+(original!=copy),"1:67:true");StringBuilder[] refs={new StringBuilder("A")},clone=refs.clone();clone[0].append("B");eq("shallow",(clone!=refs)+":"+(clone[0]==refs[0])+":"+refs[0],"true:true:AB");
  StringBuilder fin=new StringBuilder("A");finalAppend(fin);eq("final",fin.toString(),"AB");StringBuilder capt=new StringBuilder("A");capture(capt).run();eq("capture",capt.toString(),"AB");
 }
}
~~~

javac --release 21 -Xlint:all -d out Probe.java exit0 empty stdout/stderr; java -cp out Probe exit0 stderr empty. Actual stdout 45 lines (one run, 45 labelled observations); SHA256 5bcc2e72438fd5c4437596968215cef07449556c940e20386b08df1251e2f5b5.

~~~text
primitive=67
append=AB
replace=A
swap=A:B
alias.identity=true
alias.visible=AB
alias.caller=ABD
slots=true:A:B
array.change=67
array.replace=67:2
String=A
Integer=67
Integer.null=NullPointerException
replaceNull=ok
body.null=NullPointerException
unbox=NullPointerException
null.casts=String:Integer
varargs.change=67
varargs.identity=true:true:0:true
varargs.null=NullPointerException
shape.empty=0:empty
shape.arraynull=null-array
shape.elementnull=1:null-element
shape.primitivearray=1:int[]
shape.refarray=2:String
shape.refelement=1:String[]
covariance=ArrayStoreException
pair=0, 1
counter=2
receiver.capture=R12A
receiver.null=NullPointerException
receiver.null.trace=R22
arg.failure=IllegalStateException
arg.failure.trace=R!
receiver.failure=IllegalStateException
receiver.failure.trace=X
unbox.first=NullPointerException
unbox.first.trace=
overload=Object:String
dispatch=Child:Object:Child:Object:Child:String
return=68
defensive=1:67:true
shallow=true:true:AB
final=AB
capture=AB
~~~

## Warning and Werror: Warn.java

Local Git blob 721979561d32055390ec70124389c69a203cf4c3; SHA256 f956a4e8a1dd25a81aec3e74c1942484ed0dd8d8def81788e4270f9b9ea638f0.

~~~java
class Warn {static void shape(Object... a){System.out.println(a==null?"null-array":"not-null");} public static void main(String[] args){shape(null);}}
~~~

javac --release 21 -XDrawDiagnostics -d out Warn.java exit0, stdout empty, stderr:

~~~text
Warn.java:1:143: compiler.warn.inexact.non-varargs.call: java.lang.Object, java.lang.Object[]
1 warning
~~~

java -cp out Warn exit0 stderr empty; stdout `null-array`. Repeat javac --release 21 -XDrawDiagnostics -Werror -d out Warn.java exit1 stdout empty, stderr:

~~~text
Warn.java:1:143: compiler.warn.inexact.non-varargs.call: java.lang.Object, java.lang.Object[]
- compiler.err.warnings.and.werror
1 error
1 warning
~~~

## Static invocation through expression: StaticCall.java

Local Git blob 5daf5c22e5af7fbe2791ba5e36fe4c7ec2580752; SHA256 d529e0b0b3f1460276a1f20104cb6693e603b3f459ac41cc8a6701b7eaf3d840.

~~~java
class StaticCall {static StringBuilder trace=new StringBuilder();static StaticCall receiver(){trace.append("R");return null;}static int arg(){trace.append("A");return 67;}static void body(int x){trace.append("S");}public static void main(String[] args){receiver().body(arg());System.out.println(trace);}}
~~~

javac --release 21 -XDrawDiagnostics -d out StaticCall.java exit0 stdout/stderr empty. java -cp out StaticCall exit0 stderr empty stdout `RAS`. No -Xlint:static run for this source; not a claim there is never a warning.

## Ten negative sources

Each name.java with final LF; javac --release 21 -XDrawDiagnostics -d out name.java, all exit1, stdout empty, stderr diagnostic as below followed by `1 error`. IDs local technical probes, not historical findings.

### N01

~~~java
class N01 {static void m(String s){} static void m(Integer i){} void t(){m(null);}}
~~~

~~~text
N01.java:1:74: compiler.err.ref.ambiguous: m, kindname.method, m(java.lang.String), N01, kindname.method, m(java.lang.Integer), N01
1 error
~~~

### N02

~~~java
class N02 {void t(final StringBuilder x){x=new StringBuilder();}}
~~~

~~~text
N02.java:1:42: compiler.err.final.parameter.may.not.be.assigned: x
1 error
~~~

### N03

~~~java
class N03 {void m(int... x,int y){}}
~~~

~~~text
N03.java:1:26: compiler.err.varargs.must.be.last
1 error
~~~

### N04

~~~java
class N04 {void m(int... x,String... y){}}
~~~

~~~text
N04.java:1:26: compiler.err.varargs.must.be.last
1 error
~~~

### N05

~~~java
class N05 {void m(int... x){} void m(int[] x){}}
~~~

~~~text
N05.java:1:36: compiler.err.array.and.varargs: m(int[]), m(int...), N05
1 error
~~~

### N06

~~~java
class N06 {void m(int... x){} void t(){m(1L);}}
~~~

~~~text
N06.java:1:40: compiler.err.cant.apply.symbol: kindname.method, m, int[], long, kindname.class, N06, (compiler.misc.varargs.argument.mismatch: (compiler.misc.possible.loss.of.precision: long, int))
1 error
~~~

### N07

~~~java
class N07 {void t(StringBuilder x){Runnable r=()->x.append("B");x=new StringBuilder();}}
~~~

~~~text
N07.java:1:51: compiler.err.cant.ref.non.effectively.final.var: x, (compiler.misc.lambda)
1 error
~~~

### N08

~~~java
class N08 {void m(int x){} void t(){m(null);}}
~~~

~~~text
N08.java:1:37: compiler.err.cant.apply.symbol: kindname.method, m, int, compiler.misc.type.null, kindname.class, N08, (compiler.misc.no.conforming.assignment.exists: (compiler.misc.inconvertible.types: compiler.misc.type.null, int))
1 error
~~~

### N09

~~~java
class N09 {void m(int x){} void t(){m(67,68);}}
~~~

~~~text
N09.java:1:37: compiler.err.cant.apply.symbol: kindname.method, m, int, int,int, kindname.class, N09, (compiler.misc.arg.length.mismatch)
1 error
~~~

### N10

~~~java
class N10 {void t(Integer x){Runnable r=()->System.out.println(x);x++;}}
~~~

~~~text
N10.java:1:64: compiler.err.cant.ref.non.effectively.final.var: x, (compiler.misc.lambda)
1 error
~~~

Totals: 4 successful explicit javac (demo/Probe/Warn/StaticCall), 10 rejected language negatives plus 1 Werror (15 total). 5 successful Java invocations (demo twice, Probe, Warn, StaticCall). No extra test counts, no JUnit, no claim of CI execution of own probes. 
