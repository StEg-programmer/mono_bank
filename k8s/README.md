# MiniBank в Kubernetes

Манифесты для локального кластера **Kubernetes из Docker Desktop**. Тот же стек, что
и в `docker-compose.yml`: 12 Spring Boot сервисов, PostgreSQL 16, MongoDB 7, Mailpit.
Всё ставится одной командой `kubectl apply -k k8s` (Kustomize встроен в kubectl).

```text
k8s/
├── kustomization.yaml          # список всех ресурсов, namespace minibank
├── namespace.yaml
├── create-secret.ps1           # Secret minibank-secrets из .env (в Git значений нет)
├── config/
│   ├── configmap.yaml          # адреса сервисов, JDBC/Mongo URI, SMTP, JVM
│   ├── postgres-init.yaml      # SQL семи схем (копия infrastructure/init.sql)
│   └── secret.example.yaml.tpl # шаблон: какие ключи есть в Secret
├── infra/
│   ├── postgres/               # StatefulSet + PVC 1Gi + Service
│   ├── mongodb/                # StatefulSet + PVC 1Gi + Service
│   └── mailpit/                # Deployment + Service
└── apps/<service>/             # deployment.yaml + service.yaml для каждого из 12 сервисов
```

## Как устроено

- **Service и DNS.** У каждого сервиса ClusterIP Service с тем же именем, что в Compose,
  поэтому адреса не меняются: `http://account-service:8083`, `postgres:5432`, `mongodb:27017`.
  Снаружи доступен только Gateway: NodePort **30080** → http://localhost:30080.
- **ConfigMap** `minibank-config` подключается ко всем Java-сервисам через `envFrom`.
- **Secret** `minibank-secrets`: `POSTGRES_USER`, `POSTGRES_PASSWORD`, `JWT_SECRET`,
  `EMPLOYEE_PASSWORD`. Берутся из вашего `.env` скриптом и в Git не хранятся.
- **Health checks.** `startupProbe` (до 5 минут на холодный старт JVM), затем
  `livenessProbe` и `readinessProbe`. Все на существующем endpoint `/ping`.
- **Порядок старта.** Сервисы с БД ждут её в init-контейнере `wait-for-postgres` /
  `wait-for-mongodb` (аналог `depends_on` из Compose).
- **Ресурсы.** Java: requests 50m/128Mi, limits 1 CPU/384Mi, JVM `-Xmx128m`.
  Requests занижены специально, чтобы стек помещался на машине с 8 GB RAM.
- **Реплики.** Все сервисы по 1; масштабирование показывается `kubectl scale`.
- **Безопасность.** `runAsNonRoot`, UID 10001 (как в Dockerfile), без capabilities.
- **Образы.** `mono_bank-<service>:latest` из `docker compose build`, `imagePullPolicy: IfNotPresent`.
  Kubernetes из Docker Desktop видит локальные образы Docker, registry не нужен.

## Подготовка (один раз)

1. **Память.** В `%UserProfile%\.wslconfig`:
   ```ini
   [wsl2]
   memory=6GB
   swap=4GB
   ```
   затем `wsl --shutdown` и снова запустить Docker Desktop.
2. **Kubernetes.** Docker Desktop → Settings → Kubernetes → *Enable Kubernetes* → Apply.
   Дождаться зелёного статуса Kubernetes внизу окна.
3. Проверить, что kubectl смотрит в нужный кластер:
   ```powershell
   kubectl config use-context docker-desktop
   kubectl get nodes
   ```

## Запуск

Из корня проекта, PowerShell. Compose-стек на это время остановлен (памяти на оба не хватит):

```powershell
cd C:\Users\TUF\IdeaProjects\mono_bank
docker compose stop

# Образы (если уже собраны — шаг быстрый)
docker compose build
docker images "mono_bank-*"

# Secret из .env, затем все манифесты
powershell -ExecutionPolicy Bypass -File k8s/create-secret.ps1
kubectl apply -k k8s

# namespace по умолчанию, чтобы команды были короткими
kubectl config set-context --current --namespace=minibank
kubectl get pods -w
```

Через несколько минут все поды должны быть `1/1 Running`. Пока JVM стартуют,
единичные перезапуски допустимы.

## Проверка API

```powershell
$api = "http://localhost:30080"
Invoke-RestMethod "$api/api/auth/ping"

$body = @{ email="k8s-demo-$(Get-Random)@example.test"; password="Demo12345!";
  firstName="Ion"; lastName="Popescu"; birthDate="1995-05-10"; phone="+37360000000" } | ConvertTo-Json
$reg = Invoke-RestMethod -Method Post "$api/api/auth/register" -ContentType "application/json" -Body $body
$h = @{ Authorization = "Bearer $($reg.token)" }
Invoke-RestMethod "$api/api/auth/me" -Headers $h
Invoke-RestMethod -Method Post "$api/api/accounts" -Headers $h -ContentType "application/json" -Body '{"currency":"MDL"}'
Invoke-RestMethod "$api/api/notifications" -Headers $h
```

Mailpit: `kubectl port-forward svc/mailpit 8025:8025` → http://localhost:8025.
Frontend поверх кластера: `$env:GATEWAY_URL="http://127.0.0.1:30080"; node frontend/server.mjs`
→ http://localhost:3000.

## Демонстрация

```powershell
kubectl get pods -o wide
kubectl get services
kubectl get deployments,statefulsets
kubectl get configmaps,secrets

kubectl logs deployment/auth-service --tail=50

# Масштабирование
kubectl scale deployment api-gateway --replicas=2
kubectl get pods -l app=api-gateway -w
kubectl scale deployment api-gateway --replicas=1

# Восстановление: Deployment сам создаёт новый Pod
kubectl delete pod -l app=currency-service
kubectl get pods -l app=currency-service -w

kubectl describe deployment account-service   # пробы, ресурсы, env
```

## Остановка

```powershell
kubectl scale deployment --all --replicas=0   # остановить приложения, данные остаются
kubectl scale statefulset --all --replicas=0
kubectl apply -k k8s                          # снова поднять (вернёт replicas из манифестов)

kubectl delete -k k8s   # удалить всё вместе с namespace, Secret и данными БД кластера
```

Данные Kubernetes живут в своих PVC и не пересекаются с volumes Docker Compose.

## Ограничения

- `/ping` не проверяет доступность БД: readiness показывает, что JVM отвечает,
  а не что все зависимости готовы. Отдельных `/health` и `/ready` (Actuator) нет.
- PostgreSQL и MongoDB — по одному экземпляру; их масштабирование не предусмотрено.
- Secret в Kubernetes хранится в base64, это не шифрование.
- После изменения кода сервиса: `docker compose build <service>`, затем
  `kubectl rollout restart deployment/<service>`.
