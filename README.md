# MiniBank v2.1 — полный Docker-стек

Java 21, Spring Boot 3.5.16, Spring Cloud 2025.0.3.
Координаты сохранены: `md.mono_bank:mono_bank:1.0-SNAPSHOT`, packaging pom, пакет `md.mono_bank`.

Compose запускает 12 реальных приложений, PostgreSQL 16, MongoDB 7 и Mailpit.
Снаружи опубликованы только **http://localhost:8080** (Gateway) и
**http://localhost:8025** (Mailpit). Backend, БД и SMTP не публикуются на хосте.
Auth выдаёт JWT, Gateway проверяет подпись/claims и заменяет присланные X-* identity-заголовки.
Внутренние вызовы доверяют Docker-сети; это локальный учебный контур.

Контракты — [docs/api.md](docs/api.md), фактические проверки и ограничения —
[docs/validation.md](docs/validation.md).

## Интерфейс MiniBank

Русскоязычный frontend находится в `frontend`: обычные HTML/CSS/JavaScript,
без сборки и сторонних npm-зависимостей. Нужен Node.js 24. Из корня проекта:

```sh
# Использовать существующие образы и данные backend:
docker compose up -d --no-build --wait
# В другом терминале, без npm install:
node frontend/server.mjs
```

Откройте **http://localhost:3000**. Gateway остаётся на `127.0.0.1:8080`;
Node-сервер отдаёт только `frontend/public` и проксирует `/api/**` в Gateway.
Браузер не обращается к внутренним сервисам, identity-заголовки не передаются.
Выход и истечение JWT завершают локальную сессию; пароль приложение не сохраняет.
Сотрудник входит через ту же форму со своими существующими данными из `.env`.
Frontend не читает `.env` и не содержит демонстрационных секретов.

Кабинет клиента: главная с реальными счетами, последними операциями и уведомлениями;
счета и история по датам; переводы/обмен и курс; виртуальные карты/платежи;
кредитные продукты, заявки, кредиты/графики/погашения; документы/PDF;
уведомления, профиль и лимиты. Суммы разных валют не складываются.
Панель сотрудника: поиск/карточка клиента, верификация/доход/статус;
поиск счёта и пополнение; карты/платежи/разблокировка; заявки и решения;
кредиты/документы выбранного клиента; продукты, курсы, лимиты, политика,
история расчётов и аудит с фильтрами/страницами.
Раздел, вкладка и выбранный клиент сохраняются в URL; работают обновление,
«Назад» и «Вперёд». UUID скрыты в подробностях с копированием, кроме необходимых полей поиска.

Альтернатива — добавить только frontend в существующий Compose-стек:

```sh
docker compose -f docker-compose.yml -f frontend/compose.yml config --quiet
docker compose -f docker-compose.yml -f frontend/compose.yml up -d --build --no-deps frontend
```

Команды выполняются из корня с прежним project name. Собирается только frontend;
неизменённые backend-образы не пересобираются. Перед Docker-запуском остановите
локальный Node-сервер через Ctrl+C, если порт 3000 уже занят.
В контейнере прокси использует `http://api-gateway:8080`. Базы и Mailpit не меняются.
Для логов: `docker compose -f docker-compose.yml -f frontend/compose.yml logs --tail=100 frontend`.
Для остановки только UI: та же команда с `stop frontend` вместо `logs --tail=100 frontend`.

При необходимости PowerShell позволяет задать другие адреса без изменений кода:

```powershell
$env:PORT = '3001'
$env:GATEWAY_URL = 'http://127.0.0.1:8080'
node frontend/server.mjs
```

По умолчанию сервер доступен только с локального компьютера. Используйте один
адрес браузера (`localhost:3000`): другой host/port имеет отдельное локальное хранилище.
Не открывайте `index.html` через `file://` — нужен same-origin прокси.

### Денежные запросы и ограничения UI

