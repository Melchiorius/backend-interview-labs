# Q15 — independent local adapted sources

Exact three probe bodies matched local FNV1a32 (JS UTF-16 code units); SHA-256 values measured in local run. Three harness bodies transcribed from local executed files; for Check compile with R67–101, R40–49, R111–117; GoodCheck with R241–254; NestedCheck with R268–286. Harness Check initial -Werror failed on auxiliaryclass warning; rerun excluded only auxiliaryclass. Other strict invocations in probes record.

## Q15A.java

Local SHA-256 `401827043a8c14edbfd30e51b21a233602c94340b297b8c296ada402ab539254`; FNV `d45cddfd`.

~~~java
public class Q15A {
    record State(int x) { static int count; static { count = 67; } static void inc() { count++; } int x(int d) { return x+d; } }
    record Names(int equals) {}
    record Holder<T>(T value) {}
    record Scores(int[] values) {}
    record Early(String name, int n) { Early { name = name.strip(); if (name() != null || n() != 0) throw new AssertionError(); System.out.println("early="+name()+":"+n()+",parameter="+name+":"+n); } }
    record Normal(int x) { Normal(int x) { if (x < 0) throw new IllegalArgumentException(); this.x=x; return; } }
    record Empty() {}
    record Over(int x) { Over() { this(67); } Over(String s) { this(); } }
    public record Public(int x) {}
    record Package(int x) {}
    private record Private(int x) {}
    static void ok(boolean b) { if(!b) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        State.inc(); ok(State.count==68 && new State(67).x(1)==68); System.out.println("state=68,overload=68");
        ok(new Names(67).equals()==67 && new Holder<String>(null).value()==null); System.out.println("equals-name=67,null=allowed");
        int[] a={67}; Scores s=new Scores(a); s.values()[0]=1; ok(a[0]==1); System.out.println("alias=1");
        Early e=new Early(" x ",67); ok(e.name().equals("x") && e.n()==67); System.out.println("after=x:67");
        ok(new Normal(67).x()==67); try {new Normal(-1);throw new AssertionError();}catch(IllegalArgumentException expected){} System.out.println("normal=67,unchecked=IAE");
        ok(new Empty().getClass().isRecord() && new Over("x").x()==67); System.out.println("empty=true,delegation=67");
        ok(java.lang.reflect.Modifier.isPublic(Public.class.getDeclaredConstructor(int.class).getModifiers()));
        ok(Package.class.getDeclaredConstructor(int.class).getModifiers()==0);
        ok(java.lang.reflect.Modifier.isPrivate(Private.class.getDeclaredConstructor(int.class).getModifiers())); System.out.println("implicit-access=public,package,private");
    }
}
~~~

## Q15B.java

Local SHA-256 `3d1424938077b19584db6968d6a7c5fcc30407d221ed67ce55e4f81e0e41df50`; FNV `04ffe557`.

