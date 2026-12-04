# BarboYa API (Spring Boot)

Backend de BarboYa en Java 21 y Spring Boot 3.3. Sirve la API y, publicado, también la interfaz de `../frontend`. Cubre pedidos y domicilios con pago en efectivo; **no hay transporte de pasajeros** ni pagos en línea.

## Arrancar en desarrollo

Requisitos: JDK 21, Maven y PostgreSQL 16.

```bash
# Una sola vez: usuario y base propios
psql -U postgres -c "CREATE ROLE barboya LOGIN PASSWORD 'elige-una-clave'"
psql -U postgres -c "CREATE DATABASE barboya_core OWNER barboya"

export SPRING_PROFILES_ACTIVE=dev
export DB_PASSWORD='elige-una-clave'
mvn spring-boot:run
```

- API: `http://localhost:8081`
- Documentación interactiva (solo perfil `dev`): `http://localhost:8081/swagger-ui.html`
- Salud: `http://localhost:8081/actuator/health`

Flyway crea las tablas al arrancar. En PowerShell las variables se definen con `$env:DB_PASSWORD = '...'`.

## Interfaz

Con la API en marcha (perfil `dev`), en otra terminal (requiere Node 20 o superior):

```bash
cd ../frontend
npm ci
npm run dev           # http://localhost:3000
```

Vite reenvía `/api/v1` a `http://localhost:8081` (otro destino: variable `BARBOYA_API_V1`). Incluye registro, ingreso, recuperación de contraseña, seguridad de la cuenta y administración.

- Para entrar a la administración, arranca la API la primera vez con las variables `BOOTSTRAP_ADMIN_*`.
- Para los códigos por correo, configura las variables SMTP.
- `npm run build` compila la interfaz en `dist-v1/`. La propia API la sirve si `SPRING_WEB_RESOURCES_STATIC_LOCATIONS=file:/ruta/dist-v1/`.
- Una pantalla nueva debe añadirse también en `web/SpaRoutes.java`, y un recurso externo nuevo, en la política de contenido de `SecurityConfig`.

## Publicar

`Dockerfile` y `../docker-compose.yml` empaquetan API e interfaz. Guía: [docs/despliegue.md](../docs/despliegue.md).

## Pruebas

```bash
mvn test
```

En `frontend/`: `npm test`.

Levantan un PostgreSQL 16 propio y temporal; no necesitan Docker ni tocan tu base. La primera ejecución descarga sus binarios.

## Variables de entorno

| Variable | Obligatoria | Uso |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Sí | `dev` o `prod` |
| `DB_URL` | En `prod` | Por defecto `jdbc:postgresql://localhost:5432/barboya_core` |
| `DB_USER` / `DB_PASSWORD` | Sí (`DB_USER` por defecto `barboya` fuera de `prod`) | Credenciales de PostgreSQL |
| `JWT_SECRET` | Sí, salvo en `dev` | 32 caracteres o más. En `dev`, si falta, se genera uno temporal |
| `CORS_ORIGINS` | Si el frontend usa otro dominio | Lista separada por comas; no admite `*` |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `MAIL_FROM` | Para correo | Sin ellas, verificación y recuperación responden `503` |
| `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PHONE`, `BOOTSTRAP_ADMIN_PASSWORD` | Primer arranque | Crea el primer superadministrador (clave de 12+ caracteres). Elimina la clave después |
| `FILES_KEY` | Sí, salvo en `dev` | 32 bytes en base64 (`openssl rand -base64 32`). Cifra los documentos |
| `FILES_DIRECTORY` | Recomendada en `prod` | Carpeta privada y persistente. Por defecto `./data/files` |
| `DELIVERY_BASE_FEE_COP`, `DELIVERY_PER_KM_COP`, `DELIVERY_MAX_KM` | No | Tarifa del domiciliario: `3000`, `1000` y `8` |
| `MERCHANT_COMMISSION_BPS`, `COURIER_COMMISSION_BPS` | No | Comisiones en puntos básicos (`1000` = 10 %) |
| `DEBT_LIMIT_COP` | No | Tope de comisiones sin pagar: `50000` |
| `ORDER_ACCEPT_TIMEOUT` | No | Plazo del comercio para responder un pedido: `15m` |
| `LEGAL_OPERATOR_NAME`, `_ID`, `_ADDRESS`, `_PHONE`, `_EMAIL` | Antes de operar | Responsable que muestran los documentos legales |
| `LEGAL_REVIEWED` | No | `true` cuando un abogado apruebe los documentos |
| `ENABLE_PHARMACY` | No (`false`) | Apagado por la revisión legal |
| `REQUIRE_STAFF_MFA` | No (`false`); recomendada en `prod` | El equipo no administra hasta activar el segundo factor |
| `WEB_PUSH_PUBLIC_KEY`, `WEB_PUSH_PRIVATE_KEY`, `WEB_PUSH_SUBJECT` | Para avisos con la app cerrada | Se generan con `node scripts/generar-claves-push.mjs`; el asunto es un `mailto:` de contacto |
| `APP_PUBLIC_URL` | Para correos SOS | Dirección `https://` de la aplicación |
| `POLICE_STATION_NAME`, `POLICE_PHONES` | No | Estación que muestra el botón SOS; por defecto la de Barbosa |
| `BLOCKCHAIN_ENABLED` y las demás `BLOCKCHAIN_*` | No (`false`) | Constancias en una red local; ver [contratos](../contracts/README.md) |
| `PORT` | No | `8081` |

