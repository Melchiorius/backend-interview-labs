# JVM-MEMORY — ручные операции Reference

Теория: [области памяти и достижимость](../../../knowledge/04-jvm/memory.md). План: [JVM-MEMORY](../../../docs/plans/JVM-MEMORY.md).

Команда из корня репозитория:

```bash
bash examples/jvm/memory/verify.sh
```

Нужны JDK 21 (java и javac из одного каталога bin), Bash и стандартные утилиты GNU/Linux: timeout, readlink, mktemp, rm, mkdir, cat, wc, diff. Gradle/JUnit и сетевые зависимости не нужны. Скрипт выводит реальные версии и пути инструментов, команды, коды завершения, stdout и stderr. Одна строгая компиляция (`--release 21 -encoding UTF-8 -Xlint:all -Werror`), один запуск JVM с явным classpath, проверка всего stdout по expected.stdout. Временный каталог с изолированными выходом, classpath и sourcepath удаляется при выходе; наследуемые Java options и CLASSPATH очищаются, локаль C. Timeout ограничивает выполнение команды, но не используется как критерий GC.

## R01 — три независимых сценария

| Сценарий | Что проверяет ReferenceProbe |
|---|---|
| C01 | Две разные WeakReference к одному Payload(67). До clear обе указывают на него, свежая очередь пуста. После clear первая очищена, очередь по-прежнему пуста, вторая ссылка и обычная ссылка сохраняют доступ к payload. |
| C02 | SoftReference к Payload(68) зарегистрирована в свежей очереди. Ручной enqueue возвращает true, очищает wrapper, poll возвращает именно его, повторный poll — null. Незарегистрированная WeakReference к тому же payload при enqueue возвращает false, но тоже очищается. Payload остаётся доступен. |
| C03 | PhantomReference к Payload(67): get возвращает null даже до очистки, а refersTo(payload) — true. Ручной enqueue очищает wrapper, poll возвращает именно его, повторный poll — null. Обычная ссылка всё ещё читает 67. |

У каждого случая свои объекты и очередь. В finally вызывается Reference.reachabilityFence для wrapper-объектов и payload после всех проверок, в том числе при исключении. Проверки через явный AssertionError не зависят от флага -ea. Маркер печатается только после проверок соответствующего случая.

## Фактический результат

Локальный прогон на Debian OpenJDK 21.0.12.1 (build 21.0.12.1+1-1-deb13u1-Debian), javac 21.0.12.1: компиляция exit 0, JVM exit 0, stderr пуст, stdout (139 байтов) совпал с fixture:

```text
R01-C01=clear-not-enqueue/alias-live
R01-C02=manual-enqueue/strong-live/unregistered-cleared
R01-C03=phantom-get-null/identity/strong-live
```

Это наблюдения ручного clear/enqueue при сильно достижимых референтах, а не доказательство работы GC. Очередь возвращает wrapper, не payload; null от phantom.get не означает очистку. Не проверяются время или порядок автоматической очистки и постановки, сборка/выгрузка, реальные OOME/SOE, объём памяти или happens-before. Нет System.gc, sleep, давления на heap, фоновых потоков, ожидания очереди или новой задачи. Fence используется по контракту сильной достижимости, не как измерение времени сборки. R1/N0/H0: три проверяемых случая одного запуска, не три JUnit-теста.
