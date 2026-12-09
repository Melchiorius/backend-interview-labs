# IO-ASYNC — готовность, completion и владение каналами

Теория: [асинхронный I/O и selector](../../../knowledge/05-io/async.md), [TCP и framing](../../../knowledge/05-io/network.md). Контракт: [план IO-ASYNC, §5](../../../docs/plans/IO-ASYNC.md).

Запуск из корня репозитория:

```bash
bash examples/io/async/verify.sh
```

Целевая среда: HotSpot Temurin JDK 21, Linux x86-64, java.base only, Bash/GNU-утилиты dirname, readlink, uname, mktemp, mkdir, rm, timeout, wc, cat, awk, diff; разрешены собственные loopback bind/connect и автоматически назначаемые порты. Неподдерживаемая среда или capability — явный отказ, не skip/PASS. Gradle/JUnit, новые модули и зависимости не нужны.

## R01: четыре связанные группы проверок

[AsyncIoProbe.java](src/AsyncIoProbe.java) выполняет явные проверки независимо от -ea. Однажды выбранный resolved loopback, два listener с port0, actual endpoints; два обмена, не три. Оба передают 434445, принимают 4647, actual totals 3/3 и 2/2, проверяют оба EOF. Входные capacity 4/3 дают место для обнаружения лишнего байта. Проверяются actual counts, limit/position delta, zero/EOF unchanged; EOF не заменяет проверку точной длины и байтов. shutdownOutput после фактического drain.

| Случай | Что проверяется |
|---|---|
| C01 | Реальные blocking/invalid register exceptions и отсутствие испорченной регистрации, valid OP_ACCEPT, re-register с другим attachment даёт тот же key, accept null до connect. Immediate/pending connect, finishConnect только по текущей readiness; accepted изначально blocking, затем nonblocking. Main owner удаляет selected key iterator.remove до dispatch, проверяет valid, ready/current interest и identity/state; каждый state имеет максимум один watched bit. Zero возвращает в selection. OP_ACCEPT снимается после одного accept; OP_WRITE только при remaining, снимается на drain; OP_READ снимается на EOF. Все три ключа valid interest0 и каналы открыты в конце. |
| C02 | keys().remove(existing valid key) фактически UOE и key сохранён. cancel сразу invalid при открытом канале, selectNow подтверждает deregistration (keys/selected/keyFor/!isRegistered), новый key interest0 с другим attachment. Закрытие selector инвалидирует три живых key и снимает регистрации, но каналы остаются открыты; затем explicit close всех трёх и actual flags. |
| C03 | Одна собственная fixed-thread-pool async group (2), thread factory сохраняет actual thread identity до запуска. Pending Future accept до connect и реальный AcceptPendingException; первоначальный accept успешен. Pending Future read до bytes/FIN и реальный ReadPendingException на отдельном buffer; первый read завершается успешно. Future writes/read, drain/EOF, buffer ownership до completion. Client response читается через actual CompletionHandler с fresh private CF, immutable observation, distinct attachment, group-thread identity для каждого success incl EOF, минимум один positive callback. Нет доступа handler к буферу после публикации. |
| C04 | Закрыты peers, новый callback accept ещё outstanding, listener.close, actual failed AsynchronousCloseException с attachment/group thread. Неожиданный accepted channel закрывается, FAIL. Все три канала закрыты. Orderly shutdown и bounded await группы, actual isShutdown/isTerminated, actual ShutdownChannelGroupException на open(group) после termination. |

[Fixture](expected.stdout) — четыре ASCII LF записи (836 байт), включая последний LF. Поля исключений строятся из actual типов, true защищены явными проверками, включая не вынесенные отдельным полем условия. Не фиксируем exact select counts, ready masks, число/разбиение передач, branch connect, thread count/name, IP/port или elapsed. C02/C04 продолжают области владения C01/C03. 

## Бюджеты и владение

Каждая рабочая фаза — 8s с monotonic elapsed subtraction, positive remaining перед итерациями/ожиданиями и после результата, перед успехом. Select ceil-ms >0; Future/CF get positive remaining nanos. Не более 1024 selection iterations и 1024 I/O attempts/initiations на фазу, включая zero/EOF и отдельно проверенные pending controls. Nonempty async zero-progress — FAIL, не бесконечный resubmit. Main не трогает буфер/alias до completion. Callback публикует actual result или failure cause, проверяет identity/thread; собственные ошибки сохраняются в bridge и first-failure holder, проверяемом после termination. Синхронный initiation failure передаётся owner. Completion не означает, что handler уже вышел из стека.

Все acquired channels учитываются немедленно; неизвестные accepted channels на failure охватывает group.shutdownNow. Selector не владеет каналами, закрываются отдельно; partial acquisition и независимые cleanup attempts сохраняют primary/suppressed, interrupt status восстанавливается. Отдельный cleanup budget8s; ordinary shutdown и await ≤4s, при отсутствии подтверждения termination — FAIL и shutdownNow/await с remaining; failure path immediate shutdownNow/await. Group владеет pool, отдельный pool shutdown не вызывается. Если creation failed без handle, фиксируются созданные factory threads, termination unconfirmed. Cleanup close/shutdownNow сами могут ждать; outer watchdog не доказательство hard deadline или finally при kill. Вывод fixture только после всех проверок/cleanup. Принудительные cleanup branches, interrupt и partial construction отдельно не провоцируются.

[verify.sh](verify.sh) разрешает java/javac из одной установки, очищает JAVA_TOOL_OPTIONS, JDK_JAVA_OPTIONS, _JAVA_OPTIONS, CLASSPATH, JDK_JAVAC_OPTIONS, устанавливает LC_ALL=C, umask077, private mktemp workspace/trap. Отдельные javac -version и java -XshowSettings:properties -version проверяют actual runtime build/vendor/VM/OS/arch/home. Одна строгая компиляция --release 21 -encoding UTF-8 -Xlint:all -Werror с пустыми classpath/sourcepath, один foreground JVM java -cp classes AsyncIoProbe. Timeout 60s/kill-after2s только failure-only containment. Реальные команды/exit/stdout/stderr фиксируются в stderr runner, compile stdout/stderr и probe stderr пусты, exact diff fixture, explicit workspace removal до PASS. Реальная capability проверяется выполнением обоих обменов, не названием ОС или предыдущими I/O runners.

Локально: Linux x86_64, Bash 5.2.37, Debian OpenJDK 21.0.12.1+1-1-deb13u1-Debian, javac21.0.12.1. Дополнительный локальный прогон того же финального Java-файла в private temp с чистыми launcher options/LC_ALL=C: строгая компиляция exit0, stdout/stderr0; один probe exit0, stdout836 bytes точно совпал с fixture, stderr0, temp удалён и отсутствие проверено. C01–04, реальные readiness/completion exchanges, actual exceptions и termination прошли на данной Debian сборке. Это дополнительное свидетельство, не полный целевой Temurin PASS. Целевая проверка CI требуется отдельно.

Нет внешнего DNS/network, фиксированных портов, actual Future.cancel, operation timeout, interrupt/wakeup race, async file/VT/HTTP эксперимента, latency/load/benchmark или утверждений о конкретной реализации ОС. Не доказывается универсальная доступность capability или все аварийные cleanup paths. I12/R1/N0/H0/newExercise0.
