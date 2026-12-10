# ШАБЛОН. Это не манифест для apply (расширение .tpl kubectl пропускает).
# Настоящий Secret создаёт k8s/create-secret.ps1 из ignored-файла .env,
# поэтому значения секретов не попадают в Git.
apiVersion: v1
kind: Secret
metadata:
  name: minibank-secrets
  namespace: minibank
type: Opaque
stringData:
  POSTGRES_USER: minibank
  POSTGRES_PASSWORD: change-me
  JWT_SECRET: replace-with-a-random-secret-at-least-32-bytes
  EMPLOYEE_PASSWORD: change-me
