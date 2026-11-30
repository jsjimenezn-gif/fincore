# Apaga y elimina los contenedores de los 9 servicios. PostgreSQL y sus datos NO se tocan.
$raiz = Split-Path -Parent $PSScriptRoot
Set-Location $raiz
$servicios = @("discovery-service", "auth-service", "customer-service", "account-service", "transaction-service",
               "audit-service", "notification-service", "interbank-service", "api-gateway")
docker compose --profile sistema stop $servicios
docker compose --profile sistema rm -f $servicios
Write-Host "Servicios en contenedores apagados. (PostgreSQL sigue encendido; sus datos se conservan.)" -ForegroundColor Green
