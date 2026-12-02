# FinCore

Plataforma bancaria de **microservicios** con contexto peruano: cuentas en soles y dólares, depósitos, retiros, transferencias
internas y a otros bancos, conversión de moneda, auditoría inmutable y notificaciones. Proyecto de práctica para un perfil de
**Backend Developer Java en banca y finanzas**.

> Varias piezas externas son **simuladas** (la cámara interbancaria, el proveedor de tipo de cambio y el envío de correos).
> Ver "Qué es real y qué es simulado" más abajo.

## Qué incluye

| Servicio | Puerto | Para qué sirve |
|---|---|---|
| `api-gateway` | 8080 | Única puerta de entrada: valida el token y enruta |
| `auth-service` | 8081 | Inicio de sesión, tokens JWT firmados (RS256), bloqueo por intentos fallidos |
| `customer-service` | 8082 | Clientes (DNI, RUC, CE), datos de contacto, activar o desactivar |
| `account-service` | 8083 | Cuentas (ahorro y corriente, PEN y USD), número de cuenta y CCI, bloqueo |
| `transaction-service` | 8084 | **El corazón:** libro contable, depósitos, retiros, transferencias, conversión de moneda, transferencias a otros bancos |
| `audit-service` | 8085 | Registro de auditoría que la base de datos impide modificar o borrar |
| `notification-service` | 8086 | Avisos al cliente (envío de correo simulado) |
| `interbank-service` | 8087 | Cámara interbancaria simulada |
| `discovery-service` | 8761 | Directorio de servicios (Eureka); se usa fuera de Kubernetes |

## Decisiones de diseño más importantes

- **El dinero es exacto:** `BigDecimal` con 2 decimales; si llegan más, se rechaza (no se redondea en silencio).
- **Libro contable de partida doble:** cada movimiento deja un débito y un crédito por el mismo monto. Una regla de la base de datos impide saldos negativos.
- **Operaciones atómicas y seguras ante la concurrencia:** una transferencia interna es una sola transacción; las cuentas se bloquean siempre en el mismo orden para evitar bloqueos cruzados.
- **Idempotencia:** cada operación lleva una clave única; un reintento no mueve el dinero dos veces.
- **Patrón Outbox:** el aviso para auditoría y notificaciones se guarda en la misma transacción que el movimiento; un proceso aparte lo reparte con reintentos.
- **Saga para transferencias a otros bancos:** reservar, enviar, confirmar o revertir, con conciliación diaria.
- **Seguridad en capas:** el gateway y cada servicio validan el token; roles OPERADOR, CLIENTE y AUDITOR; claves internas entre servicios.
- **Arquitectura hexagonal**, protegida por pruebas automáticas de arquitectura (ArchUnit).

## Cómo ejecutarlo

Requisitos: Windows 11, JDK 21, Docker Desktop.

| Quiero... | Comando (desde esta carpeta) |
|---|---|
| Ejecutar todo como programas locales | `scripts\iniciar-sistema.ps1` |
| Ejecutar todo en contenedores | `scripts\iniciar-contenedores.ps1` |
| Ejecutar todo en Kubernetes local | `scripts\iniciar-k8s.ps1` |
| Probar el sistema de punta a punta | `scripts\probar-sistema.ps1` (con `-SoloGateway` en Kubernetes) |
| Probar todos los servicios (unitarias e integración) | `scripts\probar-todo.ps1` |
| Analizar la calidad con SonarQube | `scripts\analizar-calidad.ps1` |

Se ejecutan con `powershell -ExecutionPolicy Bypass -File .\scripts\<archivo>`. Antes de la primera ejecución hay que crear el
archivo `.env` a partir de `.env.example`. Usuarios de desarrollo: `operador1` (OPERADOR), `cliente1` (CLIENTE) y `auditor1`
(AUDITOR), todos con la clave `Clave-123` (solo para desarrollo).

### Claves y perfil `dev`

Los tres modos de ejecución activan el perfil **`dev`**: claves de desarrollo conocidas, los usuarios de prueba y una clave de
firma de tokens temporal. **Sin ese perfil, cada servicio exige sus claves y no arranca si falta alguna** (así nunca se usa
por error una clave pública fuera de tu computadora):

| Variable | Quién la usa |
|---|---|
| `AUTH_DB_PASSWORD`, `CUSTOMER_DB_PASSWORD`, `ACCOUNT_DB_PASSWORD`, `TRANSACTION_DB_PASSWORD`, `AUDIT_DB_PASSWORD`, `NOTIFICATION_DB_PASSWORD`, `INTERBANK_DB_PASSWORD` | La clave de la base de cada servicio |
| `CLAVE_INTERNA` | audit, notification, interbank y transaction (llamadas internas) |
| `FINCORE_JWT_CLAVE_PRIVADA` | auth-service: clave RSA de firma en formato PEM (PKCS#8). Opcional: `FINCORE_JWT_CLAVE_PUBLICA_ANTERIOR` para rotarla |


## Observabilidad

- **Métricas:** cada servicio interno publica `/actuator/prometheus` (el gateway no, porque es público).
- **Trazas:** OpenTelemetry. Cada línea del registro lleva `traceId` y `spanId`, y el `traceId` viaja entre servicios, así que
  una operación se puede seguir de punta a punta. Se envían a un colector solo si se configura
  `management.opentelemetry.tracing.export.otlp.endpoint`.
- **Registros en JSON** (formato ECS) en Kubernetes, listos para Azure Monitor / Log Analytics.

## Calidad

- **475 pruebas automáticas** en 9 servicios: unitarias, de integración con PostgreSQL real (Testcontainers), de API, de
  concurrencia (operaciones simultáneas, doble clic) y de arquitectura.
- Cobertura de líneas entre **88 % y 97 %** en los servicios con lógica (JaCoCo exige un mínimo del 60 %); el directorio de
  servicios solo contiene la clase principal.
- **SonarQube:** puerta de calidad aprobada, 0 bugs, 0 vulnerabilidades. Los falsos positivos están justificados junto al código.
- **GitHub Actions** (`.github/workflows/ci.yml`): compila y prueba los 9 servicios, construye las 9 imágenes y las revisa
  con Trivy, busca secretos en el historial (gitleaks), valida los manifiestos de Kubernetes (kubeconform) y ejecuta la prueba
  de punta a punta con Docker Compose. Se ejecuta al subir el repositorio a GitHub.

## Qué es real y qué es simulado

| Real | Simulado |
|---|---|
| Libro contable, saldos, idempotencia, concurrencia, límites | La cámara interbancaria (reglas de ejemplo) |
| Seguridad con tokens JWT y roles | El tipo de cambio (valor de referencia fijo y margen del 0.8 %) |
| Outbox, saga, conciliación | El envío de correos (queda en base de datos y en el registro) |
| Imágenes, Compose y Kubernetes locales | El despliegue en Azure (solo documentado, ver `docs/despliegue-azure.md`) |

## Documentación

- `docs/arquitectura.md`: arquitectura tal como quedó construida y decisiones.
- `docs/calidad-y-ci.md`: calidad, cobertura, SonarQube y GitHub Actions.
- `docs/contenedores-y-kubernetes.md`: contenedores, Kubernetes y equivalencias con Azure.
- `docs/despliegue-azure.md`: cómo se desplegaría en Azure paso a paso, cuánto costaría y cómo borrarlo todo (sin desplegar).