## Rutas

Base: `/api/v1`. Los errores usan `application/problem+json` con un campo `code`.

| Método y ruta | Acceso |
|---|---|
| `POST /auth/register`, `/auth/login`, `/auth/refresh`, `/auth/logout` | Público |
| `POST /auth/password/forgot`, `/auth/password/reset` | Público |
| `POST /auth/email/verification`, `/auth/email/verify` | Sesión |
| `GET /auth/sessions`, `DELETE /auth/sessions`, `DELETE /auth/sessions/{id}` | Sesión propia |
| `GET /auth/history` | Sesión propia |
| `GET /auth/mfa`, `POST /auth/mfa/{setup,enable,disable,recovery-codes}` | Sesión propia |
| `POST /admin/users/{id}/mfa/reset` | `SUPERADMIN` |
| `GET /users/me` | Sesión |
| `GET /admin/users`, `GET /admin/audit`, `PATCH /admin/users/{id}/status` | `ADMIN`, `SUPERADMIN` |
| `GET /admin/users/{id}/business` | `ADMIN`, `SUPERADMIN` |
| `POST /admin/staff` | `SUPERADMIN` |
| `GET`, `PUT /courier/profile` | `COURIER` (propio) |
| `POST /courier/documents/{tipo}`, `DELETE /courier/documents/{id}`, `GET …/{id}/file` | `COURIER` (propios) |
| `GET /admin/users/{id}/courier`, `GET /admin/documents/{id}/file`, `POST /admin/documents/{id}/review` | `ADMIN`, `SUPERADMIN` |
| `GET /catalog/businesses?q&category&maxPrice&sort&lat&lng`, `GET /catalog/businesses/{id}` | Sesión |
| `GET`, `PUT /merchant/business`, `PATCH /merchant/business/accepting` | `RESTAURANT`, `STORE` (propio) |
| `GET`, `POST /merchant/products`, `PUT`, `DELETE /merchant/products/{id}` | `RESTAURANT`, `STORE` (propios) |
| `GET /merchant/orders`, `POST /merchant/orders/{id}/{accept,reject,ready,dispatch,deliver,cancel}` | `RESTAURANT`, `STORE` (propios) |
| `POST`, `GET /orders`, `GET /orders/{id}`, `POST /orders/{id}/{cancel,new-pin}` | `CUSTOMER` (propios) |
| `GET /catalog/businesses/{id}/delivery-quote?lat&lng` | Sesión |
| `GET`, `PUT /courier/presence`, `GET /courier/offers`, `POST /courier/offers/{id}/accept` | `COURIER` |
| `GET /courier/delivery`, `POST /courier/delivery/{id}/{release,pickup,evidence,deliver,fail}` | `COURIER` (propia) |
| `GET /courier/history`, `GET /courier/earnings` | `COURIER` (propios) |
| `POST /merchant/orders/{id}/unassign` | `RESTAURANT`, `STORE` (propios) |
| `GET /finance/statement` | `RESTAURANT`, `STORE`, `COURIER` (propio) |
| `GET /admin/finance/summary`, `GET /admin/finance/accounts/{id}`, `POST …/payments` | `ADMIN`, `SUPERADMIN` |
| `POST /admin/finance/accounts/{id}/adjustments`, `POST /admin/finance/entries/{id}/reversal` | `SUPERADMIN` |
| `GET …/orders/{id}/evidence` (también bajo `/merchant` y `/courier/delivery`) | Participantes del pedido |

