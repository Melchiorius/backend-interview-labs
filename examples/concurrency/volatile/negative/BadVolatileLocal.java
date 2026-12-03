// Theory: knowledge/03-concurrency/volatile.md
class BadVolatileLocal {
    void f() {
        volatile int n = 67;
    }
}
