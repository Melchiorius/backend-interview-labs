# CON-MONITOR — synchronized и guarded wait

Теория: [мониторы](../../../knowledge/03-concurrency/monitors.md), [потоки и прерывания](../../../knowledge/03-concurrency/threads.md), [Java Memory Model](../../../knowledge/03-concurrency/java-memory-model.md), [try-with-resources и исключения при закрытии](../../../knowledge/01-java-core/resources.md). [План G1](../../../docs/plans/CON-MONITOR.md).

[MonitorProbe.java](src/MonitorProbe.java) содержит четыре сценария. Контроллер (main) запускает worker, организует переходы и проверяет результат после подтверждённого завершения. В R02/R03 контроллер и worker используют один и тот же объект m; в R02 дополнительный aux принадлежит только worker. Намеренное прерывание контроллера в отдельной регрессии происходит в тестовом потоке, не в main.

## Запуск

JDK 21, Bash, GNU coreutils (timeout), diff, grep, find; например Linux или WSL. Из корня репозитория:

~~~sh
bash examples/concurrency/monitors/verify.sh
~~~

[verify.sh](verify.sh) компилирует положительный класс с `--release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics`, требует пустые потоки диагностики, выполняет три отдельные JVM с watchdog 90 с и ещё 2 с до принудительного завершения процесса, проверяет exit и точное совпадение stdout с [expected.stdout](expected.stdout), отсутствие неожиданного stderr. Затем отдельно компилирует [PrimitiveMonitor.java](negative/PrimitiveMonitor.java): exit 1, ровно одна ошибка с ключом type.found.req и причиной int/reference, class-файл отсутствует. Временный каталог удаляется по EXIT. Ошибка, несовпадение или таймаут означают неуспех.

## Что проверить

| Сценарий | Наблюдения |
|---|---|
| R01 | Равные, но различные Key и alias; instance guard = this, inherited static = Base.class, unsynchronized override, explicit Class guard. Вычисление выражения один раз и освобождение исходного объекта при переназначении переменной; нормальный и исключительный выход, вложенное владение. NPE для null, IMSE при отсутствии владения или wrong receiver, IAE для отдельных недопустимых аргументов. В отдельном worker preinterrupt валидного wait при двух захватах: IE/clear и ownership checkpoints. Отсутствие release в preinterrupt branch следует из JLS, не только из holdsLock. |
| R02 | Worker берёт aux и дважды m, проверяет false и сигнализирует первый checkpoint. Controller ждёт вне m, захватывает m, выставляет generation=1, notifyAll без изменения ready. Worker после хотя бы одного вызова wait наблюдает false/epoch1 и сигнализирует второй checkpoint, продолжая ждать. Controller снова захватывает m, убеждается, что результат не потреблён, публикует 67/ready=true и notifyAll. После confirmed join проверяется payload. В worker после возврата wait оба монитора held, после внутреннего выхода m ещё held, после внешнего m free, aux сохраняется до своего выхода. |
| R03 | Fresh m, два захвата, predicate false. Controller получает checkpoint, захватывает m, прерывает worker и освобождает m, без notify или изменения predicate. Catch IE внутри внутреннего synchronized проверяет clear и владение m; после внутреннего выхода владение сохраняется, после внешнего — нет. Явный cancelled outcome читается после join; timeout не является отменой. |
| R04 | Condition-first: уже true даёт 67 при нулевом бюджете, без wait, с сохранённым pending flag отдельного worker; false+0 даёт empty без wait; false+1ms без publisher даёт timeout только при elapsed>=budget (elapsed записан в точке решения внутри helper). Проверки преобразования 1/999999/1000000ns независимы от scheduler. Не требуется определённое число wait calls для positive timeout. |
| N01 | synchronized с primitive int не компилируется. Исправление — reference guard (например new Object()), а не boxing ради захвата монитора. |

## Координация, ошибки и границы

Один абсолютный monotonic work deadline (5 с) и общий cleanup deadline (ещё 3 с) на Scope. Worker и gates зарегистрированы до запуска; каждый child пишет собственный failure slot, контроллер читает его после подтверждения termination. При выходе из Scope TWR открывает gates, прерывает живых workers и ограниченно ждёт их завершения. Не захватывает m для cleanup; не ждёт latch/join, удерживая нужный worker монитор. Повторный IE при cleanup не сбрасывает deadline, факт прерывания восстанавливается и сообщается как ошибка; TWR сохраняет primary и suppressed. Scope.join не выдаёт неожиданное исключение worker за business result.

В каждой JVM после R01–04 выполняются два отдельных контроля: worker бросает sentinel, controller получает ошибку с той же cause, cleanup сохраняется как suppressed и все дети завершены; намеренно прерванный тестовый контроллер получает IE, очищенный флаг соответствует пробросу IE, peer подтверждённо завершён и suppressed отсутствует. Peer в этих двух контролях при cleanup допускает прерывание и восстанавливает свой флаг; это не политика остальных сценариев. Тестовый контроллер имеет собственный Scope, main ожидает его с ограниченным outer Scope. Никаких дополнительных строк fixture: PASS runner возможен только после выполнения контролей.

В R02/R03 checkpoint сам по себе — только intent. При успешном завершении без timeout/failure захват того же m контроллером доказывает хотя бы одно actual release, не членство в wait set в конкретный момент. Spurious removal возможен; в R02 не утверждаем уникальную причину пробуждения, в R03 IE может быть из следующего preinterrupted wait после spurious return. Nested ownership выводится из двух известных lexical acquisitions, checkpoints и JLS, holdsLock не измеряет числовую глубину. Monitor unlock/lock даёт собственные HB-рёбра независимо от latch. Нет sleep-based coordination, точного времени возврата, fixed wake count, гарантии fairness. Intrinsic entry/reacquisition сами не ограничены budget; watchdog — аварийная страховка с ошибкой, не гарантия cleanup.

Локально проверено на Debian OpenJDK/javac 21.0.12.1: четыре полных вызова verify.sh (12 JVM, четыре N01), отдельно direct compile/JVM/cmp/negative и Controls harness. Две временные копии с преждевременным выходом из false-loop и игнорированием child failure при join независимо отклонены; не входят в репозиторий. Четыре строки fixture — группы наблюдений, не количество JUnit-тестов. Отдельное упражнение не создаётся. Не проверялись все расписания/JDK/OS, точное время, mixed-invalid precedence, принудительные spurious/notify-interrupt race, wrong-waiter/deadlock, boxed/interned lock, native monitor implementation, stress/benchmark, watchdog kill/cleanup exhaustion.
