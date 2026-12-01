# Contratos inteligentes de BarboYa

Solidity 0.8.28, Hardhat y OpenZeppelin. **Solo para redes de prueba:** no están auditados por un tercero ni tienen concepto jurídico. El despliegue y la API se niegan a usar una red distinta de la local (cadena `31337`).

| Contrato | Qué hace | ¿Lo usa la aplicación? |
|---|---|---|
| `OrderVerification` | Guarda una constancia inmutable de cada entrega confirmada | **Sí** |
| `ReputationRegistry` | Guarda las estrellas de cada calificación y si cuenta o fue ocultada | **Sí** |
| `PaymentEscrow` | Depósito en garantía de un pedido, con retiro por cada beneficiario | No |
| `CommissionManager` | Tarifas de comisión del depósito, con tope del 30 % | No |
| `RefundManager` | Solicitudes de reembolso que aprueba una persona autorizada | No |

Los tres de dinero están probados pero **no conectados**: la aplicación solo maneja efectivo, y custodiar valor de terceros necesita antes el concepto de un abogado (ver la [revisión legal](../docs/revision-legal.md), sección 8).

## Usar

Requiere Node 20 o superior.

```bash
npm ci
npm test                 # pruebas de los contratos
bash ../scripts/probar-blockchain.sh   # la API escribe y lee en una red local (necesita Java y Maven)
```

Para dejar la aplicación escribiendo en la red local:

```bash
npm run node             # terminal 1: red local
npm run deploy:local     # terminal 2: despliega y muestra las direcciones
```

Luego arranca la API con:

| Variable | Valor |
|---|---|
| `BLOCKCHAIN_ENABLED` | `true` |
| `BLOCKCHAIN_PRIVATE_KEY` | Clave de la cuenta de la API (en local, la número 1 que imprime `npm run node`) |
| `BLOCKCHAIN_SALT` | Texto secreto y aleatorio de 16 caracteres o más |
| `BLOCKCHAIN_ORDER_VERIFICATION` | Dirección de `OrderVerification` |
| `BLOCKCHAIN_REPUTATION` | Dirección de `ReputationRegistry` |
| `BLOCKCHAIN_RPC_URL` | Opcional; por defecto `http://127.0.0.1:8545` |

Las claves que imprime Hardhat son públicas: **nunca** las uses con dinero real ni en una red pública.

## Qué se escribe en la cadena

Nunca nombres, documentos, teléfonos, direcciones, fotos, comentarios ni identificadores en claro. Solo resúmenes Keccak-256 calculados con la sal secreta:

- Entrega: resumen del pedido y resumen de su total y hora de entrega.
- Calificación: resumen de la calificación, resumen del calificado, estrellas y si cuenta.

La sal debe respaldarse aparte: sin ella no se puede demostrar a qué pedido corresponde una constancia, y cambiarla rompe la relación con lo ya escrito.

## Cómo envía la API

Cada constancia se anota en la base dentro de la misma operación (entregar o calificar) y una tarea la envía cada 5 segundos, en orden. Si la red no responde, los pedidos siguen funcionando; tras 5 intentos la constancia queda como fallida y el equipo puede reintentarla en **Blockchain** (administración). Lo ocurrido mientras la función estaba apagada no se envía después.

## Falta antes de una red pública

1. Concepto jurídico y actualización de la política de datos (un resumen con sal sigue siendo un dato relacionable por quien tiene la sal).
2. Auditoría independiente de los contratos.
3. Custodia de claves en un gestor de secretos o módulo de firma, no en variables de entorno.
4. Nodo RPC, billetera con fondos y control del costo de las transacciones.
5. Quitar la restricción a la red local, de forma deliberada, en `deploy.js` y `BlockchainConfig`.
