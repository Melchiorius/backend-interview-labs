# JVM-JIT — одинаковые class-файлы в двух режимах JVM

Теория: [интерпретация, адаптивная компиляция и деоптимизация](../../../knowledge/04-jvm/jit.md). План: [JVM-JIT, §5](../../../docs/plans/JVM-JIT.md).

Запуск из корня репозитория:

```bash
bash examples/jvm/jit/verify.sh
```

Целевая среда: HotSpot Temurin JDK 21 (Eclipse Adoptium), Linux x86-64, Bash, GNU/Linux утилиты dirname, readlink, uname, mktemp, rm, mkdir, timeout, awk, find, sort, xargs, sha256sum, cat, wc, diff, sed. Неподдерживаемая среда или формат свойства приводит к явному отказу, а не к пропуску проверки. Gradle/JUnit не требуются.

## R01: одна компиляция и два процесса

[Исходник](src/JitModeProbe.java) содержит три сценария, выполняемых в одном потоке:

| Случай | Контракт |
|---|---|
| C01 | Одно место вызова `receiver.value()` внутри `invoke(Value)`, две реализации; результаты 67 и 68 |
| C02 | Локальный Pair(60,7) и отдельный результат фабрики, записанный в static поле; обе суммы 67 |
| C03 | (i=3)*i даёт 9; левый операнд выбрасывает конкретное ожидаемое исключение, поэтому `right()` не вызывается, счётчик остаётся 0 |

Проверки явные, не зависят от -ea. Неожиданное исключение или нарушение контракта завершает программу с ошибкой. Скрипт [verify.sh](verify.sh) определяет фактические пути java/javac из одной установки, очищает JAVA_TOOL_OPTIONS, JDK_JAVA_OPTIONS, _JAVA_OPTIONS, CLASSPATH и JDK_JAVAC_OPTIONS, устанавливает локаль C и использует временный каталог, который удаляется при завершении. Один раз компилирует с --release 21 -encoding UTF-8 -Xlint:all -Werror и пустыми classpath/sourcepath. Сохраняет список файлов классов и их контрольных сумм SHA-256 (manifest). Затем дважды запускает те же class-файлы (условные пути):

```bash
java -Xint -XshowSettings:properties -cp classes JitModeProbe
java -Xmixed -XshowSettings:properties -cp classes JitModeProbe
```

Для каждого процесса скрипт требует код завершения 0 и уникальные полные записи java.specification.version, java.version, java.vendor, java.vm.vendor, java.vm.name, java.home, os.name, os.arch, java.runtime.version, java.vm.version, java.vendor.version и java.vm.info. Проверяются совпадение версии с javac и установки с разрешённым java, согласованные полные версии runtime/VM и Temurin build, одна и та же сборка в обоих процессах. Для java.vm.info допустимы только точное interpreted mode или interpreted mode, sharing для -Xint; mixed mode или mixed mode, sharing для -Xmixed. Основание: [OpenJDK 21 GA I5](https://github.com/openjdk/jdk/blob/890adb6410dab4606a4f26a942aed02fb2f55387/src/hotspot/share/runtime/abstract_vm_version.cpp#L133-L157) и фактический контекст сборки Temurin 21.0.13.1+2-LTS из [предшествующего GC diagnostic](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48077068184/job/147514762437) (mixed mode, sharing; не парный JIT run). Режим emulated-client не входит в целевой контракт. Неоднозначные, отсутствующие или противоречивые записи отклоняются. После каждого запуска проверяются неизменность manifest и точное совпадение stdout с общим [эталоном expected.stdout](expected.stdout):

```text
R01-C01=67,68
R01-C02=67
R01-C03=9,0
```

Сырые команды, коды завершения, manifest, stdout/stderr JVM печатаются в stderr скрипта. После двух успешных проверок stdout скрипта содержит для каждого режима строку R01-Xint=... или R01-Xmixed=... с фактически прочитанным полным значением свойства и три строки наблюдаемого stdout с префиксом режима. При ошибке нормализованные записи не публикуются. Таймаут ограничивает время выполнения команды при сбое, а не измеряет длительность запуска.

## Фактические наблюдения и границы

Локально GNU Bash 5.2.37, Linux x86_64, Debian OpenJDK 21.0.12.1+1-1-deb13u1-Debian: bash -n прошёл; полный runner выполнил строгую компиляцию и первый JVM-процесс, затем отверг vendor Debian (exit 1, stdout 0 bytes). В отдельной дополнительной проверке тот же исходник строго скомпилирован один раз, два процесса завершились с exit 0; фактически прочитаны interpreted mode, sharing и mixed mode, sharing; обе fixture и SHA-256 manifest совпали. Это дополнительное наблюдение на Debian, а не успешное выполнение полного скрипта или проверка на Temurin. Отдельное локальное свидетельство сохранено в [отчёте 03](https://github.com/Melchiorius/backend-interview-labs/pull/538#issuecomment-7520296634).

Целевой полный runner: [CI 48082986471, job 147535747083](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48082986471/job/147535747083), pull_request attempt 1, HEAD `f6cc406dd7084dced8c9c17c4d017b05559c4c69`, фактический checkout `403d2bd0cb765dd0fa0eda5cbb780b24ced9a790`, 56/56 шагов workflow SUCCESS (не число JUnit-тестов). Фактический javac 21.0.13.1, java/runtime/VM Temurin 21.0.13.1+2-LTS, Eclipse Adoptium, Linux x86-64. Одна строгая компиляция exit 0 (L2061–2062), manifest шести class-файлов (L2063–2069). Два запуска с тем же каталогом classes (L2070, L2131): exit 0 (L2071, L2132), фактические свойства `interpreted mode, sharing` (L2101) и `mixed mode, sharing` (L2162), stdout каждого — 37 байтов, три строки выше (L2072–2075, L2133–2136). Согласованные свойства vendor/build/VM/OS/arch проверены отдельно, оба сравнения fixture и manifest прошли (L2130, L2192). Нормализованные записи L2194–2201 сформированы из наблюдений, итоговый PASS L2193. Это результат конкретного прогона, не гарантия всех сборок JDK 21. `:labs:jvm:test` NO-SOURCE не является доказательством выполнения R01.

Не проверяются компиляция целевых методов, уровни компиляции и OSR, встраивание, escape analysis и скалярная замена, устранение блокировок, деоптимизация, фактические аллокации, GC, время выполнения или ускорение. Нет требования выполнить заданное число итераций прогрева, получить события PrintCompilation или провести бенчмарк. Режим mixed разрешает JIT, не доказывая, что он скомпилировал данный метод. R1/N0/H0, отдельного упражнения нет.
