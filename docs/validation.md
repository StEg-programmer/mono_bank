# Проверка scaffold — 01.12.2026

Среда: Windows, Oracle JDK 21, Apache Maven 3.9.12 через Maven Wrapper 3.3.4,
Docker Compose v2.39.2. Ветка chore/project-scaffold.
Перед первоначальным scaffold рабочее дерево было чистым; исходный коммит a5dc2f0 сохранён.
Коммиты, push и Pull Request не выполнялись.

## Реализация и проверка Notification — 01.12.2026

Ветка feature/notification создана от чистой chore/verify-infrastructure:
в начале задачи feature/notification ещё не существовала. Сторонних незакоммиченных изменений не было.
Изменения ограничены notification-service, README.md, docs/api.md и этим протоколом.
common, другие приложения, POM/dependencies, Compose и пустые Dockerfile не менялись.
Результаты этого раздела дополняют исторические проверки ниже.

### Автоматические проверки

| Команда / проверка | Результат |
| --- | --- |
| .\mvnw.cmd --batch-mode --no-transfer-progress -pl notification-service -am test | BUILD SUCCESS; 36 тестов Notification, 0 failures/errors/skipped |
| .\mvnw.cmd --batch-mode --no-transfer-progress clean verify | BUILD SUCCESS для всего reactor; 36 тестов Notification + 21 существующий тест Gateway = 57 |
| docker compose config --quiet | Exit code 0 |
| docker compose up -d --wait | Exit code 0; существующие PostgreSQL/MongoDB/Mailpit healthy |
| git diff --check | Без ошибок |

Тесты Notification не требуют MongoDB, SMTP или запущенного Customer.
Покрыты сохранение перед постановкой доставки, отсутствие доставки при ошибке insert,
отказ очереди без потери принятого уведомления, фильтр владельца/сортировка,
атомарная отметка read, одинаковый 404 для отсутствующего/чужого уведомления,
валидация JSON/UUID/type/заголовков/длин, ErrorResponse и ошибка хранилища.
Customer HTTP client проверен через MockRestServiceServer: email, лишние поля, неверные ответы,
404/500 и таймаут. Delivery проверен с mock Customer/MailSender для SENT/FAILED и отказа
финальной записи статуса. Отдельный тест поднимает настоящий Spring @Async proxy и executor:
доставка выполняется в потоке notification-email-, не в вызывающем потоке.
Ожидаемые WARN/ERROR в этих тестах моделируют отказы, а не означают падение тестов.

### Реальная интеграционная проверка

**Customer во всех этих сценариях был временной HTTP-заглушкой вне репозитория.**
Реальный Customer пока не реализован; его production-код не менялся.
Заглушка слушала 127.0.0.1:57790 и отвечала на /internal/customers/{id}.
CUSTOMER_SERVICE_URL задавался только окружению проверочного Java-процесса.
Профили и отключение БД не использовались. MongoDB и Mailpit были настоящими контейнерами.

Маркер данных: notification-check-42f13ca6feff.
Тестовый customerId: 58d94366-a152-4a0e-b010-5af374bbb61a.

| Сценарий | Фактический результат |
| --- | --- |
| POST /internal/notifications | 201 и PENDING, прежде чем заглушка Customer отпустила ответ |
| Сохранение перед доставкой | mongosh прочитал документ PENDING, пока Customer lookup был заблокирован |
| Plain-text доставка | Письмо с точными title/text и адресом из заглушки получено в Mailpit; MongoDB хранит SENT |
| Независимые read/emailStatus | Пока lookup ожидал ответ, PATCH установил read=true; после SENT read осталось true |
| Только свои уведомления | Два уведомления владельца вернулись newest-first, уведомление другого UUID не попало в список |
| Отсутствующий/чужой id | Оба PATCH вернули 404 с одинаковой формой ErrorResponse |
| Повтор PATCH read | 200 и read=true |
| Customer 503 | POST всё равно вернул 201; документ остался доступен, emailStatus стал FAILED |
| SMTP недоступен | Во втором проверочном процессе только MAIL_PORT переопределён на неслушающий порт 57828; POST вернул 201, документ остался доступен со статусом FAILED |
| Итог MongoDB | 5 тестовых уведомлений: 3 SENT, 2 FAILED |
| Итог Mailpit | 3 письма с маркером проверки; тело/получатель welcome-письма дополнительно проверены через Mailpit API |
| Завершение | Только созданные проверкой Java PID 6004/7944 и Customer-заглушка остановлены; порты 8090/57790 освобождены |
| Инфраструктура после проверки | PostgreSQL, MongoDB, Mailpit остались running / healthy; volumes не удалялись |

