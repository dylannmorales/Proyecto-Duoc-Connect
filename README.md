# Duoc Connect

[![CI](https://github.com/dylannmorales/Proyecto-Duoc-Connect/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/dylannmorales/Proyecto-Duoc-Connect/actions/workflows/ci.yml)

Plataforma web para que estudiantes de Duoc UC se organicen para estudiar: grupos con chat en tiempo real, banco de apuntes, foro académico y búsqueda de compañeros compatibles para proyectos.

**[Ver la demo en línea](https://duocconnect.duckdns.org)** · entra con `daniel@duocuc.cl` y contraseña `12345678` (cuenta de estudiante con datos de ejemplo)

![Recorrido por Duoc Connect: inicio de sesión, grupos, chat en tiempo real, compañeros recomendados y foro](docs/img/demo.gif)

## Qué se puede hacer

- **Grupos de estudio:** crear, unirse por código o invitación y conversar en un chat en tiempo real.
- **Banco de apuntes:** subir, buscar, descargar y valorar apuntes en PDF.
- **Foro:** preguntar, responder, votar y marcar la solución.
- **Compañeros:** recomendaciones ordenadas por compatibilidad de carrera, asignaturas, horarios y habilidades.
- **Administración:** gestión de usuarios y roles, y moderación del contenido.

| Chat en tiempo real | Compañeros por compatibilidad |
|---|---|
| ![Chat de un grupo de estudio](docs/img/chat.png) | ![Compañeros recomendados con su porcentaje de compatibilidad](docs/img/companeros.png) |

## Ejecutarlo en tu equipo

Solo necesitas Git y [Docker Desktop](https://www.docker.com/products/docker-desktop/) abierto.

```bash
git clone https://github.com/dylannmorales/Proyecto-Duoc-Connect.git
cd Proyecto-Duoc-Connect
docker compose up -d --build
```

Abre **http://localhost:5173** y entra con la misma cuenta de la demo. La primera vez tarda unos minutos, porque compila todo y carga los datos de ejemplo. La configuración, los comandos y los problemas comunes están en [docs/desarrollo.md](docs/desarrollo.md).

## Cómo está hecho

| Capa | Tecnología |
|------|------------|
| Frontend | React 18, TypeScript, Tailwind CSS, React Query, Vite |
| Backend | Java 17, Spring Boot 3.3, Spring Security con JWT, WebSocket (STOMP) |
| Datos | PostgreSQL 16 con migraciones Flyway; PDF en AWS S3 |
| Infraestructura | Docker Compose, Caddy con HTTPS automático, AWS Lightsail, GitHub Actions |

```mermaid
flowchart LR
    U[Navegador] -- "HTTPS" --> C[Caddy]
    subgraph L["AWS Lightsail · Docker"]
        C --> F["Frontend (nginx)"]
        F -- "API y WebSocket" --> B["Backend (Spring Boot)"]
        B --> D[(PostgreSQL)]
    end
    B -- "PDF de apuntes" --> S3[(S3 privado)]
```

## Decisiones técnicas

1. **El almacenamiento de archivos está detrás de una interfaz.** El backend habla con `FileStoragePort`, que tiene una implementación en disco y otra en S3. Así el proyecto corre en local sin cuenta de AWS y el servidor cambia a S3 con una variable.
2. **El bucket de S3 es privado y la descarga pasa por el backend.** Cada descarga exige una sesión válida, y el usuario IAM solo puede leer, subir y borrar en la carpeta `apuntes/`. El costo es que los archivos consumen ancho de banda del servidor.
3. **La base de datos está en tercera forma normal, con contadores guardados.** La carrera de un apunte se obtiene desde su asignatura, así no pueden contradecirse. Los votos, valoraciones y descargas sí se guardan calculados, para no contarlos en cada listado.

## Pruebas

| | Pruebas | Líneas cubiertas | Ramas cubiertas |
|---|---|---|---|
| Backend (JUnit 5, Mockito, PostgreSQL y WebSocket reales) | 206 | 96,6 % | 81,7 % |
| Frontend (Vitest y Testing Library) | 143 | 96,2 % | 91,3 % |

Cada push y pull request las ejecuta en GitHub Actions, junto con el lint, los tipos y el build, y publica la cobertura en el resumen de la pestaña *Actions*. Qué cubre cada nivel y cómo ejecutarlas está en [docs/pruebas.md](docs/pruebas.md).

## Equipo

Proyecto de título (Capstone) de Ingeniería en Informática, Duoc UC, sede Plaza Vespucio, 2026.

| Integrante | Rol |
|---|---|
| [Dylann Morales](https://github.com/dylannmorales) | Liderazgo del proyecto, infraestructura y QA |
| [Isaías Gatica](https://github.com/Isaias7Gatica) | Frontend |
| [Daniel Nieto](https://github.com/DNjolan) | Backend, base de datos y seguridad |

## Limitaciones conocidas

- Los correos de recuperación de contraseña e invitación todavía no se envían: se escriben en el log del backend. Falta implementar `EmailPort` con un servidor SMTP.
- El despliegue es manual, con un script en el servidor.

## Más documentación

| Documento | Contenido |
|-----------|-----------|
| [backend/README.md](backend/README.md) | Arquitectura, seguridad, algoritmo de compatibilidad y pruebas |
| [frontend/README.md](frontend/README.md) | Organización por funcionalidades, sesión, datos del servidor y sistema de diseño |
| [docs/desarrollo.md](docs/desarrollo.md) | Configuración, variables, datos de demostración y solución de problemas |
| [docs/api.md](docs/api.md) | Rutas del frontend, endpoints y WebSocket |
| [docs/modelo-datos.md](docs/modelo-datos.md) | Diagrama entidad-relación y normalización |
| [docs/despliegue-lightsail.md](docs/despliegue-lightsail.md) | Publicar y actualizar el sitio en AWS |
| [docs/s3-iam.md](docs/s3-iam.md) | Bucket de S3 y permisos mínimos de IAM |
| [docs/historias.md](docs/historias.md) | Sprints e historias de usuario |

Las carpetas `Fase 1/` y `Fase 2/` contienen las evidencias académicas del proyecto.