| `GET`, `POST /support/tickets`, `GET …/{id}`, `POST …/{id}/messages` | Sesión (casos propios) |
| `GET /admin/support/tickets`, `GET …/{id}`, `POST …/{id}/{messages,resolve}` | `ADMIN`, `SUPERADMIN` |
| `GET /admin/orders`, `GET /admin/orders/{id}`, `POST /admin/orders/{id}/close` | `ADMIN`, `SUPERADMIN` |
| `GET`, `POST /orders/{id}/ratings` | `CUSTOMER` (propios) |
| `GET /ratings/businesses?ids=…`, `GET /ratings/businesses/{id}` | Sesión |
| `GET /ratings/me` | `RESTAURANT`, `STORE`, `COURIER` (propias) |
| `GET /admin/ratings`, `POST /admin/ratings/{id}/{hide,restore}` | `ADMIN`, `SUPERADMIN` |
| `PUT /merchant/business/hours` | `RESTAURANT`, `STORE` (propio) |
| `POST`, `DELETE /merchant/products/{id}/photo` | `RESTAURANT`, `STORE` (propios) |
| `GET /photos/{clave}` | Público (solo fotos de productos) |
| `GET`, `POST /addresses`, `PUT`, `DELETE /addresses/{id}` | `CUSTOMER` (propias) |
| `GET /legal`, `GET /legal/documents/{terminos,privacidad}` | Público |
| `GET /legal/pending`, `POST /legal/acceptances` | Sesión |
| `POST /account/delete` | Sesión (propia, con contraseña) |
| `GET /courier/rules`, `GET /courier/service-report?month=AAAA-MM` | `COURIER` (propio) |
| `GET /admin/couriers/activity?year&quarter` | `ADMIN`, `SUPERADMIN` |
| `GET /chat/unread`, `GET`, `POST /chat/orders/{id}`, `POST /chat/orders/{id}/read` | Participantes del pedido |
| `GET /admin/orders/{id}/messages` | `ADMIN`, `SUPERADMIN` (auditado) |
| `GET /notifications`, `POST /notifications/read`, `GET`, `PUT`, `DELETE /notifications/push` | Sesión (propios) |
| `GET`, `POST /orders/{id}/returns`, `POST /returns/{id}/{cancel,confirm,dispute}` | `CUSTOMER` (propias) |
| `GET /merchant/returns`, `POST /merchant/returns/{id}/{accept,reject,refund}` | `RESTAURANT`, `STORE` (propias) |
| `POST /orders/batch` | `CUSTOMER` |
| `GET /safety/numbers`, `GET`, `POST /safety/contacts`, `DELETE /safety/contacts/{id}` | Sesión (propios) |
| `GET`, `POST /safety/alert`, `PUT /safety/alert/location`, `POST /safety/alert/end` | Sesión (propia) |
| `GET /sos/shared`, `POST /sos/shared/{acknowledge,attended}` | Quien tenga el enlace (encabezado `X-Sos-Token`) |
| `GET /admin/sos`, `GET /admin/sos/count`, `POST /admin/sos/{id}/attend` | `ADMIN`, `SUPERADMIN` |
| `GET`, `PUT /admin/pricing` | `ADMIN`, `SUPERADMIN` |
| `GET /merchant/reports?from&to` | `RESTAURANT`, `STORE` (propio) |
| `GET /admin/reports?from&to` | `ADMIN`, `SUPERADMIN` |
| `GET /admin/blockchain`, `POST /admin/blockchain/{id}/retry` | `ADMIN`, `SUPERADMIN` |

