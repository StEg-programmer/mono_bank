# Проверка dev-b — 02.12.2026

## Docker: продолжение после b8c08d6 — 02.12.2026

Работа на dev-b, исходное дерево было чистым. Использованы реальные 12 приложений,
PostgreSQL, MongoDB и Mailpit; без заглушек и пересборки неизменённых образов.
Предыдущие успешные регистрация/верификация/income/funding и перевод сохранены,
повторно весь сценарий регистрации не запускался. Создан отдельный второй клиент для ownership-проверок.

### Успешные проверки

- FX: 1000 MDL → 52 EUR по курсу 0.052; повтор исходного ключа возвращает тот же
  transaction ID, изменённая сумма с тем же ключом — 409. Балансы проверены через Account.
- Карта: выпуск, оплата 200 MDL, повтор без дубля; после блокировки новый платёж — 422 CARD_BLOCKED,
  повтор уже завершённой оплаты остаётся успешным.
- Кредит: CONSUMER, 10000 MDL / 6 месяцев, одобрение сотрудником и повтор одобрения:
  одна выдача и один loan. График содержит 6 строк; первая строка 1735.38 MDL погашена полностью.
  Повтор вернул тот же repayment; другой sourceAccountId с прежним ключом — 409.
  В истории одна оплата, в графике одна погашенная строка.
- Два параллельных перевода по 1000 MDL с одним ключом вернули 201/200 и один transaction ID.
  Счёт-источник опустел ровно один раз. Итоговые балансы тестового клиента:
  основной MDL 12064.62, второй MDL 0.00, EUR 52.00.
- STATEMENT и CREDIT_AGREEMENT созданы реальными сервисами, скачаны (HTTP 200, %PDF-).
  PDFBox подтвердил текст и embedded font; обе страницы отрендерены и визуально просмотрены:
  кириллица читается, таблицы помещаются. Временные файлы находятся вне репозитория.
- Чужой клиент получил 404 для счёта, платежей карты, графика/погашений кредита и PDF.
  Переданный клиентом чужой customerId в списке карт не расширяет доступ.
  EMPLOYEE читает карты/платежи, loans/графики/погашения и список документов с явным customerId; PDF доступен сотруднику по ID.
  Выпуск карты, погашение и создание документа сотрудником — 403; одобрение клиентом — 403.
- Отсутствующий/неверный JWT — 401; GET /internal/accounts/operations и
  POST /internal/notifications через Gateway с действующим JWT — 404.
- Audit: LOAN_APPROVED содержит userId сотрудника и customerId клиента;
  CARD_PAYMENT содержит userId клиента, сумму 200 и валюту MDL.
- Notification получает настоящий Customer: 10 сохранённых уведомлений клиента;
  в Mailpit найдены 10 писем именно этому адресу, включая welcome.
  Существующие сообщения не очищались.
- После обычного docker compose restart сравнены полные ответы accounts/cards/payments,
  loans/schedule/repayments, documents и notifications с сохранённым снимком: совпали.
  Все 30 прежних Mailpit message IDs сохранились; login успешен.
- С исправленным retries=6 повторный обычный рестарт и docker compose up -d --no-build --wait
  завершились успешно: все 15 контейнеров healthy, MongoDB FailingStreak=0.
  На холодном старте ещё были отдельные probe timeout; после старта ping занимал 0.8–2.6 с.
  Ответы API и все 30 ID писем повторно совпали со снимком; сотрудник скачал PDF (200).
- docker compose config --quiet: успешно. Java/POM/образы не менялись:
  Maven повторно не запускался, использован результат b8c08d6 (142 passed, 3 opt-in DB skipped).
  Новых тестов/скриптов/зависимостей нет.

### Диагностика и минимальное изменение

В Docker VM 3.45 GiB RAM. При одновременном старте JVM зафиксированы swap и memory pressure;
Spring startup доходил примерно до минуты. Запуск mongosh занимал 0.5–4.5 с без такой нагрузки,
но при рестарте четыре подряд probe превысили 5 с, после чего ping восстановился сам.
mongod обслуживал Mongo Java connections, OOMKilled=false; это не подтверждает отказ самой БД.

