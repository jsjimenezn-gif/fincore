# Prueba de extremo a extremo de FinCore. Cada vez usa un DNI NUEVO, asi que se puede repetir sin conflictos.
# Uso, desde la carpeta fincore:
#   powershell -ExecutionPolicy Bypass -File .\scripts\probar-sistema.ps1

$gateway = "http://localhost:8080"
$customer = "http://localhost:8082"
$resultados = New-Object System.Collections.ArrayList

function Llamar($metodo, $uri, $cabeceras, $cuerpo) {
    $parametros = @{ Method = $metodo; Uri = $uri; UseBasicParsing = $true }
    if ($cabeceras) { $parametros.Headers = $cabeceras }
    if ($cuerpo) { $parametros.ContentType = "application/json"; $parametros.Body = $cuerpo }
    try {
        $r = Invoke-WebRequest @parametros
        return @{ Estado = [int]$r.StatusCode; Cuerpo = [string]$r.Content }
    } catch {
        $respuesta = $_.Exception.Response
        if ($null -eq $respuesta) { return @{ Estado = 0; Cuerpo = $_.Exception.Message } }
        $texto = ""
        try { $texto = (New-Object System.IO.StreamReader($respuesta.GetResponseStream())).ReadToEnd() } catch { }
        return @{ Estado = [int]$respuesta.StatusCode; Cuerpo = $texto }
    }
}

function Anotar($nombre, $esperado, $obtenido) {
    $bien = ($esperado -eq $obtenido)
    if ($bien) { $marca = "OK   "; $color = "Green" } else { $marca = "FALLO"; $color = "Red" }
    Write-Host ("[{0}] {1}  (esperado {2}, obtenido {3})" -f $marca, $nombre, $esperado, $obtenido) -ForegroundColor $color
    [void]$resultados.Add($bien)
}

function Obtener-Token($usuario) {
    $cuerpo = @{ username = $usuario; password = "Clave-123" } | ConvertTo-Json -Compress
    $r = Llamar "POST" "$gateway/auth/login" $null $cuerpo
    if ($r.Estado -ne 200) { return $null }
    return ($r.Cuerpo | ConvertFrom-Json).accessToken
}

Write-Host "Probando FinCore a traves del gateway..." -ForegroundColor Cyan
$salud = Llamar "GET" "$gateway/actuator/health" $null $null
if ($salud.Estado -ne 200) {
    Write-Host "El gateway no responde en $gateway." -ForegroundColor Red
    Write-Host "Enciende el sistema primero: powershell -ExecutionPolicy Bypass -File .\scripts\iniciar-sistema.ps1"
    exit 1
}

$tokenOperador = Obtener-Token "operador1"
if ($tokenOperador) { $estadoLogin = 200 } else { $estadoLogin = 0 }
Anotar "Login del operador" 200 $estadoLogin
$cabOperador = @{ Authorization = "Bearer $tokenOperador" }

$dni = [string](Get-Random -Minimum 10000000 -Maximum 99999999)
$cliente = @{ tipoDocumento = "DNI"; numeroDocumento = $dni; nombres = "Ana Maria"; apellidos = "Perez Soto"; correo = "ana@correo.pe"; telefono = "987654321" } | ConvertTo-Json -Compress

$r = Llamar "POST" "$gateway/clientes" $cabOperador $cliente
Anotar "Registrar un cliente nuevo (DNI $dni)" 201 $r.Estado

$r = Llamar "POST" "$gateway/clientes" $cabOperador $cliente
Anotar "Registrar el mismo DNI otra vez (duplicado)" 409 $r.Estado

$r = Llamar "GET" "$gateway/clientes/por-documento?tipo=DNI&numero=$dni" $cabOperador $null
Anotar "Buscar al cliente por su documento" 200 $r.Estado

$invalido = @{ tipoDocumento = "DNI"; numeroDocumento = "123"; nombres = "Ana"; apellidos = "Perez"; correo = "ana@correo.pe"; telefono = "987654321" } | ConvertTo-Json -Compress
$r = Llamar "POST" "$gateway/clientes" $cabOperador $invalido
Anotar "Registrar con un DNI invalido" 400 $r.Estado

$r = Llamar "GET" "$gateway/clientes/por-documento?tipo=DNI&numero=$dni" $null $null
Anotar "Consultar sin token (la puerta debe cerrarse)" 401 $r.Estado