Toda ruta no declarada queda cerrada.

## Pedidos

```
PLACED ──aceptar──▶ PREPARING ──▶ READY ──enviar──▶ OUT_FOR_DELIVERY ──PIN──▶ DELIVERED
  │ rechazar → REJECTED                └──────── PIN (recoge en el local) ──▶ DELIVERED
  │ cancela el cliente → CANCELLED     El comercio puede cancelar desde PREPARING, con motivo
```

- Los precios los calcula el servidor. El cliente envía `expectedTotalCop`; si no coincide responde `PRICE_CHANGED`.
- `POST /orders` exige el encabezado `Idempotency-Key`: repetirlo devuelve el mismo pedido.
- Las existencias se reservan al pedir y se devuelven al rechazar o cancelar.
- Si el comercio no responde en el plazo (`respondBy`), el pedido se **cancela solo** y vuelven las existencias. Una tarea lo revisa cada 30 segundos.
- El **PIN de 4 dígitos** solo lo ve el cliente y es la única forma de marcar la entrega. Tras 5 fallos se bloquea hasta que el cliente genere otro.
- Pago: **solo en efectivo**. La plataforma todavía no cobra comisión.
- Entrega: con personal del comercio o recogiendo en el local.

### Pedidos programados

- El comercio decide si los recibe. El cliente elige día y hora en hora de Colombia: con al menos la anticipación del plazo máximo del comercio (60 minutos si no lo tiene), máximo 7 días y dentro del horario de atención.
- Se puede programar con el comercio cerrado. El plazo para responder y la oferta a domiciliarios se calculan según la hora elegida.

## Reportes

- Comercio: ventas por día, comisión, neto, rechazados, cancelados, fallidos y productos más vendidos.
- Equipo: ventas, comercios y domiciliarios con actividad, cuentas nuevas, pedidos por estado y casos abiertos o vencidos.
- Periodos de hasta 92 días, en hora de Colombia. Son cifras de la plataforma, no contabilidad ni declaración de impuestos.

## Blockchain

Apagada por defecto. Al activarla, cada entrega y calificación queda como un resumen con sal en los contratos de una **red local de pruebas**; nada de dinero pasa por ella. Detalles y variables en [contratos](../contracts/README.md).

## Segundo factor

- Opcional para todos, con una aplicación de autenticación (TOTP, RFC 6238). Se activa en **Seguridad** con la contraseña, escaneando un QR que dibuja el navegador.
- `POST /auth/login` responde `MFA_REQUIRED` hasta recibir `code`. Cada código sirve una vez; los fallos cuentan para el bloqueo de la cuenta aunque la contraseña sea correcta.
- Diez códigos de respaldo de un solo uso; solo se guarda su huella. El secreto se guarda cifrado con `FILES_KEY`: **si cambia esa clave, nadie con segundo factor podrá ingresar** salvo con un código de respaldo.
- Cambiar la contraseña no lo desactiva. Si se pierden teléfono y códigos, un superadministrador lo restablece (con motivo, auditado y avisado por correo). Con un solo superadministrador no hay quien restablezca el suyo: guarda sus códigos.
- No hay códigos por SMS (requieren un proveedor).

## Chat del pedido

- Conversaciones de a dos entre cliente, comercio y domiciliario asignado. Cada quien ve solo lo que envió o recibió: un domiciliario nuevo no lee lo escrito al anterior.
- Solo texto (500 caracteres, 20 mensajes cada 5 minutos). Abierto mientras el pedido está en curso y 2 horas después de entregado; si se rechaza o cancela, se cierra.
- Los mensajes no se pueden editar ni borrar. El equipo solo los lee a pedido, y cada consulta queda en la auditoría. El borrador de la política de datos ya lo informa; **falta fijar cuánto se conservan.**
- Sin adjuntos, sin moderación automática y sin cifrado de extremo a extremo.

