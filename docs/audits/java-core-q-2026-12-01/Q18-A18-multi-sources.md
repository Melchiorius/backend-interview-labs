# Q18 independent multi-file, launcher and literal-zero probes

All 13 source blobs match local Git hashes. Mixed import cases compiled separately with p/A.java and q/B.java. Names set compiled jointly; Launch and Zero compiled independently. See probes for results.

## p/A.java

Git blob `a04b2b93614f5b12149861891e9fe50d00559522`.

~~~java
package p; public class A {public static int pick(int n){return 67;}}
~~~

## q/B.java

Git blob `ab384389438be078d5de847fad808f9db70d6ed9`.

~~~java
package q; public class B {public static int pick(int n){return 68;}public static int pick(long n){return 69;}}
~~~

## Choice.java

Git blob `768eb5d59dd9b397a2521de33082526d912da937`.

~~~java
import static p.A.pick; import static q.B.*; class Choice {public static void main(String[] args){System.out.println(pick(1));System.out.println(pick(1L));}}
~~~

## Shadow.java

Git blob `2bb55e68ede3c9c1a11bea65607f43961f53c8b5`.

~~~java
import static p.A.pick; import static q.B.*; class Shadow {public static void main(String[] args){System.out.println(pick(1));System.out.println(q.B.pick(1L));System.out.println(q.B.pick(1));}}
~~~

## Wild.java

Git blob `10c6dae373adeb75159376769f685f9dcbc86b5a`.

~~~java
import static q.B.*; class Wild {public static void main(String[] args){System.out.println(pick(1L));}}
~~~

## BothSingle.java

Git blob `a117368a907bd66185a54b611847fe92e80c943a`.

~~~java
import static p.A.pick; import static q.B.pick; class BothSingle {public static void main(String[] args){System.out.println(pick(1));}}
~~~

## BothSingleLong.java

Git blob `81404298d73c23135ba6f18054a99dd180469854`.

~~~java
import static p.A.pick; import static q.B.pick; class BothSingleLong {public static void main(String[] args){System.out.println(pick(1L));}}
~~~

## p/Names.java

Git blob `2218d4274dfb7efa8caa802ac106fca6ffb15bc9`.

~~~java
package p;
;
public class Names {public static int pick(int n){return n;}public static String pick(String n){return n;}public static class Member{}}
class Sibling {static int n=67;}
~~~

## elsewhere/Other.java

Git blob `99f240a8a653f96268e9b71e273dfc73bd031cc2`.

~~~java
package p; public class Other{public static int value(){return Sibling.n;}}
~~~

## p/package-info.java

Git blob `f5237e7b62fd8e907838f264d2001fcefbb862ee`.

~~~java
@Deprecated package p;
~~~

## q/Use.java

Git blob `336a6c1dd5aaf8f1199bc62976458e8f57cac567`.

~~~java
package q; import static p.Names.pick; import static p.Names.Member; import p.Other; public class Use{public static void main(String[] args){System.out.println(Other.value()+":"+pick(67)+":"+pick("ok")+":"+Member.class.getName());}}
~~~

## Launch.java

Git blob `5391244c2475c8eaa0879dfbf3f552ef2f66eddf`.

~~~java
class Parent{public static void main(String... args){System.out.println(args.length);}}
class Child extends Parent{}
class NoMain{public static void main(int n){}}
class NonStaticMain{public void main(String[] args){}}
~~~

## Zero.java

Git blob `ee8c2ff298a26b90b3d2986c607be41d7d33b714`.

~~~java
class Zero { public static void main(String[] args){ int n=1/0;System.out.println(n); } }
~~~
