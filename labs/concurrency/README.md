# Concurrency Lab

Лаборатория по многопоточности и конкурентному программированию на Java.

## Первые практические задачи

### 1. Потокобезопасный счётчик

Реализация: `SynchronizedCounter`.

T01 передаёт восемь задач Callable в принадлежащий стенду пул. Каждая выполняет 10 000 инкрементов, проверяя признак отмены, статус прерывания и остаток бюджета. После получения восьми нормальных результатов через get с ограниченным ожиданием и подтверждения завершения всех рабочих потоков проверяется итог 80 000. Частичный счёт не считается успехом. Класс не изменён.

Отдельные шесть H01–06 тестируют частный harness: pending checkpoint/get, completed pool/worker, live task interrupted cleanup, late flag, независимая ошибка тела даже при cancelled handle, аварийная очистка H06: A получает реальный InterruptedException из ограниченного ожидания на отдельной неоткрываемой защёлке, B возвращается из shutdownNow и явно отменяется без входа в тело. Сам abort не освобождает A до shutdownNow; повторный interrupt может снова установить флаг после исключения. Shared elapsed work8s/cleanup3s на fixture; регистрируются фабричные Thread до возврата, NEW не считается terminated; bounded shutdownNow/settlement/awaitTermination/join, abort до permission release, independent failure suppression и восстановление флага. Daemon только containment, незавершение — FAIL. Нет untimed invokeAll/get или ExecutorService.close, не доказываем все расписания.

Из корня, только эти тесты (JDK21):

```bash
./gradlew :labs:concurrency:test --tests 'labs.concurrency.SynchronizedCounterTest' --rerun-tasks --no-daemon
```

Windows: gradlew.bat с теми же аргументами. Семь объявлений @Test не заменяют фактический результат JUnit и XML-отчёт. [Теория CON-EXEC](../../knowledge/03-concurrency/executors.md), [отдельный runner](../../examples/concurrency/executors/README.md).

Вопросы для разбора:
- почему `value++` не атомарен;
- какую роль играет один и тот же монитор в `increment()` и `get()`;
- чем `synchronized` отличается от `volatile` и `AtomicLong`.

### 2. Ограниченная блокирующая очередь

Реализация: `BoundedBlockingQueue`.

Очередь построена на `ArrayDeque` и встроенном мониторе объекта. Производитель ждёт при заполненной очереди, потребитель — при пустой.

Тесты T01–04 проверяют FIFO и вместимость в отдельном потоке, публикацию обычного поля через монитор, намерение производителя вставить элемент в полную очередь с последующим извлечением 7 и 67, а также заранее установленный флаг прерывания при недоступных и доступных операциях. В первом случае ожидаются IE, очищенный флаг и отсутствие изменения очереди; во втором — успех и сохранённый флаг. Сигнал о намерении вызвать операцию не доказывает вход в wait; таймаут Future.get не используется как такое доказательство. Все потенциально блокирующие методы учебной очереди, включая size, выполняются зарегистрированными потоками. Управляющий поток только координирует их и подтверждает завершение. Класс не изменён.

Отдельные шесть именованных H01–06 проверяют именно private legacy harness: pending checkpoint/completed join, interrupted cleanup live participant, late interrupt, independent primary/secondary, abort before permission и false-guard IE без enabling actor. Shared elapsed work8s/отдельный shared cleanup3s на fixture; abort до release/interrupt, bounded joins, no synthetic queue data. Daemon только containment при дефектной nontermination: отсутствие termination означает FAIL, не успешную очистку; intrinsic monitor acquisition не interruptible, внешний CI watchdog 15min. Не гарантируется actual blocking или все расписания.

Из корня, только эти тесты (JDK21):

```bash
./gradlew :labs:concurrency:test --tests 'labs.concurrency.BoundedBlockingQueueTest' --rerun-tasks --no-daemon
```

Windows: `.\\gradlew.bat :labs:concurrency:test --tests 'labs.concurrency.BoundedBlockingQueueTest' --rerun-tasks --no-daemon`. Десять объявлений @Test не заменяют фактический результат JUnit и XML-отчёт. [Теория CON-QUEUE](../../knowledge/03-concurrency/blocking-queues.md), [отдельный runner](../../examples/concurrency/blocking-queues/README.md).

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
