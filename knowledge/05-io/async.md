# IO-ASYNC — модели I/O, селекторы, асинхронные каналы и отмена в Java 21

Сервер ждёт запросы от множества клиентов. Пока клиент ещё не отправил все байты, серверу нужно либо ждать, либо сохранить состояние незавершённого запроса и заняться другой работой. Java предоставляет несколько способов выразить это ожидание. Выбор начинается не с названия библиотеки, а с двух вопросов: кто ждёт и кто отвечает за результат незавершённой операции?

Здесь рассматриваем контракты Java SE 21 и явно отмеченные особенности JDK 21. Используем [IO-BYTES](bytes.md) для правил чтения, [IO-FILES](files.md) для состояния ByteBuffer и владения, [IO-NET](network.md) для TCP, framing, connect и EOF, [IO-HTTP](http.md) для HTTP-клиента. Не повторяем эти темы целиком. Аналитические фрагменты предполагают необходимые импорты и обработку checked exceptions; сами по себе они не являются выполненными экспериментами.

## S1. Что означает асинхронное I/O

### I01. Время возврата вызова и способ получения результата

Различим три независимых характеристики.

- Блокирующий вызов может ждать внутри себя, пока не выполнено условие возврата. Неблокирующий I/O-вызов пробует продвинуть операцию без ожидания готовности I/O, возвращая фактический результат, в том числе нулевой.
- При синхронном способе получения результата конкретная попытка чтения возвращает число байтов или ошибку непосредственно. При асинхронном способе вызов инициирует операцию, а её результат доступен отдельно через Future или CompletionHandler. Он может быть доступен уже к моменту возврата инициирующего вызова.
- Конкурентность — несколько незавершённых задач, между которыми распределяется выполнение. Параллельность — фактическое одновременное выполнение. Один поток может обслуживать много соединений конкурентно, не выполняя их Java-обработчики параллельно.

Предположим, принимающая сторона ждёт три байта 67, 68, 69, но они пока не пришли. В таблице — условные моменты A, B и C, а не наблюдение времени или границ TCP-сегментов.

| Модель | A: начало | B: данных ещё нет | C: поступили данные |
|---|---|---|---|
| Blocking read | Вызвать read | Вызывающий ждёт внутри read | Возвращается фактический count |
| Nonblocking + selector | Попытка read | Возвращается 0; владелец сохраняет состояние и может ждать готовности нескольких каналов через select | Новая попытка read даёт фактический count |
| Completion API | Инициировать read | Возвращён Future или зарегистрирован handler; результат ещё не готов | Future даёт count или handler получает результат/ошибку |

Даже в C могут быть получены только один или два байта. Ни готовность, ни завершение одной операции не означают, что получено всё сообщение. Сам Selector.select() может блокироваться: это ожидание множества потенциальных операций, а не превращение каждого зарегистрированного read в блокирующий.

Другой вариант — обернуть обычное блокирующее чтение в задачу:

```java
CompletableFuture<Integer> pending = CompletableFuture.supplyAsync(() -> {
    try {
        return blockingInput.read();
    } catch (IOException e) {
        throw new CompletionException(e);
    }
}, executor);
```

Здесь blockingInput принадлежит внешнему владельцу; он должен оставаться доступен до фактического завершения задачи, а executor имеет отдельный lifecycle. При обычном исполнении в worker этот worker может ждать внутри read. Если executor исполняет задачу в caller, даже возврат supplyAsync может задержаться. Асинхронный интерфейс задачи не меняет контракт InputStream. pending.get() снова способен блокировать ожидающий поток; cancel обычного CF сам по себе не закрывает поток I/O. Не выводим из названия Future способ реализации I/O или отсутствие потоков. [CON-FUTURE](../03-concurrency/futures.md) и [CON-EXEC](../03-concurrency/executors.md) разбирают публикацию результата и выбор исполнителя.

Источники: [SelectableChannel SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/SelectableChannel.html) Blocking mode; [AsynchronousChannel SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/AsynchronousChannel.html); [CompletableFuture SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/CompletableFuture.html) class/supplyAsync/cancel.

### I02. Модель выполнения и семейства каналов

Если обработчик последовательно читает запрос, вычисляет ответ и пишет его, блокирующая программа обычно проще: состояние частично находится в стеке. Platform thread на соединение может занимать системный поток во время ожидания. Virtual thread позволяет сохранить последовательный стиль без обязательного удержания carrier при многих блокирующих I/O-операциях. Однако в JDK 21 виртуальный поток может быть pinned при блокировке внутри synchronized или native/foreign вызова; возможны и другие операции, которые не освобождают carrier. Это версионные особенности, не универсальная характеристика всех JDK. Virtual thread не делает read неблокирующим для самого вызывающего виртуального потока и не отменяет лимиты соединений, памяти и внешнего сервиса.

| Выбор | Где живёт незавершённое состояние | На что смотреть |
|---|---|---|
| Blocking, platform/virtual thread | Стек обработчика и его ресурсы | Сколько ожиданий, как завершить/закрыть обработчик, лимиты внешних ресурсов |
| Selector | Объект состояния соединения и интересы ключа | Владелец цикла, частичные передачи, ограниченная работа на событие |
| Completion API | Outstanding operation, её буфер, Future/handler | Публикация результата, владение до completion, закрытие группы и каналов |

