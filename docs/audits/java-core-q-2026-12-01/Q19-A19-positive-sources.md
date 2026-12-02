# Q19 — independent adapted source units

Bodies including final LF match the local Git hash-object. ScopeMain/Scope/Child compiled jointly with the exact Direct/Foo article units and AssertQ. OptionalQ compiled separately. See execution evidence; no teaching sources changed.

## AssertQ.java

Git blob `836b07b9954c2f1156f829bf4cb93bde35936f5e`.

~~~java
import java.util.Objects;
import java.util.function.Supplier;
public class AssertQ {
    static final IllegalStateException FAIL=new IllegalStateException("fail");
    static int c,d,f,g;
    static void ok(boolean b){if(!b)throw new IllegalStateException("oracle");}
    static Throwable caught(Runnable r){try{r.run();return null;}catch(Throwable t){return t;}}
    static void exact(Class<? extends Throwable> k,Throwable t){ok(t!=null&&t.getClass()==k);}
    static boolean condition(boolean b){c++;return b;}
    static String detail(){d++;return "detail";}
    static boolean badCondition(){throw FAIL;}
    static String badDetail(){throw FAIL;}
    static class BadText {public String toString(){throw FAIL;}}
    static String text(){f++;return "text";}
    static Supplier<String> factory(){f++;return ()->{g++;return "fallback";};}
    public static void main(String[] args){
        boolean enabled=false;assert enabled=true;
        Throwable plain=caught(()->{assert false;});Throwable message=caught(()->{assert false:(Object)null;});Throwable cause=caught(()->{assert false:FAIL;});
        if(enabled){exact(AssertionError.class,plain);exact(AssertionError.class,message);exact(AssertionError.class,cause);ok(plain.getMessage()==null&&message.getMessage().equals("null")&&cause.getCause()==FAIL);}else ok(plain==null&&message==null&&cause==null);
        assert condition(true):detail();Throwable falseCase=caught(()->{assert condition(false):detail();});if(enabled){exact(AssertionError.class,falseCase);ok(c==2&&d==1);}else ok(falseCase==null&&c==0&&d==0);
        Boolean n=null;Throwable unbox=caught(()->{assert n;});if(enabled)exact(NullPointerException.class,unbox);else ok(unbox==null);
        Throwable bc=caught(()->{assert badCondition():detail();}),bd=caught(()->{assert false:badDetail();}),bt=caught(()->{assert false:new BadText();});ok(enabled?bc==FAIL&&bd==FAIL&&bt==FAIL:bc==null&&bd==null&&bt==null);ok(d==(enabled?1:0));
        Throwable ordinary=caught(()->{throw new AssertionError("manual");});exact(AssertionError.class,ordinary);Throwable hierarchy=caught(()->{try{throw new AssertionError();}catch(Exception e){throw new IllegalStateException("caught");}});exact(AssertionError.class,hierarchy);
        exact(NullPointerException.class,caught(()->Objects.requireNonNull(null)));System.out.println("assert="+enabled+"; counts="+c+":"+d+"; detail/cause/abrupt/mandatory=OK");
        String s=new String("value");ok(Objects.requireNonNull(s)==s&&Objects.requireNonNull(s,text())==s&&Objects.requireNonNull(s,factory())==s&&f==2&&g==0);Throwable missing=caught(()->Objects.requireNonNull(null,factory()));exact(NullPointerException.class,missing);ok(missing.getMessage().equals("fallback")&&f==3&&g==1);ok(Objects.requireNonNull(s,(String)null)==s&&Objects.requireNonNull(s,(Supplier<String>)null)==s);Throwable nullMsg=caught(()->Objects.requireNonNull(null,(Supplier<String>)null));exact(NullPointerException.class,nullMsg);ok(nullMsg.getMessage()==null);Throwable returnedNull=caught(()->Objects.requireNonNull(null,()->null));exact(NullPointerException.class,returnedNull);ok(returnedNull.getMessage()==null);ok(caught(()->Objects.requireNonNull(null,()->{throw FAIL;}))==FAIL);
        ok(Objects.requireNonNullElse(s,text())==s&&Objects.requireNonNullElseGet(s,factory())==s&&f==5&&g==1);ok(Objects.requireNonNullElse(s,null)==s&&Objects.requireNonNullElseGet(s,null)==s&&Objects.requireNonNullElseGet(s,()->null)==s);ok(Objects.requireNonNullElse(null,"fallback").equals("fallback")&&Objects.requireNonNullElseGet(null,()->"fallback").equals("fallback"));exact(NullPointerException.class,caught(()->Objects.requireNonNullElse(null,null)));exact(NullPointerException.class,caught(()->Objects.requireNonNullElseGet(null,null)));exact(NullPointerException.class,caught(()->Objects.requireNonNullElseGet(null,()->null)));String receiver=null;exact(NullPointerException.class,caught(()->Objects.requireNonNull(s,receiver::trim)));System.out.println("Objects="+f+":"+g+"; identity/null/receiver=OK");
        int a=0,b=0;assert ++a==1:++b;try{assert false:++b;}catch(AssertionError expected){}ok(a==(enabled?1:0)&&b==(enabled?1:0));System.out.println("transfer="+a+":"+b);
    }
}
~~~