Тестовые документы и письма с указанным маркером оставлены для просмотра.
Пример сохранённого уведомления SENT/read=true: 566715c1-66b8-4475-afe9-1085fcf07e32.
Customer-failure: a34924ee-df13-4603-8ac5-557e9edda9b5.
SMTP-failure: 9f362299-83a1-4462-92af-ddeb94ecc75d.
Временная заглушка и журнал проверки расположены только в Windows TEMP, не в приложении/репозитории.

### Ограничения и ручное воспроизведение

Непройденных проверок в этом проходе нет. Отказы Customer/SMTP были намеренными сценариями
и дали ожидаемый FAILED. Связка с настоящим Customer не проверена: бизнес-endpoint отсутствует.
Нет JWT/проверки подлинности X-Customer-Id; это локальная разработка.
PENDING — документированное расширение ТЗ. При аварии процесса либо отказе записи
финального статуса оно может остаться; retries, scheduler и восстановление не реализованы.
Повтор POST создаёт новое уведомление. Пагинации пока нет.
Удалённый CI не запускался, коммитов и push нет.

Простые ручные команды создания, списка и отметки read для Windows/Linux приведены
в разделе Notification файла docs/api.md. Без реального Customer/внешней заглушки письмо
получит FAILED, но уведомление сохранится; для SENT нужен Customer с ответом 200 и email.
Mailpit UI: http://localhost:8025.

## Проверка локальной инфраструктуры перед Notification — 01.12.2026

Ветка: chore/verify-infrastructure. Перед проверкой git status был чистым.
Ни конфигурация, ни код приложений не менялись; изменён только этот протокол.
Результаты ниже актуальны для этой проверки; более ранние разделы сохраняют историю.

### Выполнено успешно

| Проверка | Фактический результат |
| --- | --- |
| docker compose config --quiet | Exit code 0, в том числе после запуска инфраструктуры |
| docker compose up -d --wait | Exit code 0 после запуска Docker Desktop; PostgreSQL, MongoDB, Mailpit запущены |
| Состояние контейнеров | mono_bank-postgres-1, mono_bank-mongodb-1, mono_bank-mailpit-1: running / healthy; повторно подтверждено после остановки Notification |
| PostgreSQL | psql подключился по TCP с паролем из окружения контейнера; current_database() = minibank, current_user = minibank |
| Схемы PostgreSQL из infrastructure/init.sql | Найдены все 7: auth, customer, account, card, currency, credit, limits |
| MongoDB | mongosh подключился к mongodb://127.0.0.1:27017/minibank внутри контейнера; ping вернул {"ok":1} |
| Порты с хоста | TCP 127.0.0.1:5432, :27017, :1025 и :8025 доступны |
| Mailpit UI | GET http://127.0.0.1:8025/ вернул HTTP 200, HTML содержит Mailpit |
| Mailpit SMTP | Приветствие 220; EHLO localhost — 250; QUIT — 221; письма не отправлялись |
| Notification, обычная конфигурация | Запущен существующий JAR командой java -Xmx256m -jar notification-service/target/notification-service-1.0-SNAPSHOT.jar, без профилей и переопределений параметров |
| MongoDB из Notification | В журнале драйвера подтверждено соединение с localhost:27017, state=CONNECTED, ok=true |
| Ping Notification | GET http://127.0.0.1:8090/ping и /api/notifications/ping: HTTP 200, {"service":"notification-service","status":"UP"} |
| Остановка Notification | Остановлены только созданные этой проверкой Java launcher PID 27688 и дочерний Java PID 12856; принадлежность дочернего процесса подтверждена по parent PID и пути JAR; на 8090 после остановки нет слушателя |

