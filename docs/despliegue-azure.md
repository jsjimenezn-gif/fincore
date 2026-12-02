# Cómo se desplegaría FinCore en Azure (guía paso a paso, sin desplegar)

> **Este documento explica el proceso; no crea nada.** Ningún comando de aquí se ejecuta solo: cada uno lo lanzarías tú, a
> mano, y **todo lo que se crea en Azure cuesta dinero** mientras existe. Antes de probar cualquier paso lee las secciones
> [Costos](#9-cuánto-costaría-estimación-orientativa) y [Cómo borrar todo](#10-cómo-borrar-todo-para-no-pagar).

Este documento continúa lo que ya existe en el repositorio:

- `docs/arquitectura.md`: qué hace cada servicio y qué decisiones se tomaron (la tabla de la sección 8 ya anotaba
  «Despliegue en AKS → Kubernetes local; Azure solo documentado»).
- `docs/contenedores-y-kubernetes.md`: imágenes, Compose, Kubernetes local y la tabla de equivalencias con Azure.

La idea de fondo no cambia: **el código ya está listo para la nube** (imágenes de contenedor, sondas de salud, claves por
variables de entorno, métricas y trazas). Lo que falta es la infraestructura y los secretos.

---

## 1. Qué servicios de Azure se usarían

| Pieza de FinCore | Servicio de Azure | Por qué |
|---|---|---|
| Imágenes `fincore/<servicio>` | **Azure Container Registry (ACR)**, plan Basic | Registro privado de imágenes, en la misma región |
| Los 8 servicios (sin Eureka) | **Azure Container Apps** *(recomendado para empezar)* o **AKS** | Ver la comparación de abajo |
| PostgreSQL | **Azure Database for PostgreSQL – Flexible Server** | Gestionado: copias de seguridad, parches y alta disponibilidad opcional |
| Claves de las bases, clave interna y **clave de firma JWT** | **Azure Key Vault** + **identidad administrada** | Ninguna clave en archivos ni en GitHub; el servicio la lee con su identidad |
| Registros, trazas y métricas | **Log Analytics** + **Application Insights** (Azure Monitor) | Buscar errores, seguir una operación de punta a punta y ver alarmas |
| Despliegue automático | **GitHub Actions con OIDC** | Sin contraseñas de Azure guardadas en GitHub |

### ¿Container Apps o AKS?

| | Azure Container Apps | Azure Kubernetes Service (AKS) |
|---|---|---|
| Qué administras | Solo tus aplicaciones | El cluster: nodos, versiones, complementos |
| Costo mínimo | Puede bajar a **cero réplicas** cuando no hay tráfico | Los nodos cobran **24 h al día** mientras existan |
| Directorio de servicios | Incluido (cada app se llama por su nombre) | Incluido (DNS de Kubernetes) |
| Reutiliza `infra/k8s/` | No (se configura con `az containerapp`) | **Sí**, casi tal cual |
| Para qué es mejor | Aprender y practicar con poco presupuesto | Lo que pide el diseño original y muchas ofertas de empleo |

**Recomendación:** practicar primero con **Container Apps** (más barato y más simple) y dejar AKS para una práctica
corta de un día, aprovechando los manifiestos de `infra/k8s/`. La sección 7 explica las diferencias con AKS.

### Cómo quedaría

```
             Internet
                │  HTTPS (certificado gestionado por Azure)
        ┌───────▼────────┐
        │  api-gateway   │  ← única app con entrada EXTERNA
        └───────┬────────┘
   entrada INTERNA (solo dentro del entorno de Container Apps)
   ┌──────────┬─────────┬────────────┬──────────┬──────────────┬───────────┐
 auth     customer   account   transaction   audit   notification   interbank
   │          │         │          │            │          │             │
   └──────────┴─────────┴──── PostgreSQL Flexible Server (7 bases) ──────┘
   Key Vault (claves)  ·  ACR (imágenes)  ·  Log Analytics + Application Insights
```

---

## 2. Antes de empezar (una sola vez)

1. **Cuenta.** Si eres estudiante universitario, **Azure for Students** da 100 USD de crédito por 12 meses, sin tarjeta.
   Si no, la **cuenta gratuita** da crédito por 30 días y algunos servicios gratis por 12 meses (entre ellos, horas de
   PostgreSQL Flexible Server B1ms). Las condiciones cambian: confírmalas en la página oficial antes de crear la cuenta.
2. **Presupuesto con alertas.** Portal > *Cost Management* > *Budgets* > *Add*: presupuesto mensual bajo (por ejemplo,
   10 USD) con alertas al 50 %, 80 % y 100 %. Es lo primero que se hace, antes de crear cualquier recurso.
3. **Herramientas:**

```powershell
winget install Microsoft.AzureCLI
az login
az extension add --name containerapp --upgrade
az provider register --namespace Microsoft.App
az provider register --namespace Microsoft.OperationalInsights
```

4. **Nombres.** Todo va en **un solo grupo de recursos**, así se borra todo de una vez. En los ejemplos:

```powershell
$GRUPO    = "rg-fincore-lab"
$REGION   = "eastus2"
$ACR      = "fincore<tusiniciales>"      # único en todo Azure, minúsculas y sin símbolos
$KV       = "kv-fincore-<tusiniciales>"  # único en todo Azure
$PG       = "pg-fincore-<tusiniciales>"  # único en todo Azure
$ENTORNO  = "cae-fincore"
$LOGS     = "log-fincore"
```

---

## 3. Paso a paso con Azure Container Apps

> Los comandos son **ejemplos** escritos para PowerShell. Azure cambia con frecuencia: antes de ejecutarlos, revisa la
> ayuda de cada uno (`az containerapp create --help`) o la documentación oficial.

### 3.1 Grupo de recursos y registro de imágenes

```powershell
az group create --name $GRUPO --location $REGION --tags proyecto=fincore ambiente=lab
az acr create --resource-group $GRUPO --name $ACR --sku Basic

# Construir y subir las imágenes. «az acr build» compila en la nube con el mismo Dockerfile de cada servicio.
$servicios = "auth-service","customer-service","account-service","transaction-service",
             "audit-service","notification-service","interbank-service","api-gateway"
foreach ($s in $servicios) { az acr build --registry $ACR --image "${s}:v1" "services/$s" }
```

`discovery-service` (Eureka) **no se despliega**: igual que en Kubernetes, Container Apps ya resuelve cada servicio por su
nombre.

### 3.2 Registros y observabilidad

```powershell
az monitor log-analytics workspace create --resource-group $GRUPO --workspace-name $LOGS
$LOGS_ID    = az monitor log-analytics workspace show -g $GRUPO -n $LOGS --query customerId -o tsv
$LOGS_CLAVE = az monitor log-analytics workspace get-shared-keys -g $GRUPO -n $LOGS --query primarySharedKey -o tsv

az monitor app-insights component create --app appi-fincore --location $REGION --resource-group $GRUPO `
  --workspace $LOGS --kind web
```

### 3.3 Base de datos: PostgreSQL Flexible Server

```powershell
# El plan más barato (Burstable B1ms) alcanza para practicar. La clave del administrador la generas tú y la guardas en
# Key Vault (paso 3.4); nunca en un archivo del repositorio.
az postgres flexible-server create --resource-group $GRUPO --name $PG --location $REGION `
  --tier Burstable --sku-name Standard_B1ms --storage-size 32 --version 16 `
  --admin-user fincoreadmin --admin-password "<clave-larga-y-aleatoria>" `
  --public-access 0.0.0.0     # «0.0.0.0» = solo servicios de Azure. En producción: red privada (VNet).
```

Después se crean los **usuarios y las 7 bases**, igual que `infra/postgres/init/01-create-databases.sql` y
`02-create-audit-db.sql`, pero **con claves nuevas y aleatorias** (no las `*_dev` del repositorio):

```powershell
# Desde tu computadora (agrega antes tu IP con «az postgres flexible-server firewall-rule create», y bórrala al terminar)
psql "host=$PG.postgres.database.azure.com user=fincoreadmin dbname=postgres sslmode=require" `
  -c "CREATE USER auth_user WITH PASSWORD '<clave-aleatoria>';" -c "CREATE DATABASE auth_db OWNER auth_user;"
# ... lo mismo para customer, account, transaction, audit, notification e interbank
```

Las tablas **no se crean a mano**: Flyway las crea al arrancar cada servicio, como en local.

### 3.4 Claves en Key Vault (incluida la de firma JWT)

```powershell
az keyvault create --resource-group $GRUPO --name $KV --location $REGION --enable-rbac-authorization true

# Clave de firma de tokens (RSA 2048, formato PKCS#8). Se genera en tu computadora, se sube y se BORRA el archivo.
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt-privada.pem
az keyvault secret set --vault-name $KV --name jwt-clave-privada --file jwt-privada.pem
Remove-Item jwt-privada.pem     # «*.pem» está en .gitignore, pero lo más seguro es no dejarlo en el disco

# Clave interna entre servicios y claves de cada base
az keyvault secret set --vault-name $KV --name clave-interna --value "<texto-aleatorio-largo>"
az keyvault secret set --vault-name $KV --name auth-db-password --value "<la-de-auth_user>"
# ... customer-db-password, account-db-password, transaction-db-password, audit-db-password,
#     notification-db-password, interbank-db-password
```

**Por qué la clave JWT va en Key Vault:** auth-service ya no genera su clave al arrancar (salvo con el perfil `dev`). Lee
`FINCORE_JWT_CLAVE_PRIVADA`; si falta, **no arranca**. Así todas las réplicas firman con la misma clave y un reinicio no
invalida los tokens. Para **rotarla**: se crea una clave nueva, se publica la pública anterior en
`FINCORE_JWT_CLAVE_PUBLICA_ANTERIOR` (el JWKS publica ambas) y, pasados 15 minutos (lo que dura un token), se quita.

### 3.5 Identidad administrada (para leer Key Vault y ACR sin contraseñas)

```powershell
az identity create --resource-group $GRUPO --name id-fincore
$ID_RECURSO  = az identity show -g $GRUPO -n id-fincore --query id -o tsv
$ID_PRINCIPAL = az identity show -g $GRUPO -n id-fincore --query principalId -o tsv

# Permiso mínimo: leer secretos de ESTE Key Vault y descargar imágenes de ESTE registro.
az role assignment create --assignee $ID_PRINCIPAL --role "Key Vault Secrets User" `
  --scope (az keyvault show -n $KV --query id -o tsv)
az role assignment create --assignee $ID_PRINCIPAL --role AcrPull `
  --scope (az acr show -n $ACR --query id -o tsv)
```

### 3.6 Entorno de Container Apps

```powershell
az containerapp env create --resource-group $GRUPO --name $ENTORNO --location $REGION `
  --logs-workspace-id $LOGS_ID --logs-workspace-key $LOGS_CLAVE

# Colector de OpenTelemetry gestionado por Azure: envía trazas y registros a Application Insights.
$APPI = az monitor app-insights component show --app appi-fincore -g $GRUPO --query connectionString -o tsv
az containerapp env telemetry app-insights set --resource-group $GRUPO --name $ENTORNO `
  --connection-string $APPI --enable-open-telemetry-traces true --enable-open-telemetry-logs true
```

### 3.7 Crear cada servicio

Ejemplo con `transaction-service` (los demás son iguales, cambiando nombre, puerto, base y secretos):

```powershell
$KV_URI = az keyvault show -n $KV --query properties.vaultUri -o tsv

# El «directorio» de servicios: cada nombre apunta a su app dentro del entorno (como en infra/k8s/01-configuracion.yaml).
# Va en JSON porque los nombres llevan guiones, que no se pueden escribir en una variable de entorno suelta.
$nombres = "auth-service","customer-service","account-service","transaction-service",
           "audit-service","notification-service","interbank-service"
$DIRECTORIO = ($nombres | ForEach-Object { "`"spring.cloud.discovery.client.simple.instances.$_[0].uri`":`"http://$_`"" }) -join ","
$DIRECTORIO = "{$DIRECTORIO}"

az containerapp create --resource-group $GRUPO --environment $ENTORNO --name transaction-service `
  --image "$ACR.azurecr.io/transaction-service:v1" --registry-server "$ACR.azurecr.io" --registry-identity $ID_RECURSO `
  --user-assigned $ID_RECURSO `
  --ingress internal --target-port 8084 `
  --cpu 0.5 --memory 1.0Gi --min-replicas 0 --max-replicas 2 `
  --secrets "db-password=keyvaultref:${KV_URI}secrets/transaction-db-password,identityref:$ID_RECURSO" `
            "clave-interna=keyvaultref:${KV_URI}secrets/clave-interna,identityref:$ID_RECURSO" `
  --env-vars `
    "SPRING_DATASOURCE_URL=jdbc:postgresql://$PG.postgres.database.azure.com:5432/transaction_db?sslmode=require" `
    "TRANSACTION_DB_PASSWORD=secretref:db-password" `
    "CLAVE_INTERNA=secretref:clave-interna" `
    "EUREKA_CLIENT_ENABLED=false" `
    "FINCORE_SEGURIDAD_JWKS_URI=http://auth-service/auth/.well-known/jwks.json" `
    "SPRING_APPLICATION_JSON=$DIRECTORIO" `
    "LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs" `
    "JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=70"
```

Detalles importantes:

- **Sin perfil `dev`.** En Azure no se activa `SPRING_PROFILES_ACTIVE=dev`: así no se crean los usuarios de prueba
  (`operador1`, etc.) y cada servicio **exige** sus claves de verdad.
- **auth-service** recibe además `FINCORE_JWT_CLAVE_PRIVADA=secretref:jwt` (referencia a `jwt-clave-privada`).
- **El directorio de servicios** (`$DIRECTORIO`) reemplaza a Eureka igual que en `infra/k8s/01-configuracion.yaml`:
  cada nombre apunta a `http://<servicio>` (dentro del entorno, la entrada interna escucha en el puerto 80 y la reenvía
  al puerto de la app). Se le pasa el mismo valor a todas las apps.
- **api-gateway** es la única app con `--ingress external --target-port 8080`. Azure le da una dirección `https://...`
  con certificado incluido.
- **Trazas:** el colector del paso 3.6 recibe OTLP dentro del entorno. Se indica su dirección a Spring con
  `MANAGEMENT_OPENTELEMETRY_TRACING_EXPORT_OTLP_ENDPOINT` (revisa en la documentación de Container Apps qué dirección
  publica el colector gestionado). Gracias a eso, una transferencia se ve en Application Insights como **una sola traza**
  que pasa por gateway → transaction → account → audit/notification (el `traceId` viaja en la cabecera `traceparent`).
- **`--min-replicas 0`** apaga la app cuando no recibe peticiones (ahorra dinero), pero la primera petición tarda unos
  segundos en despertarla. **Ojo:** transaction-service reparte el Outbox y avanza la saga **en segundo plano**; con cero
  réplicas esos procesos se detienen. Para una demo está bien; en un ambiente real transaction-service lleva
  `--min-replicas 1`.

### 3.8 Probar

```powershell
$GATEWAY = az containerapp show -g $GRUPO -n api-gateway --query properties.configuration.ingress.fqdn -o tsv
Invoke-RestMethod "https://$GATEWAY/actuator/health"
```

Para iniciar sesión hace falta un usuario real: en Azure no existen los usuarios de desarrollo. Se crearía uno con su clave
cifrada con BCrypt (por ejemplo, con un script de migración propio del ambiente, nunca con la clave `Clave-123`).

---

## 4. Seguridad en Azure: qué cambia respecto a local

| En local | En Azure |
|---|---|
| Claves `*_dev` y `clave-interna-solo-desarrollo` (perfil `dev`) | Claves aleatorias en Key Vault; sin perfil `dev` el servicio no arranca si falta una |
| Clave JWT temporal en memoria | `FINCORE_JWT_CLAVE_PRIVADA` desde Key Vault, con rotación |
| `Secret` de Kubernetes escrito en un archivo | Referencias `keyvaultref:` (Container Apps) o controlador CSI de secretos (AKS) |
| Puertos en `127.0.0.1` | Solo el gateway tiene entrada externa; el resto, entrada interna |
| Límite de intentos de login en memoria del gateway | Se mantiene, y se añade el límite de peticiones del firewall de aplicaciones (WAF de Front Door o Application Gateway) |
| PostgreSQL accesible desde tu computadora | Acceso público solo para servicios de Azure; en producción, red privada (VNet + punto de conexión privado) |

---

## 5. Observabilidad: qué verías

| Qué | Dónde | De dónde sale |
|---|---|---|
| Registros en JSON (con `traceId`) | Log Analytics (`ContainerAppConsoleLogs_CL`) | `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs` |
| Trazas de punta a punta | Application Insights > *Transaction search* / *Application map* | `spring-boot-starter-opentelemetry` + colector gestionado |
| Métricas (peticiones, latencia, memoria de la JVM, conexiones a la base) | En AKS: Azure Monitor managed Prometheus leyendo `/actuator/prometheus`. En Container Apps: métricas propias de la plataforma | `micrometer-registry-prometheus` |

Ejemplo de consulta en Log Analytics para ver los errores de la última hora:

```kusto
ContainerAppConsoleLogs_CL
| where TimeGenerated > ago(1h)
| extend registro = parse_json(Log_s)
| where registro["log.level"] == "ERROR"
| project TimeGenerated, ContainerAppName_s, registro.message, registro["trace.id"]
```

Alertas sugeridas: errores 5xx del gateway, avisos del Outbox marcados como `MUERTO`, transferencias interbancarias en
revisión manual y reinicios de una app.

---

## 6. Despliegue automático con GitHub Actions (OIDC)

El flujo de ejemplo está en [`docs/azure/desplegar-azure.yml`](azure/desplegar-azure.yml). **No está activado**: GitHub
solo ejecuta los archivos de `.github/workflows/`, y aun copiado allí solo se ejecuta a mano y si la variable
`AZURE_DESPLIEGUE_HABILITADO` vale `true`.

**Qué es OIDC, en corto:** en vez de guardar una contraseña de Azure en GitHub, Azure confía en los tokens que GitHub emite
para *tu repositorio y tu ambiente*. El token dura minutos y no se puede reutilizar desde otro lugar.

Pasos para activarlo:

```powershell
# 1. Una «aplicación» en Entra ID que represente al robot de GitHub
$APP = az ad app create --display-name gh-fincore-despliegue --query appId -o tsv
az ad sp create --id $APP

# 2. Confiar SOLO en el ambiente «azure» de tu repositorio
az ad app federated-credential create --id $APP --parameters '{
  "name": "github-fincore-azure",
  "issuer": "https://token.actions.githubusercontent.com",
  "subject": "repo:<tu-usuario>/fincore:environment:azure",
  "audiences": ["api://AzureADTokenExchange"]
}'

# 3. Permisos mínimos: publicar imágenes y actualizar las apps de ESTE grupo
$GRUPO_ID = az group show -n $GRUPO --query id -o tsv
az role assignment create --assignee $APP --role Contributor --scope $GRUPO_ID
az role assignment create --assignee $APP --role AcrPush --scope (az acr show -n $ACR --query id -o tsv)
```

4. En GitHub: *Settings > Environments > New environment* `azure` (opcional: exigir tu aprobación antes de cada
   despliegue). En *Settings > Secrets and variables > Actions*: secretos `AZURE_CLIENT_ID` (el `$APP`),
   `AZURE_TENANT_ID` y `AZURE_SUBSCRIPTION_ID` (no son contraseñas, pero conviene no publicarlos), y variables
   `AZURE_GRUPO`, `AZURE_ACR` y `AZURE_DESPLIEGUE_HABILITADO=true`.
5. Copiar `docs/azure/desplegar-azure.yml` a `.github/workflows/` y lanzarlo desde la pestaña *Actions*.

El flujo construye cada imagen con `az acr build`, la etiqueta con el SHA del commit y actualiza la Container App. Azure
crea una **revisión** nueva y le pasa el tráfico cuando sus sondas de salud responden; si falla, la anterior sigue atendiendo.

---

## 7. Variante con AKS (lo del diseño original)

Es lo que ya simula `scripts\iniciar-k8s.ps1`, con estos cambios:

1. `az aks create --resource-group $GRUPO --name aks-fincore --tier free --node-count 2 --node-vm-size Standard_B2ms
   --network-plugin azure --network-policy azure --enable-oidc-issuer --enable-workload-identity
   --enable-addons monitoring,azure-keyvault-secrets-provider --attach-acr $ACR`
   - `--network-policy azure`: así **sí se aplican** las políticas de `infra/k8s/90-politicas-de-red.yaml` (en Docker
     Desktop se guardan pero no se aplican).
2. Una capa de Kustomize para Azure (`infra/k8s/overlays/azure`, por crear) que:
   - quita `02-secretos-desarrollo.yaml`, `03-postgres-init.yaml` y `04-postgres.yaml` (la base es el Flexible Server);
   - cambia `SPRING_PROFILES_ACTIVE` (sin `dev`) y las imágenes a `$ACR.azurecr.io/<servicio>:<versión>`;
   - monta los secretos de Key Vault con un `SecretProviderClass` y Workload Identity;
   - cambia el `Service` `LoadBalancer` del gateway por un **Ingress con TLS**;
   - añade una política de red que permita a Azure Monitor (pods `ama-metrics` del espacio `kube-system`) leer
     `/actuator/prometheus`, y `PodDisruptionBudget` y autoescalado (HPA) donde corresponda.
3. **Costo:** los nodos cobran todo el tiempo. Crear el cluster, practicar y **borrarlo el mismo día**.

---

## 8. Qué faltaría para un ambiente real (fuera del alcance)

Red privada para PostgreSQL y las apps, WAF delante del gateway, alta disponibilidad de la base (zona redundante),
copias de seguridad probadas, varias réplicas de los servicios críticos, Azure Service Bus en lugar del reparto HTTP del
Outbox, infraestructura como código (Bicep o Terraform) en vez de comandos sueltos, y una revisión de seguridad
independiente.

---

## 9. Cuánto costaría (estimación orientativa)

> **Cifras aproximadas en dólares, región East US 2, precios públicos de pago por uso.** Pueden cambiar y no incluyen
> impuestos. Antes de crear nada, compruébalas en la calculadora oficial: https://azure.microsoft.com/pricing/calculator/

### Container Apps (recomendado para practicar)

| Recurso | Configuración | Encendido todo el mes | Práctica de unas horas |
|---|---|---|---|
| Container Apps (8 apps) | 0.5 vCPU y 1 GiB cada una | ~150 – 350 USD (según cuántas estén siempre encendidas) | Centavos a pocos dólares (incluye una cuota gratuita mensual de uso) |
| PostgreSQL Flexible Server | Burstable B1ms, 32 GB | ~15 – 20 USD | Menos de 1 USD por día |
| Container Registry | Basic | ~5 USD | ~0.17 USD por día |
| Key Vault | Pocas operaciones | Menos de 1 USD | Casi 0 |
| Log Analytics + Application Insights | Pocos GB | 0 – 10 USD (los primeros GB del mes son gratis) | Casi 0 |
| **Total aproximado** | | **~170 – 380 USD/mes** | **~1 – 5 USD por día de práctica** |

### AKS

| Recurso | Configuración | Encendido todo el mes |
|---|---|---|
| Plano de control | Nivel *Free* | 0 USD |
| Nodos | 2 × Standard_B2ms (2 vCPU, 8 GB) | ~120 USD |
| Balanceador y IP pública | Standard | ~20 USD |
| PostgreSQL, ACR, Key Vault, monitoreo | Igual que arriba | ~25 – 35 USD |
| **Total aproximado** | | **~165 – 180 USD/mes** (~6 USD por día) |

### Cómo hacerlo gratis o casi gratis

- **Azure for Students (100 USD):** alcanza para muchas prácticas de un día con Container Apps, o unos 15 días de AKS
  encendido sin parar (mejor no).
- **Cuenta gratuita:** PostgreSQL B1ms (750 horas al mes) y otros servicios gratis por 12 meses; crédito inicial por 30 días.
- **Container Apps con `--min-replicas 0`** y la cuota gratuita mensual de uso: si nadie llama a las apps, casi no cobran.
- **Desplegar solo una parte:** por ejemplo, el gateway y auth-service, para practicar Key Vault, OIDC y trazas.
- **Lo que no cuesta nada:** seguir usando `scripts\iniciar-k8s.ps1` en Docker Desktop, que reproduce casi todo lo de AKS.
- **Regla de oro:** crear, practicar y **borrar el mismo día**.

---

## 10. Cómo borrar todo para no pagar

```powershell
# 1. Borra el grupo y TODO lo que contiene (apps, base, registro, Key Vault, registros...).
az group delete --name $GRUPO --yes --no-wait

# 2. Key Vault queda «eliminado temporalmente» unos días; púrgalo para liberar el nombre (no cobra, pero ocupa el nombre).
az keyvault list-deleted -o table
az keyvault purge --name $KV

# 3. La aplicación de Entra ID del despliegue automático NO está en el grupo: bórrala aparte.
az ad app delete --id $APP

# 4. Comprueba que no quedó nada cobrando.
az group list -o table
az resource list -o table
```

Si usaste AKS, `az group delete` también borra el grupo auxiliar `MC_rg-fincore-lab_aks-fincore_<región>` donde
viven los nodos (compruébalo con `az group list`). Por último, revisa **Cost Management** al día siguiente: los cargos
aparecen con unas horas de retraso.