MongoDB healthcheck теперь запускает настоящий ping через mongosh --norc раз в 20 с вместо 5 с;
timeout остаётся 5 с. Число допустимых сбоев — 6 (около двух минут вместо прежней минуты),
чтобы единичный одновременный запуск 12 JVM не приводил сразу к ложному unhealthy.
Первый вариант с 3 неудачами был проверен рестартом и НЕ прошёл Compose wait; увеличено только это окно.
HTTP connect/read timeouts, бизнес-повторы и readiness Java не изменялись.

Холодные HTTP-сбои НЕ считаются исправленными: первый login занял около 5.8 с,
первое открытие EUR-счёта вернуло 503 Validation; первые FX попытки — 503 Limit/Currency.
При повторе использован прежний ключ, баланс до успешного FX не менялся.
Thread dump Account показал ожидание HTTP response header, а не SQL/денежной блокировки.
После прогрева те же зависимости отвечали; точная первопричина задержек не установлена.
После первого полного рестарта login занял 14.4 с и AuditClient сообщил read timeout;
успешный login не был отменён. Устранение холодных задержек остаётся открытым.
Рекомендуется выделить Docker ≥6 GiB и повторить только холодный запуск/первые HTTP-вызовы;
в этой сессии лимит Docker не менялся. Нагрузочная устойчивость не заявляется.
Регистрация после сетевого обрыва/восстановление orphan-профиля НЕ проверены.
Предупреждение Compose о ранее созданном Mailpit volume сохранено; данные не удалялись.

### Ручная проверка

1. docker compose ps; docker compose logs --tail=100 mongodb auth-service account-service notification-service.
2. Войти через Gateway http://localhost:8080 с DEMO_CUSTOMER_EMAIL/PASSWORD
   либо EMPLOYEE_EMAIL/PASSWORD из локального .env; токен брать из поля token.
3. GET /api/accounts: у клиента d0b502e0-8579-4479-9f61-e40190339504 ожидаются
   MDL 12064.62 / 0.00 и EUR 52.00. GET /api/cards, /api/credits/loans, /api/documents.
4. Скачать /api/documents/{id}/pdf; письма — http://localhost:8025 (фильтр адреса клиента).
   Точные тела запросов/ключи/роли — docs/api.md. Для нового действия нужен новый ключ;
   при неизвестном результате повторять исходные параметры и ключ.
5. docker compose restart; docker compose up -d --no-build --wait; сравнить прежние ID/балансы/письма.
   Не использовать down -v. Стек оставлен работающим, секреты не включены в Git.

Ниже — исторический checkpoint b8c08d6 и более ранние проверки; его перечень
«НЕ проверено» и старые балансы описывают состояние ДО этого продолжения.

## Полный Docker-стек: сохранённый прогресс — 02.12.2026

По последнему указанию пользователя объём проверки сокращён из-за лимита сессии.
Работа на dev-b; чистая локальная main 81b4243 включена fast-forward merge в dev-b.
Предыдущие 406a840, 4d8c6a1 и 86948e8 сохранены. Новых merge/push после сокращения задачи нет.

### Сделано и проверено

- Заполнены шесть A Dockerfile; B Dockerfile получили общий locked Maven cache,
  ограниченный build JVM и runtime JAVA_TOOL_OPTIONS; UID/GID 10001, JAR включает PDF-ресурсы.
- Compose содержит 12 Java + PostgreSQL/MongoDB/Mailpit, контейнерные DNS, 0.0.0.0,
  ацикличные healthy-зависимости, HTTP /ping probes, heap 128 MiB и JVM SerialGC/C1.
- Только Gateway 127.0.0.1:8080 и Mailpit UI 127.0.0.1:8025 опубликованы.
  Backend/БД/SMTP не имеют host bindings. Текущий статус: все 15 healthy.
