# Configuración y desarrollo

## Uso diario

| Acción | Comando |
|--------|---------|
| Levantar (después de la primera vez) | `docker compose up -d` |
| Detener (los datos se conservan) | `docker compose down` |
| Recompilar después de cambiar código o hacer `git pull` | `docker compose up -d --build` |
| Ver los logs del backend | `docker compose logs -f backend` |
| Comprobar que S3 está activo | `docker compose logs backend \| grep S3` |

## Configuración (`.env` y `.env.local`)

La configuración vive en el archivo **`.env` de la raíz, que viene en el repo** con valores que funcionan tal cual: no hay que crear ni exportar nada para empezar.

- La BD se publica en el puerto **5433** de tu equipo, así no choca con un PostgreSQL que ya tengas instalado.
- S3 viene **desactivado** (`AWS_S3_ENABLED=false`).

**Para activar S3** (o cambiar cualquier valor sin tocar el repo) crea un archivo **`.env.local`** en la raíz. Está en `.gitignore`, así que nunca se sube, y sus valores pisan a los del `.env`:

```ini
AWS_S3_ENABLED=true
AWS_ACCESS_KEY_ID=<access-key>
AWS_SECRET_ACCESS_KEY=<secret>
```

Pide las claves al equipo y vuelve a ejecutar `docker compose up -d` para que el backend las tome. ⚠️ **No pongas claves reales en `.env`**: ese archivo se sube a GitHub, el repo es público y AWS bloquea automáticamente las claves que encuentra publicadas.

## URLs

| Servicio | URL |
|----------|-----|
| Frontend | http://localhost:5173 |
| API | http://localhost:8080/api/v1 |
| Swagger | http://localhost:8080/swagger-ui.html |
| Health check | http://localhost:8080/actuator/health |
| Estado de la app | http://localhost:8080/api/v1/status |

## Usuarios y datos de demostración

Con `DEMO_DATA_ENABLED=true` (así viene en el `.env` del repo y en la plantilla del servidor), al arrancar el backend deja lista una cuenta de administrador y tres estudiantes, **todos con la contraseña `12345678`**:

| Usuario | Correo | Contraseña | Rol | Sede |
|---------|--------|------------|-----|------|
| Administrador | `admin@duocuc.cl` | `12345678` | **ADMINISTRADOR**: panel de administración y moderación | Sede Plaza Vespucio |
| Daniel Nieto | `daniel@duocuc.cl` | `12345678` | Estudiante (Backend), 7.º semestre | Sede Plaza Vespucio |
| Isaias Gatica | `isaias@duocuc.cl` | `12345678` | Estudiante (Frontend), 7.º semestre | Sede Plaza Vespucio |
| Dylann Morales | `dylan@duocuc.cl` | `12345678` | Estudiante (Scrum Master / QA), 7.º semestre | Sede Plaza Vespucio |

Los tres estudiantes son de Ingeniería en Informática. Además se crean:

- **6 grupos de estudio**, con los tres como integrantes y **6 mensajes de chat** en cada uno. Uno es privado (*Proyecto Capstone - Duoc Connect*).
- **6 preguntas del foro**, cada una con **5 respuestas**, una solución aceptada y votos.
- **Perfiles de compañero** con asignaturas, habilidades y horarios, para que *Buscar compañeros* muestre recomendaciones con su compatibilidad.

Cómo funciona (clases `DemoDataSeeder` y `AdminBootstrap`):

- Los estudiantes, grupos y el foro se crean **una sola vez**: si ya existen, no se duplican al reiniciar los contenedores.
- El administrador se revisa **en cada arranque**: si no existe se crea, y si existía con otra contraseña, rol o sede, queda como administrador activo de Plaza Vespucio con `12345678`.
- La primera vez, la carga termina unos segundos después de que la página ya responde: si el primer login falla, espera un momento y vuelve a intentar.
- Para no cargarlos, pon `DEMO_DATA_ENABLED=false` en `.env.local`. Sin modo demostración, el administrador se crea una sola vez con `ADMIN_EMAIL` y `ADMIN_PASSWORD`; en el perfil `prod`, si falta `ADMIN_PASSWORD` no se crea, y si falta `JWT_SECRET` el backend no arranca.

> Son contraseñas conocidas, pensadas para la demostración. En una instalación real usa `DEMO_DATA_ENABLED=false` y una `ADMIN_PASSWORD` propia.

## Variables de entorno

