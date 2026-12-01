# BarboYa: estado y pendientes

Actualizado el 1 de diciembre de 2026.

## 1. Resumen

- La aplicación (Spring Boot y React) cubre pedidos y domicilios en efectivo de principio a fin.
- **No está publicada** y **no está lista para operar con personas ni dinero reales**: faltan la revisión legal, la prueba en celulares y servicios de terceros.
- La app anterior (FastAPI), la app móvil en Flutter y un borrador antiguo en Java se retiraron del proyecto el 30 de noviembre de 2026; siguen en el historial de Git. **La anterior continúa publicada** hasta que se reemplace ([cómo hacerlo](despliegue.md)).
- No hay transporte de pasajeros, descuentos ni cupones, por decisión del proyecto.

## 2. Qué incluye

| Área | Incluye |
|---|---|
| Cuentas | Registro, sesiones, recuperación por correo, segundo factor, eliminación de cuenta, roles y auditoría |
| Comercios | Datos legales, menú, inventario, fotos, horarios, pedidos programados, reportes |
| Cliente | Búsqueda por nombre, cercanía y precio; carrito de varios comercios; direcciones; seguimiento; chat; calificaciones; devoluciones |
| Domiciliarios | Verificación con documentos cifrados, ofertas, entrega con código, foto y PIN, tiempo de servicio |
| SOS | Contactos de confianza, ubicación en vivo por enlace, llamada al 123 y a la policía, atención por el equipo |
| Operación | Soporte con plazos, comisiones y libro contable, tarifas con recargos, avisos dentro y fuera de la app |
| Blockchain | Cinco contratos; constancias de entregas y calificaciones, **solo en red local** y apagadas por defecto |

## 3. Verificaciones ejecutadas

| Verificación | Resultado |
|---|---|
| Pruebas de Spring Boot (PostgreSQL 16 real) | 273 aprobadas, más 2 contra la red local de blockchain |
| Contratos inteligentes (Hardhat) | 12 aprobadas |
| Pruebas de la interfaz (`npm test`) y compilación de producción | 52 aprobadas; compila |
| Recorridos en Chrome sobre el paquete de producción, sin Docker | 122 pasos aprobados, sin errores de consola ni del servidor; teselas del mapa simuladas |
| Imagen Docker y `docker compose` | **No ejecutados:** Docker no está instalado. Los construye el CI; falta ver ese resultado |
| Celulares reales | **No probado:** ubicación, instalación, avisos con la app cerrada y cámara |
| Auditoría de seguridad externa y pruebas de carga | **No hechas** |

## 4. Pendiente antes de operar

**Legal y contable** (detalle en la [revisión legal](revision-legal.md); nada de ella reemplaza a un abogado)

1. Datos del responsable (`LEGAL_OPERATOR_*`) y aprobación de términos y política por un abogado.
2. Plazos de conservación y borrado de datos, incluidos los mensajes del chat.
3. Domiciliarios: contrato, aportes a seguridad social, registro ante MinTrabajo y revisión técnico-mecánica.
4. Confirmar las excepciones al retracto por tipo de producto.
5. SOS: definir con el abogado la responsabilidad frente a una alerta no atendida y quién del equipo la vigila.
6. Al retirar la app anterior: custodiar su base de datos, resolver las cuentas recogidas sin autorización registrada y devolver los saldos de repartidores.

**Servicios de terceros** (requieren cuentas)

- Correo SMTP (necesario para recuperar contraseñas).
- Pasarela de pagos colombiana, mensajes SMS o WhatsApp y verificación facial.
- Proveedor de mapas: las teselas públicas de OpenStreetMap solo sirven para poco tráfico.

**Técnico**

- Probar en celulares la lista de [despliegue](despliegue.md).
- Copias de seguridad automáticas y monitoreo.
- Una sola instancia: los avisos en vivo y el límite de intentos viven en memoria.
- Blockchain en una red pública: concepto jurídico, auditoría de contratos y custodia de claves.

## 5. Funciones que faltan

- Pagos en línea, liquidaciones, impuestos y facturación.
- Festivos en horarios y plazos.
- Orden de ofertas por reputación y reputación de clientes.
- Seguimiento de la ubicación con la app en segundo plano.
- Devolución del dinero entre comercio y domiciliario en entregas fallidas.
- Descontar las devoluciones en los reportes del comercio.
- SOS con la app cerrada (requiere una app instalada nativa) y envío automático de SMS (requiere proveedor).
- Confirmar los requisitos: el documento recibido se corta en la sección 16 (Notificaciones).