- Реальный docker compose up -d --build --wait успешно собрал все образы и поднял стек.
- PostgreSQL/MongoDB используют прежние mono_bank_pg_data/mono_bank_mongo_data.
  Volumes, таблицы и применённые миграции не удалялись/не переписывались.
- Все 19 старых писем Mailpit перенесены согласованной SQLite/WAL-копией
  в mono_bank_mailpit_data и подтверждены по прежним ID после пересоздания.
  Глобальная очистка Mailpit не выполнялась.
- Отсутствовавший .env создан локально и игнорируется Git/build context; существующие
  PostgreSQL credentials сохранены, Auth/Gateway используют один JWT_SECRET.
  Demo credentials находятся только в .env, не в этом отчёте.
- Единственный финальный Maven verify: BUILD SUCCESS, 142 прошли,
  0 failures/errors, 3 opt-in DB-теста пропущены. PDF unit-тесты также прошли.
- Реальная Docker-регистрация на новом адресе вернула 201; затем login сотрудника/клиента,
  верификация, income=12000, два MDL-счёта и пополнение 5000 выполнены через Gateway.
- Перевод 1000: 201, повтор с тем же ключом — 200 и тот же transaction ID;
  другая сумма с этим ключом — 409; балансы 4000.00/1000.00.
- Welcome в Notification имеет SENT. Отдельный поиск именно этого нового письма
  в Mailpit после последнего Docker-прогона не выполнялся.
- Стек оставлен работающим для ручной проверки. Временные host Java-приложения не запускались.

### Реальные сбои и ограничения

На Docker VM с 3.45 GiB RAM первые холодные HTTP-вызовы превысили штатные короткие таймауты:
регистрация дала 503 после сохранения Customer; позднее Notification/Audit выдали
read-timeout warnings. Первый orphan-профиль сохранён, не удалялся.
На новом адресе обычная регистрация прошла; это НЕ восстановление прежней регистрации.

При одновременной нагрузке mongosh healthcheck превышал 5 с, MongoDB временно стала unhealthy
и Compose wait завершился ошибкой зависимости. Сам mongod работал, ping вернул ok:1, OOM не было.
После завершения нагрузки MongoDB и весь стек вернулись в healthy.
Обнаружен swap у JVM; для Compose добавлены SerialGC/C1 без изменения HTTP-таймаутов/бизнес-повторов.
Периодические best-effort timeout warnings ещё наблюдались; устойчивость холодного старта
при таком лимите RAM не подтверждена. Рекомендуется Docker ≥6 GiB и анализ логов при следующем прогоне.
Новые retries/бизнес-функции не добавлялись.

Для перенесённого Mailpit volume Compose сообщает, что volume создан не Compose.
Это metadata warning существующего локального volume; 19 писем сохранены, volume не удаляли.

### Точно НЕ проверено в полном Docker-прогоне

Currency exchange, карты/блокировка, кредит/погашение, конкурентный money request,
создание/скачивание и визуальная кириллица реальных Docker PDF, ограничения владельца/ролей,
employee read, audit attribution, missing/invalid JWT, /internal через Gateway,
а также сохранность данных после обычного полного restart.
Ранее эти проверки частично выполнялись на host JAR — исторические результаты ниже
НЕ следует считать результатом текущего полного Docker-стека.
Восстановление регистрации после сетевого сбоя не проверено и не заявляется.

### Продолжить без повторной сборки неизменённых образов

1. docker compose ps; docker compose logs --tail=100 auth-service customer-service notification-service audit-service mongodb
2. Войти через POST /api/auth/login с EMPLOYEE_EMAIL/PASSWORD либо DEMO_CUSTOMER_EMAIL/PASSWORD из .env.
   Текущий customerId: d0b502e0-8579-4479-9f61-e40190339504.
   GET /api/accounts клиента должен показать два MDL-счёта с 4000 и 1000.