В JAR проверено совпадение application.yml с текущим исходником; дополнительных
конфигурационных файлов приложения нет. Журнал запуска подтвердил default-профиль.
Вывод приложения сохранён во временном каталоге Windows, существующие локальные логи не менялись.

### Первоначальная ошибка и её устранение

Сначала запуск Compose не удался: Docker Desktop был остановлен, отсутствовал pipe
//./pipe/dockerDesktopLinuxEngine. Песочница также ограничивала чтение конфигурации Docker.
После разрешённого запуска установленного Docker Desktop командой docker desktop start
и повторного docker compose up -d --wait инфраструктура успешно запустилась.
Исправлений файлов конфигурации не потребовалось.

При остановке приложения обнаружено, что Java launcher создал отдельный дочерний процесс.
Доступ к его метаданным потребовал разрешения вне песочницы. После проверки идентичности
завершён только этот дочерний процесс; другие приложения не останавливались.

Инфраструктура оставлена работающей. Именованные volumes mono_bank_pg_data и
mono_bank_mongo_data созданы Compose при этом запуске; volumes не удалялись.
Схемы проверялись чтением каталога PostgreSQL, вручную SQL или бизнес-таблицы не создавались.

### Что эта проверка не подтверждает

Все запрошенные проверки инфраструктуры и обычного старта Notification выполнены.
Не проверялись доставка писем из Java, сохранение уведомлений, вызовы Customer и другие
бизнес-сценарии: эта логика ещё не реализована. SMTP проверен без отправки сообщения.
Flyway и запуск PostgreSQL-зависимых приложений, а также сохранность данных после
перезапуска контейнеров в эту проверку не входили.
Maven-сборка и удалённый CI в этом проходе не запускались: использован уже собранный JAR.
Коммиты и push не выполнялись.

## Ранее выполненные проверки первоначального scaffold

| Проверка | Результат |
| --- | --- |
| .\\mvnw.cmd --batch-mode --no-transfer-progress clean verify | BUILD SUCCESS: root POM, common и все 12 приложений |
| GatewayRoutingTest | 21 тест, 0 failures, 0 errors, 0 skipped |
| docker compose config --quiet | Exit code 0; YAML и интерполяция корректны |
| Предыдущая HTTP-проверка JAR | Все 12 приложений стартовали и ответили; хранилища были отключены |
| bash -n ./mvnw через Git Bash | Синтаксис Unix Wrapper корректен; это не запуск в Linux |
| git diff --check | Без ошибок |
| Проверка XML root POM и структуры | Координаты md.mono_bank:mono_bank, packaging pom, Java 21; 13 дочерних модулей, 12 entry points и runnable JAR |

Maven-сборка выполнялась вне песочницы для доступа к локальному кэшу .m2 и сети.
Первый запуск Wrapper внутри песочницы не смог прочитать .m2; повтор с разрешённым доступом прошёл.
Тест Gateway использовал временный HTTP upstream, не бизнес-сервисы и не базы данных.
Проверены 15 вариантов публичных маршрутов, включая точные пути, вложенные пути и query-параметры.
Для шести внутренних/неизвестных путей проверены GET и POST: 404 и отсутствие обращения к upstream.

При предыдущей HTTP-проверке использовались настоящие упакованные приложения с отключёнными хранилищами:

