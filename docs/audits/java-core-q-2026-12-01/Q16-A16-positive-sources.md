# Q16 — independent local probe sources

Bodies below exact to the local Git hash-object values, including final LF. SealedQ and PatternsQ compiled with strict Java 21 flags; Warn compiled without -Werror for intentional fallthrough. First PatternsQ attempt contained duplicate bindings in a conjunction (own harness error); only binding names changed for final successful source. See probes record.

## SealedQ.java

Git blob `97a3b4b0d8e4b370607df97f682e23ffe1a1c369`.

~~~java
public class SealedQ {
    sealed interface R permits A,B {}
    non-sealed interface A extends R {} non-sealed interface B extends R {}
    static class Both implements A,B {} interface Other {} static class Shared implements A,Other {}
    sealed interface X permits AB {} sealed interface Y permits AB {} static final class AB implements X,Y {}
    sealed static class PrivateRoot permits Hidden { private PrivateRoot() {} } private static final class Hidden extends PrivateRoot {}
    sealed interface Generic<T> permits Text,Value {}
    record Text(String s) implements Generic<String> {}
    record Value<T>(T n) implements Generic<T> {}
    static int value(Generic<Integer> g) { return switch(g) { case Value<Integer> v -> v.n(); }; }
    sealed interface Task permits OpenTask { int run(); }
    @FunctionalInterface non-sealed interface OpenTask extends Task {}
    static int code(){return 67;}
    sealed interface Kind permits Plain,Fancy,Item {}
    enum Plain implements Kind { A }
    enum Fancy implements Kind { A { @Override int code(){return 67;} }; int code(){return 0;} }
    record Item(int n) implements Kind {}
    sealed static class Root permits Leaf {} static final class Leaf extends Root {}
    static String classify(Root r) { return switch(r) { case Leaf l -> "leaf"; case Root x -> "root"; }; }
    sealed abstract static class AbstractRoot permits End {} static final class End extends AbstractRoot {}
    static int abstractClass(AbstractRoot r){return switch(r){case End e -> 67;};}
    sealed interface Auto {} record Word(String s) implements Auto {} static final class Marker implements Auto {}
    static String auto(Auto a){return switch(a){case Word(String s)->s;case Marker m->"marker";};}
    sealed interface Result permits Ok, Err, Pending {} record Ok(int value) implements Result {} record Err(String message) implements Result {}
    non-sealed static class Pending implements Result {int count; void increment(){count++;}} static final class Later extends Pending {}
    static String result(Result r){return switch(r){case Ok(int n)->"ok:"+n;case Err(String s)->"err:"+s;case Pending p->"pending";};}
    static void ok(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        R both=new Both(); ok(both instanceof A && both instanceof B); AB ab=new AB(); ok(ab instanceof X && ab instanceof Y); System.out.println("dag=true,true; two-parents=true,true");
        class Local implements A {} interface LocalInterface extends B {} R local=new Local();R anon=new A(){};R localInterface=new LocalInterface(){};ok(local instanceof A&&anon instanceof A&&localInterface instanceof B);ok(new Hidden() instanceof PrivateRoot);System.out.println("indirect-local/anonymous/private=OK");
        ok(value(new Value<>(67))==67); Generic<int[]> arr=new Value<>(new int[]{67});ok(arr instanceof Value<int[]>);System.out.println("generic=67; array-type=OK");
        OpenTask lambda=()->67,ref=SealedQ::code;Task t=lambda,tr=ref;Task anonymous=new OpenTask(){public int run(){return 68;}};class LocalTask implements OpenTask{public int run(){return 69;}};ok(t.run()==67&&tr.run()==67&&anonymous.run()==68&&new LocalTask().run()==69);System.out.println("SAM=67,67,68,69");
        ok(!Plain.class.isSealed()&&Fancy.class.isSealed()&&Fancy.A.code()==67&&new Item(67) instanceof Kind);enum LocalEnum{A{int code(){return 67;}};abstract int code();}record LocalRecord(int n){}ok(LocalEnum.A.code()==67&&new LocalRecord(67).n()==67);System.out.println("enum=false,true,67; local=67,67");
        ok(classify(new Root()).equals("root")&&classify(new Leaf()).equals("leaf")&&abstractClass(new End())==67);System.out.println("switch=root,leaf,67");
        R open=new Shared();ok(open instanceof Other&&((Other)open)!=null&&!(both instanceof Other));try{Other x=(Other)both;throw new AssertionError(x);}catch(ClassCastException expected){}System.out.println("cast=true,false,CCE");
        ok(auto(new Word("A")).equals("A")&&auto(new Marker()).equals("marker"));Later p=new Later();p.increment();ok(result(p).equals("pending")&&p.count==1&&result(new Ok(67)).equals("ok:67")&&result(new Err("bad")).equals("err:bad"));System.out.println("implicit=A,marker; result=ok:67,err:bad,pending; mutable=1");
    }
}
~~~

