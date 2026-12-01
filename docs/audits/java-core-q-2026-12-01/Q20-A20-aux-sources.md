# Q20 auxiliary source units

All 12 versions match local Git hashes. Separate compilation units as described in probes. P.java is the exact article body, other units adapted.

## Version.java (initial)

Git blob `50bc368246c14d5cf190ca503565b072b5321a9d`.

~~~java
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) public @interface Version {int value() default 67;}
~~~

## Version.java (updated)

Git blob `be477377426ec1fe6c0940f6cac958decd5b51a6`.

~~~java
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) public @interface Version {int value() default 68;}
~~~

## Client.java

Git blob `59e8b7f894c2c43ae970cc6b082ee5a4652f7932`.

~~~java
@Version class Client {}
@Version(67) class Fixed {}
class Read {public static void main(String[] args){System.out.println(Client.class.getAnnotation(Version.class).value()+":"+Fixed.class.getAnnotation(Version.class).value());}}
~~~

## Mark.java

Git blob `803a4e4ba3437dfa103b3130febd48abf731e16b`.

~~~java
import java.lang.annotation.*;
@Retention(RetentionPolicy.SOURCE) @Target(ElementType.TYPE) public @interface Mark {}
~~~

## Input.java

Git blob `12cd92207533073adccb3058f5592ec485c2c223`.

~~~java
@Mark class Input {}
~~~

## P.java

Git blob `f9d4a957c6cd6b41262c326088e36ca13a6f56b5`.

~~~java
import java.util.Set;
import javax.annotation.processing.*;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
@SupportedAnnotationTypes("Mark")
@SupportedSourceVersion(SourceVersion.RELEASE_21)
public class P extends AbstractProcessor {
    public boolean process(Set<? extends TypeElement> a, RoundEnvironment r) {
        System.out.println("round=" + r.processingOver() + ":" + a.size()
            + ":" + r.getElementsAnnotatedWith(Mark.class).size());
        return true;
    }
}
~~~

## Warn.java

Git blob `a8d97fd7227da84ede356d657c2e8b214009dcf6`.

~~~java
class Old { @Deprecated static void old(){} @Deprecated(forRemoval=true) static void gone(){} }
class Warn {
    static void both(){Old.old();Old.gone();}
    @SuppressWarnings("deprecation") static void dep(){Old.old();Old.gone();}
    @SuppressWarnings("removal") static void rem(){Old.old();Old.gone();}
    @SuppressWarnings({"deprecation","removal"}) static void neither(){Old.old();Old.gone();}
}
~~~

## Shown.java

Git blob `e389633e5631cc985bed042d5a98c5d454d39602`.

~~~java
import java.lang.annotation.*;
@Documented @Retention(RetentionPolicy.SOURCE) public @interface Shown {}
~~~

## Hidden.java

Git blob `2e2aa854430197348e9b8ce6510a4b0adadfa2e4`.

~~~java
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) public @interface Hidden {}
~~~

## Sample.java

Git blob `c8d5cecb3a5e04a6086c77615701db2d1c80fa3c`.

~~~java
@Shown @Hidden public class Sample {}
~~~

## Names.java

Git blob `c31274ec3e73d04e9c495d4cad16d3fd4cc47783`.

~~~java
import java.lang.reflect.Parameter;
public class Names {
    public void find(int userId){}
    public static void main(String[] args)throws Exception {Parameter p=Names.class.getMethod("find",int.class).getParameters()[0];System.out.println(p.isNamePresent()+":"+p.getName()+":"+p.isImplicit()+":"+p.isSynthetic());}
}
~~~

## Extra.java

Git blob `324ab4482bc0d4bb113d25f531a00db3f1734bea`.

~~~java
import java.lang.annotation.*;
@Target({ElementType.TYPE,ElementType.METHOD}) @Repeatable(ReducedContainer.class) @interface Reduced {}
@Target(ElementType.METHOD) @interface ReducedContainer {Reduced[] value();}
@Repeatable(OnlyContainer.class) @interface Only {}
@Inherited @Documented @interface OnlyContainer {Only[] value();}
@Reduced @Only @Only class Extra { @Reduced @Reduced void method(){} public static void main(String[] args){System.out.println("narrow target and reverse meta OK");} }
~~~
