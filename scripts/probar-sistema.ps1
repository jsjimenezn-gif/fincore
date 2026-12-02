# Prueba de extremo a extremo de FinCore. Cada vez usa un DNI NUEVO, asi que se puede repetir sin conflictos.
# Uso, desde la carpeta fincore:
#   powershell -ExecutionPolicy Bypass -File .\scripts\probar-sistema.ps1

# -SoloGateway: para Kubernetes, donde solo el gateway es accesible desde afuera (los servicios internos no se exponen).
param([switch]$SoloGateway)

$gateway = "http://localhost:8080"
$customer = "http://localhost:8082"
if ($SoloGateway) { $customer = $gateway }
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

    # Cuenta cuantos elementos tiene una lista JSON. Se usa -InputObject (y no la tuberia) porque Windows PowerShell 5.1
    # entrega una lista como UN solo elemento cuando viene por tuberia, y entonces contaria siempre 1.
    function Contar-Elementos($json) {
        $datos = ConvertFrom-Json -InputObject $json
        if ($null -eq $datos) { return 0 }
        return @($datos).Count
    }

    # El cartero reparte cada 2 segundos: se espera hasta 40 segundos a que lleguen todos los avisos.
    $registros = 0
    $notificaciones = 0
    for ($i = 0; $i -lt 20; $i++) {
        $r1 = Llamar "GET" "$gateway/auditoria?cuentaId=$($cuentaA.id)" $cabAuditor $null
        if ($r1.Estado -eq 200) { $registros = Contar-Elementos $r1.Cuerpo }
        $r2 = Llamar "GET" "$gateway/notificaciones?clienteId=$clienteMarta" $cabOperador $null
        if ($r2.Estado -eq 200) { $notificaciones = Contar-Elementos $r2.Cuerpo }
        if ($registros -ge 4 -and $notificaciones -ge 5) { break }
        Start-Sleep -Seconds 2
    }
    Anotar "El auditor ve los 4 registros de la cuenta A (deposito, transferencia, rechazo y retiro)" 4 $registros
    Anotar "Marta recibio 5 notificaciones (deposito, envio, recepcion, rechazo y retiro)" 5 $notificaciones

    $r = Llamar "GET" "$gateway/auditoria?cuentaId=$($cuentaA.id)" $cabOperador $null
    Anotar "Un operador NO puede consultar la auditoria" 403 $r.Estado

    if (-not $SoloGateway) {
        $r = Llamar "POST" "http://localhost:8085/eventos" $null "{}"
        Anotar "Enviar un evento a auditoria sin la clave interna" 401 $r.Estado
    } else {
        Write-Host "      (Se omite la prueba del puerto interno de auditoria: en este modo no se expone)" -ForegroundColor Yellow
    }
} else {
    Write-Host "      (No hay cuentas de la prueba anterior: se omiten las pruebas de auditoria)" -ForegroundColor Yellow
}


