# Q08 own execution 04

## Tracked exact run
Debian OpenJDK/javac21.0.12.1. In /tmp/q08/examples/core/equality manually recovered three inputs, each git hash-object matched frozen BASE before run: dfb68d46fd3ee17d6a2d2774d6a4e989eba08e89 (src/EqualityDemo.java), 89bdcf313ea57bce1d552ee2e826b1944aeb2246 (expected.stdout), c01290b8ad00c0516ce82ac7584a46ba9ece666d (verify.sh); README 68fe910a467b74e2c214af62a4e3aa917f21863a read. 
```sh
cd /tmp/q08/examples/core/equality
sha256sum src/EqualityDemo.java expected.stdout verify.sh > /tmp/q08/before.sha
bash -n verify.sh
env -u JAVA_TOOL_OPTIONS -u JDK_JAVA_OPTIONS -u _JAVA_OPTIONS LC_ALL=C bash verify.sh > /tmp/q08/runner.stdout 2>/tmp/q08/runner.stderr
sha256sum -c /tmp/q08/before.sha
cmp expected.stdout build/actual.stdout
mkdir -p /tmp/q08/strict
javac --release 21 -Xlint:all -Werror -d /tmp/q08/strict src/EqualityDemo.java
java -cp /tmp/q08/strict EqualityDemo > /tmp/q08/strict.stdout
cmp expected.stdout /tmp/q08/strict.stdout
```
All successful. Runner stdout18LF/717B SHA256 56e886f14b2a4cccffb7900e3d522f6737161adaf1370665a775d007c2214366; stderr0; before/after 3/3. Raw current input CI L583–600 exact remote fixture+marker after removing timestamps. Strict compile/run exact same17-line fixture. 18 explicit check calls, not JUnit.
Negative control: in /tmp/q08 copy source changing only this.label = Objects.requireNonNull(label); to this.label = label; SHA256 cb71168003a3710630c1a946cc88200af7af2b283ef59c7a5ddbfb065c2c904a. Strict compile success, direct java exit1, 5 prior stdout lines, AssertionError: ChildKey must reject null label at construction (EqualityDemo.check L22/main L185). Same modified source and original runner/fixture in separate control-tree: bash runner exit1 stdout0 same assertion. No tracked edit.
 