$tokenCliente = Obtener-Token "cliente1"
$r = Llamar "GET" "$gateway/clientes/por-documento?tipo=DNI&numero=$dni" @{ Authorization = "Bearer $tokenCliente" } $null
Anotar "Consultar con rol CLIENTE (sin permiso)" 403 $r.Estado

$r = Llamar "GET" "$customer/clientes/por-documento?tipo=DNI&numero=$dni" $null $null
Anotar "Llamar directo a customer, sin gateway y sin token" 401 $r.Estado


Write-Host ""
Write-Host "Cuentas (account-service consulta a customer-service con el pase del operador)..." -ForegroundColor Cyan
$dni2 = [string](Get-Random -Minimum 10000000 -Maximum 99999999)
$cliente2 = @{ tipoDocumento = "DNI"; numeroDocumento = $dni2; nombres = "Luis"; apellidos = "Rojas Vega"; correo = "luis@correo.pe"; telefono = "912345678" } | ConvertTo-Json -Compress
$r = Llamar "POST" "$gateway/clientes" $cabOperador $cliente2
$clienteId = ""
if ($r.Estado -eq 201) { $clienteId = ($r.Cuerpo | ConvertFrom-Json).id }

$apertura = @{ clienteId = $clienteId; tipo = "AHORRO"; moneda = "PEN" } | ConvertTo-Json -Compress
$r = Llamar "POST" "$gateway/cuentas" $cabOperador $apertura
Anotar "Abrir una cuenta de ahorro en soles" 201 $r.Estado
$cuenta = $null
if ($r.Estado -eq 201) { $cuenta = $r.Cuerpo | ConvertFrom-Json }

$apertura2 = @{ clienteId = $clienteId; tipo = "CORRIENTE"; moneda = "USD" } | ConvertTo-Json -Compress
$r = Llamar "POST" "$gateway/cuentas" $cabOperador $apertura2
Anotar "Abrir una cuenta corriente en dolares" 201 $r.Estado

$r = Llamar "GET" "$gateway/cuentas?clienteId=$clienteId" $cabOperador $null
Anotar "Listar las cuentas del cliente" 200 $r.Estado

if ($cuenta) {
    Write-Host ("      Numero de cuenta: {0}   CCI: {1}" -f $cuenta.numeroCuenta, $cuenta.cci)
    $r = Llamar "GET" "$gateway/cuentas/por-numero?numero=$($cuenta.numeroCuenta)" $cabOperador $null
    Anotar "Buscar la cuenta por su numero" 200 $r.Estado

    $r = Llamar "POST" "$gateway/cuentas/$($cuenta.id)/bloquear" $cabOperador (@{ motivo = " " } | ConvertTo-Json -Compress)
    Anotar "Bloquear sin motivo" 400 $r.Estado

    $r = Llamar "POST" "$gateway/cuentas/$($cuenta.id)/bloquear" $cabOperador (@{ motivo = "Revision interna" } | ConvertTo-Json -Compress)
    Anotar "Bloquear con motivo" 200 $r.Estado

    $r = Llamar "POST" "$gateway/cuentas/$($cuenta.id)/desbloquear" $cabOperador $null
    Anotar "Desbloquear la cuenta" 200 $r.Estado
} else {
    Write-Host "      (No se pudo abrir la cuenta: se omiten las pruebas que la usan)" -ForegroundColor Yellow
}

$inexistente = @{ clienteId = [guid]::NewGuid().ToString(); tipo = "AHORRO"; moneda = "PEN" } | ConvertTo-Json -Compress
$r = Llamar "POST" "$gateway/cuentas" $cabOperador $inexistente
Anotar "Abrir cuenta para un cliente que no existe" 422 $r.Estado

$r = Llamar "POST" "$gateway/clientes/$clienteId/desactivar" $cabOperador $null
Anotar "Desactivar al cliente" 204 $r.Estado
$r = Llamar "POST" "$gateway/cuentas" $cabOperador $apertura
Anotar "Abrir cuenta para un cliente inactivo" 422 $r.Estado

$r = Llamar "GET" "$gateway/cuentas?clienteId=$clienteId" @{ Authorization = "Bearer $tokenCliente" } $null
Anotar "Consultar cuentas con rol CLIENTE (sin permiso)" 403 $r.Estado

$r = Llamar "GET" "$gateway/cuentas?clienteId=$clienteId" $null $null
Anotar "Consultar cuentas sin token" 401 $r.Estado


