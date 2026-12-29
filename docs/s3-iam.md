# PDF de apuntes en AWS S3 con IAM

Los **PDF de apuntes** se guardan en el bucket privado **`duoc-connect`**, región **`us-east-2` (Ohio)**. Las fotos de perfil y las imágenes del foro quedan en el disco del servidor (volumen de Docker). Sin S3 (`AWS_S3_ENABLED=false`), los PDF también se guardan en disco.

El bucket **nunca es público**: la descarga pasa por el backend (`GET /api/v1/apuntes/{id}/descargar`), que primero revisa la sesión. El backend accede a S3 con un **usuario IAM que solo puede leer, subir y borrar archivos en la carpeta `apuntes/`**, nada más de la cuenta.

```mermaid
flowchart LR
    N[Navegador] -- "sesión JWT" --> B[Backend]
    B -- "usuario IAM<br/>Put/Get/Delete en apuntes/*" --> S3[("Bucket privado<br/>duoc-connect")]
```

## 1. Crear el bucket

1. Consola de AWS → **S3** → **Crear bucket** (*Create bucket*).
2. **Región:** Ohio `us-east-2`, la misma de la instancia y de `AWS_REGION`.
3. **Tipo:** de uso general. **Nombre:** `duoc-connect` (los nombres son únicos en todo AWS; si usas otro, cámbialo también en `AWS_S3_BUCKET`).
4. **Propiedad de objetos:** ACL deshabilitadas (por defecto).
5. Deja marcado **Bloquear todo el acceso público** (*Block all public access*).
6. **Control de versiones:** deshabilitado (si no, cada cambio guarda copias y ocupa más espacio).
7. **Cifrado:** SSE-S3 (por defecto) → **Crear bucket**.

No hace falta crear la carpeta `apuntes/`: el backend la crea con el primer PDF.

## 2. Crear el usuario IAM con permisos mínimos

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

## 3. Configurar las claves

Las claves van **solo** en `.env.local` (ignorado por git), tanto en tu PC como en el servidor. El bucket y la región ya vienen en el `.env`:

```ini
AWS_S3_ENABLED=true
AWS_ACCESS_KEY_ID=<Access key ID del .csv>
AWS_SECRET_ACCESS_KEY=<Secret access key del .csv>
```

> **Nunca** pongas las claves en `.env` ni en otro archivo del repo: el repositorio es público y AWS bloquea automáticamente las claves que detecta en GitHub.

Para comprobarlo: `docker compose logs backend | grep S3` debe mostrar `S3: usando las claves...` y `PDF de apuntes en S3: bucket=duoc-connect`. Sube un apunte y verifícalo en la consola de S3, dentro de `apuntes/`.

## 4. Mantenerse sin costos sorpresa

- S3 cobra por espacio y por peticiones; con PDF de hasta 10 MB, el uso de este proyecto es de centavos o queda dentro de los créditos del plan gratuito. Revisa **Billing → Free Tier**.
- Crea una alerta: **Billing → Budgets → Create budget → Zero spend budget**. Te llega un correo si aparece cualquier cobro.
