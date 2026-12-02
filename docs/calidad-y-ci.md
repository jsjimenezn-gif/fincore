# Calidad y automatización de FinCore

## Qué se revisa, y quién lo revisa

| Revisión | Cómo se ejecuta | Qué garantiza |
|---|---|---|
| Pruebas automáticas (unitarias, de integración con PostgreSQL real, de API y de concurrencia) | `scripts\probar-todo.ps1` o GitHub Actions | El comportamiento descrito sigue funcionando |
| Cobertura mínima (JaCoCo, 60 % de líneas por servicio) | Fase `verify` de Maven | Que no se agregue código sin pruebas |
| Pruebas de arquitectura (ArchUnit) | Dentro de las pruebas normales | El dominio no depende de Spring, de la base de datos ni de otras capas |
| Análisis estático (SonarQube) | `scripts\analizar-calidad.ps1` | Errores, vulnerabilidades, puntos sensibles de seguridad y código difícil de mantener |
| Integración continua (GitHub Actions) | Al subir código o abrir un Pull Request a `main` | Que nada que falle llegue a la rama principal |
| Vulnerabilidades en las imágenes (Trivy) | Trabajo `imagen (<servicio>)` del CI | Falla si una imagen tiene una vulnerabilidad CRÍTICA que ya tiene arreglo |
| Secretos en el código (gitleaks) | Trabajo `secretos en el código` del CI | Que no se suba por error una clave, token o contraseña (revisa todo el historial) |
| Manifiestos de Kubernetes (kubeconform) | Trabajo `manifiestos de Kubernetes` del CI | Que cada recurso sea válido según el esquema oficial, no solo que se pueda armar |
| Prueba de punta a punta | Trabajo `prueba de punta a punta (Compose)` del CI, o `scripts\probar-sistema.ps1` | Que el sistema completo funcione a través del gateway |
| Actualización de dependencias (Dependabot) | Automático, cada semana | Que las librerías no queden con vulnerabilidades conocidas |

## Cómo se usa en el día a día

1. Probar todo en local: `powershell -ExecutionPolicy Bypass -File .\scripts\probar-todo.ps1`
2. Analizar la calidad (con el sistema apagado, por memoria): `powershell -ExecutionPolicy Bypass -File .\scripts\analizar-calidad.ps1`
   y abrir http://localhost:9000 (usuario `admin`; la primera vez pide cambiar la clave).
3. Al hacer `git push`, GitHub Actions repite las pruebas en un entorno limpio.

## Para que la rama principal quede protegida (en GitHub)

Settings > Branches > Add branch protection rule, para la rama `main`:

- Marcar **Require a pull request before merging**.
- Marcar **Require status checks to pass before merging** y elegir las nueve comprobaciones `build (<servicio>)`, además de
  `secretos en el código (gitleaks)`, `manifiestos de Kubernetes` y `prueba de punta a punta (Compose)`.
- Marcar **Require branches to be up to date before merging**.

Con eso, nadie (tampoco el dueño del repositorio) puede dejar en `main` un cambio que no compile o no pase las pruebas.

## Para conectar SonarQube al robot (opcional)

En el repositorio de GitHub: Settings > Secrets and variables > Actions > New repository secret:
`SONAR_TOKEN` (el token) y `SONAR_HOST_URL` (la dirección de un SonarQube accesible desde Internet,
por ejemplo SonarCloud). Si no existen, el paso de Sonar se omite sin error.

## Límites conocidos

- SonarQube corre en local solo para desarrollo: usa una base de datos interna y se pierde si se borra su volumen.
- El umbral de cobertura (60 %) es un punto de partida; conviene subirlo con el tiempo.
- Las librerías vulnerables se detectan con Dependabot y con Trivy (que también revisa las del `.jar` dentro de la imagen).
- Las acciones de GitHub están fijadas por su huella (SHA); Dependabot propone las actualizaciones.

## Hallazgos de SonarQube ya revisados (primer análisis)

| Hallazgo | Dónde | Decisión | Razón |
|---|---|---|---|
| `java:S4502` CSRF desactivado | `SeguridadConfig` de los 8 servicios con seguridad | Falso positivo, documentado con `// NOSONAR` | La API no usa cookies ni sesión: el token viaja en la cabecera `Authorization`, que un sitio malicioso no puede hacer enviar al navegador |
| `java:S5804` enumeración de usuarios | `auth-service`, `UserDetailsService` de relleno | Falso positivo, documentado con `// NOSONAR` | Ese bean no autentica a nadie; el login real da la misma respuesta 401 si el usuario no existe o la clave es incorrecta (dos pruebas lo verifican) |
| `java:S8786` y `java:S5998` expresión regular lenta / que puede agotar la pila | `customer-service`, `Correo` | **Corregido: se eliminó la regex** | Un primer intento con otra regex cambió una alarma por otra (S8786 por S5998). La solución definitiva fue validar el formato a mano, recorriendo el texto una sola vez, y se añadieron pruebas (puntos consecutivos y un texto malicioso) |

Regla del equipo: un hallazgo no se silencia sin una razón escrita junto al código; si es real, se corrige.