Перед отправкой требуется подтверждение исходных данных. Двойная отправка
блокируется также между вкладками одного origin через Web Locks.
На перевод, обмен, пополнение, оплату картой и погашение создаётся один UUID
`Idempotency-Key`; одобрение повторяется по тому же ID заявки, как требует API.
Исходное JSON-тело и ключ сохраняются **до** отправки. Суммы сериализуются из
десятичного ввода без преобразования в JavaScript Number.
Таймаут, обрыв, 5xx, неполный ответ, 401 и промежуточный конфликт не означают успех.
В разделе «Денежные запросы» доступен только ручной повтор исходных параметров
с прежним ключом. До выяснения результата новые денежные действия заблокированы.
Подтверждённый запрос тоже можно вручную повторить для сверки идемпотентного ответа.
Автоматических денежных повторов нет.

JWT находится в `sessionStorage` текущей вкладки. Журнал денег — в `localStorage`,
отдельно для каждого пользователя; он содержит суммы/ID/результаты, но не пароли
или JWT, и сохраняется при выходе и перезагрузке. Используйте доверенный браузер.
Не очищайте хранилище и не переходите на другое устройство до разрешения неизвестного
результата. В другом браузере журнал не восстанавливается с сервера: публичного API
поиска незавершённой операции по ключу нет. Для ручного повтора нужны современный
браузер с Web Locks и localhost либо HTTPS.

У сотрудника нет публичного списка счетов клиента: доступен только поиск счёта
по ID (его можно взять в подробностях карты/кредита/заявки). Клиент может изменить
только имя, фамилию и телефон. Уведомления доступны только клиенту. Сотрудник не
получает формы клиентского перевода, обмена, оплаты, подачи заявки, погашения,
создания документа или выпуска/блокировки карты. Все права и бизнес-правила
окончательно проверяет backend. Для создания выписки доступен период 1–31 день;
погашается только ближайший платёж целиком. Восстановление регистрации после
неопределённого результата не поддерживается отдельным endpoint: сначала проверьте вход.

Проверка кода frontend, без Maven и внешних сервисов:

```sh
node --test frontend/tests/*.test.mjs
```

Фактические результаты и непроверенные браузерные/сквозные сценарии перечислены
в [docs/validation.md](docs/validation.md). Недоступность Docker или браузера
не считается успешной проверкой интерфейса.

## Подготовка

Нужны Git, Docker Desktop с Linux engine и Docker Compose v2.
Для сборки нужны интернет и место под Maven/Docker cache. Рекомендуется выделить Docker 6 ГиБ RAM.
Java/Maven на хосте нужны только для отдельной Maven-проверки; образы собираются самостоятельно.

Работайте из корня этого проекта с тем же Compose project name, чтобы использовать существующие
`mono_bank_pg_data` и `mono_bank_mongo_data`.
Не меняйте имя проекта/`-p` и credentials уже созданной PostgreSQL-роли без миграции данных.
`infrastructure/init.sql` создаёт семь схем только при первом старте пустого volume.
Flyway применяет миграции своих сервисов; Hibernate остаётся `ddl-auto: validate`.
Применённые миграции не переписывают.

Создайте **игнорируемый Git файл .env**, сохраняя существующий файл и секреты.
В нём обязательны общий JWT_SECRET (≥32 байт), EMPLOYEE_EMAIL и EMPLOYEE_PASSWORD.
PostgreSQL credentials должны совпадать с существующей БД.
Пример значений без реальных секретов находится в .env.example.

