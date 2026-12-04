# BarboYa

Pedidos y domicilios en comercios de **Barbosa, Santander**, con pago en efectivo. BarboYa no ofrece transporte de pasajeros.

```
barboya/
├── backend-springboot/   API en Java 21 y Spring Boot, con PostgreSQL
├── frontend/             Interfaz en React y TypeScript (instalable en el celular)
├── contracts/            Contratos inteligentes (solo red local de pruebas)
├── docs/                 Despliegue, revisión legal y plan
├── scripts/              Comprobaciones y utilidades
└── docker-compose.yml    Aplicación y base de datos para publicar
```

## Qué hace

- **Cliente:** busca comercios por nombre, cercanía o precio; pide en uno o varios; programa pedidos; sigue la entrega, conversa, califica y pide devoluciones.
- **Comercio:** menú, fotos, horario, pedidos en vivo, devoluciones, reportes y comisiones.
- **Domiciliario:** se verifica, recibe pedidos disponibles y entrega con código, foto y PIN.
- **Seguridad:** botón SOS que comparte la ubicación en vivo con contactos de confianza y permite llamar a la policía.
- **Equipo:** aprueba cuentas, atiende soporte, ajusta tarifas, revisa finanzas y auditoría.

## Empezar

- Desarrollar y probar: [backend-springboot/README.md](backend-springboot/README.md).
- Publicar: [docs/despliegue.md](docs/despliegue.md).
- Antes de operar con personas y dinero reales: [docs/revision-legal.md](docs/revision-legal.md).
- Contratos inteligentes: [contracts/README.md](contracts/README.md).

## Estado

Aún no está publicada. Falta, entre otras cosas: revisión por un abogado y un contador, datos del responsable, pagos en línea, mensajes SMS, verificación facial, una auditoría de seguridad externa y probarla en celulares reales. El detalle está en [docs/diagnostico-y-plan.md](docs/diagnostico-y-plan.md).
