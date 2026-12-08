# IO-BYTES — байты, текст и потоки: конечные примеры

Теория: [байты и текст](../../../knowledge/05-io/bytes.md). Контракт: [план IO-BYTES, §5](../../../docs/plans/IO-BYTES.md).

Запуск из корня репозитория:

```bash
bash examples/io/bytes/verify.sh
```

Целевая среда: HotSpot Temurin JDK 21, Linux x86-64, Bash и GNU/Linux утилиты dirname, readlink, uname, mktemp, mkdir, rm, timeout, wc, cat, awk, diff. Неподдерживаемая среда приводит к явному отказу, а не к пропуску проверки или PASS. Gradle/JUnit и внешние зависимости не нужны.

## R01: пять связанных случаев

[ByteTextProbe.java](src/ByteTextProbe.java) выполняет все проверки явно (не зависит от -ea). Входы — короткие собственные массивы и строки; нет внешних файлов, сети или устройств. CappedInput ограничивает размер чтения в массив при положительной длине запроса, проверяет null и границы даже при len=0, возвращает ноль для допустимой нулевой длины и -1 для положительного запроса в конце ввода (EOF). available всегда возвращает 0, skip ограничен остатком данных, close устанавливает флаг закрытия. Sink хранит данные в ByteArrayOutputStream (BAOS) и устанавливает флаг закрытия; это наблюдаемые учебные свойства, не универсальная реализация потоков.

| Случай | Что проверяется |
|---|---|
| C01 | FF как 255, EOF -1; реальные counts 2/1/-1, stale tail, точный prefix FF4344, available0 с данными, null/range, custom/BAIS zero-at-EOF, Reader U+FFFF и EOF, low bits byte/char write. |
| C02 | readNBytes и EOF, обычный skip, точный EOFException после skipNBytes с потреблённым входом, transferTo count/data и реальные флаги до/после закрытия. BAIS alias и BAOS независимый snapshot, обе операции после no-op close. |
| C03 | Явный UTF8, один REPORT decoder с cap1, фактический максимум bulk read и суммарные прочитанные байты, равенство текста и units/points. Отдельно декодированные C3/A9 не восстанавливают é; один REPORT encoder принимает surrogate units разными write, сравнение байтов после close. |
| C04 | Replacement U+FFFD, точные реальные классы MalformedInputException и UnmappableCharacterException, отдельный валидный US_ASCII контроль 67. |
| C05 | Буфер4: данные после flush и close, флаг закрытия sink; mark/read/reset в пределах limit и IOException для неподдерживаемого reset. Mixed line endings с пустой строкой и null; PrintWriter над failing Writer и нормальным StringWriter, checkError и данные нормального sink. |

Поля строк формируются из фактических значений; все пять случаев проходят явные проверки до печати. Вывод кодируется US_ASCII с явным LF. [Эталон stdout](expected.stdout) содержит ровно пять строк:

```text
R01-C01=255,-1;2,1,-1;FF4344;0,-1;65535,-1;43,0143
R01-C02=3,-1;3,EOFException;3;false,false;true,true;68,67
R01-C03=41C3A9F09F9880;4,3;1;F09F9880
R01-C04=FFFD;MalformedInputException;UnmappableCharacterException
R01-C05=4344,434445;true;67;IOException;A|""|B|C|null;true,false
```

Скрипт [verify.sh](verify.sh) определяет фактические пути java/javac из одной установки, очищает JAVA_TOOL_OPTIONS, JDK_JAVA_OPTIONS, _JAVA_OPTIONS, CLASSPATH, JDK_JAVAC_OPTIONS, устанавливает LC_ALL=C, umask077, приватный временный каталог и trap. Отдельные javac -version и java -XshowSettings:properties -version проверяют фактический build/vendor/VM/OS/arch/home; это отдельная диагностика версии, а не повторный запуск ByteTextProbe. Скрипт выполняет одну строгую компиляцию с --release 21 -encoding UTF-8 -Xlint:all -Werror и пустыми classpath/sourcepath, затем запускает java -cp classes ByteTextProbe на переднем плане. Действительные команды, коды завершения и исходный вывод направляются в stderr скрипта, stderr приложения и stdout/stderr компилятора должны быть пустыми. Скрипт сравнивает весь вывод с эталоном и явно удаляет временный каталог перед итоговым PASS и нормализованными строками. Таймаут ограничивает нештатный запуск, а не измеряет быстродействие.

## Фактические локальные проверки и границы

Linux x86_64, Bash 5.2.37, Debian OpenJDK 21.0.12.1+1-1-deb13u1-Debian: bash -n exit0; полный runner корректно отклонил vendor Debian после диагностики версии, exit1, stdout0 bytes, приватный каталог удалён. Дополнительный локальный запуск того же Java-файла с теми же строгими флагами, изолированными пустыми classpath/sourcepath и timeout: compile exit0 (stdout/stderr0 bytes), probe exit0 (stdout278 bytes, stderr0 bytes), полный diff fixture exit0; временный каталог удалён. Все C01–05 реально прошли на этой сборке. Это дополнительное свидетельство на Debian, а не успешное выполнение полного скрипта на целевом Temurin. Отдельное локальное свидетельство сохранено в [отчёте 03](https://github.com/Melchiorius/backend-interview-labs/pull/548#issuecomment-7529529160).

### Целевой прогон

[CI 48148874820, job 147770242108](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48148874820/job/147770242108), pull_request attempt 1, HEAD `9780de50f1dd4cc704d058052ec86cc429605b7f`, фактический checkout `5b3de0191d8cf450821266ff31f050dea8419548`, 58/58 шагов workflow SUCCESS (не число JUnit-тестов). Фактические java/javac из одной разрешённой установки (L2334), javac 21.0.13.1 exit 0 (L2335–2339), отдельная диагностика java -XshowSettings:properties -version exit 0 (L2340–2400): runtime/VM 21.0.13.1+2-LTS, Eclipse Adoptium, OpenJDK 64-Bit Server VM, Linux amd64. Одна строгая компиляция exit 0 с пустыми stdout/stderr (L2401–2404); один foreground probe JVM exit 0 (L2405–2406), фактические пять строк выше (L2407–2412, 278 байт), stderr пуст (L2413). Полный diff fixture и проверка stderr прошли (L2414), приватный каталог удалён (L2415), итоговый PASS и пять нормализованных строк (L2416–2421). Все условия C01–05 проверены до печати, включая не вынесенные в отдельное поле. Это результат конкретного запуска, не проверка всех реализаций потоков. `:labs:jvm:test` NO-SOURCE не является доказательством выполнения R01.

Не проверяются универсальные размеры внутренних чтений адаптера, тексты исключений, видимость данных до flush, долговечность данных, внешний ввод-вывод, время выполнения, производительность, поведение другой ОС или кодировка по умолчанию. Нет неограниченного чтения из источника неизвестной длины. Проверка конкретных in-memory случаев не заменяет контракты Java SE и не доказывает переносимость любой реализации. I11/R1/N0/H0/newExercise0; исключения внутри R01 — runtime controls, не новый compile-negative.
