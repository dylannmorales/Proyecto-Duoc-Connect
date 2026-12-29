# Despliegue en AWS Lightsail (un solo servidor)

Esta guía publica **todo Duoc Connect en una sola máquina** de Amazon Lightsail usando el mismo `docker compose` del proyecto, más **Caddy** para el HTTPS automático. El resultado queda en `https://tu-dominio`.

```mermaid
flowchart LR
    U[Navegador] -- "HTTPS 443" --> C["Caddy<br/>certificado automático"]
    subgraph L["Instancia Lightsail (Docker)"]
        C --> F["frontend (nginx)<br/>SPA + proxy"]
        F -- "/api, /uploads, /ws" --> B["backend<br/>Spring Boot (perfil prod)"]
        B --> D[(PostgreSQL)]
    end
    B -- "PDF de apuntes" --> S3[(S3: duoc-connect)]
```

Solo Caddy publica puertos (80 y 443). La base de datos y el backend **no son accesibles desde internet**.

| Archivo | Para qué |
|---------|----------|
| `docker-compose.prod.yml` | Agrega Caddy, cierra los puertos de BD/backend/frontend y activa el perfil `prod` |
| `deploy/Caddyfile` | HTTPS con Let's Encrypt y cabeceras de seguridad |
| `deploy/env.local.example` | Plantilla de `.env.local` con los valores del servidor |
| `deploy/deploy.sh` | Revisa la configuración, hace `git pull` y levanta todo |

---

## 1. Crear la instancia

1. Entra a la consola de AWS → busca **Lightsail** → **Create instance**.
2. **Región:** `Ohio (us-east-2)`, la misma del bucket S3.
3. **Plataforma:** Linux/Unix → **Blueprint:** *OS Only* → **Ubuntu 24.04 LTS**.
4. **Plan:** el de **US$12/mes (2 GB de RAM, 2 vCPU)** con IPv4. Spring Boot, PostgreSQL y la compilación necesitan al menos 2 GB. Lightsail da **3 meses gratis** en este plan (una instancia por cuenta).
5. **Nombre:** `duoc-connect` → **Create instance**.

**Opcional.** En **Advanced settings → Add launch script** pega este script: instala Docker y 2 GB de memoria *swap* en el primer arranque, y te ahorra hacerlo a mano.

```bash
#!/bin/bash
curl -fsSL https://get.docker.com | sh
usermod -aG docker ubuntu
fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
echo '/swapfile none swap sw 0 0' >> /etc/fstab
```

## 2. IP estática

1. En Lightsail: **Networking** → **Create static IP**.
2. Elige la región Ohio y adjúntala a `duoc-connect`. Mientras esté adjunta no tiene costo.
3. Anota la IP (por ejemplo `3.140.25.10`).

## 3. Firewall

En la instancia → pestaña **Networking** → **IPv4 Firewall**, deja solo:

