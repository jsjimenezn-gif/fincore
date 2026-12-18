# Bitácora: FinCore en Azure, paso a paso

Registro real de cómo se llevó FinCore a Azure, comando por comando, con la salida que devolvió Azure
y capturas del portal. Sirve de evidencia de que el proceso se entendió y se hizo, y de guía para repetirlo.

- Guía de referencia (el "qué" y el "por qué"): [`../../despliegue-azure.md`](../../despliegue-azure.md)
- Esta bitácora (el "lo hice así y esto pasó"): este archivo
- Capturas: carpeta [`capturas/`](capturas/)

**Cuenta usada:** cuenta gratuita de Azure (crédito inicial de prueba). Por eso cada paso indica si cuesta dinero.

**Datos ocultos a propósito:** el ID de suscripción, el ID del directorio (tenant) y el correo se reemplazan por
`xxxxxxxx-...`. No son contraseñas, pero no hace falta publicarlos.

| Etapa | Estado | Fecha |
|-------|--------|-------|
| 1. Herramientas e inicio de sesión | ✅ Hecha | 2026-12-11 |
| 2. Grupo de recursos y alerta de gasto | ✅ Hecha | 2026-12-11 |
| 3. Registro de imágenes (ACR) | ✅ Hecha (auth-service y api-gateway subidos) | 2026-12-11 |
| 4. PostgreSQL Flexible Server | ✅ Hecha (servidor en Central US + base auth_db) | 2026-12-11 |
| 5. Key Vault e identidad administrada | ✅ Hecha (2 secretos + identidad id-fincore con 2 roles) | 2026-12-14 |
| 6. Container Apps y prueba de punta a punta | ✅ Hecho (login real desde Internet) | 2026-12-18 |
| 7. Despliegue automático con GitHub Actions | ⏳ Pendiente | |
| 8. Borrado de todo | ⏳ Pendiente | |

---

## Etapa 1. Herramientas e inicio de sesión

**Costo:** 0 USD.

### 1.1 Instalar Azure CLI

```powershell
winget install --exact --id Microsoft.AzureCLI
az version
```

```text
{
  "azure-cli": "2.94.0",
  ...
}
```

**Problema real que apareció:** después de instalar, la terminal seguía diciendo
`az : El término 'az' no se reconoce como nombre de un cmdlet...`.

**Causa:** la terminal se había abierto antes de la instalación y no conocía la carpeta nueva del programa
(la variable `PATH` se lee al abrir la terminal).

**Solución:** recargar `PATH` en la misma terminal (o cerrar y abrir la terminal):

```powershell
$env:Path = [Environment]::GetEnvironmentVariable('Path','Machine') + ';' + [Environment]::GetEnvironmentVariable('Path','User')
```

### 1.2 Iniciar sesión

```powershell
az login
```

Se abre el navegador para entrar con la cuenta de Azure. Al volver, la terminal lista las suscripciones:

```text
No   Subscription name     Subscription ID                       Tenant
---  --------------------  ------------------------------------  ----------------------
[1]* Azure subscription 1  xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx  Directorio predeterminado

Select a subscription and tenant (Type a number or Enter for no changes):
```

**Qué significa:** no es un error, es una pregunta. La *suscripción* es la cuenta donde se anotan los gastos;
el `*` marca la que se usará. Con una sola, basta con presionar Enter o escribir `1`.

Comprobación:

```powershell
az account show --query "{suscripcion:name, estado:state, tipo:user.type}" -o table
```

```text
Suscripcion           Estado    Tipo
--------------------  --------  ------
Azure subscription 1  Enabled   user
```

📸 Captura sugerida: `capturas/01-suscripcion-portal.png` (portal → *Suscripciones*).

---

## Etapa 2. Grupo de recursos y alerta de gasto

**Costo:** 0 USD (ni el grupo ni el presupuesto cobran).

### 2.1 Grupo de recursos

Un *grupo de recursos* es una carpeta donde vive todo lo de FinCore. Ventaja principal: al final se borra
**todo** con un solo comando.

```powershell
az group create --name rg-fincore-dev --location eastus2 --tags proyecto=fincore ambiente=dev -o table
```

```text
Location    Name
----------  --------------
eastus2     rg-fincore-dev
```

