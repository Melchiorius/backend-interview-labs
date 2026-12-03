# CON-THREAD — жизненный цикл потока и кооперативная отмена

Теория: [потоки, жизненный цикл и отмена](../../../knowledge/03-concurrency/threads.md), [управление ресурсами и try-with-resources](../../../knowledge/01-java-core/resources.md). [План G1, TH-01–38 и R01–08/N01](../../../docs/plans/CON-THREAD.md).

[ThreadLifecycleProbe.java](src/ThreadLifecycleProbe.java) — один исполняемый пример, разбитый на восемь независимых сценариев. Сначала прочитайте соответствующий метод, предскажите результат и объясните его, затем запустите проверку. Контроллер — поток main; он запускает worker, ждёт его завершения и проверяет результат. Печать только из контроллера, после завершения проверок и cleanup каждого сценария.

## Запуск

Нужны JDK 21, Bash и GNU coreutils (включая timeout), diff, find; например Linux или WSL. Из корня репозитория:

~~~sh
bash examples/concurrency/thread-lifecycle/verify.sh
~~~

[verify.sh](verify.sh) компилирует положительный класс отдельно с `--release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics`, требует пустые потоки диагностики, запускает три отдельные JVM с внешним watchdog (90 с + 2 с до принудительного завершения процесса), сравнивает stdout с [expected.stdout](expected.stdout) побайтово через diff, требует пустой stderr. Затем отдельно компилирует [BadRunnableInterrupt.java](negative/BadRunnableInterrupt.java), требует exit 1, ожидаемый диагностический ключ с InterruptedException и отсутствие class-файла. Временный каталог удаляется по EXIT. Ошибка компиляции, нарушение инварианта, таймаут, незавершившийся worker, unexpected child failure или расхождение вывода делают проверку неуспешной.

## Что наблюдать

| Сценарий | Участники и проверяемый результат |
|---|---|
| R01 | Один Runnable, direct run в caller, затем start в worker. Data.input/output/executor — обычные поля; сброс перед start, чтение результата только после подтверждённого join. NEW до старта и после run, TERMINATED после join, повторный start → IllegalThreadStateException (ISE); отдельный platform builder. Имена не заменяют сравнение ссылок. |
| R02 | Target сообщает ready и ждёт release. Пока защёлка закрыта, join(Duration.ZERO) и положительный timed join возвращают false, старый void join(1) возвращается при живой цели. После release — подтверждённое завершение. Старые join-перегрузки у NEW не ждут; Duration для NEW → ISE, недопустимые аргументы → IllegalArgumentException (IAE). |
| R03 | Target удерживается gate, отдельный joiner сообщает intent и получает interrupt. InterruptedException (IE) и очищенный флаг относятся к joiner, target остаётся жив. Дополнительно preinterrupt join с живой целью. |
| R04 | Живой worker проверяет флаг дважды без очистки, затем static interrupted дважды с очисткой. Preinterrupt sleep и await дают IE/clear; на границе выбран restore. Отдельно controller interrupt живому worker; static read относится к caller. |
| R05 | Controller владеет monitor; worker сообщает intent до входа. Защищённое тело не выполняется, пока monitor занят; после освобождения worker входит и видит флаг. Preinterrupt sleep внутри synchronized: catch видит владение monitor и очищенный флаг. |
| R06 | Permit из Semaphore(1) приобретается перед TWR; каждая законченная CPU-порция суммирует 1..67. Normal: 3 порции; CPU-cancel: 1; wait-cancel: 3; preinterrupt acquisition: 0. Cleanup один раз после приобретения, иначе 0; итоговый permit=1 и сумма=2278×число порций. Failure в теле и cleanup сохраняет тот же primary и suppressed. Отдельные контролируемые проверки cleanup при прерывании контроллера и неожиданной ошибке child. |
| R07 | Worker бросает конкретный unchecked exception; собственный handler сохраняет его и ссылку на исполняющий поток. Join подтверждает завершение, не успех задачи; controller проверяет outcome. |
| R08 | Daemon установлен до start, наследуется при создании child в daemon creator. Живой creator удерживается gate; попытка изменить daemon → ISE. Child и creator оба завершены перед выходом. |
| N01 | Checked InterruptedException в lambda Runnable запрещён даже при throws у main. Отрицательный файл не является входом положительной компиляции. |

## Координация и ограничения

Scope хранит started threads и release/ready gates, абсолютный deadline работы 5 с, общий deadline cleanup ещё через 3 с от него. Все обычные await/join ограничены оставшимся бюджетом; старый join без таймаута вызывается только у заведомо NEW thread (не ожидает). При исключении TWR вызывает close: открывает gates, прерывает оставшихся живых, проверяет их завершение с одним общим deadline, не удерживает monitor при join. Если ожидание в cleanup прерывается, бюджет не сбрасывается, факт прерывания сохраняется и флаг восстанавливается. Ошибка cleanup становится suppressed при уже летящем primary. Первую неожиданную ошибку child сохраняет handler; controller проверяет её после join и при cleanup. R07 использует отдельный handler с ожидаемой ошибкой. Исключения контроллера не заменяются молчаливым успехом.

Intent не доказывает конкретное состояние BLOCKED/WAITING, interrupt может прийти до начала ожидания. Короткий join(1) в R02 — целевой таймаут, а не измерение длительности. Sleep(67) проверяет preinterrupt, не координирует запуск. Ограниченный цикл checkpoint с onSpinWait только сохраняет флаг во время handshake, не предлагается как обычный способ ожидания или гарантия scheduler progress. R01 не публикует Data через latch/volatile/println; в остальных сценариях защёлки сами имеют HB-эффекты. Три повтора не доказывают все расписания или свойства JMM. Не проверяются fairness, точное время реакции, реальное I/O, все состояния/OS/JDK, виртуальные потоки (минимальный inline-пример в статье), shutdown JVM, legacy stop/suspend/resume, deadlock или бесконечные faulty loops. Cleanup не обещан при аварийном завершении JVM.

Локально проверено на Debian OpenJDK/javac 21.0.12.1: строгая компиляция, четыре полных вызова verify.sh (по три JVM с точным stdout, stderr пуст), четыре изолированные N01 компиляции с ожидаемой причиной. Восемь строк fixture — подписанные группы наблюдений, не количество JUnit-тестов. Отдельное упражнение не создаётся.