Write-Host ""
Write-Host "Dinero (transaction-service: depositos, retiros y transferencias)..." -ForegroundColor Cyan
$dni3 = [string](Get-Random -Minimum 10000000 -Maximum 99999999)
$cliente3 = @{ tipoDocumento = "DNI"; numeroDocumento = $dni3; nombres = "Marta"; apellidos = "Soto Ruiz"; correo = "marta@correo.pe"; telefono = "923456789" } | ConvertTo-Json -Compress
$r = Llamar "POST" "$gateway/clientes" $cabOperador $cliente3
$clienteMarta = ""
if ($r.Estado -eq 201) { $clienteMarta = ($r.Cuerpo | ConvertFrom-Json).id }
$aperturaMarta = @{ clienteId = $clienteMarta; tipo = "AHORRO"; moneda = "PEN" } | ConvertTo-Json -Compress
$cuentaA = $null
$cuentaB = $null
$r = Llamar "POST" "$gateway/cuentas" $cabOperador $aperturaMarta
if ($r.Estado -eq 201) { $cuentaA = $r.Cuerpo | ConvertFrom-Json }
$r = Llamar "POST" "$gateway/cuentas" $cabOperador $aperturaMarta
if ($r.Estado -eq 201) { $cuentaB = $r.Cuerpo | ConvertFrom-Json }

if ($cuentaA -and $cuentaB) {
    $sufijo = [guid]::NewGuid().ToString()
    $cabDeposito = $cabOperador + @{ "Idempotency-Key" = "dep-$sufijo" }
    $deposito = @{ cuentaId = $cuentaA.id; monto = [decimal]500.00; moneda = "PEN" } | ConvertTo-Json -Compress

    $r = Llamar "POST" "$gateway/depositos" $cabDeposito $deposito
    Anotar "Depositar S/ 500 en la cuenta A" 201 $r.Estado

    $r = Llamar "POST" "$gateway/depositos" $cabDeposito $deposito
    Anotar "Repetir el mismo deposito con la misma clave (no se duplica)" 200 $r.Estado

    $r = Llamar "GET" "$gateway/saldos/$($cuentaA.id)" $cabOperador $null
    $saldoA = $null
    if ($r.Estado -eq 200) { $saldoA = [decimal](($r.Cuerpo | ConvertFrom-Json).saldoDisponible) }
    Anotar "Saldo de A tras el deposito repetido (500, no 1000)" 500 $saldoA

    $cabTransferencia = $cabOperador + @{ "Idempotency-Key" = "tr-$sufijo" }
    $transferencia = @{ cuentaOrigenId = $cuentaA.id; cuentaDestinoId = $cuentaB.id; monto = [decimal]120.00; moneda = "PEN" } | ConvertTo-Json -Compress
    $r = Llamar "POST" "$gateway/transferencias" $cabTransferencia $transferencia
    Anotar "Transferir S/ 120 de A a B" 201 $r.Estado

    $r = Llamar "GET" "$gateway/saldos/$($cuentaA.id)" $cabOperador $null
    $saldoA = $null
    if ($r.Estado -eq 200) { $saldoA = [decimal](($r.Cuerpo | ConvertFrom-Json).saldoDisponible) }
    Anotar "Saldo de A despues de transferir (380)" 380 $saldoA

    $r = Llamar "GET" "$gateway/saldos/$($cuentaB.id)" $cabOperador $null
    $saldoB = $null
    if ($r.Estado -eq 200) { $saldoB = [decimal](($r.Cuerpo | ConvertFrom-Json).saldoDisponible) }
    Anotar "Saldo de B despues de recibir (120)" 120 $saldoB

    $cabSinFondos = $cabOperador + @{ "Idempotency-Key" = "sf-$sufijo" }
    $grande = @{ cuentaOrigenId = $cuentaA.id; cuentaDestinoId = $cuentaB.id; monto = [decimal]1000.00; moneda = "PEN" } | ConvertTo-Json -Compress
    $r = Llamar "POST" "$gateway/transferencias" $cabSinFondos $grande
    Anotar "Transferir mas de lo que hay (rechazada por fondos)" 422 $r.Estado

    $otroDeposito = @{ cuentaId = $cuentaA.id; monto = [decimal]900.00; moneda = "PEN" } | ConvertTo-Json -Compress
    $r = Llamar "POST" "$gateway/depositos" $cabDeposito $otroDeposito
    Anotar "Reutilizar la clave de un deposito con otro monto" 422 $r.Estado

    $r = Llamar "POST" "$gateway/depositos" $cabOperador $deposito
    Anotar "Depositar sin clave de idempotencia" 400 $r.Estado

    $cabRetiro = $cabOperador + @{ "Idempotency-Key" = "ret-$sufijo" }
    $retiro = @{ cuentaId = $cuentaA.id; monto = [decimal]100.00; moneda = "PEN" } | ConvertTo-Json -Compress
    $r = Llamar "POST" "$gateway/retiros" $cabRetiro $retiro
    Anotar "Retirar S/ 100 de A" 201 $r.Estado

    $r = Llamar "GET" "$gateway/saldos/$($cuentaA.id)" $cabOperador $null
    $saldoA = $null
    if ($r.Estado -eq 200) { $saldoA = [decimal](($r.Cuerpo | ConvertFrom-Json).saldoDisponible) }
    Anotar "Saldo de A tras el retiro (280)" 280 $saldoA

    $r = Llamar "GET" "$gateway/saldos/$($cuentaA.id)/movimientos?limite=2" $cabOperador $null
    Anotar "Ver los ultimos movimientos de A" 200 $r.Estado

    $r = Llamar "GET" "$gateway/saldos/$($cuentaA.id)" @{ Authorization = "Bearer $tokenCliente" } $null
    Anotar "Consultar saldos con rol CLIENTE (sin permiso)" 403 $r.Estado

    $r = Llamar "GET" "$gateway/saldos/$($cuentaA.id)" $null $null
    Anotar "Consultar saldos sin token" 401 $r.Estado
} else {
    Write-Host "      (No se pudieron abrir las cuentas: se omiten las pruebas de dinero)" -ForegroundColor Yellow
}


