# Внутренние API — начальный реестр v2.1

Источник: разделы 5, 7, 8 и 9 ТЗ MiniBank v2.1 от 01.12.2026.
Notification реализован; его точный контракт приведён ниже. Остальные бизнес-endpoints
пока НЕ РЕАЛИЗОВАНЫ; для них работают только ping и OpenAPI/Swagger.
Это основа для согласования A/B до реализации клиентов; TODO обозначает детали, не определённые ТЗ.

## Общие соглашения будущих контрактов

HTTP/JSON, camelCase, UUID, время Instant (ISO-8601 UTC), даты LocalDate.
Деньги BigDecimal (2 знака), курсы 8 знаков, HALF_EVEN.
TODO: точное правило JSON-сериализации decimal, обязательность/nullable полей.

Внутренние POST передают customerId в теле, внутренние GET из ТЗ — id ресурса в пути.
Публичные бизнес-запросы должны получать customerId из доверенного X-Customer-Id;
сейчас доверенная идентификация, JWT и проверка ролей отсутствуют.
Форма ошибки: {status, code, message, timestamp}; запись ErrorResponse есть в common.
Общие обработчики и клиенты остальных сервисов ещё не написаны;
Notification имеет локальный обработчик и Customer HTTP client.

Будущий проброс 4xx — без искажения; нет ответа/таймаут/5xx → 503 SERVICE_UNAVAILABLE.
Для денежных вызовов Account → 503 OPERATION_RESULT_UNKNOWN и повтор с сохранённым ключом.
Таймауты обычного клиента: 1 секунда подключение, 3 секунды ответ.
Для будущих клиентов отправки событий Notification/Audit в common: 1/2 секунды,
ошибки только логируются, основной результат не меняется; событие при этом может потеряться.
Эти клиенты пока не реализованы; Customer client внутри Notification описан ниже.
Все внутренние вызовы идут напрямую на порт сервиса, мимо Gateway.

## Работающий технический API

Каждый сервис: GET /ping → {"service":"<имя-модуля>","status":"UP"}.
Публичные aliases: /api/gateway/ping, /api/auth/ping, /api/customers/ping,
/api/accounts/ping, /api/cards/ping, /api/currencies/ping, /api/credits/ping,
/api/limits/ping, /api/documents/ping, /api/notifications/ping, /api/audit/ping.
Validation: GET http://localhost:8088/internal/validation/ping, без публичного alias.
Ping не проверяет БД или бизнес-правила. /v3/api-docs и /swagger-ui/index.html — на каждом порту.

## Реестр межсервисных контрактов (кроме Notification — не реализованы)

| Владелец | Вызывающий | Метод / путь | Вход по ТЗ | Результат / открытые вопросы |
| --- | --- | --- | --- | --- |
| Customer, A, 8082 | Auth | POST /internal/customers | userId, firstName, lastName, birthDate, phone, email | customerId; TODO полный JSON, статус создания, повтор по userId |
| Customer, A, 8082 | Validation, Limit, Document, Notification | GET /internal/customers/{id} | id клиента | профиль: статус, верификация, доход, дата рождения, email; TODO занятость, имя/фамилия, точные поля |
| Account, A, 8083 | Card, Credit, Document | GET /internal/accounts/{id} | id счёта | владелец, валюта, статус; TODO полный DTO, accountNumber/balance при необходимости |
| Account, A, 8083 | Document | GET /internal/accounts/{id}/statement?from=&to= | id, даты | остаток на начало/конец, операции; TODO границы периода, timezone, структура операций |
| Account, A, 8083 | Card, Credit | POST /internal/accounts/operations | operationId, type, customerId, accountId, amount | операция: 201 новая, 200 повтор, 409 конфликт, 422 отказ; подробнее ниже |
| Currency, A, 8085 | Account | GET /internal/currencies/rates?base=&quote= | коды валют | самый свежий курс пары; TODO DTO, ошибка отсутствующего курса |
| Credit, B, 8086 | Document | GET /internal/credits/loans/{id} | id кредита | данные для договора; TODO владелец, суммы, ставка, срок, график и полный DTO |
| Limit, B, 8087 | Account | GET /internal/limits/operations?currency=MDL | валюта | singleLimit, dailyLimit; TODO полный DTO и ошибки |
| Limit, B, 8087 | Credit | POST /internal/limits/credit-check | customerId, amount, termMonths, annualRate | allowed, maxAmount, monthlyPayment, reasons; TODO типы/ошибки |
| Validation, B, 8088 | Account | POST /internal/validation/transfer | customerId | allowed, reasons; клиент ACTIVE |
| Validation, B, 8088 | Card | POST /internal/validation/card-payment | customerId, cardStatus, cardExpiresOn, accountStatus, currency, amount | allowed, reasons; клиент/карта/счёт ACTIVE, срок не истёк, amount > 0 |
| Validation, B, 8088 | Credit | POST /internal/validation/credit | customerId, accountCurrency, accountOwnedByCustomer, limitAllowed, limitReasons | allowed, reasons; клиент ACTIVE/VERIFIED, свой MDL-счёт, Limit разрешил |
| Notification, B, 8090 | Бизнес-сервисы | POST /internal/notifications | customerId, type, title, text | Реализован: 201, объект уведомления; точный контракт ниже |
| Audit, A, 8091 | Бизнес-сервисы | POST /internal/audit | по модели: serviceName, action, userId, customerId, resourceId, details | TODO точный DTO, nullable поля, кто задаёт id/timestamp, ответ |

