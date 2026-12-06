// Theory: knowledge/04-jvm/bytecode.md
import java.util.function.IntUnaryOperator;

public final class BytecodeProbe {
    static final int C = 67;
    int value;
    static int shared;

    interface Step { int apply(int x); }
    static class Base implements Step {
        public int apply(int x) { return x + 1; }
    }
    static final class Child extends Base {
        public int apply(int x) { return x + 2; }
        int superApply(int x) { return super.apply(x); }
    }

    static int arithmetic(int a, int b) {
        int sum = a + b;
        return sum > 67 ? sum - 1 : sum + 1;
    }
    static long mixed(int n, long x, double d) { return x + n + (long) d; }
    static int viaBase(Base b, int x) { return b.apply(x); }
    static int viaInterface(Step s, int x) { return s.apply(x); }
    static int choose(Object x) { return 1; }
    static int choose(String x) { return 2; }
    static int overloadObject(Object x) { return choose(x); }
    static int overloadString(String x) { return choose(x); }
    static BytecodeProbe create() { return new BytecodeProbe(); }
    static int fields(BytecodeProbe p, int v, int s) {
        p.value = v;
        shared = s;
        return p.value + shared;
    }
    static IntUnaryOperator capture(int n) { return x -> x + n; }
    static int lambda(int n, int x) { return capture(n).applyAsInt(x); }
    static int divide(int d) {
        try { return 67 / d; }
        catch (ArithmeticException e) { return -1; }
    }
    public static void main(String[] args) {
        Child child = new Child();
        String same = "x";
        Object object = same;
        System.out.println("arithmetic=" + arithmetic(60, 7) + "," + arithmetic(67, 7)
                + " mixed=" + mixed(67, 7L, 2.0));
        System.out.println("virtual=" + viaBase(child, C) + " interface=" + viaInterface(child, C)
                + " super=" + child.superApply(C) + " overload=" + overloadObject(object) + "," + overloadString(same));
        System.out.println("fields=" + fields(create(), C, 7) + " lambda=" + lambda(7, C));
        System.out.println("divide=" + divide(1) + "," + divide(0));
    }
}
