# CORE-INHERITANCE — запускаемый пример на Java 21

**Назначение:** один многофайловый пример, в котором один объект наследника используется через ссылку базового типа. Это не самостоятельное упражнение, новой системы сборки не требуется.

**Теория:** [Классы](../../../knowledge/01-java-core/classes.md), [доступ](../../../knowledge/01-java-core/access.md), [типы ссылок](../../../knowledge/01-java-core/types.md), [перегрузки](../../../knowledge/01-java-core/conversions.md), [параметры](../../../knowledge/01-java-core/parameters.md); [исследовательский план CORE-INHERITANCE](../../../docs/plans/CORE-INHERITANCE.md). Самостоятельная [статья CORE-INHERITANCE](../../../knowledge/01-java-core/inheritance.md) опубликована вместе с этим примером в `main`; [PR #43](https://github.com/Melchiorius/backend-interview-labs/pull/43), [PR #44](https://github.com/Melchiorius/backend-interview-labs/pull/44) и [Issue #39](https://github.com/Melchiorius/backend-interview-labs/issues/39) — исторические материалы интеграции.

## Участники и механизм

В [`base.Base`](src/base/Base.java) объявлены метод `describe(Object)`, статический `kind()`, поле `code = 67`, `final`-методы, `Number result()`, `read() throws IOException`, а также `private` и package-private методы. В [`client.Derived`](src/client/Derived.java) из другого пакета подкласс переопределяет `describe(Object)`, добавляет перегрузку `describe(String)`, скрывает `kind()` и поле `code` собственным значением `68`, уточняет результат до `Integer` и объявляет более узкое проверяемое исключение `FileNotFoundException`. В [`client.InheritanceDemo`](src/client/InheritanceDemo.java) переменные `Base ref` и `Derived derived` указывают **на один объект `Derived`**.

Для `ref.describe("67")` компилятор видит у статического типа `Base` метод `describe(Object)`, а при выполнении запускается его переопределение в объекте `Derived`. Результат — `derived:object`. Для `derived.describe("67")` компилятор видит дополнительную перегрузку `describe(String)` и выбирает её: `derived:string`. Приведение `((Base) this)` не отключает виртуальную диспетчеризацию, в отличие от специального вызова `super.describe(...)`. Статические методы и поля выбираются по статическому типу выражения, а не по фактическому классу объекта. Вызов static через переменную показан как ловушка, а не рекомендуемый стиль.

Приватный метод Base не переопределяется одноимённым методом Derived. Package-private метод Base в показанной прямой иерархии с Derived из другого пакета не переопределяется: это два отдельных объявления. В более длинной цепочке возможны override через промежуточный переопределяющий метод и возвращение в исходный пакет; см. § private и package-private в статье, [JLS §8.4.8.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.1) и [§8.4.8.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.2). Пример показывает допустимое сужение return Number → Integer и checked IOException → FileNotFoundException.

### Независимые объявления static и instance (B2b)

В [IndependentBase](src/base/IndependentBase.java) объявлены private static final privateStatic(), private final экземплярный privateInstance() и package-private static final foreignStatic(). В [IndependentDeclarationsDemo](src/client/IndependentDeclarationsDemo.java), прямом public подклассе из другого пакета, одноимённые методы имеют противоположные модификаторы static/instance. Родительская и дочерняя ссылки указывают на один объект. В первой строке private-final значения идут в порядке: родительская обёртка для private static (67), дочерний instance (68), родительская обёртка для private instance (67), дочерний static через имя подкласса (68). Private методы здесь не переопределяются и не скрываются. Final ограничивает действительное переопределение/скрытие, а не независимое объявление.

Вторая строка foreign_static сравнивает вызов родительской обёртки callForeignStatic() (67) и дочернего instance foreignStatic() (68): исходный package-private static final недоступен прямому подклассу из другого пакета. Это независимое объявление, не override/hide. Не распространяйте этот пример на транзитивное переопределение или другие ограничения объявления. См. JLS 21 [§8.4.8.1](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.1), [§8.4.8.2](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.2), [§8.4.8.3](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.8.3).

Это исполняемые контрасты к отдельным учебным фрагментам статьи, а не их буквальное копирование: runner объединяет оба случая в одной прямой иерархии; порядок private static → instance, затем private instance → static отличается от порядка в статье. InheritanceDemo вызывает IndependentDeclarationsDemo.verify() перед CHECK PASSED; добавлено шесть вызовов check к прежним шестнадцати: 22 check-вызова на успешном пути, не JUnit-тесты. `Base.frozenKind()` — вызов final static через объявляющий класс Base, а не проверка inherited access; уточнён только текст сообщения assertion, не предикат, число проверок или stdout. [Принятый B2b](https://github.com/Melchiorius/backend-interview-labs/pull/272#issuecomment-7155867310) сохраняет контраст 67:68:67:68 и foreign_static=67:68. Негативные BadStaticForInstance и BadInstanceForStatic остаются корректными: в них доступные методы родителя образуют запрещённый конфликт. Остальные десять отрицательных примеров также сохранены.

## Запуск из корня репозитория

Установить **JDK 21**, чтобы были доступны java и javac. Linux/macOS или Git Bash (Windows):

~~~sh
java -version
javac -version
bash examples/core/inheritance/verify.sh
~~~

Скрипт собирает рабочий пример, запускает client.InheritanceDemo и затем **по одному** проверяет 12 файлов из каталога negative/. Компилируемые классы и отдельные `stdout.log`/`stderr.log` отрицательных компиляций находятся в игнорируемом Git каталоге build/. Положительная трасса и сообщения об отказах выводятся в консоль; скрипт не сохраняет весь stdout в файл сам. Отрицательные файлы не входят в успешную компиляцию.

PowerShell — самостоятельный запуск положительного сценария:

~~~powershell
javac --release 21 -d examples/core/inheritance/build/classes -sourcepath examples/core/inheritance/src examples/core/inheritance/src/client/InheritanceDemo.java
java -cp examples/core/inheritance/build/classes client.InheritanceDemo
~~~

После положительной компиляции можно запустить отдельный отрицательный пример:

~~~powershell
javac --release 21 -cp examples/core/inheritance/build/classes -d examples/core/inheritance/build/negative examples/core/inheritance/negative/BadOverrideFinal.java
$LASTEXITCODE
~~~

Ожидается ненулевой exit code; убедитесь по сообщению компилятора, что запрещён именно override final-метода.

### Ожидаемый вывод

~~~text
Base reference + String argument: derived:object
Derived reference + String argument: derived:string
super vs cast: base:object / derived:object
static method: base:static / derived:static
field: 67 / 68 / 67
covariant + throws: 68 / derived:read
private/package: base:private / base:package
private-final=67:68:67:68
foreign_static=67:68
CHECK PASSED
~~~

Изолированный запуск только новых положительных контрастов (из корня, Linux/macOS/Git Bash):

~~~sh
mkdir -p examples/core/inheritance/build/standalone
javac --release 21 -XDrawDiagnostics -d examples/core/inheritance/build/standalone -sourcepath examples/core/inheritance/src examples/core/inheritance/src/client/IndependentDeclarationsDemo.java
java -cp examples/core/inheritance/build/standalone client.IndependentDeclarationsDemo
~~~

Ожидаются две новые строки private-final и foreign_static из вывода выше, без CHECK PASSED (это маркер общего InheritanceDemo).

## Преднамеренно некомпилируемые случаи

| Файл | Причина отказа |
|---|---|
| [BadExtendsFinal](negative/BadExtendsFinal.java) | Нельзя наследоваться от final String |
| [BadOverrideFinal](negative/BadOverrideFinal.java) | Нельзя переопределять final instance-метод |
| [BadHideFinalStatic](negative/BadHideFinalStatic.java) | Нельзя скрывать final static-метод |
| [BadStaticForInstance](negative/BadStaticForInstance.java) | static вместо inherited instance |
| [BadInstanceForStatic](negative/BadInstanceForStatic.java) | instance вместо inherited static |
| [BadOverrideOverload](negative/BadOverrideOverload.java) | @Override на новой перегрузке |
| [BadCovariantReturn](negative/BadCovariantReturn.java) | Object шире допустимого Number |
| [BadCheckedThrows](negative/BadCheckedThrows.java) | Объявлен более широкий checked Exception |
| [BadNarrowAccess](negative/BadNarrowAccess.java) | Снижение protected до package-private |
| [BadOverridePrivate](negative/BadOverridePrivate.java) | Чужой private-метод не override |
| [BadOverridePackage](negative/BadOverridePackage.java) | Чужой package-private из другого пакета не override |
| [BadReturnOnlyOverload](negative/BadReturnOnlyOverload.java) | По возвращаемому типу перегрузки нет |

Скрипт проверяет ненулевой exit code **и характерную причину ошибки** по английским диагностическим фрагментам OpenJDK 21. Точные строки диагностик javac — не гарантия JLS; на другой локали или компиляторе тестовый скрипт может потребовать адаптации. Ошибки сохраняются в build/negative/<имя>/stderr.log.

Для отдельной проверки категорий javac двух доступных конфликтов после общего runner:

~~~sh
javac --release 21 -XDrawDiagnostics -cp examples/core/inheritance/build/classes -d examples/core/inheritance/build/negative/BadStaticForInstance examples/core/inheritance/negative/BadStaticForInstance.java
javac --release 21 -XDrawDiagnostics -cp examples/core/inheritance/build/classes -d examples/core/inheritance/build/negative/BadInstanceForStatic examples/core/inheritance/negative/BadInstanceForStatic.java
~~~

На OpenJDK 21.0.12.1 фактически получены exit 1 и соответственно compiler.err.override.static / compiler.misc.cant.override и compiler.err.override.meth / compiler.misc.cant.override (static). Диагностики относятся к доступным методам Base, а не к недостающим зависимостям.

## Проверки и границы

В локальном тестовом дереве на OpenJDK/javac **21.0.12.1** действительно выполнено `bash examples/core/inheritance/verify.sh`: exit **0**, `CHECK PASSED`, 12 ожидаемых `EXPECTED REJECTION`, `ALL EXPECTED OUTCOMES OBSERVED`. Это историческое наблюдение. Отдельно [текущий опубликованный push CI #46509712379](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46509712379) на BASE `db40969f60290c83ffd8d563f95f57adeb785d6e`, job142169412925: success34/34, девять успешных строк + CHECK PASSED, 12 отказов с причинами, финальный marker. D-A06 02: [фактическое приложение 02 от 30.11.2026 UTC](https://github.com/Melchiorius/backend-interview-labs/issues/406#issuecomment-7292502610) — временные Probe/11 negatives (не этот runner) и точный локальный runner после изменения только сообщения N09; 18 исполняемых входов восстановлены по Git blobs/modes из коннектора, README получен удалённо, clean clone блокирован DNS. Exit0, stdout81 LF/4091 bytes SHA-256 `6d4304f3656dfe652b4a5572ac22cd870bddea5126d291fcf7618bcac65f2591`, внешний stderr пуст; все 12 причин независимо сверены, before/after inputs exact. Скрипт не выполняет strict lint/Werror/explicit encoding и не сравнивает положительный stdout с fixture: десять строк выше — документированный ожидаемый вывод, совпавший при отдельной сверке. Другие inline и временные отрицательные примеры не входят в эти 12. Исторический [G5 #43](https://github.com/Melchiorius/backend-interview-labs/pull/43#issuecomment-7030273603) — иной HEAD; отдельный [PR CI #46517992801](https://github.com/Melchiorius/backend-interview-labs/actions/runs/46517992801) на исходном HEAD `fdd1efdf3adf92e5eee70b3e99cc68eb4bed73a4`/testmerge `aacc24f4b3f26109482fe550828e83075ddeab4b`, job142198720453, success34/34, содержит полную 81-строчную inheritance трассу и 12 отказов с причинами (24 workflow-wide). Это исторический результат точного HEAD, не проверка последующих редакций. [независимый отчёт 03 #7292991093](https://github.com/Melchiorius/backend-interview-labs/pull/407#issuecomment-7292991093) — самостоятельный strict positive (8 файлов), 13 изолированных отрицательных компиляций, отдельно буквальные N04 цепочки (67:67) и runner на восстановленных 18 входах HEAD (exit0, stdout81 LF/4039 bytes, внешний stderr0). Результаты 02 и 03 не суммируются; различия raw stdout обусловлены путями. Подробности, хеши, границы сопоставления и NOT RUN — в [разделе независимой практики 03 статьи](../../../knowledge/01-java-core/inheritance.md#d-a06-независимая-практика-03). Obsidian/IntelliJ, локальные Gradle/JUnit/all-inline — **not run**. Успешная проверка нескольких фрагментов не доказывает всех правил JLS.

Порядок инициализации и опасный virtual call из конструктора разобраны в опубликованном [CORE-INIT](../../../knowledge/01-java-core/initialization.md); interface default-конфликты — [CORE-INTERFACES](../../../knowledge/01-java-core/interfaces.md), LSP и композиция — [CORE-COMPOSITION](../../../knowledge/01-java-core/composition.md). Специальные случаи @Override — [JLS §9.6.4.4](https://docs.oracle.com/javase/specs/jls/se21/html/jls-9.html#jls-9.6.4.4). Полный байткод, bridge/generics и JIT не включены.
