# Elimina FinCore del Kubernetes local (namespace fincore). Se borran tambien los datos de PostgreSQL DE KUBERNETES
# (los de Docker Compose y los del sistema local NO se tocan).
param([string]$Contexto = "docker-desktop")
$actual = kubectl config current-context 2>$null
if ($actual -ne $Contexto) {
    Write-Host "El contexto actual de kubectl es '$actual', no '$Contexto'. No borro nada." -ForegroundColor Red
    exit 1
}
kubectl delete namespace fincore --ignore-not-found
Write-Host "FinCore eliminado de Kubernetes." -ForegroundColor Green
