# Q17 — independent adapted source units

Both bodies including final LF match the local Git hash-object values. See execution evidence for commands and outputs. No teaching sources modified. Local finally warning suppressions used only for the intentional transfer replacements. Exact exception oracle rejects missing/wrong class outside catch.

## EnumQ.java

Git blob `f020be29d12e9210e8825fa8a702b814a9bd0f72`.

~~~java
import java.util.*;
public class EnumQ {
    enum Empty {}
    enum Mode { A(67), B; final int code; int visits; Mode(){this(1);} Mode(int code){this.code=code;} }
    enum Other { A }
    enum Vararg { A; final int count; Vararg(int... xs){count=xs.length;} }
    enum Init { A; static final Integer BOX=67; static final int C=67; final Integer seen=helper(); final int constant=C; static Integer helper(){return BOX;} }
    interface Default { default int code(){return 67;} }
    enum DefaultMode implements Default { A { public int code(){return 1;} }, B }
    enum AbstractMode { A { int code(){return 67;} }; abstract int code(); }
    enum Display { PAID; public String toString(){return "status-"+name().toLowerCase(Locale.ROOT);} }
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static void exact(Class<? extends Throwable> expected,Runnable r){Throwable got=null;try{r.run();}catch(Throwable e){got=e;}ok(got!=null&&got.getClass()==expected);}
    public static void main(String[] args){
        Empty e=null;enum Local{A} ok(e==null&&Empty.values().length==0&&Local.A.name().equals("A"));Mode a=Mode.A,b=Mode.B,n=null;
        ok(a==Mode.valueOf("A")&&a.equals(Mode.A)&&!a.equals(Other.A)&&n!=a);exact(NullPointerException.class,()->n.equals(a));System.out.println("identity=OK; empty=0; local=A; null=NPE");
        Mode[] first=Mode.values();first[0]=b;ok(Mode.values()[0]==a&&a.compareTo(b)<0&&b.compareTo(a)>0&&a.code==67&&b.code==1&&Vararg.A.count==0);a.visits++;ok(Mode.valueOf("A").visits==1);System.out.println("values=isolated; order=declaration; overload=67,1; varargs=0; mutable=1");
        ok(Init.A.seen==null&&Init.BOX==67&&Init.A.constant==67);System.out.println("init=null,67,67");
        ok(DefaultMode.A.code()==1&&DefaultMode.B.code()==67&&AbstractMode.A.code()==67&&DefaultMode.class.isSealed()&&!Mode.class.isSealed()&&DefaultMode.A.getClass()!=DefaultMode.class&&DefaultMode.A.getDeclaringClass()==DefaultMode.class);System.out.println("bodies=1,67,67; sealed=true,false; declaring=OK");
        EnumSet<Mode> set=EnumSet.of(b,a);ok(new ArrayList<>(set).equals(List.of(a,b))&&!set.contains(null)&&!set.remove(null));exact(NullPointerException.class,()->set.add(null));EnumSet<Mode> empty=EnumSet.noneOf(Mode.class);EnumSet<Mode> copy=EnumSet.copyOf(empty);copy.add(a);Collection<Mode> typed=empty;ok(EnumSet.copyOf(typed).isEmpty()&&EnumSet.allOf(Empty.class).isEmpty());exact(IllegalArgumentException.class,()->EnumSet.copyOf(List.<Mode>of()));Iterator<Mode> it=set.iterator();set.remove(b);while(it.hasNext())it.next();System.out.println("set=order,null,empty-copy,IAE,iterator");
        EnumMap<Mode,String> map=new EnumMap<>(Mode.class);ok(map.get(a)==null&&!map.containsKey(a));EnumMap<Mode,String> emptyMap=new EnumMap<>(map);emptyMap.put(a,"x");ok(emptyMap.get(a).equals("x"));Map<Mode,String> typedMap=map;ok(new EnumMap<>(typedMap).isEmpty());map.put(b,"b");map.put(a,null);ok(map.get(a)==null&&map.containsKey(a)&&new ArrayList<>(map.keySet()).equals(List.of(a,b))&&!map.containsKey(null));exact(NullPointerException.class,()->map.put(null,"bad"));exact(IllegalArgumentException.class,()->new EnumMap<Mode,String>(Map.of()));Iterator<Mode> mi=map.keySet().iterator();map.remove(b);while(mi.hasNext())mi.next();System.out.println("map=order,absent/present-null,empty-copy,IAE,iterator");
        ok(Display.PAID.name().equals("PAID")&&Display.PAID.ordinal()==0&&Display.valueOf("PAID")==Display.PAID&&Display.PAID.toString().equals("status-paid"));exact(IllegalArgumentException.class,()->Display.valueOf("status-paid"));exact(NullPointerException.class,()->Display.valueOf(null));System.out.println("display="+Locale.getDefault()+":"+Display.PAID+":"+Display.PAID.name().toLowerCase());
    }
}
~~~

## ControlQ.java

Git blob `278f986286ba45ad23af7f9bd7bea468cf00131c`.

