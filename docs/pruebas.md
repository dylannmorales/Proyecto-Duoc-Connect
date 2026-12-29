# Pruebas y cobertura

## Resultado

Medido con JaCoCo (backend) y Vitest con V8 (frontend), sobre todo el código, incluidos los archivos que ninguna prueba toca.

| | Pruebas antes | Pruebas ahora | Líneas antes | Líneas ahora | Ramas antes | Ramas ahora |
|---|---|---|---|---|---|---|
| Backend | 140 | 231 | 64,3 % | 96,6 % | 51,1 % | 83,5 % |
| Frontend | 0 | 143 | 0 % | 95,2 % | 0 % | 90,0 % |

"Antes" es la rama `main` en el commit `71212c6`. Cada ejecución de GitHub Actions publica las cifras del momento en su resumen y guarda los reportes completos como artefactos.

La cobertura de líneas dice qué código se ejecutó durante las pruebas. La de ramas, qué caminos de cada decisión (`if`, validaciones, permisos) se recorrieron; es la más exigente de las dos.

## Qué se prueba

| Nivel | Herramientas | Qué comprueba |
|---|---|---|
| Unitarias del backend (165) | JUnit 5, Mockito | Una regla de negocio a la vez, con los repositorios reemplazados por *mocks* |
| Integración del backend (66) | Spring Boot Test, PostgreSQL 16, cliente STOMP | La petición HTTP completa: seguridad, validación, servicio, consultas SQL, migraciones de Flyway y borrados en cascada. El chat se prueba con conexiones WebSocket reales |
| Frontend (143) | Vitest, Testing Library | La aplicación completa como la usa una persona: rutas, sesión, formularios, permisos, mensajes de error. Solo se simula la red |

Las pruebas de integración están en `backend/src/test/java/cl/duoc/connect/integration/` y las del frontend junto al código que prueban, en archivos `*.test.ts(x)`.

## Cómo ejecutarlas

### Frontend

Desde `frontend/`, sin backend ni base de datos:

```bash
npm ci
npm test                 # todas las pruebas
npm run test:watch       # se repiten al guardar un archivo
npm run test:coverage    # reporte en coverage/index.html
```

### Backend

Desde `backend/`, `mvn test` ejecuta las unitarias y omite las de integración, que necesitan PostgreSQL. Por eso, sin base de datos la cobertura local es menor que la de GitHub Actions.

Para ejecutar todo, crea una base **solo para pruebas** e indica dónde está. No uses la de desarrollo: las pruebas guardan datos en ella.

```sql
CREATE DATABASE duoc_connect_test;
```

```bash
# Linux y macOS
export TEST_POSTGRES_URL=jdbc:postgresql://localhost:5432/duoc_connect_test
export TEST_POSTGRES_USER=duoc
export TEST_POSTGRES_PASSWORD=duoc_secret
mvn test
```

```powershell
# Windows (PowerShell)
$env:TEST_POSTGRES_URL = "jdbc:postgresql://localhost:5432/duoc_connect_test"
$env:TEST_POSTGRES_USER = "duoc"
$env:TEST_POSTGRES_PASSWORD = "duoc_secret"
mvn test
```

El reporte queda en `backend/target/site/jacoco/index.html`. Flyway crea las tablas en la primera ejecución.

## Por qué PostgreSQL y no H2

El proyecto usa tipos enumerados de PostgreSQL, `ON CONFLICT` y borrados en cascada definidos en las migraciones. H2 no los reproduce, así que una prueba podría pasar ahí y fallar en producción.
