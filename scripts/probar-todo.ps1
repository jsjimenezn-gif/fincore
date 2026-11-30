# Prueba TODOS los servicios (igual que lo hace GitHub Actions) y deja un resumen en logs\resumen-pruebas.txt
# Uso, desde la carpeta fincore (Docker encendido, el sistema puede estar apagado):
#   powershell -ExecutionPolicy Bypass -File .\scripts\probar-todo.ps1
# Para probar solo algunos:  ... -Servicios transaction-service,api-gateway
param(
    [string[]]$Servicios = @("discovery-service", "auth-service", "customer-service", "account-service",
                             "transaction-service", "audit-service", "notification-service", "interbank-service", "api-gateway"),
    [string]$Fase = "verify"
)

# Con "-File", una lista separada por comas llega como UN solo texto: aqui se separa en servicios.
$Servicios = @($Servicios | ForEach-Object { $_ -split "," } | Where-Object { $_ })

$raiz = Split-Path -Parent $PSScriptRoot
New-Item -ItemType Directory -Force -Path "$raiz\logs" | Out-Null
$resultados = @()

foreach ($servicio in $Servicios) {
    $carpeta = "$raiz\services\$servicio"
    $registro = "$raiz\logs\pruebas-$servicio.log"
    Write-Host ("Probando {0} ..." -f $servicio) -ForegroundColor Cyan

    # Se borran los informes viejos para no confundirlos con los de esta ejecucion.
    Remove-Item -Recurse -Force "$carpeta\target\surefire-reports" -ErrorAction SilentlyContinue
    Remove-Item -Recurse -Force "$carpeta\target\site\jacoco" -ErrorAction SilentlyContinue

    $inicio = Get-Date
    Push-Location $carpeta
    cmd /c ".\mvnw.cmd -B $Fase > `"$registro`" 2>&1"
    $codigo = $LASTEXITCODE
    Pop-Location
    $segundos = [int]((Get-Date) - $inicio).TotalSeconds

    $total = 0; $fallos = 0; $errores = 0
    foreach ($archivo in @(Get-ChildItem "$carpeta\target\surefire-reports\*.txt" -ErrorAction SilentlyContinue)) {
        $linea = Select-String -Path $archivo.FullName -Pattern "Tests run: (\d+), Failures: (\d+), Errors: (\d+)" | Select-Object -First 1
        if ($linea) {
            $total += [int]$linea.Matches[0].Groups[1].Value
            $fallos += [int]$linea.Matches[0].Groups[2].Value
            $errores += [int]$linea.Matches[0].Groups[3].Value
        }
    }

    $cobertura = "n/d"
    $csv = "$carpeta\target\site\jacoco\jacoco.csv"
    if (Test-Path $csv) {
        $perdidas = 0; $cubiertas = 0
        foreach ($fila in (Import-Csv $csv)) { $perdidas += [int]$fila.LINE_MISSED; $cubiertas += [int]$fila.LINE_COVERED }
        if (($perdidas + $cubiertas) -gt 0) { $cobertura = ("{0:N1} %" -f (100.0 * $cubiertas / ($perdidas + $cubiertas))) }
    }

    $estado = "OK"
    if ($codigo -ne 0) { $estado = "FALLO" }
    $resultados += [pscustomobject]@{ Servicio = $servicio; Estado = $estado; Pruebas = $total; Fallos = ($fallos + $errores); Cobertura = $cobertura; Segundos = $segundos }
    Write-Host ("   {0}: {1} ({2} pruebas, cobertura {3}, {4} s)" -f $servicio, $estado, $total, $cobertura, $segundos)
}

$tabla = ($resultados | Format-Table -AutoSize | Out-String)
Write-Host ""
Write-Host $tabla
$sumaPruebas = ($resultados | Measure-Object -Property Pruebas -Sum).Sum
$falloTotal = @($resultados | Where-Object { $_.Estado -ne "OK" }).Count
if ($falloTotal -eq 0) {
    $conclusion = "TODO CORRECTO: $sumaPruebas pruebas en $($resultados.Count) servicios."
    Write-Host $conclusion -ForegroundColor Green
} else {
    $conclusion = "HAY $falloTotal SERVICIO(S) CON FALLOS. Mira logs\pruebas-<servicio>.log"
    Write-Host $conclusion -ForegroundColor Red
}
($tabla + "`r`n" + $conclusion) | Out-File -FilePath "$raiz\logs\resumen-pruebas.txt" -Encoding utf8
Write-Host "Resumen guardado en logs\resumen-pruebas.txt"
