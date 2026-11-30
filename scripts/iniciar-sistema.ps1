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

function Abrir-Servicio($nombre, $carpeta, $extra) {
    $comando = "`$host.UI.RawUI.WindowTitle='$nombre'; cd '$raiz\services\$carpeta'; .\mvnw.cmd spring-boot:run $extra"
    Start-Process powershell -ArgumentList "-NoExit", "-Command", "`"$comando`""
}

$ocupados = @(8761, 8081, 8082, 8083, 8084, 8080) | Where-Object { Puerto-Abierto $_ }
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

Write-Host "2/4 Directorio (Eureka)..." -ForegroundColor Cyan
Abrir-Servicio "discovery-service" "discovery-service" ""
if (-not (Esperar-Puerto 8761 "discovery-service")) { exit 1 }

Write-Host "3/4 Auth, Customer, Account y Transaction..." -ForegroundColor Cyan
Abrir-Servicio "auth-service" "auth-service" "'-Dspring-boot.run.profiles=dev'"
Abrir-Servicio "customer-service" "customer-service" ""
Abrir-Servicio "account-service" "account-service" ""
Abrir-Servicio "transaction-service" "transaction-service" ""
if (-not (Esperar-Puerto 8081 "auth-service")) { exit 1 }
if (-not (Esperar-Puerto 8082 "customer-service")) { exit 1 }
if (-not (Esperar-Puerto 8083 "account-service")) { exit 1 }
if (-not (Esperar-Puerto 8084 "transaction-service")) { exit 1 }

Write-Host "4/4 Gateway..." -ForegroundColor Cyan
Abrir-Servicio "api-gateway" "api-gateway" ""
if (-not (Esperar-Puerto 8080 "api-gateway")) { exit 1 }

Write-Host ""
Write-Host "Todo encendido. Espera unos 30 segundos a que los servicios se anoten en el directorio." -ForegroundColor Green
Write-Host "Directorio: http://localhost:8761"
Write-Host "Luego prueba con: powershell -ExecutionPolicy Bypass -File .\scripts\probar-sistema.ps1"
