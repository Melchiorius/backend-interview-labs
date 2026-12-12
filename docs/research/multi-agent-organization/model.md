# Описательная модель организации v0.1

Модель реконструирована по [кейсам S01–S07](cases.md) и [действующим нормам на frozen source](https://github.com/Melchiorius/backend-interview-labs/blob/a6b18b1bd0f7b953dfee02f235b40c3da394262f/AGENTS.md). Это описание наблюдавшейся процедуры, не её изменение. Единый GitHub login не доказывает независимых людей или статистически независимых моделей; независимость здесь процедурная (04 не автор проверяемых учебных исправлений). 00 не независим от своих решений, 06 self-assessment отдельно.

## Роли и поток результатов

| Роль | Вход → результат и право | Незаменимый контроль | Кандидат оптимизации (гипотеза) |
|---|---|---|---|
| 00 | Программа/разрешение, live refs, G1/G4/evidence → scope, назначения, HOLD, guarded merge, final decision | Полномочие и свежая координационная проверка; не подмена 04 | Компактные decision references вместо повторного получения одинаковых фактов; возможная очередь не измерена |
| 01 | G0, источники → G1 ID/priority/claims/практический план/границы; 00 принимает | Прямые high-risk A/I и различение B/C; неизвестное не скрывать | Группировка по версии/источнику, reuse exact loci, не отменять fresh C после текста |
| 02 | Принятый G1/brief, 03 → текст/примеры/trace, авторская проверка, HEAD | Ответственность за содержание, не независимый PASS | Связный смысловой блок + trace + targeted pre-G3; bounded checkpoints |
| 03 | Scope/контракт/черновик → практический артефакт, actual test evidence, G2 | Runtime/negative/cleanup/isolated test semantics; честный NOT RUN | Ранний feasibility план, пакетирование проверок и provenance |
| 04 | Точный G3 HEAD или frozen source + G1 → независимый verdict/findings/cursor | Самостоятельная предметная проверка, первоисточники, контрпримеры, reconciliation | Метод A09, точечные повторные чтения, не фиксированная квота |
| 05 | Integrated HEAD → редактура, ясность, связи, смысловые уточнения, G3 | Самостоятельный взгляд читателя; ошибки B1/B2 в S01 показывают ценность | Reader-oriented pass; targeted consultation; не дублировать без причины полную инженерную проверку |
| 06 | Решения и опубликованные refs → factual G6, status mirror, operational report | Проверка actual merge/push/parity, история/статус; не substantive G4 и не merge | Повторное получение trees/logs по тем же refs и status round-trips; измерения отсутствуют |

## Состояние пакета и переходы

Описательное состояние (P) = (package_id, attempt_id, task_class, authority, scope/paths, responsible_role, norm_ref, source_base, work_head, evidence_register, pending, latest_decision, state, cursor). Пакет может содержать дочерние пакеты, например umbrella audit. Issue/PR, immutable commits, report IDs и точные ссылки — durable shared state; чат и память не являются единственным источником истины.

Обычный маршрут:
```text
00 G0 → 01 G1 → 00 scope acceptance
                     ↓
               02 + 03 G2
                     ↓
                   05 G3
                     ↓
                   04 G4
                     ↓
                   00 G5
                     ↓
                06 G6-content
                     ↓ (если отдельное зеркало разрешено)
              06 status draft → 00 status G5 → 06 final factual G6
                     ↓
                 00 final disposition
```
G3/G4 CHANGES возвращают конкретный scope на исправление, затем affected recheck на новом HEAD. Не считать редакционный или практический PASS независимой G4. Условные overlaps: 02/03 могут заранее согласовать контракт, G1 следующей темы после G5 только в разрешённой программе, без обхода HOLD. Не считать раннюю передачу измеренной параллельной работой. Условные переходы — не новый обязательный status PR.

Отдельный audit/remediation: frozen source ≠ moving audit HEAD; 04 report/index/trace → 00 disposition → authorized fixes → independent recheck → bounded final decision. Операционный путь: read-only audit → отдельное разрешение → draft → staged HOLD → safe point/independent review → решение 00. Новый major section не начинается автоматически после закрытия Issue.

**Инварианты:** действующее назначение, точный scope и версия, проверяемая применимость evidence, отсутствие автоматического переноса verdict на изменённый HEAD, независимая substantive review, честный pending/NOT RUN, отсутствие самовольных изменений. G6 проверяет факт публикации, а не выносит новый предметный GO. Actual PR merge-candidate, PR checkout, опубликованный push — разные события. Comment verdict не равен formal GitHub APPROVE. Нормативный handoff по AGENTS остаётся ровно двухстрочным, контекст до блока, отдельный комментарий для каждого независимого адресата.

## Отказы и восстановление

| Возможный отказ | Наблюдение / риск | Действующий принцип и предлагаемый исследовательский критерий |
|---|---|---|
| Дрейф инструкции/старое назначение | E02 подтверждённая неоднозначность, не установленная частота фактических ошибок | Читать norm main, live scope, последнюю запись; проверить authority и незавершённый курсор |
| Утрата контекста/большой batch | Self-handoffs S03 и A08/A09 дают durable cursor; реальные reset/retry costs неизвестны | Сохранить pending и последний доказанный SHA; при потере evidence повторить адресно |
| Дубль/wrong recipient/неполученный handoff | Риск; delivery telemetry недоступна | Проверка latest state перед действием; candidate idempotency key (repo, comment, recipient, task, HEAD), manual fallback; не менять норматив |
| Stale HEAD/изменённый input | Разные SHA G3 S01 и G5 S05 | Fresh ref check, scoped delta, invalidation; при сомнении новая проверка |
| Green CI без требуемого результата | S04 actual G2 HOLD; S02 green audit publication с NO-GO | Отдельный evidence contract, explicit gap, 00 decision; не считать red student ошибкой evidence job |
| Scope creep/конфликт веток | E02 staged draft и #500 frozen source | Изоляция разрешённых путей/веток; никакого merge в защищённый период |
| Common-model blind spot | Гипотеза, не измерено | Независимая содержательная выборка/другие инструменты там, где разрешено; не выдавать role labels за независимых людей |

## Критический путь и затраты

В одной попытке зависимости образуют DAG; rework создаёт последующие попытки. Параллельные участки и общие ресурсы (00, 04, operator relay, CI) могут менять критический путь. На текущих данных нельзя определить фактическую очередь, время обслуживания или насыщение роли. Наблюдаемые elapsed spans включают активную работу, ожидание, восстановление и взаимодействие; суммировать параллельные интервалы как активное время нельзя. Концептуальные составляющие U (полезная работа), N (необходимый контроль), A (потенциально устранимая координация/восстановление), R (rework), W (ожидание); размерности указывать отдельно. Оптимизировать системные затраты при неизменных acceptance/independence/recovery. Больший batch амортизирует setup, но повышает риск утраты контекста; адаптивная граница, не максимум и не квота. Модель не подогнана к данным. См. [протокол](protocol.md) и [пилоты](experiments.md).
