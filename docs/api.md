# API MiniBank v2.1

Реализована сторона B: Notification, Limit, Validation, Card, Credit, Document.
Объединена реализация A из origin/feature/developer-a (56418b7). Основные сценарии проверены на реальных A/B.
Swagger: `http://localhost:<port>/swagger-ui/index.html`, JSON: `/v3/api-docs`.

## Общие соглашения

JSON camelCase, UUID, Instant UTC, LocalDate ISO, суммы — JSON numbers/BigDecimal с максимум двумя знаками.
Денежное округление HALF_EVEN. Годовая ставка в процентах: `14` означает 14%.
Для календарных расчётов используется Europe/Chisinau.

Клиентские операции B требуют `X-Customer-Id: <UUID>` и `X-Role: CUSTOMER`.
Действия сотрудника требуют `X-Role: EMPLOYEE`; неизвестная/неподходящая роль → 403.
Отсутствующий обязательный заголовок → 400; чужой ресурс → 404.
Публичное чтение кредитных продуктов и операционных лимитов не требует этих заголовков.
Auth выдаёт JWT; Gateway проверяет подпись/expiration/UUID sub, известную роль и customerId для CUSTOMER.
Публичный запрос требует Authorization: Bearer <token>, кроме register/login и ping.
Gateway заменяет X-User-Id/X-Customer-Id/X-Role значениями токена. Прямые порты и внутренние API доверяют локальной сети.
Gateway не маршрутизирует `/internal/**`; внутренние вызовы идут напрямую.

Ошибка B: `{"status":422,"code":"...","message":"...","timestamp":"..."}`.
400 — неверный ввод, 403 — роль, 404 — отсутствующий/чужой ресурс, 409 — конфликт,
422 — бизнес-отказ, 503 — недоступность зависимости/хранилища.
Обычные клиенты: connect 1 с/read 3 с; уведомления и аудит: 1/2 с.
Внешние 4xx сохраняются; сетевые ошибки/5xx/некорректный ответ → 503.
Ошибки Notification/Audit после фиксации основной операции только логируются.

## Уточнения доступа и аудита B (раздел 7.4)

Все публичные операции B, создающие аудит, дополнительно требуют доверенный
`X-User-Id: UUID`: выпуск/блокировка/разблокировка/оплата карты; создание/изменение продукта,
подача/отклонение/одобрение заявки, погашение; создание документа; изменение лимитов/политики.
Отсутствующий или некорректный X-User-Id → 400 до выполнения операции.
Gateway подставляет реальный userId из sub токена; клиент не должен задавать X-* вручную.

AuditEvent.userId — действующий пользователь; customerId — затронутый клиент, в том числе
при решении сотрудника по его кредиту/карте. Для глобальных настроек/продукта customerId=null.
details содержит только явно выбранные поля: amount/currency/status для денег,
status для карты/заявки, type/status для документа, параметры изменённых лимитов/продукта.
Пароли, токены, содержимое PDF и снимки документов в аудит не попадают.
Сбои Notification/Audit по-прежнему не отменяют зафиксированную операцию.
При восстановлении операции actor — пользователь запроса, завершившего её;
готовый повтор не создаёт повторное событие завершения.

Чтение EMPLOYEE не требует X-Customer-Id и не использует его как цель:

- GET /api/cards?customerId=UUID
- GET /api/credits/loans?customerId=UUID
- GET /api/documents?customerId=UUID

В этих трёх списках customerId для EMPLOYEE обязателен; без него 400.
Существующий GET /api/credits/applications для EMPLOYEE по-прежнему возвращает все заявки.
Истории и PDF адресуются самим ресурсом, без target-параметра:
GET /api/cards/{id}/payments, GET /api/credits/loans/{id}/schedule,
GET /api/credits/loans/{id}/repayments, GET /api/documents/{id}/pdf.
Для EMPLOYEE это чтение любого существующего ресурса; отсутствующий → 404.

CUSTOMER во всех этих запросах обязан передать свой X-Customer-Id.
Query customerId игнорируется для CUSTOMER: списки фильтруются только заголовком,
ресурс по ID проверяется на владение; чужой → 404 даже с customerId владельца в query.
Неизвестная роль → 403. Расширение чтения не даёт EMPLOYEE права выпуска карты,
оплаты, погашения, подачи клиентской заявки или создания документа (403).
JWT проверяется на Gateway. Прямые порты не публикуют; аутентификации внутренних вызовов пока нет.