- `eastus2` (Este de EE. UU. 2): región con todos los servicios que usa FinCore y precios bajos.
- Las *etiquetas* (`--tags`) permiten filtrar gastos por proyecto en *Cost Management*.

📸 Captura sugerida: `capturas/02-grupo-de-recursos.png` (portal → *Grupos de recursos* → `rg-fincore-dev`).

### 2.2 Alerta de presupuesto (10 USD al mes)

Un *presupuesto* en Azure **no corta el servicio**: solo envía correos. Por eso es una alarma, no un freno.
(En la cuenta gratuita el freno real es que, al acabarse el crédito, los recursos se detienen si no se pasa
a "pago por uso".)

Se crea con la API de Azure (`az rest`), porque así se pueden definir los avisos por correo:

```powershell
$sub    = az account show --query id -o tsv
$correo = az account show --query user.name -o tsv
$inicio = (Get-Date -Day 1).ToString('yyyy-MM-01T00:00:00Z')
$cuerpo = @{
  properties = @{
    category = 'Cost'; amount = 10; timeGrain = 'Monthly'
    timePeriod = @{ startDate = $inicio; endDate = '2027-12-31T00:00:00Z' }
    notifications = @{
      real50  = @{ enabled = $true; operator = 'GreaterThan'; threshold = 50;  thresholdType = 'Actual';     contactEmails = @($correo) }
      real90  = @{ enabled = $true; operator = 'GreaterThan'; threshold = 90;  thresholdType = 'Actual';     contactEmails = @($correo) }
      prev100 = @{ enabled = $true; operator = 'GreaterThan'; threshold = 100; thresholdType = 'Forecasted'; contactEmails = @($correo) }
    }
  }
} | ConvertTo-Json -Depth 6
$f = Join-Path $env:TEMP 'presupuesto-fincore.json'; Set-Content -Path $f -Value $cuerpo -Encoding utf8
az rest --method put `
  --url "https://management.azure.com/subscriptions/$sub/providers/Microsoft.Consumption/budgets/presupuesto-fincore?api-version=2023-05-01" `
  --body "@$f"
Remove-Item $f
```

Resultado (resumido):

```text
{
  "nombre": "presupuesto-fincore",
  "monto": 10.0,
  "periodo": "Monthly",
  "avisos": ["prev100", "real50", "real90"]
}
```

| Aviso | Cuándo llega el correo |
|-------|------------------------|
| `real50` | El gasto real del mes supera 5 USD (50 %) |
| `real90` | El gasto real supera 9 USD (90 %) |
| `prev100` | Azure **pronostica** que el mes cerrará por encima de 10 USD (aviso anticipado) |

📸 Captura sugerida: `capturas/03-presupuesto.png` (portal → *Cost Management* → *Presupuestos*).

---

## Etapa 3. Registro de imágenes (Azure Container Registry)

**Costo:** plan Basic, unos 0,17 USD al día (≈5 USD al mes), descontado del crédito gratuito.

**Qué es:** el almacén privado de imágenes Docker. En local las imágenes quedan en el disco; en Azure, los Container Apps
las descargan de aquí.

### 3.1 Crear el registro (desde el portal, hecho a mano)

*Registros de contenedor* → **+ Crear**:

| Campo | Valor | Por qué |
|-------|-------|---------|
| Grupo de recursos | `rg-fincore-dev` | Se borra junto con todo |
| Nombre | `acrfincorejs01` | Único en todo Azure; solo minúsculas y números |
| Ubicación | East US 2 | Misma región que el grupo |
| Plan (SKU) | Básico | El más barato |

Comprobación (solo lectura):

```powershell
az acr list -g rg-fincore-dev --query "[].{nombre:name, servidor:loginServer, sku:sku.name, region:location, adminUser:adminUserEnabled}" -o table
```

```text
nombre          servidor                   sku    region   adminUser
--------------  -------------------------  -----  -------  ---------
acrfincorejs01  acrfincorejs01.azurecr.io  Basic  eastus2  False
```

- **Servidor de inicio de sesión** `acrfincorejs01.azurecr.io`: la "dirección" del almacén; forma parte del nombre de
  cada imagen (`acrfincorejs01.azurecr.io/auth-service:v1`).
