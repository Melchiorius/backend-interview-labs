# Q05 — local execution record

All exact package inputs restored via GitHub content, 19 Git blob SHA matched before exact execution. Run from temporary root /tmp/q05:
```sh
bash -n examples/core/access/verify.sh
env -u JAVA_TOOL_OPTIONS -u JDK_JAVA_OPTIONS -u _JAVA_OPTIONS LC_ALL=C bash examples/core/access/verify.sh > runner.stdout 2>runner.stderr
```
Exit0, stdout55LF 2302 bytes SHA256 4a060e143da0453fb6c9aaf2de7e5e14f3511ec885cf6666a860ac87c48f5348; stderr0; all 19 SHA256 checks unchanged. Normalized remove only /tmp/q05/ prefix: 2212 bytes 9646f7dd01c0c9b4ebd7005c338de59bf7940338cd823325cc1a290c4ec2c43a. Exact output: positive public_inherited=67:67:Visible / CHECK PASSED; BadParentValue, BadParentCast, BadSibling: value protected in Parent; BadPackageValue: not public; BadNewParent: Parent() protected; BadStaticUnrelated: total protected; BadPrivateInterfaceMember and BadProtectedInterfaceMember: illegal combination public/private or public/protected; BadHiddenName: Hidden not public; BadHiddenVisible: inaccessible class/interface; ALL EXPECTED OUTCOMES OBSERVED. Each error matched intended cause, not ten JUnit. First transcription of runner used equivalent printf but SHA mismatch; excluded, corrected by inspecting base64. Two negative-source initial whitespace mismatches corrected before run.

Additional independent source files (one-line except Probe and Tasks, exact conceptual reconstruction; package lines explicit):
```java
// probe/api/Open.java
package api; public class Open {}
// probe/api/Closed.java
package api; public class Closed { Closed() {} }
// probe/api/Rules.java
package api; public interface Rules { int VALUE=67; private int helper(){return VALUE;} private static int seed(){return 1;} static int number(){return seed();} default int result(){return helper()+seed();} class Member {} }
// probe/api/Ancestor.java
package api; public class Ancestor { void hidden() {} protected int score(){return 67;} }
```
```java
package client;
import api.*;
import java.util.function.*;
import java.util.*;
public class Probe extends Parent {
    static class Leaf extends Probe {}
    static class Wide extends Ancestor { @Override public int score(){return 68;} public void hidden(){} }
    static class Outer { private int secret=67; private int code(){return 67;} int invoke(){return code();} static class Nested extends Outer { int read(Outer o){return o.secret;} int code(){return 68;} } }
    static void ck(boolean ok){if(!ok)throw new AssertionError();}
    static void expect(Class<? extends Throwable> t,Runnable r){Throwable got=null;try{r.run();}catch(RuntimeException e){got=e;}ck(got!=null&&got.getClass()==t);}
    public static void main(String[] args){
        Probe p=new Probe(); Leaf leaf=new Leaf(); Runnable b=leaf::touch; Consumer<Probe> u=Probe::touch; b.run();u.accept(leaf); ck(leaf.value==69);ck(p.value==67);ck(Parent.total==67);ck(new Parent(){}.publicValue()==67);ck(new Open()!=null);ck(new Wide().score()==68);
        Outer.Nested n=new Outer.Nested();ck(n.read(n)==67);ck(n.code()==68);ck(n.invoke()==67);Rules rule=new Rules(){};ck(rule.result()==68);ck(Rules.number()==1);ck(Rules.VALUE==67);ck(new Rules.Member()!=null);
        var tasks=new Tasks();tasks.add("67");var alias=tasks.unsafeEntries();var view=Collections.unmodifiableList(alias);var snap=tasks.snapshot();expect(NullPointerException.class,()->tasks.add(null));ck(alias.equals(List.of("67")));expect(UnsupportedOperationException.class,view::clear);expect(UnsupportedOperationException.class,snap::clear);alias.clear();ck(view.isEmpty()&&snap.equals(List.of("67")));alias.add(null);expect(NullPointerException.class,tasks::snapshot);
        System.out.println("protected=69:67:67; private=67:68:67; interface=68:1:67; tasks=67:0:NPE:NPE; PASS");
    }
}
```
Probe.java SHA256 3389699856eea133f8304018bcb71084384c47dc2c4f96fe1e1b60e8ad07174e. Tasks.java body retyped from article L414–432, add package client; SHA256 39954af6a2c85a15d2e5039a91ee54cda6cd6333bc35caa6dbc67c8a940cfdf6. 
```sh
javac --release 21 -encoding UTF-8 -Xlint:all -Werror -cp examples/core/access/build/classes -d probe/out probe/api/*.java probe/client/*.java
java -cp probe/out:examples/core/access/build/classes client.Probe
```
Exit0 both; no compiler/JVM error output observed. Actual stdout: protected=69:67:67; private=67:68:67; interface=68:1:67; tasks=67:0:NPE:NPE; PASS.