## Notification :8090

| Метод / путь | Тело / результат |
| --- | --- |
| POST /internal/notifications | `{customerId,type,title,text}` → 201 Notification |
| GET /api/notifications | 200 Notification[] только вызывающего, новые первыми |
| PATCH /api/notifications/{id}/read | Без тела → 200 Notification; отсутствующий/чужой → 404 |

Notification: `{id,customerId,type,title,text,read,emailStatus,createdAt}`.
type: WELCOME, TRANSFER, CARD_PAYMENT, LOAN_APPROVED, LOAN_REPAID, DOCUMENT_READY.
title — 1..200 символов без CR/LF, text — 1..10000, UUID/type обязательны.
Начальный `PENDING` — минимальное расширение ТЗ; после одной асинхронной попытки `SENT` либо `FAILED`.
Запись MongoDB `notifications` сохраняется до вызова отдельного async-bean.
201 не означает доставку письма; ответ может ещё содержать PENDING.
Ошибка Customer/SMTP не удаляет запись и не отменяет создание. При падении процесса/ошибке
записи статуса PENDING может остаться: фонового восстановления и повторов нет.

## Limit :8087

| Метод / путь | Доступ, вход → ответ |
| --- | --- |
| GET /api/limits/operations | 200 OperationLimit[] |
| GET /internal/limits/operations?currency=MDL | 200 OperationLimit, неизвестная валюта → 404 |
| PUT /api/limits/operations/{currency} | EMPLOYEE, `{singleLimit,dailyLimit}` → 200 OperationLimit |
| GET /api/limits/credit-policy | EMPLOYEE → 200 CreditPolicy |
| PUT /api/limits/credit-policy | EMPLOYEE, CreditPolicy → 200 CreditPolicy |
| GET /api/limits/calculations?customerId=&limit=20 | EMPLOYEE → 200 Calculation[], новые первыми; limit 1..100 |
| POST /internal/limits/credit-check | `{customerId,amount,termMonths,annualRate}` → 200 Decision |

OperationLimit: `{currency,singleLimit,dailyLimit}`, positive, singleLimit ≤ dailyLimit.
CreditPolicy: `{minAge,maxAge,minIncome,incomeMultiplier,maxAmount,maxPaymentShare}`;
minAge ≤ maxAge, доля в (0,1]. Decision: `{allowed,maxAmount,monthlyPayment,reasons}`.
Calculation: `{id,customerId,amount,termMonths,annualRate,monthlyIncome,age,employmentStatus,maxAmount,monthlyPayment,allowed,reasons,createdAt}`.
Доход/дата рождения/занятость берутся у Customer. Максимум = min(доход × multiplier, policy.maxAmount).
Платёж — аннуитетный. Причины: AGE_OUT_OF_RANGE, INCOME_TOO_LOW, UNEMPLOYED,
CREDIT_LIMIT_EXCEEDED, PAYMENT_TOO_HIGH. Обычный отказ → 200 allowed=false с сохранением истории.
Недоступность Customer → 503, расчёт не выдумывается.

Начальные лимиты MDL 10000/20000, EUR и USD 500/1000.
Политика: 18..65 лет, доход ≥3000, multiplier 10, максимум 200000, доля платежа 0.4.
Limit хранит настройки, а фактическое применение операционных лимитов к списаниям — ответственность Account.

## Validation :8088

Все три POST возвращают 200 `{allowed,reasons}`, включая бизнес-отказ. Зависимость Customer → 503 при недоступности.
Базы данных нет. Сведения о счёте/карте передаёт доверенный инициатор.

| Путь | Тело / правила |
| --- | --- |
| /internal/validation/transfer | `{customerId}`; Customer ACTIVE |
| /internal/validation/card-payment | `{customerId,cardStatus,cardExpiresOn,accountStatus,currency,amount}`; ACTIVE клиент/карта/счёт, неистёкшая карта, MDL/EUR/USD, amount >0 |
| /internal/validation/credit | `{customerId,accountCurrency,accountOwnedByCustomer,limitAllowed,limitReasons}`; ACTIVE/VERIFIED клиент, свой MDL-счёт, Limit allowed |

День expiresOn включён. Причины дополнительно к Limit: CUSTOMER_BLOCKED, CUSTOMER_UNVERIFIED,
CARD_BLOCKED, CARD_EXPIRED, ACCOUNT_BLOCKED, UNSUPPORTED_CURRENCY, AMOUNT_NOT_POSITIVE,
ACCOUNT_NOT_OWNED, ACCOUNT_CURRENCY_NOT_MDL, CREDIT_LIMIT_REJECTED.

