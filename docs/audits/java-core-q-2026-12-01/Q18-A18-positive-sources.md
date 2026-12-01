# Q18 independent adapted source units

Exact source bodies (including final LF) verified against local git hash-object. See probes for observed stdout and commands. These are isolated audit sources, not additions to the teaching examples. OpsQ suppresses only the intentional static-through-expression warning.

## SyntaxQ.java

Git blob `2fd7def3ef4d9a1daeb02fcfa57e138ba6378968`.

~~~java
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.List;
import java.awt.*;
import java.util.Map.*;
import static java.util.Map.Entry.*;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.function.*;
public class SyntaxQ {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    int n=67;
    int scope(){int pre=n; int n=7; class Local{int f(){int n=67;return n;}} ok(new Local().f()==67&&n==7&&this.n==67);{int x=1;ok(x==1);}{int x=2;ok(x==2);} return pre;}
    static int da(){int n;if(true)n=67;return n;}
    static int capture(boolean b){int n;if(b)n=67;else n=68;IntSupplier f=()->n;return f.getAsInt();}
    static class A { static int f(){return 67;} }
    static class B extends A { static int f(){return 68;} }
    static String type(String x){return "String";}
    static String type(Object x){return "Object";}
    public static void main(String[] args) throws Exception {
        int var=67; ok(var==67&&new SyntaxQ().scope()==67&&da()==67);ok(capture(true)==67&&capture(false)==68);ok(A.f()==67&&B.f()==68);System.out.println("scope/DA/EF=67,67,68; hiding=67,68");
        Comparator<Entry<String,Integer>> cmp=comparingByKey(); ok(cmp.compare(java.util.Map.entry("a",67),java.util.Map.entry("b",68))<0);List<String> list=List.of("ok"); int java=67; java.util.List<String> typeContext=list;ok(java==67&&typeContext.getFirst().equals("ok"));System.out.println("imports=Entry,List; obscuring=67,ok");
        List<String> typed=new ArrayList<>();typed.add("x");var loose=new ArrayList<>();loose.add(67);var nil=(String)null;var anon=new Object(){int f(){return 67;}};ok(type(nil).equals("String")&&type(loose.getFirst()).equals("Object")&&anon.f()==67);System.out.println("var=String,Object,anonymous67");
        IntBinaryOperator sum=(var a,var b)->a+b;ok(sum.applyAsInt(60,7)==67);int total=0;for(var i=0;i<2;i++)total+=i;for(var i:List.of(33,34))total+=i;try(var stream=new ByteArrayInputStream(new byte[]{67})){ok(stream.read()==67);}ok(total==68);int[] box={0};Runnable r=()->box[0]++;r.run();ok(box[0]==1);System.out.println("var positions/capture referent=68,1");
        String literal="\\u005a";String translated="\u005a";ok(literal.length()==6&&translated.equals("Z"));
        // translated newline: \u000a System.out.println("unicode=67");
        ok(literal.charAt(0)==92);System.out.println("unicode eligibility=6,Z");
    }
}
~~~

## OpsQ.java

Git blob `6c06ff9602851f404e9827992a4365735847f8e7`.

