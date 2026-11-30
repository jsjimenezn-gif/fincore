# Analiza la calidad de los servicios con SonarQube (corre en Docker) y deja un resumen en logs\resumen-calidad.txt
# Uso, desde la carpeta fincore (Docker encendido; conviene tener el sistema APAGADO por la memoria):
#   powershell -ExecutionPolicy Bypass -File .\scripts\analizar-calidad.ps1
# Para analizar solo algunos:  ... -Servicios transaction-service
param(
    [string[]]$Servicios = @("discovery-service", "auth-service", "customer-service", "account-service",
                             "transaction-service", "audit-service", "notification-service", "interbank-service", "api-gateway")
)

# Con "-File", una lista separada por comas llega como UN solo texto: aqui se separa en servicios.
$Servicios = @($Servicios | ForEach-Object { $_ -split "," } | Where-Object { $_ })

$raiz = Split-Path -Parent $PSScriptRoot
$sonar = "http://localhost:9000"
New-Item -ItemType Directory -Force -Path "$raiz\logs" | Out-Null

function Cabecera-Basica($usuario, $clave) {
    return @{ Authorization = "Basic " + [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("${usuario}:${clave}")) }
}

# 1) Encender SonarQube (la primera vez descarga la imagen, tarda varios minutos)
Write-Host "1/4 Encendiendo SonarQube..." -ForegroundColor Cyan
Push-Location $raiz
docker compose --profile calidad up -d sonarqube
Pop-Location

Write-Host "2/4 Esperando a que SonarQube este listo (puede tardar 2 a 4 minutos)..." -ForegroundColor Cyan
$listo = $false
for ($i = 0; $i -lt 90; $i++) {
    try {
        $estado = (Invoke-RestMethod -Uri "$sonar/api/system/status" -TimeoutSec 5).status
        if ($estado -eq "UP") { $listo = $true; break }
    } catch { }
    Start-Sleep -Seconds 4
}
if (-not $listo) {
    Write-Host "SonarQube no estuvo listo a tiempo. Mira: docker logs fincore-sonarqube" -ForegroundColor Red
    exit 1
}

# 2) Conseguir un token de acceso
$archivoToken = "$raiz\.sonar-token"
$token = $env:SONAR_TOKEN
if (-not $token -and (Test-Path $archivoToken)) { $token = (Get-Content $archivoToken -Raw).Trim() }
if (-not $token) {
    try {
        $nombre = "fincore-" + (Get-Date -Format "yyyyMMddHHmmss")
        $respuesta = Invoke-RestMethod -Method Post -Uri "$sonar/api/user_tokens/generate" -Headers (Cabecera-Basica "admin" "admin") -Body @{ name = $nombre }
        $token = $respuesta.token
        $token | Out-File -FilePath $archivoToken -Encoding ascii -NoNewline
        Write-Host "   Token creado y guardado en .sonar-token (no se sube a Git)."
    } catch {
        Write-Host "No pude crear el token solo (¿ya cambiaste la clave de admin?)." -ForegroundColor Red
        Write-Host "Hazlo a mano: abre $sonar, entra, menu de tu usuario > My Account > Security > Generate Token," -ForegroundColor Yellow
        Write-Host "y vuelve a ejecutar esto con:  `$env:SONAR_TOKEN = 'el-token-que-copiaste'" -ForegroundColor Yellow
        exit 1
    }
}
$cabToken = Cabecera-Basica $token ""

# 3) Analizar cada servicio (compila, prueba, mide cobertura y envia el analisis)
Write-Host "3/4 Analizando los servicios (cada uno compila y corre sus pruebas: tardara)..." -ForegroundColor Cyan
foreach ($servicio in $Servicios) {
    $carpeta = "$raiz\services\$servicio"
    $registro = "$raiz\logs\sonar-$servicio.log"
    Write-Host ("   {0} ..." -f $servicio)
    Push-Location $carpeta
    # Nombre completo del complemento: la abreviatura sonar:sonar no la conoce Maven.
    cmd /c ".\mvnw.cmd -B verify org.sonarsource.scanner.maven:sonar-maven-plugin:sonar -Dsonar.host.url=$sonar -Dsonar.token=$token -Dsonar.qualitygate.wait=true > `"$registro`" 2>&1"
    Pop-Location
    if (Select-String -Path $registro -Pattern "Analysis report uploaded" -Quiet) {
        $puerta = Select-String -Path $registro -Pattern "QUALITY GATE STATUS: (\w+)" | Select-Object -First 1
        $textoPuerta = "sin dato"
        if ($puerta) { $textoPuerta = $puerta.Matches[0].Groups[1].Value }
        Write-Host "      analisis enviado a SonarQube (puerta de calidad: $textoPuerta)"
    } else {
        Write-Host "      FALLO: mira logs\sonar-$servicio.log" -ForegroundColor Red
    }
}

# 4) Leer los resultados
Write-Host "4/4 Leyendo resultados..." -ForegroundColor Cyan
$filas = @()
foreach ($servicio in $Servicios) {
    $clave = "pe.fincore:$servicio"
    $puerta = "sin analisis"
    $m = @{ bugs = "-"; vulnerabilities = "-"; code_smells = "-"; security_hotspots = "-"; coverage = "-"; duplicated_lines_density = "-" }
    try {
        $puerta = (Invoke-RestMethod -Uri "$sonar/api/qualitygates/project_status?projectKey=$clave" -Headers $cabToken).projectStatus.status
        $medidas = (Invoke-RestMethod -Uri "$sonar/api/measures/component?component=$clave&metricKeys=bugs,vulnerabilities,code_smells,security_hotspots,coverage,duplicated_lines_density" -Headers $cabToken).component.measures
        foreach ($medida in $medidas) { $m[$medida.metric] = $medida.value }
    } catch { }
    $filas += [pscustomobject]@{
        Servicio = $servicio; Puerta = $puerta; Bugs = $m["bugs"]; Vulnerabilidades = $m["vulnerabilities"]
        Hotspots = $m["security_hotspots"]; Olores = $m["code_smells"]; Cobertura = $m["coverage"]; Duplicado = $m["duplicated_lines_density"]
    }
}
$tabla = ($filas | Format-Table -AutoSize | Out-String)
Write-Host ""
Write-Host $tabla
Write-Host "Puerta de calidad: OK = cumple, ERROR = no cumple. Detalle de cada problema: $sonar" -ForegroundColor Yellow
$tabla | Out-File -FilePath "$raiz\logs\resumen-calidad.txt" -Encoding utf8
Write-Host "Resumen guardado en logs\resumen-calidad.txt"
