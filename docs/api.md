# Внутренние API — начальный реестр v2.1

Источник: разделы 5, 7, 8 и 9 ТЗ MiniBank v2.1 от 01.12.2026.
**Все бизнес-endpoints ниже НЕ РЕАЛИЗОВАНЫ.** Реализованы только ping и OpenAPI/Swagger.
Это основа для согласования A/B до реализации клиентов; TODO обозначает детали, не определённые ТЗ.

## Общие соглашения будущих контрактов

HTTP/JSON, camelCase, UUID, время Instant (ISO-8601 UTC), даты LocalDate.
Деньги BigDecimal (2 знака), курсы 8 знаков, HALF_EVEN.
TODO: точное правило JSON-сериализации decimal, обязательность/nullable полей.

Внутренние POST передают customerId в теле, внутренние GET из ТЗ — id ресурса в пути.
Публичные бизнес-запросы должны получать customerId из доверенного X-Customer-Id;
сейчас доверенная идентификация, JWT и проверка ролей отсутствуют.
Будущая ошибка: {status, code, message, timestamp}; запись ErrorResponse есть в common,
общие обработчики исключений и HTTP-клиенты ещё не написаны.

Будущий проброс 4xx — без искажения; нет ответа/таймаут/5xx → 503 SERVICE_UNAVAILABLE.
Для денежных вызовов Account → 503 OPERATION_RESULT_UNKNOWN и повтор с сохранённым ключом.
Таймауты обычного клиента: 1 секунда подключение, 3 секунды ответ.
Notification/Audit: 1/2 секунды, ошибки только логируются, основной результат не меняется;
событие при этом может потеряться. Это план по ТЗ, реализации пока нет.
Все внутренние вызовы идут напрямую на порт сервиса, мимо Gateway.

## Работающий технический API

Каждый сервис: GET /ping → {"service":"<имя-модуля>","status":"UP"}.
Публичные aliases: /api/gateway/ping, /api/auth/ping, /api/customers/ping,
/api/accounts/ping, /api/cards/ping, /api/currencies/ping, /api/credits/ping,
/api/limits/ping, /api/documents/ping, /api/notifications/ping, /api/audit/ping.
Validation: GET http://localhost:8088/internal/validation/ping, без публичного alias.
Ping не проверяет БД или бизнес-правила. /v3/api-docs и /swagger-ui/index.html — на каждом порту.

## Контракты — не реализованы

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
| Notification, B, 8090 | Бизнес-сервисы | POST /internal/notifications | customerId, type, title, text | TODO ответ, статус создания, id, длины |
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
6. Безопасные поля details Audit без паролей/токенов и форму ACK Notification/Audit.
