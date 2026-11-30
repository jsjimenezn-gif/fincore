# Muestra en que punto esta el reparto de avisos (Outbox -> auditoria y notificaciones).
# Uso, con el sistema ENCENDIDO, desde la carpeta fincore:
#   powershell -ExecutionPolicy Bypass -File .\scripts\diagnosticar-avisos.ps1

$raiz = Split-Path -Parent $PSScriptRoot
New-Item -ItemType Directory -Force -Path "$raiz\logs" | Out-Null
# Todo lo que se muestre en pantalla tambien se guarda en logs\diagnostico.txt
Start-Transcript -Path "$raiz\logs\diagnostico.txt" -Force | Out-Null

function Consulta($base, $usuario, $titulo, $sql) {
    Write-Host ""
    Write-Host "== $titulo ==" -ForegroundColor Cyan
    # "| Out-Host" hace que el resultado tambien quede guardado en el archivo de registro.
    docker exec fincore-postgres psql -U $usuario -d $base -c $sql 2>&1 | Out-Host
}

Consulta "transaction_db" "transaction_user" "1. Avisos en la bandeja de salida, por estado" "SELECT estado, count(*) AS cantidad FROM outbox GROUP BY estado ORDER BY estado;"

Consulta "transaction_db" "transaction_user" "2. Los 12 avisos mas recientes" "SELECT tipo_evento, estado, intentos, to_char(creado_en AT TIME ZONE 'America/Lima', 'HH24:MI:SS') AS creado, left(ultimo_error, 160) AS ultimo_error FROM outbox ORDER BY creado_en DESC LIMIT 12;"

Consulta "audit_db" "audit_user" "3. Registros recibidos por auditoria" "SELECT count(*) AS registros, to_char(max(recibido_en) AT TIME ZONE 'America/Lima', 'HH24:MI:SS') AS ultimo_recibido FROM registros_auditoria;"

Consulta "notification_db" "notification_user" "4. Notificaciones creadas" "SELECT count(*) AS notificaciones, to_char(max(creada_en) AT TIME ZONE 'America/Lima', 'HH24:MI:SS') AS ultima FROM notificaciones;"

Consulta "transaction_db" "transaction_user" "2b. Cuando se creo y cuando se entrego cada aviso" "SELECT tipo_evento, to_char(creado_en AT TIME ZONE 'America/Lima', 'HH24:MI:SS') AS creado, to_char(publicado_en AT TIME ZONE 'America/Lima', 'HH24:MI:SS') AS publicado, round(EXTRACT(EPOCH FROM (publicado_en - creado_en))::numeric, 1) AS demora_seg FROM outbox ORDER BY creado_en DESC LIMIT 12;"

Consulta "audit_db" "audit_user" "3b. Cuando recibio auditoria cada registro" "SELECT tipo_operacion, resultado, to_char(ocurrido_en AT TIME ZONE 'America/Lima', 'HH24:MI:SS') AS ocurrio, to_char(recibido_en AT TIME ZONE 'America/Lima', 'HH24:MI:SS') AS recibido FROM registros_auditoria ORDER BY id DESC LIMIT 10;"

Consulta "notification_db" "notification_user" "4b. Cuando se creo cada notificacion" "SELECT plantilla, estado, to_char(creada_en AT TIME ZONE 'America/Lima', 'HH24:MI:SS') AS creada FROM notificaciones ORDER BY id DESC LIMIT 12;"

Write-Host ""
Write-Host "== 5. Servicios registrados en Eureka ==" -ForegroundColor Cyan
try {
    $respuesta = Invoke-RestMethod -Uri "http://localhost:8761/eureka/apps" -Headers @{ Accept = "application/json" }
    foreach ($app in @($respuesta.applications.application)) {
        $instancias = @($app.instance)
        "{0,-24} instancias: {1}   estado: {2}" -f $app.name, $instancias.Count, $instancias[0].status
    }
} catch {
    Write-Host "No se pudo consultar Eureka (http://localhost:8761)." -ForegroundColor Red
}
Write-Host ""
Stop-Transcript | Out-Null
Write-Host "Listo: el resultado quedo guardado en logs\diagnostico.txt" -ForegroundColor Green
