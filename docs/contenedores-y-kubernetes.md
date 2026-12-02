# Contenedores y Kubernetes en FinCore

## Tres formas de ejecutar el mismo sistema

| Forma | Comando | Para qué sirve | Servicios | Directorio de servicios |
|---|---|---|---|---|
| Programas locales | `scripts\iniciar-sistema.ps1` | Desarrollar y depurar rápido | 9 | Eureka |
| Contenedores (Docker Compose) | `scripts\iniciar-contenedores.ps1` | Probar el sistema empaquetado, como en un servidor | 9 | Eureka |
| Kubernetes local | `scripts\iniciar-k8s.ps1` | Probar lo que se desplegaría en Azure (AKS) | 8 | El propio Kubernetes (DNS) |

**Nunca dos a la vez**: usan los mismos puertos y la misma memoria. Detén una antes de encender otra.

En Compose los puertos se publican solo en `127.0.0.1`: se llega a ellos desde tu computadora, pero no desde otra de la misma red.

## Cómo está empaquetado cada servicio (Dockerfile)

- **Dos etapas.** La primera compila con Maven y el JDK completo; la segunda solo lleva el JRE y el `.jar`. La imagen final es más pequeña y no incluye herramientas de compilación que un atacante podría aprovechar.
- **Usuario sin privilegios** (UID 10001), con número fijo porque Kubernetes lo exige para verificar que no se ejecute como administrador.
- **Memoria acotada**: la JVM usa como máximo el 70 % de la memoria del contenedor.

## Qué cambia en Kubernetes y por qué

| Tema | Decisión | Razón |
|---|---|---|
| Eureka | **Se elimina** | Kubernetes ya tiene directorio de servicios (cada servicio se encuentra por su nombre). Mantener Eureka sería duplicar |
| Salud | Sondas `startup`, `liveness` y `readiness` sobre `/actuator/health/...` | `liveness`: ¿sigue vivo? (si no, se reinicia). `readiness`: ¿puede atender? (si no, no recibe tráfico). En los servicios con base de datos, estar listo incluye poder hablar con ella |
| Seguridad del pod | Sin root, sistema de archivos de solo lectura, sin privilegios adicionales, sin token del API de Kubernetes | Reduce el daño si alguien vulnera un servicio |
| Red | Por defecto nadie entra; el gateway es la única puerta desde afuera, y cada servicio solo acepta a quien lo llama (por ejemplo, PostgreSQL solo a los servicios con base de datos y la cámara interbancaria solo a transaction-service) | Si alguien vulnera un servicio, no puede saltar a cualquier otro |
| Perfil | `SPRING_PROFILES_ACTIVE=dev` en Compose y en el Kubernetes local | Usuarios de prueba y clave de firma temporal; en Azure no se activa |
| Registros | JSON (ECS) en Kubernetes | Listos para buscarlos en Log Analytics |
| Claves | `Secret` (solo desarrollo local) | En Azure vendrían de Key Vault |
| Recursos | `requests` y `limits` de memoria | Para que Kubernetes ubique bien los pods y un servicio defectuoso no consuma toda la memoria |
| Arranque | Los servicios con base de datos esperan a PostgreSQL (`initContainer`) | Evitan reinicios innecesarios al arrancar |

## Cómo sería en Azure (AKS): documentado, no desplegado

El proceso completo (comandos, costos y cómo borrar todo) está en [`despliegue-azure.md`](despliegue-azure.md).

| Pieza local | Equivalente en Azure |
|---|---|
| Imágenes `fincore/<servicio>:local` | **Azure Container Registry (ACR)**, publicadas por GitHub Actions |
| Kubernetes de Docker Desktop | **Azure Kubernetes Service (AKS)** |
| PostgreSQL en un pod | **Azure Database for PostgreSQL – Flexible Server** (gestionado, con copias de seguridad y alta disponibilidad) |
| `Secret` con claves | **Azure Key Vault** + controlador CSI de secretos + **Workload Identity** (sin claves en archivos) |
| Servicio `LoadBalancer` del gateway | **Ingress** (Application Gateway for Containers o NGINX) con TLS |
| Outbox sobre PostgreSQL | **Azure Service Bus** (colas y temas) |
| Auditoría en PostgreSQL | **Azure Cosmos DB** (clave de partición actor + mes) o almacenamiento inmutable |
| Cámara interbancaria simulada | Integración real con la CCE mediante un proveedor autorizado |
| Registros en archivos | **Azure Monitor / Log Analytics** y **Application Insights** (métricas, trazas) |
| Políticas de red | Calico o Azure CNI con políticas de red activadas |

**Qué faltaría para producción** (fuera del alcance de este proyecto): varias réplicas y autoescalado (HPA), `PodDisruptionBudget`, TLS entre servicios, copias de seguridad y pruebas de recuperación, paneles y alertas de observabilidad, y revisión de seguridad independiente.

## Pasos para probar en tu computadora

1. Apagar el sistema local: `scripts\detener-sistema.ps1`.
2. Contenedores: `scripts\iniciar-contenedores.ps1`, luego `scripts\probar-sistema.ps1` (58 comprobaciones), luego `scripts\detener-contenedores.ps1`.
3. Kubernetes: activar Kubernetes en Docker Desktop (Settings > Kubernetes > Enable), `scripts\iniciar-k8s.ps1`, luego `scripts\probar-sistema.ps1 -SoloGateway` (57 comprobaciones), luego `scripts\detener-k8s.ps1`.

Los resultados de arranque quedan en `logs\contenedores.txt` y `logs\k8s.txt`.
