# Duoc Connect

Plataforma web para estudiantes de Duoc UC: grupos de estudio con chat en tiempo real, banco de apuntes, foro académico, búsqueda de compañeros para proyectos y panel de administración.

> **Demo en línea:** <https://duocconnect.duckdns.org> (servidor AWS Lightsail). Usuarios en [Usuarios y datos de demostración](#usuarios-y-datos-de-demostración).

Esta versión llega hasta el **Sprint 8**:

| Sprint | Alcance | Estado |
|--------|---------|--------|
| 1 | Registro de usuarios | Incluido |
| 2 | Restablecer contraseña y perfil de usuario | Incluido |
| 3 | Gestionar usuarios y roles (administrador) | Incluido |
| 4 | Unirse a grupos y chat en tiempo real | Incluido |
| 5 | Notificaciones y subir apuntes | Incluido |
| 6 | Buscar, descargar y valorar apuntes (HU-10) | Incluido |
| 7 | Foro: publicar preguntas con imagen opcional (HU-11); responder, votar y aceptar solución (HU-12) | Incluido |
| — | Historias adicionales: compartir apuntes por vínculo (HU-18), editar grupo (HU-19), invitar al grupo por correo (HU-20) | Incluido |
| 8 | Panel de administración completo y moderación de contenido (HU-16, HU-17) | Incluido |
| 8 | Perfil de compañero y recomendación por compatibilidad (HU-13, HU-14) | Incluido |
| — | Historias adicionales: ver el perfil de un compañero (HU-21) e invitarlo a un grupo sin conocer su correo (HU-22) | Incluido |
| — | Mejoras: invitar por correo al crear o editar un grupo, compartir apuntes por correo, quien crea un grupo puede editarlo, selector con búsqueda, botón «Volver» con migas de pan y formularios rediseñados | Incluido |

### Historias de usuario adicionales

Surgieron después del backlog de Fase 1 (que llega hasta HU-17) y continúan su numeración y formato.

| ID | Rol | Funcionalidad | Criterio de aceptación |
|----|-----|---------------|------------------------|
| HU-18 | Estudiante | Compartir un apunte mediante un vínculo que aparece en un modal | Desde la tarjeta o el detalle del apunte, "Compartir" abre un modal con el vínculo `/apuntes/{id}`, el botón "Copiar vínculo" y la opción de enviarlo por Gmail. Quien abre el vínculo con sesión iniciada ve el apunte y puede descargarlo y valorarlo; sin sesión se le pide iniciarla y luego vuelve al apunte. |
| HU-19 | Creador o administrador del grupo | Editar el grupo de estudio | Quien creó el grupo (mientras siga siendo integrante) y el administrador del grupo ven "Editar" y puede cambiar nombre, descripción, carrera, asignatura, cupo y privacidad. El cupo no puede quedar bajo la cantidad de integrantes actuales y la asignatura debe ser de la carrera elegida. Un miembro sin esos permisos recibe 403. |
| HU-20 | Miembro del grupo | Compartir el grupo mediante una invitación por correo | "Compartir" abre un modal donde se agregan correos `@duocuc.cl`, se ven las personas con acceso (nombre, correo y rol) y "Copiar vínculo". Cada invitado recibe un correo con el vínculo `/grupos/unirse/{código}`; si ya tiene cuenta, también una notificación. Los correos no institucionales se rechazan y los que ya son miembros se omiten, informando el resultado de cada uno. |
| HU-21 | Estudiante | Ver el perfil de un compañero desde "Buscar compañeros" | Al hacer clic en una tarjeta de recomendación o de resultado se abre `/companeros/{id}` con bio, carrera, sede, semestre, asignaturas, habilidades, horarios y la compatibilidad conmigo. Solo se muestra si la persona busca compañero y es de mi misma carrera; si no, aparece "Perfil no disponible". |
| HU-22 | Estudiante | Invitar a un compañero a mi grupo sin conocer su correo | En su perfil, "Invitar a mi grupo" permite elegir uno de mis grupos y escribir un mensaje opcional. La persona recibe una notificación y en `/invitaciones` acepta (entra al grupo, aunque sea privado, si hay cupo) o rechaza; quien invitó recibe la respuesta. No se puede invitar dos veces al mismo grupo, a quien ya es integrante ni a un grupo lleno, y el correo nunca se muestra. |

### Acceso por carrera

La carrera se elige al registrarse y el estudiante no puede cambiarla; si quedó mal asignada, la corrige un administrador en *Admin → Usuarios*. Cada estudiante ve y publica solo contenido de su carrera:

| Sección | Regla para el estudiante |
|---------|--------------------------|
| Compañeros y perfiles | Solo personas de su carrera; las demás aparecen como no disponibles |
| Apuntes | Busca, ve, descarga, valora, comparte y sube solo en su carrera, aunque tenga el vínculo de otro apunte |
| Foro | Ve, pregunta, responde y vota solo en su carrera, incluida la temática general |
| Grupos | Ve, crea y se une solo a los de su carrera, aunque tenga el código de otro |
| Invitaciones y compartir | Se omite a quien ya tiene cuenta en otra carrera (`OTRA_CARRERA`) |

El administrador ve todas las carreras. Si corrige la carrera de alguien, esa persona conserva sus grupos, apuntes y preguntas anteriores, y se quitan de su perfil las asignaturas de la carrera antigua.

## Pruebas e integración continua

Cada push y cada pull request ejecutan automáticamente (GitHub Actions, `.github/workflows/ci.yml`):

- **Backend:** las 140 pruebas unitarias con JUnit 5 y Mockito, más el reporte de cobertura JaCoCo (70,4 % de líneas). El resumen aparece en la pestaña *Actions* y el reporte completo se descarga como artefacto.
- **Frontend:** lint, chequeo de tipos y build.

Las pruebas cubren registro, inicio de sesión y recuperación de contraseña, perfil, grupos, chat, notificaciones, apuntes, foro, compañeros y su cálculo de compatibilidad, las invitaciones directas a grupos, el panel de administración, la seguridad JWT, el manejo de errores y el almacenamiento de archivos. Además de las pruebas unitarias, el informe QA v2.1 documenta 94 pruebas de API, 38 pruebas E2E con Playwright y 8 pruebas de integridad de la base de datos: 268 casos en total, todos aprobados.

## Documentación técnica