### Денежный внутренний контракт Account

```json
{
  "operationId": "7d1f93dd-6666-4444-8888-000000000001",
  "type": "CARD_PAYMENT",
  "customerId": "c2a40000-6666-4444-8888-000000000002",
  "accountId": "1a740000-6666-4444-8888-000000000003",
  "amount": 250.00
}
```

Допустимые type: CARD_PAYMENT, LOAN_DISBURSEMENT, LOAN_REPAYMENT.
Системный счёт выбирает Account, вызывающий его не передаёт.
Первое выполнение → 201; тот же ключ и параметры → 200 с той же операцией.
Другие параметры → 409 IDEMPOTENCY_CONFLICT; 422 означает, что деньги не двигались.
При неизвестном результате нужен повтор с тем же operationId, сохранённым Card/Credit ДО вызова.
Повтор ищется первым, до текущих проверок статуса/баланса.
TODO: формат ответа TransactionResponse: примеры ТЗ используют и id, и transactionId;
не считать их взаимозаменяемыми без согласования.

### Validation и Limit

Validation отвечает HTTP 200 и при обычном бизнес-отказе:

```json
{"allowed": false, "reasons": ["CUSTOMER_BLOCKED"]}
```

Недоступность Customer → 503, а не allowed=true. Validation вызывает только Customer,
не вызывает Account/Card/Credit. Сведения о карте/счёте передаёт инициатор.
TODO: полный enum причин и правило истечения карты в день expiresOn.

Limit сам получает доход, возраст и занятость из Customer, не вызывает Credit.
Причины из ТЗ: INCOME_TOO_LOW, CREDIT_LIMIT_EXCEEDED, PAYMENT_TOO_HIGH, AGE_OUT_OF_RANGE, UNEMPLOYED.
TODO: DTO, единицы annualRate, ошибки неизвестной валюты/клиента.
Document собирает snapshot из Customer + Account либо Credit.
Notification получает email у Customer. Циклические вызовы и чтение чужих схем запрещены.

## Notification — реализованный контракт

Notification :8090 хранит документы в MongoDB `minibank.notifications`.
Поле Java/JSON `id` отображается в MongoDB `_id`; id и customerId — UUID,
в MongoDB используется стандартное представление UUID (BSON subtype 4).
createdAt — Instant в JSON, BSON date в MongoDB (точность до миллисекунд).

### POST /internal/notifications

Вызывается напрямую другими сервисами, через Gateway не маршрутизируется.
Тело JSON:

```json
{
  "customerId": "58d94366-a152-4a0e-b010-5af374bbb61a",
  "type": "WELCOME",
  "title": "Добро пожаловать",
  "text": "Ваш профиль создан."
}
```

Обязательны все четыре поля. customerId — UUID; type — одно из WELCOME, TRANSFER,
CARD_PAYMENT, LOAN_APPROVED, LOAN_REPAID, DOCUMENT_READY.
title — непустая строка до 200 символов без CR/LF; text — непустая строка до 10000 символов.
Ограничения длин — локальные договорённости реализации, в ТЗ точные длины не заданы.
Начальные read/emailStatus/createdAt/id задаёт сервис, не вызывающая сторона.

