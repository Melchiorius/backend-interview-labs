// Theory: knowledge/03-concurrency/atomics.md
// Theory: knowledge/03-concurrency/race-conditions.md
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicMarkableReference;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicStampedReference;
import java.util.concurrent.atomic.LongAccumulator;
import java.util.concurrent.atomic.LongAdder;

public class AtomicProbe {
    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    record Value(int number) {}

    static void arithmetic() {
        var n = new AtomicInteger(67);
        check(n.getAndIncrement() == 67 && n.get() == 68, "getAndIncrement old/current");
        check(n.incrementAndGet() == 69 && n.get() == 69, "incrementAndGet new");
        check(n.getAndAdd(2) == 69 && n.get() == 71, "getAndAdd old/current");
        check(n.addAndGet(-2) == 69 && n.get() == 69, "addAndGet new");
        check(n.getAndDecrement() == 69 && n.get() == 68, "getAndDecrement old/current");
        check(n.decrementAndGet() == 67 && n.get() == 67, "decrementAndGet new");
        check(n.getAndSet(68) == 67 && n.get() == 68, "getAndSet old/current");

        var i = new AtomicInteger(Integer.MAX_VALUE);
        var l = new AtomicLong(Long.MAX_VALUE);
        check(i.incrementAndGet() == Integer.MIN_VALUE && i.get() == Integer.MIN_VALUE, "int wrap");
        check(l.incrementAndGet() == Long.MIN_VALUE && l.get() == Long.MIN_VALUE, "long wrap");
    }

    static void comparisons() {
        var n = new AtomicInteger(67);
        check(n.compareAndSet(67, 68) && n.get() == 68, "strong success");
        check(!n.compareAndSet(67, 69) && n.get() == 68, "known mismatch");
        check(n.compareAndExchange(67, 69) == 68 && n.get() == 68, "mismatch witness");
        check(n.compareAndExchange(68, 69) == 68 && n.get() == 69, "success witness");

        // A claim flag does not describe completion of the claimed work.
        var claimed = new AtomicBoolean(false);
        check(claimed.compareAndSet(false, true) && claimed.get(), "claim");
        check(!claimed.compareAndSet(false, true) && claimed.get(), "second claim");
        check(claimed.getAndSet(false) && !claimed.get(), "old claim");

        var a = new Value(67);
        var a2 = new Value(67);
        var b = new Value(68);
        check(a != a2 && a.equals(a2), "equal distinct references");
        var ref = new AtomicReference<>(a);
        check(!ref.compareAndSet(a2, b) && ref.get() == a, "identity mismatch");
        check(ref.compareAndExchange(a2, b) == a && ref.get() == a, "reference mismatch witness");
        check(ref.compareAndExchange(a, b) == a && ref.get() == b, "reference success witness");
        var empty = new AtomicReference<Value>();
        check(empty.get() == null, "null initial");
        check(empty.compareAndSet(null, a) && empty.get() == a, "null expected");
    }

    // A and B label logical roles in a single actual thread, not concurrent workers.
    static void scriptedRetry(boolean recompute) {
        var n = new AtomicInteger(67);
        int expectedA = n.get();
        int candidateA = expectedA + 1;
        check(expectedA == 67 && candidateA == 68, "A initial observation");
        check(n.compareAndSet(67, 68), "B commits");
        check(!n.compareAndSet(expectedA, candidateA) && n.get() == 68, "A stale expected fails");
        expectedA = n.get();
        check(expectedA == 68, "A refresh");
        if (recompute) candidateA = expectedA + 1;
        check(n.compareAndSet(expectedA, candidateA), "A second comparison succeeds");
        check(n.get() == (recompute ? 69 : 68), "fresh candidate versus wrong retained candidate");
    }

    static void functions() {
        var n = new AtomicInteger(67);
        check(n.getAndUpdate(x -> x + 1) == 67 && n.get() == 68, "unary old");
        check(n.updateAndGet(x -> x + 1) == 69 && n.get() == 69, "unary new");
        check(n.getAndAccumulate(2, (current, x) -> current - x) == 69 && n.get() == 67,
                "binary old and argument order");
        check(n.accumulateAndGet(2, (current, x) -> current - x) == 65 && n.get() == 65,
                "binary new and argument order");
    }

    static void r01() {
        arithmetic();
        comparisons();
        scriptedRetry(true);
        scriptedRetry(false);
        functions();
        System.out.println("R01 sequential API/scripted retry: recompute=69, retained=68; OK");
    }

    static void stampPair(AtomicStampedReference<Value> ref, Value expected, int stamp) {
        int[] holder = new int[1];
        check(ref.get(holder) == expected && holder[0] == stamp, "coherent stamped pair");
    }

    static void markPair(AtomicMarkableReference<Value> ref, Value expected, boolean mark) {
        boolean[] holder = new boolean[1];
        check(ref.get(holder) == expected && holder[0] == mark, "coherent marked pair");
    }

