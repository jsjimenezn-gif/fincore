# Enciende todo FinCore en el orden correcto, cada servicio en su propia ventana.
# Uso, desde la carpeta fincore:
#   powershell -ExecutionPolicy Bypass -File .\scripts\iniciar-sistema.ps1
# Para apagar todo despues: scripts\detener-sistema.ps1 (o cerrar las ventanas).

$raiz = Split-Path -Parent $PSScriptRoot

function Puerto-Abierto($puerto) {
    try {
        $cliente = New-Object System.Net.Sockets.TcpClient
        $intento = $cliente.BeginConnect("127.0.0.1", $puerto, $null, $null)
        $abierto = $intento.AsyncWaitHandle.WaitOne(500)
        if ($abierto -and $cliente.Connected) { $cliente.EndConnect($intento); $cliente.Close(); return $true }
        $cliente.Close()
        return $false
    } catch { return $false }
}

function Esperar-Puerto($puerto, $nombre) {
    Write-Host "  Esperando a $nombre (puerto $puerto)..."
    $limite = (Get-Date).AddSeconds(180)
    while ((Get-Date) -lt $limite) {
        if (Puerto-Abierto $puerto) { Write-Host "  $nombre listo." -ForegroundColor Green; return $true }
        Start-Sleep -Seconds 3
    }
    Write-Host "  $nombre NO respondio a tiempo. Mira su ventana para ver el error." -ForegroundColor Red
    return $false
}

# Cada servicio, ademas de mostrarse en su ventana, guarda su registro en logs\<servicio>.log (se sobrescribe en cada inicio).
New-Item -ItemType Directory -Force -Path "$raiz\logs" | Out-Null

# Todos arrancan con el perfil "dev": claves de desarrollo, usuarios de prueba y clave de firma temporal.
# Sin ese perfil los servicios exigen sus claves de verdad y no arrancan (es a proposito).
function Abrir-Servicio($nombre, $carpeta) {
    $registro = "$raiz\logs\$nombre.log"
    $comando = "`$host.UI.RawUI.WindowTitle='$nombre'; cd '$raiz\services\$carpeta'; .\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=dev' 2>&1 | Tee-Object -FilePath '$registro'"
    Start-Process powershell -ArgumentList "-NoExit", "-Command", "`"$comando`""
}

$ocupados = @(8761, 8081, 8082, 8083, 8084, 8085, 8086, 8087, 8080) | Where-Object { Puerto-Abierto $_ }
if ($ocupados) {
    Write-Host "Estos puertos ya estan en uso: $($ocupados -join ', ')." -ForegroundColor Red
    Write-Host "Ejecuta primero: powershell -ExecutionPolicy Bypass -File .\scripts\detener-sistema.ps1"
    exit 1
}

Write-Host "1/4 Encendiendo PostgreSQL (Docker)..." -ForegroundColor Cyan
docker compose -f "$raiz\docker-compose.yml" up -d
if ($LASTEXITCODE -ne 0) {
    Write-Host "Docker no respondio. Abre Docker Desktop, espera a que diga 'Engine running' y vuelve a intentar." -ForegroundColor Red
    exit 1
}
if (-not (Esperar-Puerto 5433 "PostgreSQL")) { exit 1 }

# La base de datos de auditoria se agrego despues: si el volumen de PostgreSQL ya existia, hay que crearla.
Write-Host "   Verificando la base de datos de auditoria..."
$listo = $false
for ($i = 0; $i -lt 15; $i++) {
    docker exec fincore-postgres pg_isready -U postgres *> $null
    if ($LASTEXITCODE -eq 0) { $listo = $true; break }
    Start-Sleep -Seconds 2
}
if ($listo) {
    $existe = docker exec fincore-postgres psql -U postgres -tAc "SELECT 1 FROM pg_database WHERE datname='audit_db'"
    if (-not ($existe -match "1")) {
        Write-Host "   Creando audit_db..."
        Get-Content "$raiz\infra\postgres\init\02-create-audit-db.sql" -Raw | docker exec -i fincore-postgres psql -U postgres
    }
} else {
    Write-Host "   No se pudo verificar audit_db: PostgreSQL no estuvo listo a tiempo." -ForegroundColor Red
}

Write-Host "2/4 Directorio (Eureka)..." -ForegroundColor Cyan
Abrir-Servicio "discovery-service" "discovery-service"
if (-not (Esperar-Puerto 8761 "discovery-service")) { exit 1 }

Write-Host "3/4 Auth, Customer, Account, Transaction, Audit, Notification e Interbank..." -ForegroundColor Cyan
Abrir-Servicio "auth-service" "auth-service"
Abrir-Servicio "customer-service" "customer-service"
Abrir-Servicio "account-service" "account-service"
Abrir-Servicio "transaction-service" "transaction-service"
Abrir-Servicio "audit-service" "audit-service"
Abrir-Servicio "notification-service" "notification-service"
Abrir-Servicio "interbank-service" "interbank-service"
if (-not (Esperar-Puerto 8081 "auth-service")) { exit 1 }
if (-not (Esperar-Puerto 8082 "customer-service")) { exit 1 }
if (-not (Esperar-Puerto 8083 "account-service")) { exit 1 }
if (-not (Esperar-Puerto 8084 "transaction-service")) { exit 1 }
if (-not (Esperar-Puerto 8085 "audit-service")) { exit 1 }
if (-not (Esperar-Puerto 8086 "notification-service")) { exit 1 }
if (-not (Esperar-Puerto 8087 "interbank-service")) { exit 1 }

Write-Host "4/4 Gateway..." -ForegroundColor Cyan
Abrir-Servicio "api-gateway" "api-gateway"
if (-not (Esperar-Puerto 8080 "api-gateway")) { exit 1 }

Write-Host ""
Write-Host "Todo encendido. Espera unos 30 segundos a que los servicios se anoten en el directorio." -ForegroundColor Green
Write-Host "Directorio: http://localhost:8761"
Write-Host "Luego prueba con: powershell -ExecutionPolicy Bypass -File .\scripts\probar-sistema.ps1"
