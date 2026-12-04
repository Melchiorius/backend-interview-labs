package edu.labs.semaphore;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Theory: knowledge/03-concurrency/semaphore.md
// Exercise: exercises/concurrency/semaphore-limited-service/README.md
// Testing concepts: JUnit, Mockito, Thread, CountDownLatch, interruption.
@ExtendWith(MockitoExtension.class)
class LimitedServiceTest {
    @Mock Gateway gateway;

    @Test
    void validatesArguments() {
        assertThrows(IllegalArgumentException.class, () -> new LimitedService(0, gateway));
        assertThrows(IllegalArgumentException.class, () -> new LimitedService(-1, gateway));
        assertThrows(NullPointerException.class, () -> new LimitedService(1, null));
    }

    @Test
    void delegatesAndReturnsResult() throws Exception {
        when(gateway.execute()).thenReturn("67");
        assertEquals("67", new LimitedService(2, gateway).call());
        verify(gateway).execute();
    }

    @Test
    void releasesPermitWhenGatewayThrows() throws Exception {
        try (Scope scope = new Scope()) {
            Fixture f = new Fixture(scope);
            when(gateway.execute()).thenAnswer(invocation -> f.execute());
            LimitedService service = new LimitedService(1, gateway);
            var sentinel = new IllegalStateException("failed");
            Call failed = f.start(service, "exception", sentinel, false);
            failed.release.countDown();
            f.finish(failed, Outcome.GATEWAY_ERROR);
            check(failed.error == sentinel, "original gateway exception");
            f.saturateOne(service, "after exception");
            check(f.active.get() == 0 && f.peak.get() == 1, "capacity one restored");
        }
    }

    @Test
    void neverRunsMoreThanTwoGatewayCallsConcurrently() throws Exception {
        try (Scope scope = new Scope()) {
            Fixture f = new Fixture(scope);
            when(gateway.execute()).thenAnswer(invocation -> f.execute());
            LimitedService service = new LimitedService(2, gateway);
            Call a = f.holder(service, "A");
            Call b = f.holder(service, "B");
            check(f.active.get() == 2, "two actual entries before either release");
            Call c = f.start(service, "C", null, false);
            f.noEarlyEntry(c, 2);
            a.release.countDown();
            f.finish(a, Outcome.SUCCESS);
            f.awaitEntry(c, "C entry after A release");
            check(f.active.get() == 2 && b.release.getCount() == 1 && c.release.getCount() == 1,
                    "B and C overlap while both gates remain closed");
            b.release.countDown();
            c.release.countDown();
            f.finish(b, Outcome.SUCCESS);
            f.finish(c, Outcome.SUCCESS);
            check(f.active.get() == 0 && f.peak.get() == 2, "observed peak exactly two");
            verify(gateway, times(3)).execute();
        }
    }

    @Test
    void interruptionOfWaitingCallerDoesNotConsumePermit() throws Exception {
        try (Scope scope = new Scope()) {
            Fixture f = new Fixture(scope);
            when(gateway.execute()).thenAnswer(invocation -> f.execute());
            LimitedService service = new LimitedService(1, gateway);
            Call a = f.holder(service, "A");
            Call b = f.start(service, "B cancellation", null, true);
            scope.await(b.intent, "B intent (not queue membership)");
            b.child.thread.interrupt();
            f.finish(b, Outcome.CANCELLED_IE);
            check(b.entries.get() == 0 && f.active.get() == 1 && a.release.getCount() == 1,
                    "B cancelled without gateway entry while A remains held");
            Call c = f.start(service, "C probe", null, false);
            f.noEarlyEntry(c, 1);
            a.release.countDown();
            f.finish(a, Outcome.SUCCESS);
            f.awaitEntry(c, "C entry after A release");
            c.release.countDown();
            f.finish(c, Outcome.SUCCESS);
            f.saturateOne(service, "after cancellation and normal returns");
            check(f.active.get() == 0 && f.peak.get() == 1, "capacity one restored");
        }
    }

    private enum Outcome { SUCCESS, GATEWAY_ERROR, CANCELLED_IE }

