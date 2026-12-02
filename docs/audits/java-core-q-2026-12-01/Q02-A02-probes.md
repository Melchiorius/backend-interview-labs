# Q02 — own supplementary probes

Debian OpenJDK/javac 21.0.12.1, LC_ALL=C. Exact demo SHA and actual output in report. Seven standalone positive programs and 17 negatives are the named article fences, see inventory; local positive source SHA256 in table. Manual transcription, not automatically extracted. All local paths temporary.

Additional Q02Boundary source (SHA256 10b72abf2c5e3f47c79ba82f2c9274d29e1484f007e187bed957361b1887cf64):

~~~java
class Q02Boundary {
    public static void main(String[] args) {
        double[] d = {300.0, -300.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -3.9, 2147483648.0, -2147483649.0, 0x1.0p40};
        int[] i = {300,-300,0,2147483647,-2147483648,-3,2147483647,-2147483648,2147483647};
        long[] l = {300,-300,0,Long.MAX_VALUE,Long.MIN_VALUE,-3,2147483648L,-2147483649L,1099511627776L};
        int[][] small = {{44,300,300},{-44,-300,65236},{0,0,0},{-1,-1,65535},{0,0,0},{-3,-3,65533},{-1,-1,65535},{0,0,0},{-1,-1,65535}};
        for (int k=0;k<d.length;k++) {
            double x=d[k]; if ((int)x!=i[k] || (long)x!=l[k] || (byte)x!=small[k][0] || (short)x!=small[k][1] || (char)x!=small[k][2]) throw new AssertionError(k);
        }
        float[] f={300f,-300f,Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY,-3.9f};
        for (int k=0;k<f.length;k++) {
            float x=f[k]; if ((int)x!=i[k] || (long)x!=l[k] || (byte)x!=small[k][0] || (short)x!=small[k][1] || (char)x!=small[k][2]) throw new AssertionError(k);
        }
        int x=127; if(Integer.valueOf(x)!=Integer.valueOf(x)) throw new AssertionError("valueOf");
        Object absent=null; try { long n=(long)absent; throw new AssertionError(n); } catch(NullPointerException expected) {}
        Object value=Long.valueOf(67); if ((long)value!=67) throw new AssertionError();
        Object returnsNull=new Object(){public String toString(){return null;}};
        if (!("null".equals(""+returnsNull))) throw new AssertionError();
        if ((float)Double.MAX_VALUE!=Float.POSITIVE_INFINITY || (float)Double.MIN_VALUE!=0.0f || !Float.isNaN((float)Double.NaN)) throw new AssertionError();
        System.out.println("15 numeric boundary rows; valueOf; null cast/unbox; Long cast; null toString; double->float: PASS");
    }
}
~~~

Actual javac --release 21 -Xlint:all -d out Q02Boundary.java exit0, both streams empty. java -cp out Q02Boundary exit0, stderr empty, exact stdout:

~~~text
15 numeric boundary rows; valueOf; null cast/unbox; Long cast; null toString; double->float: PASS
~~~

Independent extra negatives (each separate file, newline at end):

~~~java
class BadFloatAssignment { byte a = 67.0; }
~~~
Actual compiler.err.prob.found.req: (compiler.misc.possible.loss.of.precision: double, byte), line1:37.

~~~java
class BadUnboxNarrow { Integer a = 67; byte b = a; }
~~~
Actual compiler.err.prob.found.req: (compiler.misc.inconvertible.types: java.lang.Integer, byte), line1:49.

~~~java
class BadWrapperEq { Integer a=67; Long b=67L; boolean c=a==b; }
~~~
Actual compiler.err.incomparable.types: java.lang.Integer, java.lang.Long, line1:59.

All 3 exit1, empty stdout, one diagnostic plus 1 error summary. Local diagnostics attributed to specific javac; no portable exact wording guarantee. 17 article negatives independently rejected, diagnostic keys per inventory. Own counts: 1 exact demo compilation + 7 transcribed positive + 1 supplemental positive = 9 success; 20 negative = 29 explicit javac invocations. 2 demo JVM launches (one source-file mode), 7 article positive plus cache flag repeat, 1 boundary = 11 successful Java invocations. Source-file compilation implicit not counted as explicit javac.
