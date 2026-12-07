# JVM-LOADING — бинарная совместимость при замене библиотеки

Теория: [загрузка и связывание](../../../knowledge/04-jvm/loading.md), [байткод и дескрипторы](../../../knowledge/04-jvm/bytecode.md). План: [JVM-LOADING](../../../docs/plans/JVM-LOADING.md).

Команда запуска из корня репозитория:

```bash
bash examples/jvm/loading/verify.sh
```

Для запуска в GNU/Linux нужны JDK 21 (java, javac и javap из одного каталога bin), Bash и стандартные утилиты: timeout, readlink, mktemp, find, awk, grep, sha256sum, diff, wc, cat. Gradle/JUnit не требуются. Скрипт печатает фактические пути, версии инструментов, команды, выбранные блоки javap, SHA-256 клиента, стандартный вывод (stdout), поток ошибок (stderr) и код завершения каждого процесса JVM. Команды ограничены по времени; CLASSPATH и переменные окружения, через которые можно передать дополнительные параметры JVM или javac, очищаются; используется локаль C. Свежий приватный временный каталог удаляется при выходе.

## R01: один клиент, три определения библиотеки

| Исходник библиотеки | Объявление | Результат того же клиента |
|---|---|---|
| [`src/v1/api/Library.java`](src/v1/api/Library.java) | public static int value() | `value=67`, exit 0 |
| [`src/v2-compatible/api/Library.java`](src/v2-compatible/api/Library.java) | public static int value() | `value=68`, exit 0 |
| [`src/v2-incompatible/api/Library.java`](src/v2-incompatible/api/Library.java) | public static int replacement() | NoSuchMethodError, ненулевой exit |

Три библиотеки компилируются отдельно с `--release 21 -encoding UTF-8 -Xlint:all -Werror`, пустыми classpath/sourcepath и разными выходными каталогами. [`src/client/ClientProbe.java`](src/client/ClientProbe.java) компилируется **один раз** только с v1 на classpath и пустым sourcepath. Проверяется, что в выходе клиента только ClientProbe.class, а в каждом выходе библиотеки только api/Library.class. Каждый запуск получает только клиент и одну библиотеку. Контроль SHA-256 до и после каждого запуска подтверждает неизменность клиентского бинарника; это не фиксированный заранее хеш.

`javap -v -c -p -s` читает точные class-файлы. В выбранном блоке `ClientProbe.callLibrary:()I` требуется `invokestatic` с символической ссылкой `api/Library.value:()I`; отдельно проверяются объявления и дескрипторы трёх библиотек. В несовместимой библиотеке есть `replacement:()I`, нет объявления value. Не сравниваем полный dump, CP-индексы или смещения.

Стандартный вывод двух успешных запусков сверяется с отдельными эталонными файлами [v1.expected.stdout](v1.expected.stdout) и [v2-compatible.expected.stdout](v2-compatible.expected.stdout); поток ошибок должен быть пуст. Третий процесс должен завершиться с необработанной ошибкой NoSuchMethodError с отсутствующим `int api.Library.value()` (или эквивалентной записью дескриптора), кадрами callLibrary и main, без успешного stdout. Timeout, сбой старта, CNFE/NCDFE и иная ошибка не засчитываются. Проверяем тип и символ в заголовке ошибки, а не случайное совпадение в стеке; номер строки и полная формулировка сообщения конкретной JVM не фиксированы.

## Наблюдение

Локальный прогон на Debian OpenJDK 21.0.12.1 (build 21.0.12.1+1-1-deb13u1-Debian): четыре компиляции exit 0, два запуска exit 0 с указанными результатами, третий exit 1, stdout пуст. Фактическая выдержка из `ClientProbe.class`, `callLibrary:()I`:

```text
0: invokestatic  #7                  // Method api/Library.value:()I
3: ireturn
```

Фактический stderr третьего запуска:

```text
Exception in thread "main" java.lang.NoSuchMethodError: 'int api.Library.value()'
    at ClientProbe.callLibrary(ClientProbe.java:6)
    at ClientProbe.main(ClientProbe.java:9)
```

Здесь класс присутствует, но старый клиент требует удалённый метод. Изменение тела value не меняет его бинарную ссылку. Наблюдение не устанавливает универсальный момент resolution и не доказывает совместимость всех изменений библиотек. Перекомпиляция клиента против несовместимой версии не выполняется (это аналитический контраст, а не compiler-negative). R1/N0/H0, без нового упражнения, custom loader, JAR, ручной мутации байткода, другой JVM или эксперимента с выгрузкой/инициализацией. Один запуск на вариант; не тест всех правил linking.