    private static final class Call {
        final String name;
        final RuntimeException sentinel;
        final CountDownLatch intent = new CountDownLatch(1);
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch entryOrDone = new CountDownLatch(1);
        final CountDownLatch release;
        final AtomicInteger entries = new AtomicInteger();
        Child child;
        Outcome outcome; // read by controller only after confirmed termination
        String result;
        Throwable error;

        Call(String name, RuntimeException sentinel, CountDownLatch release) {
            this.name = name;
            this.sentinel = sentinel;
            this.release = release;
        }
    }

    // One external Gateway stub per test, configured before any participant starts.
    private static final class Fixture {
        final Scope scope;
        final ThreadLocal<Call> current = new ThreadLocal<>();
        final AtomicInteger active = new AtomicInteger();
        final AtomicInteger peak = new AtomicInteger();

        Fixture(Scope scope) { this.scope = scope; }

        String execute() throws Exception {
            Call call = current.get();
            check(call != null, "gateway called outside its registered synchronous caller");
            check(call.entries.incrementAndGet() == 1, "duplicate entry: " + call.name);
            int now = active.incrementAndGet();
            try {
                peak.accumulateAndGet(now, Math::max);
                call.entered.countDown();
                call.entryOrDone.countDown();
                scope.await(call.release, "gateway release: " + call.name);
                if (call.sentinel != null) throw call.sentinel;
                return call.name + ":ok";
            } finally {
                active.decrementAndGet();
            }
        }

        Call start(LimitedService service, String name, RuntimeException sentinel, boolean cancel) {
            Call call = new Call(name, sentinel, scope.releaseGate());
            call.child = scope.start(name, () -> {
                current.set(call);
                try {
                    call.intent.countDown();
                    call.result = service.call();
                    call.outcome = Outcome.SUCCESS;
                } catch (InterruptedException e) {
                    if (!cancel) throw e;
                    call.error = e;
                    call.outcome = Outcome.CANCELLED_IE;
                } catch (RuntimeException e) {
                    if (sentinel == null || e != sentinel) throw e;
                    call.error = e;
                    call.outcome = Outcome.GATEWAY_ERROR;
                } finally {
                    current.remove();
                    call.entryOrDone.countDown();
                }
            });
            return call;
        }

        Call holder(LimitedService service, String name) throws InterruptedException {
            Call call = start(service, name, null, false);
            awaitEntry(call, "actual gateway entry: " + name);
            return call;
        }

        // A terminal caller is not evidence of Gateway entry. Surface its real failure
        // instead of waiting for an entry that can no longer occur (e.g. the student TODO).
        void awaitEntry(Call call, String label) throws InterruptedException {
            scope.await(call.entryOrDone, label);
            if (call.entered.getCount() != 0) {
                scope.join(call.child);
                throw new AssertionError("caller completed without gateway entry: " + call.name);
            }
        }

        void finish(Call call, Outcome expected) throws InterruptedException {
            scope.join(call.child);
            check(call.outcome == expected, "unexpected outcome " + call.name + ": " + call.outcome);
            if (expected == Outcome.SUCCESS) {
                check((call.name + ":ok").equals(call.result), "gateway result: " + call.name);
            } else {
                check(call.error != null, "missing exception: " + call.name);
            }
            check(call.entries.get() == (expected == Outcome.CANCELLED_IE ? 0 : 1),
                    "wrong gateway entry count: " + call.name);
        }

        void noEarlyEntry(Call competitor, int capacity) throws InterruptedException {
            scope.await(competitor.intent, "competitor intent: " + competitor.name);
            if (scope.observeEvent(competitor.entryOrDone)) {
                if (competitor.entered.getCount() != 0) {
                    scope.join(competitor.child);
                    throw new AssertionError("competitor completed without gateway entry: " + competitor.name);
                }
                throw new AssertionError("competitor entered during bounded negative observation");
            }
            check(competitor.entries.get() == 0 && active.get() == capacity && peak.get() <= capacity,
                    "observed excess capacity while holders remain active");
        }