3. GET Mailpit /api/v1/search?query=to:<DEMO_CUSTOMER_EMAIL> и проверить welcome.
4. Создать EUR-счёт (POST /api/accounts), прочитать /api/currencies/rates?base=MDL&quote=EUR;
   POST /api/transfers/exchange: sourceAccountId счёта 4000, targetAccountId EUR, amount=1000,
   новый Idempotency-Key. Проверить суммы, повтор того же ключа и конфликт изменённой суммы.
5. POST /api/cards {accountId}; POST /api/cards/{id}/payments {amount:200,merchant:"Docker demo"};
   повторить ключ, PATCH /block, новый ключ с оплатой должен отказать; старый успешный повтор неизменен.
6. POST /api/credits/applications {productId,accountId,amount:10000,termMonths:6};
   EMPLOYEE POST /applications/{id}/approve; повтор approve; получить /loans/{id}/schedule,
   POST /loans/{id}/repayments {sourceAccountId} с новым ключом и повтором.
7. Два одновременных POST /api/transfers с одним ключом: из второго MDL-счёта в первый, amount=1000.
   Ожидать один transaction ID и одно списание.
8. Создать STATEMENT и CREDIT_AGREEMENT через /api/documents и скачать /{id}/pdf;
   открыть оба и проверить кириллицу. Проверить чужого клиента (404), EMPLOYEE reads,
   запрет customer-only writes, /api/audit actor/customer, JWT 401 и /internal 404.
9. docker compose restart; docker compose up -d --wait.
   Повторный login, GET /api/accounts, /api/notifications и /api/documents:
   проверить прежние IDs/балансы/записи и письма Mailpit. Не использовать down -v.

Подробные тела и роли — docs/api.md; команды эксплуатации и входа — README.
Ниже сохранены исторические результаты до полного Docker-развёртывания.



## Интеграция A/B — 02.12.2026

Источник: origin/feature/developer-a, 56418b7 (имя подтверждено пользователем после fetch).
Обычный merge в dev-b поверх 4d8c6a1; 406a840/4d8c6a1 сохранены, rebase/push/merge в main не выполнялись.

Конфликты: README, common/pom.xml, docs/api.md, docs/validation.md и три файла Notification
(CustomerClient, Controller, ControllerTest). Сохранены зависимости A/B (включая spring-context,
Jackson и тесты без MVC starter в Gateway), DTO/роли Notification B и все сервисы A.
Удалён дублирующий NotificationExceptionHandler из config; рабочий MVC-handler остался в controller.

Минимальные исправления:
- Account повторно проверяет ключ под блокировками ДО изменяемых проверок; откатываемая попытка
  возвращается в существующее сравнение исходных параметров, без повторного списания и уведомления.
- Gateway требует UUID sub, expiration, известную роль и customerId для CUSTOMER; поддельные X-* заменяет.
- Публичные Account open/transfer/exchange передают реального actor в Audit, customerId не подменяют.
- Клиентские записи Card/Credit/Document сначала проверяют роль: JWT сотрудника без customerId получает 403.
  CUSTOMER с отсутствующим обязательным identity по-прежнему не получает доступ.
- JSON Customer, Account id, Audit и Statement подошли B без изменения публичных бизнес-DTO.

Проверки (реальные A/B, PostgreSQL/MongoDB/Mailpit, без production/test stubs):