Write-Host ""
Write-Host "Conversion de moneda (soles a dolares con cotizacion de 60 segundos)..." -ForegroundColor Cyan
if ($cuentaA -and $clienteMarta) {
    $aperturaUsd = @{ clienteId = $clienteMarta; tipo = "AHORRO"; moneda = "USD" } | ConvertTo-Json -Compress
    $cuentaUsd = $null
    $r = Llamar "POST" "$gateway/cuentas" $cabOperador $aperturaUsd
    Anotar "Abrir una cuenta de ahorro en dolares" 201 $r.Estado
    if ($r.Estado -eq 201) { $cuentaUsd = $r.Cuerpo | ConvertFrom-Json }

    $sufijoCambio = [guid]::NewGuid().ToString()
    $cabDepositoCambio = $cabOperador + @{ "Idempotency-Key" = "dcam-$sufijoCambio" }
    $depositoCambio = @{ cuentaId = $cuentaA.id; monto = [decimal]1000.00; moneda = "PEN" } | ConvertTo-Json -Compress
    $r = Llamar "POST" "$gateway/depositos" $cabDepositoCambio $depositoCambio
    Anotar "Depositar S/ 1000 mas en la cuenta A" 201 $r.Estado

    if ($cuentaUsd) {
        $pedidoCotizacion = @{ monedaOrigen = "PEN"; monedaDestino = "USD"; monto = [decimal]100.00 } | ConvertTo-Json -Compress
        $r = Llamar "POST" "$gateway/cotizaciones" $cabOperador $pedidoCotizacion
        Anotar "Cotizar S/ 100 a dolares" 201 $r.Estado
        $cotizacion = $null
        if ($r.Estado -eq 201) { $cotizacion = $r.Cuerpo | ConvertFrom-Json }

        if ($cotizacion) {
            Write-Host ("      Tasa: {0}   Recibiria: US$ {1}" -f $cotizacion.tasa, $cotizacion.montoDestino)
            $cabConversion = $cabOperador + @{ "Idempotency-Key" = "conv-$sufijoCambio" }
            $pedidoConversion = @{ cuentaOrigenId = $cuentaA.id; cuentaDestinoId = $cuentaUsd.id; cotizacionId = $cotizacion.id } | ConvertTo-Json -Compress
            $r = Llamar "POST" "$gateway/conversiones" $cabConversion $pedidoConversion
            Anotar "Convertir con la cotizacion" 201 $r.Estado

            $r = Llamar "POST" "$gateway/conversiones" $cabConversion $pedidoConversion
            Anotar "Repetir la conversion con la misma clave (no se convierte dos veces)" 200 $r.Estado

            $r = Llamar "GET" "$gateway/saldos/$($cuentaUsd.id)" $cabOperador $null
            $saldoUsd = $null
            if ($r.Estado -eq 200) { $saldoUsd = [decimal](($r.Cuerpo | ConvertFrom-Json).saldoDisponible) }
            Anotar "Saldo en dolares (100 / 3.7650 redondeado hacia abajo = 26.56)" 26.56 $saldoUsd

            $r = Llamar "GET" "$gateway/saldos/$($cuentaA.id)" $cabOperador $null
            $saldoPen = $null
            if ($r.Estado -eq 200) { $saldoPen = [decimal](($r.Cuerpo | ConvertFrom-Json).saldoDisponible) }
            Anotar "Saldo en soles (280 + 1000 - 100 = 1180)" 1180 $saldoPen

            $cabOtraClave = $cabOperador + @{ "Idempotency-Key" = "conv2-$sufijoCambio" }
            $r = Llamar "POST" "$gateway/conversiones" $cabOtraClave $pedidoConversion
            Anotar "Usar la misma cotizacion con otra clave (ya fue utilizada)" 422 $r.Estado
        }
    }
} else {
    Write-Host "      (No hay cuentas de la prueba anterior: se omiten las pruebas de conversion)" -ForegroundColor Yellow
}


