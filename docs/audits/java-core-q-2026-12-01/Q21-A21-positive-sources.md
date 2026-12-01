# Q21 independent adapted source units

Bodies including final LF match the local Git hash-object. Other source units are split exact article fences or pinned original G1 source bodies, see code and probe manifests. These are audit-only sources, not teaching source changes.

## lab.client/client/Query.java

Git blob `ea9b52ae3e3fd8b225ca8e24cc4a399b6fbd78e5`.

~~~java
package client;
import java.lang.reflect.Field;
public class Query {
    static void ok(boolean b){if(!b)throw new IllegalStateException("oracle");}
    public static void main(String[] args)throws Exception {
        Module self=Query.class.getModule(),lib=ModuleLayer.boot().findModule("lab.lib").orElseThrow(),friend=ModuleLayer.boot().findModule("lab.friend").orElseThrow();
        boolean open=lib.getDescriptor().isOpen(),added=args.length>0;
        ok(!self.canRead(lib)&&friend.canRead(lib));
        ok(lib.isExported("lib.api")==open&&lib.isExported("lib.api",friend)&&lib.isExported("lib.api",self)==open);
        ok(lib.isExported("lib.hidden")==open&&lib.isExported("lib.hidden",friend)&&lib.isExported("lib.hidden",self)==(open||added));
        ok(lib.isOpen("lib.hidden")==open&&lib.isOpen("lib.hidden",friend)&&lib.isOpen("lib.hidden",self)==(open||added));
        ok(lib.isExported("lib.hidden",lib)&&lib.isOpen("lib.hidden",lib)&&lib.getDescriptor().exports().size()==1&&lib.getDescriptor().opens().size()==(open?0:1));
        Class<?> c=Class.forName(lib,"lib.hidden.Hidden");ok(c!=null&&Class.forName(self,"lib.hidden.Hidden")==null&&Class.forName(lib,"client.Query")==null&&c.getClassLoader()==Query.class.getClassLoader());
        var ctor=c.getConstructor();Field field=c.getDeclaredField("secret");boolean allowed=field.trySetAccessible();ok(allowed==(open||added));
        if(allowed){ok(ctor.trySetAccessible()&&field.getInt(ctor.newInstance())==67);}
        else {ok(!ctor.trySetAccessible());try{field.setAccessible(true);throw new IllegalStateException("expected IOE");}catch(java.lang.reflect.InaccessibleObjectException expected){}}
        System.out.println("reads=false:true; api="+lib.isExported("lib.api")+":true:"+lib.isExported("lib.api",self));
        System.out.println("hidden="+lib.isExported("lib.hidden")+":true:"+lib.isExported("lib.hidden",self)+"; opens="+lib.isOpen("lib.hidden")+":true:"+lib.isOpen("lib.hidden",self));
        System.out.println("descriptor="+open+":1:"+lib.getDescriptor().opens().size()+"; reflect="+allowed+(allowed?":67":""));
    }
}
~~~

## lab.friend/friend/Main.java

Git blob `a883503f079b090025a32c2d25d5746df74c09f9`.

~~~java
package friend; import lib.api.PublicApi; public class Main {public static void main(String[] args)throws Exception{Class<?> c=Class.forName("lib.hidden.Hidden");var f=c.getDeclaredField("secret");var ctor=c.getConstructor();if(!f.trySetAccessible()||!ctor.trySetAccessible())throw new IllegalStateException();System.out.println("friend="+PublicApi.value()+",true,"+f.getInt(ctor.newInstance()));}}
~~~

## Cause.java

Git blob `5062ddced7672dfbea4cb6cadeb26bce86edb152`.

