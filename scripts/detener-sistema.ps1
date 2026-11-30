# Detiene los servicios de FinCore que esten corriendo (solo programas Java en sus puertos).
# Uso, desde la carpeta fincore:
#   powershell -ExecutionPolicy Bypass -File .\scripts\detener-sistema.ps1

$puertos = @(8761, 8081, 8082, 8083, 8084, 8085, 8086, 8087, 8080)
$detenidos = 0
foreach ($puerto in $puertos) {
    $conexiones = Get-NetTCPConnection -LocalPort $puerto -State Listen -ErrorAction SilentlyContinue
    foreach ($conexion in $conexiones) {
        $proceso = Get-Process -Id $conexion.OwningProcess -ErrorAction SilentlyContinue
        if ($proceso -and $proceso.ProcessName -eq "java") {
            Write-Host "Deteniendo java en el puerto $puerto (proceso $($proceso.Id))"
            Stop-Process -Id $proceso.Id -Force
            $detenidos++
        }
    }
}
if ($detenidos -eq 0) { Write-Host "No habia servicios corriendo." } else { Write-Host "Listo: $detenidos servicio(s) detenido(s)." -ForegroundColor Green }
