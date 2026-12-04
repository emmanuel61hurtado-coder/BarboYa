# Publicar BarboYa

Con Coolify: un contenedor con la API (que también sirve la interfaz) y PostgreSQL.

> **Antes de usar datos y dinero reales** completa la [revisión legal](revision-legal.md) con un abogado y un contador. Publica primero en un subdominio de pruebas.

## 0. Si todavía está publicada la app anterior

La app anterior (FastAPI) se retiró del proyecto. **Hazlo en este orden:**

1. **Antes de subir los cambios (push)**, haz una copia de la base de datos anterior: `docker-compose.backend.yml` ahora contiene la app nueva y, al desplegar ese recurso, la anterior se reemplaza (su volumen `pgdata` no se borra).
2. **Haz una copia de su base de datos** (volumen `pgdata`). Contiene datos personales: guárdala protegida y define con tu abogado cuánto conservarla.
3. **Revisa si algún repartidor tiene saldo** en su bolsa prepago y devuélvelo. En la base anterior:

   ```sql
   SELECT u.full_name, u.phone, d.wallet_balance_cop
     FROM driver_profiles d JOIN users u ON u.id = d.user_id
    WHERE d.wallet_balance_cop > 0;
   ```

4. Publica la nueva como **otro recurso** (pasos siguientes) en un subdominio de pruebas y compruébala. No comparte datos con la anterior.
5. Avisa a las personas registradas: **las cuentas no pasan solas**, deben registrarse de nuevo.
6. Cuando todo funcione, apunta tu dominio a la nueva y **detén** la anterior. No borres su volumen hasta tener la copia comprobada.

El código anterior sigue en el historial de Git.

## 1. Antes de empezar

- Un servidor con Coolify y el repositorio conectado.
- Un subdominio apuntando al servidor, por ejemplo `pruebas.tudominio.co`.
- **HTTPS es obligatorio:** sin él no funcionan la sesión, la ubicación ni los avisos.
- Al menos 2 GB de memoria libre para construir la imagen.

## 2. Generar los secretos

Genera **tres valores distintos**. En Git Bash o Linux:

```bash
openssl rand -hex 32       # DB_PASSWORD
openssl rand -hex 32       # JWT_SECRET
openssl rand -base64 32    # FILES_KEY (debe ser base64 de 32 bytes)
```

En PowerShell, cada ejecución produce un valor válido para cualquiera de las tres:

```powershell
$b = New-Object byte[] 32
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
[Convert]::ToBase64String($b)
```

Guárdalos en un gestor de contraseñas. **Si pierdes `FILES_KEY`, no se pueden recuperar los documentos subidos y nadie con segundo factor podrá ingresar** salvo con un código de respaldo.

## 3. Crear el recurso en Coolify

1. **+ New** → **Application** → **Docker Compose**. Elige el repositorio y la rama `main`.
2. **Docker Compose Location:** `/docker-compose.yml` (o `/docker-compose.backend.yml`, que es una copia igual). **Base Directory:** `/`.
3. Pulsa **Load Compose File**: deben aparecer los servicios `db` y `app`.
4. En el servicio `app`, asigna el dominio con puerto interno **8081**.

## 4. Variables de entorno

| Variable | Obligatoria | Valor |
|---|---|---|
| `DB_PASSWORD` | Sí | Secreto generado |
| `JWT_SECRET` | Sí | Secreto generado (32 caracteres o más) |
| `FILES_KEY` | Sí | 32 bytes en base64 |
| `BOOTSTRAP_ADMIN_EMAIL` | Primer despliegue | Tu correo |
| `BOOTSTRAP_ADMIN_PHONE` | Primer despliegue | Un celular de 10 dígitos |
| `BOOTSTRAP_ADMIN_PASSWORD` | Primer despliegue | 12 caracteres o más, con letras y números |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `MAIL_FROM` | Recomendadas | Datos SMTP. Exige TLS (STARTTLS), normalmente puerto `587` |
| `REQUIRE_STAFF_MFA` | No (`true`) | El equipo debe activar el segundo factor antes de administrar |
| `WEB_PUSH_PUBLIC_KEY`, `WEB_PUSH_PRIVATE_KEY`, `WEB_PUSH_SUBJECT` | Para avisos con la app cerrada | Genéralas una vez con `node scripts/generar-claves-push.mjs`; el asunto es `mailto:` y tu correo de contacto |
| `APP_PUBLIC_URL` | Para correos del SOS | `https://` y tu dominio |
| `POLICE_STATION_NAME`, `POLICE_PHONES` | No | Por defecto la estación de Barbosa (`3153381330,3133698428`). **Llama para confirmarlos** |
| `DELIVERY_BASE_FEE_COP`, `DELIVERY_PER_KM_COP`, `DELIVERY_MAX_KM` | No | `3000`, `1000`, `8` |
| `MERCHANT_COMMISSION_BPS`, `COURIER_COMMISSION_BPS`, `DEBT_LIMIT_COP` | No | `1000` (10 %), `1000`, `50000` |
| `LEGAL_OPERATOR_NAME`, `_ID`, `_ADDRESS`, `_PHONE`, `_EMAIL` | Antes de usar datos reales | Quien opera; sin ellos los documentos muestran «PENDIENTE» |
| `LEGAL_REVIEWED` | No | `true` solo cuando un abogado apruebe los documentos; quita el aviso de borrador |