Each following row compiled separately with javac --release 21 -encoding UTF-8 -XDrawDiagnostics -cp probe/out:examples/core/access/build/classes -d probe/neg/NAME probe/neg/NAME.java. One LF appended to source. All exit1, stdout empty, one error; actual key/cause:
| Name | One-line source | Diagnostic |
|---|---|---|
| BoundParent | `package client; class BoundParent extends api.Parent { Runnable f(api.Parent p){return p::touch;} }` | prob.found.req / invalid.mref / report.access touch protected |
| UnboundParent | `package client; class UnboundParent extends api.Parent { java.util.function.Consumer<api.Parent> f(){return api.Parent::touch;} }` | same |
| ParentMethod | `package client; class ParentMethod extends api.Parent { void f(api.Parent p){p.touch();} }` | report.access touch protected |
| CtorRef | `package client; class CtorRef extends api.Parent { java.util.function.Supplier<api.Parent> f(){return api.Parent::new;} }` | prob.found.req / invalid.mref / report.access ctor protected |
| ClosedNew | `package client; class ClosedNew { Object f(){return new api.Closed();} }` | not.def.public.cant.access |
| PrivateNeighbor | `package client; class PrivateNeighbor { int f(Probe.Outer p){return p.secret;} }` | report.access secret private |
| PrivateInherited | `package client; class PrivateInherited { static class O {private int n=67; static class D extends O {int f(){return this.n;}}} }` | report.access n private |
| PrivateOverride | `package client; class PrivateOverride { static class O {private int n(){return 67;} static class D extends O {@Override int n(){return 68;}}} }` | method.does.not.override.superclass |
| PrivateField | `package client; interface PrivateField {private int x=67;}` | mod.not.allowed.here private |
| PrivateAbstract | `package client; interface PrivateAbstract {private int f();}` | missing.meth.body.or.decl.abstract |
| PrivateDefault | `package client; interface PrivateDefault {private default int f(){return 67;}}` | illegal.combination.of.modifiers private/default |
| ProtectedMethod | `package client; interface ProtectedMethod {protected int f();}` | mod.not.allowed.here protected |
| PrivateHelper | `package client; class PrivateHelper implements api.Rules {int f(){return helper();}}` | cant.resolve.location.args helper |
| Narrow | `package client; class Narrow extends api.Ancestor {@Override int score(){return 67;}}` | override.weaker.access protected |
| PackageOverride | `package client; class PackageOverride extends api.Ancestor {@Override public void hidden(){}}` | method.does.not.override.superclass |
| ParentDispatch | `package client; class ParentDispatch {int f(api.Ancestor a){return a.score();}}` | report.access score protected |
| PrivateTop | `package client; private class PrivateTop {}` | mod.not.allowed.here private |
| ProtectedTop | `package client; protected interface ProtectedTop {}` | mod.not.allowed.here protected |
| Subpackage | `package api.internal; class Subpackage extends api.Parent {int f(){return packageValue;}}` | not.def.public.cant.access packageValue |

Additional separate compilation: literal/api/{Token,Hidden,Exported}.java and literal/client/{UseToken,UseExported}.java manually transcribed article L88–99,105–108,114–127,166–182,186–193 plus TokenCheck below. javac --release 21 -encoding UTF-8 -Xlint:all -Werror -d literal/out literal/api/*.java literal/client/*.java; java -cp literal/out client.TokenCheck; java -cp literal/out client.UseExported. All successful, actual stdout Token=67; rejects null/empty/blank and 67:67:Visible. No byte comparison of article fences against local files. TokenCheck:
```java
package client;
import api.Token;
class TokenCheck {
    public static void main(String[] args) {
        if (!new UseToken().make().text().equals("67")) throw new AssertionError();
        for (String x : new String[]{null, "", "  "}) {
            boolean rejected=false; try {Token.of(x);} catch (IllegalArgumentException ex) {rejected=true;}
            if(!rejected) throw new AssertionError();
        }
        System.out.println("Token=67; rejects null/empty/blank");
    }
}
```
Separate BadToken.java: `package client; class BadToken { Object f(){return new api.Token("67");} }`; javac --release 21 -XDrawDiagnostics -cp literal/out -d literal/neg literal/client/BadToken.java => exit1, report.access api.Token(java.lang.String), private; 1 error. 
Limits: no clean clone, local Gradle/JUnit, all literal snippets, qualified constructor variants, JPMS/runtime linkage/reflection/nestmate bytecode or other OS/JDK. No test counts conflated.
