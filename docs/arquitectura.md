# Arquitectura de FinCore (tal como quedó construida)

Este documento describe lo que **existe** en el código. El diseño original (12 fases) tenía algunas diferencias, que se
listan al final.

## 1. Vista general

```
                         Cliente / Operador / Auditor
                                      |
                              [ api-gateway :8080 ]      valida el token JWT, enruta por nombre
                                      |
     +--------------+-------------+---+-----------+---------------+----------------+
     |              |             |               |               |                |
 auth-service  customer-svc  account-svc   transaction-svc   audit-svc     notification-svc
   :8081         :8082         :8083          :8084           :8085          :8086
     |              |             |               |  \            ^               ^
  auth_db      customer_db    account_db    transaction_db  \       |               |
                                  ^               |    outbox ----+---------------+   (reparto con reintentos)
                                  |               |  \
                                  +-- consulta ---+   \--> interbank-service :8087 (cámara simulada)
                               (¿existe y está activa?)          interbank_db
```

Cada servicio tiene **su propia base de datos** en PostgreSQL (un usuario por base). Ningún servicio lee la base de otro.

## 2. Responsabilidades y datos

| Servicio | Es dueño de | Habla con |
|---|---|---|
| auth-service | Usuarios, claves (BCrypt), claves RSA de firma | Nadie |
| customer-service | Clientes y contacto | Nadie |
| account-service | Datos de la cuenta: número, CCI, tipo, moneda, estado | customer-service (¿el cliente está activo?) |
| transaction-service | **Saldos y movimientos**, cotizaciones, límites, claves de idempotencia, bandeja de salida (Outbox), saga interbancaria | account-service (¿la cuenta existe y está activa?), interbank-service |
| audit-service | Registro inmutable de operaciones | Recibe avisos de transaction-service |
| notification-service | Notificaciones a clientes | Recibe avisos de transaction-service |
| interbank-service | Órdenes recibidas por la cámara simulada | Recibe órdenes de transaction-service |

**Decisión clave:** los saldos viven en `transaction-service` (el libro contable) y no en `account-service`. Así, mover dinero es
una sola transacción de base de datos.

## 3. Flujos importantes

### Transferencia interna (una sola transacción)
1. Se revisa la clave de idempotencia (¿ya se hizo?). 2. Se consulta a account-service (cuentas activas, moneda correcta;
**si no responde, se rechaza**). 3. En una transacción: se reserva la clave, se bloquean las dos cuentas **en orden fijo**, se
comprueban límites (por operación y por día en hora de Lima), se mueve el dinero con dos asientos (débito y crédito), se guarda
el aviso en el Outbox. 4. Los rechazos por fondos o límites **también quedan registrados**.

### Conversión de moneda
Cotización (precio fijo 60 s, un solo uso) y luego conversión con **cuatro asientos** por cuentas puente de la mesa de cambio:
cliente → puente (moneda de origen) y puente → cliente (moneda de destino). Cada moneda cuadra por separado. Solo entre cuentas
del mismo cliente; se redondea siempre hacia abajo; si el banco no tiene liquidez, se rechaza.

### Transferencia a otro banco (saga)
`POST` → reserva el dinero y queda `EN_PROCESO` (202) → un proceso en segundo plano envía la orden con una referencia única →
consulta la respuesta → **aceptada:** confirma la reserva (el dinero sale) y queda `COMPLETADA`; **rechazada:** libera la reserva
y queda `REVERSADA`; **sin respuesta en 10 minutos:** pasa a revisión manual (el dinero sigue apartado). Una conciliación compara
el registro propio con el de la cámara e informa diferencias.

### Avisos entre servicios (Outbox)
El aviso se guarda en la misma transacción que el movimiento. Un proceso lo reparte cada 2 segundos a auditoría y notificaciones;
si un destino falla, reintenta con esperas de 2, 4, 8… hasta 60 s y, tras 10 intentos, lo marca como `MUERTO`. La entrega es **al
menos una vez**: los destinos reconocen los avisos repetidos por su identificador.

## 4. Seguridad
- Tokens JWT firmados con RS256 (15 minutos). Las claves públicas se publican en un punto estándar (JWKS). La clave de firma
  llega por `FINCORE_JWT_CLAVE_PRIVADA` (en Azure, desde Key Vault); el JWKS puede publicar también la anterior para rotarla.
  Solo el perfil `dev` genera una clave temporal.
- Sin perfil `dev`, ningún servicio tiene claves por defecto: si falta una, no arranca.
- El gateway limita los intentos de inicio de sesión por dirección IP (10 por minuto; responde 429 con `Retry-After`).
- El gateway **y** cada servicio verifican el token (defensa en capas). Roles: OPERADOR, CLIENTE, AUDITOR.
- Inicio de sesión: BCrypt, bloqueo tras 5 intentos fallidos durante 15 minutos (429 con `Retry-After`), misma respuesta si el
  usuario no existe o la clave es incorrecta.
- Entre servicios internos: clave interna comparada en tiempo constante; los puntos internos no se exponen por el gateway.
- En esta versión **solo los operadores mueven dinero** (ventanilla asistida).

## 5. Datos
- Migraciones con Flyway (10 en total). Reglas en la propia base: saldo nunca negativo, reservado nunca mayor al saldo, montos
  positivos, estados válidos.
- Auditoría inmutable: disparadores que rechazan `UPDATE`, `DELETE` y `TRUNCATE`.
- Dinero siempre `NUMERIC(19,2)`.
- Historial paginado por cursor (no por número de página).

## 6. Calidad
475 pruebas; JaCoCo con mínimo del 60 %; pruebas de arquitectura (el dominio no depende de Spring ni de la base de datos);
SonarQube; GitHub Actions; Dependabot.

## 7. Operación
Imágenes de dos etapas, sin root; Docker Compose; manifiestos de Kubernetes (sondas de salud, sin root, sistema de archivos de
solo lectura, políticas de red, claves en `Secret`). En Kubernetes se prescinde de Eureka.

## 8. Diferencias con el diseño original

| Diseño original | Lo construido | Motivo |
|---|---|---|
| Spring Boot 3 | Spring Boot 4.2 y Spring Cloud 2026.0 | Versiones vigentes al construirlo |
| Azure Service Bus para los avisos | Outbox sobre PostgreSQL con reparto HTTP | Recorte de alcance; el patrón es el mismo |
| Auditoría en Cosmos DB | Auditoría en PostgreSQL con disparadores | Recorte de alcance |
| Despliegue en AKS | Kubernetes local; Azure solo documentado | Recorte de alcance |
| Cliente opera sus propias cuentas | Solo operadores mueven dinero | Exige verificar que la cuenta es suya |
| Métricas y trazas distribuidas | Métricas Prometheus y trazas OpenTelemetry en el código; colector y paneles solo documentados | Sin nube no hay dónde verlas |

## 9. Deuda técnica conocida
Tokens de renovación (refresh tokens); segundo factor;
cumplimiento completo de la Ley 29733 y del SPLAFT (solo diseñados); verificación de saldos al desactivar un cliente (hoy es
provisional); paneles y alertas de observabilidad; autoescalado; despliegue real en la nube (proceso descrito en
`docs/despliegue-azure.md`).
