# Q12 own adapted positive sources (audit evidence only)

Exact LF source text; hashes match actual locally executed files (three successful ordinary javac/JVM runs, see [transcript](Q12-A12-probes.md)). These are not new teaching files or a CI source set. Copy each fence to the named standalone Java file. Intentional lint warnings are retained; no -Werror for final ordinary compiles.

## ExceptionsQ.java

Git blob: `0cafaad3fc4ff7cc5ef8644ee6ad7f0606c4ce86`.

```java
import java.io.*;
import java.util.*;
import java.util.concurrent.Callable;

public class ExceptionsQ {
    static void check(boolean b) { if (!b) throw new AssertionError(); }
    static class Direct extends Throwable { private static final long serialVersionUID=1L; }
    interface Coded { int code(); }
    static class A extends Exception implements Coded { private static final long serialVersionUID=1L; public int code(){return 67;} }
    static class B extends Exception implements Coded { private static final long serialVersionUID=1L; public int code(){return 68;} }
    static class Quiet extends Exception { private static final long serialVersionUID=1L; Quiet(Throwable c){super("quiet",c,false,false);} }
    static int fail() throws IOException { throw new IOException("init"); }
    static class Named { int n=fail(); Named() throws IOException {} Named(int n) throws Exception {} }
    static void raise(IOException e) throws IOException { throw e; }
    static IOException expression() { throw new IllegalArgumentException("eval"); }
    static void broad() throws IOException { throw new FileNotFoundException(); }
    static int coded(boolean b) { try {if(b)throw new A();throw new B();}catch(A|B e){return e.code();} }
    static IOException make(){return new IOException("source");}
    static StringBuilder ref(){StringBuilder b=new StringBuilder("67");try{return b;}finally{b.append("68");b=new StringBuilder("other");}}
    static Runnable receiver() throws IOException {throw new IOException("creation");}
    public static void main(String[] args) throws Exception {
        try {try {throw new Direct();}catch(Exception e){throw new AssertionError(e);}}catch(Direct e){System.out.println("N01=direct");}
        try {throw null;}catch(NullPointerException e){System.out.println("N02=literal");}
        try {raise(null);throw new AssertionError();}catch(NullPointerException e){System.out.println("N02=typed");}
        try {throw expression();}catch(IllegalArgumentException e){check(e.getMessage().equals("eval"));System.out.println("N02=eval");}
        try {}catch(Exception e){throw new AssertionError();} try {}catch(Throwable e){throw new AssertionError();} try {}catch(Error e){throw new AssertionError();}
        try {broad();}catch(FileNotFoundException e){System.out.println("N03=specific");}catch(IOException e){throw new AssertionError();}
        check(coded(true)==67&&coded(false)==68); try{throw new A();}catch(A e){e=new A();check(e.code()==67);}System.out.println("N04=67,68,reassigned");
        try {try{throw new IOException();}catch(IOException e){throw new IllegalStateException("catch");}catch(RuntimeException e){throw new AssertionError();}}catch(IllegalStateException e){check(e.getMessage().equals("catch"));}
        try {try{}catch(RuntimeException e){throw new AssertionError();}finally{throw new IllegalStateException("finally");}}catch(IllegalStateException e){check(e.getMessage().equals("finally"));}
        Thread worker=new Thread(()->{throw new AssertionError("worker");});worker.setUncaughtExceptionHandler((t,e)->System.out.println("N05=handler:"+e.getMessage()));worker.start();worker.join();check(!worker.isAlive());System.out.println("N05=outer+joined");
        try{new Named();throw new AssertionError();}catch(IOException e){check(e.getMessage().equals("init"));}
        try{new Named(67);throw new AssertionError();}catch(IOException e){check(e.getMessage().equals("init"));}
        try{new Object(){int n=fail();};throw new AssertionError();}catch(IOException e){check(e.getMessage().equals("init"));}System.out.println("N06=named2+anonymous");
        check(ref().toString().equals("6768"));System.out.println("N07=6768");
        IOException saved=make();StackTraceElement[] frames=saved.getStackTrace();try{raise(saved);}catch(IOException e){check(e==saved&&Arrays.equals(frames,e.getStackTrace())&&e.getStackTrace()[0].getMethodName().equals("make"));check(new IllegalStateException("wrap",e).getCause()==saved);}
        Throwable x=new Exception();x.initCause(null);try{x.initCause(saved);throw new AssertionError();}catch(IllegalStateException e){}
        try{Throwable y=new Exception();y.initCause(y);throw new AssertionError();}catch(IllegalArgumentException e){}
        try{new Exception("cause",null).initCause(saved);throw new AssertionError();}catch(IllegalStateException e){}System.out.println("N09=identity,trace,wrap,initCause");
        Throwable cause=new IOException("cause"), other=new IOException("other");cause.addSuppressed(other);Throwable root=new Exception("root",cause);check(root.getSuppressed().length==0);root.addSuppressed(other);root.getSuppressed()[0]=cause;check(root.getCause()==cause&&root.getSuppressed()[0]==other);Quiet q=new Quiet(cause);q.addSuppressed(other);check(q.getSuppressed().length==0&&q.getStackTrace().length==0);q.fillInStackTrace();q.setStackTrace(frames);check(q.getStackTrace().length==0);try{q.addSuppressed(q);throw new AssertionError();}catch(IllegalArgumentException e){}try{q.addSuppressed(null);throw new AssertionError();}catch(NullPointerException e){}System.out.println("N10=defensive,cause,disabled,self,null,trace");
        Thread t=Thread.currentThread();check(!t.isInterrupted());try{t.interrupt();check(t.isInterrupted());try{Thread.sleep(0);throw new AssertionError();}catch(InterruptedException e){check(!t.isInterrupted());t.interrupt();check(t.isInterrupted());}try{throw new InterruptedException();}catch(InterruptedException e){check(t.isInterrupted());}System.out.println("N11=true,false,true,true");}finally{Thread.interrupted();}check(!t.isInterrupted());
        Callable<String> c=()->{throw new IOException("call");};try{c.call();throw new AssertionError();}catch(IOException e){check(e.getMessage().equals("call"));}try{Runnable r=receiver()::run; r.run();throw new AssertionError();}catch(IOException e){check(e.getMessage().equals("creation"));}System.out.println("N12=call,creation");
        Throwable absent=new IOException("no cause");check(absent.getCause()==null);absent.addSuppressed(other);check(absent.getCause()==null&&absent.getSuppressed()[0]==other);System.out.println("N23=cause identity and absence");
    }
}
```