~~~java
import java.lang.annotation.*;
import java.util.*;
public class Q15B {
    record A(int x) {} record B(int x) {} record Empty() {}
    record Box<T>(T x) {} record Mask(int x) { public int x(){return 0;} }
    record F(float x) {} record D(double x) {}
    record Prims(boolean z, byte b, short s, char c, int i, long l, float f, double d) {}
    record CopyIn(int[] x) { CopyIn {x=x.clone();} }
    interface Default { default int x(){return -1;} default int twice(){return 2*x();} }
    record WithDefault(int x) implements Default {}
    @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.RECORD_COMPONENT,ElementType.FIELD,ElementType.METHOD,ElementType.PARAMETER}) @interface Mark {}
    record Implicit(@Mark int x) {}
    record Explicit(@Mark int x) { Explicit(int x){this.x=x;} public int x(){return x;} }
    record Compact(@Mark int x) { Compact {if(x<0)throw new IllegalArgumentException();} }
    @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE_USE) @interface TypeOnly {}
    record TypeRecord(@TypeOnly String x) {}
    record Words(String... words) { Words(String... words){this.words=words;} }
    record Safe<T>(T... x) { @SafeVarargs Safe(T... x){this.x=x.clone();} }
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static String marks(Class<?> t) throws Exception {return t.getRecordComponents()[0].isAnnotationPresent(Mark.class)+","+t.getDeclaredField("x").isAnnotationPresent(Mark.class)+","+t.getDeclaredMethod("x").isAnnotationPresent(Mark.class)+","+t.getDeclaredConstructor(int.class).getParameters()[0].isAnnotationPresent(Mark.class);}
    public static void main(String[] args) throws Exception {
        ok(!new A(67).equals(new B(67)) && !new A(67).equals(null));
        Empty e=new Empty(),ee=new Empty();ok(e!=ee && e.equals(ee) && e.hashCode()==ee.hashCode());
        ok(new Box<String>(null).equals(new Box<Integer>(null)));System.out.println("class/null/empty/generic=OK");
        Mask m=new Mask(67);ok(m.x()==0 && m.equals(new Mask(67)) && !m.equals(new Mask(0)) && m.hashCode()==new Mask(67).hashCode() && m.toString().contains("x=67"));System.out.println("fields-not-accessor=OK");
        F f1=new F(Float.NaN),f2=new F(Float.intBitsToFloat(0x7fc00067));D d1=new D(Double.NaN),d2=new D(Double.longBitsToDouble(0x7ff8000000000067L));
        ok(f1.equals(f2)&&f1.hashCode()==f2.hashCode()&&d1.equals(d2)&&d1.hashCode()==d2.hashCode()&&!new F(-0f).equals(new F(+0f))&&!new D(-0d).equals(new D(+0d)));System.out.println("NaN/signed-zero=OK");
        Prims p=new Prims(true,(byte)1,(short)2,'a',67,8,1,1);
        ok(p.equals(new Prims(true,(byte)1,(short)2,'a',67,8,1,1))&&!p.equals(new Prims(false,(byte)1,(short)2,'a',67,8,1,1))&&!p.equals(new Prims(true,(byte)2,(short)2,'a',67,8,1,1))&&!p.equals(new Prims(true,(byte)1,(short)3,'a',67,8,1,1))&&!p.equals(new Prims(true,(byte)1,(short)2,'b',67,8,1,1))&&!p.equals(new Prims(true,(byte)1,(short)2,'a',68,8,1,1))&&!p.equals(new Prims(true,(byte)1,(short)2,'a',67,9,1,1))&&!p.equals(new Prims(true,(byte)1,(short)2,'a',67,8,2,1))&&!p.equals(new Prims(true,(byte)1,(short)2,'a',67,8,1,2)));System.out.println("all-primitives=OK");
        int[] a={67};CopyIn bad=new CopyIn(a);ok(!bad.equals(new CopyIn(bad.x())));bad.x()[0]=1;ok(bad.x()[0]==1 && a[0]==67);System.out.println("copy-in-only=false,leak=1");
        record Local<T>(T x) {} ok(new Local<>(67).x()==67 && new WithDefault(67).twice()==134);System.out.println("local=67,default=134");
        ok(marks(Implicit.class).equals("true,true,true,true")&&marks(Explicit.class).equals("true,true,false,false")&&marks(Compact.class).equals("true,true,true,true"));System.out.println("annotations="+marks(Implicit.class)+";"+marks(Explicit.class)+";"+marks(Compact.class));
        var rc=TypeRecord.class.getRecordComponents()[0];ok(!rc.isAnnotationPresent(TypeOnly.class)&&rc.getAnnotatedType().isAnnotationPresent(TypeOnly.class));System.out.println("type-use=OK");
        String[] x={"a"};Words w=new Words(x);x[0]="b";ok(w.words()==x&&w.words()[0].equals("b")&&new Words().words().length==0);Safe<String> safe=new Safe<>(x);x[0]="c";ok(safe.x()[0].equals("b"));safe.x()[0]="d";ok(safe.x()[0].equals("d"));System.out.println("varargs=alias,empty; safe-copy-in-only");
    }
}
~~~

## Q15I.java

Local SHA-256 `dd767f00b3adfa8cad564d1284fc16b9d93e59bbe82a0bb7bbcd17d875e5f6c6`; FNV `e35323de`.