Успешный ответ: **201 Created**, снимок только что сохранённого уведомления:

```json
{
  "id": "11111111-2222-4333-8444-555555555555",
  "customerId": "58d94366-a152-4a0e-b010-5af374bbb61a",
  "type": "WELCOME",
  "title": "Добро пожаловать",
  "text": "Ваш профиль создан.",
  "read": false,
  "emailStatus": "PENDING",
  "createdAt": "2026-12-01T20:30:00Z"
}
```

**PENDING — минимальное расширение v2.1**: начальное состояние, пока одна попытка
доставки ожидает выполнения или выполняется. После сохранения отдельный @Async bean
получает email у Customer, отправляет plain-text письмо и обновляет статус на SENT/FAILED.
201 подтверждает сохранение, а не отправку письма. Ответ остаётся снимком PENDING,
даже если фоновая попытка успела завершиться; текущий статус виден через GET списка.

Ошибки Customer (включая 4xx, 5xx, таймаут, неверный JSON/email) и SMTP не удаляют уведомление
и не изменяют результат принятого создания. При переполнении очереди статус записывается
как FAILED, создание всё равно принято. Повтор POST создаёт новое уведомление:
идемпотентность и повторы отправки не реализованы.

### GET /api/notifications

Обязателен заголовок `X-Customer-Id: <UUID>`.
**200 OK**: JSON-массив объектов с теми же полями, что в ответе создания; без данных других клиентов.
Порядок: createdAt по убыванию, при равенстве — id по убыванию. Если уведомлений нет — [].
Параметр customerId в query не меняет владельца выборки. Пагинации пока нет.

### PATCH /api/notifications/{id}/read

id — UUID в пути, владелец — только из обязательного X-Customer-Id.
Тело не требуется. **200 OK**: обновлённый объект уведомления с read=true.
Повторная отметка уже прочитанного уведомления также возвращает 200.
Отсутствующее и чужое уведомления дают одинаковый **404 NOT_FOUND**.
Проверка владельца и изменение выполняются одной операцией MongoDB.
Обновление статуса письма не перезаписывает поле read.

### Ошибки Notification

Все ошибки имеют форму существующего ErrorResponse:

```json
{
  "status": 404,
  "code": "NOT_FOUND",
  "message": "Notification not found",
  "timestamp": "2026-12-01T20:30:00Z"
}
```

| HTTP | code | Когда |
| --- | --- | --- |
| 400 | INVALID_REQUEST | Неверный JSON/UUID/type, нарушение ограничений тела, отсутствующий или неверный X-Customer-Id |
| 404 | NOT_FOUND | Ресурс отсутствует или принадлежит другому клиенту |
| 405 | METHOD_NOT_ALLOWED | Метод не поддерживается |
| 415 | UNSUPPORTED_MEDIA_TYPE | Неверный Content-Type |
| 503 | SERVICE_UNAVAILABLE | Ошибка доступа к MongoDB до принятия создания или при чтении/отметке |
| 500 | INTERNAL_ERROR | Неожиданная внутренняя ошибка |

Обработчик MVC находится только в notification-service. Общий ErrorResponse не изменён,
новых зависимостей MVC/WebFlux в common нет.
Аутентификация/JWT отсутствуют: X-Customer-Id пока является доверенным только по соглашению
локальной разработки, клиент технически может подставить чужой UUID.

### Требуемый Customer API и настройки доставки

Notification использует `GET <services.customer-url>/internal/customers/{customerId}`.
Минимальный успешный ответ Customer — **200 OK**, JSON с одним обязательным для Notification полем:

```json
{"email": "customer@example.test"}
```

email должен содержать один корректный непустой почтовый адрес.
Остальные поля Customer игнорируются. Пустое тело, отсутствие/некорректность email
и любой HTTP-отказ приводят к FAILED в фоне, а не ошибке принятого POST.
Бизнес-endpoint Customer пока не реализован; реальная интеграция с ним ещё предстоит.