Windows PowerShell (заменяются только placeholders, готовые секреты не перезаписываются):

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
$bytes = New-Object byte[] 32
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
$content = [IO.File]::ReadAllText((Join-Path (Get-Location) '.env'))
$content = $content.Replace('replace-with-a-random-secret-at-least-32-bytes', [Convert]::ToBase64String($bytes))
$content = $content.Replace('replace-with-a-local-demo-password', [guid]::NewGuid().ToString('N'))
[IO.File]::WriteAllText((Join-Path (Get-Location) '.env'), $content, [Text.UTF8Encoding]::new($false))
```

Linux:

```sh
test -f .env || cp .env.example .env
task_jwt=$(openssl rand -base64 32)
task_password=$(openssl rand -hex 16)
sed -i "s|replace-with-a-random-secret-at-least-32-bytes|$task_jwt|" .env
sed -i "s|replace-with-a-local-demo-password|$task_password|" .env
unset task_jwt task_password
```

Auth создаёт сотрудника из EMPLOYEE_EMAIL/EMPLOYEE_PASSWORD, только если такого email ещё нет.
Изменение .env не меняет пароль существующей учётной записи. Для новой demo-учётки можно указать новый email.
Не коммитьте .env и не меняйте JWT_SECRET между Auth/Gateway: Compose передаёт им одно значение.

## Запуск, состояние и логи

Одинаково в Windows/Linux:

```sh
docker compose config --quiet
docker compose up -d --build --wait
docker compose ps
docker compose logs --tail=100 api-gateway auth-service
docker compose logs -f notification-service
```

Ctrl+C завершает просмотр логов. Для другого сервиса замените имя.
Первый build компилирует все модули, последующие используют cache.
Общий Maven cache в build защищён lock, чтобы параллельные сборки не портили зависимости.
Secrets исключены из build context; в runtime копируется только JAR со всеми ресурсами и PDF-шрифтом.

Все Java-процессы слушают 0.0.0.0 внутри контейнера, UID/GID 10001.
Defaults JVM: heap 32..128 MiB, два доступных CPU для JVM, SerialGC/C1 для малого локального стека, лимит контейнера 384 MiB;
при необходимости задайте JAVA_TOOL_OPTIONS в .env. JDBC pools: максимум 4, минимум 1.
HTTP-клиенты сохраняют конечные connect/read timeouts 1/3 с (Audit/Notification 1/2 с).
Healthcheck Java проверяет HTTP /ping после завершения Spring startup; это не проверка всех бизнес-зависимостей.
MongoDB проверяется настоящим ping через mongosh --norc каждые 20 с: timeout 5 с, 6 неудач до unhealthy.
Запуск mongosh конкурирует с 12 JVM при рестарте; уменьшена частота запусков и оставлено около двух минут
на восстановление. Это не устраняет холодные HTTP-таймауты; результаты и ограничения — docs/validation.md.
JPA при старте проверяет БД и Flyway. depends_on ожидает healthy зависимостей, циклов нет.
При ошибке смотрите `docker compose logs --tail=150 <service>`, не очищайте volumes.

## Остановка и сохранность

```sh
docker compose stop
docker compose up -d --wait
# Обычный restart всего стека:
docker compose restart
docker compose up -d --wait
# Удалить контейнеры и сеть, сохранив данные:
docker compose down
```

**Не используйте down -v.** PostgreSQL, MongoDB и Mailpit используют постоянные volumes.
Mailpit хранит письма в `mailpit_data:/data/mailpit.db`.
В этой рабочей копии старые письма перенесены из временной SQLite-базы без очистки Mailpit.
Новая установка получает пустое постоянное хранилище автоматически.

Администрирование без публикации БД на хост:

```sh
docker compose exec postgres sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"'
docker compose exec mongodb mongosh minibank
docker compose logs --tail=100 postgres mongodb mailpit
```

## Вход и ручная проверка

Для локального сотрудника возьмите EMPLOYEE_EMAIL/EMPLOYEE_PASSWORD из .env.
В проверенной рабочей копии demo-клиент указан в DEMO_CUSTOMER_EMAIL/DEMO_CUSTOMER_PASSWORD того же
игнорируемого файла; эти дополнительные значения не являются конфигурацией приложения.
Не передавайте X-User-Id/X-Customer-Id/X-Role вручную: их устанавливает Gateway.

PowerShell:

```powershell
$body = @{ email='<email из .env>'; password='<пароль из .env>' } | ConvertTo-Json
$auth = Invoke-RestMethod http://localhost:8080/api/auth/login -Method Post -ContentType application/json -Body $body
$headers = @{ Authorization="Bearer $($auth.token)" }
Invoke-RestMethod http://localhost:8080/api/auth/me -Headers $headers
```

Linux:

```sh
curl -H 'Content-Type: application/json' -d '{"email":"<email из .env>","password":"<пароль из .env>"}' http://localhost:8080/api/auth/login
# В следующих запросах: -H 'Authorization: Bearer <token>'
```

Регистрация: POST /api/auth/register с email,password,firstName,lastName,birthDate,phone.
Сотрудник: PATCH /api/customers/{id}/verify, PATCH /financial с monthlyIncome/employmentStatus,
POST /api/accounts/{id}/deposit с amount и Idempotency-Key.
Клиент: счета, transfer/exchange, карты, заявки/погашение, документы — по docs/api.md.
Списки B для EMPLOYEE требуют явный ?customerId=UUID.
Для неизвестного результата денег повторяют исходный ключ и параметры; новый ключ использовать нельзя.
Письма смотрите в Mailpit. Не очищайте Mailpit глобально при проверках.

## Внутренние порты и ответственность

Эти порты доступны только внутри Compose-сети; используйте Gateway для публичных запросов.

| Сервис | Порт | Разработчик | Данные |
| --- | --- | --- | --- |
| api-gateway | 8080 | A | Без БД |
| auth-service | 8081 | A | PostgreSQL auth |
| customer-service | 8082 | A | PostgreSQL customer |
| account-service | 8083 | A | PostgreSQL account; все изменения балансов |
| card-service | 8084 | B | PostgreSQL card |
| currency-service | 8085 | A | PostgreSQL currency |
| credit-service | 8086 | B | PostgreSQL credit |
| limit-service | 8087 | B | PostgreSQL limits |
| validation-service | 8088 | B | Без БД |
| document-service | 8089 | B | MongoDB documents |
| notification-service | 8090 | B | MongoDB notifications, SMTP mailpit:1025 |
| audit-service | 8091 | A | MongoDB audit_events |

Адреса соседей — http://<service-name>:<port>; PostgreSQL — postgres:5432, MongoDB — mongodb:27017.
localhost внутри контейнера означает его самого.
Сервисы не читают чужие схемы/коллекции; один DB-пользователь — соглашение ТЗ, не разграничение прав.
Swagger отдельного backend наружу не опубликован. Контракты смотрите в docs/api.md
или через `docker compose exec <service> curl -fsS http://127.0.0.1:<port>/v3/api-docs`.

## Kubernetes

Тот же стек разворачивается в Kubernetes из Docker Desktop: манифесты в [k8s/](k8s/README.md),
одна команда `kubectl apply -k k8s`. Secret создаётся из `.env` скриптом
`k8s/create-secret.ps1`, Gateway доступен на http://localhost:30080.
Подготовка, запуск и команды демонстрации — в [k8s/README.md](k8s/README.md).

## Maven и CI

Windows:

```powershell
.\mvnw.cmd --batch-mode --no-transfer-progress verify
```

Linux:

```sh
sh ./mvnw --batch-mode --no-transfer-progress verify
```

Обычные тесты не требуют внешних БД; три opt-in DB-проверки по умолчанию пропускаются.
CI использует Java 21, Maven verify и Compose config с отдельными фиктивными validation-only env.
Dockerfiles также можно собрать отдельно: `docker build -f card-service/Dockerfile -t minibank/card-service .`.
Для локального запуска из IDE нужен отдельно настроенный доступ к БД:
полный Compose намеренно не публикует их порты.
