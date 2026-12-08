# IO-FILES — файлы, каналы и ByteBuffer

Теория: [файлы и каналы](../../../knowledge/05-io/files.md), [байты и текст](../../../knowledge/05-io/bytes.md). Контракт: [план IO-FILES, §5](../../../docs/plans/IO-FILES.md).

Запуск из корня репозитория:

```bash
bash examples/io/files/verify.sh
```

Целевая среда: HotSpot Temurin JDK 21, Linux x86-64, default file provider со схемой file и обычные регулярные файлы в приватном /tmp. Bash, GNU/Linux утилиты dirname, readlink, uname, mktemp, mkdir, rm, timeout, wc, cat, awk, diff, find. Неподдерживаемая среда приводит к явному отказу, а не к пропуску проверки или PASS. Gradle/JUnit и внешние зависимости не нужны. Не передавайте произвольные пользовательские пути напрямую Java-программе: скрипт проверки сам создаёт пустые рабочие каталоги и передаёт их абсолютные пути.

## R01: шесть связанных случаев

[FileBufferProbe.java](src/FileBufferProbe.java) выполняет явные проверки независимо от -ea. Используются собственные короткие массивы, известные файлы и ограниченные операции.

| Случай | Что проверяется |
|---|---|
| C01 | CREATE_NEW и повторный отказ по IOException с неизменными байтами; normalize/relativize, реальная идентичность, атрибуты, отсортированный список в TWR, copy/move/delete. |
| C02 | UTF8 writeString, append, truncate, default readString (включая é), точные массивы и размеры, IOException на отдельном неполном C3. |
| C03 | Шесть состояний position/limit, сохранённый диапазон compact, mark/reset и инвалидирование mark, clear/rewind без обнуления, абсолютный доступ и реальные overflow/underflow/index errors. |
| C04 | wrap/slice и arrayOffset, alias, независимые позиции, read-only sharing и отказ записи, hasArray=false, big/little endian, три новых ByteBuffer view с BIG_ENDIAN и typed view с захваченным LITTLE_ENDIAN. |
| C05 | Реальный FileChannel: суммарные write/read, оба курсора, размер, точные данные, EOF с доступной областью, позиционный patch/read без сдвига общего курсора, seek/truncate, closed channel. Число и размер отдельных реальных чтений и записей не заданы заранее. |
| C06 | Алгоритм I10 с тем же управлением бюджетом, clear/flip/drain, добавлены явные проверки счётчиков/позиций и лимиты итераций. Буфер ёмкостью 3 принадлежит вызывающей стороне, бюджет maxBytes=8, не более 2 байтов на чтение и 1 на запись; при нулевом write проверяется отказ с сохранением ещё не переданных байтов 4344 и состояния position/limit=0/2. Обе пары каналов остаются открытыми внутри области владельца и закрываются TWR. |

C05 и C06 используют конечные бюджеты, до 32 read и 32 write в циклах; отдельные проверки EOF и позиционного доступа C05 также конечны; нулевой прогресс — отказ только в этих ограниченных сценариях. Для C01/C02 проверяется IOException без требования необязательного подтипа; остальные обозначенные ошибки проверяются по точному классу. Все поля выводятся из наблюдаемых значений или только после явных проверок соответствующих предикатов. [Эталон stdout](expected.stdout) — шесть строк ASCII, разделённых LF, включая завершающий LF.

## Владение и проверка отказа

Скрипт создаёт приватную рабочую область через mktemp с umask077, отдельные пустые каталоги normal и failure, классы и журналы. Java проверяет абсолютный путь, default file provider и пустоту каталога. Внутри программа создаёт собственный дочерний каталог, не удаляет предоставленный корень, закрывает открытые ресурсы через TWR и удаляет только известные имена в обратном порядке, затем собственный дочерний каталог. Ошибки очистки не игнорируются; дополнительное исключение сохраняется как подавленное (suppressed). Неожиданное содержимое приводит к отказу при удалении дочернего каталога. Не рекурсивно обходить пользовательский путь.

В нормальном режиме требуются exit0, stderr0, полное совпадение fixture, пустой normal. Отдельный процесс получает --intentional-failure, создаёт и проверяет failure.bin, бросает отдельное IntentionalFailure, проходит закрытие и cleanup. Только при отсутствии suppressed и пустом рабочем каталоге распознаётся намеренный отказ: exit67, stdout0 и ровно строка stderr:

```text
INTENTIONAL_OPERATION_FAILURE_CLEANUP_OK
```