Van en el `.env` de la raíz (versionado) y, las secretas, en `.env.local` (no versionado, pisa al `.env`); ver [Configuración](#configuración-env-y-envlocal). Las variables de entorno del sistema tienen prioridad sobre ambos archivos. Las más importantes (valor del `.env`):

| Variable | Descripción | Valor por defecto |
|----------|-------------|-------------------|
| `POSTGRES_PORT` | Puerto del equipo donde Docker publica PostgreSQL | `5433` |
| `POSTGRES_VOLUME` | Volumen de Docker con los datos de la BD | `duoc-connect_postgres_data` |
| `SPRING_DATASOURCE_URL` | URL JDBC de PostgreSQL (modo desarrollo) | `jdbc:postgresql://localhost:5433/duoc_connect` |
| `SPRING_DATASOURCE_USERNAME` | Usuario de la BD | `duoc` |
| `SPRING_DATASOURCE_PASSWORD` | Contraseña de la BD | `duoc_secret` |
| `JWT_SECRET` | Clave de firma JWT (mínimo 256 bits). **Cámbiala en producción** | valor de ejemplo |
| `JWT_ACCESS_EXPIRATION_MS` | Vida del access token | `900000` (15 min) |
| `JWT_REFRESH_EXPIRATION_MS` | Vida del refresh token | `604800000` (7 días) |
| `FRONTEND_URL` | Origen permitido por CORS | `http://localhost:5173` |
| `UPLOAD_PATH` | Carpeta de archivos subidos (fotos, PDF e imágenes del foro) | `./uploads` |
| `AWS_S3_ENABLED` | `true` guarda los PDF de apuntes en S3 en vez de `UPLOAD_PATH` | `false` (actívalo en `.env.local`) |
| `AWS_S3_BUCKET` | Nombre del bucket | `duoc-connect` |
| `AWS_REGION` | Región del bucket | `us-east-2` |
| `AWS_S3_PREFIX` | Carpeta dentro del bucket | `apuntes/` |
| `AWS_ACCESS_KEY_ID` / `AWS_SECRET_ACCESS_KEY` | Credenciales del usuario IAM. **Solo en `.env.local`** (también sirve `~/.aws/credentials`) | vacías |
| `VITE_API_URL` | URL de la API para el frontend | `http://localhost:8080/api/v1` |

## Comandos útiles

| Comando | Qué hace |
|---------|----------|
| `docker compose up -d --build` | Compila y levanta todo |
| `docker compose down` | Detiene todo (conserva los datos) |
| `docker compose logs -f backend` | Muestra los logs del backend |
| `docker run --rm -v "${PWD}/backend:/app" -w /app maven:3.9-eclipse-temurin-17 mvn test` | Ejecuta las pruebas del backend sin instalar Java ni Maven (desde la raíz del repo; el reporte de cobertura queda en `backend/target/site/jacoco/index.html`) |

## Desarrollo sin Docker (opcional)

Solo si quieres ejecutar el backend o el frontend fuera de Docker, por ejemplo para depurar o tener recarga automática del frontend. Necesitas **JDK 17+**, **Maven 3.9+** y **Node.js 20+** instalados. La BD sigue corriendo en Docker:

```bash
docker compose up -d postgres
```

| Comando | Dónde | Qué hace |
|---------|-------|----------|
| `mvn spring-boot:run` | `backend/` | Inicia la API (lee `.env` y `.env.local` de la raíz) |
| `mvn test` | `backend/` | Ejecuta las pruebas unitarias y genera el reporte de cobertura en `target/site/jacoco/index.html` |
| `npm install` y `npm run dev` | `frontend/` | Servidor de desarrollo con recarga en http://localhost:5173 |
| `npm run build` | `frontend/` | Chequea tipos y compila |
| `npm run lint` | `frontend/` | Revisa el código con ESLint |

Antes de levantar el backend o el frontend así, detén sus contenedores para liberar los puertos: `docker compose stop backend frontend`.

## Solución de problemas

### Puerto 5433 ocupado

Si algo más usa el 5433 en tu equipo, cambia el puerto publicado de la BD en `.env.local` (por ejemplo `POSTGRES_PORT=5434`) y vuelve a ejecutar `docker compose up -d`. Dentro de Docker el backend se conecta a la BD por la red interna, así que no hay que cambiar nada más.

### Docker: "failed to connect to the docker API"

Docker Desktop no está iniciado. Ábrelo y espera a que el motor esté activo antes de ejecutar `docker compose`.

### El puerto 8080 o 5173 ya está en uso

Cierra el programa que lo ocupa (por ejemplo, un `mvn spring-boot:run` o `npm run dev` que quedó abierto) o cambia el puerto publicado en la sección `ports` de `docker-compose.yml` (el número de la izquierda).

### Reiniciar la base de datos desde cero

Esto **borra todos los datos**:

```bash
docker compose down -v
docker compose up -d
```