| Aplicación | Protocolo | Puerto | Restringir a |
|------------|-----------|--------|--------------|
| SSH | TCP | 22 | Tu IP (opción *Restrict to IP address*) |
| HTTP | TCP | 80 | Cualquiera (Let's Encrypt lo necesita) |
| HTTPS | TCP | 443 | Cualquiera |
| Custom | UDP | 443 | Cualquiera (opcional, HTTP/3) |

**No abras** 5432, 8080 ni 5173.

## 4. Dominio

Let's Encrypt necesita un nombre de dominio que apunte a la IP estática.

- **Gratis:** en [duckdns.org](https://www.duckdns.org) inicia sesión, crea un subdominio (por ejemplo `duocconnect`) y en *current ip* pon la IP estática. Quedará `duocconnect.duckdns.org`.
  - Si `duckdns.org` no abre, puede que tu red no resuelva sus dominios. Activa el DNS seguro del navegador (*Usar DNS seguro → Cloudflare*) o usa los datos del celular. Alternativa sin cuenta: `sslip.io`, con la IP escrita con guiones (`3-22-8-101.sslip.io`).
- **Dominio propio:** crea un registro **A** que apunte a la IP estática.

Comprueba desde tu PC que ya resuelve (puede tardar unos minutos):

```powershell
nslookup duocconnect.duckdns.org
```

## 5. Preparar el servidor

Conéctate con el botón **Connect using SSH** de la consola de Lightsail. Se abre una terminal en el navegador, sin contraseña: Lightsail usa la llave SSH por defecto.

> Si al crear la instancia pegaste el *launch script* del [paso 1](#1-crear-la-instancia), Docker y el *swap* ya están instalados: compruébalo con `docker --version && free -h` y salta al paso 6.

Instala Docker (script oficial) y deja a tu usuario usarlo:

```bash
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker $USER
```

Agrega 2 GB de memoria *swap*, para que la compilación no se quede sin memoria:

```bash
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

**Cierra la terminal y vuelve a conectarte** para que el permiso de Docker se aplique. Luego verifica:

```bash
docker compose version
```

## 6. Descargar el proyecto y configurarlo

```bash
git clone https://github.com/dylannmorales/Proyecto-Duoc-Connect.git
cd Proyecto-Duoc-Connect
cp deploy/env.local.example .env.local
chmod 600 .env.local
```

Genera dos secretos distintos (ejecuta el comando dos veces y copia cada resultado):

```bash
openssl rand -base64 48
```

> También puedes preparar `.env.local` en tu PC y [enviarlo con `scp`](#enviar-envlocal-desde-tu-pc), sin copiar las claves a mano.

Edita el archivo:

```bash
nano .env.local
```

| Variable | Valor |
|----------|-------|
| `DOMAIN` | `duocconnect.duckdns.org` (sin `https://`) |
| `CORS_ALLOWED_ORIGINS` y `FRONTEND_URL` | `https://duocconnect.duckdns.org` |
| `JWT_SECRET` | Primer secreto generado |
| `POSTGRES_PASSWORD` | Segundo secreto generado |
| `ADMIN_PASSWORD` | Viene en `12345678`. Con `DEMO_DATA_ENABLED=true` el administrador siempre queda con esa contraseña; para una instalación real, desactiva la demo y pon una propia |
| `AWS_ACCESS_KEY_ID` / `AWS_SECRET_ACCESS_KEY` | Claves del usuario IAM del bucket |

Guarda con `Ctrl+O`, `Enter` y sal con `Ctrl+X`.

> El `.env` del repo es público. Todo lo secreto va **solo** en `.env.local`, que nunca se sube a git.

### Enviar `.env.local` desde tu PC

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
   scp -i "$env:USERPROFILE\Downloads\LightsailDefaultKey-us-east-2.pem" "$env:USERPROFILE\duoc-connect-servidor.env" ubuntu@<ip-estatica>:~/Proyecto-Duoc-Connect/.env.local
   ```

5. En el servidor: `chmod 600 ~/Proyecto-Duoc-Connect/.env.local`. Cuando todo funcione, borra la copia de tu PC.

## 7. Desplegar

```bash
./deploy/deploy.sh
```

La primera vez tarda entre 5 y 10 minutos (descarga imágenes y compila el backend y el frontend). Al final muestra los contenedores y la URL.

Abre `https://duocconnect.duckdns.org`. Caddy obtiene el certificado en el primer acceso (unos segundos). Inicia sesión con `ADMIN_EMAIL` y `ADMIN_PASSWORD`.

Si dejaste `DEMO_DATA_ENABLED=true`, el administrador es `admin@duocuc.cl` y también puedes entrar con `daniel@duocuc.cl`, `isaias@duocuc.cl` o `dylan@duocuc.cl`, todos con contraseña `12345678`. Los tres estudiantes ya tienen grupos con chat, preguntas en el foro y perfil de compañero.

## 8. Actualizar después de cambios

Sube los cambios a GitHub desde tu equipo y en el servidor ejecuta:

```bash
cd ~/Proyecto-Duoc-Connect && ./deploy/deploy.sh
```

El script hace `git pull`, recompila solo lo que cambió y reinicia los contenedores. Los datos se conservan.

## 9. Comandos útiles en el servidor

Para no escribir todos los archivos cada vez, agrega este atajo:

```bash
echo 'alias dc="docker compose --env-file .env --env-file .env.local -f docker-compose.yml -f docker-compose.prod.yml"' >> ~/.bashrc && source ~/.bashrc
```

| Comando | Qué hace |
|---------|----------|
| `dc ps` | Estado de los contenedores |
| `dc logs -f backend` | Logs del backend en vivo (`Ctrl+C` para salir) |
| `dc logs caddy` | Logs del certificado HTTPS |
| `dc restart backend` | Reinicia solo el backend |
| `dc down` | Detiene todo (los datos se conservan) |
| `free -h` | Memoria disponible |

## 10. Respaldos

- **Instantáneas de Lightsail:** en la instancia → **Snapshots** → activa *Automatic snapshots*. Guarda una copia diaria del disco completo (cuesta unos centavos por GB al mes).
- **Copia manual de la base de datos:**

  ```bash
  docker exec duoc-connect-db pg_dump -U duoc duoc_connect | gzip > respaldo-$(date +%F).sql.gz
  ```

Los PDF de apuntes ya están en S3. Las fotos de perfil y las imágenes del foro quedan en el disco de la instancia, cubiertas por las instantáneas.

## 11. Costos aproximados

| Recurso | Costo |
|---------|-------|
| Instancia de 2 GB | US$12/mes (los 3 primeros meses gratis) |
| IP estática | Gratis mientras esté adjunta |
| Transferencia | Incluida en el plan (3 TB/mes) |
| Dominio DuckDNS | Gratis |
| S3 | Dentro del plan gratuito de AWS para este volumen |
| Instantáneas automáticas | Centavos al mes |

## 12. Problemas comunes

| Síntoma | Causa probable | Solución |
|---------|----------------|----------|
| El navegador no conecta o el certificado falla | El dominio no apunta a la IP, o el puerto 80/443 está cerrado | Revisa `nslookup` y el firewall; mira `dc logs caddy` |
| `502 Bad Gateway` al principio | El backend todavía está arrancando | Espera 1 minuto; revisa `dc logs backend` |
| El backend se reinicia solo | Falta memoria | Revisa `free -h`; confirma que el *swap* está activo |
| `deploy.sh` dice "Completa X en .env.local" | Falta una variable o sigue con `CAMBIAR` | Edita `.env.local` |
| No puedo iniciar sesión como administrador | Sin modo demo, `ADMIN_PASSWORD` se usa solo al **crear** el admin la primera vez | Con `DEMO_DATA_ENABLED=true` es siempre `12345678`; si no, usa la del primer despliegue |
| Cambié `POSTGRES_PASSWORD` y el backend no conecta | PostgreSQL solo toma la contraseña al **crear** la base | Vuelve al valor original (o recrea la base, perdiendo los datos) |
| El chat no muestra "En vivo" | `CORS_ALLOWED_ORIGINS` no coincide con la URL | Debe ser exactamente `https://tu-dominio` |
