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

$fallos = @($resultados | Where-Object { -not $_ }).Count
Write-Host ""
if ($fallos -eq 0) {
    Write-Host "TODO CORRECTO: $($resultados.Count) de $($resultados.Count) pruebas pasaron." -ForegroundColor Green
} else {
    Write-Host "$fallos de $($resultados.Count) pruebas fallaron. Copia las lineas FALLO y pegalas en el chat." -ForegroundColor Red
}