Write-Host ""
Write-Host "Transferencias a otro banco (saga: reserva, envio a la camara y resultado)..." -ForegroundColor Cyan
if ($cuentaA) {
    $cciBueno = "00200112345678901234"
    $cciRechazado = "00200112345678900000"
    $sufijoIb = [guid]::NewGuid().ToString()

    $cabIb1 = $cabOperador + @{ "Idempotency-Key" = "ib1-$sufijoIb" }
    $pedidoIb1 = @{ cuentaOrigenId = $cuentaA.id; cciDestino = $cciBueno; monto = [decimal]50.00; moneda = "PEN" } | ConvertTo-Json -Compress
    $r = Llamar "POST" "$gateway/transferencias-interbancarias" $cabIb1 $pedidoIb1
    Anotar "Pedir una transferencia de S/ 50 a otro banco (queda en proceso)" 202 $r.Estado
    $idIb1 = $null
    if ($r.Estado -eq 202) { $idIb1 = ($r.Cuerpo | ConvertFrom-Json).id }

    $r = Llamar "GET" "$gateway/saldos/$($cuentaA.id)" $cabOperador $null
    $disponible = $null
    if ($r.Estado -eq 200) { $disponible = [decimal](($r.Cuerpo | ConvertFrom-Json).saldoDisponible) }
    Anotar "Los S/ 50 dejan de estar disponibles al instante (1130)" 1130 $disponible

    $estadoIb1 = ""
    for ($i = 0; $i -lt 20; $i++) {
        if ($idIb1) {
            $r = Llamar "GET" "$gateway/transferencias/$idIb1" $cabOperador $null
            if ($r.Estado -eq 200) { $estadoIb1 = ($r.Cuerpo | ConvertFrom-Json).estado }
        }
        if ($estadoIb1 -eq "COMPLETADA" -or $estadoIb1 -eq "REVERSADA") { break }
        Start-Sleep -Seconds 2
    }
    Anotar "La camara acepta y la operacion se completa" "COMPLETADA" $estadoIb1

    $r = Llamar "GET" "$gateway/saldos/$($cuentaA.id)" $cabOperador $null
    $contable = $null
    $reservado = $null
    if ($r.Estado -eq 200) {
        $saldos = $r.Cuerpo | ConvertFrom-Json
        $contable = [decimal]$saldos.saldoContable
        $reservado = [decimal]$saldos.saldoReservado
    }
    Anotar "El dinero salio de la cuenta (saldo contable 1130)" 1130 $contable
    Anotar "Ya no queda nada apartado (reservado 0)" 0 $reservado

    $cabIb2 = $cabOperador + @{ "Idempotency-Key" = "ib2-$sufijoIb" }
    $pedidoIb2 = @{ cuentaOrigenId = $cuentaA.id; cciDestino = $cciRechazado; monto = [decimal]30.00; moneda = "PEN" } | ConvertTo-Json -Compress
    $r = Llamar "POST" "$gateway/transferencias-interbancarias" $cabIb2 $pedidoIb2
    Anotar "Pedir una transferencia a un CCI que el otro banco rechazara" 202 $r.Estado
    $idIb2 = $null
    if ($r.Estado -eq 202) { $idIb2 = ($r.Cuerpo | ConvertFrom-Json).id }

    $estadoIb2 = ""
    for ($i = 0; $i -lt 20; $i++) {
        if ($idIb2) {
            $r = Llamar "GET" "$gateway/transferencias/$idIb2" $cabOperador $null
            if ($r.Estado -eq 200) { $estadoIb2 = ($r.Cuerpo | ConvertFrom-Json).estado }
        }
        if ($estadoIb2 -eq "COMPLETADA" -or $estadoIb2 -eq "REVERSADA") { break }
        Start-Sleep -Seconds 2
    }
    Anotar "El otro banco rechaza y la operacion se revierte" "REVERSADA" $estadoIb2

    $r = Llamar "GET" "$gateway/saldos/$($cuentaA.id)" $cabOperador $null
    $contable2 = $null
    if ($r.Estado -eq 200) { $contable2 = [decimal](($r.Cuerpo | ConvertFrom-Json).saldoDisponible) }
    Anotar "El dinero sigue en la cuenta tras la reversa (1130)" 1130 $contable2

    $cabIb3 = $cabOperador + @{ "Idempotency-Key" = "ib3-$sufijoIb" }
    $pedidoIb3 = @{ cuentaOrigenId = $cuentaA.id; cciDestino = "99900112345678901234"; monto = [decimal]10.00; moneda = "PEN" } | ConvertTo-Json -Compress
    $r = Llamar "POST" "$gateway/transferencias-interbancarias" $cabIb3 $pedidoIb3
    Anotar "Un CCI de nuestro propio banco se rechaza (use transferencia interna)" 400 $r.Estado

    $hoy = (Get-Date).ToUniversalTime().AddHours(-5).ToString("yyyy-MM-dd")
    $r = Llamar "GET" "$gateway/conciliaciones/interbancarias?fecha=$hoy" $cabOperador $null
    Anotar "Pedir el reporte de conciliacion de hoy" 200 $r.Estado
    $diferencias = -1
    if ($r.Estado -eq 200) { $diferencias = @(($r.Cuerpo | ConvertFrom-Json).diferencias).Count }
    Anotar "La conciliacion no encuentra diferencias con la camara" 0 $diferencias
} else {
    Write-Host "      (No hay cuentas de la prueba anterior: se omiten las pruebas interbancarias)" -ForegroundColor Yellow
}

$fallos = @($resultados | Where-Object { -not $_ }).Count
Write-Host ""
if ($fallos -eq 0) {
    Write-Host "TODO CORRECTO: $($resultados.Count) de $($resultados.Count) pruebas pasaron." -ForegroundColor Green
} else {
    Write-Host "$fallos de $($resultados.Count) pruebas fallaron. Copia las lineas FALLO y pegalas en el chat." -ForegroundColor Red
    # Codigo de salida distinto de 0: asi el CI (GitHub Actions) marca la prueba como fallida.
    exit 1
}