Sin las variables de correo la aplicación funciona, pero la verificación de correo y la recuperación de contraseña responden «no disponible».

## 5. Desplegar y comprobar

1. Pulsa **Deploy**. La primera construcción tarda varios minutos. La base de datos se crea sola.
2. Comprueba el despliegue desde tu computador (Git Bash):

   ```bash
   sh scripts/verificar-despliegue.sh https://pruebas.tudominio.co
   ```

   No crea ni modifica datos. Debe terminar con `Todo en orden`.
3. Ingresa con el superadministrador, **activa el segundo factor** en «Seguridad» con una aplicación de autenticación y guarda los códigos de respaldo.
4. **Borra `BOOTSTRAP_ADMIN_PASSWORD`** de Coolify y vuelve a desplegar.

## 6. Prueba con celulares reales

Usa datos inventados y, si puedes, tres celulares.

- [ ] Registrar un restaurante, un domiciliario y un cliente.
- [ ] El comercio completa sus datos, marca su ubicación **estando en el local** y crea productos.
- [ ] El domiciliario sube imágenes de prueba; el administrador las revisa y aprueba ambas cuentas.
- [ ] El comercio empieza a recibir pedidos y el domiciliario se conecta.
- [ ] El cliente busca comercios ordenados por cercanía y por precio.
- [ ] El cliente pide con domiciliario usando su ubicación y revisa la tarifa.
- [ ] Recorrer la entrega: oferta, recogida con código, foto, PIN.
- [ ] Anotar la distancia real recorrida y compararla con la calculada (línea recta).
- [ ] Bloquear la pantalla del domiciliario y anotar cuánto tarda en dejar de verse su posición.
- [ ] Revisar las comisiones del comercio y del domiciliario, y registrar un pago de prueba.
- [ ] Dejar un pedido sin responder 15 minutos y confirmar que se cancela solo.
- [ ] Abrir un caso desde un pedido, responderlo y resolverlo como administrador.
- [ ] Registrar una entrega fallida y revisar el caso que se abre solo.
- [ ] Calificar una entrega y ocultar la opinión desde la administración.
- [ ] Subir fotos de productos **tomadas con el celular** (verticales y horizontales) y revisar que se vean derechas.
- [ ] Definir un horario y comprobar que fuera de él no se puede pedir.
- [ ] Guardar una dirección estando en casa y usarla en otro pedido.
- [ ] Revisar los documentos legales, registrarse aceptándolos y eliminar una cuenta de prueba.
- [ ] Dejar vencer el plazo de entrega de un pedido y cancelarlo desde el cliente.
- [ ] Como domiciliario, revisar «Actividad» después de varias entregas y comparar los tiempos con los reales.
- [ ] Activar el segundo factor con una aplicación real (Google o Microsoft Authenticator) y volver a ingresar.
- [ ] Instalar la web en la pantalla de inicio (Android y iPhone) y revisar el icono y el nombre.
- [ ] Activar los avisos en cada celular (requiere las claves `WEB_PUSH_*`), cerrar la app y comprobar que llegan.
- [ ] Pedir una devolución, aceptarla, registrar el reintegro y confirmarlo; revisar el abono en «Comisiones».
- [ ] Conversar por el chat de un pedido entre dos celulares y revisar que la respuesta aparezca sola.
- [ ] Pedir en dos comercios desde el carrito.
- [ ] Llamar a los teléfonos de policía que muestra el SOS (sin activar una emergencia falsa) y confirmar que son correctos.
- [ ] SOS entre dos celulares: agregar un contacto, activar, enviar por WhatsApp y por SMS, caminar y ver que la posición se mueve.
- [ ] Con el SOS activo, apagar la pantalla y cambiar de app: anotar cuánto tarda en dejar de actualizarse.
- [ ] Programar un pedido con el comercio cerrado y revisar que la hora se vea igual en los tres celulares.
- [ ] Comparar «Reportes» del comercio con los pedidos entregados ese día.

## 7. Problemas frecuentes

| Síntoma | Causa probable |
|---|---|
| `app` no arranca | Falta `JWT_SECRET` o `FILES_KEY`, o no tienen el formato pedido. Revisa los registros |
| El ingreso responde 403 | El dominio que ve la aplicación no coincide con el de la barra del navegador. Corre el comprobador |
| La administración pide el segundo factor | Es lo esperado: actívalo en «Seguridad» |
| No pide permiso de ubicación | El sitio no está en HTTPS |
| El mapa sale en blanco | El celular no alcanza `tile.openstreetmap.org` |
| No llegan correos | Datos SMTP incorrectos o el proveedor no admite STARTTLS |

## 8. Copias de seguridad y límites

- Respalda juntos los volúmenes `datos_db` y `datos_archivos`, y guarda `FILES_KEY` aparte.
- Ejecuta **una sola instancia** de `app`: los avisos en vivo y el límite de intentos viven en memoria.
- Para actualizar, vuelve a desplegar: las migraciones se aplican al arrancar.
- El mapa usa las teselas públicas de OpenStreetMap, aptas solo para poco tráfico.
- La blockchain queda apagada: solo funciona con una red local de pruebas.