- **Usuario administrador desactivado** (`False`): bien. En vez de usuario y contraseña, los Container Apps entrarán con una
  *identidad administrada* (etapa 5).

📸 `capturas/04-acr-creado.png`

### 3.2 Construir y subir la primera imagen (`auth-service`)

El portal no compila código: esto se hace desde la terminal, con Docker Desktop encendido.

> En la cuenta gratuita se usa `docker build` + `docker push` desde la PC en vez de `az acr build` (que compila en la
> nube), porque las *ACR Tasks* suelen estar bloqueadas en suscripciones de prueba.

```powershell
cd C:\Users\ADMIN\proyectos\fincore
az acr login --name acrfincorejs01                                   # entra al registro con la sesión de az login
docker build -t acrfincorejs01.azurecr.io/auth-service:v1 services/auth-service
docker push acrfincorejs01.azurecr.io/auth-service:v1
```

Nombre de la imagen = **dirección del registro / servicio : versión**.

Comprobación (solo lectura):

```powershell
az acr repository show-tags -n acrfincorejs01 --repository auth-service --detail --query "[].{tag:name, creado:createdTime}" -o table
```

```text
Tag    Creado
-----  ----------------------------
v1     2026-12-11T17:38:19.5199598Z
```

Huella (*digest*) de la imagen subida: `sha256:84aef5d2…61f3`. Si alguien cambiara la imagen, la huella cambiaría: así se
sabe que lo que corre en Azure es exactamente lo que se construyó.

📸 `capturas/05-repositorio-auth-service.png`

### 3.3 Segunda imagen (`api-gateway`)

Mismos comandos cambiando el nombre. Fue más rápido: Docker reutilizó las capas de Java ya descargadas.

```powershell
docker build -t acrfincorejs01.azurecr.io/api-gateway:v1 services/api-gateway
docker push acrfincorejs01.azurecr.io/api-gateway:v1
az acr repository list -n acrfincorejs01 -o tsv
```

```text
api-gateway
auth-service
```

Alcance elegido para practicar con poco crédito: solo `auth-service` (login) y `api-gateway` (puerta de entrada).
El resto de servicios se agrega igual cuando haga falta.

📸 `capturas/06-repositorios-dos-servicios.png`

---

## Etapa 4. PostgreSQL Flexible Server

**Costo:** Burstable B1ms con 32 GiB, incluido en los servicios gratuitos de 12 meses de la cuenta gratuita.

### Problema real: región bloqueada para la suscripción gratuita

Al crear el servidor en **East US 2** el portal mostró:

```text
La suscripción "Azure subscription 1" no se puede aprovisionar en "East US 2".
```

**Causa:** Azure restringe algunas regiones muy demandadas a las suscripciones de prueba. Se comprobó región por región
(solo lectura) con la API de capacidades:

```powershell
$sub = az account show --query id -o tsv
az rest --method get --url "https://management.azure.com/subscriptions/$sub/providers/Microsoft.DBforPostgreSQL/locations/centralus/capabilities?api-version=2024-08-01" --query "value[0].{restringido:restricted, razon:reason}"
```

| Región | Resultado |
|--------|-----------|
| eastus2, eastus, southcentralus, westus2 | ❌ `restricted=Enabled` |
| **centralus**, westus3, northcentralus, canadacentral, brazilsouth | ✅ `restricted=Disabled` |

**Solución:** crear el servidor en **Central US**. El grupo de recursos puede tener recursos en varias regiones; los
Container Apps irán también a Central US, junto a la base, para evitar latencia y transferencia entre regiones.

### Segundo cuidado: el portal propone por defecto un servidor de producción

El formulario venía con **Producción + D4ds_v4 (4 núcleos, 16 GiB, 128 GiB)**: **USD 274,60/mes** estimados, suficiente para
gastar el crédito en menos de un mes. Se cambió a **Desarrollo/pruebas + Burstable Standard_B1ms + 32 GiB**.
Lección: revisar siempre el recuadro *Costes estimados* antes de pulsar *Crear*.

### Tercer tropiezo: "El valor no debe estar vacío" en la autenticación

