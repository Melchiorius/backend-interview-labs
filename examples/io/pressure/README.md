# IO-PRESSURE — ограниченное владение и фактический demand

Теория: [буферизация, backpressure и лимиты](../../../knowledge/05-io/pressure.md), [готовность и завершение I/O](../../../knowledge/05-io/async.md). Контракт: [план IO-PRESSURE, §5](../../../docs/plans/IO-PRESSURE.md).

Запуск из корня репозитория:

```bash
bash examples/io/pressure/verify.sh
```

Целевая среда: Temurin JDK 21 HotSpot, Linux x86-64, только java.base, Bash/GNU-утилиты dirname, readlink, uname, mktemp, mkdir, rm, timeout, wc, cat, awk, diff. Неподдерживаемая среда — диагностический отказ, не skip/PASS. Внешних зависимостей, сети, Gradle/JUnit для этого примера нет.

## R01: четыре связанные группы проверок

[PressureProbe.java](src/PressureProbe.java) выполняет явные проверки независимо от -ea. C01 полностью последовательный; C02–04 используют один собственный ThreadPoolExecutor(1,1) с ArrayBlockingQueue(16), AbortPolicy и recording ThreadFactory. Малый конечный эксперимент не определяет универсальную конфигурацию executor.

| Случай | Что проверяется |
|---|---|
| C01 | Реальная ArrayBlockingQueue(2), Semaphore(5), logical weights. Actual tryAcquire перед offer; C дважды отвергнут по весу, включая обработку A после poll. E получает permit (free0), offer false, rollback возвращает вес1. X6 отвергнут до reserve. Identity ownership и actual permits/queue/active/invariant на всех устойчивых границах. Семь попыток reserve, пять acquisitions/queue attempts/releases; reserved/released8 incl rollback1, обработка A,B,D,C, B throws concrete checked ProcessingException с id B/suppressed0 после освобождения, A/D/C results20/10/10. Финал permits5/empty, только действительно приобретённые reservations освобождаются при ошибке. Не фактическое выделение памяти по весу. |
| C02 | Actual effective capacity4..8, getExecutor()==owned. onSubscribe, три успешных offer до demand; request1, подтверждённый первый 67, request2, exact [67,68,69], authorized3, normal terminal1/error0/drops0, close и actual IllegalStateException на post-close offer70. Финальные списки сохраняются после завершения executor. |
| C03 | Fresh publisher effective k∈[2,8], fast request(k+1), slow no demand. Causal actual fast receipt каждого i до следующего offer. Last offer return -1 и ровно одна actual drop record с identity slow и item k+1, fast exact k+1 values; только затем slow request(k) и exact первые k. Оба normal terminal, без ошибок. k и raw lag не являются oracle. |
| C04 | Два fresh publisher: actual request(0) вызывает onError(IllegalArgumentException), не synchronous throw; exceptional close с уникальным IllegalStateException, actual onError cause identity и getClosedException identity. No items/no onComplete в обоих. Четыре publisher закрыты, пять subscriber snapshots повторно сверены после termination, три normal/two error, exact drops, no unexpected errors. Actual isShutdown/isTerminated, bounded joins, минимум один started worker, все recorded started threads terminated. |

[Fixture](expected.stdout) — четыре ASCII LF записи (612 байт), включая последний LF. Числа и типы исключений берутся из actual records; нормализованные boolean fields защищены явными проверками, в том числе не вынесенными отдельно. Не фиксируются lag, k, timing, имена/число threads.

## Бюджеты, сериализация и владение

Каждая рабочая фаза — 8s с monotonic elapsed subtraction, positive remaining перед операциями/ожиданиями и после наблюдения. Main owner один сериализует вызовы request/cancel через методы Recorder; state lock приватный для observation context и используется для всех subscriber ledger/drop/failure записей. Credit и request history авторизуются непосредственно перед реальным request, lock отпущен до вызова. Нулевой request не увеличивает credit. Callback проверяет one onSubscribe, отсутствие сигналов после terminal, actual delivered <= authorized в момент записи, max16 items и max16 drop records/publisher, публикует immutable snapshots через monitor; wait использует positive remaining nanos, callback не ждёт main или другого callback. Это не TCK и не доказательство отсутствия сигнала в authorization-to-call window. Независимый failure holder и notifyAll для callback/drop/worker/task errors, constructor onNext handler, uncaught handler, afterExecute проверяет Throwable или только already-completed Future; не заявляется общий способ обнаружения всех скрытых ошибок arbitrary task.

В failure path прекратить публикацию, независимо попытаться closeExceptionally(primary) всех acquired publishers и cancel известных active subscriptions через main owner, затем shutdownNow/await/join из отдельного cleanup8s budget. Не ожидать terminal после cancel. В ordinary path close всех четырёх, shutdown, await не более 4s и bounded join с remaining, после termination повторить ledger и drop проверки. Failed orderly termination остаётся FAIL даже если fallback помог. Primary/suppressed и обработанное interruption сохраняются; возвращённые shutdownNow tasks — диагностика, не successful processing. Вывод fixture только после всех проверок. Ветви forced cleanup/interruption/partial acquisition отдельно не индуцировались. Некоторые API и cleanup могут сами ждать, outer watchdog — failure-only containment, не hard deadline и не доказательство finally при kill.

[verify.sh](verify.sh) разрешает java/javac из одной установки; очищает JAVA_TOOL_OPTIONS, JDK_JAVA_OPTIONS, _JAVA_OPTIONS, CLASSPATH, JDK_JAVAC_OPTIONS, устанавливает LC_ALL=C, umask077, private mktemp workspace/trap. Раздельные javac -version и java -XshowSettings:properties -version проверяют actual build/vendor/VM/OS/arch/home. Одна strict compile --release 21 -encoding UTF-8 -Xlint:all -Werror с isolated empty classpath/sourcepath, один foreground java -cp classes PressureProbe. Timeout 60s/kill-after2s для каждого процесса только failure-only. Реальные commands/exits/stdout/stderr, empty compile stdout/stderr и probe stderr, exact fixture diff, workspace removal before PASS.

## Фактические результаты и пределы

Локально: Linux x86_64, GNU Bash5.2.37, Debian OpenJDK21.0.12.1+1-1-deb13u1-Debian, javac21.0.12.1. bash -n exit0; полный runner фактически отклонил java.vendor Debian с exit1 после version diagnostics (оба exit0), stdout0 bytes, failure workspace удалён (по actual user.dir). Дополнительный локальный прогон того же финального Java-файла в private temp с чистыми launcher options/LC_ALL=C: строгая компиляция exit0 с пустыми stdout/stderr, один probe exit0, stdout612 bytes точно совпал с fixture, stderr0, temp удалён и отсутствие проверено. C01–04 и подтверждение завершения executor/worker прошли на данной Debian сборке. Это дополнительное свидетельство, не полный целевой Temurin PASS. Целевая установка в локальной среде отсутствует; попытка получить её через api.adoptium.net не прошла DNS. Целевой прогон и focused workflow invocation ещё не выполнены; порядок их выполнения требует решения 00, поскольку handoff предписывает сначала целевое runnable evidence.

Нет blocked submit/timed offer/cancel race, TCP/VT/HTTP repeated run, network/load, forced OOM или benchmark. Не измеряем latency или память. Не доказывается универсальная доступность capability, все расписания или все аварийные cleanup paths. I11/R1/N0/H0/newExercise0.