        void saturateOne(LimitedService service, String phase) throws InterruptedException {
            Call holder = holder(service, phase + " holder");
            Call probe = start(service, phase + " probe", null, false);
            noEarlyEntry(probe, 1);
            holder.release.countDown();
            finish(holder, Outcome.SUCCESS);
            awaitEntry(probe, phase + " positive reuse");
            probe.release.countDown();
            finish(probe, Outcome.SUCCESS);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    @FunctionalInterface
    private interface Action { void run() throws Exception; }

    private static void checkInterrupt() throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException("controller/worker interrupted");
    }

    private static final class Child {
        final Thread thread;
        Throwable failure;
        boolean reported; // controller only

        Child(String name, Action action) {
            thread = new Thread(() -> {
                try { action.run(); } catch (Throwable e) { failure = e; }
            }, "sem-" + name);
        }
    }

    private static final class Scope implements AutoCloseable {
        private static final long WORK = TimeUnit.SECONDS.toNanos(8);
        private static final long CLEANUP = TimeUnit.SECONDS.toNanos(3);
        private static final long OBSERVATION = TimeUnit.MILLISECONDS.toNanos(250);
        private final long start = System.nanoTime();
        private final List<CountDownLatch> releases = new ArrayList<>();
        private final List<Child> children = new ArrayList<>();
        private final boolean injectLateInterrupt;

        Scope() { this(false); }
        Scope(boolean injectLateInterrupt) { this.injectLateInterrupt = injectLateInterrupt; }

        long left() { return Math.max(0, WORK - (System.nanoTime() - start)); }

        CountDownLatch releaseGate() {
            var gate = new CountDownLatch(1);
            releases.add(gate);
            return gate;
        }

        Child start(String name, Action action) {
            Child child = new Child(name, action);
            children.add(child);
            try {
                child.thread.start();
            } catch (RuntimeException | Error failure) {
                children.remove(child);
                throw failure;
            }
            return child;
        }

        void await(CountDownLatch latch, String label) throws InterruptedException {
            checkInterrupt();
            boolean reached = latch.await(left(), TimeUnit.NANOSECONDS);
            checkInterrupt();
            check(reached, "work timeout: " + label);
        }

        boolean observeEvent(CountDownLatch event) throws InterruptedException {
            checkInterrupt();
            check(left() >= OBSERVATION, "work budget exhausted before observation");
            boolean early = event.await(OBSERVATION, TimeUnit.NANOSECONDS);
            checkInterrupt();
            return early;
        }

        void join(Child child) throws InterruptedException {
            checkInterrupt();
            boolean ended = child.thread.join(Duration.ofNanos(left()));
            checkInterrupt();
            check(ended && !child.thread.isAlive(), "work join timeout: " + child.thread.getName());
            if (child.failure != null && !child.reported) {
                child.reported = true;
                throw new AssertionError("worker failed: " + child.thread.getName(), child.failure);
            }
        }

        private static AssertionError append(AssertionError first, AssertionError next) {
            if (first == null) return next;
            first.addSuppressed(next);
            return first;
        }

        @Override public void close() {
            long cleanupStart = System.nanoTime();
            for (var gate : releases) gate.countDown();
            for (var child : children) if (child.thread.isAlive()) child.thread.interrupt();
            boolean interrupted = Thread.interrupted();
            AssertionError error = null;
            try {
                for (var child : children) {
                    while (child.thread.isAlive()) {
                        long remaining = CLEANUP - (System.nanoTime() - cleanupStart);
                        if (remaining <= 0) break;
                        try { child.thread.join(Duration.ofNanos(remaining)); }
                        catch (InterruptedException e) { interrupted = true; }
                    }
                    if (child.thread.isAlive() || child.thread.getState() != Thread.State.TERMINATED) {
                        error = append(error, new AssertionError("cleanup not terminated: " + child.thread.getName()));
                    } else if (child.failure != null && !child.reported) {
                        child.reported = true;
                        error = append(error, new AssertionError("cleanup worker failure: " + child.thread.getName(),
                                child.failure));
                    }
                }
                // Test-only injection exercises the boundary after all blocking calls.
                if (injectLateInterrupt) Thread.currentThread().interrupt();
                interrupted |= Thread.interrupted();
                if (interrupted) error = append(error, new AssertionError("controller interrupted during cleanup"));
                if (error != null) throw error;
            } finally {
                if (interrupted) Thread.currentThread().interrupt();
            }
        }