## WarningsQ.java

Git blob: `c648d8ea2f51fc0a155b910a720d1223edd00428`.

```java
import java.io.*;
class WarningsQ {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static int swallow(){try{throw new IOException();}finally{return 67;}}
 static int br(){while(true){try{return 67;}finally{break;}}return 68;}
 static int co(){for(int i=0;i<1;i++){try{return 67;}finally{continue;}}return 68;}
 static void replace() throws IOException {try{throw new Exception();}finally{throw new IOException("replacement");}}
 static void narrow() throws FileNotFoundException {throw new FileNotFoundException();}
 static void warn(){try{narrow();}catch(FileNotFoundException e){System.out.println("N03=warning-specific");}catch(IOException e){throw new AssertionError();}}
 public static void main(String[] args){warn();check(swallow()==67&&br()==68&&co()==68);System.out.println("N08=67,68,68");try{replace();throw new AssertionError();}catch(IOException e){check(e.getMessage().equals("replacement"));System.out.println("N08=own checked");}}
}
```

## ResourcesQ.java

Git blob: `d1f8e4c4aaa25bb173a538a9003318db960438e4`.

```java
import java.io.*;
import java.sql.SQLException;
import java.util.*;
class ResourcesQ {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static class Count implements AutoCloseable {int closes; public void close(){closes++;}}
 static class Idempotent implements Closeable {boolean closed;int changes; public void close(){if(!closed){closed=true;changes++;}}}
 static class Fail implements AutoCloseable {boolean closed; final IOException problem; Fail(IOException p){problem=p;}public void close() throws IOException{closed=true;throw problem;}}
 static class Quiet extends Exception {private static final long serialVersionUID=1L; Quiet(){super("quiet",null,false,true);}}
 static class Holder {final Count field=new Count();}
 static int eval;static Holder receiver(Holder h){eval++;return h;}
 static class Wrapper implements AutoCloseable {Wrapper(Count c) throws IOException{throw new IOException("wrapper");}public void close(){throw new AssertionError();}}
 interface A extends AutoCloseable {void close() throws IOException;}
 interface B extends AutoCloseable {void close() throws SQLException;}
 static class Both implements A,B {int closes;public void close(){closes++;}}
 static <T extends A&B> void use(T r){try(r){check(r!=null);}}
 static Count factory(){return new Count();}
 static void nullAuto() throws Exception {AutoCloseable a=null;try(a){System.out.println("N20=null body");}}
 static int returns(Count c){try(c){return 67;}}
 static int failReturn(Fail f) throws IOException {try(f){return 67;}}
 public static void main(String[] args) throws Exception {
  Idempotent id=new Idempotent();id.close();id.close();check(id.changes==1);Fail bad=new Fail(new IOException("close"));try{bad.close();throw new AssertionError();}catch(IOException e){check(bad.closed&&e==bad.problem);}System.out.println("N14=1,true");
  Count a=new Count(),b=a;try(a;b){check(a==b);}check(a.closes==2);System.out.println("N15=2");
  Holder h=new Holder();eval=0;try(receiver(h).field){check(eval==1);}check(h.field.closes==1&&eval==1);try(var c=factory()){check(c.closes==0);}System.out.println("N16=field1,eval1");
  IOException same=new IOException("same"),outer=new IOException("outer");try(Fail x=new Fail(outer);Fail y=new Fail(same)){throw same;}catch(IllegalArgumentException e){check(e.getCause()==same&&Arrays.equals(e.getSuppressed(),new Throwable[]{outer}));System.out.println("N17=self:true,true");}
  try(Fail x=new Fail(same);Fail y=new Fail(same)){}catch(IllegalArgumentException e){check(e.getCause()==same);System.out.println("N17=close-only self");}
  Quiet quiet=new Quiet();try(Fail x=new Fail(outer)){throw quiet;}catch(Quiet e){check(e==quiet&&e.getSuppressed().length==0);System.out.println("N17=disabled:0");}
  IOException primary=new IOException("work");AssertionError error=new AssertionError("close");AutoCloseable err=()->{throw error;};try(err){throw primary;}catch(IOException e){check(e==primary&&e.getSuppressed()[0]==error);System.out.println("N17=Error suppressed");}
  Throwable cause=new Exception("cause"),prior=new Exception("prior"),deep=new Exception("deep");IOException root=new IOException("root",cause),child=new IOException("child");root.addSuppressed(prior);child.addSuppressed(deep);try(Fail x=new Fail(child)){throw root;}catch(IOException e){check(e==root&&e.getCause()==cause&&Arrays.equals(e.getSuppressed(),new Throwable[]{prior,child})&&child.getSuppressed()[0]==deep);System.out.println("N18=prior,child,deep,cause");}try(Fail x=new Fail(child)){}catch(IOException e){check(e==child&&e.getSuppressed()[0]==deep);System.out.println("N18=sole close retains deep");}
  Count first=new Count();try(var w=new Wrapper(first)){throw new AssertionError();}catch(IOException e){check(first.closes==0);}first.close();Count second=new Count();try(second;var w=new Wrapper(second)){throw new AssertionError();}catch(IOException e){check(second.closes==1);}System.out.println("N19=0,1");
  Both both=new Both();use(both);check(both.closes==1);nullAuto();System.out.println("N20=intersection1");
  Count ret=new Count();check(returns(ret)==67&&ret.closes==1);try{failReturn(bad);throw new AssertionError();}catch(IOException e){check(e==bad.problem);}
  Count br=new Count(),co=new Count();for(int i=0;i<1;i++){try(br){break;}}for(int i=0;i<1;i++){try(co){continue;}}check(br.closes==1&&co.closes==1);
  try{for(int i=0;i<1;i++){try(bad){break;}}throw new AssertionError();}catch(IOException e){check(e==bad.problem);}
  try{for(int i=0;i<1;i++){try(bad){continue;}}throw new AssertionError();}catch(IOException e){check(e==bad.problem);}System.out.println("N21=return,break,continue success/failure");
  Fail ex=new Fail(new IOException("close"));try(ex){check(!ex.closed);}catch(IOException e){check(ex.closed&&e==ex.problem);System.out.println("N22=catch after attempt");}finally{check(ex.closed);System.out.println("N22=finally after attempt");}
 }
}
```
