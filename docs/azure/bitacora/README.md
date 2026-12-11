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
| 5. Key Vault e identidad administrada | ⏳ Pendiente | |
| 6. Container Apps y prueba de punta a punta | ⏳ Pendiente | |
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

## Cómo se toman las capturas

1. Abrir la página indicada en <https://portal.azure.com>.
2. `Win + Shift + S` → recortar solo la zona útil.
3. Guardar el PNG en `docs/azure/bitacora/capturas/` con el nombre sugerido.
4. **Antes de guardar**, tapar (o no incluir) IDs de suscripción, tenant, correos, claves y cadenas de conexión.