## Card :8084

| Метод / путь | Доступ, тело → ответ |
| --- | --- |
| POST /api/cards | CUSTOMER, `{accountId}` → 201 Card |
| GET /api/cards | CUSTOMER свои / EMPLOYEE по ?customerId=UUID → 200 Card[] |
| PATCH /api/cards/{id}/block | CUSTOMER, без тела → 200 Card |
| PATCH /api/cards/{id}/unblock | EMPLOYEE, без тела → 200 Card |
| POST /api/cards/{id}/payments | CUSTOMER, `Idempotency-Key: UUID`, `{amount,merchant}` → 200 Payment |
| GET /api/cards/{id}/payments | CUSTOMER свои / EMPLOYEE любые по id карты → 200 Payment[], новые первыми |

Card: `{id,customerId,accountId,cardNumber,last4,holderName,status,expiresOn,createdAt}`.
Виртуальный номер VIRTUAL-000001 (последовательность), срок 3 года, CVV/PAN реального банка нет.
status ACTIVE/BLOCKED. Выпуск проверяет владение и ACTIVE счёт у Account.
Payment: `{id,operationId,customerId,cardId,accountId,amount,currency,merchant,status,transactionId,errorStatus,rejectReason,errorMessage,createdAt}`.
amount >0, merchant 1..200. Статусы PROCESSING/COMPLETED/REJECTED.
Списание делает Account. До вызова сохранены UUID операции и все параметры восстановления.
Повтор с другим cardId/amount/merchant → 409 IDEMPOTENCY_CONFLICT; чужой ключ → 404.

## Credit :8086

| Метод / путь | Доступ, тело → ответ |
| --- | --- |
| GET /api/credits/products | 200 Product[] |
| POST /api/credits/products | EMPLOYEE, Product без id → 201 Product |
| PUT /api/credits/products/{id} | EMPLOYEE, Product без id → 200 Product |
| POST /api/credits/applications | CUSTOMER, `{productId,accountId,amount,termMonths}` → 201 Application |
| GET /api/credits/applications | CUSTOMER свои / EMPLOYEE все → 200 Application[] |
| POST /api/credits/applications/{id}/reject | EMPLOYEE, `{reason}` → 200 Application |
| POST /api/credits/applications/{id}/approve | EMPLOYEE, без тела → 200 Loan; повтор возвращает тот же Loan |
| GET /api/credits/loans | CUSTOMER свои / EMPLOYEE по ?customerId=UUID → 200 Loan[] |
| GET /api/credits/loans/{id}/schedule | CUSTOMER свои / EMPLOYEE любые по id кредита → 200 Schedule[] по номеру |
| GET /api/credits/loans/{id}/repayments | CUSTOMER свои / EMPLOYEE любые по id кредита → 200 Repayment[], новые первыми |
| POST /api/credits/loans/{id}/repayments | CUSTOMER, `Idempotency-Key: UUID`, `{sourceAccountId}` → 200 Repayment |
| GET /internal/credits/loans/{id} | 200 LoanDetails для Document; отсутствие → 404 |

Product: `{id,code,name,annualRate,minAmount,maxAmount,minTerm,maxTerm,active}`.
Начальный CONSUMER: 14%, 1000..100000 MDL, 6..36 месяцев.
Application: `{id,customerId,productId,accountId,amount,termMonths,annualRate,productName,status,rejectionReason,errorStatus,errorMessage,disbursementOperationId,createdAt}`.
Статусы UNDER_REVIEW/REJECTED/DISBURSING/APPROVED/DISBURSEMENT_FAILED.
Допустимый бизнес-отказ при подаче сохраняет REJECTED и возвращает 201; недоступность зависимостей → 503.
Отказ при одобрении сохраняется; endpoint возвращает 409 APPLICATION_REJECTED.
Продуктовые условия снимком сохраняются при подаче; при одобрении повторно проверяется допуск.
Заявка в другом состоянии → 409; определённый отказ Account при выдаче сохраняет DISBURSEMENT_FAILED и исходную ошибку.

