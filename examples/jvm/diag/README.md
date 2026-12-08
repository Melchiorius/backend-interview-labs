# JVM-DIAG — запись и чтение собственных JFR-событий

Теория: [диагностика JVM](../../../knowledge/04-jvm/diagnostics.md). План: [JVM-DIAG, §5](../../../docs/plans/JVM-DIAG.md).

Запуск из корня репозитория:

```bash
bash examples/jvm/diag/verify.sh
```

Целевая среда: HotSpot Temurin JDK 21 (Eclipse Adoptium), Linux x86-64, доступный JFR, Bash и GNU/Linux утилиты dirname, readlink, uname, mktemp, mkdir, rm, timeout, wc, cat, awk, grep, sha256sum, diff. Неподдерживаемая среда/формат — отказ, не skip. Gradle/JUnit и внешние зависимости не нужны.

## R01: один собственный файл, два способа чтения

[DiagnosticProbe.java](src/DiagnosticProbe.java) проверяет FlightRecorder.isAvailable, создаёт Recording, явно включает только свой тип org.example.DiagProbe без порога и stack trace, запускает запись и создаёт два свежих экземпляра Event с int value=67 и 68. Перед каждым commit проверяются isEnabled и shouldCommit; это не подтверждает сохранность файла. Затем stop, dump в новый probe.jfr и close. Файл должен существовать и быть непустым. После закрытия Recording читает его через RecordingFile, выбирает точное имя типа, читает getInt("value"), проверяет мультимножество [67,68] и только затем печатает фактические значения. Возможные другие служебные события не являются oracle.

[verify.sh](verify.sh) разрешает java/javac/jfr из одной установки; сверяет javac -version, jfr version и уникальные фактические runtime/VM/vendor/home/platform properties из того же JVM-процесса. Проверяет полный согласованный build Temurin. Очищает JAVA_TOOL_OPTIONS, JDK_JAVA_OPTIONS, _JAVA_OPTIONS, CLASSPATH и JDK_JAVAC_OPTIONS, устанавливает LC_ALL=C, umask 077 и приватный временный каталог. java.io.tmpdir и JFR repository направлены внутрь него. Один строгий compile --release 21 -encoding UTF-8 -Xlint:all -Werror с пустыми classpath/sourcepath, один foreground JVM. После закрытия процесса отдельная offline команда читает тот же собственный файл:

```bash
jfr print --events org.example.DiagProbe probe.jfr
```

Runner добавляет -J-Djava.io.tmpdir с приватным путём и сохраняет реальный exit/stdout/stderr. Сверяет SHA-256 файла до и после CLI. Для этого мгновенного события parser требует два полных блока с точным заголовком org.example.DiagProbe, по одной строке startTime, eventThread, value, закрывающую скобку; значения времени/потока не сравниваются. Посторонний блок/строка, неполный блок, повтор поля, неверное значение/количество приводят к отказу. Порядок блоков не важен. Это узкая грамматика конкретного вывода JDK21, не общий парсер JFR. Нормализация использует реально прочитанные значения, а не числа времени/ID. Результаты API и CLI сравниваются с [fixture](expected.stdout):

```text
R01-API=67,68
R01-CLI=67,68
```

Сырые команды, настройки, статусы и безопасный вывод собственного примера идут в stderr runner. Только после проверок обеих строк и удаления приватного каталога (включая запись и repository) печатаются итоговые строки stdout и PASS. При сбое trap выполняет cleanup. Timeout ограничивает нештатное выполнение, не измеряет время; размер файла проверяется только на непустоту, hash сравнивается только внутри одного запуска.

## Фактические локальные проверки и границы

Linux x86_64, Bash 5.2.37, Debian OpenJDK 21.0.12.1+1-1-deb13u1-Debian: bash -n прошёл; полный runner выполнил javac/jfr version, строгую компиляцию и API JVM с exit 0, затем отклонил vendor Debian (exit 1, stdout 0 bytes); временный каталог удалён. Отдельно в приватном каталоге тот же исходник строго скомпилирован один раз, API и jfr print завершились с exit 0, JFR available=true, прочитаны два int значения 67,68; CLI содержал два полных блока с указанными полями; fixture и SHA-256 файла совпали, CLI stderr пуст. Извлечённый без изменений parser принял обратный порядок блоков, отверг восемь временных искажений (пропуск/лишний блок, дубль поля, неправильное значение, иной тип, незакрытый блок, лишняя строка, число в другом поле вместо value). Это проверки реализации, не новые учебные N/H. Локальная запись и временные артефакты удалены. Это дополнительные наблюдения Debian, не целевой PASS. Отдельное локальное свидетельство сохранено в [отчёте 03](https://github.com/Melchiorius/backend-interview-labs/pull/542#issuecomment-7524618603).

### Целевой прогон

[CI 48114372473, job 147647660908](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48114372473/job/147647660908), pull_request attempt 1, HEAD `364fc7abc95a79a727bf433ad6c998b7eff8da45`, фактический checkout `458f912362eb9bdcd6a3aa12678fe40841b54c61`, 57/57 шагов workflow SUCCESS (не число JUnit-тестов). Фактические java/javac/jfr из одной разрешённой установки (L2213), javac/jfr 21.0.13.1 (L2214–2223), runtime/VM 21.0.13.1+2-LTS, Eclipse Adoptium, OpenJDK 64-Bit Server VM, Linux amd64 (L2233–2286). Одна строгая компиляция exit 0 (L2224–2227); один foreground JVM с приватными java.io.tmpdir/repository exit 0 (L2228–2231), JFR available=true, собственный непустой файл и typed API count=2 values=[67, 68] (L2288–2289). SHA-256 до CLI (L2290), offline print того же файла exit 0 (L2291–2292), два полных блока (L2294–2304), stderr пуст (L2306). Parser подтвердил count=2 и значения; hash неизменен, fixture совпала (L2307), приватный каталог удалён (L2308), итоговый PASS и две строки выше (L2309–2311). Это проверка конкретного запуска, не универсальная грамматика вывода JFR. `:labs:jvm:test` NO-SOURCE не является доказательством выполнения R01.

Не выполняются attach, работа с внешним PID/файлом, heap dump, принудительный GC, pressure, sleep для события, benchmark или анализ sampled/rare events. Нет выводов о точности sampling, отсутствии утечек/дедлоков, накладных расходах, безопасности production attach или полноте диагностики. Не сохраняем JFR-артефакты в репозитории. I11/R1/N0/H0/newExercise0.