~~~java
import java.util.*;
public class ControlQ {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static void exact(Class<? extends Throwable> expected,Runnable r){Throwable got=null;try{r.run();}catch(Throwable e){got=e;}ok(got!=null&&got.getClass()==expected);}
    static int selects, arrays, sources, iterators, calls;
    static int[] arr(){arrays++;return new int[]{1,2};}
    static Iterable<Integer> iterable(){sources++;return ()->{iterators++;return List.of(3,4).iterator();};}
    static int select(){return ++selects;}
    static int call(){calls++;return 67;}
    @SuppressWarnings("finally") static int replaced(){try{return 1;}finally{return 67;}}
    @SuppressWarnings("finally") static int replacedYield(){return switch(1){default->{try{yield 1;}finally{yield 67;}}};}
    @SuppressWarnings("finally") static int replacedContinue(){int count=0;for(int i=0;i<3;i++){try{count++;continue;}finally{break;}}return count;}
    static int localLoop(){return switch(67){default->{int n=0;for(int i=0;i<4;i++){if(i==1)continue;if(i==2)break;n++;}yield n;}};}
    static int resultOrThrow(int n){return switch(n){case 1->67;default->throw new IllegalArgumentException();};}
    static int ret(int n){switch(n){case 1:return 1;case 2:return 67;default:return 0;}}
    static int da(boolean b){int n;if(b)n=67;else n=0;return n;}
    enum Stage{A,B} interface Mark{} enum Tagged implements Mark{A,B}
    static int legacy(Stage s){int n=0;switch(s){case A:n++;break;}return n;}
    static int qualified(Mark m){int qualifiedResult = switch(m){case Tagged.A->67;case null, default->0;};return qualifiedResult;}
    static int longRef(){Long n=67L; int numberResult = switch(n){case Long x -> x.intValue();};return numberResult;}
    static int boolRef(){Boolean b=true; int booleanResult = switch(b){case Boolean x -> x?1:0;};return booleanResult;}
    static int stringRef(){String s = new String("A"); int stringResult = switch(s){case "A"->67;default->0;};return stringResult;}
    static int constantRef(){final int K=67; byte b=67; int constantResult = switch(b){case K->67;default->0;};return constantResult;}
    public static void main(String[] args){
        Boolean nullable=null;exact(NullPointerException.class,()->{if(nullable)throw new AssertionError();});ok(!(false&&nullable));exact(NullPointerException.class,()->{if(true&&nullable)throw new AssertionError();});exact(NullPointerException.class,()->{if(false&nullable)throw new AssertionError();});String s=null;ok(!(s!=null&&s.length()>0));exact(NullPointerException.class,()->{if(s.length()>0&&s!=null)throw new AssertionError();});int[] right={0};exact(NullPointerException.class,()->{if(nullable|++right[0]>0)throw new AssertionError();});ok(right[0]==0);System.out.println("boolean=short-circuit,unbox,abrupt-left");
        StringBuilder t=new StringBuilder();int w=0;while(w++<1){t.append('w');continue;}int d=0;do{t.append('d');continue;}while(++d<2);for(int i=t.append('i').length(),j=t.append('j').length();i<5;i++,j=t.append('u').length()){t.append(j);continue;}int x=0;do{x++;break;}while(++x<2);ok(x==1&&t.toString().equals("wddij5u"));System.out.println("loops="+t+"; break-do="+x);
        int sum=0;for(int v:arr())sum+=v;for(int v:iterable())sum+=v;ok(sum==10&&arrays==1&&sources==1&&iterators==1);int[] a={1,2};for(int v:a)v=67;ok(a[0]==1);StringBuilder[] refs={new StringBuilder("A")};for(StringBuilder v:refs){v.append('B');v=new StringBuilder("C");}ok(refs[0].toString().equals("AB"));exact(NullPointerException.class,()->{for(int v:(int[])null){}});exact(NullPointerException.class,()->{for(int v:Arrays.asList((Integer)null)){}});System.out.println("foreach=10,once,copy,mutation,null");
        int n=0;block:{n++;if(n==1)break block;n=67;}ok(n==1&&replaced()==67&&replacedContinue()==1&&replacedYield()==67&&localLoop()==1);System.out.println("transfers=1,67,1,67,1");
        int v=switch(select()){case 1->67;default->0;};ok(v==67&&selects==1);switch(1){case 1->call();}ok(calls==1&&legacy(Stage.B)==0);int c=0;switch(67){default:c=0;break;case 67:c=67;break;}ok(c==67);System.out.println("switch=selector-once,discard,legacy,default-first");
        ok(longRef()==67&&boolRef()==1&&stringRef()==67&&qualified(Tagged.A)==67&&qualified(null)==0&&constantRef()==67&&resultOrThrow(1)==67);exact(IllegalArgumentException.class,()->resultOrThrow(0));exact(NullPointerException.class,()->legacy(null));System.out.println("literal-contexts=67,1,67,67,0,67; throw,NPE");
        ok(da(true)==67&&da(false)==0&&ret(2)==67);if(false)throw new AssertionError();boolean b=false;while(b)throw new AssertionError();int combined=0;for(String str:new String[]{null,"A","B","C",""}){if(str==null||str.isEmpty())continue;switch(str){case "A":combined+=1;break;case "B":continue;default:combined+=67;}combined+=10;}ok(combined==88);System.out.println("DA/reachability/combined=88");
    }
}
~~~