Loan: `{id,applicationId,customerId,accountId,principal,annualRate,termMonths,monthlyPayment,remainingDebt,status,disbursementTransactionId,startedAt}`.
LoanDetails: `{id,customerId,accountId,productName,principal,annualRate,termMonths,monthlyPayment,remainingDebt,status,startedAt,schedule}`.
Schedule: `{id,loanId,number,dueDate,principalPart,interestPart,total,paid}`.
remainingDebt — сумма всех неоплаченных total, включая проценты. Loan ACTIVE/REPAID.
Repayment: `{id,loanId,scheduleId,customerId,operationId,sourceAccountId,amount,status,transactionId,errorStatus,rejectReason,errorMessage,createdAt}`.
Repayment PROCESSING/COMPLETED/REJECTED. Сумма вычисляется сервером: ближайшая неоплаченная строка целиком,
без частичного платежа/переплаты/досрочного пересчёта. Другие loanId/sourceAccountId при повторе ключа → 409.
Отказ Account сохраняется и возвращается; другой ключ можно использовать после определённого отказа.

Аннуитет с месячной ставкой annualRate/1200, HALF_EVEN, последняя строка корректирует тело до точной суммы кредита.
График проверяется до выдачи: неоплачиваемые нулевые строки → INVALID_LOAN_SCHEDULE.
Якорь графика/даты выдачи сохраняется при переходе DISBURSING, поэтому повтор после полуночи его не меняет.
Flyway V2 добавляет якорь без изменения V1; для старых записей использует дату существующего кредита,
а при её отсутствии — createdAt заявки как историческое приближение.

### Восстановление денежных операций

Card/Credit сначала проверяют существующий ключ, владельца и исходные параметры, затем изменяемые условия.
Ключ и запрос фиксируются отдельной короткой транзакцией до HTTP; HTTP выполняется без DB-транзакции.
5xx/таймаут/неполный ACK → 503 OPERATION_RESULT_UNKNOWN; PROCESSING/DISBURSING сохраняются.
Клиент вручную повторяет исходный запрос с тем же ключом (одобрение — с тем же id заявки).
Новый ключ после неизвестного результата использовать нельзя. Автоматических повторов нет.
Промежуточные 409 OPERATION_IN_PROGRESS/ALREADY_PROCESSING/OPERATION_RESULT_UNKNOWN тоже не становятся отказом.

Короткие транзакции с блокировками и условием состояния обеспечивают однократное локальное завершение.
Credit использует общий advisory lock на customerId для подачи/одобрения/погашения; частичные уникальные индексы
дополнительно защищают открытую заявку, активный кредит и резерв строки графика. Разные ключи не зарезервируют
одну строку; пока погашение PROCESSING, следующий платёж по этому кредиту → 409 REPAYMENT_IN_PROGRESS.
Это требует корректной идемпотентности Account; распределённой транзакции нет.
Notification/Audit вызываются после commit только победителем завершения; при сбое/падении процесса событие может потеряться.

## Document :8089

| Метод / путь | Вход → ответ |
| --- | --- |
| POST /api/documents | CUSTOMER, `{type,sourceId,from,to}` → 201 DocumentSummary |
| GET /api/documents | CUSTOMER свои / EMPLOYEE по ?customerId=UUID → 200 DocumentSummary[], новые первыми |
| GET /api/documents/{id}/pdf | CUSTOMER свои / EMPLOYEE любые по id → 200 application/pdf, attachment; отсутствующий/чужой для CUSTOMER → 404 JSON ErrorResponse |

type STATEMENT (sourceId счёта, from/to обязательны, 1..31 календарный день включительно) либо
CREDIT_AGREEMENT (sourceId кредита, from/to отсутствуют).
DocumentSummary: `{id,customerId,type,sourceId,periodFrom,periodTo,createdAt}`.
В MongoDB `documents` хранится снимок данных, PDF строится из него без повторного обращения к A.
Thymeleaf XML → OpenHTMLtoPDF, встроен DejaVu Sans с лицензией и кириллицей.
Это учебные документы, юридическая значимость не заявляется.

## Согласованные контракты A после интеграции

Ниже фактические поля A, используемые B. Дополнительные JSON-поля допускаются.

