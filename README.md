# MiniBank — инфраструктурный каркас v2.1

Java 21, Spring Boot 3.5.16, Spring Cloud 2025.0.3, Maven 3.9.12.
Координаты корня сохранены: `md.mono_bank:mono_bank:1.0-SNAPSHOT`, packaging `pom`.
Базовый пакет — `md.mono_bank`, вместо `md.minibank` в примере ТЗ.

**Только для локальной разработки: аутентификация и авторизация не реализованы.**
JWT, роли и проверка подлинности заголовков пользователя отсутствуют.
Из бизнес-API реализован Notification; остальные сервисы пока остаются каркасами.
Ping доступен без токена. Сервисы доступны напрямую на локальных портах.
404 для /internal/** на Gateway — ограничение маршрутов, а не полноценная защита.
Не публикуйте scaffold и инфраструктуру в интернете.

## Состав и версии

Корневой Maven reactor, библиотека common и 12 независимо запускаемых приложений.
У каждого приложения: entry point, application.yml, GET /ping, OpenAPI, Swagger UI.
В common — транспортные записи PingResponse и ErrorResponse без зависимости от MVC/WebFlux.
Подготовлены controller/service/repository/entity/dto/client/config там, где нужны;
пустые директории сохраняются через .gitkeep, без фиктивных Java-классов.
Бизнес-таблицы, seed-данные, регистрация, JWT, движения денег, карты, кредитные процессы,
генерация PDF пока не реализованы. Notification уже сохраняет уведомления,
возвращает их владельцу и асинхронно отправляет plain-text письма. Customer пока не реализован:
без его внутреннего API письмо получает статус FAILED, а уведомление сохраняется.
Контракты и настройки Notification: [docs/api.md](docs/api.md).

Совместимость проверена по официальным источникам:

- [Spring Cloud](https://spring.io/projects/spring-cloud/#overview): 2025.0.x соответствует Boot 3.5.x.
- [Release notes](https://github.com/spring-cloud/spring-cloud-release/wiki/Spring-Cloud-2025.0-Release-Notes): Cloud 2025.0.3 включает Gateway 4.3.5.
- [Spring Boot 3.5](https://docs.spring.io/spring-boot/3.5/system-requirements.html): Java 21 поддерживается.
- [springdoc](https://springdoc.org/v2/faq.html): Boot 3.5 совместим с 2.8.x; закреплена 2.8.17.

Gateway использует WebFlux starter spring-cloud-starter-gateway-server-webflux
и префикс spring.cloud.gateway.server.webflux. MVC starter в него не включается.
Версии зависимостей централизованы в root POM и BOM.

## Требования

JDK 21 (проверьте java -version/JAVA_HOME), Git, Docker Desktop с работающим Linux engine
и Compose v2. Для первого запуска Wrapper/зависимостей нужен интернет.
Отдельный Maven не нужен. Linux Wrapper требует POSIX shell и curl/wget, Windows — PowerShell.
IntelliJ IDEA и Postman — по желанию.
Для всех приложений потребуется несколько ГБ памяти; запускайте только нужные,
с ограничением JVM -Xmx256m.

## Инфраструктура

Из корня, Windows PowerShell:

```powershell
# Не перезаписывайте существующий .env со своими настройками.
Copy-Item .env.example .env
docker compose config --quiet
docker compose up -d --wait
docker compose ps
```

Linux:

```sh
cp .env.example .env
docker compose config --quiet
docker compose up -d --wait
docker compose ps
```

Копирование .env необязательно: defaults уже заданы. Compose запускает только PostgreSQL,
MongoDB и Mailpit; Java-приложения работают на хосте. В каталогах 12 приложений лежат пустые
Dockerfile — намеренные заготовки для будущей контейнеризации. Они не используются Compose;
сборка образов приложений пока не реализована. Порты привязаны к 127.0.0.1:

| Компонент | Порт | Данные |
| --- | --- | --- |
| PostgreSQL 16 | 5432 | БД minibank; persistent volume pg_data |
| MongoDB 7 | 27017 | БД minibank; persistent volume mongo_data |
| Mailpit SMTP | 1025 | Локальный приём писем |
| Mailpit UI | 8025 | http://localhost:8025 |

У всех контейнеров есть healthcheck. Mailpit не сохраняет письма между пересозданиями.
init.sql создаёт только семь схем, автоматически при первом старте с пустым PostgreSQL volume.
Для существующего volume примените идемпотентный скрипт явно (одинаково в PowerShell/Linux):

```sh
docker compose exec postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -f /docker-entrypoint-initdb.d/01-schemas.sql'
```

Остановка с сохранением данных: docker compose down. Для обычной перезагрузки не удаляйте volumes.

## Порты, владение данными и A/B

| Приложение | Порт | Кто | Требуемая инфраструктура | Ping через Gateway |
| --- | --- | --- | --- | --- |
| api-gateway | 8080 | A | Без БД | /api/gateway/ping |
| auth-service | 8081 | A | PostgreSQL: схема auth | /api/auth/ping |
| customer-service | 8082 | A | PostgreSQL: customer | /api/customers/ping |
| account-service | 8083 | A | PostgreSQL: account | /api/accounts/ping |
| card-service | 8084 | B | PostgreSQL: card | /api/cards/ping |
| currency-service | 8085 | A | PostgreSQL: currency | /api/currencies/ping |
| credit-service | 8086 | B | PostgreSQL: credit | /api/credits/ping |
| limit-service | 8087 | B | PostgreSQL: limits | /api/limits/ping |
| validation-service | 8088 | B | Без БД | Нет публичного маршрута |
| document-service | 8089 | B | MongoDB: коллекция documents | /api/documents/ping |
| notification-service | 8090 | B | MongoDB: notifications; Mailpit для будущей почты | /api/notifications/ping |
| audit-service | 8091 | A | MongoDB: audit_events | /api/audit/ping |

Один пользователь PostgreSQL владеет семью схемами, как требует v2.1.
Каждый сервис использует только свою схему через currentSchema, Hibernate default_schema
и Flyway schemas/default-schema. Это соглашение в коде, а не разграничение прав БД.
Чужие данные получают через будущие HTTP API; межсхемные JOIN/второй DataSource запрещены.
Hibernate ddl-auto: validate; Flyway create-schemas: false. Схемы подготавливает init.sql.
Бизнес-миграций пока нет; обычный запуск Flyway может создать служебную таблицу истории.
MongoDB общая: будущие модели должны использовать только свои коллекции.
Notification использует коллекцию notifications; остальные Mongo-сущности пока не реализованы.
Автоиндексы отключены. SMTP-доставка Notification реализована через JavaMailSender и Mailpit.
Ping проверяет HTTP-процесс, не доступность БД, SMTP или соседей.

A отвечает за свои шесть сервисов, root POM/common и основу Compose.
B — за свои шесть сервисов, MongoDB/Mailpit в Compose и будущую Postman-коллекцию.
docs/api.md согласуют оба. B собирает бизнес-сценарии, A проверяет.
Контракты и денежный код в дальнейшем ревьюят вместе.

## Настройки

Локальные defaults minibank/minibank не являются реальными секретами.
.env и логи исключены из Git. Переменные приведены в .env.example.
Compose читает .env автоматически, **Spring Boot из IDE/терминала его не читает**:
задавайте переменные в IDE или экспортируйте в терминале.

POSTGRES_JDBC_URL — базовый JDBC URL **без query-параметров**; сервис добавляет свою схему.
POSTGRES_USER/POSTGRES_PASSWORD задают credentials. Если меняете POSTGRES_DB/POSTGRES_PORT
в Compose, измените JDBC URL Java-процессов. Для существующего volume изменение env
не меняет пароль уже созданной роли.
MONGODB_URI надо согласовать с MONGODB_PORT.
Notification использует MAIL_HOST/MAIL_PORT/MAIL_USERNAME/MAIL_PASSWORD;
локальный Mailpit работает без SMTP auth/TLS.

```powershell
$env:POSTGRES_JDBC_URL = 'jdbc:postgresql://localhost:5432/minibank'
$env:MONGODB_URI = 'mongodb://localhost:27017/minibank'
```

```sh
export POSTGRES_JDBC_URL='jdbc:postgresql://localhost:5432/minibank'
export MONGODB_URI='mongodb://localhost:27017/minibank'
```

Адреса соседей: AUTH_SERVICE_URL, CUSTOMER_SERVICE_URL, ACCOUNT_SERVICE_URL,
CARD_SERVICE_URL, CURRENCY_SERVICE_URL, CREDIT_SERVICE_URL, LIMIT_SERVICE_URL,
VALIDATION_SERVICE_URL, DOCUMENT_SERVICE_URL, NOTIFICATION_SERVICE_URL, AUDIT_SERVICE_URL.
Gateway и приложения используют одинаковые имена.
SERVER_ADDRESS по умолчанию 127.0.0.1; SERVER_PORT переопределяет порт одного приложения,
не экспортируйте его глобально для всей системы. Account DAY_ZONE: Europe/Chisinau.

## Сборка

Windows PowerShell:

```powershell
.\mvnw.cmd --version
.\mvnw.cmd --batch-mode --no-transfer-progress clean verify
# install нужен перед отдельным spring-boot:run для разрешения common:
.\mvnw.cmd --batch-mode --no-transfer-progress install
.\mvnw.cmd -pl account-service spring-boot:run
```

Linux:

```sh
sh ./mvnw --version
sh ./mvnw --batch-mode --no-transfer-progress clean verify
sh ./mvnw --batch-mode --no-transfer-progress install
sh ./mvnw -pl account-service spring-boot:run
```

Можно сделать chmod +x mvnw и использовать ./mvnw.
Не добавляйте -am к spring-boot:run: common — библиотека без main.
В -pl подставляется любое имя приложения из таблицы; каждый запускается в своём терминале.

## Запуск приложений

После clean verify запускайте собранные JAR (одинаково в Windows/Linux):

```sh
java -Xmx256m -jar api-gateway/target/api-gateway-1.0-SNAPSHOT.jar
java -Xmx256m -jar account-service/target/account-service-1.0-SNAPSHOT.jar
```

Общий шаблон для индивидуального запуска каждого из 12 приложений:

```powershell
$service = 'validation-service' # любое имя приложения из таблицы
java -Xmx256m -jar "$service/target/$service-1.0-SNAPSHOT.jar"
```

```sh
service='validation-service'
java -Xmx256m -jar "$service/target/$service-1.0-SNAPSHOT.jar"
```

Swagger: http://localhost:<порт>/swagger-ui/index.html (также /swagger-ui.html).
OpenAPI JSON: /v3/api-docs. Gateway Swagger содержит его собственные endpoints,
агрегация спецификаций соседей не добавлена.
GET http://localhost:<порт>/ping возвращает {"service":"account-service","status":"UP"}.
Validation также имеет GET /internal/validation/ping напрямую на 8088.

Для Gateway + Account, Windows:

```powershell
Invoke-RestMethod http://localhost:8083/ping
Invoke-RestMethod http://localhost:8080/api/accounts/ping
curl.exe -i http://localhost:8080/internal/validation/ping
```

Linux:

```sh
curl -f http://localhost:8083/ping
curl -f http://localhost:8080/api/accounts/ping
curl -i http://localhost:8080/internal/validation/ping
```

Последний запрос должен дать 404 даже при работающем Validation.
Account имеет маршруты /api/accounts, /api/transfers, /api/transactions.
Пути сохраняются: StripPrefix, RewritePath и catch-all отсутствуют.
Бизнес-endpoints остальных сервисов пока возвращают 404 даже при корректном маршруте.
Notification поддерживает POST /internal/notifications, GET /api/notifications
и PATCH /api/notifications/{id}/read; точные контракты приведены в docs/api.md.

## Проверки и CI

clean verify собирает 13 модулей и запускает тесты Notification с mock-зависимостями
и Gateway с временным HTTP upstream, без Docker/БД. Проверяются публичные маршруты, передача пути/параметров,
отсутствие GET/POST маршрутов /internal и неизвестных API.
Бизнес-тесты добавляются вместе с бизнес-логикой.

GitHub Actions использует Java 21: Maven clean verify и docker compose config --quiet.
Эти проверки не требуют запущенных БД. Для проверки приложений с реальными хранилищами
поднимите инфраструктуру и запускайте нужные сервисы по инструкциям выше.

При предыдущей проверке все 12 JAR успешно отдавали ping, OpenAPI и Swagger UI;
публичные маршруты Gateway работали, внутренние пути возвращали 404.
Тогда хранилища были отключены, поэтому этот результат не подтверждает соединения с БД/SMTP.
Результаты последующих проверок инфраструктуры и Notification с реальными MongoDB/Mailpit,
а также ограничения проверки Customer приведены в актуальном протоколе ниже.
Подробные результаты и ограничения: [docs/validation.md](docs/validation.md).

Postman-коллекций пока нет; их добавление будет отдельной задачей.
