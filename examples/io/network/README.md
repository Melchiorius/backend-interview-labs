# IO-NET — кадры и жизненный цикл классического TCP-сокета

Теория: [сокеты и framing](../../../knowledge/05-io/network.md), [байты и текст](../../../knowledge/05-io/bytes.md). Контракт: [план IO-NET, §5](../../../docs/plans/IO-NET.md).

Запуск из корня репозитория:

```bash
bash examples/io/network/verify.sh
```

Целевая среда: HotSpot Temurin JDK 21, Linux x86-64, Bash/GNU-утилиты dirname, readlink, uname, mktemp, mkdir, rm, timeout, wc, cat, awk, diff; разрешены собственные loopback bind/connect/accept с автоматически назначенным портом. Неподдерживаемая среда — отказ, не skip/PASS. Gradle/JUnit и внешние зависимости не нужны. Не передаются внешние адреса, имена или порты.

## R01: четыре связанные группы проверок

[SocketFrameProbe.java](src/SocketFrameProbe.java) выполняет явные проверки независимо от -ea. Единственный reader I06: первый read отдельно от exact-read цикла, signed BE int32 length0..64, проверка длины до выделения тела и чтения тела, Optional.empty только для EOF до первого байта, present byte[0] для пустого кадра. Каждый положительный bulk count уменьшает остаток; нуль и неверный count отвергаются. Строгий decoder I07 работает только с полным payload. Нет available/readAllBytes framing и повторного чтения заголовка после неизвестного частичного состояния.

| Случай | Что проверяется |
|---|---|
| C01 | Первый listener bound на выбранном loopback, фактический port0→назначенный порт, endpoint equality, два кадра до FIN (C3A9/пустой), строгие строки, client half-close и server clean EOF, IOException на write после shutdownOutput, ответ 3637, server half-close и client clean EOF. Закрытие accepted input закрывает accepted, listener/client остаются локально открытыми до своих close; после TWR все три закрыты, client isConnected=true. |
| C02 | Другой listener без клиента: фактический accept timeout и открытый listener. Затем connect/accept, peer ещё не отправлял данные/FIN, actual first-byte read timeout и открытый accepted. После исключения guard5000, отправка и восстановленное полное 3637/строка 67, оба направления открыты; продолжение в C04 на том же соединении. |
| C03 | Тот же reader на трёх конечных входах cap1/cap2/all. CappedInput записывает single/bulk, запрошенный размер и фактический count, ограничивает число вызовов длиной входа+1, проверяет суммарный count и границы 6/10/18. Точные payload, length2/0/4, строки é/пустая/😀, points1/0/1, clean EOF. Отдельный корректный кадр с C3 читается как байты, строгий decoder отвергает его по MalformedInputException. |
| C04 | Controlled clean EOF, partial header1/2/3 и body2 из declared3 — точный EOFException и фактическое потребление1/2/3/6. Заголовки -1/65/INT_MAX — конкретный InvalidLengthException с reason и length, consumed4 до независимого чтения нетронутого sentinel67. На второй реальной связи только header65: тот же reader отвергает его внутри TWR, catch снаружи проверяет length65/reason/suppressed0 и все три isClosed. |

Один поток приложения; ровно две собственные классические loopback-связи, один выбор InetAddress.getLoopbackAddress(), явный bind(port0), тот же resolved address для connect. Connect перед accept полагается на очередь слушателя целевой системы; крошечные последовательные send/flush — не гарантия произвольных объёмов. Guard connect/accept/read5000 ms, только ожидаемые accept и first-byte read timeout100 ms. Таймауты установлены до операций, нет sleep или elapsed oracle. В C02 beforeFrame означает именно порядок действий на новом соединении до первой отправки, не гарантию восстановления после частично прочитанного кадра. SO_TIMEOUT не ограничивает write. Каждая сторона и listener принадлежат отдельным TWR-областям; закрытие input в C01 проверено, повторный close в TWR допустим. Любая неожиданная ошибка (включая cleanup) приводит к FAIL с контекстом стадии. В C04 ожидается конкретное исключение, не произвольное IOException; C02 результат хранится до выхода из TWR после C04. Все четыре строки печатаются только после успешных проверок/закрытия, литералы в маркерах защищены соответствующими проверками.

[Fixture](expected.stdout) — ровно четыре строки ASCII LF (722 байта), включая последний LF. Поля caps, lengths, points и ошибки C03 подтверждены во всех трёх прогонах, не являются наблюдаемыми TCP-сегментами. Порядок тройки closed/open — listener,client,accepted. Число сетевых read, IP/порт, имена хостов, время и текст платформенного исключения в fixture не входят.

## Среда, выполнение и ограничения

[verify.sh](verify.sh) разрешает java/javac из одной установки, очищает JAVA_TOOL_OPTIONS, JDK_JAVA_OPTIONS, _JAVA_OPTIONS, CLASSPATH, JDK_JAVAC_OPTIONS, устанавливает LC_ALL=C, umask077, private mktemp workspace и trap. Отдельные javac -version и java -XshowSettings:properties -version проверяют фактический runtime build/vendor/VM/OS/arch/home. Одна строгая компиляция --release 21 -encoding UTF-8 -Xlint:all -Werror с пустыми classpath/sourcepath, один foreground JVM java -cp classes SocketFrameProbe. Timeout 60s/kill-after2s — только аварийный предел, не время кадра и не доказательство Java cleanup при kill. Реальные команды/exit/stdout/stderr фиксируются в stderr runner, компилятор stdout/stderr и probe stderr пустые, полное сравнение stdout с fixture, явное удаление workspace до PASS. Реальная loopback capability подтверждается обоими соединениями и проверками в probe, не названием ОС.

Локально: Linux x86_64, Bash 5.2.37, Debian OpenJDK 21.0.12.1+1-1-deb13u1-Debian, javac21.0.12.1. bash -n exit0; полный runner отклонил java.vendor Debian после диагностики версии, exit1, stdout0, workspace удалён (проверено по фактическому user.dir). Дополнительный локальный прогон того же Java-файла в приватном temp с чистыми launcher options/LC_ALL=C: строгая компиляция exit0, stdout/stderr0; один probe exit0, stdout722 bytes точно совпал с fixture, stderr0, temp удалён. Реально прошли обе loopback-связи, оба ожидаемых timeout, controlled cases и cleanup на данной Debian сборке. Это дополнительное свидетельство, не полный целевой Temurin PASS. Целевая проверка CI требуется отдельно.

Нет внешнего DNS/connect/refusal, forced reset/port rebind/TIME_WAIT, packet capture, real TCP segmentation, timed write, elapsed measurement, selector/nonblocking/async/race/benchmark. Локальный isClosed/isConnected не свидетельствует о состоянии peer или ОС. Controlled input подтверждает поведение парсера, не границы TCP-пакетов. Не доказываются универсальная доступность loopback, надёжность сети или производительность. I12/R1/N0/H0/newExercise0; контроль протокольной ошибки внутри R01, не отдельный failure JVM.