## Additional adapted probe
Source reproduced below from local script; local SHA256 2a0b01bea1b31748dc49c7966805e38261ef5e224e9b15922a2ee6ed5b8c0740. Transfer into report manually, no independent hash check of this transcription claimed.
```java
import java.util.*;
import java.math.BigDecimal;
public class Probe {
 static void ck(boolean b){if(!b)throw new AssertionError();}
 interface Action {void run() throws Throwable;}
 static void expect(Class<? extends Throwable> type,Action a){Throwable got=null;try{a.run();}catch(Throwable t){got=t;}ck(got!=null&&got.getClass()==type);}
 static class SameHash {public int hashCode(){return 67;}}
 static class Counted implements Cloneable {static int ct,init; int[] data={67}; {init++;} Counted(){ct++;} public Counted clone() throws CloneNotSupportedException{return (Counted)super.clone();}}
 static class NotCloneable { Object copy() throws CloneNotSupportedException{return super.clone();}}
 static class WrongKey {int id=67;public boolean equals(WrongKey other){return other!=null&&id==other.id;}}
 static class BadEq {int calls;public boolean equals(Object o){calls++;return false;}public int hashCode(){return 67;}}
 static class Parent {int id;Parent(int n){id=n;}public boolean equals(Object o){return o instanceof Parent p&&id==p.id;}public int hashCode(){return id;}}
 static class Child extends Parent {String color;Child(int n,String c){super(n);color=Objects.requireNonNull(c);}public boolean equals(Object o){return o instanceof Child c&&super.equals(c)&&color.equals(c.color);}public int hashCode(){return super.hashCode();}}
 static final class Subset {final int n;final String tenant;Subset(int n,String t){this.n=n;tenant=t;}public boolean equals(Object o){return o instanceof Subset s&&n==s.n&&tenant.equals(s.tenant);}public int hashCode(){return n;}}
 static final class Bytes {private final byte[] a;Bytes(byte[] a){this.a=a.clone();}public boolean equals(Object o){return o instanceof Bytes b&&Arrays.equals(a,b.a);}public int hashCode(){return Arrays.hashCode(a);}}
 record Payload(byte[] value){}
 static class Lock {static synchronized boolean held(){return Thread.holdsLock(Lock.class);}}
 public static void main(String[] args) throws Exception {
  Object a=null,b=null;ck(a==b);expect(NullPointerException.class,()->a.equals(b));Object obj=new Object();ck(obj.equals(obj)&&!obj.equals(new Object())&&!obj.equals(null));Number n=67;Class<? extends Number> clazz=n.getClass();ck(clazz==Integer.class&&Lock.held());SameHash sh=new SameHash();ck(sh.toString().endsWith("@43")&&System.identityHashCode(null)==0&&System.identityHashCode(sh)==System.identityHashCode(sh));System.out.println("identity=null:true/NPE; getClass=Integer; static-monitor=true; toString=@43");
  Counted c=new Counted(),d=c.clone();ck(c!=d&&c.data==d.data&&Counted.ct==1&&Counted.init==1);d.data[0]=68;ck(c.data[0]==68);d.data=new int[]{67};ck(c.data!=d.data);expect(CloneNotSupportedException.class,()->new NotCloneable().copy());int[] x={67},y=x.clone();y[0]=68;ck(x[0]==67);int[][] m={{67}},z=m.clone();ck(m!=z&&m[0]==z[0]);z[0][0]=68;ck(m[0][0]==68);System.out.println("clone=1:1; array=67:68; nonCloneable=CNSE");
  Object lock=new Object(),other=new Object();expect(IllegalMonitorStateException.class,()->lock.wait());expect(IllegalMonitorStateException.class,lock::notify);expect(IllegalMonitorStateException.class,lock::notifyAll);synchronized(other){expect(IllegalMonitorStateException.class,lock::notify);}synchronized(lock){expect(IllegalArgumentException.class,()->lock.wait(-1));expect(IllegalArgumentException.class,()->lock.wait(1,1000000));expect(IllegalArgumentException.class,()->lock.wait(1,-1));synchronized(lock){Thread.currentThread().interrupt();expect(InterruptedException.class,()->lock.wait());ck(!Thread.currentThread().isInterrupted()&&Thread.holdsLock(lock));Thread.sleep(1);ck(Thread.holdsLock(lock));boolean ready=true;while(!ready)lock.wait();lock.notify();lock.notifyAll();}}System.out.println("monitor=IMSE:4/IAE:3/preinterrupt-cleared/holds/sleep/ready");
  Integer i=67,ni=null;Boolean flag=true,nf=null,af=null;ck(i==67&&i.equals(67)&&flag==true&&nf==af&&16777217==16777216f);expect(NullPointerException.class,()->{boolean r=ni==67;});expect(NullPointerException.class,()->{boolean r=nf==true;});WrongKey wa=new WrongKey(),wb=new WrongKey();Object wide=wa;ck(wa.equals(wb)&&!wide.equals(wb)&&!Objects.equals(wa,wb));BadEq e=new BadEq();ck(Objects.equals(e,e)&&e.calls==0&&!Objects.equals(e,new BadEq())&&e.calls==1);ck(Objects.equals(null,null)&&!Objects.equals(null,e));System.out.println("mixed=OK; overload=true:false:false; identity-fast-path=0:1");
  Parent p=new Parent(67);Child ch=new Child(67,"red");ck(p.equals(ch)&&!ch.equals(p)&&p.hashCode()==ch.hashCode()&&ch.equals(ch));expect(NullPointerException.class,()->new Child(67,null));ck(Math.abs(Integer.MIN_VALUE-0)<=1&&!(Math.abs((long)Integer.MIN_VALUE-0)<=1));ck(Math.abs(67L-68)<=1&&Math.abs(68L-69)<=1&&Math.abs(67L-69)>1);Subset s1=new Subset(67,"a"),s2=new Subset(67,"a"),s3=new Subset(67,"b");ck(s1.equals(s2)&&s1.hashCode()==s2.hashCode()&&!s1.equals(s3)&&s1.hashCode()==s3.hashCode());System.out.println("asymmetry=true:false; constructor-null=NPE; near=old:true/new:false; subset-hash=OK");
  Comparator<Integer> bad=(l,r)->l-r,safe=Integer::compare;ck(bad.compare(Integer.MIN_VALUE,0)<0&&bad.compare(0,Integer.MIN_VALUE)<0&&safe.compare(Integer.MIN_VALUE,0)<0&&safe.compare(0,Integer.MIN_VALUE)>0);ck(Comparator.nullsFirst(safe).compare(null,67)<0);expect(NullPointerException.class,()->Integer.valueOf(67).compareTo(null));int[] vals={Integer.MIN_VALUE,0,67,68,Integer.MAX_VALUE};for(int l:vals)for(int r:vals)for(int t:vals){ck(Integer.signum(safe.compare(l,r))==-Integer.signum(safe.compare(r,l)));if(safe.compare(l,r)>0&&safe.compare(r,t)>0)ck(safe.compare(l,t)>0);if(safe.compare(l,r)==0)ck(Integer.signum(safe.compare(l,t))==Integer.signum(safe.compare(r,t)));}BigDecimal bd1=new BigDecimal("2.0"),bd2=new BigDecimal("2.00");Map<BigDecimal,String> tree=new TreeMap<>(),hash=new HashMap<>();tree.put(bd1,"a");ck("a".equals(tree.put(bd2,"b"))&&tree.size()==1&&"b".equals(tree.get(bd1))&&tree.containsKey(bd1)&&tree.containsKey(bd2));hash.put(bd1,"a");hash.put(bd2,"b");ck(hash.size()==2);System.out.println("compare=overflow/125 finite triples; tree=a:1:b:true; hash=2");
  ck(Arrays.equals(new double[]{Double.NaN},new double[]{Double.NaN})&&!Arrays.equals(new float[]{0f},new float[]{-0f}));Object[] ar={new int[]{67}},br={new int[]{67}},cr={new long[]{67}};ck(Arrays.deepEquals(ar,br)&&!Arrays.deepEquals(ar,cr)&&Arrays.deepHashCode(ar)==Arrays.deepHashCode(br)&&Objects.deepEquals(new int[]{67},new int[]{67}));ck(Arrays.equals((int[])null,(int[])null)&&!Arrays.equals((int[])null,new int[]{67})&&Arrays.hashCode((int[])null)==0&&Arrays.deepHashCode(null)==0);byte[] raw={67};Bytes k=new Bytes(raw);Map<Bytes,String> map=new HashMap<>();map.put(k,"ok");raw[0]=68;ck("ok".equals(map.get(new Bytes(new byte[]{67}))));ck(!new Payload(new byte[]{67}).equals(new Payload(new byte[]{67})));Map<String,Integer> identity=new IdentityHashMap<>();identity.put(new String("67"),1);identity.put(new String("67"),2);ck(identity.size()==2);ck(Double.valueOf(Double.NaN).equals(Double.NaN)&&!Double.valueOf(0d).equals(-0d));System.out.println("array=NaN:true/zero:false/deep:true:false; defensive-key=OK; record=false; identity-map=2");
 }
}
```
```sh
cd /tmp/q08
javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d probes/out probes/Probe.java
java -cp probes/out Probe
```
Exit0/0, compiler stdout/stderr and JVM stderr empty. Output7 lines SHA256 93340e131d2eb1777f83282a0e601ad05af42b5986f9b52a72437ed94def6194:
```text
identity=null:true/NPE; getClass=Integer; static-monitor=true; toString=@43
clone=1:1; array=67:68; nonCloneable=CNSE
monitor=IMSE:4/IAE:3/preinterrupt-cleared/holds/sleep/ready
mixed=OK; overload=true:false:false; identity-fast-path=0:1
asymmetry=true:false; constructor-null=NPE; near=old:true/new:false; subset-hash=OK
compare=overflow/125 finite triples; tree=a:1:b:true; hash=2
array=NaN:true/zero:false/deep:true:false; defensive-key=OK; record=false; identity-map=2
```
Actual javap -c java.util.Objects equals branch 2: if_acmpeq 17; different nonnull branch 11: invokevirtual Object.equals. No universal invocation count claim. No real wait release/reacquisition, scheduler race, GC/finalization test; clone counts first construction only, comparator finite triple check not proof.