## Avisos

- **Dentro de la app:** bandeja «Avisos» con contador, actualizada en vivo, para pedidos (nuevo, aceptado, listo, en camino, entregado, cancelado), domiciliario asignado, pedidos disponibles, mensajes y soporte. Un aviso nuevo del mismo asunto reemplaza al no leído. Se borran a los 30 días.
- **Con la app cerrada:** Web Push, activado por cada persona en cada dispositivo. Requiere HTTPS (o `localhost`) y las claves VAPID; no necesita cuentas ni pagos a terceros. Los textos no llevan nombres, direcciones ni mensajes. Se deja de enviar al cerrar la sesión.
- El contenido va cifrado (RFC 8291), implementado con el JDK y comprobado contra el ejemplo de la norma. El servidor solo llama a los servicios de Google, Mozilla, Apple y Microsoft.
- **No probado en dispositivos reales.** En iPhone el navegador solo lo permite si la web está instalada: «Compartir → Añadir a pantalla de inicio». La web ya trae manifiesto e iconos; no funciona sin conexión.
- Los pedidos programados no avisan a domiciliarios cuando llega su hora.

## Devoluciones

```
SOLICITADA ──aceptar──▶ ACEPTADA ──reintegro──▶ REGISTRADA ──cliente confirma──▶ TERMINADA
   │ rechazar → NO ACEPTADA            └ vencido el plazo, o «no lo recibí» → EN REVISIÓN (abre un caso)
   │                                     En revisión, el cliente aún puede confirmar que ya lo recibió
   └ cliente retira → RETIRADA
```

- Para pedidos entregados, hasta 7 días hábiles (la ley da 5 para el retracto; el margen cubre festivos). Motivos: retracto, dañado, producto equivocado o faltante. **Restaurantes y panaderías no admiten retracto** (perecederos).
- **El dinero va directo del comercio al cliente**; BarboYa solo registra. El comercio responde en máximo 15 días hábiles y el reintegro vence a los 15 días calendario; los plazos se muestran pero no hay sanción automática.
- Devolver todo el pedido incluye el domicilio.
- La comisión sobre los productos devueltos se abona **solo cuando el cliente confirma**, con un asiento nuevo; si ya estaba pagada queda saldo a favor. El resumen de administración la descuenta; los reportes del comercio no.
- Las existencias no se reponen solas. Las categorías perecederas se deducen del tipo de comercio: **un abogado debe revisar las excepciones por producto.**

## Tarifas dinámicas

- Sobre la tarifa por distancia del domiciliario de BarboYa: recargo **nocturno** (horas de Colombia), por **alta demanda** (más pedidos esperando que domiciliarios libres) y por **clima** (lo activa el equipo y se apaga solo). Cada uno hasta 50 %, en total máximo 60 %. **Todos empiezan en 0.**
- El comprador ve el detalle antes de confirmar; si la tarifa cambia entre tanto, el pedido responde `PRICE_CHANGED`. Un pedido programado se cobra según su hora y sin clima ni demanda.
- Los cambios quedan en la auditoría. El pedido guarda la tarifa cobrada, no el detalle de recargos. No afecta el domicilio propio del comercio.

## Varios comercios en una compra

- El carrito se conserva al pasar de un comercio a otro (en esa pestaña del navegador). En **Carrito** se piden de 2 a 4 comercios con una sola dirección: se crean **todos los pedidos o ninguno**.
- Cada pedido sigue por separado: su domicilio, PIN, pago en efectivo, plazo y reclamos. **No se unen en un solo recorrido** ni se descuenta el segundo domicilio.
- Allí no se pueden programar pedidos; un comercio cerrado se programa desde su página.

## Botón SOS