Estaba marcado **"PostgreSQL y autenticación de Microsoft Entra"**, que exige elegir un *Administrador de Microsoft Entra*.
Se cambió a **"Autenticación de PostgreSQL"** (usuario y contraseña), que es como FinCore se conecta
(`spring.datasource.username/password`). Entra ID (entrar con identidad, sin contraseña) queda como mejora futura.

### Cuarto aviso: servidor sin reglas de firewall

Al pulsar *Crear* el portal avisó que no había ninguna IP permitida (sin reglas, nadie puede conectarse). Se volvió a
*Redes* para agregarlas. Después de crear el servidor se revisó *Configuración → Redes*.

### Resultado (comprobado con `az`, solo lectura)

```powershell
az postgres flexible-server show -g rg-fincore-dev -n pg-fincore-js01 --query "{estado:state, region:location, version:version, sku:sku.name, gb:storage.storageSizeGb, ha:highAvailability.mode, pwd:authConfig.passwordAuth}"
az postgres flexible-server firewall-rule list -g rg-fincore-dev --server-name pg-fincore-js01 -o table
```

| Dato | Valor |
|------|-------|
| Host | `pg-fincore-js01.postgres.database.azure.com` |
| Estado | Ready |
| Región / versión | Central US / PostgreSQL 16 |
| Plan | Burstable Standard_B1ms, 32 GiB, sin crecimiento automático, sin alta disponibilidad |
| Autenticación | Contraseña de PostgreSQL (Entra desactivado) |

| Regla de firewall | Desde | Hasta | Para qué |
|-------------------|-------|-------|----------|
| `ClientIPAddress_…` | IP de la PC (oculta) | igual | Crear bases y usuarios desde la PC. **Se borra al terminar** |
| `AllowAllAzureServicesAndResourcesWithinAzureIps_…` | 0.0.0.0 | 0.0.0.0 | Que los Container Apps se conecten. `0.0.0.0` es un valor especial = "servicios de Azure", no "todo Internet" |

> En producción no se usaría acceso público sino una red privada (VNet + punto de conexión privado).

📸 `capturas/07-postgres-revisar.png`, `capturas/08-postgres-creado.png`, `capturas/09-postgres-redes.png`

### Crear la base `auth_db` y su usuario (desde la PC, con psql)

En local esto lo hace `infra/postgres/init/01-create-databases.sql`. En Azure se hace a mano y con una contraseña
**nueva** (la `auth_dev` del repositorio solo sirve para desarrollo).

```powershell
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" "host=pg-fincore-js01.postgres.database.azure.com port=5432 dbname=postgres user=fincoreadmin sslmode=require"
```

```text
psql (18.4, servidor 16.16)
Conexión SSL (protocolo: TLSv1.3, cifrado: TLS_AES_256_GCM_SHA384, ...)
postgres=>
```

- `sslmode=require`: conexión cifrada (Azure la exige).
- Apareció `ADVERTENCIA: El código de página de la consola (850) difiere del código de página de Windows (1252)`: no es un
  error; solo afecta a cómo se ven tildes y eñes (por eso la tabla muestra `Due±o`). Se evita con `chcp 1252` antes de psql.

```sql
CREATE USER auth_user;
\password auth_user              -- pide la clave dos veces sin mostrarla: no queda en ningún historial
GRANT auth_user TO fincoreadmin; -- en Azure el admin NO es superusuario; necesita esto para asignar el dueño
CREATE DATABASE auth_db OWNER auth_user;
\l auth_db
```

```text
 Nombre  |   Dueño   | Codificación | ... | Collate     | Ctype
---------+-----------+--------------+-----+-------------+-------------
 auth_db | auth_user | UTF8         | ... | en_US.utf8  | en_US.utf8
(1 fila)
```

Las tablas **no** se crean a mano: Flyway las crea al arrancar `auth-service`, igual que en local.

Pendiente de seguridad: borrar la regla de firewall con la IP de la PC cuando ya no haga falta entrar desde casa.

📸 `capturas/10-auth-db-creada.png`

---

## Etapa 5. Key Vault (caja fuerte de secretos)

**Costo:** prácticamente 0 (se cobra por operación, ~0,03 USD cada 10 000 lecturas).

**Qué es:** guarda contraseñas y claves fuera del código. FinCore leerá de aquí la contraseña de `auth_user` y la clave
de firma JWT; ningún archivo del repositorio las contiene.

