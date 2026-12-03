// Theory: knowledge/03-concurrency/threads.md
class BadRunnableInterrupt {
    public static void main(String[] args) throws InterruptedException {
        Runnable bad = () -> Thread.sleep(67);
    }
}