Write-Host ""
Write-Host "Auditoria y notificaciones (el cartero del Outbox reparte los avisos)..." -ForegroundColor Cyan
if ($cuentaA -and $clienteMarta) {
    $tokenAuditor = Obtener-Token "auditor1"
    if ($tokenAuditor) { $estadoAuditor = 200 } else { $estadoAuditor = 0 }
    Anotar "Login del auditor" 200 $estadoAuditor
    $cabAuditor = @{ Authorization = "Bearer $tokenAuditor" }

    # El cartero reparte cada 2 segundos: se espera hasta 40 segundos a que lleguen todos los avisos.
    $registros = @()
    $notificaciones = @()
    for ($i = 0; $i -lt 20; $i++) {
        $r1 = Llamar "GET" "$gateway/auditoria?cuentaId=$($cuentaA.id)" $cabAuditor $null
        if ($r1.Estado -eq 200) { $registros = @($r1.Cuerpo | ConvertFrom-Json) }
        $r2 = Llamar "GET" "$gateway/notificaciones?clienteId=$clienteMarta" $cabOperador $null
        if ($r2.Estado -eq 200) { $notificaciones = @($r2.Cuerpo | ConvertFrom-Json) }
        if ($registros.Count -ge 4 -and $notificaciones.Count -ge 5) { break }
        Start-Sleep -Seconds 2
    }
    Anotar "El auditor ve los 4 registros de la cuenta A (deposito, transferencia, rechazo y retiro)" 4 $registros.Count
    Anotar "Marta recibio 5 notificaciones (deposito, envio, recepcion, rechazo y retiro)" 5 $notificaciones.Count

    $r = Llamar "GET" "$gateway/auditoria?cuentaId=$($cuentaA.id)" $cabOperador $null
    Anotar "Un operador NO puede consultar la auditoria" 403 $r.Estado

    $r = Llamar "POST" "http://localhost:8085/eventos" $null "{}"
    Anotar "Enviar un evento a auditoria sin la clave interna" 401 $r.Estado
} else {
    Write-Host "      (No hay cuentas de la prueba anterior: se omiten las pruebas de auditoria)" -ForegroundColor Yellow
}

$fallos = @($resultados | Where-Object { -not $_ }).Count
Write-Host ""
if ($fallos -eq 0) {
    Write-Host "TODO CORRECTO: $($resultados.Count) de $($resultados.Count) pruebas pasaron." -ForegroundColor Green
} else {
    Write-Host "$fallos de $($resultados.Count) pruebas fallaron. Copia las lineas FALLO y pegalas en el chat." -ForegroundColor Red
}
