// Theory: knowledge/04-jvm/jit.md
public final class JitModeProbe {
    private interface Value {
        int value();
    }

    private static final class First implements Value {
        public int value() { return 67; }
    }

    private static final class Second implements Value {
        public int value() { return 68; }
    }

    private record Pair(int left, int right) {
        int sum() { return left + right; }
    }

    private static Pair published;
    private static int rightCalls;

    private static int invoke(Value receiver) {
        return receiver.value();
    }

    private static Pair makePair() {
        return new Pair(60, 7);
    }

    private static final class DeliberateLeftException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    private static int left() {
        throw new DeliberateLeftException();
    }

    private static int right() {
        return ++rightCalls;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        int first = invoke(new First());
        int second = invoke(new Second());
        check(first == 67 && second == 68, "C01 dispatch");
        System.out.println("R01-C01=" + first + "," + second);

        int local = new Pair(60, 7).sum();
        published = makePair();
        check(local == 67 && published.sum() == 67, "C02 sums");
        System.out.println("R01-C02=" + local);

        int i = 0;
        int product = (i = 3) * i;
        check(product == 9, "C03 evaluation order");
        try {
            int unused = left() * right();
            throw new AssertionError("C03 expected left exception, got " + unused);
        } catch (DeliberateLeftException expected) {
            check(rightCalls == 0, "C03 right operand executed");
        }
        System.out.println("R01-C03=" + product + "," + rightCalls);
    }
}
