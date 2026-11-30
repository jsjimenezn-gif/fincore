# Despliega FinCore en el Kubernetes de Docker Desktop (cluster local). Requiere:
#   1) Docker Desktop > Settings > Kubernetes > Enable Kubernetes  (la primera vez tarda unos minutos)
#   2) Las imagenes construidas:  docker compose --profile sistema build
#   3) El sistema local y los contenedores de Compose APAGADOS (usan los mismos puertos y memoria)
# Uso:  powershell -ExecutionPolicy Bypass -File .\scripts\iniciar-k8s.ps1
param([string]$Contexto = "docker-desktop")
$raiz = Split-Path -Parent $PSScriptRoot
Set-Location $raiz
New-Item -ItemType Directory -Force -Path "$raiz\logs" | Out-Null
$servicios = @("auth-service", "customer-service", "account-service", "transaction-service",
               "audit-service", "notification-service", "interbank-service", "api-gateway")

# Seguridad: no aplicar nada si kubectl apunta a OTRO cluster (por ejemplo, uno de la empresa).
$actual = kubectl config current-context 2>$null
if ($actual -ne $Contexto) {
    Write-Host "El contexto actual de kubectl es '$actual', no '$Contexto'. No aplico nada para no tocar otro cluster." -ForegroundColor Red
    Write-Host "Si no tienes Kubernetes encendido: Docker Desktop > Settings > Kubernetes > Enable Kubernetes." -ForegroundColor Yellow
    exit 1
}

$faltan = @()
foreach ($s in $servicios) {
    docker image inspect "fincore/${s}:local" *> $null
    if ($LASTEXITCODE -ne 0) { $faltan += $s }
}
if ($faltan.Count -gt 0) {
    Write-Host ("Faltan imagenes: {0}. Construyelas con:  docker compose --profile sistema build" -f ($faltan -join ", ")) -ForegroundColor Red
    exit 1
}

Write-Host "1/3 Aplicando los manifiestos..." -ForegroundColor Cyan
kubectl apply -k "$raiz\infra\k8s"
if ($LASTEXITCODE -ne 0) { Write-Host "Fallo kubectl apply." -ForegroundColor Red; exit 1 }

Write-Host "2/3 Esperando a PostgreSQL..." -ForegroundColor Cyan
kubectl rollout status statefulset/postgres -n fincore --timeout=300s

Write-Host "3/3 Esperando a los servicios (cada uno compila su arranque; puede tardar varios minutos)..." -ForegroundColor Cyan
$todosListos = $true
foreach ($s in $servicios) {
    kubectl rollout status "deployment/$s" -n fincore --timeout=600s
    if ($LASTEXITCODE -ne 0) { $todosListos = $false }
}

$resumen = New-Object System.Collections.Generic.List[string]
$resumen.Add("Pods de FinCore (" + (Get-Date -Format "HH:mm:ss") + ")")
foreach ($linea in (kubectl get pods -n fincore -o wide 2>&1)) { $resumen.Add([string]$linea) }
$noListos = kubectl get pods -n fincore --no-headers 2>$null | Where-Object { $_ -notmatch "\s1/1\s+Running" }
foreach ($fila in $noListos) {
    $pod = ($fila -split "\s+")[0]
    $resumen.Add("")
    $resumen.Add("---- describe $pod ----")
    foreach ($linea in (kubectl describe pod $pod -n fincore 2>&1 | Select-Object -Last 25)) { $resumen.Add([string]$linea) }
    $resumen.Add("---- logs $pod ----")
    foreach ($linea in (kubectl logs $pod -n fincore --tail=40 2>&1)) { $resumen.Add([string]$linea) }
}
$resumen | ForEach-Object { Write-Host $_ }
$resumen | Out-File -FilePath "$raiz\logs\k8s.txt" -Encoding utf8
if ($todosListos) {
    Write-Host ""
    Write-Host "TODO ENCENDIDO en Kubernetes. Gateway: http://localhost:8080" -ForegroundColor Green
    Write-Host "Prueba:  powershell -ExecutionPolicy Bypass -File .\scripts\probar-sistema.ps1 -SoloGateway"
} else {
    Write-Host ""
    Write-Host "Algun servicio no quedo listo. El detalle esta en logs\k8s.txt" -ForegroundColor Red
}