## PatternsQ.java

Git blob `8907a4be98381851c65e1ec74c4049427a9c18b3`.

~~~java
import java.util.List;
public class PatternsQ {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static boolean negOr(Object o){return !(o instanceof String s)||s.isEmpty();}
    static int binding(Object o){if(o instanceof String s){s="67";return Integer.parseInt(s);}return 0;}
    static int early(Object o){if(!(o instanceof String s))return -1;return s.length();}
    static boolean same(String s){return s instanceof String t;}
    static int guarded(Integer n){return switch(n){case Integer i when i>0->1;case 67->2;case Integer i->3;};}
    static int selects, guards, field;static int[] array={0};
    static Object select(Object o){selects++;return o;}
    static boolean check(String s,int len){guards++;return s.length()>len;}
    static String order(Object o){return switch(select(o)){case String s when check(s,3)->"first";case String s when check(s,0)->"second";default->"other";};}
    static boolean bump(){return ++field>0;}
    static int arrayEffect(Object o){return switch(o){case String s when ++array[0]>0->67;default->0;};}
    static int methodEffect(Object o){return switch(o){case String s when bump()->67;default->0;};}
    static Boolean nil(){return null;}
    static int nilGuard(Object o){return switch(o){case String s when nil()->67;default->0;};}
    static int finalGuard(Object o,int p){final int k;k=67;return switch(o){case Integer i when i==k&&i==p->67;default->0;};}
    record Box<T>(T value){} record R(String s){} record Pair(Object a,Object b){} record Point(int x,int y){} record Envelope(Point p){}
    static String infer(Box<String> b){if(b instanceof Box(var s))return s==null?"null":s.toUpperCase();return "no";}
    static String inferSwitch(Box<String> b){return switch(b){case Box(var s)->s==null?"null":s.toUpperCase();};}
    static int sum(Object o){return o instanceof Envelope(Point(var x,var y))?x+y:-1;}
    static StringBuilder log=new StringBuilder();
    record Trace(Object a,Object b){public Object a(){log.append('a');return a;}public Object b(){log.append('b');return b;}}
    record Count(int n){public int n(){log.append('n');return n;}}
    static int count(Object o){return switch(o){case Count(int n) when n<0->-1;case Count(int n)->n;default->0;};}
    static final AssertionError ACCESS=new AssertionError("access");static final IllegalStateException OTHER=new IllegalStateException("other");
    record Broken(int n){public int n(){throw ACCESS;}}
    static int brokenSwitch(Object o){return switch(o){case Broken(int n)->n;default->0;};}
    static boolean brokenInstance(Object o){return o instanceof Broken(int n);}
    static Object throwingSelector(){throw OTHER;}
    static boolean throwingGuard(){throw OTHER;}
    static int throwingBody(){throw OTHER;}
    static void exact(Class<? extends Throwable> type,Throwable identity,Throwable cause,Runnable r){Throwable got=null;try{r.run();}catch(Throwable e){got=e;}ok(got!=null&&got.getClass()==type&&(identity==null||got==identity)&&(cause==null||got.getCause()==cause));}
    sealed interface Answer permits Yes,No{} record Yes(Point p) implements Answer{} record No(String s) implements Answer{}
    static String answer(Answer a){return switch(a){case Yes(Point(int x,int y)) when x>0->"positive";case Yes(Point(int x,int y))->"yes";case No(String s)->"no";};}
    enum E{A,B} interface Marker{} enum G implements Marker{A} enum H implements Marker{B}
    static String enumCase(Marker m){return switch(m){case G.A->"A";case H.B->"B";default->"other";};}
    static int legacy(int n){int[] x={0};switch(n){case 1->x[0]++;}return x[0];}
    static int legacyEnum(E e){int[] x={0};switch(e){case A->x[0]++;}return x[0];}
    static int longSelector(Long l){return switch(l){case Long x->x.intValue();};}
    static int total(Object o){return switch(o){case Object x when true->67;};}
    static int totalNull(Object o){return switch(o){case Object x->67;case null->0;};}
    static int catchNull(Object o){return switch(o){case null,default->67;};}
    static int defaultFirst(int n){return switch(n){default->0;case 67->67;};}
    static int arrow(Object o){return switch(o){case String s->s.length();case Integer s->s;default->0;};}
    public static void main(String[] args){
        ok(negOr(67)&&negOr("")&&!negOr("x")&&binding("x")==67&&early("seven")==5&&early(null)==-1&&same("x")&&!same(null));System.out.println("flow=true,true,false; binding=67; early=5,-1; same=true,false");
        ok(legacy(67)==0&&legacyEnum(E.B)==0&&longSelector(67L)==67&&arrow(67)==67);System.out.println("legacy=0,0; Long=67; separate bindings=67");
        ok(guarded(67)==1&&guarded(-1)==3&&total("x")==67&&totalNull(null)==0&&totalNull("x")==67&&catchNull(null)==67&&defaultFirst(67)==67);System.out.println("guard/constant/total/null/default=OK");
        ok(order(67).equals("other")&&selects==1&&guards==0&&order("x").equals("second")&&selects==2&&guards==2);ok(finalGuard(67,67)==67);System.out.println("order=2:2:second; final=67");
        ok(arrayEffect("x")==67&&field==0&&array[0]==1);array[0]=0;ok(methodEffect("x")==67&&field==1&&array[0]==0);System.out.println("array=0:1; method=1:0");
        ok(infer(new Box<>("x")).equals("X")&&infer(new Box<>(null)).equals("null")&&inferSwitch(new Box<>("x")).equals("X")&&sum(new Envelope(new Point(6,7)))==13&&sum(new Envelope(null))==-1);System.out.println("generic=X,null,X; nested=13,-1");
        ok(new R(null) instanceof R(String s)&&s==null);ok(!(new Pair(null,67) instanceof Pair(String s,var b)));ok(new Pair(null,67) instanceof Pair(var s,var b)&&s==null);Object n=null;ok(!(n instanceof R(String r))&&!(n instanceof String t));System.out.println("nested-null=true,false,true; outer=false,false");
        ok(!(new Trace(67,"x") instanceof Trace(String s,var b)));System.out.println("short="+log);log.setLength(0);ok(count(new Count(67))==67);System.out.println("count="+log);
        exact(MatchException.class,null,ACCESS,()->brokenInstance(new Broken(1)));exact(MatchException.class,null,ACCESS,()->brokenSwitch(new Broken(1)));exact(AssertionError.class,ACCESS,null,()->new Broken(1).n());
        exact(IllegalStateException.class,OTHER,null,()->{switch(throwingSelector()){default->throw new AssertionError();}});exact(IllegalStateException.class,OTHER,null,()->{switch((Object)"x"){case String s when throwingGuard()->{}default->{}}});exact(IllegalStateException.class,OTHER,null,()->{switch((Object)"x"){case String s->throwingBody();default->{}}});exact(NullPointerException.class,null,null,()->nilGuard("x"));exact(NullPointerException.class,null,null,()->total(null));exact(MatchException.class,null,null,()->answer(new Yes(null)));System.out.println("exceptions=9 exact classes; accessor cause and direct/selector/guard/body identity OK");
        ok(answer(new Yes(new Point(1,2))).equals("positive")&&answer(new Yes(new Point(0,2))).equals("yes")&&answer(new No("x")).equals("no")&&enumCase(G.A).equals("A")&&enumCase(H.B).equals("B"));System.out.println("answer=positive,yes,no; enum=A,B");
    }
}
~~~

## Warn.java

Git blob `0ee72aa1e6596ec4a7bb1f6523a169a6a7939023`.

~~~java
class Warn {
    record Empty() {}
    static int f(Object o) {
        int n = 0;
        switch(o) {
            case String s: n++;
            case Empty(): n++; break;
            default: break;
        }
        return n;
    }
    public static void main(String[] args) { if(f("x")!=2||f(new Empty())!=1)throw new AssertionError();System.out.println(f("x")+":"+f(new Empty())); }
}
~~~