### 5.1 Crear el almacén (desde el portal)

*Almacenes de claves* → **+ Crear**:

| Campo | Valor | Por qué |
|-------|-------|---------|
| Nombre | `kv-fincore-js01` | Único en el mundo |
| Región | Central US | Junto a la base y a los futuros Container Apps |
| Plan | Estándar | Premium (claves en hardware) no hace falta |
| Retención de eliminados | 7 días | "Papelera" mínima |
| Protección de purga | Deshabilitada | Para poder borrar del todo al terminar la práctica |
| Modelo de permisos | **RBAC** (control de acceso basado en rol) | El moderno; nadie lee secretos sin un rol explícito |
| Redes | Público, todas las redes | En producción: red privada |

Comprobación (solo lectura):

```powershell
az keyvault show -n kv-fincore-js01 --query "{region:location, sku:properties.sku.name, rbac:properties.enableRbacAuthorization, retencion:properties.softDeleteRetentionInDays, uri:properties.vaultUri}"
```

```text
{ "region": "centralus", "sku": "Standard", "rbac": true, "retencion": 7,
  "uri": "https://kv-fincore-js01.vault.azure.net/" }
```

📸 `capturas/11-keyvault-revisar.png`, `capturas/12-keyvault-creado.png`

### 5.2 Darse permiso para manejar secretos (RBAC)

Con RBAC **nadie** puede leer ni escribir secretos sin un rol explícito, ni siquiera quien creó el almacén (ser
*Propietario* de la suscripción permite administrar el recurso, no leer su contenido).

Key Vault → **Control de acceso (IAM)** → **+ Agregar** → **Agregar asignación de roles**:

- Rol: **Agente de secretos de Key Vault** (*Key Vault Secrets Officer*): crear, leer y borrar secretos.
  No "Administrador de Key Vault": daría más de lo necesario (**mínimo privilegio**).
- Miembro: la cuenta propia (usuario).
- El permiso tarda de 1 a 5 minutos en activarse.

```powershell
az role assignment list --scope (az keyvault show -n kv-fincore-js01 --query id -o tsv) --query "[].{rol:roleDefinitionName, tipo:principalType}" -o table
```

```text
Rol                        Tipo
-------------------------  ------
Key Vault Secrets Officer  User
```

📸 `capturas/13-rol-agente-secretos.png`

### 5.3 Primer secreto: la contraseña de `auth_user`

Key Vault → **Objetos → Secretos** → **+ Generar o importar** → Manual, nombre **`auth-db-password`**, valor = la
contraseña puesta con `\password auth_user`. El nombre coincide con `docs/despliegue-azure.md`; `auth-service` lo recibirá
como `AUTH_DB_PASSWORD` (el `${AUTH_DB_PASSWORD}` de `application.properties`).

Comprobación (lista solo **nombres**, nunca valores):

```powershell
az keyvault secret list --vault-name kv-fincore-js01 --query "[].{nombre:name, habilitado:attributes.enabled}" -o table
```

```text
Nombre            Habilitado
----------------  ------------
auth-db-password  True
```

📸 `capturas/14-secreto-auth-db.png`

### 5.4 Segundo secreto: la clave de firma JWT

`auth-service` firma los tokens con una clave privada RSA. Con el perfil `dev` se genera sola; en Azure, si falta
`FINCORE_JWT_CLAVE_PRIVADA`, el servicio **no arranca** (`JwtConfig.java`), para que todas las réplicas firmen igual.

Se hace con la terminal porque la clave tiene varias líneas (el campo del portal las une y la estropea):

```powershell
cd $env:TEMP                                   # fuera del proyecto: el archivo nunca queda cerca de Git
& "C:\Program Files\Git\usr\bin\openssl.exe" genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt-privada.pem
az keyvault secret set --vault-name kv-fincore-js01 --name jwt-clave-privada --file jwt-privada.pem --query "{nombre:name, habilitado:attributes.enabled}" -o table
Remove-Item jwt-privada.pem                    # un secreto vive en UN solo lugar seguro: Key Vault
cd C:\Users\ADMIN\proyectos\fincore
```