| Метод / путь | Обязательные поля для B |
| --- | --- |
| GET Customer :8082 /internal/customers/{id} | Notification: email. Card/Document: firstName,lastName. Validation: status ACTIVE/BLOCKED, verificationStatus VERIFIED/UNVERIFIED. Limit: birthDate,monthlyIncome (≥0),employmentStatus EMPLOYED/SELF_EMPLOYED/UNEMPLOYED/STUDENT/RETIRED |
| GET Account :8083 /internal/accounts/{id} | customerId,currency MDL/EUR/USD,status ACTIVE/BLOCKED/CLOSED; Document дополнительно accountNumber |
| GET Account /internal/accounts/{id}/statement?from=&to= | openingBalance,closingBalance,transactions: [{createdAt,type,amount,currency,description?}]. from/to включены, максимум 31 день; границы Europe/Chisinau |
| POST Account /internal/accounts/operations | запрос ниже; ответ 201 новая / 200 повтор, TransactionResponse с UUID id; B также понимает transactionId из примеров ТЗ |
| POST Audit :8091 /internal/audit | `{serviceName,action,userId:UUID|null,customerId:UUID|null,resourceId:UUID|null,details:{}}`; любой 2xx, включая 204 |

Account запрос: `{operationId,type,customerId,accountId,amount}`.
type CARD_PAYMENT / LOAN_DISBURSEMENT / LOAN_REPAYMENT. amount >0.
Account выбирает системный счёт и атомарно меняет баланс; проверяет владельца, ACTIVE, валюту
(MDL для кредита), доступные средства/лимиты. B не читает чужую схему и не меняет баланс.
Тот же ключ и параметры → та же транзакция до новых проверок статуса/баланса;
другие параметры → 409 IDEMPOTENCY_CONFLICT; определённый отказ → деньги не двигались.
Account использует id как transactionId. B сохраняет совместимость с обоими именами из ТЗ,
но не считает противоречивый ACK успехом. Enum занятости и VERIFIED/UNVERIFIED совпадают.
Публичные события имеют actor; технические внутренние события Account могут иметь userId=null.
После ожидания блокировок Account повторно ищет operationId до проверок статуса/баланса/лимитов,
затем возвращает исходную операцию через сравнение параметров вне откатываемой попытки.

Другие внутренние контракты A: Auth → POST /internal/customers
(userId,firstName,lastName,birthDate,phone,email); Account → GET /internal/currencies/rates?base=&quote=.
DTO реализованы в A. Полный сценарий восстановления регистрации при сбое между Customer и Auth не проверялся.

## Публичный API A для сквозного запуска

| Метод / путь | Доступ / вход → ответ |
| --- | --- |
| POST /api/auth/register | Без токена, {email,password,firstName,lastName,birthDate,phone} → 201 {token,tokenType,expiresInSeconds,userId,customerId,role} |
| POST /api/auth/login | Без токена, {email,password} → 200 тот же AuthResponse |
| GET /api/auth/me | JWT → {userId,email,role,customerId}; поле называется userId, не id |
| GET /api/customers/me | CUSTOMER → CustomerResponse |
| GET /api/customers, /api/customers/{id} | EMPLOYEE → список/профиль |
| PATCH /api/customers/{id}/verify | EMPLOYEE, без тела → профиль VERIFIED |
| PATCH /api/customers/{id}/financial | EMPLOYEE, {monthlyIncome,employmentStatus} → профиль |
| POST /api/accounts | CUSTOMER, {currency} → 201 AccountResponse |
| GET /api/accounts/{id} | CUSTOMER свой / EMPLOYEE любой клиентский → AccountResponse |
| POST /api/accounts/{id}/deposit | EMPLOYEE, Idempotency-Key UUID, {amount} → 201 TransactionResponse / 200 повтор |
| GET /api/audit?customerId=&action=&size= | EMPLOYEE → {content,page,size,total} |

AccountResponse содержит id,customerId,accountNumber,currency,balance,type,status,createdAt.
StatementResponse дополнительно содержит accountId/from/to, openingBalance/closingBalance и transactions.
TransactionResponse: id,operationId,type,sourceAccountId,targetAccountId,amount,currency,
targetAmount,targetCurrency,exchangeRate,description,createdAt.
Для principal-сценария MDL фактический контракт подходит Document без изменения DTO B.
Публичные Account open/transfer/exchange теперь передают actor из X-User-Id в Audit,
как и deposit; сам Audit не изменён.

Gateway сохраняет маршруты /api/auth, /api/customers, /api/accounts, /api/transfers, /api/transactions,
/api/cards, /api/currencies, /api/credits, /api/limits, /api/documents, /api/notifications, /api/audit.
Все сервисы сохраняют GET /ping; Validation — также /internal/validation/ping.
