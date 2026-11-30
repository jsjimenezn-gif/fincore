# Lista cada hallazgo de SonarQube (regla, archivo, linea y mensaje) y lo guarda en logs\detalle-calidad.txt
# Requiere SonarQube encendido (http://localhost:9000) y haber ejecutado antes analizar-calidad.ps1.
param(
    [string[]]$Servicios = @("discovery-service", "auth-service", "customer-service", "account-service",
                             "transaction-service", "audit-service", "notification-service", "interbank-service", "api-gateway")
)
# Con "-File", una lista separada por comas llega como UN solo texto: aqui se separa en servicios.
$Servicios = @($Servicios | ForEach-Object { $_ -split "," } | Where-Object { $_ })

$raiz = Split-Path -Parent $PSScriptRoot
$sonar = "http://localhost:9000"
New-Item -ItemType Directory -Force -Path "$raiz\logs" | Out-Null

$token = $env:SONAR_TOKEN
if (-not $token -and (Test-Path "$raiz\.sonar-token")) { $token = (Get-Content "$raiz\.sonar-token" -Raw).Trim() }
if (-not $token) { Write-Host "No hay token: ejecuta primero analizar-calidad.ps1" -ForegroundColor Red; exit 1 }
$cab = @{ Authorization = "Basic " + [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes("${token}:")) }

$lineas = New-Object System.Collections.Generic.List[string]
foreach ($servicio in $Servicios) {
    $clave = "pe.fincore:$servicio"
    $lineas.Add("")
    $lineas.Add("===== $servicio =====")
    try {
        $r = Invoke-RestMethod -Uri "$sonar/api/issues/search?componentKeys=$clave&resolved=false&ps=100" -Headers $cab
        if ($r.issues.Count -eq 0) { $lineas.Add("  (sin hallazgos)") }
        foreach ($i in $r.issues) {
            $archivo = ($i.component -replace "^.*?:", "")
            $lineas.Add(("  [{0}/{1}] {2} - {3}:{4} - {5}" -f $i.severity, $i.type, $i.rule, $archivo, $i.line, $i.message))
        }
    } catch {
        $lineas.Add("  (no se pudo leer: " + $_.Exception.Message + ")")
    }
    try {
        $h = Invoke-RestMethod -Uri "$sonar/api/hotspots/search?projectKey=$clave&ps=100" -Headers $cab
        foreach ($x in $h.hotspots) {
            $archivo = ($x.component -replace "^.*?:", "")
            $lineas.Add(("  [HOTSPOT/{0}] {1} - {2}:{3} - {4}" -f $x.vulnerabilityProbability, $x.ruleKey, $archivo, $x.line, $x.message))
        }
    } catch { }
}
$lineas | ForEach-Object { Write-Host $_ }
$lineas | Out-File -FilePath "$raiz\logs\detalle-calidad.txt" -Encoding utf8
Write-Host ""
Write-Host "Listo: detalle guardado en logs\detalle-calidad.txt" -ForegroundColor Green