Extra.java local SHA256 dbf26078f3b16539c3e7157e7593ea33123b31c9f916b4abeece87b76bb8ff13:
```java
import java.util.*;
public class Extra {
 record Pair(int id,String code){}
 static final class AccountKey {final String tenant;final long number;AccountKey(String t,long n){tenant=Objects.requireNonNull(t);number=n;}public boolean equals(Object o){return o instanceof AccountKey k&&number==k.number&&tenant.equals(k.tenant);}public int hashCode(){return 31*tenant.hashCode()+Long.hashCode(number);}}
 static final class Mutable {int id=67;public boolean equals(Object o){return o instanceof Mutable m&&id==m.id;}public int hashCode(){return id;}}
 public static void main(String[] args){AccountKey a=new AccountKey("service",67),b=new AccountKey("service",67),c=new AccountKey("service",68);Set<AccountKey> set=new HashSet<>(List.of(a,b,c));Map<AccountKey,String> map=new HashMap<>();map.put(a,"found");if(a==b||!a.equals(b)||a.hashCode()!=b.hashCode()||set.size()!=2||!"found".equals(map.get(b)))throw new AssertionError();Pair p=new Pair(67,"X"),q=new Pair(67,"X");if(!p.equals(q)||p.hashCode()!=q.hashCode())throw new AssertionError();Mutable m=new Mutable();Map<Mutable,String> mm=new HashMap<>();mm.put(m,"stored");if(!mm.containsKey(m))throw new AssertionError();m.id=68;if(mm.containsKey(m)||mm.size()!=1)throw new AssertionError();Object o=new Object();if(o.getClass()!=Object.class)throw new AssertionError();System.out.println("value-key=false:true:true:2:found; scalar-record=true:true; mutable=true:false:1; Object.class=true");}
}
```
Separate javac --release 21 -Xlint:all -Werror -d probes/out probes/Extra.java and java -cp probes/out Extra successful. Output: value-key=false:true:true:2:found; scalar-record=true:true; mutable=true:false:1; Object.class=true. Map mutation behavior named JDK observation, not normative.
 
