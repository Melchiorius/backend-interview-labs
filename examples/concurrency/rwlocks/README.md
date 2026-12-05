# CON-RWLOCK — ReadWriteLock и StampedLock: практика

[Теория CON-RWLOCK](../../../knowledge/03-concurrency/read-write-locks.md) · [Принятый план G1](../../../docs/plans/CON-RWLOCK.md)

Из корня репозитория (JDK 21, Bash, GNU `timeout`/coreutils и `diff`; Linux или WSL):

```bash
bash examples/concurrency/rwlocks/verify.sh
```

[ReadWriteProbe.java](src/ReadWriteProbe.java) — один автономный runner из трёх последовательных групп R01–R03. Отдельных упражнений нет (**N=0, exercise0**). [expected.stdout](expected.stdout) задаёт ровно три стабильные строки на запуск; [verify.sh](verify.sh) компилирует класс и трижды запускает его в независимых JVM.

## Сценарии

| Группа | Что проверяется |
|---|---|
| **R01 — ReentrantReadWriteLock** | Fair/non-fair constructor flag (не порядок очереди); read/write reentrancy и глубина holds; неудачные немедленный и timed-zero upgrade; W→R downgrade с acquire-before-release; освобождение собственного hold при исключении, точная identity sentinel и отсутствие suppressed cleanup error; release/reacquire с повторной проверкой; write `Condition`, неподдерживаемый read `Condition`, неверное освобождение; pre-interrupted `lockInterruptibly` и timed `tryLock`, включая reentrant-контроль. |
| **R02 — optimistic read** | Настоящий helper: получить O, скопировать оба `int` в locals, проверить тот же stamp и только затем создать immutable snapshot; при `0` stamp, полученном под W, — после освобождения W заново прочитать оба поля под настоящим R; тот же whole-pair fallback при неудачной validation; после validation либо в настоящем fallback фиксируются route и наблюдаемый read hold (в однопоточном fixture), затем проверяется отсутствие hold; scripted invalidation между копированием и validation; invalidation от write acquire/release без изменения payload; `0` и неудачные try-входы при удерживаемом W; validation matching read stamp. |
| **R03 — conversions и lifecycle** | Все девять переходов W/R/O × W/R/O; сохранение старого R при неудачном R→W и последующий успех после освобождения второго независимого read hold; invalid O; scripted release/reacquire/recheck; matching-mode cleanup и отдельные post-close clear-state assertions для каждого conversion fixture; mismatch `unlockRead` с реальным W stamp; `asReadWriteLock()` views и отсутствие `Condition`. |

## Граница доказательства

Всё выполняется в **одном настоящем Java-потоке**. Логические роли A/B и scripted interleavings — заранее заданный порядок вызовов, а не конкурирующие потоки. Runner не доказывает фактическое перекрытие readers, admission/FIFO/fairness очереди, scheduler behavior, межпоточную публикацию или полный JMM-контракт. Для этих вопросов используются нормативные формулировки и аналитические расписания в статье; существующие [CON-RACE](../race-conditions/README.md) и [CON-LOCK](../locks/README.md) runners не дублируются.

В optimistic section нет callbacks, внешних эффектов, разыменования изменяемых ссылок или вычислений до validation. При невалидном stamp fallback перечитывает всю пару под R, а не использует старые locals. Пары изменяются только под W. Никаких worker/gate/join, sleep, polling, stress loop, forced tearing/stale read, benchmark, blocking upgrade, indefinite await, `tryUnlock` cleanup или чисел stamp в stdout.

`StampLease` хранит текущие stamp и mode отдельно и обновляет их сразу после успешной конверсии; `0` не затирает ещё живой R/W. `try-with-resources` освобождает только текущий tracked R/W; O и `0` не освобождаются. При явном release capability снимается с учёта до вызова unlock, чтобы при ошибке не повторять тот же unlock в автоматическом close; retirement не подтверждает фактическое освобождение. Каждый ожидаемый zero-результат try/конверсии проверяется отдельно: гипотетический возвращённый ненулевой stamp отслеживается по возвращённому режиму до отказа и попытки matching cleanup; оригинальный W остаётся под TWR. Это bounded analytic failure-path accounting, не запуск некорректного stamp или нарушение API. Неудачный R→W при двух read holds оставляет первый hold действующим. Это finite scripted coverage, не универсальная гарантия прогресса или bounded cleanup.

## Проверка

Скрипт:

1. проверяет, что `javac` — Java 21;
2. компилирует с `--release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics` и требует пустые stdout/stderr компилятора;
3. запускает три независимых JVM-процесса с watchdog и требует пустой stderr и точное совпадение каждой трёхстрочной выдачи с `expected.stdout`;
4. удаляет временный каталог.

Gradle/JUnit не нужны. Успешный запуск проверяет только перечисленные конечные сценарии, а не все расписания или свойства реализации JVM.

## Связь с картой покрытия

| Критерии статьи | Основное доказательство | Практическое дополнение |
|---|---|---|
| RW-01–04 / I01–I03 | Теория §1 и аналитические compatibility/HB/alias cases | Не утверждается реальный reader overlap |
| RW-05–17 / I04–I06 | Теория §2 и inline cases | R01: holds, upgrade failure, downgrade, recheck, Condition, interruption, cleanup. Создание `writeLock().newCondition()` не требует W; `await`, `signal` и `signalAll` требуют. |
| RW-18–21 / I07 | Теория §3.1 | R02/R03: O/R/W и matching stamps |
| RW-22–28 / I08–I10 | Теория §4 и условные memory-effect loci | R02: copy-before-validate, invalidation, stale nonzero-stamp and zero-stamp whole-pair fallback after W release |
| RW-29–38, RW-43–44 / I11–I13 | Теория §3.2–3.3 и §5 | R03: conversion matrix, tracked stamps, invalid O, mismatch and views |
| RW-39–40, RW-45–48 / I12, I14–I15 | Теория §5–6 и bounded analytical limits | Runner не заявляет benchmark, fairness queue или concurrent evidence |
| RW-41–42 / I06 | Теория §2.6 и API loci | R01: controlled diagnostics/interrupt boundary |

Полная трассировка всех 48 RW IDs и I01–I15 остаётся в [карте покрытия статьи](../../../knowledge/03-concurrency/read-write-locks.md) и принятом [G1 plan](../../../docs/plans/CON-RWLOCK.md). R01–R03 добавляют runnable evidence только в обозначенных пределах.


**R2 oracle sensitivity (CON-A08-N11/N12/N14).** После трёх обычных запусков verify.sh создаёт только во временном каталоге четыре однозначно привязанные к исходнику finite mutations: early explicit W unlock, always-R, no-R (сохранён route observer, удалены именно захват и освобождение), O→W mislabel. Каждый компилируется строго и проверяется в трёх свежих JVM: exit1 по конкретному AssertionError и точный префикс исходных stdout, не timeout/ошибка компиляции. Это адресная проверка четырёх критериев из A08.18, не mutation score и не новые N compile-negative fixtures; N13/N15 остаются аналитическими failure-path controls, без произвольных invalid stamp экспериментов.