| Проверка | Фактический результат |
| --- | --- |
| Один Maven verify всего reactor | BUILD SUCCESS: 140 прошли, 0 failures/errors; 3 opt-in DB-теста пропущены, 2 PDF-теста исключены |
| Точечный package после найденного 400/403 | 15 затронутых тестов прошли; пересобраны только Card/Credit/Document + common |
| Регистрация/login через Gateway | 201/200; /auth/me.userId совпадает с JWT даже при поддельных identity-заголовках |
| Welcome | Notification SENT, письмо найдено в реальном Mailpit по проверочному email |
| Customer / Account | EMPLOYEE верифицировал клиента, установил income=12000; открыт MDL-счёт, пополнен на 5000 |
| Card | Оплата 200; повтор вернул тот же payment/transaction, баланс 4800; изменение amount при том же ключе → 409 |
| Credit | Выдача 10000, повтор approve → тот же Loan/transaction; один кредит |
| Repayment | Первая строка 1735.38, повтор → тот же repayment/transaction; одна paid-строка, баланс 13064.62 |
| PostgreSQL journal основного счёта | По одному CARD_PAYMENT, LOAN_DISBURSEMENT, LOAN_REPAYMENT |
| Конкурентный Account retry | Два одновременных одинаковых запроса на отдельном счёте с балансом 200: 201/200, один transaction ID, баланс 0 |
| Document | Выписка 14313 байт и договор 14945 байт созданы из реальных A/B данных и скачаны через Gateway; %PDF- и HTTP 200 |
| Права | Другой клиент получил 404 для карты/графика/погашений/PDF/счёта; query customerId не расширяет его список |
| EMPLOYEE | Списки B по явному target, истории, график и PDF доступны; после fix клиентские записи без customerId → 403 |
| Gateway | Без JWT → 401; реальные GET/POST внутренних API через Gateway → 404 |
| Audit | Сотрудник — actor LOAN_APPROVED, затронутый customer сохранён; клиент — actor CARD_PAYMENT/ACCOUNT_OPENED; amount/currency корректны |
| Процессы / данные | Все 12 собственных проверочных процессов остановлены; три контейнера healthy, volumes/пользовательские данные сохранены |

Итоговый verify выполнялся с -Dtest=!PdfServiceTest -Dsurefire.failIfNoSpecifiedTests=false:
повторный unit-рендер PDF не запускался. Новые PDF только создавались/скачивались в требуемом
сквозном сценарии; независимый повтор визуального рендера и Docker image builds не выполнялись.
После runtime-исправления 400/403 повторены только затронутые тесты и проверки запрета/чтения.

Промежуточные ручные проверки ошибочно использовали /auth/me.id вместо userId и общий список Mailpit:
повтор с правильным полем и адресным поиском подтвердил результат без production-правок.
Реальное несовпадение 400 вместо 403 для EMPLOYEE устранено и проверено повторно.
При одновременном старте всех JVM были медленный старт и предупреждения Hikari о закрытых idle-соединениях;
сервисы восстановили подключения, все дальнейшие реальные сценарии завершились успешно.

Проверочный customerId: 4768f73e-d196-426f-9a09-45993c18200f,
основной accountId: c5758a77-a38d-44e3-b714-0bea6877e4ac,
loanId: a642d26a-1e14-4b56-86ea-fb741270ec69.
Тестовые записи и письма оставлены; существующие записи не удалялись.
Токены/пароли не внесены в репозиторий.

Ограничения: прямые внутренние порты всё ещё доверенные локальные; сценарии восстановления регистрации
между Auth/Customer, все варианты обмена валют и искусственные сетевые таймауты в этом прогоне не проверялись.
Фоновые retries/брокеры/новая инфраструктура не добавлялись.
Ниже — исторические результаты до объединения A/B; их упоминания отсутствующих A API относятся к тем проверкам.



## Дополнение: атрибуция аудита и чтение EMPLOYEE — 02.12.2026

Коррекции поверх 406a840, ветка dev-b. Actor берётся из обязательного X-User-Id публичных
аудируемых изменений; customerId остаётся затронутым клиентом. Добавлены явные безопасные details.
EMPLOYEE читает карты/кредиты/документы по целевому customerId и истории/PDF по ID ресурса.
CUSTOMER не может изменить владельца через query; чужие ресурсы по-прежнему 404.
Точные контракты и обязательные заголовки обновлены в api.md.

Проверки этого дополнения:
- Затронутые unit/MVC-тесты: 19 прошли, 0 failures/errors. Проверены actor/customer,
  безопасные details, подавление ошибок Notification/Audit, employee target, customer ownership
  и запрет сотруднику выпуска карты, оплаты, погашения и создания документа.
