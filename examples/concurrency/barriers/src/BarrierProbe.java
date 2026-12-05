// Theory: knowledge/03-concurrency/barriers.md
// Theory: knowledge/03-concurrency/java-memory-model.md
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.Phaser;
import java.util.concurrent.TimeoutException;

public class BarrierProbe {
    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    interface Action { void run() throws Exception; }
    static void expect(Class<? extends Throwable> type, Action action) throws InterruptedException {
        Throwable actual = null;
        try { action.run(); } catch (Throwable failure) { actual = failure; }
        if (actual instanceof InterruptedException e && type != InterruptedException.class) throw e;
        check(actual != null && actual.getClass() == type, "expected " + type.getSimpleName());
    }

    static void checkControllerInterrupt() throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException("controller interrupted");
    }

    // Each child owns its failure slot; the controller reads it only after termination.
    static final class Child {
        final Thread thread;
        Throwable failure;
        final boolean cleanupOnly;
        volatile boolean cleanupRequested;
        InterruptedException expectedCleanup, independentInterrupt; // actor-owned identities
        boolean reported; // controller only
        boolean cancelledByCleanup() { return failure != null && failure == expectedCleanup; }
        String diagnostic(String prefix) {
            if (cancelledByCleanup()) return prefix + ": controlled cleanup cancellation (" + thread.getName() + ")";
            if (failure instanceof InterruptedException) {
                String kind = failure == independentInterrupt ? "independent interruption" : "interruption attribution unknown";
                return prefix + ": " + kind + " (" + thread.getName() + ")";
            }
            return prefix;
        }
        void atInterruptibleOperation(InterruptedException error) {
            // Only explicitly enrolled actors with no other interrupt source in this fixture.
            // A request alone, outside the operation catch, does not classify an error.
            if (cleanupOnly && cleanupRequested) expectedCleanup = error;
        }
        void requestCleanup() {
            cleanupRequested = true;
            thread.interrupt();
        }
        Child(Scope owner, String name, Action action, boolean cleanupOnly) {
            this.cleanupOnly = cleanupOnly;
            thread = new Thread(() -> {
                owner.current.set(this);
                try { action.run(); } catch (Throwable e) { failure = e; }
                finally { owner.current.remove(); }
            }, name);
        }
    }
    static final class Scope implements AutoCloseable {
        final long started = System.nanoTime();
        volatile boolean aborted; // written only in cleanup; no normal payload publication
        final List<Child> children = new ArrayList<>();
        private final ThreadLocal<Child> current = new ThreadLocal<>();
        final List<CountDownLatch> gates = new ArrayList<>();
        final List<Phaser> phasers = new ArrayList<>();
        private final boolean injectLateInterrupt;
        Scope() { this(false); }
        // Test-only injection; true is used only by an isolated test controller.
        Scope(boolean injectLateInterrupt) { this.injectLateInterrupt = injectLateInterrupt; }
        long left() { return Math.max(0, TimeUnit.SECONDS.toNanos(8) - (System.nanoTime() - started)); }
        CountDownLatch gate() {
            var gate = new CountDownLatch(1); gates.add(gate); return gate;
        }
        interface Wait<T> { T run() throws InterruptedException; }
        <T> T interruptible(Wait<T> operation) throws InterruptedException {
            try { return operation.run(); }
            catch (InterruptedException error) {
                Child child = current.get();
                if (child != null) child.atInterruptibleOperation(error);
                throw error;
            }
        }
        void pending() throws InterruptedException {
            Child child = current.get();
            if (child == null) { checkControllerInterrupt(); return; }
            if (Thread.interrupted()) {
                var error = new InterruptedException("worker pending interrupt: " + child.thread.getName());
                // Explicit pending-status boundary, not a claim that a wait threw IE.
                child.atInterruptibleOperation(error);
                throw error;
            }
        }
        void independent(InterruptedException actual) {
            Child child = current.get();
            check(child != null && !child.cleanupRequested, "independent origin before cleanup request");
            child.independentInterrupt = actual;
        }
        void await(CountDownLatch gate) throws InterruptedException {
            Child child = current.get();
            if (child == null || !child.cleanupOnly) pending();
            check(interruptible(() -> gate.await(left(), TimeUnit.NANOSECONDS)), "checkpoint timeout");
            pending();
        }
        Phaser register(Phaser phaser) { phasers.add(phaser); return phaser; }
        Child start(String name, Action action) { return start(name, action, false); }
        // Only use for closed fixture roles whose sole interrupt source is this Scope's cleanup.
        Child startControlled(String name, Action action) { return start(name, action, true); }
        private Child start(String name, Action action, boolean cleanupOnly) {
            var child = new Child(this, name, action, cleanupOnly); children.add(child);
            try { child.thread.start(); }
            catch (RuntimeException | Error failure) { children.remove(child); throw failure; }
            return child;
        }
        void join(Child child) throws InterruptedException {
            checkControllerInterrupt();
            boolean terminated = child.thread.join(Duration.ofNanos(left()));
            checkControllerInterrupt();
            check(terminated, "join timeout");
            check(child.thread.getState() == Thread.State.TERMINATED && !child.thread.isAlive(), "not terminated");
            if (child.failure != null && !child.reported) {
                child.reported = true;
                throw new AssertionError(child.diagnostic("child failed"), child.failure);
            }
        }
        static AssertionError append(AssertionError first, AssertionError next) {
            if (first == null) return next;
            first.addSuppressed(next); return first;
        }
        @Override public void close() {
            long cleanupStarted = System.nanoTime();
            aborted = true;
            for (var gate : gates) gate.countDown();
            for (var phaser : phasers) if (!phaser.isTerminated()) phaser.forceTermination();
            for (var child : children) if (child.thread.isAlive()) child.requestCleanup();
            boolean interrupted = Thread.interrupted();
            AssertionError error = null;
            try {
                for (var child : children) {
                    while (child.thread.isAlive()) {
                        long remaining = TimeUnit.SECONDS.toNanos(3) - (System.nanoTime() - cleanupStarted);
                        if (remaining <= 0) break;
                        try { child.thread.join(Duration.ofNanos(remaining)); }
                        catch (InterruptedException e) { interrupted = true; }
                    }
                    if (child.thread.getState() != Thread.State.TERMINATED) {
                        error = append(error, new AssertionError("cleanup did not confirm termination"));
                    } else if (child.failure != null && !child.reported && !child.cancelledByCleanup()) {
                        child.reported = true;
                        error = append(error, new AssertionError(child.diagnostic("child failed during scope"), child.failure));
                    }
                }
                // All joins are over; a request can arrive without any blocking call throwing IE.
                if (injectLateInterrupt) Thread.currentThread().interrupt();
                interrupted |= Thread.interrupted();
                if (interrupted) error = append(error, new AssertionError("controller interrupted during cleanup"));
                if (error != null) throw error;
            } finally { if (interrupted) Thread.currentThread().interrupt(); }
        }
    }

    static final TimeUnit NS = TimeUnit.NANOSECONDS;

    static long remaining(Scope s) {
        long left = s.left();
        check(left > 0, "work budget exhausted");
        return left;
    }
    static int cross(Scope s, CyclicBarrier barrier) throws Exception {
        s.pending();
        check(!s.aborted, "aborted barrier");
        int index;
        try { index = barrier.await(remaining(s), NS); }
        catch (InterruptedException actual) {
            Child child = s.current.get();
            if (child != null) child.atInterruptibleOperation(actual);
            throw actual;
        }
        s.pending();
        check(!s.aborted, "aborted barrier return");
        return index;
    }

    static void cbPreinterrupt(boolean timed) throws Exception {
        var barrier = new CyclicBarrier(2);
        checkControllerInterrupt();
        Thread.currentThread().interrupt();
        try {
            if (timed) barrier.await(0, NS); else barrier.await();
            throw new AssertionError("preinterrupt returned normally");
        } catch (InterruptedException expected) {
            check(!Thread.currentThread().isInterrupted() && barrier.isBroken(), "CB IE clear and broken");
        }
    }

    static void r01() throws Exception {
        expect(IllegalArgumentException.class, () -> new CyclicBarrier(0));
        expect(IllegalArgumentException.class, () -> new CyclicBarrier(-1));
        var one = new CyclicBarrier(1, null);
        check(one.await(0, NS) == 0 && one.await() == 0 && !one.isBroken()
                && one.getNumberWaiting() == 0, "sole party reuse");
        int[] actions = {0};
        var active = new CyclicBarrier(1, () -> actions[0]++);
        check(active.await(0, NS) == 0 && active.await() == 0 && actions[0] == 2, "one action per trip");
        for (long timeout : new long[]{0, -67, TimeUnit.MILLISECONDS.toNanos(10)}) {
            var two = new CyclicBarrier(2);
            expect(TimeoutException.class, () -> two.await(timeout, NS));
            check(two.isBroken(), "timeout breaks generation");
            expect(BrokenBarrierException.class, () -> two.await(0, NS));
            two.reset();
            check(!two.isBroken() && two.getParties() == 2 && two.getNumberWaiting() == 0, "quiescent reset");
            expect(TimeoutException.class, () -> two.await(0, NS));
            check(two.isBroken(), "fresh timeout after reset");
        }
        try (var s = new Scope()) {
            s.join(s.start("CB timed preinterrupt", () -> cbPreinterrupt(true)));
            s.join(s.start("CB void preinterrupt", () -> cbPreinterrupt(false)));
        }
        System.out.println("R01 CB quiescent API/reuse/timeout/IE/reset=OK");
    }

    static void r02() throws Exception {
        try (var s = new Scope()) {
            int[][] slots = new int[2][2];
            int[][] indices = new int[2][2];
            int[] sums = new int[2], generation = {0};
            Thread[] actors = new Thread[2];
            var barrier = new CyclicBarrier(2, () -> {
                int g = generation[0]++;
                check(g < 2 && slots[g][0] == 67 + 2*g && slots[g][1] == 68 + 2*g, "action inputs");
                sums[g] = slots[g][0] + slots[g][1];
                actors[g] = Thread.currentThread();
            });
            Child[] workers = new Child[2];
            for (int id = 0; id < 2; id++) {
                int party = id;
                workers[id] = s.startControlled("CB party " + id, () -> {
                    for (int g = 0; g < 2; g++) {
                        slots[g][party] = 67 + 2*g + party;
                        int index = cross(s, barrier);
                        check(slots[g][0] == 67 + 2*g && slots[g][1] == 68 + 2*g
                                && sums[g] == 135 + 4*g, "CB peer/action publication");
                        check((index == 0) == (actors[g] == Thread.currentThread()), "action actor iff index0");
                        indices[g][party] = index;
                    }
                });
            }
            s.join(workers[0]); s.join(workers[1]);
            for (int[] row : indices) check((row[0] == 0 && row[1] == 1) || (row[0] == 1 && row[1] == 0), "unordered indices");
            check(generation[0] == 2 && !barrier.isBroken(), "two normal generations");
            allTerminated(s, 2);
        }
        System.out.println("R02 CB two generations/action/peer slots/indices=OK");
    }

    enum Result { IE, BBE, SENTINEL, TIMEOUT, ADVANCED, ABORT }
    static final class Outcome {
        Result result;
        Throwable error;
        int phase;
    }

    static void r03() throws Exception {
        try (var s = new Scope()) {
            var barrier = new CyclicBarrier(3);
            var intent = new CountDownLatch(1);
            Outcome a = new Outcome(), b = new Outcome();
            Child first = s.start("CB peer", () -> {
                intent.countDown();
                try { barrier.await(remaining(s), NS); throw new AssertionError("impossible trip"); }
                catch (BrokenBarrierException expected) { a.result = Result.BBE; }
            });
            s.await(intent);
            Child second = s.start("CB initiator", () -> {
                long time = remaining(s);
                checkControllerInterrupt();
                Thread.currentThread().interrupt();
                try { barrier.await(time, NS); throw new AssertionError("impossible trip"); }
                catch (InterruptedException expected) {
                    check(!Thread.currentThread().isInterrupted(), "initiator IE clears flag");
                    b.result = Result.IE;
                }
            });
            s.join(first); s.join(second);
            check(a.result == Result.BBE && b.result == Result.IE && barrier.isBroken(), "IE/peer BBE");
            allTerminated(s, 2);
        }
        try (var s = new Scope()) {
            var sentinel = new IllegalStateException("action sentinel");
            Thread[] actor = new Thread[1];
            int[] actions = {0};
            var barrier = new CyclicBarrier(2, () -> {
                actor[0] = Thread.currentThread(); actions[0]++; throw sentinel;
            });
            Outcome[] results = {new Outcome(), new Outcome()};
            Child[] workers = new Child[2];
            for (int i = 0; i < 2; i++) {
                Outcome out = results[i];
                workers[i] = s.start("CB action party " + i, () -> {
                    try { barrier.await(remaining(s), NS); throw new AssertionError("failed action succeeded"); }
                    catch (BrokenBarrierException expected) { out.result = Result.BBE; }
                    catch (RuntimeException failure) {
                        if (failure != sentinel) throw failure;
                        out.error = failure; out.result = Result.SENTINEL;
                    }
                });
            }
            s.join(workers[0]); s.join(workers[1]);
            check(actions[0] == 1 && barrier.isBroken(), "one failed action");
            for (int i = 0; i < 2; i++) {
                boolean executed = actor[0] == workers[i].thread;
                check(results[i].result == (executed ? Result.SENTINEL : Result.BBE)
                        && results[i].error == (executed ? sentinel : null), "exact action failure identity");
            }
            check(actor[0] == workers[0].thread || actor[0] == workers[1].thread, "registered action actor");
            allTerminated(s, 2);
        }
        var fresh = new CyclicBarrier(2);
        expect(TimeoutException.class, () -> fresh.await(0, NS));
        check(fresh.isBroken(), "broken before recovery");
        fresh.reset();
        check(!fresh.isBroken() && fresh.getNumberWaiting() == 0 && fresh.getParties() == 2, "quiescent recovery");
        try (var s = new Scope()) {
            int[] indices = new int[2];
            Child a = s.startControlled("CB reset A", () -> indices[0] = cross(s, fresh));
            Child b = s.startControlled("CB reset B", () -> indices[1] = cross(s, fresh));
            s.join(a); s.join(b);
            check((indices[0] == 0 && indices[1] == 1) || (indices[0] == 1 && indices[1] == 0), "reset success");
            check(!fresh.isBroken(), "recovered generation");
            allTerminated(s, 2);
        }
        System.out.println("R03 CB initiating IE/peer BBE/action sentinel/quiescent recovery=OK");
    }

    static void ledger(Phaser p, int phase, int registered, int arrived, int unarrived) {
        check(!p.isTerminated() && p.getPhase() == phase && p.getRegisteredParties() == registered
                && p.getArrivedParties() == arrived && p.getUnarrivedParties() == unarrived, "quiescent ledger");
    }

    static void r04() throws Exception {
        expect(IllegalArgumentException.class, () -> new Phaser(-1));
        var p = new Phaser();
        try {
            ledger(p, 0, 0, 0, 0);
            expect(IllegalArgumentException.class, () -> p.bulkRegister(-1));
            check(p.register() == 0 && p.bulkRegister(2) == 0 && p.bulkRegister(0) == 0, "registrations");
            ledger(p, 0, 3, 0, 3);
            check(p.arrive() == 0, "first old phase"); ledger(p, 0, 3, 1, 2);
            check(p.arriveAndDeregister() == 0, "remove other obligation"); ledger(p, 0, 2, 1, 1);
            check(p.arrive() == 0, "last old phase"); ledger(p, 1, 2, 0, 2);
            check(p.awaitAdvance(0) == 1 && p.awaitAdvance(-67) == -67, "wait-only");
            ledger(p, 1, 2, 0, 2);
            check(p.register() == 1, "midphase register"); ledger(p, 1, 3, 0, 3);
            p.arriveAndDeregister(); ledger(p, 1, 2, 0, 2);
            p.arriveAndDeregister(); ledger(p, 1, 1, 0, 1);
            p.arriveAndDeregister();
            check(p.isTerminated() && p.getPhase() < 0 && p.getRegisteredParties() == 0, "default terminal");
            check(p.register() < 0 && p.bulkRegister(2) < 0 && p.arrive() < 0
                    && p.arriveAndDeregister() < 0 && p.arriveAndAwaitAdvance() < 0
                    && p.awaitAdvance(-67) == -67 && p.awaitAdvance(1) < 0
                    && p.getRegisteredParties() == 0, "valid terminal calls");
        } finally { if (!p.isTerminated()) p.forceTermination(); }
        var combined = new Phaser(1);
        try {
            combined.arriveAndAwaitAdvance();
            ledger(combined, 1, 1, 0, 1);
        } finally { combined.forceTermination(); }

        int[] seen = {-1, -1, 0};
        var threshold = new Phaser(1) {
            @Override protected boolean onAdvance(int phase, int registered) {
                seen[0] = phase; seen[1] = registered; seen[2]++;
                return phase == 1;
            }
        };
        try {
            int saved = threshold.arrive();
            check(saved == 0 && threshold.awaitAdvance(saved) == 1, "custom first advance");
            check(seen[0] == 0 && seen[1] == 1 && seen[2] == 1, "first hook args");
            saved = threshold.arrive();
            check(saved == 1 && threshold.awaitAdvance(saved) < 0 && threshold.isTerminated()
                    && seen[0] == 1 && seen[1] == 1 && seen[2] == 2, "custom threshold");
        } finally { if (!threshold.isTerminated()) threshold.forceTermination(); }
        var empty = new Phaser(1) {
            @Override protected boolean onAdvance(int phase, int registered) { return false; }
        };
        try {
            empty.arriveAndDeregister(); ledger(empty, 1, 0, 0, 0);
            check(empty.register() == 1, "empty nonterminal can register"); ledger(empty, 1, 1, 0, 1);
        } finally { empty.forceTermination(); }

        var sentinel = new IllegalArgumentException("hook sentinel");
        var brokenHook = new Phaser(1) {
            @Override protected boolean onAdvance(int phase, int registered) { throw sentinel; }
        };
        try {
            try { brokenHook.arrive(); throw new AssertionError("hook returned normally"); }
            catch (RuntimeException e) { check(e == sentinel, "same hook error"); }
            check(brokenHook.getPhase() == 0 && !brokenHook.isTerminated(), "hook error without advance");
        } finally { brokenHook.forceTermination(); }
        check(brokenHook.isTerminated(), "explicit hook abort");
        System.out.println("R04 Phaser ledger/registration/terminal and hook controls=OK");
    }

    static void advance(Scope s, Phaser p, int expected) throws Exception {
        s.pending();
        check(!s.aborted, "aborted before arrival");
        int saved = p.arrive();
        check(saved == expected, "arrival phase");
        int observed;
        try { observed = p.awaitAdvanceInterruptibly(saved, remaining(s), NS); }
        catch (InterruptedException actual) {
            Child child = s.current.get();
            if (child != null) child.atInterruptibleOperation(actual);
            throw actual;
        }
        s.pending();
        check(!s.aborted && observed == expected + 1, "normal nonterminal advance");
    }

    static void phaseRead(int[][] slots, int[] sums, int phase) {
        int base = 67 + 3*phase;
        check(slots[phase][0] == base && slots[phase][1] == base+1 && slots[phase][2] == base+2
                && sums[phase] == 3*base+3, "phase payload and hook result");
    }

    static void phaseParty(Scope s, Phaser p, int id, int[][] slots, int[] sums, boolean[] finished) throws Exception {
        slots[0][id] = 67 + id;
        advance(s, p, 0);
        phaseRead(slots, sums, 0);
        check(!s.aborted, "abort before phase1");
        slots[1][id] = 70 + id;
        if (id == 1) {
            check(p.arriveAndDeregister() == 1, "B leaves once after phase0 read");
        } else {
            advance(s, p, 1);
            phaseRead(slots, sums, 1);
            check(!s.aborted, "abort before final deregistration");
            check(p.arriveAndDeregister() == 2, "final obligation");
        }
        finished[id] = true;
    }

    static void r05() throws Exception {
        try (var s = new Scope()) {
            int[][] slots = new int[2][3];
            int[] sums = new int[2], counts = {-1, -1, -1};
            boolean[] finished = new boolean[3];
            int[] hooks = {0};
            Phaser p = s.register(new Phaser(3) {
                @Override protected boolean onAdvance(int phase, int registered) {
                    check(phase == hooks[0]++ && phase < 3, "hook sequence");
                    counts[phase] = registered;
                    if (phase < 2) {
                        int base = 67 + 3*phase;
                        check(slots[phase][0] == base && slots[phase][1] == base+1
                                && slots[phase][2] == base+2, "hook input");
                        sums[phase] = slots[phase][0] + slots[phase][1] + slots[phase][2];
                    }
                    check(registered == (phase == 0 ? 3 : phase == 1 ? 2 : 0), "hook registered parties");
                    return registered == 0;
                }
            });
            Child a = s.startControlled("Phaser A", () -> phaseParty(s, p, 0, slots, sums, finished));
            Child b = s.startControlled("Phaser B", () -> phaseParty(s, p, 1, slots, sums, finished));
            phaseParty(s, p, 2, slots, sums, finished);
            s.join(a); s.join(b);
            check(finished[0] && finished[1] && finished[2] && hooks[0] == 3
                    && counts[0] == 3 && counts[1] == 2 && counts[2] == 0
                    && p.isTerminated() && p.getPhase() < 0 && p.getRegisteredParties() == 0, "normal terminal outcomes");
            allTerminated(s, 2);
        }
        System.out.println("R05 Phaser phases 204/213 and deregistration 3/2/0=OK");
    }

    static void failedWait(boolean interrupt) throws Exception {
        try (var s = new Scope()) {
            Phaser p = s.register(new Phaser(2));
            Outcome out = new Outcome();
            Child child = s.start("Phaser failed wait", () -> {
                int saved = p.arrive();
                check(saved == 0, "arrived once");
                if (interrupt) {
                    checkControllerInterrupt();
                    Thread.currentThread().interrupt();
                }
                try {
                    p.awaitAdvanceInterruptibly(saved, 0, NS);
                    throw new AssertionError("impossible advance");
                } catch (TimeoutException e) {
                    check(!interrupt, "expected IE not TE");
                    out.result = Result.TIMEOUT;
                } catch (InterruptedException e) {
                    check(interrupt && !Thread.currentThread().isInterrupted(), "I-P stable IE clears");
                    out.result = Result.IE;
                }
            });
            s.join(child);
            check(out.result == (interrupt ? Result.IE : Result.TIMEOUT), "explicit wait failure");
            ledger(p, 0, 2, 1, 1);
            int saved = p.arrive();
            check(saved == 0 && p.awaitAdvance(saved) == 1, "real controller arrival advances");
            ledger(p, 1, 2, 0, 2);
            p.forceTermination();
            check(p.isTerminated() && p.getRegisteredParties() == 2, "abort remaining future obligations");
            allTerminated(s, 1);
        }
    }

    static void flagCases() throws Exception {
        var p = new Phaser(1);
        try {
            p.arrive();
            for (boolean timed : new boolean[]{false, true}) {
                checkControllerInterrupt();
                Thread.currentThread().interrupt();
                int observed = timed ? p.awaitAdvanceInterruptibly(0, 0, NS) : p.awaitAdvanceInterruptibly(0);
                check(observed == 1 && Thread.currentThread().isInterrupted(), "I-P different phase preserves flag");
                check(Thread.interrupted(), "clear only injected flag");
                Thread.currentThread().interrupt();
                try {
                    if (timed) p.awaitAdvanceInterruptibly(1, 0, NS); else p.awaitAdvanceInterruptibly(1);
                    throw new AssertionError("I-P stable wait returned normally");
                } catch (InterruptedException expected) {
                    check(!Thread.currentThread().isInterrupted(), "I-P stable phase clears flag");
                }
            }
            ledger(p, 1, 1, 0, 1);
        } finally { p.forceTermination(); }
    }

    static void r06() throws Exception {
        failedWait(false); failedWait(true);
        try (var s = new Scope()) {
            s.join(s.start("isolated I-P flags", BarrierProbe::flagCases));
        }
        try (var s = new Scope()) {
            Phaser p = s.register(new Phaser(2));
            var intent = new CountDownLatch(1);
            Outcome out = new Outcome();
            Child a = s.start("uninterruptible advance", () -> {
                int saved = p.arrive(); check(saved == 0, "saved phase");
                checkControllerInterrupt();
                intent.countDown();
                Thread.currentThread().interrupt();
                out.phase = p.awaitAdvance(saved);
                check(out.phase == 1 && Thread.currentThread().isInterrupted(), "I-P uninterruptible advance preserves flag");
                check(Thread.interrupted(), "clear deliberate flag");
                out.result = Result.ADVANCED;
            });
            s.await(intent);
            ledger(p, 0, 2, 1, 1);
            check(p.arrive() == 0, "real last arrival");
            s.join(a);
            check(out.result == Result.ADVANCED && out.phase == 1, "normal phase result");
            p.forceTermination();
            allTerminated(s, 1);
        }
        try (var s = new Scope()) {
            Phaser p = s.register(new Phaser(2));
            var intent = new CountDownLatch(1);
            Outcome out = new Outcome();
            Child a = s.start("terminated wait", () -> {
                int saved = p.arrive(); check(saved == 0, "saved phase");
                intent.countDown();
                out.phase = p.awaitAdvanceInterruptibly(saved, remaining(s), NS);
                check(out.phase < 0, "terminal wait negative");
                out.result = Result.ABORT;
            });
            s.await(intent);
            ledger(p, 0, 2, 1, 1);
            p.forceTermination();
            s.join(a);
            check(out.result == Result.ABORT && p.isTerminated() && p.getRegisteredParties() == 2
                    && p.register() < 0 && p.getRegisteredParties() == 2, "abort without new arrival");
            allTerminated(s, 1);
        }
        System.out.println("R06 Phaser wait failures/I-P status/actual advance/abort=OK");
    }

    // Cleanup itself must release an uninterruptible waiter without a fake arrival.
    static void forceCleanupControl() throws InterruptedException {
        var s = new Scope();
        var primary = new IllegalStateException("abort primary");
        Phaser p = s.register(new Phaser(2));
        var intent = new CountDownLatch(1);
        Outcome out = new Outcome();
        try {
            try (s) {
                s.start("cleanup uninterruptible", () -> {
                    int saved = p.arrive(); check(saved == 0, "saved phase");
                    intent.countDown();
                    out.phase = p.awaitAdvance(saved);
                    check(out.phase < 0 && s.aborted, "cleanup is abort, not advance");
                    out.result = Result.ABORT;
                });
                s.await(intent);
                ledger(p, 0, 2, 1, 1);
                throw primary;
            }
        } catch (IllegalStateException e) {
            check(e == primary && e.getSuppressed().length == 0, "primary preserved on forced cleanup");
            allTerminated(s, 1);
            check(out.result == Result.ABORT && p.isTerminated() && p.getRegisteredParties() == 2, "force cleanup result");
        }
    }

    static void allTerminated(Scope scope, int expectedCount) {
        check(scope.children.size() == expectedCount, "registered child count");
        for (Child child : scope.children) {
            check(!child.thread.isAlive() && child.thread.getState() == Thread.State.TERMINATED,
                    "control cleanup termination");
        }
    }

    // A lone reported failure is not a second cleanup failure. A distinct one is.
    static void failureControl(boolean secondaryFailure) throws InterruptedException {
        var scope = new Scope();
        var sentinel = new IllegalStateException("worker sentinel");
        var secondary = new IllegalArgumentException("cleanup peer sentinel");
        AssertionError primary = null;
        try {
            try (scope) {
                if (secondaryFailure) {
                    var ready = new CountDownLatch(1); var release = scope.gate();
                    scope.startControlled("cleanup peer", () -> {
                        ready.countDown();
                        try { scope.await(release); }
                        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                        throw secondary;
                    });
                    scope.await(ready);
                }
                Child broken = scope.start("failure", () -> { throw sentinel; });
                try { scope.join(broken); }
                catch (AssertionError e) { primary = e; throw e; }
                throw new AssertionError("masked child failure");
            }
        } catch (AssertionError e) {
            check(e == primary && e.getCause() == sentinel, "primary identity/cause");
            Throwable[] suppressed = e.getSuppressed();
            if (secondaryFailure) {
                check(suppressed.length == 1 && suppressed[0].getCause() == secondary
                        && suppressed[0].getSuppressed().length == 0, "distinct secondary failure");
            } else {
                check(suppressed.length == 0, "duplicate reported failure");
            }
            allTerminated(scope, secondaryFailure ? 2 : 1);
        }
    }

    static void completedJoinControl() throws InterruptedException {
        var scope = new Scope();
        try {
            try (scope) {
                Child done = scope.start("completed child", () -> {});
                scope.join(done);
                Thread.currentThread().interrupt();
                scope.join(done);
                throw new AssertionError("masked completed join interruption");
            }
        } catch (InterruptedException e) {
            check("controller interrupted".equals(e.getMessage()) && !Thread.currentThread().isInterrupted()
                    && e.getSuppressed().length == 0, "completed join IE/cleanup");
            allTerminated(scope, 1);
        }
    }

    static void lateCleanupControl(boolean withPrimary) throws InterruptedException {
        var scope = new Scope(true);
        var primary = new IllegalStateException("controller primary sentinel");
        try {
            try (scope) {
                scope.join(scope.start("completed child", () -> {}));
                if (withPrimary) throw primary;
            }
            throw new AssertionError("masked late cleanup interruption");
        } catch (RuntimeException | AssertionError e) {
            Throwable cleanup = e;
            if (withPrimary) {
                check(e == primary && e.getSuppressed().length == 1, "late cleanup primary/suppressed");
                cleanup = e.getSuppressed()[0];
            }
            check(cleanup instanceof AssertionError && "controller interrupted during cleanup".equals(cleanup.getMessage())
                    && cleanup.getSuppressed().length == 0 && Thread.currentThread().isInterrupted(),
                    "late cleanup error/restored status");
            allTerminated(scope, 1);
            // Deliberate test-controller flag, never main's status.
            Thread.interrupted();
        }
    }

    static void interruptionControl() throws InterruptedException {
        var scope = new Scope(); var ready = new CountDownLatch(1); var release = scope.gate(); var never = new CountDownLatch(1);
        try {
            try (scope) {
                scope.startControlled("peer", () -> {
                    ready.countDown();
                    try { scope.await(release); }
                    catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                });
                scope.await(ready); Thread.currentThread().interrupt(); scope.await(never);
                throw new AssertionError("masked controller interruption");
            }
        } catch (InterruptedException e) {
            check(!Thread.currentThread().isInterrupted() && e.getSuppressed().length == 0, "IE propagation/cleanup");
            for (Child child : scope.children) check(child.thread.getState() == Thread.State.TERMINATED, "interrupt cleanup");
        }
    }
    // R1: actual controlled IE, known independent IE, and unknown IE; exact identity.
    static void causalControls() throws InterruptedException {
        for (int kind = 0; kind < 3; kind++) {
            var scope = new Scope();
            var primary = new IllegalStateException("causal controller primary");
            var ready = new CountDownLatch(1);
            var hold = new CountDownLatch(1); // never a release gate
            var origin = new CountDownLatch(1);
            var actual = new InterruptedException[1];
            boolean[] exited = {false};
            final int mode = kind;
            Child child = null;
            try {
                try (scope) {
                    if (mode == 0) {
                        child = scope.startControlled("controlled cancellation", () -> {
                            ready.countDown();
                            try {
                                scope.await(hold);
                                throw new AssertionError("closed hold passed");
                            } catch (InterruptedException error) {
                                actual[0] = error;
                                throw error;
                            } finally { exited[0] = true; }
                        });
                    } else {
                        child = scope.start("deferred interruption", () -> {
                            try {
                                Thread.currentThread().interrupt(); // independent, before abort
                                try {
                                    origin.await(scope.left(), TimeUnit.NANOSECONDS);
                                    throw new AssertionError("missing original IE");
                                } catch (InterruptedException error) {
                                    actual[0] = error;
                                    if (mode == 1) scope.independent(error);
                                }
                                ready.countDown();
                                try {
                                    check(!hold.await(scope.left(), TimeUnit.NANOSECONDS), "hold opened");
                                    throw new AssertionError("cleanup interrupt missing");
                                } catch (InterruptedException cleanup) {
                                    check(cleanup != actual[0], "distinct actual cleanup IE");
                                    throw actual[0]; // deliver original only after teardown request
                                }
                            } finally { exited[0] = true; }
                        });
                    }
                    scope.await(ready);
                    throw primary;
                }
            } catch (IllegalStateException error) {
                check(error == primary && child != null && child.thread.getState() == Thread.State.TERMINATED
                        && actual[0] != null && child.failure == actual[0] && child.cleanupRequested
                        && exited[0] && hold.getCount() == 1 && origin.getCount() == 1
                        && !Thread.currentThread().isInterrupted(), "actual causal body and primary");
                Throwable[] suppressed = error.getSuppressed();
                if (mode == 0) {
                    check(child.cancelledByCleanup() && suppressed.length == 0, "known cancellation is not independent failure");
                } else {
                    check(!child.cancelledByCleanup() && suppressed.length == 1
                            && suppressed[0].getCause() == actual[0]
                            && suppressed[0].getMessage().contains(mode == 1
                                ? "independent interruption" : "interruption attribution unknown"),
                            "original distinct/unknown IE retained exactly once");
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        causalControls();
        r01(); r02(); r03(); r04(); r05(); r06();
        forceCleanupControl();
        failureControl(false); failureControl(true);
        try (var scope = new Scope()) {
            scope.join(scope.start("await interrupt control", BarrierProbe::interruptionControl));
            scope.join(scope.start("completed join control", BarrierProbe::completedJoinControl));
            scope.join(scope.start("late cleanup control", () -> lateCleanupControl(false)));
            scope.join(scope.start("late cleanup primary control", () -> lateCleanupControl(true)));
        }
        checkControllerInterrupt();
    }
}
