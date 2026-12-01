# MiniBank v2.1

Java 21, Spring Boot 3.5.16, Spring Cloud 2025.0.3, Maven Wrapper 3.9.12.
Корень: `md.mono_bank:mono_bank:1.0-SNAPSHOT`, packaging pom, базовый пакет `md.mono_bank`.

Объединены A (Gateway/Auth/Customer/Account/Currency/Audit) и шесть сервисов B: уведомления, лимиты и кредитная политика, проверки допуска,
виртуальные карты, кредитные заявки/выдача/погашение, PDF-выписка и договор с кириллицей.
Контракты и ограничения интеграции: [docs/api.md](docs/api.md).
Результаты проверок: [docs/validation.md](docs/validation.md).

**Локальная разработка. Auth выдаёт JWT, Gateway проверяет подпись, срок и identity claims.**
Публичные запросы отправляйте через Gateway с Authorization: Bearer <token>.
Gateway удаляет присланные X-User-Id/X-Customer-Id/X-Role и ставит значения из JWT; сервисы доверяют этим заголовкам.
Внутренние API доступны напрямую, Gateway не маршрутизирует /internal/**.
Не публикуйте локальные порты в интернет.

## Требования и инфраструктура

JDK 21, Git, Docker Desktop с Linux engine/Compose v2. Для первой сборки нужен интернет.
Отдельный Maven не нужен. Запускайте только необходимые приложения, обычно с -Xmx256m.

Из корня, одинаково на Windows/Linux:

```sh
docker compose config --quiet
docker compose up -d --wait
docker compose ps
```

PostgreSQL :5432, MongoDB :27017, SMTP :1025, Mailpit UI http://127.0.0.1:8025.
Два DB volume сохраняют данные. Mailpit-письма не сохраняются при пересоздании контейнера.
`infrastructure/init.sql` создаёт семь схем при первом запуске пустого PostgreSQL.
Для существующего volume без схем:

```sh
docker compose exec postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -f /docker-entrypoint-initdb.d/01-schemas.sql'
```

Остановка: `docker compose down`, без удаления volumes.
Миграции Card/Credit/Limit запускаются Flyway при старте приложения. Hibernate только validate.
Применённые миграции не редактируют: добавляют следующие.

## Порты, данные и ответственность

| Модуль | Порт | Кто | Хранилище / зависимости |
| --- | --- | --- | --- |
| api-gateway | 8080 | A | Без БД; маршруты к сервисам |
| auth-service | 8081 | A | PostgreSQL auth |
| customer-service | 8082 | A | PostgreSQL customer |
| account-service | 8083 | A | PostgreSQL account |
| card-service | 8084 | B | PostgreSQL card; Account, Customer, Validation |
| currency-service | 8085 | A | PostgreSQL currency |
| credit-service | 8086 | B | PostgreSQL credit; Account, Limit, Validation |
| limit-service | 8087 | B | PostgreSQL limits; Customer |
| validation-service | 8088 | B | Без БД; Customer |
| document-service | 8089 | B | MongoDB documents; Customer, Account либо Credit при создании |
| notification-service | 8090 | B | MongoDB notifications; Customer и SMTP для письма |
| audit-service | 8091 | A | MongoDB audit_events |

B вызывает Notification/Audit после основных операций; их недоступность не отменяет результат.
Скачивание уже созданного PDF использует только сохранённый снимок MongoDB.
Основные сценарии A/B проверены совместно на реальных PostgreSQL/MongoDB/Mailpit; подробности в docs/validation.md.
Всё изменение балансов выполняет Account. Чужие схемы и коллекции сервисы не читают.
Один PostgreSQL-пользователь владеет семью схемами по ТЗ; это соглашение кода, не изоляция прав БД.

A отвечает за Gateway/Auth/Customer/Account/Currency/Audit; B — за остальные шесть сервисов.
Общие изменения и договорённости в common/docs/api.md ревьюят совместно.
Postman-коллекции появятся отдельно после интеграции бизнес-сценариев.

## Сборка и запуск

Windows PowerShell:

```powershell
.\mvnw.cmd --batch-mode --no-transfer-progress verify
# Для запуска из исходников сначала установить common:
.\mvnw.cmd --batch-mode --no-transfer-progress install
.\mvnw.cmd -pl notification-service spring-boot:run
```

Linux:

```sh
sh ./mvnw --batch-mode --no-transfer-progress verify
sh ./mvnw --batch-mode --no-transfer-progress install
sh ./mvnw -pl notification-service spring-boot:run
```

Можно использовать clean verify для чистой сборки. Не добавляйте -am к spring-boot:run:
common — библиотека без main. Подставьте любой модуль из таблицы.

После сборки, отдельный терминал на каждое приложение, Windows/Linux:

```sh
java -Xmx256m -jar audit-service/target/audit-service-1.0-SNAPSHOT.jar
java -Xmx256m -jar customer-service/target/customer-service-1.0-SNAPSHOT.jar
java -Xmx256m -jar auth-service/target/auth-service-1.0-SNAPSHOT.jar
java -Xmx256m -jar currency-service/target/currency-service-1.0-SNAPSHOT.jar
java -Xmx256m -jar account-service/target/account-service-1.0-SNAPSHOT.jar
java -Xmx256m -jar api-gateway/target/api-gateway-1.0-SNAPSHOT.jar
java -Xmx256m -jar notification-service/target/notification-service-1.0-SNAPSHOT.jar
java -Xmx256m -jar limit-service/target/limit-service-1.0-SNAPSHOT.jar
java -Xmx256m -jar validation-service/target/validation-service-1.0-SNAPSHOT.jar
java -Xmx256m -jar card-service/target/card-service-1.0-SNAPSHOT.jar
java -Xmx256m -jar credit-service/target/credit-service-1.0-SNAPSHOT.jar
java -Xmx256m -jar document-service/target/document-service-1.0-SNAPSHOT.jar
```

Ctrl+C останавливает приложение. Инфраструктура остаётся запущенной.
GET /ping есть на каждом порту; ping не проверяет БД/SMTP.
Swagger: http://127.0.0.1:8090/swagger-ui/index.html, JSON /v3/api-docs; замените порт.
Gateway не агрегирует OpenAPI соседей. Validation имеет только внутренний бизнес-API.

## Настройки

Defaults localhost, minibank/minibank предназначены для локальной разработки, реальных секретов нет.
.env исключён из Git, пример — .env.example. Compose читает .env, Spring Boot — только env/IDE-настройки.
POSTGRES_JDBC_URL — базовый URL без query; сервис добавляет currentSchema.
POSTGRES_USER/POSTGRES_PASSWORD, MONGODB_URI, MAIL_HOST/MAIL_PORT, MAIL_FROM переопределяются через env.
Изменение env не меняет пароль уже созданной PostgreSQL-роли.
SMTP Mailpit без TLS/auth; production-почта в эту конфигурацию не входит.

Windows:

```powershell
$env:POSTGRES_JDBC_URL = 'jdbc:postgresql://127.0.0.1:5432/minibank'
$env:MONGODB_URI = 'mongodb://127.0.0.1:27017/minibank'
$env:CUSTOMER_SERVICE_URL = 'http://127.0.0.1:8082'
```

Linux:

```sh
export POSTGRES_JDBC_URL='jdbc:postgresql://127.0.0.1:5432/minibank'
export MONGODB_URI='mongodb://127.0.0.1:27017/minibank'
export CUSTOMER_SERVICE_URL='http://127.0.0.1:8082'
```

Аналогично ACCOUNT_SERVICE_URL, LIMIT_SERVICE_URL, VALIDATION_SERVICE_URL, CREDIT_SERVICE_URL,
NOTIFICATION_SERVICE_URL, AUDIT_SERVICE_URL. SERVER_PORT задаётся для одного процесса,
SERVER_ADDRESS по умолчанию 127.0.0.1. Notification также поддерживает
CUSTOMER_CONNECT_TIMEOUT_MS/CUSTOMER_READ_TIMEOUT_MS.

## Вход и совместная ручная проверка A/B

Auth и Gateway должны получать одинаковый JWT_SECRET (не меньше 32 байт).
Локальный default задан в application.yml; для другого окружения задайте собственный секрет.
Auth при старте создаёт сотрудника из EMPLOYEE_EMAIL/EMPLOYEE_PASSWORD, только если такого email ещё нет.
Defaults: employee@minibank.md / employee12345, исключительно локальные тестовые данные.
Изменение env не меняет пароль существующего пользователя.

Пример входа, PowerShell:

```powershell
$body = @{ email='employee@minibank.md'; password='employee12345' } | ConvertTo-Json
$auth = Invoke-RestMethod http://127.0.0.1:8080/api/auth/login -Method Post -ContentType application/json -Body $body
$headers = @{ Authorization="Bearer $($auth.token)" }
Invoke-RestMethod http://127.0.0.1:8080/api/customers -Headers $headers
```

Linux:

```sh
curl -H 'Content-Type: application/json' -d '{"email":"employee@minibank.md","password":"employee12345"}' http://127.0.0.1:8080/api/auth/login
# В последующих запросах: -H 'Authorization: Bearer <token>'
```

Регистрация: POST /api/auth/register с email,password,firstName,lastName,birthDate,phone.
Далее: сотрудник PATCH /api/customers/{id}/verify и /financial (monthlyIncome,employmentStatus);
клиент POST /api/accounts {currency:"MDL"}; сотрудник POST /api/accounts/{id}/deposit {amount}
с Idempotency-Key. Карта/кредит/документы — по docs/api.md.
Клиенту не нужно передавать X-* identity-заголовки вручную.
EMPLOYEE читает списки B с явным ?customerId=UUID; его JWT не содержит customerId.
Неизвестный результат денег повторяют с исходным ключом; повторять с новым ключом нельзя.

## Структура и Docker

controller — HTTP/валидация, dto — отдельные API records, service — правила и оркестрация,
repository — доступ к БД, entity — модели/enum, client — типизированные соседние API.
Card/Credit/Limit используют Spring Data JPA/Hibernate и Flyway.
Короткие транзакционные service-beans отделены от HTTP-оркестрации.
Document/Notification используют MongoTemplate только в repositories.
Validation не имеет слоя persistence. common не содержит servlet-зависимостей.

Шесть Dockerfile B работают из корневого контекста:

```sh
docker build -f notification-service/Dockerfile -t minibank/notification-service:dev-b .
```

Для остальных замените notification-service на card-service, credit-service, limit-service,
validation-service либо document-service. Это отдельные образы; Compose запускает только инфраструктуру.
При ручном docker run передайте адреса БД/соседей (на Docker Desktop обычно host.docker.internal)
и опубликуйте порт. localhost внутри контейнера означает сам контейнер.
Dockerfile сервисов A оставлены пустыми.

Совместимость исходного scaffold проверялась по [Spring Cloud](https://spring.io/projects/spring-cloud/#overview),
[Boot 3.5](https://docs.spring.io/spring-boot/3.5/system-requirements.html) и [springdoc](https://springdoc.org/v2/faq.html):
Cloud 2025.0.x — Boot 3.5.x, Java 21 поддержан, springdoc 2.8.x.
Gateway остаётся WebFlux, shared-код не требует MVC.