        void allTerminated(int count) {
            check(children.size() == count, "registered child count");
            for (Child child : children) {
                check(!child.thread.isAlive() && child.thread.getState() == Thread.State.TERMINATED,
                        "unconfirmed control termination");
            }
        }
    }

    // Harness regression controls, not additional LimitedService requirements.
    @Test
    void harnessPreservesPrimaryAndDistinctCleanupFailure() throws Exception {
        failureControl(false);
        failureControl(true);
    }

    private static void failureControl(boolean peerFailure) throws Exception {
        Scope scope = new Scope();
        var primary = new IllegalStateException("primary worker");
        var secondary = new IllegalArgumentException("cleanup peer");
        AssertionError reported = null;
        try {
            try (scope) {
                if (peerFailure) {
                    var ready = new CountDownLatch(1);
                    var release = scope.releaseGate();
                    scope.start("peer", () -> {
                        ready.countDown();
                        try { scope.await(release, "peer release"); }
                        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                        throw secondary;
                    });
                    scope.await(ready, "peer ready");
                }
                Child broken = scope.start("broken", () -> { throw primary; });
                try { scope.join(broken); }
                catch (AssertionError e) { reported = e; throw e; }
                throw new AssertionError("missing worker failure");
            }
        } catch (AssertionError e) {
            check(e == reported && e.getCause() == primary, "primary identity and cause");
            Throwable[] suppressed = e.getSuppressed();
            check(suppressed.length == (peerFailure ? 1 : 0), "independent failure exactly once");
            if (peerFailure) check(suppressed[0].getCause() == secondary, "secondary identity");
            scope.allTerminated(peerFailure ? 2 : 1);
        }
    }

    @Test
    void harnessHandlesControllerInterruptAndLateCleanup() throws Exception {
        try (Scope outer = new Scope()) {
            outer.join(outer.start("await interrupt control", () -> interruptControl(false)));
            outer.join(outer.start("completed join control", () -> interruptControl(true)));
            outer.join(outer.start("late cleanup control", () -> lateControl(false)));
            outer.join(outer.start("late cleanup with primary", () -> lateControl(true)));
        }
    }

    private static void interruptControl(boolean completedJoin) throws Exception {
        Scope scope = new Scope();
        try {
            try (scope) {
                if (completedJoin) {
                    Child done = scope.start("done", () -> {});
                    scope.join(done);
                    Thread.currentThread().interrupt();
                    scope.join(done);
                } else {
                    var ready = new CountDownLatch(1);
                    var release = scope.releaseGate();
                    scope.start("blocked", () -> {
                        ready.countDown();
                        try { scope.await(release, "control release"); }
                        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    });
                    scope.await(ready, "control ready");
                    Thread.currentThread().interrupt();
                    scope.await(new CountDownLatch(1), "never opened");
                }
                throw new AssertionError("masked controller interruption");
            }
        } catch (InterruptedException e) {
            check(!Thread.currentThread().isInterrupted() && e.getSuppressed().length == 0,
                    "propagated IE without duplicate cleanup error");
            scope.allTerminated(1);
        }
    }

    private static void lateControl(boolean withPrimary) throws Exception {
        Scope scope = new Scope(true);
        var primary = new IllegalStateException("controller primary");
        try {
            try (scope) {
                scope.join(scope.start("done", () -> {}));
                if (withPrimary) throw primary;
            }
            throw new AssertionError("masked late cleanup interrupt");
        } catch (RuntimeException | AssertionError e) {
            Throwable cleanup = e;
            if (withPrimary) {
                check(e == primary && e.getSuppressed().length == 1, "primary plus cleanup");
                cleanup = e.getSuppressed()[0];
            }
            check(cleanup instanceof AssertionError && "controller interrupted during cleanup".equals(cleanup.getMessage())
                    && cleanup.getSuppressed().length == 0 && Thread.currentThread().isInterrupted(),
                    "late cleanup failure and restored interrupt");
            scope.allTerminated(1);
        } finally {
            Thread.interrupted(); // deliberate flag, in isolated control thread only
        }
    }
}