- Botón **SOS** en todas las pantallas: llamar al 123 o a la estación de policía, y activar una alerta.
- Hasta 3 contactos de confianza, con su consentimiento. La alerta crea un enlace firmado que muestra la ubicación en vivo **sin necesidad de cuenta**. La persona lo envía por WhatsApp o SMS desde su teléfono; si hay correo SMTP y `APP_PUBLIC_URL`, además se envía solo por correo.
- Termina cuando la persona la desactiva, un contacto o el equipo la marca como atendida, o a las 24 horas. Entonces el enlace deja de mostrar ubicación y teléfono. Solo se guarda la última posición, 30 días.
- El equipo la ve en **Alertas SOS** y recibe un aviso.
- **Límites:** no avisa a la policía; no envía SMS por sí sola; **la ubicación solo se actualiza con la app abierta y la pantalla encendida** (limitación del navegador); nadie garantiza que el equipo esté atento. No probado en celulares reales.
- Teléfonos por defecto: estación de Barbosa, Santander, según el [directorio de la Policía Nacional](https://www.policia.gov.co/directorio/barbosa) consultado el 1 de diciembre de 2026. **Llama para confirmarlos antes de publicar.**

## Fotos y horarios

- Fotos JPG o PNG de hasta 5 MB (la interfaz las reduce antes de subirlas). El servidor las vuelve a crear como JPEG de máximo 1000 píxeles, respetando la orientación y **sin metadatos** (tampoco la ubicación).
- Las fotos son **públicas** para quien tenga su dirección, que es aleatoria. Cambiar o quitar una elimina la anterior. No hay moderación de imágenes.
- Se guardan en la misma carpeta cifrada que los documentos; la ruta pública solo entrega fotos de productos.
- Horario en hora de Colombia: hasta dos turnos por día y pueden terminar después de medianoche. Fuera de horario el comercio aparece cerrado y no recibe pedidos (`OUTSIDE_HOURS`). Sin horario solo cuenta el interruptor. No hay festivos ni cierres por fecha.

## Búsqueda de comercios

- Por nombre del comercio o de un producto, categoría y **precio máximo**. Muestra el precio más bajo que coincide («Desde $…»), sin contar agotados.
- Orden: abiertos primero, **más cercanos** o **precio más bajo**. La ubicación se pide solo al elegir cercanía, se envía en la consulta y no se guarda. La distancia es en línea recta; los comercios sin punto en el mapa salen al final.
- No hay descuentos, cupones ni rebajas: cada producto tiene un solo precio.

## Direcciones guardadas

- Hasta 10 por cliente, con nombre único, indicaciones y punto en el mapa opcional. Solo su dueño las ve y puede borrarlas.
- El pedido copia la dirección: cambiarla o borrarla no altera pedidos anteriores.

## Obligaciones legales

Ver la [revisión legal](../docs/revision-legal.md); nada de esto reemplaza a un abogado.

- El registro exige mayoría de edad, aceptar los términos y autorizar los datos (casillas sin marcar). Queda prueba con versión, fecha, IP y navegador, que no se puede editar ni borrar.
- Los textos están en `src/main/resources/legal/` y son **borradores**. Al cambiar un texto hay que subir su versión en `LegalDocument`: la plataforma vuelve a pedir la aceptación.
- Un comercio debe registrar nombre o razón social, documento, dirección de notificaciones y correo para recibir pedidos; el comprador los ve.
- Cada pedido envía un acuse de recibo por correo (si el correo está configurado).
- Farmacias está apagado. No existe el transporte de pasajeros.
- **Plazo de entrega:** cada comercio promete un máximo (10 minutos a 30 días). Vencido, el cliente puede cancelar un pedido aceptado; si ya iba en camino con domiciliario, se abre un caso para resolver el dinero que este pagó.
- **Reclamos:** fecha límite de 15 días hábiles (10 para datos personales). Solo descuenta fines de semana, así que nunca cae después del plazo legal. La cola del equipo muestra primero lo que vence antes. No envía alertas.
- **Eliminar cuenta:** reemplaza los datos personales, borra direcciones, documentos y ubicación y cierra las sesiones. Conserva pedidos (con su dirección), comisiones, casos, auditoría, autorizaciones y los datos de comercios. No se permite con pedidos en curso o deuda. El texto libre ya escrito (casos, opiniones, mensajes) no se reescribe.
- Falta definir plazos de conservación y borrado automático.
- **Domiciliarios (Ley 2466):** el tiempo de servicio va desde que se toma un pedido hasta que deja de estar a cargo; el registro no se puede editar. Cada quien ve su reporte mensual y las reglas de asignación; el equipo, los activos por trimestre. **Un abogado debe confirmar que esa definición de «servicio efectivo» es la correcta.** No cubre afiliación, aportes ni registro ante MinTrabajo, y el reporte no se envía solo cada mes.
- Una suspensión se avisa por correo con su motivo. La persona suspendida no puede usar Soporte: pide revisión por el correo del responsable, que se atiende por fuera de la plataforma.

## Verificación de domiciliarios

| Vehículo | Documentos obligatorios |
|---|---|
| Bicicleta | Identidad y foto del rostro |
| Motocicleta o automóvil | Además, licencia de conducción y SOAT, con vencimiento |

La revisión técnico-mecánica se puede adjuntar y la valora quien revisa. **Un abogado debe confirmar esta lista y el texto de autorización antes de operar.**

- La cuenta solo se activa cuando cada documento obligatorio está aprobado y vigente.
- Cambiar los datos o un documento obligatorio devuelve la cuenta a revisión. Un documento que vence después de la aprobación **no** suspende la cuenta por sí solo: la asignación de pedidos deberá comprobarlo.
- La revisión es **humana**. No hay verificación facial automática ni prueba de vida (requieren un proveedor).
- Archivos: JPG, PNG o PDF de hasta 5 MB, validados por contenido. Las imágenes conservan sus metadatos originales.
- Se guardan cifrados (AES-256-GCM). Cada consulta del equipo queda auditada. La persona puede eliminarlos.
- **Si pierdes `FILES_KEY`, los archivos no se pueden recuperar.** Respáldala aparte de la carpeta y de la base.
- Falta definir el plazo de conservación y un almacén compatible con S3.

## Entregas con domiciliarios

```
El comercio acepta ──▶ un domiciliario lo toma ──▶ READY ──código de recogida──▶ OUT_FOR_DELIVERY ──PIN──▶ DELIVERED
                          (puede soltarlo antes de recoger)                          └─ no se pudo entregar → FAILED
```

- **Dinero:** el domiciliario paga los productos al comercio al recogerlos y cobra el total al cliente. Su ganancia es la tarifa. La plataforma no registra esos pagos ni cobra comisión todavía.
- **Tarifa:** base más valor por kilómetro, redondeado a $100. La distancia es **en línea recta**.
- **Quién ve pedidos:** cuenta activa, documentos vigentes, conectado, posición de menos de 2 minutos y comercio a 5 km o menos. En bicicleta, el recorrido total no pasa de 4 km. Un pedido a la vez.
- **Privacidad:** antes de tomar el pedido no se muestran datos del cliente; al terminar dejan de mostrarse. Solo se guarda la última posición y se borra al desconectarse.
- La web no comparte la ubicación en segundo plano: la pantalla debe seguir abierta.
- Una entrega `FAILED` abre sola un caso de soporte. El equipo puede cerrar un pedido atascado (ver Soporte).
- El dinero que el domiciliario ya pagó al comercio **se resuelve por fuera de la plataforma**.
- Los mapas usan las teselas públicas de OpenStreetMap, aptas para desarrollo y poco tráfico.

## Comisiones y libro contable

| Quién | Base | Por defecto |
|---|---|---|
| Comercio | Valor de los productos (no su domicilio propio) | 10 % |
| Domiciliario | Tarifa del domicilio | 10 % |

- La comisión se **fija al crear el pedido** y se **causa al entregarlo**. El cliente no paga nada adicional.
- Libro de **doble partida**: la base rechaza asientos descuadrados y no permite modificarlos ni borrarlos. Los errores se corrigen con una reversión.
- Cuentas: `RECEIVABLE` (deuda de cada participante), `COMMISSION_REVENUE`, `PLATFORM_FUNDS` y `WAIVED`.
- Los pagos son **conciliación manual**: un administrador registra un dinero ya recibido, con su comprobante, que no se puede repetir. No hay pasarela ni confirmación automática.
- Una deuda **superior al tope** cierra el comercio a pedidos nuevos o impide al domiciliario tomarlos. Lo que está en curso continúa.
- No se calculan impuestos ni se emiten facturas: debe definirlo un contador antes de operar.
- Quien registra pagos puede ser cualquier administrador; perdonar y reversar, solo el superadministrador.

## Soporte

- Cualquier persona con sesión abre casos; sobre un pedido, solo quien participa en él (un caso abierto por persona y pedido, y máximo 10 abiertos).
- Estados: `OPEN` (espera al equipo), `ANSWERED` y `RESOLVED`. Responder un caso resuelto lo reabre.
- Los mensajes no se pueden editar ni borrar. Resolver un caso queda auditado.
- El correo de aviso no incluye el contenido del mensaje.
- **Cerrar un pedido** exige motivo y queda auditado: antes de recogerlo queda `CANCELLED` y vuelven las existencias; ya en camino queda `FAILED`. No genera comisiones.
- No hay chat en tiempo real, adjuntos, plazos de atención ni reembolsos. Falta definir quién atiende y en qué horario.

## Calificaciones

- Solo el cliente de un pedido **entregado**, dentro de los 7 días: una al comercio y otra al domiciliario, de 1 a 5, con comentario opcional.
- No se pueden editar ni borrar (lo impide la base). El equipo puede **ocultar** una con motivo, y volver a mostrarla; queda auditado.
- Los comentarios del comercio son públicos **sin nombre ni pedido**. El comercio y el domiciliario ven las suyas.
- La reputación todavía no influye en el orden de las ofertas, y no se califica a los clientes.

## Avisos en vivo

WebSocket en `/ws/v1/events`. El primer mensaje es `{"type":"auth","token":"<token de acceso>"}`; el servidor responde `ready` y luego envía `{"type":"order.updated","orderId":"…"}` a quienes participan y `{"type":"tickets.updated"}` a quien abrió un caso cuando el equipo responde. Los datos se consultan por la API. Las conexiones viven en memoria (una sola instancia).

## Sesiones

- El **token de acceso** (JWT, 15 minutos) va en `Authorization: Bearer`. Guárdalo en memoria, no en `localStorage`.
- El **token de refresco** viaja en una cookie `HttpOnly`, `Secure` y `SameSite=Strict`, por lo que frontend y API deben compartir sitio. Dura como máximo 30 días desde el ingreso.
- Cada token de refresco **sirve una sola vez**. Reutilizarlo cierra la sesión, así que el cliente debe evitar dos renovaciones simultáneas (por ejemplo, entre pestañas).
- Excepción: si la respuesta de una renovación se pierde (recarga o corte de red), el mismo token puede repetirse durante 20 segundos mientras su reemplazo no se haya usado.
- Cerrar una sesión o suspender una cuenta surte efecto de inmediato.

## Roles

`CUSTOMER`, `COURIER`, `RESTAURANT`, `STORE`, `ADMIN`, `SUPERADMIN`. Domiciliarios y comercios quedan en `PENDING_VERIFICATION` hasta que un administrador los active.

## Pendiente

- Verificación del celular por SMS o WhatsApp (requiere proveedor).
- Verificación facial de domiciliarios (requiere proveedor).
- Festivos en horarios y plazos.
- Orden de ofertas por reputación, reputación de clientes y seguimiento en segundo plano.
- Devolución del dinero entre comercio y domiciliario en entregas fallidas.
- Pasarela de pagos, liquidaciones, impuestos y facturación.
- Límite de peticiones y avisos en vivo compartidos entre instancias (hoy en memoria).
- Auditoría de seguridad externa, endurecimiento y monitoreo para producción.