~~~java
import java.util.*;
public class Q15I {
static class Base { private final int n=67; int value(){return n;} }
static final class MutableSub extends Base { int m=67; @Override int value(){return m;} }
static void validate(List<Integer> values){for(int n:values)if(n<0)throw new IllegalArgumentException("negative");}
static List<Integer> bad(List<Integer> input){validate(input);return List.copyOf(input);}
static List<Integer> good(List<Integer> input){List<Integer> owned=List.copyOf(input);validate(owned);return owned;}
record Value(int n) {}
static List<List<Value>> freeze(List<List<Counter>> input){
    return List.copyOf(input.stream().map(row->List.copyOf(row.stream().map(c->new Value(c.n)).toList())).toList());
}
static final class Node {
    final int n; Node left,right; Node(int n){this.n=n;}
    public boolean equals(Object o){return o instanceof Node x && n==x.n;}
    public int hashCode(){return Integer.hashCode(n);}
}
static Node copy(Node n, IdentityHashMap<Node,Node> memo){
    if(n==null)return null;
    Node existing=memo.get(n);if(existing!=null)return existing;
    Node result=new Node(n.n);memo.put(n,result);
    result.left=copy(n.left,memo);result.right=copy(n.right,memo);return result;
}
    static final class ChangingList extends AbstractList<Integer> {int calls;public int size(){return 1;}public Integer get(int i){if(i!=0)throw new IndexOutOfBoundsException(i);return calls++==0?67:-1;}}
    static final class Counter {int n;Counter(int n){this.n=n;}}
    record ListKey(List<Integer> values) {} record ArrayKey(int[] values) {}
    record Names(List<String> values) {Names{values=List.copyOf(values);}}
    static int exceptions;
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static void exact(Class<? extends RuntimeException> t,Runnable r){RuntimeException got=null;try{r.run();}catch(RuntimeException e){got=e;}ok(got!=null&&got.getClass()==t);exceptions++;}
    static void mutations(List<String> l){exact(UnsupportedOperationException.class,()->l.set(0,"x"));exact(UnsupportedOperationException.class,()->l.add("x"));exact(UnsupportedOperationException.class,()->{var it=l.listIterator();it.next();it.set("x");});exact(UnsupportedOperationException.class,()->l.subList(0,1).set(0,"x"));exact(UnsupportedOperationException.class,()->l.reversed().set(0,"x"));}
    public static void main(String[] args){
        MutableSub sub=new MutableSub();Base b=sub;ok(b.value()==67);sub.m=1;ok(b.value()==1);System.out.println("override=67:1");
        ok(bad(new ChangingList()).equals(List.of(-1))&&good(new ChangingList()).equals(List.of(67)));exact(IllegalArgumentException.class,()->good(List.of(-1)));System.out.println("validate-before-copy=-1; owned-first=67");
        List<String> source=new ArrayList<>(List.of("A","B")),view=Collections.unmodifiableList(source),snap=List.copyOf(view),owned=Collections.unmodifiableList(new ArrayList<>(source));
        source.set(0,"67");ok(view.equals(List.of("67","B"))&&snap.equals(List.of("A","B"))&&owned.equals(snap)&&view.reversed().equals(List.of("B","67")));source.add("C");ok(view.size()==3&&snap.size()==2&&owned.size()==2);mutations(view);mutations(snap);mutations(owned);System.out.println("view/set/size/derived=OK; mutators=15");
        System.out.println("copyOf(snap) identity observation="+(List.copyOf(snap)==snap));
        exact(NullPointerException.class,()->List.copyOf(null));exact(NullPointerException.class,()->Collections.unmodifiableList(null));exact(NullPointerException.class,()->List.copyOf(Arrays.asList("A",null)));exact(NullPointerException.class,()->List.of("A",null));
        var nullable=Collections.unmodifiableList(new ArrayList<>(Arrays.asList("A",null)));ok(nullable.get(1)==null);System.out.println("nullable-owned=OK; null-rejections=4");
        Counter c=new Counter(67);var row=new ArrayList<>(List.of(c,c));var input=new ArrayList<List<Counter>>(List.of(row));var shallow=List.copyOf(input);var frozen=freeze(input);shallow.get(0).get(0).n=1;row.add(new Counter(2));ok(c.n==1&&shallow.get(0).get(1).n==1&&shallow.get(0).size()==3&&frozen.equals(List.of(List.of(new Value(67),new Value(67)))));exact(UnsupportedOperationException.class,()->frozen.add(List.of()));exact(UnsupportedOperationException.class,()->frozen.get(0).add(new Value(1)));exact(NullPointerException.class,()->freeze(null));exact(NullPointerException.class,()->freeze(Arrays.asList((List<Counter>)null)));exact(NullPointerException.class,()->freeze(List.of(Arrays.asList((Counter)null))));System.out.println("nested-output-alias=1; frozen=67,67; null/write=5");
        var ns=new ArrayList<>(List.of("A"));Names n=new Names(ns);ns.add("B");ok(n.values().equals(List.of("A"))&&n.equals(new Names(n.values())));exact(UnsupportedOperationException.class,()->n.values().set(0,"B"));System.out.println("record-list-copy-invariant=OK");
        var li=new ArrayList<>(List.of(67));ListKey lk=new ListKey(li);Map<ListKey,String> lm=new HashMap<>();lm.put(lk,"v");int h=lk.hashCode();li.set(0,1);ok(!lk.equals(new ListKey(List.of(67))));System.out.println("list-key-observation="+h+":"+lk.hashCode()+":"+lm.get(lk));
        int[] ai={67};ArrayKey ak=new ArrayKey(ai);Map<ArrayKey,String> am=new HashMap<>();am.put(ak,"v");int ah=ak.hashCode(),ih=ai.hashCode();ai[0]=1;ok(ai.hashCode()==ih&&ak.equals(new ArrayKey(ai))&&!ak.equals(new ArrayKey(new int[]{1})));System.out.println("array-key-observation="+(ah==ak.hashCode())+":"+am.get(ak)+":"+ak.values()[0]);
        Node root=new Node(67),same=new Node(67),other=new Node(67);root.left=root;root.right=same;same.left=other;same.right=other;var memo=new IdentityHashMap<Node,Node>();Node out=copy(root,memo);ok(out!=root&&out.right!=same&&out.right.left!=other&&out.left==out&&out.right.left==out.right.right&&out!=out.right&&out.right!=out.right.left&&out.right.left.left==null&&copy(null,memo)==null&&memo.size()==3&&copy(root,memo)==out&&copy(root,new IdentityHashMap<>())!=out);System.out.println("identity-memo=3,cycle,shared,equal-distinct,null,fresh=OK");
        Number[] arr=new Integer[]{67};ok(arr.clone().getClass()==Integer[].class&&Arrays.copyOf(arr,2).getClass()==Integer[].class&&Arrays.copyOf(arr,2,Number[].class).getClass()==Number[].class);System.out.println("array-runtime-class=OK");
        System.out.println("exact-runtime-rejections="+exceptions);
    }
}
~~~

