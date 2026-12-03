// Theory: knowledge/03-concurrency/monitors.md
class PrimitiveMonitor {
    static void f() {
        int lock = 67;
        synchronized (lock) {}
    }
}