Это намеренный отказ операции, не намеренный отказ очистки. Отказ проверки среды или входа (guard), таймаут, неожиданные исключения или ошибки очистки не принимаются за успешный контроль. [verify.sh](verify.sh) независимо проверяет существование и пустоту обоих каталогов до и после Java, включая скрытые имена, до shell cleanup. Обработчик trap удаляет только рабочую область скрипта; это не служит доказательством очистки средствами Java. Успех публикуется только после отдельной проверки обоих режимов и явного удаления workspace.

## Среда и локальные свидетельства

Скрипт определяет фактические пути java/javac из одной установки, очищает JAVA_TOOL_OPTIONS, JDK_JAVA_OPTIONS, _JAVA_OPTIONS, CLASSPATH, JDK_JAVAC_OPTIONS, устанавливает LC_ALL=C. Отдельные javac -version и java -XshowSettings:properties -version проверяют фактический runtime build/vendor/VM/OS/arch/home. Одна строгая компиляция --release 21 -encoding UTF-8 -Xlint:all -Werror с пустыми classpath/sourcepath, две отдельные foreground JVM probe (нормальная и намеренный отказ), timeout 60s/kill-after2s только аварийный предел. Реальные команды/exit/stdout/stderr фиксируются в stderr runner, компилятор stdout/stderr пустые, итог stdout ровно fixture.

Локально: Linux x86_64, Bash 5.2.37, Debian OpenJDK 21.0.12.1+1-1-deb13u1-Debian, javac21.0.12.1. bash -n exit0; полный runner отклонил java.vendor Debian после диагностики версии, exit1, stdout0, workspace удалён. Отдельно в приватном temp с чистыми launcher options/LC_ALL=C тот же Java-файл строго скомпилирован (exit0, stdout/stderr0), normal probe exit0, stdout720 bytes точно совпал с fixture, stderr0; intentional probe exit67, stdout0, stderr41 bytes точно совпал с маркером выше и LF. Проверены пустые normal/failure до удаления shell temp, temp удалён. Это дополнительные локальные результаты на Debian, а не успешное выполнение полного скрипта на целевом Temurin. Отдельное локальное свидетельство сохранено в [отчёте 03](https://github.com/Melchiorius/backend-interview-labs/pull/552#issuecomment-7533500068).

### Целевой прогон

[CI 48178225579, job 147873869288](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48178225579/job/147873869288), pull_request attempt 1, HEAD `9a227ff85921aa5a75cce76816e42cee47a73b8c`, фактический checkout `f7f6de6b1c18fc3c5bb0a6ec9e2a0433a9b09db8`, 59/59 шагов workflow SUCCESS (не число JUnit-тестов). Фактические java/javac из одной разрешённой установки (L2430), javac 21.0.13.1 exit 0 (L2431–2435), отдельная диагностика java -XshowSettings:properties -version exit 0 (L2436–2496): runtime/VM 21.0.13.1+2-LTS, Eclipse Adoptium, OpenJDK 64-Bit Server VM, Linux amd64. Одна строгая компиляция exit 0 с пустыми stdout/stderr (L2497–2500). Пустой normal перед запуском (L2501), нормальный foreground JVM exit 0 (L2502–2503), фактические шесть строк (L2504–2510, 720 байт), stderr пуст (L2511), точный fixture и независимая проверка пустого normal до удаления (L2512–2513). Пустой failure до запуска (L2514), отдельная JVM с --intentional-failure exit 67 (L2515–2516), stdout пуст (L2517), точный stderr 41 байт с LF (L2518–2519), независимая проверка пустого failure и дискриминатора (L2520–2521). Guard default file provider пройден в обоих процессах. Рабочая область удалена (L2522) до итогового PASS и шести нормализованных строк (L2523–2529). Все явные условия проверены до выдачи строк, включая не вынесенные отдельным полем. Это наблюдение конкретного запуска, не проверка всех файловых систем и не тест намеренного отказа cleanup. `:labs:jvm:test` NO-SOURCE не является доказательством выполнения R01.

Не выполняются mapping, force, lock, symlink, permission, crash, OS timing, network, benchmark или arbitrary external paths. Аналитические I07/I12 (double flip/direct buffer) и контрпример register не превращаются в дополнительные тесты. Проверка не гарантирует универсального разбиения файловых операций на порции, атомарности, долговечности данных или производительности. I12/R1/N0/H0/newExercise0; контроль намеренного отказа входит в R01.