| Documento | Contenido |
|-----------|-----------|
| [backend/README.md](backend/README.md) | Arquitectura en capas con puertos y adaptadores, patrones de diseño, seguridad JWT y WebSocket, contrato de la API, algoritmo de compatibilidad, chat en tiempo real, invitaciones, apuntes en S3, foro y pruebas |
| [frontend/README.md](frontend/README.md) | Organización por funcionalidades, manejo de sesión y renovación del token, rutas protegidas, React Query, chat con respaldo, sistema de diseño y build |
| [docs/modelo-datos.md](docs/modelo-datos.md) | Modelo de datos, diagrama entidad-relación y normalización (3FN) |
| [docs/despliegue-lightsail.md](docs/despliegue-lightsail.md) | Detalle del despliegue en AWS Lightsail: respaldos, costos y problemas comunes (el paso a paso está en [Despliegue en AWS](#despliegue-en-aws-lightsail--docker)) |

## Modelo de datos

El diagrama entidad-relación, el detalle de las tablas y la justificación de la normalización (3FN) están en [docs/modelo-datos.md](docs/modelo-datos.md) (diagrama también en [docs/modelo-er.svg](docs/modelo-er.svg)).

## Stack

| Capa | Tecnología |
|------|------------|
| Frontend | React 18, TypeScript, TailwindCSS, Vite |
| Backend | Spring Boot 3.3, Java 17+ |
| Base de datos | PostgreSQL 16 (migraciones con Flyway) |
| Seguridad | Spring Security, JWT |

## Requisitos

Solo necesitas **[Docker Desktop](https://www.docker.com/products/docker-desktop/)** (y Git para clonar el repo).

No hace falta instalar Java, Maven, Node.js ni PostgreSQL: el backend y el frontend se compilan dentro de sus contenedores y la base de datos corre en otro contenedor.

| Contenedor | Qué es | Puerto |
|------------|--------|--------|
| `duoc-connect-db` | PostgreSQL 16 | `5433` en tu equipo |
| `duoc-connect-api` | Backend Spring Boot (Java 17) | `8080` |
| `duoc-connect-web` | Frontend React servido por nginx | `5173` |

## Levantar el proyecto

1. Abre **Docker Desktop** y espera a que diga que el motor está corriendo.
2. Clona el repo y entra a la carpeta:

   ```bash
   git clone https://github.com/dylannmorales/Proyecto-Duoc-Connect.git
   cd Proyecto-Duoc-Connect
   ```

3. *(Opcional)* Para guardar los PDF de apuntes en AWS S3, crea el archivo `.env.local` (ver [Configuración](#configuración-env-y-envlocal)). Sin él, el proyecto funciona igual y los PDF se guardan en un volumen de Docker.
4. Levanta todo:

   ```bash
   docker compose up -d --build
   ```

   La primera vez tarda unos minutos: descarga las imágenes y compila el backend y el frontend (necesita internet). Flyway crea las tablas y carga los catálogos, y se cargan los [usuarios y datos de demostración](#usuarios-y-datos-de-demostración).
5. Abre **http://localhost:5173**.

Para comprobar que todo está arriba:

```bash
docker compose ps
```

Los tres contenedores deben aparecer como `running` (la BD además como `healthy`).

### Uso diario

| Acción | Comando |
|--------|---------|
| Levantar (después de la primera vez) | `docker compose up -d` |
| Detener (los datos se conservan) | `docker compose down` |
| Recompilar después de cambiar código o hacer `git pull` | `docker compose up -d --build` |
| Ver los logs del backend | `docker compose logs -f backend` |
| Comprobar que S3 está activo | `docker compose logs backend \| grep S3` |

### Configuración (`.env` y `.env.local`)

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

## Rutas del frontend

| Ruta | Acceso | Descripción |
|------|--------|-------------|
| `/` | Público | Inicio (el estado del sistema solo lo ve el administrador) |
| `/registro` | Invitado | Crear cuenta |
| `/login` | Invitado | Iniciar sesión |
| `/olvide-contrasena` | Invitado | Solicitar recuperación |
| `/recuperar-contrasena` | Invitado | Definir nueva contraseña |
| `/perfil` | Autenticado | Ver y editar perfil, subir foto |
| `/grupos` | Autenticado | Listar, crear y unirse a grupos (también por código) |
| `/grupos/:id` | Autenticado | Detalle del grupo, miembros y chat en tiempo real; compartir, invitar por correo y editar (creador o administrador del grupo) |
| `/grupos/unirse/:codigo` | Autenticado | Vínculo de invitación: muestra el grupo y permite unirse |
| `/apuntes` | Autenticado | Listar, filtrar, subir, descargar, valorar y compartir apuntes en PDF |
| `/apuntes/:id` | Autenticado | Vínculo compartido de un apunte: detalle, descarga y valoración |
| `/foro` | Autenticado | Listar y filtrar preguntas, hacer una pregunta |
| `/foro/:id` | Autenticado | Detalle: responder, votar y aceptar solución |
| `/companeros` | Autenticado | Perfil de compañero (habilidades, asignaturas y horarios) y compañeros recomendados por compatibilidad |
| `/companeros/:usuarioId` | Autenticado | Perfil de un compañero con su compatibilidad y el botón «Invitar a mi grupo» (sin necesitar su correo) |
| `/invitaciones` | Autenticado | Invitaciones a grupos recibidas desde el perfil de compañero: aceptar (entra al grupo) o rechazar |
| `/admin` | Administrador | Resumen, usuarios y roles, y moderación de apuntes, preguntas, respuestas, grupos, mensajes, fotos y perfiles de compañero (ver, editar, eliminar) |

La campana de notificaciones aparece en la barra superior cuando hay sesión iniciada.

## API

Base: `/api/v1`

| Método | Ruta | Descripción |
|--------|------|-------------|
| GET | `/auth/form-token` | Token de seguridad para los formularios |
| POST | `/auth/register` | Registro |
| POST | `/auth/login` | Login (devuelve access y refresh token) |
| POST | `/auth/refresh` | Renovar token |
| POST | `/auth/forgot-password` | Solicitar recuperación |
| POST | `/auth/reset-password` | Restablecer contraseña |
| GET | `/usuarios/me` | Mi perfil |
| PUT | `/usuarios/me` | Actualizar mi perfil (un estudiante no puede cambiar su carrera: 403 `CARRERA_BLOQUEADA`) |
| POST | `/usuarios/me/foto` | Subir foto (JPG, PNG o WebP, máx. 2 MB) |
| GET | `/usuarios/{id}` | Perfil de otro estudiante de mi carrera (requiere sesión) |
| GET | `/catalogos/carreras`, `/catalogos/sedes`, `/catalogos/asignaturas?carreraId=`, `/catalogos/habilidades` | Catálogos |
| GET | `/status` | Estado de la aplicación |
| GET / POST | `/grupos` | Listar (con filtros) / crear grupo (puede incluir correos a invitar) |
| GET | `/grupos/{id}`, `/grupos/codigo/{codigo}` | Detalle / buscar por código |
| POST | `/grupos/{id}/unirse`, `/grupos/unirse-por-codigo` | Unirse (el `POST` requiere `Content-Type: application/json`) |
| DELETE | `/grupos/{id}/salir` | Salir del grupo. Si sale el administrador, la administración pasa al integrante más antiguo; si sale el último integrante, el grupo se elimina con su chat. Devuelve `grupoEliminado` y `nuevoAdministrador` |
| PUT | `/grupos/{id}` | Editar grupo (creador o administrador del grupo) |
| POST | `/grupos/{id}/invitaciones` | Invitar por correo: `{ "emails": [...] }` (hasta 20, solo `@duocuc.cl`; devuelve el resultado por correo) |
| GET | `/grupos/{id}/miembros` | Miembros (con su correo) |
| GET / POST | `/grupos/{id}/mensajes` | Historial / enviar mensaje |
| GET | `/notificaciones`, `/notificaciones/no-leidas` | Notificaciones y contador |
| PATCH | `/notificaciones/{id}/leida`, `/notificaciones/leer-todas` | Marcar como leídas |
| GET | `/apuntes`, `/apuntes/{id}` | Listar con filtros / detalle |
| POST | `/apuntes` | Subir apunte (multipart, PDF de hasta 10 MB) |
| GET | `/apuntes/{id}/descargar` | Descargar el PDF (suma una descarga) |
| PUT | `/apuntes/{id}/valoracion` | Valorar de 1 a 5 (no el propio; se puede cambiar) |
| POST | `/apuntes/{id}/compartir` | Compartir por correo: `{ "emails": [...], "mensaje": "..." }` (solo `@duocuc.cl`; notifica a quien ya tiene cuenta) |
| GET / PUT | `/companeros/perfil` | Mi perfil de compañero: bio, visibilidad, asignaturas, habilidades y horarios |
| GET | `/companeros/recomendaciones`, `/companeros/buscar?asignaturaId=&habilidadId=` | Compañeros ordenados por compatibilidad (carrera 25, asignaturas 30, horario 25, habilidades complementarias 20) |
| GET | `/companeros/{usuarioId}/perfil` | Perfil de compañero de otro estudiante (solo de mi carrera) |
| GET | `/companeros/{usuarioId}/grupos-invitables` | Mis grupos, indicando a cuáles puedo invitar a ese compañero |
| POST | `/companeros/{usuarioId}/invitaciones` | Invitar a un compañero a uno de mis grupos: `{ "grupoId": "...", "mensaje": "..." }`. Le llega una notificación; no se usa ni se muestra su correo |
| GET | `/invitaciones` | Invitaciones pendientes que recibí |
| POST | `/invitaciones/{id}/aceptar`, `/invitaciones/{id}/rechazar` | Responder: aceptar une al grupo (aunque sea privado, si hay cupo); en ambos casos se avisa a quien invitó |
| GET | `/foro/preguntas` | Listar con filtros: `carreraId`, `asignaturaId`, `q`, `estado` (`TODAS`, `ABIERTAS`, `RESUELTAS`), `orden` (`recientes`, `votos`) |
| POST | `/foro/preguntas` | Publicar pregunta (multipart: `titulo`, `contenido`, `carreraId`, `asignaturaId` o `tematicaGeneral=true`, `imagen` opcional JPG/PNG/WebP de hasta 2 MB) |
| GET | `/foro/preguntas/{id}` | Detalle con respuestas |
| POST | `/foro/preguntas/{id}/respuestas` | Responder (notifica al autor) |
| POST | `/foro/preguntas/{id}/votos`, `/foro/respuestas/{id}/votos` | Votar / quitar voto (no el propio) |
| POST | `/foro/respuestas/{id}/aceptar` | Aceptar o quitar la solución (solo el autor de la pregunta) |
| GET | `/admin/stats`, `/admin/usuarios` | Solo administrador: estadísticas y usuarios |
| PATCH | `/admin/usuarios/{id}/carrera` | Solo administrador: corregir la carrera de un usuario: `{ "carreraId": "..." }` |
| PATCH | `/admin/usuarios/{id}/rol`, `/admin/usuarios/{id}/estado` | Solo administrador: cambiar rol y activar o desactivar |
| GET, PATCH, DELETE | `/admin/apuntes`, `/admin/foro/preguntas`, `/admin/foro/respuestas`, `/admin/grupos`, `/admin/mensajes` (y `/{id}`) | Solo administrador: listar, editar y eliminar contenido |
| GET | `/admin/apuntes/{id}/descargar` | Solo administrador: descargar un PDF para revisarlo (no suma descargas) |
| GET, DELETE | `/admin/fotos-perfil`, `/admin/fotos-perfil/{usuarioId}` | Solo administrador: revisar y eliminar fotos de perfil |
| GET, PATCH, DELETE | `/admin/perfiles-proyecto`, `/admin/perfiles-proyecto/{usuarioId}` | Solo administrador: moderar perfiles de compañero |

Las rutas fuera de `/auth/**`, `/catalogos/**` y `/status` requieren el header `Authorization: Bearer <accessToken>`. Las `/admin/**` requieren además el rol `ADMINISTRADOR`.

### Chat en tiempo real (WebSocket)

STOMP sobre SockJS. El JWT se envía en el header `Authorization` al conectar y solo los miembros del grupo pueden suscribirse.

| Recurso | Ruta |
|---------|------|
| Endpoint | `/ws` |
| Suscribirse | `/topic/grupos/{grupoId}` |
| Enviar mensaje | `/app/grupos/{grupoId}/mensajes` |

Los correos (recuperación de contraseña, invitaciones a grupos y apuntes compartidos) no se envían todavía: en desarrollo se imprimen en la consola del backend con su enlace. Para entregarlos de verdad hay que implementar `EmailPort` con un servidor SMTP.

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

## PDF de apuntes en AWS S3 con IAM

Los **PDF de apuntes** se guardan en el bucket privado **`duoc-connect`**, región **`us-east-2` (Ohio)**. Las fotos de perfil y las imágenes del foro quedan en el disco del servidor (volumen de Docker). Sin S3 (`AWS_S3_ENABLED=false`), los PDF también se guardan en disco.

El bucket **nunca es público**: la descarga pasa por el backend (`GET /api/v1/apuntes/{id}/descargar`), que primero revisa la sesión. El backend accede a S3 con un **usuario IAM que solo puede leer, subir y borrar archivos en la carpeta `apuntes/`**, nada más de la cuenta.

```mermaid
flowchart LR
    N[Navegador] -- "sesión JWT" --> B[Backend]
    B -- "usuario IAM<br/>Put/Get/Delete en apuntes/*" --> S3[("Bucket privado<br/>duoc-connect")]
```

### 1. Crear el bucket

1. Consola de AWS → **S3** → **Crear bucket** (*Create bucket*).
2. **Región:** Ohio `us-east-2`, la misma de la instancia y de `AWS_REGION`.
3. **Tipo:** de uso general. **Nombre:** `duoc-connect` (los nombres son únicos en todo AWS; si usas otro, cámbialo también en `AWS_S3_BUCKET`).
4. **Propiedad de objetos:** ACL deshabilitadas (por defecto).
5. Deja marcado **Bloquear todo el acceso público** (*Block all public access*).
6. **Control de versiones:** deshabilitado (si no, cada cambio guarda copias y ocupa más espacio).
7. **Cifrado:** SSE-S3 (por defecto) → **Crear bucket**.

No hace falta crear la carpeta `apuntes/`: el backend la crea con el primer PDF.

### 2. Crear el usuario IAM con permisos mínimos

1. Consola → **IAM** → **Usuarios** → **Crear usuario**. Nombre: `duoc-connect-bucket`. **Sin** acceso a la consola de AWS.
2. En *Opciones de permisos* elige **Adjuntar políticas directamente** y **no marques ninguna política** (ni AdministratorAccess ni AmazonS3FullAccess) → **Siguiente** → **Crear usuario**.
3. Abre el usuario → pestaña **Permisos** → **Agregar permisos** → **Crear política insertada** → vista **JSON** y pega:

   ```json
   {
     "Version": "2012-10-17",
     "Statement": [
       {
         "Sid": "ApuntesPdf",
         "Effect": "Allow",
         "Action": ["s3:PutObject", "s3:GetObject", "s3:DeleteObject"],
         "Resource": "arn:aws:s3:::duoc-connect/apuntes/*"
       }
     ]
   }
   ```

4. **Siguiente** → nombre `duoc-connect-apuntes-s3` → **Crear política**. En *Permisos* debe aparecer solo esa política, de tipo *Insertada*. El aviso de que "no concede acceso a nivel de bucket" es esperado: solo se da acceso a los archivos de `apuntes/`.
5. Pestaña **Credenciales de seguridad** → **Crear clave de acceso** → caso de uso **Aplicación que se ejecuta fuera de AWS** → **Crear** → **Descargar archivo .csv**. El *Secret access key* solo se muestra esta vez; guarda el `.csv` fuera del repositorio.

> En cuentas del *Free plan* puede aparecer el error `iam:GetLoginProfile ... explicit deny` al abrir el usuario. Es la consola revisando si el usuario tiene contraseña de acceso; no afecta, porque este usuario no la necesita. Ciérralo y continúa.

### 3. Configurar las claves

Las claves van **solo** en `.env.local` (ignorado por git), tanto en tu PC como en el servidor. El bucket y la región ya vienen en el `.env`:

```ini
AWS_S3_ENABLED=true
AWS_ACCESS_KEY_ID=<Access key ID del .csv>
AWS_SECRET_ACCESS_KEY=<Secret access key del .csv>
```

> **Nunca** pongas las claves en `.env` ni en otro archivo del repo: el repositorio es público y AWS bloquea automáticamente las claves que detecta en GitHub.

Para comprobarlo: `docker compose logs backend | grep S3` debe mostrar `S3: usando las claves...` y `PDF de apuntes en S3: bucket=duoc-connect`. Sube un apunte y verifícalo en la consola de S3, dentro de `apuntes/`.

### 4. Mantenerse sin costos sorpresa

- S3 cobra por espacio y por peticiones; con PDF de hasta 10 MB, el uso de este proyecto es de centavos o queda dentro de los créditos del plan gratuito. Revisa **Billing → Free Tier**.
- Crea una alerta: **Billing → Budgets → Create budget → Zero spend budget**. Te llega un correo si aparece cualquier cobro.

## Despliegue en AWS (Lightsail + Docker)

Todo el proyecto corre en **una sola instancia de Amazon Lightsail** con el mismo `docker compose`, más **Caddy** como entrada con **HTTPS automático** (Let's Encrypt). Así está publicado en <https://duocconnect.duckdns.org>.

```mermaid
flowchart LR
    U[Navegador] -- "HTTPS 443" --> C["Caddy<br/>certificado automático"]
    subgraph L["Instancia Lightsail · Ubuntu 24.04 · Docker"]
        C --> F["frontend (nginx)"]
        F -- "/api, /uploads, /ws" --> B["backend (perfil prod)"]
        B --> D[(PostgreSQL)]
    end
    B -- "PDF de apuntes" --> S3[(S3 duoc-connect)]
```

Solo Caddy publica puertos (80 y 443): la base de datos y el backend **no son accesibles desde internet**. Archivos usados: `docker-compose.prod.yml`, `deploy/Caddyfile`, `deploy/deploy.sh` y `deploy/env.local.example`.

### 1. Crear la instancia

Consola de AWS → **Lightsail** → **Create instance**:

| Opción | Valor |
|--------|-------|
| Región | **Ohio (us-east-2)**, la misma del bucket |
| Plataforma / Blueprint | **Linux/Unix** → *OS Only* → **Ubuntu 24.04 LTS** |
| Plan type | **General purpose** |
| Network type | **Dual-stack** (necesita IPv4 pública; *IPv6-only* no carga en muchas redes) |
| Tamaño | **US$12/mes: 2 GB RAM, 2 vCPU, 60 GB SSD** (los de 512 MB o 1 GB se quedan sin memoria). Tiene 3 meses gratis |
| Nombre | `duoc-connect`, cantidad **1** |
| Automatic snapshots | **Activado** (respaldo diario del servidor completo) |
| SSH key | **Default SSH key** |

En **Advanced settings → Add launch script** pega este script: instala Docker y 2 GB de memoria *swap* en el primer arranque, y te ahorra hacerlo a mano.

```bash
#!/bin/bash
curl -fsSL https://get.docker.com | sh
usermod -aG docker ubuntu
fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
echo '/swapfile none swap sw 0 0' >> /etc/fstab
```

→ **Create instance**.

### 2. IP estática y firewall

En la instancia → pestaña **Networking**:

1. **Attach static IP** → crea `duoc-connect-ip` y adjúntala. Anota la IP (la de la demo es `3.22.8.101`). Es gratis mientras esté adjunta.
2. **IPv4 Firewall** → deja exactamente estas reglas (**Add rule** para las que falten; en *Source* usa *Any IPv4 or IPv6 address*):

| Application | Protocolo | Puerto | Para qué |
|-------------|-----------|--------|----------|
| SSH | TCP | 22 | Conectarte (incluye *Lightsail browser SSH*) |
| HTTP | TCP | 80 | Validación de Let's Encrypt y redirección a HTTPS |
| HTTPS | TCP | 443 | El sitio |
| Custom | UDP | 443 | HTTP/3 (opcional) |

**No abras** 5432, 8080 ni 5173.

### 3. Dominio

Let's Encrypt necesita un dominio que apunte a la IP estática. Se usó **DuckDNS** (gratis): en <https://www.duckdns.org> inicia sesión, crea el subdominio (`duocconnect`) y en *current ip* pon la IP estática → **update ip**.

> **Si `duckdns.org` no abre en tu red:** algunas redes y proveedores no resuelven los dominios de DuckDNS. Activa el DNS seguro del navegador (*Configuración → Privacidad y seguridad → Seguridad → Usar DNS seguro → Cloudflare*) o usa los datos del celular. Alternativa sin cuenta: `sslip.io`, donde el dominio es la IP con guiones (por ejemplo `3-22-8-101.sslip.io`). Antes de una presentación, prueba el sitio desde la red donde lo vas a mostrar.

### 4. Conectarte y descargar el proyecto

En la instancia → **Connect using SSH** (abre una terminal en el navegador, sin contraseña: Lightsail usa la llave SSH). Comprueba que el script de inicio terminó:

```bash
docker --version && free -h
```

Debe mostrar la versión de Docker y `Swap: 2.0Gi`. Si `docker` no existe, espera un par de minutos. Luego:

```bash
git clone https://github.com/dylannmorales/Proyecto-Duoc-Connect.git
cd Proyecto-Duoc-Connect
```

### 5. Crear `.env.local` en el servidor

Tiene el dominio, los secretos y las claves de S3. Parte de la plantilla `deploy/env.local.example` y reemplaza cada `CAMBIAR`:

```ini
DOMAIN=duocconnect.duckdns.org
CORS_ALLOWED_ORIGINS=https://duocconnect.duckdns.org
FRONTEND_URL=https://duocconnect.duckdns.org

JWT_SECRET=<genera con: openssl rand -base64 48>
POSTGRES_PASSWORD=<genera otro con: openssl rand -base64 48>

ADMIN_EMAIL=admin@duocuc.cl
ADMIN_PASSWORD=12345678
DEMO_DATA_ENABLED=true

AWS_S3_ENABLED=true
AWS_ACCESS_KEY_ID=<del .csv de IAM>
AWS_SECRET_ACCESS_KEY=<del .csv de IAM>
```

Hay dos formas de dejarlo en el servidor.

**Opción A: escribirlo en el servidor**

```bash
cp deploy/env.local.example .env.local
chmod 600 .env.local
openssl rand -base64 48     # ejecútalo dos veces: JWT_SECRET y POSTGRES_PASSWORD
nano .env.local             # Ctrl+O, Enter para guardar; Ctrl+X para salir
```

**Opción B: prepararlo en tu PC y enviarlo con `scp`** (evita copiar las claves a mano)

1. Arma el archivo en tu PC **fuera del repositorio** (por ejemplo `C:\Users\<tu-usuario>\duoc-connect-servidor.env`), con saltos de línea **LF** (en VS Code: abajo a la derecha, cambiar `CRLF` por `LF`).
2. Descarga la llave: Lightsail → tu cuenta → **Account** → **SSH keys** → Ohio → **Default key** (`LightsailDefaultKey-us-east-2.pem`).
3. Restringe sus permisos (Windows no acepta la llave si otros usuarios pueden leerla):

   ```powershell
   icacls "$env:USERPROFILE\Downloads\LightsailDefaultKey-us-east-2.pem" /inheritance:r
   ```

   ```powershell
   icacls "$env:USERPROFILE\Downloads\LightsailDefaultKey-us-east-2.pem" /grant:r "${env:USERNAME}:R"
   ```

4. Envíalo (la primera vez responde `yes`):

   ```powershell
   scp -i "$env:USERPROFILE\Downloads\LightsailDefaultKey-us-east-2.pem" "$env:USERPROFILE\duoc-connect-servidor.env" ubuntu@3.22.8.101:~/Proyecto-Duoc-Connect/.env.local
   ```

5. En el servidor: `chmod 600 ~/Proyecto-Duoc-Connect/.env.local`. Cuando todo funcione, borra la copia de tu PC.

> `POSTGRES_PASSWORD` y, sin modo demo, `ADMIN_PASSWORD` solo se aplican la **primera vez** que se crean la base y el administrador: defínelos antes del primer despliegue.

### 6. Desplegar

```bash
./deploy/deploy.sh
```

El script revisa que `.env.local` esté completo, hace `git pull`, compila y levanta los contenedores. La primera vez tarda **5 a 10 minutos**. Luego abre **https://duocconnect.duckdns.org** e inicia sesión con los [usuarios de demostración](#usuarios-y-datos-de-demostración). El certificado HTTPS se genera solo en el primer acceso.

### 7. Actualizar y administrar

Después de cada `git push`, en el servidor:

```bash
cd ~/Proyecto-Duoc-Connect && ./deploy/deploy.sh
```

Atajo para los comandos de Docker en el servidor:

```bash
echo 'alias dc="docker compose --env-file .env --env-file .env.local -f docker-compose.yml -f docker-compose.prod.yml"' >> ~/.bashrc && source ~/.bashrc
```

| Comando | Qué hace |
|---------|----------|
| `dc ps` | Estado de los contenedores |
| `dc logs -f backend` | Logs del backend en vivo |
| `dc logs caddy` | Logs del certificado HTTPS |
| `dc restart backend` | Reinicia el backend |
| `dc down` | Detiene todo (los datos se conservan) |
| `docker exec duoc-connect-db pg_dump -U duoc duoc_connect \| gzip > respaldo-$(date +%F).sql.gz` | Respaldo manual de la base de datos |

Costos aproximados: instancia US$12/mes (3 meses gratis), IP estática y DuckDNS gratis, S3 y snapshots en centavos. Respaldos, costos y problemas comunes (certificado que no se genera, *502* al inicio, chat sin "En vivo") están en [docs/despliegue-lightsail.md](docs/despliegue-lightsail.md).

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

## Estructura del proyecto

```
duoc-connect/
├── .github/workflows/   # CI: pruebas, lint y build en cada push y PR
├── backend/            # API REST Spring Boot
│   ├── src/main/resources/db/migration/  # Flyway V1 a V9
│   ├── src/test/java/   # 140 pruebas unitarias (JUnit 5 + Mockito)
│   └── src/main/java/cl/duoc/connect/
│       ├── presentation/    # controladores, configuración, manejo de errores
│       ├── application/     # servicios, DTOs, mappers, puertos
│       ├── domain/          # enums, excepciones, cálculo de compatibilidad
│       └── infrastructure/  # JPA, seguridad JWT, email, almacenamiento
├── frontend/           # SPA React
│   └── src/
│       ├── app/             # rutas y providers
│       ├── features/        # auth, profile, home, groups, notes, forum, companions, notifications, admin
│       └── shared/          # layout, hooks, utilidades
├── deploy/             # producción: Caddyfile, deploy.sh y plantilla de .env.local
├── docs/               # modelo de datos (3FN), diagrama ER y guía de despliegue
├── Fase 1/, Fase 2/    # evidencias de cada fase
├── docker-compose.yml       # entorno local
├── docker-compose.prod.yml  # agrega Caddy (HTTPS) y cierra puertos en el servidor
├── .env                # configuración pública (sin secretos)
└── README.md
```

## Comandos útiles

| Comando | Qué hace |
|---------|----------|
| `docker compose up -d --build` | Compila y levanta todo |
| `docker compose down` | Detiene todo (conserva los datos) |
| `docker compose logs -f backend` | Muestra los logs del backend |
| `docker run --rm -v "${PWD}/backend:/app" -w /app maven:3.9-eclipse-temurin-17 mvn test` | Ejecuta las 140 pruebas del backend sin instalar Java ni Maven (desde la raíz del repo; el reporte de cobertura queda en `backend/target/site/jacoco/index.html`) |

## Desarrollo sin Docker (opcional)

Solo si quieres ejecutar el backend o el frontend fuera de Docker, por ejemplo para depurar o tener recarga automática del frontend. Necesitas **JDK 17+**, **Maven 3.9+** y **Node.js 20+** instalados. La BD sigue corriendo en Docker:

```bash
docker compose up -d postgres
```

| Comando | Dónde | Qué hace |
|---------|-------|----------|
| `mvn spring-boot:run` | `backend/` | Inicia la API (lee `.env` y `.env.local` de la raíz) |
| `mvn test` | `backend/` | Ejecuta las 140 pruebas unitarias y genera el reporte de cobertura en `target/site/jacoco/index.html` (70,4 % de líneas) |
| `npm install` y `npm run dev` | `frontend/` | Servidor de desarrollo con recarga en http://localhost:5173 |
| `npm run build` | `frontend/` | Chequea tipos y compila |
| `npm run lint` | `frontend/` | Revisa el código con ESLint |

Antes de levantar el backend o el frontend así, detén sus contenedores para liberar los puertos: `docker compose stop backend frontend`.