    static void r02() {
        // Stable live identities throughout; the history is a scripted sequence.
        var a = new Value(67);
        var b = new Value(68);
        var c = new Value(69);
        check(a != b && b != c && a != c, "distinct identities");

        var plain = new AtomicReference<>(a);
        Value ticket = plain.get();
        plain.set(b);
        check(plain.get() == b, "ABA intermediate B");
        plain.set(a);
        check(plain.get() == ticket, "ABA same live A");
        check(plain.compareAndSet(ticket, c) && plain.get() == c, "ABA stale ticket succeeds");

        var stamped = new AtomicStampedReference<>(a, 0);
        int[] stamp = new int[1];
        Value saved = stamped.get(stamp);
        int savedStamp = stamp[0];
        check(saved == a && savedStamp == 0, "initial stamped ticket");
        check(stamped.compareAndSet(a, b, 0, 1), "stamp B1");
        stampPair(stamped, b, 1);
        check(stamped.compareAndSet(b, a, 1, 2), "stamp A2");
        stampPair(stamped, a, 2);
        check(!stamped.compareAndSet(saved, c, savedStamp, 3), "stale stamped ticket fails");
        stampPair(stamped, a, 2);
        Value fresh = stamped.get(stamp);
        check(fresh == a && stamp[0] == 2, "fresh pair");
        check(stamped.compareAndSet(fresh, c, stamp[0], 3), "fresh ticket succeeds");
        stampPair(stamped, c, 3);

        var reused = new AtomicStampedReference<>(a, 0);
        Value reusedTicket = reused.get(stamp);
        int reusedStamp = stamp[0];
        check(reusedTicket == a && reusedStamp == 0, "reuse ticket");
        check(reused.compareAndSet(a, b, 0, 1), "reuse B1");
        stampPair(reused, b, 1);
        check(reused.compareAndSet(b, a, 1, 0), "explicit stamp reuse");
        stampPair(reused, a, 0);
        check(reused.compareAndSet(reusedTicket, c, reusedStamp, 3), "reused ticket succeeds");
        stampPair(reused, c, 3);

        var mixed = new AtomicStampedReference<>(a, 0);
        Value separateRef = mixed.getReference();
        mixed.set(b, 1);
        int separateStamp = mixed.getStamp();
        check(separateRef == a && separateStamp == 1, "mixed observations from separate calls");
        stampPair(mixed, b, 1);

        var marked = new AtomicMarkableReference<>(a, false);
        boolean[] mark = new boolean[1];
        Value markedTicket = marked.get(mark);
        boolean savedMark = mark[0];
        check(markedTicket == a && !savedMark, "initial mark ticket");
        check(marked.compareAndSet(a, a, false, true), "mark transition");
        markPair(marked, a, true);
        check(!marked.compareAndSet(markedTicket, c, savedMark, true), "stale mark fails");
        markPair(marked, a, true);
        marked.set(a, false);
        markPair(marked, a, false);
        check(marked.compareAndSet(markedTicket, c, savedMark, true), "mark toggle restores ticket");
        markPair(marked, c, true);
        System.out.println("R02 scripted ABA: same ref/reused stamp/toggled mark succeed; fresh pair checked; OK");
    }

    static void r03() {
        var adder = new LongAdder();
        check(adder.sum() == 0, "adder initial");
        adder.add(67);
        adder.add(-2);
        adder.increment();
        adder.decrement();
        check(adder.sum() == 65 && adder.longValue() == 65, "quiescent sum");
        check(adder.sumThenReset() == 65 && adder.sum() == 0, "sum then reset");
        var resetAdder = new LongAdder();
        resetAdder.add(67);
        resetAdder.reset();
        check(resetAdder.sum() == 0, "adder reset");

        var max = new LongAccumulator(Long::max, Long.MIN_VALUE);
        check(max.get() == Long.MIN_VALUE, "max identity");
        max.accumulate(-7);
        max.accumulate(67);
        max.accumulate(12);
        check(max.get() == 67, "quiescent maximum");
        check(max.getThenReset() == 67 && max.get() == Long.MIN_VALUE, "max then reset");
        var resetMax = new LongAccumulator(Long::max, Long.MIN_VALUE);
        resetMax.accumulate(67);
        resetMax.reset();
        check(resetMax.get() == Long.MIN_VALUE, "max reset identity");
        var negative = new LongAccumulator(Long::max, Long.MIN_VALUE);
        negative.accumulate(-7);
        negative.accumulate(-12);
        check(negative.get() == -7, "negative-only maximum");
        System.out.println("R03 quiescent sequential: sum=65, max=67, negative max=-7; resets OK");
    }

    public static void main(String[] args) {
        r01();
        r02();
        r03();
    }
}
