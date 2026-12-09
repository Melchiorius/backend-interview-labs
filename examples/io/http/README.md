# IO-HTTP — HTTP-семантика и владение телом ответа

Теория: [HTTP](../../../knowledge/05-io/http.md), [TCP и framing](../../../knowledge/05-io/network.md). Контракт: [план IO-HTTP, §5](../../../docs/plans/IO-HTTP.md).

Запуск из корня репозитория:

```bash
bash examples/io/http/verify.sh
```

Целевая среда: HotSpot Temurin JDK 21, Linux x86-64, полная JDK с java.net.http и jdk.httpserver, Bash/GNU-утилиты dirname, readlink, uname, mktemp, mkdir, rm, timeout, wc, cat, awk, diff; разрешены собственные loopback bind/connect с автоматически назначенным портом. Неподдерживаемая среда — явный отказ, не skip/PASS. Gradle/JUnit и внешние зависимости не нужны.

## R01: четыре связанные группы проверок

[HttpSemanticsProbe.java](src/HttpSemanticsProbe.java) выполняет явные проверки независимо от -ea. Один JDK HttpServer привязан к однажды выбранному resolved loopback и port0, проверяет фактические адрес/порт, URI строятся из числового адреса и компонентов. Один собственный HttpClient с NO_PROXY, HTTP_1_1, NEVER, connectTimeout5s, per-request timeout10s, без authenticator/cookies. Все ответы проверяются по actual URI/version/status и соответствующим телам/метаданным. Серверный single-thread executor сериализует изменение состояния; main не читает поля состояния напрямую. Точные path/method и конечные тела, request cap64 через readNBytes(65) с отказом до изменения; known tiny responses, bodyless length=-1, непустые ответы — точная длина в байтах. Сценарий условных запросов поддерживает только выбранные одиночные quoted tags, не общий парсер RFC.

| Случай | Что проверяется |
|---|---|
| C01 | GET200 C3A9, actual HTTP_1_1, Content-Type text/plain; charset=UTF-8, ETag "v1", Cache-Control no-cache. HEAD200 пуст и сохраняет метаданные; POST3637 →405 с actual Allow token set GET,HEAD,PUT и error3637. |
| C02 | Strong/weak If-None-Match дают 304/304 с пустым телом и ETag/cache; nonmatch200 C3A9. Stale/weak If-Match PUT дают 412/412 и отдельные неизменившиеся GET200 с C3A9/"v1" и метаданными после каждого. Valid strong PUT204 пуст; старый validator200 3637/"v2", новый304 пуст с ETag/cache. Исходные байты и tag сохранены в main. |
| C03 | GET /redirect →303, exact Location /value, пустое тело, previousResponse empty. Resolve относительно actual response.uri и проверка exact owned target до follow. Отдельный streaming GET200: readNBytes(65), cap64, exact3637, EOF после bounded результата, metadata v2 и TWR. GET /error →500 с 3637 через ofByteArray, не транспортное исключение. |
| C04 | timeout(Duration.ZERO) фактически IllegalArgumentException без отправки; другой streaming GET200 с метаданными, реальный first byte54, намеренно expected55. Конкретный checked ValidationException внутри TWR, catch снаружи проверяет поля и suppressed0. Client/executor завершены, holder ошибки handler пуст. Не проверяем read-after-close. |

[Fixture](expected.stdout) — ровно четыре строки ASCII LF (654 байта), включая последний LF. Нормализованные поля и true защищены явными проверками; Allow сравнивается как множество, не порядок заголовков. 304 не подменяет сохранённые байты; это conditional GET, не автоматический HTTP cache engine. Не фиксируем generated Date, необязательный HEAD Content-Length или число сокетов.

## Владение, проверка и ограничения

Request/response streams и HttpExchange закрываются через TWR; в C03/C04 отдельные тела освобождаются до завершения владельцев. При неожиданном исключении handler thread-safe holder сохраняет первую ошибку, main проверяет его после server.stop(0) и завершения executor. Ошибки не превращаются в успешный HTTP status. Частично созданные владельцы учитываются отдельно; даже при сбое client shutdown выполняются попытки server.stop(0) и executor shutdown. Client и executor получают shutdown, bounded await5s; при false/ошибке — shutdownNow и ещё один await5s, обязательный isTerminated. Primary/suppressed сохраняются, interruption восстанавливается после независимых попыток очистки; ошибка очистки или прерывание — FAIL. Все четыре строки выводятся только после завершения владельцев и пустого holder. Это проверенный обычный путь и контролируемая ошибка тела, не испытание всех аварийных cleanup-ветвей. 

[verify.sh](verify.sh) разрешает java/javac из одной установки, очищает JAVA_TOOL_OPTIONS, JDK_JAVA_OPTIONS, _JAVA_OPTIONS, CLASSPATH, JDK_JAVAC_OPTIONS, устанавливает LC_ALL=C, umask077, private mktemp workspace и trap. Отдельные javac -version, java -XshowSettings:properties -version и java --list-modules проверяют фактический runtime build/vendor/VM/OS/arch/home и два требуемых system modules. Одна строгая компиляция --release 21 --add-modules jdk.httpserver,java.net.http -encoding UTF-8 -Xlint:all -Werror с пустыми classpath/sourcepath, один foreground JVM java --add-modules jdk.httpserver,java.net.http -cp classes HttpSemanticsProbe. Timeout 60s/kill-after2s только аварийный предел, не deadline HTTP и не гарантия finally при kill. Реальные команды/exit/stdout/stderr фиксируются в stderr runner, compile stdout/stderr и probe stderr пусты, точный diff fixture, явное удаление workspace до PASS. Фактическая HTTP capability подтверждается самим обменом, не только module listing.

Локально: Linux x86_64, Bash 5.2.37, Debian OpenJDK 21.0.12.1+1-1-deb13u1-Debian, javac21.0.12.1; java --list-modules показал java.net.http@21.0.12.1 и jdk.httpserver@21.0.12.1. bash -n exit0; полный runner отклонил java.vendor Debian после диагностики версии, exit1, stdout0, workspace удалён (проверено по фактическому user.dir). Дополнительный локальный прогон того же финального Java-файла в приватном temp с чистыми launcher options/LC_ALL=C: строгая компиляция с обоими modules exit0, stdout/stderr0; один probe с обоими modules exit0, stdout654 bytes точно совпал с fixture, stderr0, temp удалён. C01–04 и подтверждение завершения client/executor прошли на данной Debian сборке. Это дополнительное свидетельство, не полный целевой Temurin PASS. Целевая проверка CI требуется отдельно.

Нет внешнего DNS/network/proxy/credentials, TLS/H2/H3, реального cache engine, malformed raw requests, latency/timing oracle, нагрузочных измерений, socket-count или повторного использования соединений. Buffered tiny responses допустимы только для собственного сервера; streaming bounded read не даёт универсальной гарантии срока чтения. 5s/10s — настройки, не измерения. I11/R1/N0/H0/newExercise0.
