# Contrato de eventos de clientes

`customer-service` publica los cambios de cada cliente en Kafka para que `account-service` mantenga su copia local (`customer_snapshot`) sin llamadas HTTP entre servicios. Este documento es el contrato entre ambos: no existe código compartido y cada servicio define sus propios tipos a partir de lo que aquí se describe.

## Tópico y mensaje

| Elemento | Valor |
|---|---|
| Tópico | `customer-events` |
| Particiones | 3 (1 réplica, un solo broker) |
| Clave | `customerId` del cliente, como texto (UUID) |
| Valor | Sobre JSON en UTF-8 (ver abajo) |
| Cabecera `traceId` | Identificador de traza W3C (32 caracteres hexadecimales). Solo se envía si la operación tenía una traza activa. El consumidor la copia como `traceId` en el contexto de sus logs mientras procesa el evento e ignora cualquier valor que no tenga ese formato |

Todos los eventos de un mismo cliente comparten clave y, por tanto, partición.

## Sobre común

| Campo | Tipo | Descripción |
|---|---|---|
| `eventId` | UUID | Identificador único del evento. Coincide con el `id` de la fila en `outbox_event` |
| `type` | texto | `CustomerCreated`, `CustomerUpdated` o `CustomerDeactivated` |
| `aggregateId` | UUID | `customerId` del cliente afectado |
| `version` | entero | Versión del cliente después del cambio |
| `occurredAt` | texto ISO-8601 | Instante del cambio en UTC, con precisión de microsegundos |
| `traceId` | texto o `null` | Mismo valor que la cabecera; `null` si no había traza |
| `payload.customerId` | UUID | Igual a `aggregateId` |
| `payload.name` | texto | Nombre del cliente |
| `payload.active` | booleano | `false` después de una desactivación |

El orden de las claves dentro del JSON no está garantizado. La contraseña y su hash nunca viajan en los eventos.

## Tipos de evento

### `CustomerCreated`

Se publica al registrar un cliente (`POST /api/clientes`). Siempre lleva `version` 1.

```json
{
  "eventId": "0b8e4c3a-9d2f-4a61-8e57-1c6f2a9d3b40",
  "type": "CustomerCreated",
  "aggregateId": "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35",
  "version": 1,
  "occurredAt": "2026-12-07T15:30:00.123456Z",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
  "payload": {
    "customerId": "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35",
    "name": "Jose Lema",
    "active": true
  }
}
```

### `CustomerUpdated`

Se publica tras un `PUT` o un `PATCH` que cambia algún dato, incluido un cambio que solo afecta a la contraseña. Un `PATCH` sin campos no publica nada. En el ejemplo, un `PUT` sobre la versión 1 cambia el perfil y la contraseña, por lo que la versión pasa a 3 y se publica un único evento.

```json
{
  "eventId": "7d5a1f9c-3e8b-4c26-b0d4-9a2e6f1c8b53",
  "type": "CustomerUpdated",
  "aggregateId": "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35",
  "version": 3,
  "occurredAt": "2026-12-07T16:05:12.482913Z",
  "traceId": "a3ce929d0e0e47364bf92f3577b34da6",
  "payload": {
    "customerId": "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35",
    "name": "Jose Luis Lema",
    "active": true
  }
}
```

### `CustomerDeactivated`

Se publica al desactivar un cliente (`DELETE /api/clientes/{customerId}`). Las cuentas existentes no cambian; `account-service` rechaza cuentas y movimientos nuevos para ese cliente.

```json
{
  "eventId": "1d7e9f2a-4b6c-4d8e-a0f1-3b5c7d9e2f16",
  "type": "CustomerDeactivated",
  "aggregateId": "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35",
  "version": 4,
  "occurredAt": "2026-12-08T09:14:47.031205Z",
  "traceId": null,
  "payload": {
    "customerId": "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35",
    "name": "Jose Luis Lema",
    "active": false
  }
}
```

## Regla de versión

- `version` aumenta en 1 por cada cambio de dominio: un `PUT` que cambia perfil y contraseña la sube en 2 y publica un solo evento con la versión final. Los saltos en la secuencia son normales.
- Cada evento lleva el estado completo del cliente, no la diferencia. El consumidor aplica un evento solo si su `version` es mayor que la del snapshot; si es menor o igual, lo descarta.
- El consumidor debe aplicar cualquier tipo de evento como alta o actualización del snapshot, aunque no haya recibido antes el `CustomerCreated`.

## Garantía de entrega

- **Transactional Outbox:** el evento se guarda en la tabla `outbox_event` en la misma transacción que el cambio del cliente. Si el cambio se confirma, el evento existe; si se revierte, el evento también.
- **Relay:** un proceso programado toma cada segundo un lote de hasta 100 eventos pendientes, en orden de inserción, con `FOR UPDATE SKIP LOCKED`, para que varias instancias no tomen las mismas filas. Envía el lote completo y luego espera, en orden y con un plazo común, la confirmación del broker (`acks=all`, productor idempotente). Marca `published_at` solo en los eventos confirmados antes del primer fallo; ese evento y los siguientes se reintentan en el ciclo siguiente.
- **Al-menos-una-vez:** si un evento posterior a un fallo llegó al broker, o si el relay se detiene después de publicar y antes de marcar la fila, el evento se publica de nuevo. El consumidor reconoce los duplicados por `eventId` y `version`.
- **Fallos permanentes:** un error que Kafka no considera reintentable (por ejemplo, un mensaje demasiado grande) se registra con nivel `ERROR`. La métrica `outbox.pending` expone el número de eventos pendientes para alertar si la cola deja de avanzar.
- **Orden:** con una sola instancia del relay, los eventos de un cliente llegan en orden. Con varias instancias, un evento posterior puede adelantarse; la regla de versión descarta el anterior sin pérdida de estado.

## Limitaciones conocidas

- Un mensaje que el broker rechace de forma permanente detiene la cola en cada ciclo, porque el relay no salta eventos para preservar el orden. El caso queda visible en el log de errores y en la métrica `outbox.pending`, pero requiere intervención manual.
- La tabla `outbox_event` crece sin límite. Queda como mejora un proceso que elimine los eventos publicados con cierta antigüedad.
- El broker es un único nodo sin replicación; su caída retrasa la publicación, pero no pierde eventos, que siguen pendientes en el outbox.