Comprobación sin mostrar la clave: el secreto empieza por `-----BEGIN PRIVATE KEY-----` (formato PKCS#8) y tiene 28
líneas; el archivo `.pem` ya no existe en el disco.

```text
Nombre             Habilitado
-----------------  ------------
auth-db-password   True
jwt-clave-privada  True
```

📸 `capturas/15-secretos-dos.png`

### 5.5 Identidad administrada `id-fincore` (entrar sin contraseñas)

Problema: la aplicación necesita leer Key Vault y descargar de ACR; si usara una contraseña para eso, ¿dónde se
guardaría? Una **identidad administrada** es un "carné" que Azure reconoce sin contraseña alguna; solo se decide qué
puede hacer.

*Identidades administradas* → **+ Crear** → `id-fincore`, Central US. Luego dos asignaciones de rol (IAM de cada recurso →
miembro: *Identidad administrada asignada por el usuario* → `id-fincore`):

| Recurso | Rol | Qué permite |
|---------|-----|-------------|
| `kv-fincore-js01` | **Usuario de secretos de Key Vault** | Solo **leer** secretos (el usuario humano tiene *Agente*: crear y borrar) |
| `acrfincorejs01` | **AcrPull** | Solo **descargar** imágenes |

```powershell
$p = az identity show -g rg-fincore-dev -n id-fincore --query principalId -o tsv
az role assignment list --assignee $p --all --query "[].[roleDefinitionName, scope]" -o tsv
```

```text
Key Vault Secrets User       .../vaults/kv-fincore-js01
AcrPull                      .../registries/acrfincorejs01
```

Resultado (lo que se revisa en una auditoría): la persona administra secretos; la aplicación solo lee secretos y
descarga imágenes; no hay contraseñas en el código.

📸 `capturas/16-identidad-creada.png`, `capturas/17-identidad-roles.png`

---

## Etapa 6. Container Apps: FinCore corriendo en Azure

**Costo:** plan de consumo con cuota gratuita mensual; Log Analytics con 5 GB gratis al mes.

### 6.1 Proveedores de recursos

La suscripción no tenía habilitados `Microsoft.App` ni `Microsoft.OperationalInsights` (`NotRegistered`). Se registraron en
*Suscripción → Proveedores de recursos → Registrar* (una sola vez por suscripción, gratis).

📸 `capturas/18-proveedores-registrados.png`

### 6.2 Crear `auth-service` y su entorno (desde el portal)

*Aplicaciones de contenedor* → **+ Crear**:

| Pestaña | Ajuste | Valor y por qué |
|---------|--------|-----------------|
| Básico | Entorno | **Nuevo `cae-fincore`** (Central US): la red privada común de las apps, como la red de Docker Compose |
| Entorno → Perfiles | Perfil | Solo **Consumption** (viene fijo). No agregar perfiles dedicados: cobran por hora |
| Entorno → Supervisión | Registros | **Análisis de registros de Azure** → nuevo `log-fincore` (la opción "Azure Monitor" no guarda nada sin un paso extra) |
| Entorno → Redes | Red | Acceso público habilitado, sin red virtual propia |
| Contenedor | Imagen | `acrfincorejs01.azurecr.io/auth-service:v1`, 0,5 CPU / 1 Gi |
| Contenedor | Autenticación del registro | **Identidad asignada por el sistema (entorno)** con rol *Extracción de ACR* (AcrPull). El asistente no deja elegir `id-fincore` porque la app aún no existe; `id-fincore` se conecta después para Key Vault |
| Contenedor | Variables | `SPRING_DATASOURCE_URL=jdbc:postgresql://pg-fincore-js01.postgres.database.azure.com:5432/auth_db?sslmode=require`, `EUREKA_CLIENT_ENABLED=false`, `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=70`. Sin perfil `dev` |
| Entrada | Tráfico | **Limitado al entorno** (no visible desde Internet), HTTP, puerto **8081** |

📸 `capturas/19-auth-service-revisar.png`

### 6.3 Diagnóstico guiado por los registros (tres errores, uno detrás de otro)

Cada arreglo hizo aparecer el siguiente error: eso es avanzar. Los registros se leen en *Supervisión → Secuencia de
registro* (Histórico + Aplicación) o con una consulta a Log Analytics:

```powershell
$ws = az monitor log-analytics workspace show -g rg-fincore-dev -n log-fincore --query customerId -o tsv
az monitor log-analytics query -w $ws --analytics-query "ContainerAppConsoleLogs_CL | where ContainerAppName_s == 'auth-service' | where Log_s has 'Caused by' | take 20"
```

En un *stack trace* se busca la **última** línea `Caused by:`: es la causa raíz.

| # | Causa raíz en el registro | Qué significaba | Arreglo |
|---|---------------------------|-----------------|---------|
| 1 | `PSQLException: FATAL: password authentication failed for user "auth_user"` | Llegó a la base (red, firewall, SSL y URL bien) pero sin contraseña | Conectar Key Vault (6.4) |
| 2 | `PSQLException: ERROR: permission denied for schema public` | La contraseña de Key Vault ya funcionaba; Flyway no podía crear tablas: en Azure el esquema `public` de una base nueva no queda a nombre del dueño de la base | `GRANT ALL ON SCHEMA public TO auth_user;` conectado a `auth_db` (6.5) |
| 3 | Ningún error nuevo, pero tampoco arranque | Con **mínimo 0 réplicas**, "Reiniciar" no enciende nada: la app solo despierta con una petición, y nadie le hablaba | Escala: mínimo **1**, máximo **2** (6.6) |

📸 `capturas/20-auth-service-error.png`

### 6.4 Secretos como referencias a Key Vault

1. *auth-service → Seguridad → Identidad → Asignada por el usuario → + Agregar* → `id-fincore`.
2. *Seguridad → Secretos → + Agregar*, tipo **Referencia de Key Vault**, identidad `id-fincore`:
   - `db-password` → `https://kv-fincore-js01.vault.azure.net/secrets/auth-db-password`
   - `jwt` → `https://kv-fincore-js01.vault.azure.net/secrets/jwt-clave-privada`

   Sin versión en la URL: siempre la más reciente. La app guarda un **enlace**, no una copia.
3. *Revisiones y réplicas → + Crear nueva revisión* → contenedor → variables con origen **Referencia a un secreto**:
   `AUTH_DB_PASSWORD ← db-password` y `FINCORE_JWT_CLAVE_PRIVADA ← jwt`. Cambiar secretos no crea revisión; cambiar el
   contenedor sí.

En el registro del sistema: `Sync with secrets from Azure Key Vault was successful for container app auth-service`.

📸 `capturas/21-auth-service-identidad.png`, `capturas/22-auth-service-secretos.png`, `capturas/23-auth-service-variables.png`

### 6.5 Permiso sobre el esquema `public`

```powershell
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" "host=pg-fincore-js01.postgres.database.azure.com port=5432 dbname=auth_db user=fincoreadmin sslmode=require"
```

```sql
\dn+ public                             -- antes: auth_user no aparece en los privilegios
GRANT ALL ON SCHEMA public TO auth_user;
\dn+ public                             -- después: auth_user=UC/... (U = usar, C = crear tablas)
```

En local no pasaba porque el contenedor `postgres` usa un superusuario. En Azure el administrador no es superusuario.

📸 `capturas/24-permiso-schema-public.png`

### 6.6 Escala y resultado

Escala: mínimo 1 (para poder probar), máximo 2 (tope de gasto). **Pendiente:** volver a mínimo 0 al terminar las pruebas.

```text
auth-service--0000002   Healthy   Running   réplicas: 1   tráfico: 100 %
DbMigrate   : Migrating schema "public" to version "1 - crear tablas auth"
DbMigrate   : Successfully applied 1 migration to schema "public"
TomcatWebServer : Tomcat started on port 8081 (http)
```

Flyway creó las tablas solo, como en local. Aviso no bloqueante: `Failed to publish metrics to OTLP receiver
(url=http://localhost:4318/v1/metrics)`; aún no hay colector de métricas (se configura en la etapa de observabilidad).

📸 `capturas/25-auth-service-escala.png`

### 6.7 Crear `api-gateway` (la única puerta pública)

Igual que `auth-service`, en el entorno existente `cae-fincore`. Ojo: en *+ Crear* elegir **Aplicación de contenedor**, no
*Trabajo* (un trabajo se ejecuta y termina; una API escucha siempre).

| Ajuste | Valor |
|--------|-------|
| Imagen | `acrfincorejs01.azurecr.io/api-gateway:v1`, 0,5 CPU / 1 Gi |
| Variables | `EUREKA_CLIENT_ENABLED=false`, `FINCORE_SEGURIDAD_JWKS_URI=http://auth-service/auth/.well-known/jwks.json`, `SPRING_APPLICATION_JSON={"spring.cloud.discovery.client.simple.instances.auth-service[0].uri":"http://auth-service"}` (el directorio que reemplaza a Eureka), `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=70` |
| Entrada | **Aceptando tráfico desde cualquier lugar**, HTTP, conexiones no seguras **no permitidas** (solo HTTPS), puerto **8080** |
| Escala | mínimo 1, máximo 2 |

En la primera revisión, el resumen decía *Configuración de entrada: Deshabilitado*: se corrigió en la pestaña Entrada antes de crear.

📸 `capturas/26-api-gateway-revisar.png`

### 6.8 Prueba de punta a punta desde el PC

```powershell
$GW = "https://api-gateway.victoriousmeadow-9002704f.centralus.azurecontainerapps.io"
Invoke-RestMethod "$GW/actuator/health"                       # 200 {"status":"UP"}
Invoke-WebRequest "$GW/clientes" -UseBasicParsing             # 401: ruta privada sin token, la bloquea el gateway
Invoke-WebRequest "$GW/auth/login" -Method Post -ContentType "application/json" `
  -Body '{"username":"prueba","password":"no-existe"}' -UseBasicParsing   # 401 de auth-service
```

El último 401 trae `{"title":"Credenciales inválidas","detail":"Usuario o contraseña incorrectos"}`: lo escribe
**auth-service** después de buscar el usuario en PostgreSQL. Recorrido comprobado:
PC → Internet (HTTPS) → api-gateway (público) → red interna `cae-fincore` → auth-service (interno) → PostgreSQL.

📸 `capturas/27-pruebas-desde-pc.png`

### 6.9 Primer usuario real y login exitoso

En Azure no existen los usuarios de prueba (solo se crean con el perfil `dev`, a propósito). Se crea uno real sin que la
clave pase por ningún archivo ni historial:

1. `.\scripts\generar-hash-bcrypt.ps1` pide la clave oculta e imprime solo su hash BCrypt (costo 12, como `auth-service`).
2. En psql, conectado a `auth_db`:

```sql
INSERT INTO usuarios (id, username, password_hash, estado)
VALUES (gen_random_uuid(), 'operador-azure', '<hash>', 'ACTIVO');
INSERT INTO usuario_roles (usuario_id, rol_id)
SELECT id, 2 FROM usuarios WHERE username = 'operador-azure' ON CONFLICT DO NOTHING;   -- 2 = OPERADOR
```

   Un segundo `INSERT` del mismo usuario falla con `duplicate key ... usuarios_username_key` (el `UNIQUE` de la migración
   protege de duplicados); en ese caso se usa `UPDATE usuarios SET password_hash = ...`.
3. Login desde el PC, con la clave leída de forma oculta:

```powershell
$clave = Read-Host "Clave" -AsSecureString
$body = @{ username = 'operador-azure'; password = [Net.NetworkCredential]::new('', $clave).Password } | ConvertTo-Json
$r = Invoke-RestMethod "$GW/auth/login" -Method Post -ContentType 'application/json' -Body $body
$r.tokenType; $r.expiresAt        # Bearer / fecha de vencimiento
```

Un primer intento dio 401 porque la clave tecleada tenía un carácter de más (16 asteriscos frente a 15). `auth-service`
bloquea al usuario tras 5 fallos seguidos; si pasa, en psql: `intentos_fallidos = 0, bloqueado_hasta = NULL`.

Resultado: **`Bearer`**, con vencimiento. El token es un JWT firmado con la clave privada que vive en Key Vault.

📸 `capturas/28-login-exitoso.png`

---

## Cómo se toman las capturas

1. Abrir la página indicada en <https://portal.azure.com>.
2. `Win + Shift + S` → recortar solo la zona útil.
3. Guardar el PNG en `docs/azure/bitacora/capturas/` con el nombre sugerido.
4. **Antes de guardar**, tapar (o no incluir) IDs de suscripción, tenant, correos, claves y cadenas de conexión.