~~~java
public class Cause {
    public static void main(String[] args)throws Exception {
        try {Class.forName("absent.DoesNotExist");throw new AssertionError();}catch(ClassNotFoundException e){if(e.getClass()!=ClassNotFoundException.class)throw new AssertionError(e);System.out.println("direct=CNFE");}
        try {Class.forName("sample.Dependent",false,Cause.class.getClassLoader());if(args.length==0)throw new AssertionError();System.out.println("with parent=OK");}catch(NoClassDefFoundError e){if(args.length!=0||e.getClass()!=NoClassDefFoundError.class||!(e.getCause() instanceof ClassNotFoundException))throw new AssertionError(e);System.out.println("missing=NCDFE:CNFE");}
    }
}
~~~

## contextual LoaderProbe.java

Git blob `ab243735940e2c88e81e922c479e17948d82e77c`.

~~~java
import java.nio.file.Files;
import java.nio.file.Path;
public class LoaderProbe {
static final class ChildFirstTokenLoader extends ClassLoader {
    private final byte[] bytes;
    ChildFirstTokenLoader(byte[] bytes) {
        super(ClassLoader.getSystemClassLoader());
        this.bytes = bytes.clone();
    }
    @Override
    protected Class<?> loadClass(String name, boolean resolve)
            throws ClassNotFoundException {
        if (!name.equals("sample.Token")) return super.loadClass(name, resolve);
        synchronized (getClassLoadingLock(name)) {
            Class<?> defined = findLoadedClass(name);
            if (defined == null) {
                defined = defineClass(name, bytes, 0, bytes.length);
            }
            if (resolve) resolveClass(defined);
            return defined;
        }
    }
}
public static void main(String[] args) throws Exception {
{
ClassLoader app = LoaderProbe.class.getClassLoader();
Class<?> loaded = app.loadClass("sample.Lazy");
System.out.println("CL04=" + loaded.getName());
System.out.println("CL05=" + (Class.forName("sample.Lazy", false, app) == loaded));
System.out.println("CL07=" + Class.forName("sample.Lazy", true, app).getSimpleName());
}
byte[] bytes=Files.readAllBytes(Path.of(args[0]));
Class<?> a = new ChildFirstTokenLoader(bytes).loadClass("sample.Token");
Class<?> b = new ChildFirstTokenLoader(bytes).loadClass("sample.Token");

System.out.println(a.getName().equals(b.getName())); // true
System.out.println(a == b);                           // false
System.out.println(a.getClassLoader() != b.getClassLoader()); // true

try {
    b.cast(a.getConstructor().newInstance());
} catch (ClassCastException expected) {
    System.out.println("ClassCastException");
}
{
ClassLoader app = LoaderProbe.class.getClassLoader();
ClassLoader delegating = new ClassLoader(app) {};
Class<?> shared = delegating.loadClass("sample.Token");
System.out.println(shared == sample.Token.class);   // true
System.out.println(shared.getClassLoader() == app); // true
}
Thread thread = Thread.currentThread();
ClassLoader original = thread.getContextClassLoader();
ClassLoader candidate = a.getClassLoader();
try {
    thread.setContextClassLoader(candidate);
    System.out.println(thread.getContextClassLoader() == candidate); // true
    System.out.println(a.getClassLoader() == candidate);              // true
} finally {
    thread.setContextClassLoader(original);
}
if(thread.getContextClassLoader()!=original)throw new IllegalStateException("restore");
}
}
~~~

## Probe.java

Git blob `529126fed5c7ee4f3c9edbebf51d3605cc77e13d`.