## Separate negative compiles
Each one-line source plus terminal LF, own output directory; javac --release 21 -XDrawDiagnostics -d out NAME.java. All12 exit1, stdout empty, one error each. Initial11 predicted keys matched10/11; BadClass expected incompatible.types, actual prob.found.req with inconvertible.types detail, semantic reason checked, no change to initial expectation. Additional BadAccess weak access rejection recorded separately, no predeclared substring score. Source SHA256 from local execution; manually transferred source.
| Name | Source | Predicted | Observed | Local SHA256 |
|---|---|---|---|---|
| BadStringInteger | `class BadStringInteger { boolean f(String a,Integer b){return a==b;} }` | incomparable.types | incomparable.types | `56bf583c4d672bf44f96ff714e0b1f0fd0dc6e74a27bc6abc19f8fbe5e512a1b` |
| BadIntegerLong | `class BadIntegerLong {boolean f(Integer a,Long b){return a==b;}}` | incomparable.types | incomparable.types | `b47c47ff2ff9e4d1121fa22a9bbc2b561959a8dc013c5025862bad5389994e75` |
| BadBoolean | `class BadBoolean {boolean f(){return 67==true;}}` | incomparable.types | incomparable.types | `3ffeea4ab884f83df594573ac8aa59a7a15d9b719f0619f42c240f4edb699e80` |
| BadPrimitive | `class BadPrimitive {boolean f(int a){return a.equals(67);}}` | cant.deref | cant.deref | `8fb7d37cfd5f33c1f11b33cabb595bbc9b67c3d12ae159d5efb09a485e2d25eb` |
| BadClass | `class BadClass {Class<Integer> f(Number n){return n.getClass();}}` | incompatible.types | prob.found.req / inconvertible.types | `bfe18cc31cc82e54debb5c2d8d60714cf3ff1c58f4e1fb3bd4f8facd101e253a` |
| BadOverride | `class BadOverride {@Override public boolean equals(BadOverride x){return true;}}` | method.does.not.override.superclass | method.does.not.override.superclass | `6b338179dbd40e9eed7e6908ceff24a3450a2674da1c027fc4d589e152ece5dc` |
| BadClone | `class BadClone {Object f(Object o)throws Exception{return o.clone();}}` | report.access | report.access | `c46a422d0388e478a479c264de9d31617aa2d842b934e6a6a34dca2b05469337` |
| BadMarker | `class BadMarker {Object f(Cloneable c){return c.clone();}}` | cant.resolve.location.args | cant.resolve.location.args | `05b64fcdbd84c6922e7775cf7e7f5d27949b3c7a68eb2036eb1d8f9e11bdd0a4` |
| BadFinal | `class BadFinal {public Class<?> getClass(){return BadFinal.class;}}` | override.meth | override.meth / final | `f40741ab261b2407e0413468860c33a7d3eeb7824164e1314d52f82a3cb6b4b1` |
| BadArray | `class BadArray {boolean f(){return java.util.Arrays.deepEquals(new int[]{67},new int[]{67});}}` | cant.apply.symbol | cant.apply.symbol | `7475d7ce217939d06e49ba9b256f8064be7e0bc8b7fb0ea34b16b2b4e217747f` |
| BadArrayCatch | `class BadArrayCatch {void f(){try{int[] a={67};a.clone();}catch(CloneNotSupportedException e){}}}` | except.never.thrown.in.try | except.never.thrown.in.try | `2d67612a2480db8713d25a338e3f97985b2e6db40e3f2f910ef5f63bf4b64347` |
| BadAccess | `class BadAccess {boolean equals(Object o){return true;}}` | additional; no predeclared substring | override.weaker.access | `ff7088e4e8981af2d490365d38c5188982060d75143dadb872ca35fe59813c8b` |

All 12 semantic reasons verified; never claim 12/12 predeclared diagnostic matches. No full G1 file rerun, all snippets, alternate JDK/maps, local Gradle/JUnit, actual concurrency/GC/ORM/GUI.
