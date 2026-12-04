# Concurrency Lab

Лаборатория по многопоточности и конкурентному программированию на Java.

## Первые практические задачи

### 1. Потокобезопасный счётчик

Реализация: `SynchronizedCounter`.

Тест запускает несколько задач в пуле потоков; каждая выполняет 10 000 инкрементов. Проверяется, что все изменения сохранены.

Вопросы для разбора:
- почему `value++` не атомарен;
- какую роль играет один и тот же монитор в `increment()` и `get()`;
- чем `synchronized` отличается от `volatile` и `AtomicLong`.

### 2. Ограниченная блокирующая очередь

Реализация: `BoundedBlockingQueue`.

Очередь построена на `ArrayDeque` и intrinsic monitor. Производитель ждёт при заполненной очереди, потребитель — при пустой.

Тесты T01–04 проверяют FIFO/capacity в worker, передачу ordinary payload через монитор, full producer intent с последующими take7/take67, preinterrupt на false guards (IE/clear/no mutation) и доступных fast paths (success/preserved). Intent перед операцией не доказывает вход в wait; Future.get timeout не используется как такое доказательство. Все potentially blocking custom queue calls, включая size, выполняются зарегистрированными workers; controller только координирует и подтверждает actual termination. Класс не изменён.

Отдельные шесть именованных H01–06 проверяют именно private legacy harness: pending checkpoint/completed join, interrupted cleanup live participant, late interrupt, independent primary/secondary, abort before permission и false-guard IE без enabling actor. Shared elapsed work8s/отдельный shared cleanup3s на fixture; abort до release/interrupt, bounded joins, no synthetic queue data. Daemon только containment при дефектной nontermination: отсутствие termination означает FAIL, не успешную очистку; intrinsic monitor acquisition не interruptible, внешний CI watchdog 15min. Не гарантируется actual blocking или все расписания.

Из корня, только эти тесты (JDK21):

```bash
./gradlew :labs:concurrency:test --tests 'labs.concurrency.BoundedBlockingQueueTest' --rerun-tasks --no-daemon
```

Windows: `.\\gradlew.bat :labs:concurrency:test --tests 'labs.concurrency.BoundedBlockingQueueTest' --rerun-tasks --no-daemon`. Десять @Test declarations не заменяют фактический JUnit result/XML. [Теория CON-QUEUE](../../knowledge/03-concurrency/blocking-queues.md), [отдельный runner](../../examples/concurrency/blocking-queues/README.md).

Вопросы для разбора:
- почему условия ожидания проверяются в `while`, а не в `if`;
- почему производители и потребители используют `notifyAll()` на одном мониторе;
- почему `wait()` освобождает монитор, а `sleep()` — нет;
- почему FIFO элементов не означает fairness ожидающих потоков;
- как распространяется `InterruptedException`.

## Запуск тестов

Из корня репозитория:

```powershell
.\gradlew.bat :labs:concurrency:test
```

## Следующие темы

1. Thread, Runnable и жизненный цикл потока.
2. Race condition и data race.
3. Java Memory Model: visibility, ordering и happens-before.
4. synchronized, monitor и reentrancy.
5. volatile и его границы.
6. Lock, ReentrantLock и Condition.
7. Atomic classes, CAS и ABA.
8. Deadlock, livelock и starvation.
9. ExecutorService, ThreadPoolExecutor и rejection policies.
10. ConcurrentHashMap и конкурентные операции.
11. Interrupt, cancellation и graceful shutdown.

## Требования к экспериментам

Многопоточный тест не должен полагаться на случайный удачный порядок выполнения. Для каждого эксперимента описывать:
- какие потоки участвуют;
- какие данные разделяются;
- какие действия конфликтуют;
- какие исходы допустимы;
- какое свойство проверяется;
- почему тест действительно проверяет это свойство.

Для тестирования concurrency использовать подходящие синхронизаторы и инструменты. Не считать один успешный прогон доказательством отсутствия гонки.
