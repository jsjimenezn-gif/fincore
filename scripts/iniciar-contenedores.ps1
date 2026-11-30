# Enciende PostgreSQL y los 9 servicios EN CONTENEDORES (Docker Compose). La primera vez construye las imagenes (15 a 25 min).
# Antes, apaga el sistema local:  powershell -ExecutionPolicy Bypass -File .\scripts\detener-sistema.ps1
# Uso:  powershell -ExecutionPolicy Bypass -File .\scripts\iniciar-contenedores.ps1
$raiz = Split-Path -Parent $PSScriptRoot
Set-Location $raiz
New-Item -ItemType Directory -Force -Path "$raiz\logs" | Out-Null
$servicios = @("discovery-service", "auth-service", "customer-service", "account-service", "transaction-service",
               "audit-service", "notification-service", "interbank-service", "api-gateway")
# Se construyen de a pocas imagenes a la vez para no agotar la memoria.
$env:COMPOSE_PARALLEL_LIMIT = "3"

$ocupados = @(8761, 8081, 8082, 8083, 8084, 8085, 8086, 8087, 8080) | Where-Object { Get-NetTCPConnection -LocalPort $_ -State Listen -ErrorAction SilentlyContinue }
if ($ocupados) {
    Write-Host ("Estos puertos estan ocupados: {0}. ¿Sigue encendido el sistema local? Ejecuta detener-sistema.ps1 y reintenta." -f ($ocupados -join ", ")) -ForegroundColor Red
    exit 1
}

Write-Host "1/4 Encendiendo PostgreSQL..." -ForegroundColor Cyan
docker compose up -d postgres
$listo = $false
for ($i = 0; $i -lt 30; $i++) {
    $estado = docker inspect -f '{{.State.Health.Status}}' fincore-postgres 2>$null
    if ($estado -eq "healthy") { $listo = $true; break }
    Start-Sleep -Seconds 2
}
if (-not $listo) { Write-Host "PostgreSQL no quedo listo a tiempo." -ForegroundColor Red; exit 1 }

# La base de datos de auditoria se agrego despues: si el volumen ya existia, hay que crearla.
$existe = docker exec fincore-postgres psql -U postgres -tAc "SELECT 1 FROM pg_database WHERE datname='audit_db'"
if (-not ($existe -match "1")) {
    Write-Host "   Creando audit_db..."
    Get-Content "$raiz\infra\postgres\init\02-create-audit-db.sql" -Raw | docker exec -i fincore-postgres psql -U postgres
}

Write-Host "2/4 Construyendo las imagenes y encendiendo los servicios (la primera vez tarda 15 a 25 minutos)..." -ForegroundColor Cyan
docker compose --profile sistema up -d --build
if ($LASTEXITCODE -ne 0) {
    Write-Host "Fallo la construccion o el arranque. Mira el mensaje de arriba." -ForegroundColor Red
    exit 1
}

Write-Host "3/4 Esperando a que todos los servicios esten sanos (hasta 10 minutos)..." -ForegroundColor Cyan
$limite = (Get-Date).AddMinutes(10)
do {
    $sanos = 0
    foreach ($s in $servicios) {
        $e = docker inspect -f '{{.State.Health.Status}}' "fincore-$s" 2>$null
        if ($e -eq "healthy") { $sanos++ }
    }
    Write-Host ("   {0} de {1} servicios sanos" -f $sanos, $servicios.Count)
    if ($sanos -eq $servicios.Count) { break }
    Start-Sleep -Seconds 10
} while ((Get-Date) -lt $limite)

Write-Host "4/4 Resumen" -ForegroundColor Cyan
$resumen = New-Object System.Collections.Generic.List[string]
$resumen.Add("Estado de los contenedores (" + (Get-Date -Format "HH:mm:ss") + ")")
foreach ($s in $servicios) {
    $e = docker inspect -f '{{.State.Status}} / salud: {{.State.Health.Status}}' "fincore-$s" 2>$null
    $resumen.Add(("{0,-22} {1}" -f $s, $e))
}
foreach ($s in $servicios) {
    $e = docker inspect -f '{{.State.Health.Status}}' "fincore-$s" 2>$null
    if ($e -ne "healthy") {
        $resumen.Add("")
        $resumen.Add("---- ultimas lineas de $s ----")
        foreach ($linea in (docker logs --tail 40 "fincore-$s" 2>&1)) { $resumen.Add([string]$linea) }
    }
}
$resumen | ForEach-Object { Write-Host $_ }
$resumen | Out-File -FilePath "$raiz\logs\contenedores.txt" -Encoding utf8
if ($sanos -eq $servicios.Count) {
    Write-Host ""
    Write-Host "TODO ENCENDIDO. Gateway: http://localhost:8080   Eureka: http://localhost:8761" -ForegroundColor Green
    Write-Host "Ahora puedes ejecutar:  powershell -ExecutionPolicy Bypass -File .\scripts\probar-sistema.ps1"
} else {
    Write-Host ""
    Write-Host "Algunos servicios no quedaron sanos. El detalle esta en logs\contenedores.txt" -ForegroundColor Red
}
