# Calidad y automatización de FinCore

## Qué se revisa, y quién lo revisa

| Revisión | Cómo se ejecuta | Qué garantiza |
|---|---|---|
| Pruebas automáticas (unitarias, de integración con PostgreSQL real, de API y de concurrencia) | `scripts\probar-todo.ps1` o GitHub Actions | El comportamiento descrito sigue funcionando |
| Cobertura mínima (JaCoCo, 60 % de líneas por servicio) | Fase `verify` de Maven | Que no se agregue código sin pruebas |
| Pruebas de arquitectura (ArchUnit) | Dentro de las pruebas normales | El dominio no depende de Spring, de la base de datos ni de otras capas |
| Análisis estático (SonarQube) | `scripts\analizar-calidad.ps1` | Errores, vulnerabilidades, puntos sensibles de seguridad y código difícil de mantener |
| Integración continua (GitHub Actions) | Al subir código o abrir un Pull Request a `main` | Que nada que falle llegue a la rama principal |
| Actualización de dependencias (Dependabot) | Automático, cada semana | Que las librerías no queden con vulnerabilidades conocidas |

## Cómo se usa en el día a día

1. Probar todo en local: `powershell -ExecutionPolicy Bypass -File .\scripts\probar-todo.ps1`
2. Analizar la calidad (con el sistema apagado, por memoria): `powershell -ExecutionPolicy Bypass -File .\scripts\analizar-calidad.ps1`
   y abrir http://localhost:9000 (usuario `admin`; la primera vez pide cambiar la clave).
3. Al hacer `git push`, GitHub Actions repite las pruebas en un entorno limpio.

## Para que la rama principal quede protegida (en GitHub)

Settings > Branches > Add branch protection rule, para la rama `main`:

- Marcar **Require a pull request before merging**.
- Marcar **Require status checks to pass before merging** y elegir las nueve comprobaciones `build (<servicio>)`.
- Marcar **Require branches to be up to date before merging**.

Con eso, nadie (tampoco el dueño del repositorio) puede dejar en `main` un cambio que no compile o no pase las pruebas.

## Para conectar SonarQube al robot (opcional)

En el repositorio de GitHub: Settings > Secrets and variables > Actions > New repository secret:
`SONAR_TOKEN` (el token) y `SONAR_HOST_URL` (la dirección de un SonarQube accesible desde Internet,
por ejemplo SonarCloud). Si no existen, el paso de Sonar se omite sin error.

## Límites conocidos

- SonarQube corre en local solo para desarrollo: usa una base de datos interna y se pierde si se borra su volumen.
- El umbral de cobertura (60 %) es un punto de partida; conviene subirlo con el tiempo.
- Falta un análisis de dependencias vulnerables dentro del propio flujo (hoy lo cubre Dependabot).
