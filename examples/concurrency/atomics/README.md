# Атомарные классы: CAS, ABA и агрегаторы

[Теория CON-ATOM](../../../knowledge/03-concurrency/atomics.md) · [Принятый план](../../../docs/plans/CON-ATOM.md) · [Гонки данных и RMW](../../../knowledge/03-concurrency/race-conditions.md)

Из корня репозитория (JDK 21, Bash, GNU timeout/coreutils, diff; Linux или WSL):

```bash
bash examples/concurrency/atomics/verify.sh
```

[AtomicProbe.java](src/AtomicProbe.java) — один автономный runner, R01–03, N=0, отдельных упражнений нет. Скрипт проверяет версию javac, устанавливает LC_ALL=C и исключает JAVA_TOOL_OPTIONS, JDK_JAVA_OPTIONS, JDK_JAVAC_OPTIONS, _JAVA_OPTIONS, CLASSPATH до первого вызова компилятора. Компилирует во временный каталог с `--release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics`, требует пустые stdout/stderr компиляции. Три независимых JVM должны завершиться с кодом 0, пустым stderr и точным совпадением трёх строк с [expected.stdout](expected.stdout). Watchdog — 30 с для javac, 90 с для каждой JVM, ещё 2 с до принудительного завершения; timeout считается отказом. Gradle/JUnit не нужны, временные файлы удаляются.

| Группа | Проверяемые наблюдения |
|---|---|
| R01 | Возврат старого/нового значения и текущее состояние AtomicInteger; int/long wrap; AtomicBoolean claim (не completion); strong compareAndSet/Exchange, несовпадение и witness, identity vs equals, null expected. Два сценария A/B: при свежем expected и пересчитанном candidate итог69; при оставленном candidate68 второй CAS успешен, но итог68. Чистые unary/binary update/accumulate, порядок аргументов current,x и old/new. |
| R02 | Стабильные живые ссылки A/B/C: A→B→тот же A, stale CAS успешен. Stamped pair (A,0)→(B,1)→(A,2): stale pair отвергнут, свежий coherent pair допускает переход к (C,3). Явное повторение stamp0 делает старый ticket действительным; отдельные чтения reference и stamp могут дать смешанную пару (A,1), тогда как coherent get возвращает (B,1). Mark false→true отвергает старую пару, reset false восстанавливает её. |
| R03 | Quiescent LongAdder: 67−2+1−1=65, sum/longValue, sumThenReset и отдельный reset. LongAccumulator с чистой функцией max, identity Long.MIN_VALUE: max67, getThenReset/reset возвращают состояние к identity, отрицательные -7,-12 дают -7, не 0. |

Все действия выполняются **в одном настоящем Java-потоке**. A/B — логические роли в заданной последовательности вызовов (scripted interleaving model), а не потоки, которые реально конкурировали за CAS. Каждый независимый подслучай начинает с нового atomic-объекта; в R02 намеренно сохраняются те же живые ссылки. Проверки явно сравнивают значения/идентичность и бросают AssertionError при нарушении, без JVM assert. В R01 неправильный контроль не означает отказ API: CAS(68,68) закономерно успешен, но протокол двух логических инкрементов потерял один переход. R02 успех старого ticket при совпадении текущей пары также не означает неизменную историю; stamp/mark задаёт приложение, защита зависит от протокола, int stamp может переполниться. Отдельные чтения — две разные операции, не атомарный снимок пары.

R03 — **quiescent sequential**: все обновления завершились, других обновляющих потоков нет. Точный результат здесь не обещает snapshot при конкурентных обновлениях, atomic epoch reset или throughput. R01/R02 проверяют значения в выбранном порядке вызовов, не memory-order guarantees, линейризуемость всех историй или прогресс JVM. Не вызываем weak/deprecated CAS, не принуждаем spurious failure, stale read, tearing или inexact sum, не измеряем число вызовов callback, время/производительность, не строим бесконечный retry. Нет workers/gates/joins и не нужны искусственные проверки их cleanup. Три строки на прогон — группы наблюдений, не число JUnit-тестов. Для реального конкурентного примера используйте существующий [RACE runner](../race-conditions/README.md); его код не дублируется.