Конфигурация: CUSTOMER_SERVICE_URL (по умолчанию http://localhost:8082),
CUSTOMER_CONNECT_TIMEOUT_MS (1000), CUSTOMER_READ_TIMEOUT_MS (3000); таймауты строго положительные.
SMTP использует существующие MAIL_HOST/MAIL_PORT и конечные timeout 1000/3000/3000 мс.
MAIL_FROM — отправитель, по умолчанию noreply@minibank.local.
Два потока доставки, очередь до 100 задач; всё работает внутри процесса, без брокера.
Нет retries, schedulers или восстановления после сбоя процесса.
При остановке/падении процесса либо ошибке записи финального статуса PENDING может остаться.
Даже если письмо доставлено, запись SENT может не выполниться при отказе MongoDB;
автоматической повторной отправки нет.


### Ручная проверка

Поднимите существующую инфраструктуру и запустите Notification:

```powershell
docker compose up -d --wait
.\mvnw.cmd --batch-mode --no-transfer-progress -pl notification-service -am package
java -Xmx256m -jar notification-service/target/notification-service-1.0-SNAPSHOT.jar
```

Linux: вместо Maven-команды используйте
`sh ./mvnw --batch-mode --no-transfer-progress -pl notification-service -am package`.
Приложение запускается в отдельном терминале. Пример PowerShell в другом терминале:

```powershell
$customerId = '58d94366-a152-4a0e-b010-5af374bbb61a'
$body = @{ customerId=$customerId; type='WELCOME'; title='Local check'; text='Hello from MiniBank' } | ConvertTo-Json
$n = Invoke-RestMethod -Method Post -Uri http://localhost:8090/internal/notifications -ContentType application/json -Body $body
Invoke-RestMethod -Uri http://localhost:8090/api/notifications -Headers @{ 'X-Customer-Id'=$customerId }
Invoke-RestMethod -Method Patch -Uri "http://localhost:8090/api/notifications/$($n.id)/read" -Headers @{ 'X-Customer-Id'=$customerId }
```

Linux:

```sh
curl -i -H 'Content-Type: application/json' -d '{"customerId":"58d94366-a152-4a0e-b010-5af374bbb61a","type":"WELCOME","title":"Local check","text":"Hello from MiniBank"}' http://localhost:8090/internal/notifications
curl -H 'X-Customer-Id: 58d94366-a152-4a0e-b010-5af374bbb61a' http://localhost:8090/api/notifications
# Подставьте id из ответа POST:
curl -X PATCH -H 'X-Customer-Id: 58d94366-a152-4a0e-b010-5af374bbb61a' http://localhost:8090/api/notifications/NOTIFICATION_ID/read
```

Без реализованного Customer уведомление сохранится, а emailStatus перейдёт в FAILED.
Для ручного SENT нужен реальный Customer или временная внешняя заглушка, отвечающая
200 с `{"email":"recipient@example.test"}`; перед запуском приложения задайте
CUSTOMER_SERVICE_URL её адресом. Никакой заглушки в production-коде нет.
Письмо проверяйте в http://localhost:8025. Другой X-Customer-Id не должен видеть уведомление
и должен получить 404 при попытке отметить его прочитанным.

## Публичные маршруты Gateway

| Prefix | Целевой сервис |
| --- | --- |
| /api/auth/** | Auth :8081 |
| /api/customers/** | Customer :8082 |
| /api/accounts/**, /api/transfers/**, /api/transactions/** | Account :8083 |
| /api/cards/** | Card :8084 |
| /api/currencies/** | Currency :8085 |
| /api/credits/** | Credit :8086 |
| /api/limits/** | Limit :8087 |
| /api/documents/** | Document :8089 |
| /api/notifications/** | Notification :8090 |
| /api/audit/** | Audit :8091 |

Включены точные пути без завершающего /. Маршруты не переписывают путь.
У Gateway свой /api/gateway/ping. Нет публичного Validation API, catch-all или маршрута /internal.
Наличие маршрута не означает наличие бизнес-контроллера.
JWT/роли — отдельная задача: сейчас без токена не ожидается 401.

## До реализации согласовать A/B

1. Полные JSON DTO, nullable поля, тип decimal, статусы/коды ошибок.
2. Формат TransactionResponse и параметры сравнения повторной операции.
3. Идемпотентность Customer и повтор после сбоя регистрации между Auth/Customer.
4. Границы from/to, timezone и ограничение выписки 31 день.
5. Пагинацию, список операций, DTO кредитного договора.
6. Безопасные поля details Audit без паролей/токенов и форму ACK Audit (Notification описан выше).