~~~java
import java.util.function.IntSupplier;
public class OpsQ {
    static StringBuilder trace=new StringBuilder(); static int hits;
    static void ok(boolean b){if(!b)throw new AssertionError("trace="+trace+",hits="+hits);}
    static void exact(Class<? extends Throwable> c,Runnable r){Throwable x=null;try{r.run();}catch(Throwable e){x=e;}ok(x!=null&&x.getClass()==c);}
    static int fail(){trace.append('X');throw new IllegalStateException();}
    static int mark(String s,int x){trace.append(s);return x;}
    static int sum(int x,int y){return x+y;}
    static OpsQ recv(){trace.append('R');return null;}
    int call(int a,int b){return a+b;}
    static int staticCall(int a){return a;}
    static int index(){hits++;return 0;}
    static int rhs(){hits++;return 67;}
    static int badIndex(){throw new IllegalStateException();}
    static boolean hit(){hits++;return true;}
    static boolean failBool(){throw new IllegalStateException();}
    static String type(byte n){return "byte";} static String type(char n){return "char";} static String type(int n){return "int";} static String type(long n){return "long";} static String type(float n){return "float";} static String type(double n){return "double";} static String type(Integer n){return "Integer";}
    static int invoke(IntSupplier s){return s.getAsInt();} static int invoke(String s){return s.length();}
    static class NullText{public String toString(){return null;}}
    @SuppressWarnings("static") public static void main(String[] args){
        trace.setLength(0);exact(IllegalStateException.class,()->{int n=fail()+mark("Y",1);});ok(trace.toString().equals("X"));trace.setLength(0);exact(IllegalStateException.class,()->sum(fail(),mark("Y",1)));ok(trace.toString().equals("X"));trace.setLength(0);exact(NullPointerException.class,()->recv().call(mark("A",1),mark("B",2)));ok(trace.toString().equals("RAB"));trace.setLength(0);ok(recv().staticCall(mark("A",67))==67&&trace.toString().equals("RA"));System.out.println("eval=X,X,RAB,RA");
        byte b=127;char c=0;Integer boxed=67;ok(type(b++).equals("byte")&&b==-128&&type(--c).equals("char")&&c==65535&&type(boxed++).equals("Integer")&&boxed==68);Integer nil=null;Integer[] nn={nil};exact(NullPointerException.class,()->nn[0]++);ok(nn[0]==null);int v=4;v=v++;ok(v==4);System.out.println("inc=byte:-128,char:65535,Integer:68,null,4");
        int[] absent=null,empty={},a={67};hits=0;exact(NullPointerException.class,()->absent[index()]=rhs());ok(hits==2);hits=0;exact(NullPointerException.class,()->absent[index()]+=rhs());ok(hits==1);hits=0;exact(ArrayIndexOutOfBoundsException.class,()->empty[index()]=rhs());ok(hits==2);hits=0;exact(ArrayIndexOutOfBoundsException.class,()->empty[index()]+=rhs());ok(hits==1);hits=0;exact(IllegalStateException.class,()->a[badIndex()]=rhs());ok(hits==0);hits=0;a[index()]+=(a[0]=1);ok(a[0]==68&&hits==1);byte dest;ok(type(dest=67).equals("byte")&&dest==67);System.out.println("array=2,1,2,1,0,saved68:1; assignment byte");
        int n=67000;long late=n*100000,early=(long)n*100000;ok(late==-1889934592L&&early==6700000000L&&type((short)1+(short)2).equals("int")&&type(1+2L).equals("long")&&type(1L+2f).equals("float")&&type(1f+2d).equals("double"));System.out.println("promotion="+late+","+early);
        int im=Integer.MIN_VALUE,minus=-1,zero=0;long lm=Long.MIN_VALUE,lzero=0;ok(im/minus==im&&lm/minus==lm&&im%minus==0&&lm%minus==0&&7/-3==-2&&7%-3==1&&-7/3==-2&&-7%3==-1&&Math.floorDiv(-7,3)==-3);exact(ArithmeticException.class,()->{int y=67/zero;});exact(ArithmeticException.class,()->{int y=67%zero;});exact(ArithmeticException.class,()->{long y=67L/lzero;});exact(ArithmeticException.class,()->{long y=67L%lzero;});System.out.println("division=MIN,MIN,0,0; 4 exact ArithmeticException");
        byte one=1;ok(type(one<<1).equals("int")&&type(1<<33L).equals("int")&&(1<<33L)==2&&(1<<-1)==Integer.MIN_VALUE&&(1L<<65)==2L&&(Integer.MIN_VALUE<<1)==0&&(-1>>1)==-1&&(-1>>>1)==Integer.MAX_VALUE);System.out.println("shift=int,2,MIN,2L,0,-1,MAX");
        Boolean nb=null;hits=0;ok(!(false&&nb)&&(true||nb)&&!(false&&hit())&&(true||hit())&&hits==0);exact(NullPointerException.class,()->{boolean r=nb&hit();});ok(hits==0);exact(NullPointerException.class,()->{boolean r=nb|hit();});ok(hits==0);exact(NullPointerException.class,()->{boolean r=nb^hit();});ok(hits==0);exact(IllegalStateException.class,()->{boolean r=failBool()&hit();});ok(hits==0);exact(IllegalStateException.class,()->{boolean r=failBool()|hit();});ok(hits==0);exact(IllegalStateException.class,()->{boolean r=failBool()^hit();});ok(hits==0);ok(!(false&hit())&&hits==1);hits=0;ok((true|hit())&&hits==1);hits=0;ok((false^hit())&&hits==1);exact(NullPointerException.class,()->{if(nb)throw new AssertionError();});System.out.println("boolean=skip0; eager1 each; six abrupt-left; null-if");
        for(boolean flag:new boolean[]{true,false}){byte small=67;ok(type(flag?small:2).equals("byte")&&type(flag?1:2).equals("int")&&type(flag?1:2.5).equals("double"));IntSupplier s=flag?()->67:()->68;ok(s.getAsInt()==(flag?67:68)&&invoke(flag?()->67:()->68)==(flag?67:68));}Integer missing=null;exact(NullPointerException.class,()->{int val=true?missing:67;});ok((false?missing:67)==67);System.out.println("conditional=byte,int,double; poly67/68; selected-null");
        Integer wrap=67;Boolean yes=true;Object p=null,q=null;ok(wrap==67&&yes==true&&p==q);exact(NullPointerException.class,()->{boolean k=missing==67;});ok(Double.NaN!=Double.NaN&&-0.0==0.0&&Double.compare(-0.0,0.0)<0&&Double.valueOf(Double.NaN).equals(Double.NaN)&&!Double.valueOf(-0.0).equals(0.0));System.out.println("equality=numeric,boolean,reference,NaN,signed-zero");
        Object str="x",obj=new NullText();ok((""+str+true+null+obj).equals("xtruenullnull"));int flags=0;flags|=4;ok((flags&4)!=0&&(flags^4)==0&&flags==4&&~0==-1&&!Boolean.FALSE&&type(+one).equals("int")&&type(-one).equals("int")&&one<67);final int k=67;Byte narrow=k;byte w=k;ok(narrow==67&&w==67&&(switch(k){case k->67;default->0;})==67);System.out.println("concat/bitwise/constant=OK");
        {int x=6;byte y=7;int res=x++ +(y+=(byte)x);ok(res==20&&x==7&&y==14);}{int x=6;byte y=7;int res=++x +(y+=(byte)x);ok(res==21&&x==7&&y==14);}{Boolean bx=null;int[] count={0};boolean r=false&&(bx|(++count[0]>0));ok(!r&&count[0]==0);}System.out.println("transfer=20,21,false:0");
    }
}
~~~
