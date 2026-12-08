# Concurrency — оглавление и рекомендуемый порядок чтения

Полный маршрут по 19 статьям о многопоточности и Java Memory Model (Java 21): от жизненного цикла потоков и общей памяти до управления задачами, виртуальных потоков и диагностики нарушений прогресса.

Порядок рекомендательный, а не обязательный. Читайте по номерам или открывайте нужную тему напрямую. Для атомарных операций, блокировок и очередей полезно при необходимости вернуться к [конкурентным коллекциям](../02-collections/concurrent.md), а для Fork/Join — к [итераторам](../02-collections/iteration.md) и [расширенным темам Stream API](../01-java-core/stream-advanced.md). Короткие примеры, доступная практика и упражнение по Semaphore находятся по ссылкам в статьях. Общие рекомендации — в [методике самостоятельного чтения](../../docs/STUDY_METHOD.md).

## Потоки и общая память

1. [Потоки: запуск, ожидание завершения и кооперативная отмена](threads.md)
2. [Гонки данных и логические гонки](race-conditions.md)
3. [Java Memory Model и happens-before](java-memory-model.md)
4. [synchronized, мониторы и ожидание условия](monitors.md)
5. [volatile: видимость, порядок и границы атомарности](volatile.md)

## Блокировки и атомарные операции

6. [Lock, ReentrantLock и Condition](locks.md)
7. [Атомарные классы, CAS, ABA и агрегация](atomics.md)
8. [ReadWriteLock, ReentrantReadWriteLock и StampedLock](read-write-locks.md)

## Координация и очереди

9. [Semaphore: ограничение конкурентного доступа к ресурсу](semaphore.md)
10. [CountDownLatch и одноразовая координация](countdown-latch.md)
11. [CyclicBarrier, Phaser и циклическая координация](barriers.md)
12. [LockSupport, park/unpark и семантика permit](lock-support.md)
13. [BlockingQueue, ограниченный буфер и producer–consumer](blocking-queues.md)

LockSupport — низкоуровневый механизм; связи с очередями и Future можно разобрать при повторном чтении.

## Исполнение задач и результаты

14. [ExecutorService и ThreadPoolExecutor](executors.md)
15. [Future и CompletableFuture](futures.md)
16. [ForkJoinPool, work stealing и parallel streams](fork-join.md)

## Контекст, виртуальные потоки и нарушения прогресса

17. [ThreadLocal: контекст потока, очистка и удержание памяти](thread-local.md)
18. [Виртуальные потоки и статус structured concurrency в Java 21](virtual-threads.md)
19. [Deadlock, starvation, livelock, lock convoy и диагностика](failures.md)

## Куда дальше

Для повторения можно вернуться к [оглавлению Collections](../02-collections/README.md). Следующий раздел — JVM Internals & Performance; наличие готовых материалов сверяйте по [каталогу тем](../../docs/CURRICULUM.md) и [реестру покрытия](../../docs/COVERAGE.md). Общие маршруты чтения — в [ROADMAP](../../docs/ROADMAP.md).
