// Theory: knowledge/04-jvm/memory.md
import java.lang.ref.PhantomReference;
import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.SoftReference;
import java.lang.ref.WeakReference;

public final class ReferenceProbe {
    private static final class Payload {
        int value;
        Payload(int value) { this.value = value; }
    }

    private static void check(boolean condition, String detail) {
        if (!condition) {
            throw new AssertionError(detail);
        }
    }

    private static void clearWeak() {
        Payload payload = new Payload(67);
        ReferenceQueue<Payload> queue = new ReferenceQueue<>();
        WeakReference<Payload> first = new WeakReference<>(payload, queue);
        WeakReference<Payload> second = new WeakReference<>(payload);
        try {
            check(first != second, "C01 distinct wrappers");
            check(first.get() == payload && first.refersTo(payload), "C01 first before clear");
            check(second.get() == payload && second.refersTo(payload), "C01 second before clear");
            check(queue.poll() == null, "C01 queue before clear");
            first.clear();
            check(first.get() == null && first.refersTo(null), "C01 first cleared");
            check(queue.poll() == null, "C01 clear must not enqueue");
            check(second.get() == payload && second.refersTo(payload), "C01 second intact");
            check(payload.value == 67, "C01 payload still usable");
            System.out.println("R01-C01=clear-not-enqueue/alias-live");
        } finally {
            Reference.reachabilityFence(first);
            Reference.reachabilityFence(second);
            Reference.reachabilityFence(payload);
        }
    }

    private static void enqueueSoft() {
        Payload payload = new Payload(68);
        ReferenceQueue<Payload> queue = new ReferenceQueue<>();
        SoftReference<Payload> soft = new SoftReference<>(payload, queue);
        WeakReference<Payload> unregistered = new WeakReference<>(payload);
        try {
            check(soft.get() == payload && soft.refersTo(payload), "C02 soft before enqueue");
            check(queue.poll() == null, "C02 queue before enqueue");
            check(soft.enqueue(), "C02 registered enqueue succeeds");
            check(soft.get() == null && soft.refersTo(null), "C02 soft cleared");
            check(queue.poll() == soft, "C02 queue returns soft wrapper identity");
            check(queue.poll() == null, "C02 queue drained");
            check(payload.value == 68, "C02 payload still usable");
            check(unregistered.get() == payload && unregistered.refersTo(payload), "C02 weak before enqueue");
            check(!unregistered.enqueue(), "C02 unregistered enqueue returns false");
            check(unregistered.get() == null && unregistered.refersTo(null), "C02 unregistered cleared");
            check(queue.poll() == null, "C02 private queue still empty");
            check(payload.value == 68, "C02 payload after both operations");
            System.out.println("R01-C02=manual-enqueue/strong-live/unregistered-cleared");
        } finally {
            Reference.reachabilityFence(soft);
            Reference.reachabilityFence(unregistered);
            Reference.reachabilityFence(payload);
        }
    }

    private static void enqueuePhantom() {
        Payload payload = new Payload(67);
        ReferenceQueue<Payload> queue = new ReferenceQueue<>();
        PhantomReference<Payload> phantom = new PhantomReference<>(payload, queue);
        try {
            check(phantom.get() == null, "C03 get always null");
            check(phantom.refersTo(payload) && !phantom.refersTo(null), "C03 referent present");
            check(queue.poll() == null, "C03 queue before enqueue");
            check(phantom.enqueue(), "C03 registered enqueue succeeds");
            check(phantom.get() == null && phantom.refersTo(null), "C03 phantom cleared");
            check(queue.poll() == phantom, "C03 queue returns phantom wrapper identity");
            check(queue.poll() == null, "C03 queue drained");
            check(payload.value == 67, "C03 payload still usable");
            System.out.println("R01-C03=phantom-get-null/identity/strong-live");
        } finally {
            Reference.reachabilityFence(phantom);
            Reference.reachabilityFence(payload);
        }
    }

    public static void main(String[] args) {
        clearWeak();
        enqueueSoft();
        enqueuePhantom();
    }
}
