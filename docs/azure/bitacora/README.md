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
| 3. Registro de imágenes (ACR) | ⏳ Pendiente | |
| 4. PostgreSQL Flexible Server | ⏳ Pendiente | |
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

## Cómo se toman las capturas

1. Abrir la página indicada en <https://portal.azure.com>.
2. `Win + Shift + S` → recortar solo la zona útil.
3. Guardar el PNG en `docs/azure/bitacora/capturas/` con el nombre sugerido.
4. **Antes de guardar**, tapar (o no incluir) IDs de suscripción, tenant, correos, claves y cadenas de conexión.