## OptionalQ.java

Git blob `a302ce80284bea1ff1961607df794b7622aa0b39`.

~~~java
import java.io.IOException;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;
public class OptionalQ {
    static final IllegalStateException FAIL=new IllegalStateException("fail");
    static final IOException IO=new IOException("missing");
    static final Thread CALLER=Thread.currentThread();
    static int factories,gets,actions,storage,missing;
    static void ok(boolean b){if(!b)throw new IllegalStateException("oracle");}
    interface Task {void run() throws Throwable;}
    static Throwable caught(Task t){try{t.run();return null;}catch(Throwable x){return x;}}
    static void exact(Class<? extends Throwable> k,Task t){Throwable x=caught(t);ok(x!=null&&x.getClass()==k);}
    static String fail(){throw FAIL;}
    static Supplier<String> factory(){factories++;return ()->{gets++;ok(Thread.currentThread()==CALLER);return "fallback";};}
    static Consumer<String> actionFactory(){factories++;return s->actions++;}
    static Runnable emptyFactory(){factories++;return ()->actions++;}
    static Consumer<String> failFactory(){throw FAIL;}
    static Optional<String> store(){storage++;return Optional.empty();}
    static IOException missing(){missing++;return IO;}
    static class Source {int n;Optional<String> find(){return n++==0?Optional.of("Java"):Optional.empty();}}
    public static void main(String[] args) throws IOException {
        Optional<String> p=Optional.of("Java"),e=Optional.empty(),broken=null;
        ok(p.isPresent()&&e.isEmpty()&&Optional.of("").isPresent()&&Optional.of(0).isPresent()&&Optional.of(List.of()).isPresent()&&Optional.ofNullable(null).isEmpty());exact(NullPointerException.class,()->broken.isEmpty());exact(NullPointerException.class,()->Optional.of(null));System.out.println("presence=OK");
        ok(caught(()->p.orElse(fail()))==FAIL&&p.orElseGet(OptionalQ::fail).equals("Java"));String receiver=null;exact(NullPointerException.class,()->p.orElseGet(receiver::trim));ok(p.orElseGet(factory()).equals("Java")&&factories==1&&gets==0&&e.orElseGet(factory()).equals("fallback")&&factories==2&&gets==1);ok(e.orElse(null)==null&&e.orElseGet(()->null)==null);System.out.println("fallback=2:1,external-null,receiver-NPE");
        ok(p.get().equals("Java")&&p.orElseThrow().equals("Java")&&p.orElseThrow(()->IO).equals("Java")&&p.orElseThrow((Supplier<IOException>)null).equals("Java")&&p.orElseThrow(()->null).equals("Java")&&p.orElseThrow(()->{throw FAIL;}).equals("Java"));exact(NoSuchElementException.class,e::get);exact(NoSuchElementException.class,e::orElseThrow);ok(caught(()->e.orElseThrow(()->IO))==IO&&caught(()->e.orElseThrow(()->{throw FAIL;}))==FAIL);exact(NullPointerException.class,()->e.orElseThrow((Supplier<IOException>)null));exact(NullPointerException.class,()->e.orElseThrow(()->null));System.out.println("throw=NSEE,NPE,checked identity,skips");
        Function<Object,Integer> fn=x->67;Function<Object,Optional<Integer>> lookup=x->Optional.of(67);Optional<Number> a=p.map(fn),b=p.flatMap(lookup),c=Optional.<Number>empty().or(()->Optional.of(67));Predicate<Object> pred=x->true;Consumer<Object> consumer=x->actions++;Supplier<Integer> num=()->67;ok(a.orElseThrow().intValue()==67&&b.orElseThrow().intValue()==67&&c.orElseThrow().intValue()==67&&p.filter(pred).isPresent()&&Optional.<Number>empty().orElseGet(num).intValue()==67);p.ifPresent(consumer);ok(actions==1);System.out.println("variance=67,67,67");
        Optional<Optional<String>> nested=p.map(x->Optional.empty());ok(nested.isPresent()&&nested.get().isEmpty()&&p.flatMap(x->Optional.empty()).isEmpty()&&p.map(x->null).isEmpty());exact(NullPointerException.class,()->p.flatMap(x->null));exact(NullPointerException.class,()->e.or(()->null));int[] calls={0};p.map(x->{ok(Thread.currentThread()==CALLER);calls[0]++;return x;});Stream<String> stream=Stream.of("Java").map(x->{calls[0]++;return x;});ok(calls[0]==1);ok(stream.toList().equals(List.of("Java"))&&calls[0]==2);ok(e.map(x->{calls[0]++;return x;}).isEmpty()&&e.filter(x->{calls[0]++;return true;}).isEmpty()&&e.flatMap(x->{calls[0]++;return p;}).isEmpty()&&calls[0]==2&&caught(()->p.map(x->{throw FAIL;}))==FAIL);System.out.println("map/flat/filter=sync,lazy-stream,nested,empty-skips");
        for(Optional<String> opt:List.of(p,e)){exact(NullPointerException.class,()->opt.map(null));exact(NullPointerException.class,()->opt.flatMap(null));exact(NullPointerException.class,()->opt.filter(null));exact(NullPointerException.class,()->opt.or(null));}
        ok(p.orElseGet(null).equals("Java"));exact(NullPointerException.class,()->e.orElseGet(null));exact(NullPointerException.class,()->p.ifPresent(null));e.ifPresent(null);exact(NullPointerException.class,()->p.ifPresentOrElse(null,()->{}));e.ifPresentOrElse(null,()->{});p.ifPresentOrElse(x->{},null);exact(NullPointerException.class,()->e.ifPresentOrElse(x->{},null));
        factories=0;actions=0;p.ifPresentOrElse(actionFactory(),emptyFactory());e.ifPresentOrElse(actionFactory(),emptyFactory());ok(factories==4&&actions==2);ok(caught(()->p.ifPresentOrElse(failFactory(),emptyFactory()))==FAIL&&factories==4&&actions==2);ok(caught(()->p.ifPresent(x->{throw FAIL;}))==FAIL);System.out.println("null-callbacks=16; factories=4:2; abrupt=OK");
        ok(!p.stream().isParallel()&&!e.stream().isParallel()&&p.stream().count()==1&&e.stream().count()==0&&Stream.of(p,e,Optional.of("B")).flatMap(Optional::stream).toList().equals(List.of("Java","B")));exact(NullPointerException.class,()->Stream.of(p,broken).flatMap(Optional::stream).toList());System.out.println("stream=1:0,ordered,null-wrapper");
        IntSupplier is=()->67;LongSupplier ls=()->67L;DoubleSupplier ds=()->2.5;ok(OptionalInt.empty().orElseGet(is)==67&&OptionalLong.empty().orElseGet(ls)==67L&&OptionalDouble.empty().orElseGet(ds)==2.5&&OptionalInt.of(0).isPresent());int[] primitives={0};OptionalInt.of(67).ifPresent(x->primitives[0]+=x);OptionalLong.of(67L).ifPresent(x->primitives[0]+=(int)x);OptionalDouble.of(2.5).ifPresent(x->primitives[0]+=(int)x);ok(primitives[0]==136);Integer nil=null;exact(NullPointerException.class,()->OptionalInt.empty().orElseGet(()->nil));exact(NoSuchElementException.class,OptionalLong.empty()::getAsLong);exact(NoSuchElementException.class,OptionalDouble.empty()::getAsDouble);ok(Stream.of(OptionalInt.of(67),OptionalInt.empty()).flatMapToInt(OptionalInt::stream).boxed().toList().equals(List.of(67)));ok(OptionalDouble.of(Double.NaN).equals(OptionalDouble.of(Double.longBitsToDouble(0x7ff8000000000001L)))&&!OptionalDouble.of(-0.0).equals(OptionalDouble.of(0.0)));System.out.println("primitives=136,unbox,flatten,NaN,zero");
        ok(Optional.<String>empty().equals(Optional.<Integer>empty())&&Optional.empty().hashCode()==0&&Optional.of(0).hashCode()==0&&!Optional.of(0).equals(Optional.empty())&&Optional.of("same").equals(Optional.of(new String("same"))));List<Integer> list=new ArrayList<>(List.of(67));Optional<List<Integer>> alias=Optional.of(list),snapshot=Optional.of(List.of(67));int hash=alias.hashCode();ok(alias.equals(snapshot));list.add(68);ok(alias.orElseThrow()==list&&!alias.equals(snapshot)&&alias.hashCode()!=hash);System.out.println("equals/hash=shallow alias,empty hash0");
        Source source=new Source();Optional<String> saved=source.find();ok(saved.isPresent()&&saved.get().equals("Java"));exact(NoSuchElementException.class,()->source.find().get());ok(p.or(OptionalQ::store).orElseThrow(OptionalQ::missing).equals("Java")&&storage==0&&missing==0);ok(caught(()->e.or(OptionalQ::store).orElseThrow(OptionalQ::missing))==IO&&storage==1&&missing==1);ok(p.or(OptionalQ::store).orElseThrow((Supplier<IOException>)null).equals("Java"));exact(NullPointerException.class,()->e.or(OptionalQ::store).orElseThrow((Supplier<IOException>)null));ok(storage==2&&missing==1&&caught(()->e.or(()->{throw FAIL;}).orElseThrow(OptionalQ::missing))==FAIL&&missing==1);System.out.println("saved-local/transfer=hit,miss1:1,null-exception,storage failure");
    }
}
~~~

## ScopeMain.java

Git blob `233091008536414c7602341587bd0a2908bdb257`.

~~~java
public class ScopeMain {
    public static void main(String[] args){boolean x=false;assert x=true;System.out.println(x+":"+p.Scope.flag()+":"+p.Scope.Nested.flag()+":"+p.sub.Child.flag()+":"+p.Scope.class.desiredAssertionStatus()+":"+p.Scope.Nested.class.desiredAssertionStatus());}
}
~~~

## p/Scope.java

Git blob `9490fa9478a7d402235eb336f648c121e5bd6cc9`.

~~~java
package p;
public class Scope {
    public static boolean flag(){boolean x=false;assert x=true;return x;}
    public static class Nested {public static boolean flag(){boolean x=false;assert x=true;return x;}}
}
~~~

## p/sub/Child.java

Git blob `e0905c3ffbf0fc6df28ececdf98dbd803229ba39`.

~~~java
package p.sub;
public class Child {public static boolean flag(){boolean x=false;assert x=true;return x;}}
~~~