- Одна итоговая сборка всего reactor: BUILD SUCCESS, 85 тестов прошли, 0 failures/errors.
  Команда: `.\\mvnw.cmd --batch-mode --no-transfer-progress "-Dtest=!PdfServiceTest" "-Dsurefire.failIfNoSpecifiedTests=false" verify`.
  Два существующих PDF-теста исключены для соблюдения запрета повторного рендера;
  три DB-теста пропущены без opt-in, как и раньше.
- git diff --check: без ошибок. Схемы, миграции, зависимости, Dockerfile и сервисы A не менялись.

Реальный Audit A не запускался: проверена передача AuditEvent через тестовый transport,
не запись в хранилище A. Доверенные заголовки должен формировать Gateway A; JWT здесь не добавлен.
Docker-образы, PDF, базы и Mailpit повторно не проверялись. Ниже сохранены результаты предыдущей задачи.



Windows, JDK 21, Maven Wrapper 3.9.12, существующие PostgreSQL 16 / MongoDB 7 / Mailpit.
Начальная локальная main: 518ca49, совпадала с сохранённой origin/main; git fetch/pull не выполнялись,
свежесть удалённой ветки не подтверждена. Работа ведётся на dev-b. Сервисы A не изменены.

## Успешно

| Проверка | Фактический результат |
| --- | --- |
| Maven verify всего reactor | BUILD SUCCESS, 76 тестов прошли, 3 DB-теста намеренно пропущены без opt-in |
| Отдельные DB-проверки Card/Credit/Limit | 3/3 прошли на существующей PostgreSQL; без HTTP-заглушек A |
| Flyway и Hibernate validate | Модели трёх сервисов соответствуют реальной схеме; Credit V2 применена, V1 не переписана |
| Денежная безопасность | Сохранённый recovery key читается после commit; HTTP-оркестрация вне транзакций; конкурентные завершения создают один кредит и одно погашение; другой ключ не резервирует занятую строку; sourceAccountId сохранён |
| Ограничения | Открытая заявка и активный кредит запрещают новую заявку; чужой график → 404; суммы тела графика точны |
| Compose config --quiet | Exit 0; только PostgreSQL/MongoDB/Mailpit |
| Инфраструктура | Все три контейнера healthy; семь схем auth/customer/account/currency/card/credit/limits; Mongo ping ok:1 |
| MongoDB Notification | POST 201 PENDING; затем FAILED при недоступном Customer; запись прочитана после перезапуска, read обновлён через API |
| MongoDB Document | После рефакторинга прочитаны ранее сохранённые снимки обоих типов; PDF 200 (14550/15010 байт); чужой PDF → 404 |
| PDF unit tests | Выписка и договор с тестовыми данными: извлечение кириллицы, рендер PNG и визуальный просмотр обеих страниц; DejaVu Sans встроен |
| HTTP | Нормальная конфигурация Document/Notification: ping UP, /v3/api-docs 200 |
| Mailpit | UI 200; непосредственная SMTP-отправка и появление письма через API подтверждены |
| Docker | Образы всех шести сервисов B собираются; сервисы A/Compose не менялись |

DB-проверки используют только свои случайные UUID и удаляют собственные тестовые SQL-строки.
Они проверяют локальную фиксацию, а UUID транзакции Account задают в тесте: реальный перевод денег
этими тестами не подтверждён. Никаких новых контейнеров/профилей/скриптов проверки нет.
В MongoDB оставлено тестовое уведомление a4aac772-fdff-42ee-9a9a-41aea885fd69
(customerId bb0abc1e-1a4e-4a3a-b6dc-c56d11625701); никаких пользовательских данных/volumes не удаляли.
Все временные приложения остановлены по собственным PID. Инфраструктура оставлена работающей.

## Сбои проверок и границы результата

