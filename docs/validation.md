# Проверка scaffold — 01.12.2026

Среда: Windows, Oracle JDK 21, Apache Maven 3.9.12 через Maven Wrapper 3.3.4,
Docker Compose v2.39.2. Ветка chore/project-scaffold.
Перед первоначальным scaffold рабочее дерево было чистым; исходный коммит a5dc2f0 сохранён.
Коммиты, push и Pull Request не выполнялись.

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