| Приложение | Порт | /ping, alias, OpenAPI, Swagger UI | Gateway |
| --- | --- | --- | --- |
| api-gateway | 8080 | Успех | Собственный /api/gateway/ping |
| auth-service | 8081 | Успех | Успех |
| customer-service | 8082 | Успех | Успех |
| account-service | 8083 | Успех | Успех |
| card-service | 8084 | Успех | Успех |
| currency-service | 8085 | Успех | Успех |
| credit-service | 8086 | Успех | Успех |
| limit-service | 8087 | Успех | Успех |
| validation-service | 8088 | Успех, alias /internal/validation/ping | 404, как требуется |
| document-service | 8089 | Успех | Успех |
| notification-service | 8090 | Успех | Успех |
| audit-service | 8091 | Успех | Успех |

Дополнительно через Gateway проверены 404 для /internal,
/internal/accounts/operations, /internal/customers/test и /api/validation/ping.
Эти результаты относятся к первоначальному scaffold. После упрощения полный запуск всех приложений не повторялся.

## Предыдущая неудачная попытка запуска инфраструктуры

При первоначальной проверке docker info и docker compose up -d --wait выполнялись вне песочницы.
Запуск тогда был невозможен: Docker Desktop Linux engine был недоступен, отсутствовал named pipe:

```text
open //./pipe/dockerDesktopLinuxEngine: The system cannot find the file specified.
```

Это было ограничение среды, не успешная проверка контейнеров. В рамках той проверки контейнеры не запускались.
Compose config успешно проверен отдельно без daemon.

## Ограничения первоначальной проверки (история)

- Обычный запуск приложений с реальными PostgreSQL и MongoDB.
- Исполнение init.sql, фактическое создание семи схем и проверка Flyway на реальной БД.
- Проверка сохранности данных volumes после перезапуска и runtime healthcheck контейнеров.
- SMTP/Mailpit runtime: отправка почты не реализована и не проверялась.
- Нативный Linux запуск и удалённый GitHub Actions: workflow подготовлен, но не запускался push.
- Бизнес-сценарии, JWT, проверки ролей, деньги, карты, кредиты и PDF исключены из scaffold.

Предыдущие HTTP-результаты получены с отключёнными хранилищами и
**не подтверждают доступность PostgreSQL/MongoDB/Flyway или SMTP**.
На том этапе проверка реальных баз данных, init.sql/Flyway и SMTP ещё не была выполнена.
Gateway и Validation не зависят от БД.
Аутентификация/авторизация отсутствуют; проект предназначен только для локальной разработки.

## Проверка после упрощения scaffold

- Maven clean verify в основной рабочей директории остановился на clean:
  api-gateway/target/api-gateway-1.0-SNAPSHOT.jar занят другим процессом.
  Существующие процессы не останавливались.
- Текущие исходники скопированы во временную директорию без старых target, локальных логов
  и других игнорируемых файлов. Там выполнен тот же Maven clean verify: BUILD SUCCESS
  для root POM, common и всех 12 приложений.
- GatewayRoutingTest во временной копии: 21 тест, 0 failures, 0 errors, 0 skipped.
- docker compose config --quiet: exit code 0. Это проверка конфигурации, не запуска контейнеров.
- Все 12 Dockerfile пустые и являются намеренными заготовками. В common Dockerfile нет.
  Compose по-прежнему содержит только PostgreSQL, MongoDB и Mailpit, без сборки приложений.
- Исходники вне запрошенных путей сохранены; размеры и время изменения всех 12 локальных
  логов не изменились. Правило исключения старых локальных логов сохранено.
- Реальные подключения к PostgreSQL/MongoDB, выполнение init.sql/Flyway и SMTP
  не проверялись на том этапе. Сборка контейнеров приложений не реализована.

## Повтор проверки с инфраструктурой

После запуска Docker Desktop (Linux engine), из корня:

```powershell
docker compose up -d --wait
.\mvnw.cmd --batch-mode --no-transfer-progress clean verify
```

В Linux:

```sh
docker compose up -d --wait
sh ./mvnw --batch-mode --no-transfer-progress clean verify
```

Перед clean остановите собственные экземпляры приложений, использующие JAR из target.
Индивидуальный запуск и ручные HTTP-проверки приведены в README.md.
