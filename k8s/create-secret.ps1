# Создаёт (или обновляет) Secret minibank-secrets в namespace minibank из ignored-файла .env.
# Значения не выводятся и в Git не попадают. Запуск из корня проекта:
#   powershell -ExecutionPolicy Bypass -File k8s/create-secret.ps1
param([string]$EnvFile = ".env", [string]$Namespace = "minibank")
$ErrorActionPreference = "Stop"

if (-not (Test-Path $EnvFile)) { throw "Файл $EnvFile не найден. Скопируйте .env.example в .env и заполните значения." }

$values = @{}
foreach ($line in Get-Content $EnvFile) {
    if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$') {
        $value = $matches[2]
        # Как Docker Compose: внешние кавычки 'value' или "value" не входят в значение.
        if ($value.Length -ge 2 -and (($value[0] -eq "'" -and $value[-1] -eq "'") -or ($value[0] -eq '"' -and $value[-1] -eq '"'))) {
            $value = $value.Substring(1, $value.Length - 2)
        }
        $values[$matches[1]] = $value
    }
}

$keys = "POSTGRES_USER", "POSTGRES_PASSWORD", "JWT_SECRET", "EMPLOYEE_PASSWORD"
$missing = $keys | Where-Object { -not $values[$_] }
if ($missing) { throw "В $EnvFile не заданы: $($missing -join ', ')" }

# Namespace нужен до Secret; повторный запуск ничего не ломает.
kubectl create namespace $Namespace --dry-run=client -o yaml | kubectl apply -f - | Out-Null

$literals = $keys | ForEach-Object { "--from-literal=$_=$($values[$_])" }
# dry-run + apply: команда повторяема и обновляет существующий Secret.
kubectl create secret generic minibank-secrets -n $Namespace @literals --dry-run=client -o yaml |
    kubectl apply -f - | Out-Null
if ($LASTEXITCODE -ne 0) { throw "kubectl не смог применить Secret" }
Write-Host "Secret minibank-secrets обновлён в namespace $Namespace (ключи: $($keys -join ', '))."