~~~java
import java.lang.reflect.Array;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ServiceLoader;
public class Probe {
static class Delegating extends ClassLoader {
    Delegating(ClassLoader parent) { super(parent); }
    Class<?> recorded(String name) { return findLoadedClass(name); }
}
static final class Own extends Delegating {
    Own(ClassLoader parent){super(parent);}
    Class<?> define(byte[] bytes){return defineClass("Token",bytes,0,bytes.length);}
}
static class Broken {
    static final int VALUE = fail();
    static int fail() { throw new IllegalStateException("first failure"); }
}
static class Lazy { static { System.out.println("module:init"); } }
static final AssertionError FAILURE=new AssertionError("first error");
static class BrokenError {static int n=fail();static int fail(){throw FAILURE;}}
static void ok(boolean b){if(!b)throw new IllegalStateException("oracle");}
interface Task {void run()throws Throwable;}
static Throwable caught(Task t){try{t.run();return null;}catch(Throwable e){return e;}}
static Throwable exact(Class<? extends Throwable> k,Task t){Throwable e=caught(t);ok(e!=null&&e.getClass()==k);return e;}
static void originalSPI()throws Exception {
Thread thread = Thread.currentThread();
ClassLoader original = thread.getContextClassLoader();
ClassLoader app = Probe.class.getClassLoader();
try (URLClassLoader provider = new URLClassLoader(
        new URL[]{Path.of("provider").toUri().toURL()}, app)) {
    try {
        thread.setContextClassLoader(app);
        ServiceLoader<api.Svc> before = ServiceLoader.load(api.Svc.class);
        thread.setContextClassLoader(provider);
        System.out.println(before.iterator().hasNext()); // false
        System.out.println(ServiceLoader.load(api.Svc.class, app)
                .iterator().hasNext()); // false
        System.out.println(ServiceLoader.load(api.Svc.class)
                .findFirst().orElseThrow().value()); // 67
        System.out.println(ServiceLoader.load(api.Svc.class, provider)
                .findFirst().orElseThrow().value()); // 67
    } finally { thread.setContextClassLoader(original); }
}
ok(thread.getContextClassLoader()==original);
}
public static void main(String[] args)throws Exception {
ClassLoader app = Probe.class.getClassLoader();
String name = "Token";
Class<?> parent = Class.forName(name, false, app);
Delegating direct = new Delegating(app), vm = new Delegating(app);
System.out.println(direct.recorded(name) == null); // true
Class<?> d = direct.loadClass(name);
System.out.println(d == parent && d.getClassLoader() == app); // true
System.out.println(direct.recorded(name) == null); // true
System.out.println(vm.recorded(name) == null); // true
Class<?> v = Class.forName(name, false, vm);
System.out.println(v == parent && v.getClassLoader() == app); // true
System.out.println(vm.recorded(name) == parent); // true
ok(d==parent&&v==parent&&direct.recorded(name)==null&&vm.recorded(name)==parent&&Class.forName(name,false,vm)==parent);
Delegating intermediate=new Delegating(app), outer=new Delegating(intermediate);ok(Class.forName(name,false,outer)==parent&&outer.recorded(name)==parent&&intermediate.recorded(name)==null);System.out.println("initiating=direct absent, VM recorded, intermediate absent");
byte[] bytes=Files.readAllBytes(Path.of(args[0]));Own own=new Own(app),other=new Own(app);Class<?> child=own.define(bytes),second=other.define(bytes);ok(parent!=child&&child!=second&&child.getName().equals(second.getName())&&child.getClassLoader()==own&&own.recorded(name)==child&&own.loadClass(name)==child&&child.getModule()==own.getUnnamedModule()&&child.getModule()!=second.getModule()&&parent.getModule()!=child.getModule());exact(LinkageError.class,()->own.define(bytes));Object x=child.getConstructor().newInstance();exact(ClassCastException.class,()->second.cast(x));ok(!parent.isInstance(x)&&!parent.isAssignableFrom(child));System.out.println("own=distinct class/module, repeat identity, duplicate LinkageError, CCE");
Class<?> a = Array.newInstance(parent, 0).getClass();
Class<?> b = Array.newInstance(child, 0).getClass();
Class<?> bb = Array.newInstance(child, 0, 0).getClass();
ok(a!=b&&a.getClassLoader()==app&&b.getClassLoader()==own&&bb!=b&&bb.getComponentType()==b&&bb.getClassLoader()==own&&Array.newInstance(child,67).getClass()==b&&int[].class.getClassLoader()==null&&int[][].class.getClassLoader()==null&&int[][].class.getComponentType()==int[].class);System.out.println("arrays=loader/component/dimension/length/primitive OK");
ClassLoader platform=ClassLoader.getPlatformClassLoader();ok(String.class.getClassLoader()==null&&app==ClassLoader.getSystemClassLoader()&&platform!=null&&app.getParent()==platform&&platform.getParent()==null);Delegating bootstrap=new Delegating(null);ok(bootstrap.loadClass("java.lang.String")==String.class&&Class.forName("java.sql.Driver",false,platform).getClassLoader()==platform);exact(ClassNotFoundException.class,()->bootstrap.loadClass("java.sql.Driver"));System.out.println("bootstrap/platform/system/null-parent contrast");
Thread thread=Thread.currentThread();ClassLoader original=thread.getContextClassLoader();try{thread.setContextClassLoader(own);ok(new Thread(()->{}).getContextClassLoader()==own&&Class.forName(name)==parent&&app.loadClass(name)==parent&&own.loadClass(name)==child&&child.getClassLoader()==own&&child!=second);}finally{thread.setContextClassLoader(original);}ok(thread.getContextClassLoader()==original);System.out.println("TCCL=inheritance without start, explicit lookup unchanged, restored");
originalSPI();try(URLClassLoader provider=new URLClassLoader(new URL[]{Path.of(args[1]).toUri().toURL()},app)){try{thread.setContextClassLoader(app);ServiceLoader<api.Svc> before=ServiceLoader.load(api.Svc.class);thread.setContextClassLoader(provider);ok(!before.iterator().hasNext()&&!ServiceLoader.load(api.Svc.class,app).iterator().hasNext());api.Svc svc=ServiceLoader.load(api.Svc.class).findFirst().orElseThrow();ok(svc.value()==67&&svc.getClass().getClassLoader()==provider&&svc.getClass().getInterfaces()[0]==api.Svc.class&&ServiceLoader.load(api.Svc.class,provider).findFirst().orElseThrow().value()==67);thread.setContextClassLoader(null);ok(!ServiceLoader.load(api.Svc.class).iterator().hasNext());}finally{thread.setContextClassLoader(original);}}ok(thread.getContextClassLoader()==original);System.out.println("SPI=context captured, explicit parent empty, child provider/shared interface, null fallback, restored");
for (int i = 0; i < 2; i++) {
    try { System.out.println(Broken.VALUE); throw new AssertionError("broken"); }
    catch (LinkageError e) {
        System.out.println("broken." + i + "=" + e.getClass().getSimpleName()
                + ":" + (e.getCause() == null ? "null" : e.getCause().getClass().getSimpleName()));
    }
}
ok(exact(AssertionError.class,()->{int n=BrokenError.n;})==FAILURE);exact(NoClassDefFoundError.class,()->{int n=BrokenError.n;});System.out.println("original Error identity, then NCDFE");
ok(Class.forName(Object.class.getModule(),"Probe$Lazy")==null);System.out.println("module.wrong=true");ok(Class.forName(Probe.class.getModule(),"absent.Nope")==null);System.out.println("module.absent=true");ok(Class.forName(Probe.class.getModule(),"Probe$Lazy")==Lazy.class);System.out.println("module.found=true");exact(ClassNotFoundException.class,()->Class.forName("absent.Nope",false,app));System.out.println("lookup=CNFE");System.out.println("module:before-explicit-init");ok(Class.forName("Probe$Lazy",true,app)==Lazy.class);System.out.println("module:after-explicit-init");ok(Class.forName("Probe$Lazy",true,app)==Lazy.class&&Class.forName(Probe.class.getModule(),"[LToken;")==null);exact(NullPointerException.class,()->Class.forName((Module)null,name));System.out.println("module array null, repeat init suppressed, null module NPE");
}
}
~~~
