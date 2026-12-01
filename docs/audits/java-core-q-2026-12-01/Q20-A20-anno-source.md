# Q20 independent AnnoQ source

Exact source matches local Git hash `086e3af945c921aacbc2068f095a7af84da30489` (see execution evidence). Adapted audit probe, not teaching source.

~~~java
import java.lang.annotation.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Function;

public class AnnoQ {
    @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE_USE) @interface UR {}
    @Retention(RetentionPolicy.CLASS) @Target(ElementType.TYPE_USE) @interface UC {}
    @Retention(RetentionPolicy.SOURCE) @Target(ElementType.TYPE_USE) @interface US {}
    @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.LOCAL_VARIABLE, ElementType.PARAMETER}) @interface DR {}
    @Retention(RetentionPolicy.CLASS) @Target({ElementType.LOCAL_VARIABLE, ElementType.PARAMETER}) @interface DC {}
    @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.FIELD,ElementType.TYPE_USE}) @interface Dual {}
    @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.RECORD_COMPONENT,ElementType.FIELD,ElementType.METHOD,ElementType.PARAMETER}) @interface Prop {}
    @interface Def {}
    @Retention(RetentionPolicy.RUNTIME) @interface Live {}
    @Retention(RetentionPolicy.CLASS) @interface Bin {}
    @Retention(RetentionPolicy.SOURCE) @interface Src {}
    @Target({}) @Retention(RetentionPolicy.RUNTIME) @interface Nested {int value() default 67;}
    @Retention(RetentionPolicy.RUNTIME) @interface Data {int[] v();Nested n() default @Nested;byte b() default 67;Class<?> c() default String.class;RetentionPolicy p() default RetentionPolicy.RUNTIME;}
    @Data(v=67) @Def @Live @Bin @Src static class D1 {}
    @Data(v={67}) static class D2 {}
    @Data(v={}) static class D0 {}
    @UR static class Typed<@UR T,@Def U> { @Dual String field; List<@UR String @UR []> @UR [] nested; }
    record Implicit(@Prop int x) {}
    record Explicit(@Prop int x) { Explicit(int x){this.x=x;} @Override public int x(){return x;} }
    record Compact(@Prop int x) { Compact {} }
    @Inherited @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE) @Repeatable(Tags.class) @interface Tag {String value();}
    @Inherited @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE) @interface Tags {Tag[] value();}
    @Tag("a") @Tag("b") static class Base { @Live public void work() {} }
    static class Child extends Base {}
    @Tag("c") static class Single extends Base { @Override public void work() {} }
    @Tags({}) static class Empty extends Base {}
    @Tag("i") interface MarkedInterface {}
    static class ImplementsMarked implements MarkedInterface {}
    @FunctionalInterface interface Operation {int apply(int x);}
    interface UnmarkedOperation {int apply(int x);}
    interface ObjectContract {@Override boolean equals(Object other);}
    @SafeVarargs AnnoQ(List<String>... lists) {}
    @SafeVarargs static int staticVarargs(List<String>... lists){return lists.length;}
    @SafeVarargs private int privateVarargs(List<String>... lists){return lists.length;}
    @SafeVarargs final int finalVarargs(List<String>... lists){return lists.length;}
    static void ok(boolean b){if(!b)throw new IllegalStateException("oracle");}
    static String values(Tag[] tags){return String.join(",",Arrays.stream(tags).map(Tag::value).toList());}
    static void repeat(Class<?> t,String single,boolean present,String declared,String byType,int container){Tag a=t.getAnnotation(Tag.class);ok(Objects.equals(a==null?null:a.value(),single)&&t.isAnnotationPresent(Tag.class)==present&&values(t.getDeclaredAnnotationsByType(Tag.class)).equals(declared)&&values(t.getAnnotationsByType(Tag.class)).equals(byType)&&t.getAnnotation(Tags.class).value().length==container);System.out.println(t.getSimpleName()+":"+single+":"+present+":"+declared+":"+byType+":"+container);}
    static void recordCheck(Class<?> t,boolean accessor,boolean parameter)throws Exception{RecordComponent c=t.getRecordComponents()[0];ok(c.isAnnotationPresent(Prop.class)&&t.getDeclaredField("x").isAnnotationPresent(Prop.class)&&c.getAccessor().isAnnotationPresent(Prop.class)==accessor&&t.getDeclaredConstructor(int.class).getParameters()[0].isAnnotationPresent(Prop.class)==parameter);System.out.println(t.getSimpleName()+":true:true:"+accessor+":"+parameter);}
    static String retention(@DR @DC @UR @UC @US String normal){@DR @DC @UR @UC @US String s="67"; Function<String,String> f=(@DR @DC @UR @UC @US String x)->x+s;return f.apply(normal);}
    public static void main(String[] args)throws Exception{
        Data a=D1.class.getAnnotation(Data.class),b=D2.class.getAnnotation(Data.class);int[] x=a.v();x[0]=0;ok(a.v()[0]==67&&a.equals(b)&&b.equals(a)&&a.hashCode()==b.hashCode()&&a.annotationType()==Data.class&&a.n().value()==67&&a.b()==67&&a.c()==String.class&&a.p()==RetentionPolicy.RUNTIME&&D0.class.getAnnotation(Data.class).v().length==0);int expected=((127*"v".hashCode())^Arrays.hashCode(a.v()))+((127*"n".hashCode())^a.n().hashCode())+((127*"b".hashCode())^Byte.hashCode(a.b()))+((127*"c".hashCode())^a.c().hashCode())+((127*"p".hashCode())^a.p().hashCode());ok(a.hashCode()==expected);System.out.println("data=67:true:true:67:0; hash formula OK");
        ok(D1.class.isAnnotationPresent(Live.class)&&!D1.class.isAnnotationPresent(Def.class)&&!D1.class.isAnnotationPresent(Bin.class)&&!D1.class.isAnnotationPresent(Src.class));ok(retention("x").equals("x67"));Parameter p=AnnoQ.class.getDeclaredMethod("retention",String.class).getParameters()[0];ok(p.isAnnotationPresent(DR.class)&&!p.isAnnotationPresent(DC.class)&&p.getAnnotatedType().isAnnotationPresent(UR.class));System.out.println("retention=true,false,false,false; normal parameter=true,false,true");
        ok(Typed.class.isAnnotationPresent(UR.class)&&Typed.class.getTypeParameters()[0].isAnnotationPresent(UR.class));Field field=Typed.class.getDeclaredField("field");ok(field.isAnnotationPresent(Dual.class)&&field.getAnnotatedType().isAnnotationPresent(Dual.class));AnnotatedArrayType outer=(AnnotatedArrayType)Typed.class.getDeclaredField("nested").getAnnotatedType();AnnotatedParameterizedType list=(AnnotatedParameterizedType)outer.getAnnotatedGenericComponentType();AnnotatedArrayType inner=(AnnotatedArrayType)list.getAnnotatedActualTypeArguments()[0];ok(outer.isAnnotationPresent(UR.class)&&!list.isAnnotationPresent(UR.class)&&inner.isAnnotationPresent(UR.class)&&inner.getAnnotatedGenericComponentType().isAnnotationPresent(UR.class));System.out.println("dual=true:true; nested=true:false:true:true");
        recordCheck(Implicit.class,true,true);recordCheck(Explicit.class,false,false);recordCheck(Compact.class,true,true);
        repeat(Base.class,null,false,"a,b","a,b",2);repeat(Child.class,null,false,"","a,b",2);repeat(Single.class,"c",true,"c","c",2);repeat(Empty.class,null,false,"","a,b",0);ok(!ImplementsMarked.class.isAnnotationPresent(Tag.class)&&ImplementsMarked.class.getAnnotationsByType(Tag.class).length==0);Method m=Child.class.getMethod("work"),n=Single.class.getMethod("work");ok(m.getDeclaringClass()==Base.class&&m.isAnnotationPresent(Live.class)&&n.getDeclaringClass()==Single.class&&!n.isAnnotationPresent(Live.class));System.out.println("method=Base:true:Single:false; interface not inherited");
        Operation op=v->v+1;UnmarkedOperation unmarked=v->v+1;AnnoQ q=new AnnoQ(List.of("x"));ok(op.apply(67)==68&&unmarked.apply(67)==68&&staticVarargs(List.of("x"))==1&&q.privateVarargs()==0&&q.finalVarargs()==0);System.out.println("SAM=68:68; SafeVarargs positive forms OK");
    }
}
~~~