## Check.java

Local SHA-256 `531fa6a879fba39735f84d7abbb94b2c713046a83954840bec677028ab65a4ea`.

~~~java
class Check {
    interface Read { int value(); }
    record Impl(int value) implements Read {}
    static void ok(boolean b) { if (!b) throw new AssertionError(); }
    public static void main(String[] args) {
        Read r = new Impl(67);
        ok(r.value()==67 && r.getClass().getSuperclass()==Record.class && java.lang.reflect.Modifier.isFinal(r.getClass().getModifiers()));
        ok(new Person("x").age()==0);
        try { new Person(null, 0); throw new AssertionError(); } catch(NullPointerException expected) {}
        try { new Person("  ", 0); throw new AssertionError(); } catch(IllegalArgumentException expected) {}
        ok(new Ratio(67,1).numerator()==67);
        try { new Ratio(1,0); throw new AssertionError(); } catch(IllegalArgumentException expected) {}
        ok(new Temperature(0).fahrenheit()==32);
        System.out.println("record=final,super=Record,interface=67; Person=0,NPE,IAE; Ratio=67,IAE; Temperature=32");
    }
}
~~~

## GoodCheck.java

Local SHA-256 `9b41c4e240cda79d052a5321e055b9407174b0060842a7ffefc5ada66e9ca044`.

~~~java
class GoodCheck {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        int[] a={67}; Good g=new Good(a); a[0]=1;ok(g.values()[0]==67);g.values()[0]=2;ok(g.values()[0]==67);
        Good copy=new Good(g.values());ok(g.equals(copy)&&copy.equals(g)&&g.hashCode()==copy.hashCode()&&g.toString().equals(copy.toString()));
        ok(!g.equals(new Good(new int[]{1}))&&!g.equals(null));ok(new Good(new int[0]).values().length==0);
        try{new Good(null);throw new AssertionError();}catch(NullPointerException expected){}
        System.out.println("copy-in/out=67; reconstruct=true; equal hash/text; empty=0; null=NPE");
    }
}
~~~

## NestedCheck.java

Local SHA-256 `0c896e8b7e1aa4cf12b33bd0926954cfd0c83860992cbe91ec1d71ee398fde04`.

~~~java
class NestedCheck { public static void main(String[] args) { new RecordsInContainer().demo(); } }
~~~
