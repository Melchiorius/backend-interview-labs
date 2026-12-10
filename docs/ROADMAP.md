# Необязательные маршруты чтения базы знаний

**Это рекомендации, не обязательный учебный план.** Читатель выбирает порядок, темп и глубину. Здесь указаны **ID тем**, а не обещания готовых статей: наличие и ссылки на реальные материалы сверяйте по [каталогу](CURRICULUM.md) и [покрытию](COVERAGE.md).

## Первый проход — рабочая основа

Ориентир: определения, базовая модель, контракты API, основные ошибки и типичные применения. Приоритет — то, что встречается в обычной разработке и помогает понимать остальной материал.

- Java Core: `CORE-TYPES`, `CORE-CONVERSIONS`, `CORE-PARAMS`, `CORE-CLASSES`, `CORE-ACCESS`, `CORE-INHERITANCE`, `CORE-INTERFACES`, `CORE-EQUALITY`, `CORE-EXCEPTIONS`, `CORE-GENERICS`. [Полное оглавление и порядок чтения Java Core](../knowledge/01-java-core/README.md). Подробные статьи и «хвосты» — в [карте Java Core](JAVA_CORE_PLAN.md).
- Коллекции: `COL-CONTRACTS`, `COL-SEQUENTIAL`, `COL-HASH`, `COL-ITER`. [Полное оглавление и порядок чтения Collections](../knowledge/02-collections/README.md).
- Concurrency: `CON-THREAD`, `CON-RACE`, базовая `CON-JMM`, `CON-MONITOR`, `CON-VOLATILE`, `CON-SEM`, `CON-LATCH`, `CON-QUEUE`, `CON-EXEC`. [Полное оглавление и порядок чтения Concurrency](../knowledge/03-concurrency/README.md).
- JVM: `JVM-MEMORY`, базовая `JVM-GC`. [Полное оглавление и порядок чтения JVM](../knowledge/04-jvm/README.md).
- Тестирование: `TEST-JUNIT`, базовая `TEST-MOCKITO` и `TEST-DESIGN`.
- Backend: основные `IO-HTTP`, `DB-SQL`, `DB-TX`, `SPR-DI`, `SPR-WEB`, `DESIGN-REQ`, `DESIGN-API`. [Полное оглавление и порядок чтения I/O](../knowledge/05-io/README.md).

Это **примеры приоритетов**, а не утверждение, что каждую тему обязан знать каждый Middle.

## Второй проход — инженерные взаимосвязи

Уточнять ограничения, варианты реализации, взаимодействие механизмов и диагностику. Для Java Core здесь уместны `CORE-INIT`, `CORE-ERASURE`, `CORE-IMMUTABLE`, `CORE-STREAM-ADV`, `CORE-PATTERNS`; для остальных областей — `CON-LOCK`, `CON-BARRIER`, `CON-ATOM`, `CON-FUTURE`, `COL-CONCURRENT`, `DB-INDEX`, `DB-JDBC`, `SPR-AOP`, `SPR-TX`, `DIST-FAIL`, `TEST-CONCURRENT`. При желании разбирать интеграционные Java-примеры и упражнения, объединяющие несколько тем: [оглавление интеграционной практики](../examples/integration/README.md).

## Третий проход — факультативные углубления

Специфические детали, внутреннее устройство и сложные компромиссы, если они нужны для текущей работы. Примеры для Java Core: `CORE-MODULES`, ограничения `CORE-REFLECTION`, риски `CORE-SERIAL`. За пределами Java Core: оптимизации `JVM-JIT`, тонкости `CON-RWLOCK`, `CON-FORKJOIN`, `CON-PARK`, анализ `JVM-DIAG`, распределённая согласованность `DIST-CONS`, масштабирование `DIST-SCALE`. Само наличие названия здесь **не делает всю тему Senior**; основное знание может относиться к более раннему проходу.

## Как использовать

Открывайте основную часть статьи, переходите по фактическим ссылкам к предпосылкам, короткому коду и доступным упражнениям. Сворачиваемые углубления можно пропускать. Повторное чтение допускает новые темы и новые ссылки, появившиеся после первой итерации. Нет обязательного порядка, отметок прохождения, экзаменов и формального статуса «освоено».