Пример выбора: последовательный HTTP-клиент в сервисе с виртуальными потоками может не нуждаться в собственном Selector; шлюз с уже существующим неблокирующим циклом не должен выполнять блокирующее чтение в этом цикле. Completion API удобно, когда дальнейшее действие связано с результатом операции, а не с очередной попыткой I/O. Это варианты архитектуры, не ранжирование throughput. См. [CON-VIRTUAL](../03-concurrency/virtual-threads.md), ``1, 3–5, и [JDK 21 Virtual Threads](https://docs.oracle.com/en/java/javase/21/core/virtual-threads.html) Scheduling/Pinned Virtual Threads.

NIO — семейство API, не синоним async:

| Тип | Что поддерживает |
|---|---|
| FileChannel | Файловые операции, в том числе позиционные; не SelectableChannel |
| SocketChannel / ServerSocketChannel | Блокирующий или неблокирующий режим и регистрация в Selector |
| AsynchronousSocketChannel / AsynchronousServerSocketChannel | Асинхронное начало и отдельный результат; не SelectableChannel |
| AsynchronousFileChannel | Асинхронные позиционные операции файла; не общий selector loop |

Аналитический контраст типов: при переменных `FileChannel file`, `AsynchronousSocketChannel async`, `SocketChannel socket` вызовы file.register(selector, OP_READ) и async.configureBlocking(false) не разрешаются по API этих классов; socket.configureBlocking(false) и socket.register(selector, OP_READ) доступны при выполнении предусловий. Это вывод по сигнатурам, не выполненная компиляторная проверка. У каждого семейства свои способы ожидания и закрытия; наличие java.nio в имени не говорит, использует ли реализация определённый системный механизм.

Источники: [java.nio.channels SE21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/package-summary.html), [FileChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileChannel.html), [AsynchronousFileChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/AsynchronousFileChannel.html).

## S2. Selector: регистрация, выбор и жизненный цикл

### I03. Что такое SelectionKey

SelectionKey — объект регистрации конкретного SelectableChannel в конкретном Selector. Один канал может иметь регистрации в разных селекторах, но не несколько независимых ключей в одном селекторе. Новый selectable channel находится в блокирующем режиме. Для регистрации сначала configureBlocking(false), затем register с допустимым набором операций. Маска интересов должна быть подмножеством validOps(): например, у ServerSocketChannel допустим OP_ACCEPT, а у SocketChannel — OP_CONNECT/OP_READ/OP_WRITE. Нуль означает пустой набор интересов, а не отмену ключа.

```java
try (Selector selector = Selector.open();
     ServerSocketChannel listener = ServerSocketChannel.open()) {
    // Пока listener блокирующий:
    // listener.register(selector, SelectionKey.OP_ACCEPT)
    // -> IllegalBlockingModeException.
    listener.configureBlocking(false);
    Object first = new Object();
    SelectionKey k = listener.register(selector, SelectionKey.OP_ACCEPT, first);
    Object second = new Object();
    SelectionKey same = listener.register(selector, 0, second);
    // same == k, interestOps() == 0, attachment() == second
    // при открытом selector и действительной регистрации.
}
```

Пример регистрации не требует соединения и не вызывает accept; перед accept требуется bind. Неподдерживаемый бит отвергается IllegalArgumentException. Повторный register с существующим действительным ключом меняет interests и attachment (в том числе null отсоединяет старый объект), не создаёт ещё одну регистрацию. Закрытый канал/селектор и уже отменённый, но ещё не удалённый ключ имеют свои отказы. У register также есть условие совместимости провайдера.

На следующей схеме канал и селектор открыты до перехода close, блоки обозначают состояние одной регистрации, стрелки — действия владельца. Отмена не закрывает канал. Синий блок означает завершённое удаление регистрации, а не завершение сетевого обмена.

```mermaid
flowchart TD
    U["Канал не зарегистрирован"]
    V["Ключ действителен"]
    X["Ключ недействителен; удаление ожидается"]
    D["Регистрация удалена"]
    U -->|register| V
    V -->|register повторно| V
    V -->|cancel или close channel| X
    X -->|следующий select| D
    V -->|close selector| D
    X -->|close selector| D
    D -->|register открытого канала в открытом selector| V
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d,font-size:13px;
    classDef waiting fill:#fef3c7,stroke:#b45309,color:#78350f,font-size:13px;
    classDef release fill:#dbeafe,stroke:#2563eb,color:#1e3a8a,font-size:13px;
    class U initial;
    class V active;
    class X waiting;
    class D release;
```

После cancel isValid становится false, но keyFor(selector) и isRegistered ещё могут отражать регистрацию. Следующая операция выбора обработает отмену; затем можно повторно зарегистрировать открытый неблокирующий канал и получить новый ключ. Попытка register до удаления отменённого ключа приводит к CancelledKeyException. Закрытие канала отменяет его ключи, закрытие selector удаляет регистрации и делает ключи недействительными без ожидания следующего select. После закрытия selector сами каналы могут оставаться открытыми. Не переводим канал в blocking mode, пока он зарегистрирован с действительным ключом; в собственном коде сначала дожидаемся deregistration, не полагаемся на промежуточную фазу отмены. isRegistered проверяет наличие регистраций, не их пригодность к работе.

Каналы и ключи имеют оговорённую потокобезопасность, но register/configureBlocking синхронизируются, могут ожидать освобождения соответствующих блокировок и не являются wait-free операциями. Одновременная смена режима/владения требует координации. Attachment — ссылка, не механизм синхронизации произвольных полей объекта.

Контракты: [SelectableChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/SelectableChannel.html) register/keyFor/isRegistered/configureBlocking/blockingLock; [SelectionKey](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/SelectionKey.html) cancel/isValid/attach/interestOps; [ServerSocketChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/ServerSocketChannel.html) validOps.

### I04. Три множества и два набора битов

У Selector есть три разных множества, а у каждого ключа — interest set и ready set. Не смешиваем очередь работы приложения с этими множествами.

| Множество | Назначение | Как меняется |
|---|---|---|
| keys() | Все текущие регистрации, в том числе ещё не удалённые отменённые | register и deregistration; напрямую менять нельзя |
| selectedKeys() | Ключи, отмеченные готовыми при обычных операциях выбора | select добавляет/обновляет; потребитель удаляет через remove/iterator.remove/clear; добавление запрещено |
| cancelled-key set | Отменённые регистрации, ожидающие deregistration | cancel/close, обработка при selection; публичного доступа нет |

При обычном select(), select(long), selectNow() сначала обрабатываются отменённые ключи, затем проверяется готовность для interests на начало этапа выбора; в конце обрабатываются отмены, поступившие во время проверки готовности. Если ключ впервые добавляется в selected set на этом выборе, ready set заменяется полученными битами. Если он уже в selected set, новые биты объединяются с прежними через OR. Если все интересы пусты, наборы готовности и selected set на этапе проверки готовности не обновляются. Наличие ключа в set не означает, что он valid или канал открыт.

Рассмотрим условную трассу одного открытого соединения с интересом READ|WRITE. Она показывает правило объединения, а не гарантированную последовательность готовности:

| Действие | selected membership | ready set |
|---|---|---|
| Сначала ключ не selected | Нет | Старая информация не используется |
| Первый select отметил READ | Да | READ |
| Ключ оставили в set; следующий выбор отметил WRITE | Да | READ OR WRITE |
| Владелец убрал ключ iterator.remove() | Нет | Не считаем поле автоматически обнулённым |
| Следующий выбор добавил ключ с WRITE | Да | WRITE, без старого READ |

Обычный select возвращает число ключей, у которых обновлён ready set в данной операции выбора, а не размер накопленного selected set. Поэтому select с результатом 0 не доказывает, что в selectedKeys() нет прежней работы. И наоборот, готовый ключ не гарантирует, что следующий вызов перенесёт байты. Изменение interestOps не очищает старый selected membership/ready set. Проверяем состояние и текущие интересы перед действием.

У overloads select(Consumer), select(Consumer,long), selectNow(Consumer) другая модель потребления: они не добавляют ключи в selected set, устанавливают актуальный ready set перед action, а для одного ключа action может быть вызван несколько раз в одном выборе с непересекающимися наборами готовых операций. Default implementation этих overloads описана отдельно (через обычные операции выбора и обработку set), нельзя переносить на них предположение об одном callback на ключ или поведение выбранного пользовательского iterator. Не смешиваем эти два стиля в одном owner loop. Action выполняется в контексте вызова выбора с предусмотренной синхронизацией, не делаем из него рекурсивный select или долгий блокирующий обработчик. Для учебного R01 используем только обычные overloads.

Контракты: [Selector](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/Selector.html) Selection/Concurrency/keys/selectedKeys/select overloads; [SelectionKey](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/SelectionKey.html) readyOps/interestOps/validOps.

### I05. Ожидание готовности и пробуждение

| Вызов | Контракт ожидания |
|---|---|
| select() | Может ждать до готовности, wakeup, interrupt или close |
| select(long millis) | Может ждать до события либо положительного timeout; 0 означает неограниченное ожидание, отрицательное значение недопустимо |
| selectNow() | Проверка без блокирующего ожидания готовности |
| wakeup() | Если selection ожидает — заставляет её вернуться; иначе влияет на следующую блокирующую selection (если эффект не потреблён selectNow) |

Несколько wakeup между двумя последовательными selection не накапливают очередь сигналов; они имеют эффект одного вызова. wakeup не обещает готового канала, не закрывает его, не переносит байты и не является контрактом публикации состояния произвольного объекта между потоками. Если после wakeup вызвать selectNow, его эффект для следующего blocking select может быть снят. Поэтому при внешней команде сначала безопасно публикуем её, потом пробуждаем селектор; цикл проверяет очередь, а не считает вызовы wakeup (I08).

При interrupt потока, ожидающего в selector, тот возвращается из selection аналогично wakeup, interrupt status установлен. Это не ClosedByInterruptException для самой selection и не закрытие зарегистрированных каналов. При interrupt потока, блокированного в I/O на InterruptibleChannel, другой контракт: закрытие канала, ClosedByInterruptException и установленный interrupt status. Закрытие канала другим потоком при блокирующем I/O — AsynchronousCloseException. Сравнение относится к этим API и конкретным условиям, не к произвольной реализации InputStream. close selector разблокирует выбор, инвалидирует ключи и освобождает ресурсы регистрации; владелец отдельно закрывает каналы. При повторном select с установленным interrupt status можно снова получить немедленный возврат, поэтому владелец должен обработать сигнал, а не бесконечно повторять ожидание.

Для конечного учебного обмена нужен общий бюджет фазы, а не одинаковый timeout каждого select. Предположим, start = System.nanoTime(), budget = 8_000_000_000L. В ограниченном интервале (меньше 2^63 ns) вычисляем elapsed разностью отсчётов, если elapsed < 0 либо elapsed >= budget — отказ. Иначе remaining = budget - elapsed. Переводим остаток в миллисекунды округлением вверх, не округляем положительный остаток меньше миллисекунды до нуля:

```java
long millis = remaining / 1_000_000L;
if (remaining % 1_000_000L != 0) {
    millis++;
}
selector.select(millis); // remaining > 0
// Затем снова проверяем общий бюджет и обрабатываем фактический set.
```

Для выбранных восьми секунд диапазон безопасен. Для произвольной длительности проверяем единицы/переполнение; подробности монотонного бюджета — [IO-NET](network.md), I09. Округление, scheduler и системные вызовы исключают обещание real-time deadline. Нет измерений точности таймера. Источники: [Selector](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/Selector.html) select(long)/selectNow/wakeup/close; [InterruptibleChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/InterruptibleChannel.html); [System.nanoTime](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/System.html#nanoTime()).

## S3. Владелец цикла и состояние соединения

### I06. Начало соединения — отдельное состояние

У listener готовность OP_ACCEPT может означать наличие соединения или ошибку. Неблокирующий accept может вернуть null. Если вернулся SocketChannel, он находится в blocking mode независимо от режима listener; сначала передаём его во владение (чтобы закрыть при отказе настройки), затем configureBlocking(false), регистрируем с собственным состоянием.

Клиентский SocketChannel.connect в неблокирующем режиме может вернуть true (соединён) или false (начато установление). Только во второй ветке ожидаем OP_CONNECT. finishConnect может вернуть false снова; OP_CONNECT также может сообщать о завершившейся ошибкой попытке. При checked exception установления соединения канал закрывается согласно API, не используем его как успешно соединённый. Ошибки предусловий не равнозначны такому переходу. Схема показывает две ветки результата, а не требование наблюдать обе на loopback:

```mermaid
flowchart TD
    C["Открытый client: connect"]
    P["Pending; OP_CONNECT"]
    F["finishConnect"]
    E["Connected; интерес по состоянию обмена"]
    X["Ошибка; cleanup"]
    C -->|true| E
    C -->|false| P
    P -->|connectable| F
    F -->|false| P
    F -->|true| E
    C -->|I/O failure| X
    F -->|I/O failure| X
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d,font-size:13px;
    classDef waiting fill:#fef3c7,stroke:#b45309,color:#78350f,font-size:13px;
    class C initial;
    class P,F waiting;
    class E active;
```

После подтверждения connect меняем интересы: больше не нужно OP_CONNECT, добавляем READ или WRITE согласно состоянию протокола. isConnected проверяет состояние канала, не бизнес-готовность peer. Не вызываем read/write до соединения. Контракты [SocketChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/SocketChannel.html) connect/finishConnect и [ServerSocketChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/ServerSocketChannel.html) accept; базовый TCP и endpoint ownership — [IO-NET](network.md), I03/I10.

### I07. Почему ключу нужен объект состояния

У нескольких клиентов могут быть разные незавершённые входы и выходы. Attachment хранит, например, входной буфер, ожидаемую длину кадра, текущий выходной буфер и состояние направления (ожидаем заголовок/тело, читаем, отправляем, EOF). Это не один общий mutable буфер для всех клиентов. Правила framing уже разобраны в [IO-NET](network.md), I05–07/I11.

Положительный read/write возвращает фактическое количество перенесённых байтов; position продвигается ровно на это число при корректном использовании буфера. read = 0 не означает EOF (например, сейчас нет данных или нет remaining), read = -1 означает конец входа. Ready READ может сигнализировать также конец, удалённое завершение направления или ошибку. Ready WRITE означает возможность попытки записи, не полный drain. Для nonblocking I/O нулевой результат — основание сохранить состояние и вернуться к ожиданию готовности, а не повторять тот же вызов в tight loop. Буфер без remaining не даёт полезной проверки EOF.

Условная трасса кадра с двумя байтами заголовка и тремя байтами тела. Пусть capacity = 6, два байта заголовка уже содержат известную длину 3. Политика: потребить целый кадр только когда доступны все пять байтов. В этой таблице данные/числа — аналитически выбранные результаты, не TCP-наблюдение:

| Результат read | После flip | Действие |
|---|---|---|
| 2 байта заголовка | position=0, limit=2 | Тело ещё неполное; compact сохраняет 2 байта |
| 0 | Нет новых байтов | Сохраняем заполненный диапазон, возвращаемся к selection |
| 2 байта тела | После пополнения/flip: p=0,l=4 | Неполный кадр; compact оставляет 4 |
| 1 байт | p=0,l=5 | Потребляем ровно 5, clear только после полного потребления |
| -1 при неполном кадре (альтернатива) | Сохранилась часть | Ошибка протокола, не выдаём частичный кадр |

В строке с нулевым результатом не выполняем лишний flip/clear, оставляем буфер в режиме пополнения после предыдущего compact. После EOF на границе кадра закрываем вход по протоколу; после EOF внутри кадра фиксируем truncation. Если выбран другой parser с уже потреблённым заголовком, сохраняем ожидаемую длину отдельно. Проверка длины и ограничение ёмкости обязательны; детали ByteBuffer в [IO-FILES](files.md), I07–10.

Выходной буфер на 3 байта [67,68,69] готов к write (position=0, limit=3). Условные результаты write 1, 0, 2:

| Результат | position/limit | OP_WRITE |
|---|---|---|
| До записи | 0/3 | Включён (есть pending output) |
| 1 | 1/3 | Остаётся включён |
| 0 | 1/3 | Остаётся включён; возвращаемся к selection |
| 2 | 3/3 | Снимаем, если больше нет ожидающего вывода |

После частичной записи нельзя вызвать clear и заполнить буфер новым ответом, пока прежний диапазон не передан или не отвергнут по политике соединения. Если нет pending output, постоянный OP_WRITE может заставить selector многократно возвращаться без полезной работы. Если input EOF и больше не читаем, снимаем OP_READ. При необходимости half-close только после полного drain; закрытие ресурса не подменяет проверку результата write. В рамках R01 нет очереди произвольных кадров, только конечные буферы.

### I08. Цикл владельца: обрабатывать событие, а не угадывать будущее

Минимальный порядок обработки обычного Selector: получить команды владельцу, выполнить select, обработать выбранные ключи и повторить. Для каждого ключа убираем его из selected set перед обработкой. Проверяем валидность и состояние перед каждым действием; несколько битов могут быть готовы одновременно. Нельзя считать, что else-if по READ/WRITE всегда обрабатывает всё нужное, или применить старый бит к новой фазе обмена.

Аналитический каркас (dispatch принимает только нужные для текущего состояния действия, владелец обрабатывает исключения и закрывает соответствующий ресурс; это не standalone event loop):

```java
Iterator<SelectionKey> it = selector.selectedKeys().iterator();
while (it.hasNext()) {
    SelectionKey key = it.next();
    it.remove();
    if (!key.isValid()) {
        continue;
    }
    int ready = key.readyOps();
    for (int bit : new int[] {SelectionKey.OP_ACCEPT,
            SelectionKey.OP_CONNECT, SelectionKey.OP_READ, SelectionKey.OP_WRITE}) {
        if (!key.isValid()) {
            break;
        }
        if ((ready & key.interestOps() & bit) != 0
                && stateAllows(key, bit)) {
            dispatchOneBoundedAction(key, bit);
        }
    }
}
```

В этом каркасе stateAllows относится к состоянию приложения (например, connected и output remaining > 0), а dispatch обрабатывает actual result/ошибку, не обещание ready mask. Новый ключ, зарегистрированный внутри dispatch, рассматривается при последующей selection. Если действие изменило фазу, повторно оцениваем состояние и interest; используем исходную подсказку только для ещё допустимого действия. Инициация write после read не требует, чтобы в старом ready set уже присутствовал WRITE: устанавливаем interest и ждём следующей возможности. Блокировки, закрытие и исключения из dispatch не должны оставлять ресурс незарегистрированным у владельца.

В общем сервере другие потоки могут захотеть добавить выходной ответ или остановить цикл. Не передаём им право напрямую менять буферы, attachments или selected set. Пусть команды размещаются в потокобезопасной очереди, stop — часть явно публикуемой команды или согласованный флаг. Сначала producer публикует неизменяемые данные команды, затем wakeup; consumer — единственный owner selector. Стрелки схемы показывают порядок публикации/применения и сигнал, а не точное планирование потоков.

```mermaid
flowchart TD
    P["Producer: подготовить immutable команду"]
    Q["Потокобезопасная очередь: publish"]
    W["selector.wakeup()"]
    O["Owner: извлечь и применить"]
    S["select / обработать готовые ключи"]
    P --> Q --> W
    Q --> O
    W -.-> S
    O --> S --> O
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d,font-size:13px;
    classDef waiting fill:#fef3c7,stroke:#b45309,color:#78350f,font-size:13px;
    class P initial;
    class Q,W,O active;
    class S waiting;
```

Owner дренирует доступные команды с конечным лимитом работы, проверяет stop и наличие оставшихся команд перед ожиданием, после возвращения снова проверяет их. Если очередь ещё содержит работу, нельзя уйти в неопределённое blocking select только потому, что прежний wakeup уже потреблён. Если команда поступила между проверкой и select, публикация перед wakeup позволяет обработать её после пробуждения. Сам wakeup не публикует несинхронизированные поля; например, ConcurrentLinkedQueue обеспечивает memory consistency для элемента очереди. Нужен также согласованный lifecycle при прекращении приёма команд, чтобы producer не посылал их уже закрытому owner. Это аналитическая модель, не реализация многопоточного протокола shutdown.

Java SE21 Selector и key set допускают конкурентный доступ в рамках API, selected-key и cancelled-key sets не потокобезопасны для такого доступа. Изменения interest во время selection действуют на следующий выбор, не на уже начатый. Регистрация, отмена и смена режима имеют собственные условия синхронизации; один владелец значительно упрощает протокол. Nonblocking I/O не обещает отсутствие любых JVM locks или ожидания при конфигурировании.

Owner не выполняет долгий блокирующий Future.get, запрос к БД или CPU-обработку в dispatch: иначе задерживаются все соединения этого цикла. Конечный work quantum, сохранение состояния и возврат к выбору ограничивают работу на событие, но не гарантируют справедливость планирования или throughput. Повторный ready без прогресса требует оценки состояния: убрать ошибочный интерес, сохранить pending и вернуться к selection; для конечного примера ограничиваем число итераций и прекращаем с диагностикой при исчерпании бюджета. Не вставляем sleep или бесконечный selectNow polling. Закрываем каждый принадлежащий канал при ошибке/завершении независимо от закрытия selector; ошибка одного close не должна отменять остальные попытки. См. [CORE-RESOURCES](../01-java-core/resources.md) и [CON-FAILURES](../03-concurrency/failures.md).

Контракты: [Selector](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/Selector.html) Concurrency/Selection, [ConcurrentLinkedQueue](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ConcurrentLinkedQueue.html) memory consistency; [SelectionKey](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/SelectionKey.html).

## S4. Completion API: результат уже инициированной операции

### I09. Future, CompletionHandler и незавершённые операции

У AsynchronousSocketChannel.connect нет finishConnect: Future<Void> или callback сообщает исход уже начатой операции. У AsynchronousServerSocketChannel.accept Future или callback сообщает новый соединённый канал. Read/write аналогично возвращают Future<Integer> или принимают CompletionHandler<Integer,A>; count и EOF — фактический результат, а не предложение выполнить read потом. Успех connect имеет результат Void (null), не Boolean. Проверять доступность результата через getRemoteAddress можно после успешного connect, не заменяя им обработку ошибки connect.

Attachment CompletionHandler — контекст данной операции, переданный при инициировании; это не SelectionKey и не глобальное состояние канала. completed(result, attachment) получает успешный результат, failed(cause, attachment) — причину неуспеха. Некоторые нарушения предусловий обнаруживаются синхронно при инициировании (например, NotYetConnectedException или ReadPendingException), и тогда нельзя ждать callback как от успешно запущенной операции.

Socket допускает одну outstanding read и одну outstanding write одновременно. Второй read до completion первого даёт ReadPendingException; второй write — WritePendingException. Listener допускает один outstanding accept, повторное инициирование даёт AcceptPendingException. Это ограничения незавершённых операций, а не запрет использовать канал из нескольких потоков; потокобезопасность канала не распространяется на буферы. Повторный connect при pending также не создаёт вторую независимую попытку. Канал без установленного соединения нельзя использовать для обычного read/write.

Аналитически пусть собственный listener уже bound, peer ещё не инициировал connect. Начинаем Future accept, затем (пока он действительно outstanding) второй accept должен быть отвергнут. После реального подключения первый Future даёт новый канал. Аналогично начинаем read в непустой буфер, пока peer ничего не отправил и не завершил output; второй read с отдельным непустым буфером должен быть отвергнут, первый остаётся пригодным завершиться после отправки. В R01 причинный порядок обеспечивает отсутствие собственного peer/data до negative control; любое постороннее завершение/ошибка — FAIL, а не доказательство исключения. Не проверяем WritePendingException попыткой выиграть гонку двух быстрых write.

Владелец передаёт ByteBuffer операции до её завершения. Пока операция outstanding, не читать его position/limit/содержимое и не менять их; нельзя обходить это через duplicate/slice/array/read-only alias общего хранилища. Даже отдельный поток, выполняющий read-only доступ, может наблюдать промежуточное состояние. Для concurrent read и write нужны независимые области памяти и правила передачи владения. Перед началом можно сохранить p0, после успешного Future.get проверить p1-p0 == n. Для callback выполняем проверку после безопасной публикации результата, и handler после неё больше не касается буфера.

| Условный read, capacity 4 | До начала | После completion |
|---|---|---|
| Первая операция возвращает 2 | p=0,l=4 | p=2,l=4; сохранены два байта |
| Вторая операция возвращает 1 | p=2,l=4 | p=3,l=4 |
| После shutdownOutput peer следующая возвращает -1 | p=3,l=4 | p=3,l=4; EOF |

В этой трассе до каждого read есть remaining, все числа — аналитические. Для write после результата n > 0 сохраняем position и инициируем следующую операцию только после завершения предыдущей, пока есть remaining. Для socket read/write с пустым диапазоном нулевой результат не проверяет EOF. При нулевом прогрессе с непустым диапазоном не строим бесконечную цепочку немедленных повторов; для учебного finite probe это неожиданный отказ по политике прогресса, а не универсальная ошибка всех асинхронных API. Операция может завершиться сразу, поэтому не рассчитываем, что Future.isDone первоначально false во всех сценариях.

Контракты: [AsynchronousChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/AsynchronousChannel.html), [AsynchronousSocketChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/AsynchronousSocketChannel.html) connect/read/write/shutdownOutput, [AsynchronousServerSocketChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/AsynchronousServerSocketChannel.html) accept, [CompletionHandler](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/CompletionHandler.html), [Buffer](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/Buffer.html).

### I10. Группа, исполнение callback и асинхронный файл

AsynchronousChannelGroup объединяет асинхронные сетевые каналы и ресурсы для обработки I/O и доставки completion. При открытии socket/server без указанной группы (или с null) используется default group. Для собственной работы можно создать group через withFixedThreadPool(2, factory), открыть оба канала с ней; принятый канал относится к той же группе. Пул принадлежит группе, завершение группы приводит к завершению её пула, а не наоборот. Не закрываем общий default group как будто это наш ресурс. У default group свои system properties и daemon threads по умолчанию, не выводим из них точный размер/число потоков.

Completion handlers сетевых каналов выполняются на pooled threads соответствующей группы. Если инициирующий поток сам из этой группы и операция завершилась сразу, callback может быть вызван непосредственно до возврата инициирующего вызова (реализация может ограничить глубину). Для успешного немедленного accept это прямое выполнение инициирующим потоком специально запрещено. Поэтому нельзя предполагать, что любой callback обязательно отложен или запущен в новом потоке. И наоборот, начало операции из main не означает, что callback будет выполняться в main.

Представим group из двух workers: оба handler начали новое I/O и блокирующим get ждут callback, который тоже должен быть доставлен через эти два worker. Если результат зависит от освобождения хотя бы одного из них, возникнет замкнутая зависимость. В частности, bridge, завершаемый handler этой же группы, не должен ожидаться внутри handler. Даже потенциальный inline вызов не гарантирует выхода из цикла. Не удерживаем блокировки при старте операции, если callback может войти в тот же объект; короткий handler публикует результат и возвращается. Дальнейшую долгую обработку организуем через отдельную согласованную политику executor, не предполагаем, что thenApply всегда запускается вне group. См. [CON-FAILURES](../03-concurrency/failures.md), `4.

Группа не AutoCloseable. Владелец закрывает известные каналы, инициирует shutdown и ждёт termination с конечным бюджетом. Следующая схема показывает ordinary lifecycle: жёлтый — ожидание, синий — подтверждённое завершение, стрелки — переходы по результату. Shutdown не означает немедленную остановку.

```mermaid
flowchart TD
    A["Группа принимает каналы"]
    S["shutdown; новые каналы отвергаются"]
    W["Каналы закрыты, handlers заканчиваются, ресурсы освобождаются"]
    T["awaitTermination == true; isTerminated"]
    X["Бюджет истёк / ошибка: FAIL"]
    N["shutdownNow: close открытых каналов"]
    A --> S --> W
    A -->|failure cleanup| N
    N --> W
    W -->|подтверждено| T
    W -->|не подтверждено| X
    classDef initial fill:#e2e8f0,stroke:#64748b,color:#1e293b,font-size:13px;
    classDef active fill:#dcfce7,stroke:#15803d,color:#14532d,font-size:13px;
    classDef waiting fill:#fef3c7,stroke:#b45309,color:#78350f,font-size:13px;
    classDef release fill:#dbeafe,stroke:#2563eb,color:#1e3a8a,font-size:13px;
    class A initial;
    class S,N active;
    class W waiting;
    class T release;
```

shutdown помечает группу, запрещая создание новых связанных каналов. isShutdown не означает isTerminated: нужны закрытие каналов, завершение активных completion handlers и освобождение ресурсов. shutdownNow дополнительно закрывает открытые каналы группы, но не пытается прерывать выполняющиеся handlers. Вызов shutdownNow может сам ждать другого shutdownNow. Если listener принимает новое соединение уже после shutdown группы, новый канал закрывается, accept завершается IOException с причиной ShutdownChannelGroupException. После termination попытка open(group) отвергается ShutdownChannelGroupException. Для уже начатого accept не следует предполагать, что один лишь shutdown гарантирует немедленный failure. awaitTermination возвращает false при истечении времени; zero/negative означает не ждать (не путать с select(0)). Не подменяем actual termination фактом вызова метода.

Асинхронный файл — другая ветвь API. AsynchronousFileChannel не имеет текущего файлового cursor: позиция указывается при каждом read/write. Например, для известного файла длины не менее четырёх байтов два неперекрывающихся чтения в независимые буферы:

```java
ByteBuffer a = ByteBuffer.allocate(2);
ByteBuffer b = ByteBuffer.allocate(2);
Future<Integer> left = file.read(a, 0);
Future<Integer> right = file.read(b, 2);
// Не трогаем a/b до соответствующего completion.
// Результаты проверяем отдельно; при частичном read
// продолжаем с нужного file offset и оставшегося buffer range.
```

Этот фрагмент предполагает открытый file и владельца, который при ошибке организует close и cleanup; точный порядок completion не обещан. Несколько outstanding file read/write допустимы, но порядок исполнения и callback не специфицирован. Если запись перекрывается с другой записью, нельзя получить предсказуемый результат только порядком инициирования; если два независимых offset используют алиасы одного буфера, нарушено владение. Успех write не является доказательством crash durability; force и его границы — [IO-FILES](files.md), I12. Никакого локального файла здесь не открывали.

При open(path, options, executor, attrs) AsynchronousFileChannel использует указанный ExecutorService или системно-зависимый default pool, не API присоединения к сетевой group. Provider пути может не поддерживать asynchronous file channel. Callback вызывается в ассоциированном пуле, в том числе потенциально inline при немедленном completion на его worker. Контракт open требует внимания к конфигурации executor: как минимум он должен поддерживать неограниченную рабочую очередь и не исполнять задачи на вызывающем execute потоке. Поэтому не подставляем автоматически bounded queue + CallerRunsPolicy или пул сетевой группы. Это ограничение внутреннего executor API, не рекомендация неограниченного допуска прикладных операций. Прикладные бюджеты устанавливают отдельно. Закрываем file channel до shutdown принадлежащего нам executor: прекращение executor при открытом канале даёт unspecified behavior. Затем владелец executor выполняет bounded await и проверяет termination; общий default pool не наш ресурс.

Источники: [AsynchronousChannelGroup](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/AsynchronousChannelGroup.html) Threading/Shutdown and Termination/withFixedThreadPool/withThreadPool/shutdownNow/awaitTermination; [AsynchronousServerSocketChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/AsynchronousServerSocketChannel.html) accept; [AsynchronousFileChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/AsynchronousFileChannel.html) class/open/read/write/force.

## S5. Время, отмена и композиция

### I11. Ожидать результат, отменять операцию и закрывать канал — разные действия

После initiation у владельца могут существовать три независимые вещи: ресурс, незавершённая I/O операция и handle получения результата. Не сводим их к флагу isDone. Таблица относится к Java SE21 AsynchronousChannel/AsynchronousSocketChannel и Future; условия важнее имени исключения.

| Событие | Что наблюдает ожидающий/handler | Что можно заключить об I/O |
|---|---|---|
| Future.get(timeout, unit) истёк | TimeoutException у ожидающего | Операция может продолжаться; это не её timeout |
| Interrupt ожидающего в get | InterruptedException у ожидающего | Само по себе не отменяет underlying I/O |
| Положительный operation timeout read/write | Completion failure InterruptedByTimeoutException | Операция не завершилась успешно; состояние канала/буфера может быть неопределённым |
| Успешный Future.cancel(false/true) | get бросает CancellationException | Физическая отмена I/O зависит от реализации; true может привести к закрытию канала |
| Владелец close асинхронного канала при outstanding операции | Операция завершается AsynchronousCloseException | Канал закрывается; это не rollback уже переданных данных |
| Начать новую I/O операцию после close | Операция немедленно завершается с причиной ClosedChannelException | Не обещаем, что инициирующий метод всегда синхронно бросит это исключение |

Для AsynchronousSocketChannel overloads read/write с timeout принимают время и TimeUnit; timeout <= 0 означает отсутствие operation timeout. Это не SO_TIMEOUT классического Socket и не Future.get timeout. Если timeout оставил возможность того, что байты уже прочитаны/записаны, реализация может перевести соответствующее направление в ошибочное состояние; последующие операции этого вида могут завершаться неспецифицированным runtime exception при инициировании. Состояние участвовавших ByteBuffer после timeout не определено контрактом. Не переиспользуем их как будто ничего не произошло, консервативная политика — отказаться от этих буферов и закрыть собственный канал. Это решение приложения, не универсальное требование всегда закрывать на любой wait timeout.

Future.cancel также не обещает, что underlying read/write отменён. Если cancel(true) приводит к закрытию канала, другие outstanding операции получают AsynchronousCloseException. Если реализация не может гарантировать отсутствие уже перенесённых байтов, аналогичная операция может быть запрещена ошибочным состоянием. Даже успешный cancel(false) не даёт права одновременно использовать переданный операции буфер. Для отменённых read/write API рекомендует отказаться от буферов или гарантировать отсутствие доступа к ним, пока канал открыт. На границе владения лучше явно отказаться от них при неопределённом исходе. Не путать это с нормальным успешным completion, после которого можно использовать результат и диапазон.

Аналитический пример: read начат в ByteBuffer, Future.get(100, MILLISECONDS) бросил TimeoutException. Владелец может продолжить ожидание того же Future с оставшимся общим бюджетом, либо применить явную политику отказа и закрытия. Нельзя сделать buffer.clear() и начать новый read только на основании timeout ожидания: первая операция ещё может обращаться к буферу. Даже успешное completion write означает число переданных байтов на данном уровне API, не получение/обработку другой стороной. При неизвестном результате повтор сообщения — вопрос прикладного протокола и идемпотентности (IO-NET/IO-HTTP). R01 реально проверяет только deterministic close outstanding accept, а не гонку cancel, interrupt или истечение operation timeout.

Источники: [Future](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Future.html) get/cancel; [AsynchronousChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/AsynchronousChannel.html) Cancellation/close; [AsynchronousSocketChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/AsynchronousSocketChannel.html) Timeouts.

### I12. Как связать операции, не потеряв ошибку или владельца

Callback можно преобразовать в CompletableFuture. В следующем аналитическом примере один владелец инициирует read, attachment — уникальный token, bridge приватный до передачи владельцу. Здесь не показана вся политика отмены/закрытия; она обязательна во внешней области владения.

```java
static CompletableFuture<Integer> readOnce(
        AsynchronousSocketChannel channel, ByteBuffer dst) {
    Object token = new Object();
    CompletableFuture<Integer> result = new CompletableFuture<>();
    try {
        channel.read(dst, token, new CompletionHandler<Integer, Object>() {
            @Override
            public void completed(Integer count, Object actual) {
                if (actual != token || count == null) {
                    result.completeExceptionally(
                            new IllegalStateException("unexpected completion"));
                    return;
                }
                result.complete(count);
                // После публикации не трогаем dst.
            }

            @Override
            public void failed(Throwable cause, Object actual) {
                if (actual != token) {
                    result.completeExceptionally(
                            new IllegalStateException("unexpected attachment", cause));
                } else {
                    result.completeExceptionally(cause);
                }
            }
        });
    } catch (RuntimeException e) {
        // Например, нарушение предусловий при инициировании.
        result.completeExceptionally(e);
    }
    return result;
}
```

Не превращаем ошибку в успешный count=0. Ошибка предусловий initiation и ошибка завершения различаются по месту обнаружения; здесь обе представлены как exceptional completion bridge с исходной причиной. Error не превращаем в обычный результат; если обработчик сам выполняет дополнительную проверку, её ошибка должна быть видна владельцу, а не оставить bridge бесконечно ожидающим. Получение count через get после completion публикует результат; владелец проверяет position и count, не обращался к dst до передачи. Обычный bridge CF не владеет каналом: cancel/orTimeout на нём может завершить handle раньше, чем I/O закончилось, поэтому нельзя использовать факт completion такого CF как передачу буфера в этих случаях. В учебной практике bridge private, не отменяется, timeout на get означает FAIL с owner cleanup и отказом от буфера.

Для композиции пусть readCompleteFrame возвращает CF только после полного кадра или exceptional completion, а sendCompleteReply асинхронно передаёт весь ответ с собственной проверкой partial count и конечным бюджетом:

```java
CompletableFuture<Void> exchange =
        readCompleteFrame(channel)
                .thenCompose(frame -> sendCompleteReply(channel, frame));
```

thenCompose связывает завершение второго этапа, а не возвращает вложенный Future как готовый результат. При ошибке read success-continuation не запускается. Оба helper должны сохранять частичный прогресс, не инициировать вторую операцию того же направления до completion и не создавать неограниченную рекурсию при немедленных callback. Non-async continuation может выполниться в завершающем потоке, поэтому не блокируем handler или общий малый pool. Exceptional completion не закрывает автоматически все ресурсы. Owner сохраняет единый механизм ordinary success/failure/cancel cleanup, с независимой попыткой закрытия ресурса и проверкой termination где необходимо. Если тело обработки завершилось ошибкой и close тоже, сохраняем primary и suppressed; не маскируем причину новой ошибкой очистки. См. [CON-FUTURE](../03-concurrency/futures.md) ``3–7 и [CORE-EXCEPTIONS](../01-java-core/exceptions.md).

Особый случай — Java21 default HttpClient.sendAsync. Его exchange futures имеют отдельный контракт: cancel(true) пытается отменить обмен и освободить ресурсы; момент освобождения не гарантирован, удалённая обработка могла начаться. HTTP/1.1 может закрыть соединение, HTTP/2 — сбросить stream и в некоторых случаях закрыть соединение. Это не общая гарантия CF и не гарантия Future от асинхронного канала. Если результат уже содержит streaming response body, владение этим телом остаётся отдельной обязанностью. Прерывание send, завершение response handle, чтение body и termination клиента — разные события. Подробнее [IO-HTTP](http.md), I11. Не запускаем повторный HTTP пример.

Источники: [CompletableFuture](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/CompletableFuture.html) class/thenCompose/completeExceptionally/cancel/orTimeout; [Future](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/Future.html); [HttpClient](https://docs.oracle.com/en/java/javase/21/docs/api/java.net.http/java/net/http/HttpClient.html) sendAsync/close; [ExecutorService](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ExecutorService.html).

## S6. Границы и связи

Разобрали владение операцией, состояние одного соединения, selection и completion, а не устройство epoll/kqueue/io_uring/IOCP. API не предписывает конкретный OS механизм или отсутствие вспомогательных потоков. Не реализуем multi-reactor, Netty/Reactor/WebFlux, не измеряем масштабирование VT или pinning; особенности JDK21 не переносим автоматически на более новые версии. Буферы одного кадра и interest management не решают системную перегрузку: очередь ответов, admission, demand/backpressure, общий бюджет памяти, retry policy и лимиты внешних сервисов — IO-PRESSURE. Не делаем из IO-ASYNC отдельный курс concurrency или новую тему вне CURRICULUM.

## R01. Два собственных loopback обмена: готовность и завершение

> Исполняемый пример: [README и команда запуска](../../examples/io/async/README.md), [AsyncIoProbe.java](../../examples/io/async/src/AsyncIoProbe.java). Нормативные выводы статьи не следует смешивать с наблюдением конкретного прогона R01. I12/R1/N0/H0/newExercise0. Один runnable, четыре группы C01–04, одна JVM. Один обмен selector, один обмен асинхронной группы; C02 и C04 продолжают соответствующие области владения, не создают третье соединение.

### Среда, бюджет и владельцы

Один заранее разрешённый InetAddress.getLoopbackAddress(), каждый из двух listener bind к этому адресу и port0, проверить фактический ненулевой порт, loopback и resolved endpoint, использовать его для connect. Проверить локальный/удалённый endpoint пар client/accepted и локальный endpoint listener, не требовать конкретного адресного семейства, номера порта или одинакового порта двух listener. Нет внешней сети, фиксированного порта, DNS lookup внешних имён, сырых пакетов. Не поддерживается capability — явный FAIL, не skip. В каждом обмене клиент передаёт байты [67,68,69] (hex434445), завершает output после полного drain, сервер читает точные байты и EOF, передаёт [70,71] (4647) и завершает output после drain; клиент проверяет точный ответ и EOF. Входные capacity 4 и 3 соответственно позволяют проверить EOF с непустым remaining и обнаружить лишний байт. Никакого предположения о реальной сегментации или числе I/O операций.

Каждая рабочая фаза C01, C02, C03, C04 имеет свой начальный nanoTime и бюджет 8 s, единый для всех её ожиданий. Проверка elapsed перед итерациями/ожиданиями и после результата (в том числе перед признанием фазы успешной); remaining > 0. Для select округлить вверх до миллисекунд, никогда 0; для Future/CF get использовать положительный remaining в NANOSECONDS. Отдельный failure-only счётчик максимум 1024 итераций selection и максимум 1024 инициированных/попыток I/O на фазу (учитывать и zero/EOF, ожидаемые negative controls отдельно проверять); превышение — FAIL. C01/C02 один main owner без дополнительных application threads; при zero возвращаться к selection, не повторять I/O в tight loop. C03/C04 main инициирует и ждёт только конечные операции; unexpected nonempty zero-progress — FAIL, не бесконечное resubmit. Нет sleep, измерения latency, oracle на точном числе select или ready masks. Положительные count/delta сверять с actual before position и remaining, EOF оставляет position неизменной; не считать успешной отправку с оставшимся выходом.

Отдельный cleanup budget 8 s после отказа/нормального завершения рабочих операций для group termination, не использовать истёкший work budget. На обычном пути после C04 закрыть все known channels, shutdown group, положительный bounded await и isShutdown/isTerminated. Если orderly await не подтвердил termination — FAIL и попытка shutdownNow/await с отдельным оставшимся временем (для обычной cleanup фазы сначала ждать не более 4 s из 8, затем оставшийся бюджет). На failure path сразу shutdownNow приобретённой группы, bounded await из cleanup budget, проверка фактического termination. Не объявлять PASS после неуспешной orderly termination, даже если fallback помог. Все close/shutdownNow могут сами ждать; outer watchdog — failure containment, не доказательство жёсткого deadline. Если interrupt прерывает ожидание, сохранить failure, всё равно выполнить независимые попытки закрытия/termination, восстановить interrupt status при потреблении сигнала после cleanup; не бесконечно повторять interrupted wait. Primary/suppressed не терять.

Все приобретённые каналы немедленно учитывать как owned, включая accept result до настройки; каждый неожиданный accept result закрывать и считать FAIL. Закрытие selector не освобождает каналы; закрываем их отдельно, при failure также. Не допускать потерю accepted async channel, если Future accept завершился, но main не успел получить результат: shutdownNow группы охватывает все связанные открытые каналы, включая ещё не принятые во владение main. Если group creation itself failed без возвращённого handle, заявлять отсутствие подтверждения termination, фиксировать созданные factory threads, не притворяться, что cleanup завершился. Не останавливать pool группы отдельно. Печатать fixture только после всех проверок/cleanup. Не выдавать ordinary path за доказательство всех аварийных путей.

### C01 — регистрация и один readiness обмен

1. Создать Selector, ServerSocketChannel и client SocketChannel с явным владением. Listener bind к собственному loopback. Реальный register blocking listener с OP_ACCEPT должен бросить IllegalBlockingModeException, проверить отсутствие регистрации. configureBlocking(false); реальный register с OP_WRITE (неподдерживаемая маска) — IllegalArgumentException, по-прежнему без регистрации. Затем valid OP_ACCEPT и distinct attachment. Re-register с тем же интересом и другим ненулевым attachment: тот же ключ, новые actual attachment/interests, один ключ listener. До connect любого собственного клиента фактический accept() возвращает null. Любой неожиданный peer закрывается и означает FAIL.
2. Client nonblocking connect: true сразу либо false pending. Для false регистрация только OP_CONNECT, finishConnect по actual readiness, false сохраняет pending. После подтверждённого isConnected использовать только интересы текущего обмена. Оба допустимых пути нормализовать в connected=true, не печатать фиктивный pending branch. По OP_ACCEPT проверить actual accept; null возвращает в selection. У actual accepted проверить начальный blocking mode, configureBlocking(false), attach state object и register OP_READ. Снять OP_ACCEPT у listener после одного accept, оставить valid key с 0.
3. Main owner обрабатывает обычный selected set независимо от select return count, iterator.remove перед каждым ключом, проверка valid/ready/current interests и state для каждого бита, не старые ready bits после смены состояния. Отдельные state/attachment objects и bounded buffers для клиента/accepted; actual attachment identity проверяется при dispatch. Client WRITE включён при pending [67,68,69], после drain снять WRITE, shutdownOutput и OP_READ для ответа; accepted READ до точных трёх байтов и EOF, снять READ, включить WRITE для [70,71], после drain снять WRITE и shutdownOutput. Client после exact response и EOF снимает READ. Положительные count/delta/total, zero возвращает в selection, EOF не заменяет проверку точной длины/данных, лишние/ранний EOF — FAIL. Не снимать WRITE преждевременно, не оставлять его при пустом выходе.
4. Завершение C01: реальные totals write/read client→accepted 3/3, accepted→client 2/2; exact payload hex, оба EOF, обе фактические последовательности интересов (включение/снятие WRITE, снятие READ после EOF), listener OP_ACCEPT снят, все три valid key имеют interest0. Каналы открыты и пригодны для lifecycle C02, состояние socket connected проверено. Проверить конечные actual endpoints, attachments и state predicates, а не просто распечатать success marker.

### C02 — отмена ключа и закрытие selector

В том же owner scope выбрать существующий valid accepted key, убедиться, что он в keys(). Попытаться удалить именно этот ключ через keys().remove(key) — UnsupportedOperationException; проверить, что запись не исчезла и key valid. Не использовать пустой set как отрицательный контроль. key.cancel(): сразу !isValid, accepted остаётся открыт. Не требовать конкретной membership до selection. Затем selectNow, проверить отсутствие старого ключа и в keys(), и в selectedKeys(), keyFor(selector)==null и !isRegistered (других selector у accepted нет). Повторно register accepted с interest0 и новым attachment, actual новый key (не старый объект), valid, нужные interest/attachment. До закрытия selector фактически все три текущих ключа действительны, каналы зарегистрированы. selector.close(): selector !isOpen, все три key invalid, каналы не зарегистрированы, все три остаются открыты. Потом explicit close listener/client/accepted и проверить !isOpen каждого; не обращаться к keys/selectedKeys закрытого selector ради oracle. Сохранить failure cleanup и проверять флаги, не считать вызов close достаточным. Нет реального wakeup/interrupt race.

### C03 — Future и callback в одной owned async group

Создать AsynchronousChannelGroup.withFixedThreadPool(2, recording ThreadFactory), factory thread references хранить в thread-safe set до их запуска. Не требовать двух конкретных thread names/count или порядка; callback thread membership проверяется по identity созданных group threads. Создать listener, bound на собственном resolved loopback port0, и client в той же группе. До connect инициировать Future accept; проверить, что не завершён, затем actual второй accept -> AcceptPendingException; если неожиданно вернулся Future, учесть его исход как failure и закрыть все group channels, не терять result. Инициировать client.connect, get с remaining budget, get original accept с remaining, немедленно учесть accepted. Проверить actual endpoints и открытость.

На accepted начать Future read в capacity4 до любых peer bytes/FIN, убедиться, что outstanding; второй read в отдельный непустой buffer -> ReadPendingException. Не обращаться к первому buffer до completion. Затем client Future write fixed [67,68,69], actual drain с positive count/delta и remaining budget, shutdownOutput. Получить результат original read и при необходимости продолжить до exact payload и EOF с оставшимся местом, actual totals 3/3; отсутствие выполнения original read или любой неожиданный failure — FAIL. Не использовать buffer after failure неопределённого состояния. Accepted Future writes [70,71] с проверками count/delta до drain, только после последнего successful completion shutdownOutput.

Client read response capacity3 через actual CompletionHandler. Каждая операция получает distinct token и новый private CompletableFuture с immutable observation (result, attachment identity, callback thread или failure cause). Handler проверяет/публикует actual result или exceptional cause, сохраняет возможную ошибку собственной проверки как exceptional completion; после публикации буфер не трогает. Owner get с remaining budget, проверяет actual identity token и membership callback thread, count/delta после publication; при partial resubmit только после completion, до exact response и EOF. EOF также проходит callback identity/thread проверку. Синхронный initiation failure передаётся owner, не ожидать callback, которого не будет. Actual positive successful callback обязателен, не только EOF. Оба обмена C01/C03 фиксируют одинаковые payload/totals/EOF, но разные способы получения результата. C03 завершает work с actual endpoints, обеими завершёнными операциями и EOF; C04 закрывает client/accepted.

### C04 — закрытие ожидающего accept и termination

Закрыть client/accepted из C03, проверить !isOpen. Listener остаётся открыт, больше нет собственного подключающегося клиента. Начать второй (новый после completed первого) callback accept с уникальным token и private bridge; проверить, что bridge ещё не завершён перед close. Explicit listener.close, actual !isOpen, get observation с remaining work budget. Должен быть вызван failed с причиной AsynchronousCloseException (точный ожидаемый тип по instanceof), правильным attachment identity и group thread membership. Не путать с wait TimeoutException, synchronous ClosedChannelException или CancellationException. Успешный callback — неожиданный accepted channel, закрыть его, сохранить ошибку и FAIL; не превращать arbitrary IOException в успех. Callback публикует причину без потери ошибки собственной проверки; main проверяет actual result. Проверить все три known channels closed. Никакого cancel(true), timed operation timeout или состязания таймеров.

Затем ordinary group cleanup как выше: group.shutdown(), bounded await и isShutdown/isTerminated true. После подтверждённой termination actual AsynchronousSocketChannel.open(group) должен бросить ShutdownChannelGroupException; если вдруг получен channel, закрыть и FAIL. Group factory membership проверено для successful C03 и failed C04 callback; не утверждаем точное число потоков или их schedule. Termination группы по API включает освобождение её ресурсов и остановку ассоциированного pool, а completion bridge отдельно не доказывает выхода handler из стека. No new group on failure/negative control.

### Фактический точный stdout

Фактические четыре ASCII записи из [CI 48234697894, job 148066768108](https://github.com/Melchiorius/backend-interview-labs/actions/runs/48234697894/job/148066768108) на HEAD `03da78fb1d0c494524c7fbb30ec8caa35ba43f01` (checkout `c0f382f8cc4cc70847296d5f816aa8bae63034ea`), точно совпавшие с [fixture](../../examples/io/async/expected.stdout) (836 байт, LF после каждой записи). Hex uppercase; totals — actual write/read client→accepted и accepted→client; eof — actual accepted/client; closed и open — listener,client,accepted. Имена исключений — проверенные actual типы (для AsynchronousCloseException фактическая причина failure callback, не имя wrapper). Boolean fields строятся по проверенным предикатам, не безусловным литералам. C01 blocking/invalid — реальные негативные регистрации, sameKey/attachment — re-register, childBlocking — до configureBlocking(false), interests — все заявленные actual transitions и конечные interest0. delta включает каждое фактическое положительное read/write и EOF position unchanged, removed — selected-key removal до dispatch для каждого обработанного ключа. C02 deregistered — все проверенные условия старой регистрации после selectNow, invalidated/deregisteredAll — три живых ключа после close selector, freshKey включает attachment/interest/valid. C03 callbacks — actual успешные read callbacks incl EOF, attachment/groupThread — для каждой; pending controls фактически пойманы. C04 pending — outstanding bridge до close, cause — фактический тип failed, closed — actual three flags, groupShutdown/groupTerminated — actual флаги после bounded await, rejected — фактическое исключение. Дополнительные predicates выше обязательны даже без отдельного поля.

```text
C01 blocking=IllegalBlockingModeException invalid=IllegalArgumentException acceptNull=true sameKey=true attachment=true connected=true childBlocking=true endpoints=true sent=434445 reply=4647 totals=3/3,2/2 eof=true,true delta=true interests=true removed=true
C02 keysRemove=UnsupportedOperationException cancelled=true deregistered=true freshKey=true invalidated=true deregisteredAll=true selectorClosed=true open=true,true,true closed=true,true,true
C03 acceptPending=AcceptPendingException readPending=ReadPendingException endpoints=true sent=434445 reply=4647 totals=3/3,2/2 eof=true,true delta=true callbacks=true attachment=true groupThread=true
C04 pending=true cause=AsynchronousCloseException attachment=true groupThread=true closed=true,true,true groupShutdown=true groupTerminated=true rejected=ShutdownChannelGroupException
```

В totals сверить фактические счётчики, а в sent/reply — принятые данные и соответствие отправленным payload; не считать из заранее заданной длины. Connect branch, ready masks, число/разбиение передач, имена потоков, реальные адреса/порты и время не включаются в oracle. Контрольные exception types не выводим из произвольного текста. Непредусмотренный failure не должен печатать успешный fixture.

### Runner и пределы проверки

Исполняемый [runner](../../examples/io/async/verify.sh) (mode 100755). Целевой runner — одна разрешённая установка Temurin JDK21 HotSpot Linux x86_64, java.base only, без новых модулей проекта/зависимостей. Проверить actual java/javac/home/build/vendor/VM/OS/arch; реальная selector/async capability подтверждается только выполнением R01, не предыдущими TCP/HTTP примерами. Очистить JAVA_TOOL_OPTIONS, JDK_JAVA_OPTIONS, _JAVA_OPTIONS, JDK_JAVAC_OPTIONS, CLASSPATH; LC_ALL=C, umask077, private mktemp workspace/trap. Одна строгая компиляция и один foreground probe:

```bash
javac --release 21 -encoding UTF-8 -Xlint:all -Werror \
  -classpath <empty> -sourcepath <empty> -d <classes> <source>
java -cp <classes> AsyncIoProbe
```

В runner обозначения путей заменяются actual isolated paths; версия диагностируется отдельно. GNU timeout 60s/kill-after2s для каждого compile/run только failure-only containment. Фиксировать команды, exits, stdout/stderr. Normal exit0, compile stdout/stderr0, probe stderr0, exact four ASCII LF fixture, workspace removal до PASS. Никакой успех после forced kill, timeout или неподдерживаемой среды. В указанном CI фактически проверен Temurin 21.0.13.1+2-LTS Linux x86-64: одна строгая компиляция и один foreground probe завершились с exit 0, stdout/stderr компилятора и stderr probe пусты. Обе собственные loopback-связи, actual registration/interest/cancel/deregistration/close predicates C01–02, Future и CompletionHandler C03, pending accept failure и orderly group termination/rejected open C04 прошли проверки. Наблюдались groupShutdown=true/groupTerminated=true. Условия без отдельного поля проверяются кодом до печати, не являются отдельной сетевой трассой. Fixture совпала, рабочая область удалена до PASS. Аварийные ветви cleanup/partial creation/interrupt отдельно не провоцировались. Подробные журналы и отдельно атрибутированные локальные результаты Debian приведены в README. Нет отдельных compile-negative runs/H harnesses, измерений latency, внешней сети, actual Future.cancel/operation timeout/interrupt/wakeup race, async file/VT/HTTP эксперимента. Не заявляем, что cleanup ordinary path доказывает все возможные failure paths.

## Источники и пределы свидетельств

Полная карта A1–13/B1, версии и loci, interview samples C-C/C-S/C-P/C-V — [принятый G1 IO-ASYNC](../../docs/plans/IO-ASYNC.md). Первичные API Java SE21 определяют контракты; официальный JDK21 guide даёт версионный контекст виртуальных потоков. Прямой JEP444 недоступен при исследовании G1, не выдаём его за прочитанный в том проходе. Вопросы о selector loops, pending output, async channels и CF из [Scrivio](https://scrivio-interview-library.netlify.app/java/io-and-nio/), [PracHub](https://prachub.com/resources/java-nio-interview-questions-bytebuffer-state-partial-reads-and-selector-loops), [VamsiLabs](https://vamsilabs.netlify.app/java/nio/) и зарегистрированных Q-CHERNYSHOV/Q-BACKEND-2026 использованы в ограниченной выборке исследования 01. Не выводим распространённость из этих вопросов и не используем упрощённые примеры как нормативный контракт: OP_CONNECT не равно уже установленному соединению, OP_READ не всегда означает данные, NIO не равно async. Аналитические примеры не заявлены выполненными; R01 фактически исполнен на указанной целевой сборке. Независимое ревью и визуальная проверка впереди.

## Карта соответствия G1

| ID | Приоритет | Место и проверяемый ответ |
|---|---|---|
| IA01 | P0 | S1 I01: ожидание вызова, completion, concurrency |
| IA02 | P0 | S1 I01: blocking wrapper и worker/get |
| IA03 | P0 | S1 I02: platform/VT, selector/completion |
| IA04 | P0 | S1 I02: семейства каналов и сигнатуры |
| IA05 | P0 | S2 I03, C01: register/validOps/re-register |
| IA06 | P0 | S2 I03, C02: cancel/deregistration/fresh key |
| IA07 | P0 | S2 I04, C01–02: три множества и removal |
| IA08 | P0 | S2 I04, C01: interest/ready bits |
| IA09 | P0 | S2 I04, C01: OR и count vs set |
| IA10 | P0 | S2 I05: select variants/timeout0 |
| IA11 | P0 | S2 I05/S3 I08: wakeup и публикация |
| IA12 | P0 | S2 I05, C02: interrupt/close distinctions |
| IA13 | P0 | S3 I06, C01: accept-null и blocking child |
| IA14 | P0 | S3 I06, C01: immediate/pending connect |
| IA15 | P0 | S3 I07, C01: read count/0/EOF |
| IA16 | P0 | S3 I07, C01: pending output и OP_WRITE |
| IA17 | P0 | S3 I07: attachment/buffer state и partial frame |
| IA18 | P0 | S3 I08, C01: iterator removal и state guard |
| IA19 | P0 | S3 I08: command publication и wakeup |
| IA20 | P0 | S3 I08: finite work, отсутствие busy polling |
| IA21 | P0 | S4 I09, C03–04: Future/callback/result/attachment |
| IA22 | P0 | S4 I09, C03: pending operation restrictions |
| IA23 | P0 | S4 I09, C03: buffer ownership/count/delta |
| IA24 | P0 | S4 I10, C03–04: group/context membership |
| IA25 | P0 | S4 I10: inline/accept exception и dependency |
| IA26 | P0 | S4 I10, C04: shutdown/termination |
| IA27 | P0 | S4 I10: positional file I/O и ordering |
| IA28 | P0 | S5 I11: get timeout/interrupt vs I/O |
| IA29 | P0 | S5 I11: operation timeout и uncertain state |
| IA30 | P0 | S5 I11: cancel handle vs underlying operation |
| IA31 | P0 | S5 I11, C04: close/failure cause |
| IA32 | P0 | S5 I12, C03–04: callback bridge и publication |
| IA33 | P0 | S5 I12: thenCompose, failures, owner cleanup |
| IA34 | P0 | S5 I12: HTTP-specific cancellation |
| IA35 | P1 | S2 I04: Consumer selection overloads |
| IA36 | P1 | S2 I03/S3 I08: concurrency и owner policy |
| IA37 | P1 | S4 I10: async file executor constraints |
| IA38 | P1 | S4 I10, C04: shutdown rejects new channels |
| IA39 | P2 | S6: provider/OS/framework/VT границы |
| IA40 | P2 | S6: IO-PRESSURE и системные бюджеты |

Карта указывает объяснения и предложенные проверки, не независимый вердикт G4 или статус Implemented.
