# JVM-BYTECODE — class file, инструкции и верификация

Теория: [JVM-BYTECODE](../../../knowledge/04-jvm/bytecode.md). План: [BC01–48](../../../docs/plans/JVM-BYTECODE.md). Исходники: [BytecodeProbe.java](src/BytecodeProbe.java) и [ReleaseApi.java](src/ReleaseApi.java); [скрипт проверки](verify.sh), [ожидаемый вывод BytecodeProbe](expected.stdout).

Запуск из корня репозитория:

```bash
bash examples/jvm/bytecode/verify.sh
```

Нужны JDK 21 (java/javac/javap из одного каталога bin), Bash и обычные утилиты GNU/Linux: timeout, readlink, mktemp, od, awk, grep, diff, find, cut, tr, wc. Gradle/JUnit не требуются. Скрипт печатает реальные пути и версии инструментов, команды, выбранные блоки javap и итоговые PASS; каждый javac/java/javap ограничен по времени. Временный каталог удаляется при выходе, CLASSPATH и переменные внедрения JVM/javac options очищаются, locale C. При положительных запусках скрипт сверяет stdout с expected.stdout (для ReleaseApi — отдельно строку api21=67) и требует пустой stderr; ошибка команды или несовпадение приводит к ненулевому exit скрипта.

## Что именно проверяется

| Группа | Проверка |
|---|---|
| R01 | Чистые out21/out17: `javac --release 21/17 -encoding UTF-8 -g -Xlint:all -Werror -classpath <out> -d <out> src/BytecodeProbe.java`. Чтение первых 8 байтов, magic CAFEBABE, major/minor 65/0 и 61/0 также в javap. Проверка constant pool и ссылки на Base.apply:(I)I, поле C с ConstantValue 67, абстрактный Step.apply(I)I без Code. Оба набора class-файлов исполняются на JDK21, не на Java17. Отдельный api21 компилирует ReleaseApi.java и запускает его: api21=67. |
| R02 | `javap -v -c -p -s <out>/BytecodeProbe.class` и точные вложенные class-файлы. Выделяются единственные блоки по owner/name/descriptor. Арифметика (II)I: локальная переменная, загрузка, сложение, ветвление с существующей целью, возврат; mixed(IJD)J: slots 0,1–2,3–4 и преобразования. Вызовы Base/Step/Child, обе перегрузки choose, создание объекта и четыре вида доступа к полям. Захватывающая лямбда: invokedynamic в методе capture, индекс записи constant pool и соответствующая запись BootstrapMethods, отдельно вызов applyAsInt в методе lambda. |
| R03 | divide(I)I: idiv в фактическом полуинтервале exception table, catch ArithmeticException и существующий handler instruction, StackMapTable для ветвления и обработчика. Свежий каталог nog с -g:none: Code и проверяемые признаки остаются, LineNumberTable/LocalVariableTable в выбранных методах отсутствуют; stdout совпадает. |
| N01 | Тот же ReleaseApi.java в новом api17, `--release 17 -XDrawDiagnostics`: exit 1, ровно одна ошибка compiler.err.cant.resolve.location.args в строке getFirst(), символ getFirst у List; пустой stdout, нет class-файлов. Положительный api21 отличает ограничение API от общей неисправности сборки. |

## Как читать фактический вывод

Запустите verify.sh и найдите OBSERVED out21 arithmetic, mixed, viaBase, viaInterface, superApply, overloadObject, overloadString, create, fields, capture, lambda, divide, bootstrap. Например, для ручного просмотра из каталога примера (out должен быть новым):

```bash
out=$(mktemp -d)
trap 'rm -rf -- "$out"' EXIT
javac --release 21 -encoding UTF-8 -g -Xlint:all -Werror -classpath "$out" -d "$out" src/BytecodeProbe.java
javap -v -c -p -s "$out/BytecodeProbe.class"
javap -v -c -p -s "$out/BytecodeProbe\$Child.class"
javap -v -c -p -s "$out/BytecodeProbe\$Step.class"
java -cp "$out" BytecodeProbe
```

По отчёту роли 03 о локальном прогоне verify.sh на Debian OpenJDK 21.0.12.1 (build 21.0.12.1+1-1-deb13u1-Debian): арифметика 68,73; mixed 76; virtual/interface 69, super 68, overload 1,2; поля и lambda 74; divide 67,-1. В выбранном out21/BytecodeProbe.class, методе `divide:(I)I`, idiv имеет смещение 3, защищённый интервал [0,4), обработчик начинается со смещения 5 (astore_1); запись StackMapTable для обработчика содержит на стеке ArithmeticException. Это измерение конкретной сборки, не универсальная нумерация байткода. Другой допустимый перевод требует пересмотра observation oracle, а не изменения JVM или исходника ради фиктивного PASS.

Проверки не сравнивают целый dump, не фиксируют номера CP, смещения или synthetic-имена заранее. Сравнение debug-атрибутов относится к выбранным методам; отсутствие debug info не делает программу безопаснее или быстрее. Успешная команда javap не доказывает успешную верификацию или разрешение всех ссылок JVM; фактическое исполнение выбранных методов проверяется отдельно. Java17 runtime не запускался, preview и повреждённые class-файлы не создаются. Это standalone runner R3/N1/H0, без нового упражнения, потоков, ASM, benchmark или модуля Gradle.