Одна повторная Maven-сборка во время Docker-сборок остановилась на 5-секундном таймауте
GatewayRoutingTest (21 тест: 1 timeout). Без изменения Gateway/теста полный повтор после завершения
Docker-сборок прошёл. Начальный compile после переноса MVC-handler в Validation выявил ненужный
DAO-import; он удалён, зависимости БД в Validation не добавлялись.

Проверка через localhost с коротким HTTP-таймаутом не дождалась ответа; прямой 127.0.0.1 сработал.
Промежуточное ручное чтение JSON в PowerShell неверно обработало массив; повтор с разбором
Content подтвердил запись после перезапуска. Исправлений production-кода для этих двух проверок не потребовалось.

Customer, Account и Audit бизнес-endpoints A в локальной базе ветки отсутствуют.
Сквозные реальные оплата/выдача/погашение и создание новых документов с данными A не проверены.
Notification с нормальным Customer URL сохранил FAILED — ожидаемый отказ lookup.
Текущая SMTP-проверка была прямой отправкой, не сквозной Notification-доставкой.

До JPA-рефакторинга предварительная проверка B с временными HTTP-заглушками Customer/Account/Audit
подтвердила сохранение данных и письмо Notification в реальном Mailpit.
Эти результаты со stub не заменяют проверку исправленной JPA-версии с настоящими A-сервисами.
Заглушки и большой предварительный harness удалены; в обычной конфигурации fake-ответов нет.

Сохраняются ограничения MVP: нет JWT и защиты прямых внутренних портов; нет автоматического восстановления
PENDING/PROCESSING после падения, очереди событий или повторной доставки.
Денежную операцию с неизвестным результатом восстанавливают ручным повтором исходного ключа.
Успешный Account с последующим сбоем локального commit требует такого же повтора.
Корректная идемпотентность Account — обязательный внешний контракт.

## Команды повторной проверки

Windows, обычная сборка:

```powershell
.\mvnw.cmd --batch-mode --no-transfer-progress verify
docker compose config --quiet
docker compose up -d --wait
```

Только три небольшие проверки существующей PostgreSQL (без A):

```powershell
.\mvnw.cmd --batch-mode --no-transfer-progress -pl card-service,credit-service,limit-service -am "-Dtest=CardPersistenceSafetyTest,CreditPersistenceSafetyTest,LimitJpaMappingsTest" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dminibank.db.tests=true" test
```

Linux: вместо .\mvnw.cmd используйте sh ./mvnw; остальные аргументы те же.
Созданные тестами PDF: document-service/target/pdf-preview/statement.pdf и agreement.pdf
(рядом PNG), не коммитятся. Команды запуска приложений и Docker build — в README.

## Короткая ручная проверка

1. Запустить инфраструктуру и нужные B JAR по README; проверить /ping и Swagger.
2. Когда A готов: создать ACTIVE/VERIFIED клиента с доходом и собственный MDL-счёт с деньгами.
   Согласовать поля Customer/Account/Audit по api.md.
3. Выпустить карту, оплатить, повторить тот же ключ после блокировки — тот же результат;
   другой клиент не видит карту/операцию (404).
4. Подать/одобрить кредит, повторить одобрение; проверить один Loan и сумму тела графика.
   Погасить ближайшую строку с sourceAccountId, повторить ключ; изменённый source → 409.
5. Создать выписку и договор, открыть PDF/кириллицу, скачать после перезапуска;
   проверить Notification SENT и письмо в Mailpit при работающем Customer.

## Предыдущий scaffold

Ранее на chore/project-scaffold проходили clean verify, 21 Gateway-тест и Compose config.
HTTP-проверка всех 12 scaffold-приложений выполнялась с отключёнными хранилищами:
она подтверждала только ping/маршруты/Swagger, не настоящие БД/SMTP.
Синтаксис Linux Wrapper проверялся Git Bash, полноценного Linux-запуска тогда не было.
Теперь реальные DB/SMTP-проверки перечислены отдельно выше.
