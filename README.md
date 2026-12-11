# Core bancario en microservicios

## Descripción

Solución de core bancario compuesta por dos microservicios Spring Boot que se comunican de forma asíncrona mediante Kafka:

- **`customer-service`** (puerto 8081): gestiona clientes (`Person` → `Customer`) y publica sus cambios como eventos.
- **`account-service`** (puerto 8082): gestiona cuentas, movimientos y el reporte de estado de cuenta. Mantiene una copia local de los clientes (`customer_snapshot`) alimentada por los eventos, por lo que nunca llama por HTTP a `customer-service`.

Stack: Java 25, Spring Boot 4.1, PostgreSQL 18, Apache Kafka 4.2 en modo KRaft, Flyway, Testcontainers, ArchUnit, springdoc-openapi, Spotless y JaCoCo.

Todo el entorno se levanta con un solo comando (`docker compose up`), descrito en [Despliegue](#despliegue).

## Arquitectura

```mermaid
flowchart LR
    client["Cliente HTTP / Postman"]

    subgraph customer["customer-service :8081"]
        cweb["API REST /api/clientes"]
        capp["Casos de uso"]
        relay["Relay del outbox"]
    end

    subgraph account["account-service :8082"]
        aweb["API REST /api/cuentas<br/>/api/movimientos<br/>/api/reportes"]
        aapp["Casos de uso"]
        consumer["Consumidor de eventos"]
    end

    subgraph postgres["PostgreSQL 18"]
        cdb[("customer_db")]
        adb[("account_db")]
    end

    subgraph kafka["Kafka 4.2 (KRaft)"]
        topic[["customer-events<br/>3 particiones"]]
        dlt[["customer-events.DLT"]]
    end

    client --> cweb --> capp --> cdb
    relay -- "lee eventos pendientes" --> cdb
    relay -- "publica (clave = customerId)" --> topic
    topic --> consumer --> adb
    consumer -. "agotados los reintentos" .-> dlt
    client --> aweb --> aapp --> adb

    subgraph observability["Perfil observability"]
        prometheus["Prometheus :9090"]
        grafana["Grafana :3000"]
    end

    prometheus -. "/actuator/prometheus cada 5 s" .-> customer
    prometheus -. "/actuator/prometheus cada 5 s" .-> account
    grafana --> prometheus
```

Cada servicio sigue una arquitectura hexagonal pragmática con los mismos paquetes:

| Paquete | Contenido |
|---|---|
| `domain.model` | Entidades con comportamiento, enums y value objects (`Identification`, `ReportPeriod`) |
| `domain.exception` | `DomainException` y sus subclases, cada una con su código de error |
| `application.port.in` / `port.out` | Una interfaz por caso de uso; repositorios, publicador y hasher como puertos de salida |
| `application.service` | Orquestación y límites transaccionales, sin reglas de negocio |
| `infrastructure.adapter.in.web` | Controladores, DTOs (records), mappers y manejador global de errores |
| `infrastructure.adapter.in.messaging` | Consumidor Kafka (solo `account-service`) |
| `infrastructure.adapter.out.*` | Persistencia con Spring Data, outbox y relay, BCrypt |
| `infrastructure.config` | Configuración de Spring |

Las reglas de dependencia se verifican con ArchUnit en el build: el dominio no depende de Spring ni de la infraestructura, los controladores solo usan puertos de entrada y ninguna entidad sale por la API. No existe código compartido entre servicios; el contrato de eventos está en [`docs/events.md`](docs/events.md).

## Decisiones técnicas y alternativas descartadas

| Tema | Decisión | Alternativa descartada y motivo |
|---|---|---|
| Datos por servicio | Un servidor PostgreSQL con dos bases (`customer_db`, `account_db`) y un usuario por base, sin permisos cruzados | Un servidor por servicio: más memoria sin ganar aislamiento lógico. Dos esquemas en una base: aislamiento más débil |
| Esquema | Flyway por servicio y `ddl-auto=validate`; `database/BaseDatos.sql` consolidado | `ddl-auto=update`: sin historial ni control. Liquibase: más verboso para el mismo resultado |
| Comunicación | Eventos en Kafka con `customerId` como clave, lo que garantiza el orden por cliente | Llamadas HTTP síncronas: acoplan la disponibilidad de ambos servicios. RabbitMQ: sin orden por clave equivalente |
| Publicación atómica | Transactional Outbox: el cambio y el evento se guardan en la misma transacción y un relay los publica | Publicar tras el commit: el evento se pierde si Kafka falla. CDC con Debezium: infraestructura adicional |
| Consumo | Reintentos bloqueantes con backoff exponencial y luego `customer-events.DLT`; idempotencia por versión | `@RetryableTopic`: reintenta en otros tópicos y rompe el orden por cliente |
| Datos del cliente en cuentas | Copia local `customer_snapshot` | Consulta síncrona a `customer-service`: acoplamiento y punto único de fallo |
| Concurrencia en saldos | Bloqueo pesimista (`SELECT … FOR UPDATE`) con lock timeout de 2 s → 409 `ACCOUNT_BUSY` | Bloqueo optimista con reintentos: muchos conflictos en una cuenta muy usada. `UPDATE` condicional: complica registrar `balanceAfter` |
| Concurrencia en clientes | Bloqueo optimista (`@Version`) → 409 `CONCURRENT_UPDATE` | Bloqueo pesimista: serializa escrituras poco conflictivas |
| Historial | Inmutable: `DELETE` de un movimiento crea un reverso y `PUT` es reverso + movimiento nuevo; clientes y cuentas se desactivan | Editar o borrar movimientos: rompe la auditoría y la cadena de `balanceAfter` |
| Dinero | `BigDecimal` con escala 2 y `NUMERIC(15,2)` | `double`: errores de redondeo |
| Reporte | Dos consultas fijas, sin importar el número de cuentas, dentro de una transacción `REPEATABLE_READ` de solo lectura | Consultas por cuenta (N+1). `READ COMMITTED`: el saldo podría no cuadrar con el último movimiento si entra un depósito entre las dos lecturas |
| Errores | Problem Details (RFC 9457) con `code`, `timestamp` y `traceId`; textos en español en `messages.properties` | Formato propio: no estándar. 400 para la falta de saldo: la petición es válida y lo que falla es una regla de negocio (422) |
| Diseño | Arquitectura hexagonal pragmática: las entidades del dominio llevan anotaciones JPA | Hexagonal estricta con modelo de persistencia aparte: duplica las entidades. Capas clásicas: dominio acoplado al framework |
| Patrones | Repository, Adapter, DTO + Mapper, métodos de fábrica estáticos, Publish/Subscribe, Transactional Outbox, enum con comportamiento para los tipos de movimiento | Strategy para los tipos de movimiento, Builder en entidades (permitiría estados inválidos), clases Factory aparte |
| Código | Records para DTOs, mappers escritos a mano, inyección por constructor | Lombok y MapStruct: dependencias y código generado innecesarios |
| Imágenes | Dockerfile multi-etapa: compila con el JDK y ejecuta con el JRE, capas extraídas de Spring Boot, usuario sin root | Imagen con el JDK completo y root. Buildpacks: menos control sobre la imagen |
| Métricas | Micrometer con registro Prometheus; histograma de `http.server.requests` con límites exactos en 100 ms, 500 ms y 1 s; Grafana con datasource y dashboard aprovisionados desde archivos | Percentiles calculados en la aplicación: no se pueden agregar entre instancias. Solo límites SLO: p95 impreciso. Dashboards creados a mano: no son reproducibles |
| Logs | JSON en formato ECS (Elastic Common Schema) dentro de Compose, texto legible en desarrollo; cada rechazo de negocio deja una línea `INFO` con su código y su `traceId` | JSON siempre: ilegible en local. Sin línea para los rechazos de negocio: el `traceId` de un 404, 409 o 422 no llevaría a ningún registro |
| Trazas entre servicios | La cabecera `traceId` del evento se copia al contexto de logs (MDC) del consumidor, validada como 32 caracteres hexadecimales | Cabecera W3C `traceparent` con spans padre-hijo: solo aporta con un visor de trazas, que no forma parte del alcance |
| Hilos y recursos de la JVM | Hilos virtuales (`spring.threads.virtual.enabled`), pool de Hikari de 10 conexiones y recolector elegido por la JVM, según las mediciones de la sección Rendimiento | Hilos de plataforma: más throttling de CPU en un contenedor de 1 CPU. Pool de 3 y G1 fijo: empeoraron la latencia bajo carga |

## Flujo de eventos y Outbox

```mermaid
sequenceDiagram
    autonumber
    actor C as Cliente
    participant CS as customer-service
    participant CDB as customer_db
    participant R as Relay del outbox
    participant K as Kafka (customer-events)
    participant ACS as account-service
    participant ADB as account_db

    C->>CS: POST /api/clientes (Jose Lema)
    activate CS
    CS->>CDB: INSERT person, customer y outbox_event (una transacción)
    CS-->>C: 201 Created + Location
    deactivate CS

    loop Cada segundo
        R->>CDB: Lee hasta 100 eventos pendientes, en orden
        R->>K: Envía el lote (clave = customerId, acks=all)
        K-->>R: Confirmaciones
        R->>CDB: Marca published_at del prefijo confirmado
    end

    K->>ACS: CustomerCreated (version 1)
    activate ACS
    ACS->>ADB: SELECT … FOR UPDATE del snapshot
    alt version del evento > version del snapshot
        ACS->>ADB: Crea o actualiza customer_snapshot
    else Evento duplicado o antiguo
        ACS-->>ACS: Se ignora
    end
    deactivate ACS

    Note over K,ACS: Si el procesamiento falla: reintentos de 1, 2, 4, 8 y 16 s y cinco de 30 s (unos 3 min) y luego customer-events.DLT
```

- **Entrega al menos una vez.** Si el relay se detiene tras publicar y antes de marcar el evento, lo vuelve a enviar. El consumidor descarta todo evento con `version` menor o igual a la del snapshot, de modo que los duplicados no tienen efecto.
- **Orden por cliente.** Todos los eventos de un cliente comparten clave y partición. Un mensaje que se reintenta detiene solo su partición (el consumidor usa 3 hilos).
- **Eventos publicados:** `CustomerCreated`, `CustomerUpdated` (también si solo cambió la contraseña) y `CustomerDeactivated`. La contraseña y su hash nunca viajan en los eventos. El detalle del sobre está en [`docs/events.md`](docs/events.md).

## Modelo de datos

```mermaid
erDiagram
    PERSON ||--|| CUSTOMER : "herencia JOINED"
    PERSON {
        bigint id PK
        varchar name
        varchar gender "MALE, FEMALE, OTHER"
        integer age "18 a 120"
        varchar identification UK "cédula ecuatoriana"
        varchar address
        varchar phone
        bigint lock_version "bloqueo optimista"
    }
    CUSTOMER {
        bigint id PK, FK
        uuid customer_id UK "expuesto en la API"
        varchar password_hash "BCrypt"
        boolean active
        bigint version "versión del agregado"
    }
    OUTBOX_EVENT {
        uuid id PK
        bigint sequence_number
        uuid aggregate_id
        varchar event_type
        bigint aggregate_version
        jsonb payload
        varchar trace_id
        timestamptz occurred_at
        timestamptz published_at "null = pendiente"
    }
```

```mermaid
erDiagram
    CUSTOMER_SNAPSHOT ||..o{ ACCOUNT : "customer_id (referencia lógica)"
    ACCOUNT ||--o{ ACCOUNT_TRANSACTION : "tiene"
    ACCOUNT_TRANSACTION |o--o| ACCOUNT_TRANSACTION : "reversal_of"
    CUSTOMER_SNAPSHOT {
        uuid customer_id PK
        varchar name
        boolean active
        bigint version
        uuid last_event_id
        timestamptz updated_at
    }
    ACCOUNT {
        bigint id PK
        varchar account_number UK "6 a 10 dígitos"
        varchar type "SAVINGS, CHECKING"
        numeric initial_balance ">= 0"
        numeric available_balance ">= 0"
        uuid customer_id
        boolean active
    }
    ACCOUNT_TRANSACTION {
        bigint id PK
        uuid transaction_id UK
        bigint account_id FK
        varchar type "DEPOSIT, WITHDRAWAL, REVERSAL"
        numeric amount "con signo"
        numeric balance_after ">= 0"
        timestamptz occurred_at
        varchar status "POSTED, REVERSED"
        bigint reversal_of FK, UK
    }
```

- La primera figura corresponde a `customer_db` y la segunda a `account_db`. No hay claves foráneas entre bases: `account.customer_id` se valida contra el snapshot en el caso de uso.
- Las restricciones `CHECK` de la base son la última barrera: saldo nunca negativo, signo del monto coherente con el tipo y todo reverso enlazado a su movimiento original.
- Las fechas se guardan como `TIMESTAMPTZ` en UTC.

## Contratos de la API y errores

La documentación interactiva está en `http://localhost:8081/swagger-ui.html` y `http://localhost:8082/swagger-ui.html` (OpenAPI en `/v3/api-docs`). Las rutas van en español y los campos JSON en inglés y camelCase.

### customer-service (puerto 8081)

| Método | Ruta | Descripción |
|---|---|---|
| `POST` | `/api/clientes` | Registra un cliente. 201 con `Location` |
| `GET` | `/api/clientes?page=&size=&sort=` | Lista paginada (máximo 100 por página) |
| `GET` | `/api/clientes/{customerId}` | Consulta un cliente |
| `PUT` | `/api/clientes/{customerId}` | Reemplaza los datos del cliente |
| `PATCH` | `/api/clientes/{customerId}` | Actualiza solo los campos enviados |
| `DELETE` | `/api/clientes/{customerId}` | Desactiva el cliente (204). Sus cuentas no cambian, pero no admite cuentas ni movimientos nuevos |

Petición: `name`, `gender` (`MALE`, `FEMALE`, `OTHER`), `age` (18 a 120), `identification` (cédula ecuatoriana válida), `address`, `phone` (`^0\d{8,9}$`) y `password` (4 caracteres a 72 bytes). La respuesta nunca incluye la contraseña.

### account-service (puerto 8082)

| Método | Ruta | Descripción |
|---|---|---|
| `POST` | `/api/cuentas` | Abre una cuenta (`accountNumber`, `type`, `initialBalance`, `customerId`). 201 con `Location` |
| `GET` | `/api/cuentas?page=&size=&sort=` | Lista paginada |
| `GET` | `/api/cuentas/{accountNumber}` | Consulta una cuenta |
| `PUT` / `PATCH` | `/api/cuentas/{accountNumber}` | Cambia `type` o `initialBalance` (este último solo si la cuenta no tiene movimientos) |
| `DELETE` | `/api/cuentas/{accountNumber}` | Desactiva la cuenta, solo con saldo 0 |
| `POST` | `/api/movimientos` | Registra un movimiento (`accountNumber`, `amount` con signo: positivo = depósito, negativo = retiro). 201 con `Location` |
| `GET` | `/api/movimientos?accountNumber=` | Lista paginada, filtrable por cuenta |
| `GET` | `/api/movimientos/{transactionId}` | Consulta un movimiento |
| `PUT` | `/api/movimientos/{transactionId}` | Corrige el monto: reversa el original y registra uno nuevo |
| `DELETE` | `/api/movimientos/{transactionId}` | Reversa el movimiento (204). El historial no se borra |
| `GET` | `/api/reportes?clienteId={customerId}&fecha={desde},{hasta}` | Estado de cuenta del cliente en el periodo (ISO-8601, máximo un año) |

`type` acepta los nombres del documento (`Ahorro`, `Ahorros`, `Corriente`) además de `SAVINGS` y `CHECKING`, y responde siempre `SAVINGS` o `CHECKING`. `account-service` rechaza los campos JSON desconocidos.

El reporte agrupa cliente → cuentas → movimientos del periodo. Respuesta real de `GET /api/reportes?clienteId=…&fecha=2026-12-08,2026-12-08` tras ejecutar la colección de Postman:

```json
{
  "customer": { "customerId": "7665ce97-c9b1-4128-83bf-19afe371aff1", "name": "Marianela Montalvo" },
  "period": { "from": "2026-12-08", "to": "2026-12-08" },
  "accounts": [
    {
      "accountNumber": "225487", "type": "CHECKING", "initialBalance": 100.00, "availableBalance": 700.00, "active": true,
      "transactions": [
        { "transactionId": "439e8006-646d-4b8c-8542-97613b769710", "type": "DEPOSIT", "amount": 600.00, "balanceAfter": 700.00, "occurredAt": "2026-12-09T02:19:35.759089Z", "status": "POSTED" }
      ]
    },
    {
      "accountNumber": "496825", "type": "SAVINGS", "initialBalance": 540.00, "availableBalance": 0.00, "active": true,
      "transactions": [
        { "transactionId": "91a7e409-ca02-42ca-8d79-3f3365222b4c", "type": "WITHDRAWAL", "amount": -540.00, "balanceAfter": 0.00, "occurredAt": "2026-12-09T02:19:35.987414Z", "status": "POSTED" }
      ]
    }
  ]
}
```

El periodo se interpreta en la zona `America/Guayaquil` e incluye todos los movimientos con su estado (`POSTED`, `REVERSED` y los `REVERSAL`), como un libro mayor. Los movimientos se registran siempre con la hora actual, por lo que el periodo consultado debe incluir la fecha de registro. En el ejemplo, `occurredAt` (UTC) corresponde al 9 de diciembre a las 02:19, que en Guayaquil es el 8 de diciembre a las 21:19: por eso entra en el periodo del día 8.

### Errores

Todos los errores siguen Problem Details (RFC 9457) con tres campos adicionales: `code`, `timestamp` y `traceId`. Ejemplo real:

```json
{
  "type": "https://api.corebanking.local/errors/account-not-found",
  "title": "Not Found",
  "status": 404,
  "detail": "No existe la cuenta 478758",
  "instance": "/api/cuentas/478758",
  "code": "ACCOUNT_NOT_FOUND",
  "timestamp": "2026-12-09T02:13:43.755537946Z",
  "traceId": "6362c8ce787d5f552060e2f4cdf6f830"
}
```

| HTTP | Código | Cuándo |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Formato inválido; incluye `errors` con el detalle por campo |
| 400 | `INVALID_IDENTIFICATION` | La cédula no supera la validación de provincia y dígito verificador |
| 400 | `INVALID_AGE` | Edad fuera de 18 a 120 |
| 400 | `INVALID_DATE_RANGE` | Fecha inicial posterior a la final o rango mayor a un año |
| 404 | `CUSTOMER_NOT_FOUND`, `ACCOUNT_NOT_FOUND`, `TRANSACTION_NOT_FOUND` | El recurso no existe |
| 409 | `IDENTIFICATION_ALREADY_EXISTS`, `ACCOUNT_ALREADY_EXISTS` | Cédula o número de cuenta repetidos |
| 409 | `TRANSACTION_ALREADY_REVERSED`, `TRANSACTION_NOT_REVERSIBLE` | El movimiento ya fue reversado o es un reverso |
| 409 | `ACCOUNT_BUSY` | Venció el lock timeout de la cuenta |
| 409 | `CONCURRENT_UPDATE` | Otra operación modificó el cliente al mismo tiempo |
| 422 | `INSUFFICIENT_FUNDS` | **Saldo no disponible**, también si lo provocaría un reverso |
| 422 | `CUSTOMER_NOT_SYNCHRONIZED` | `account-service` aún no recibió el evento del cliente |
| 422 | `CUSTOMER_INACTIVE`, `ACCOUNT_INACTIVE` | Operación sobre un cliente o una cuenta desactivados |
| 422 | `ACCOUNT_HAS_BALANCE`, `INITIAL_BALANCE_LOCKED` | Desactivar una cuenta con saldo o cambiar el saldo inicial de una cuenta con movimientos |
| 500 | `INTERNAL_ERROR` | Error inesperado; la causa solo va al log |

## Resiliencia

### Implementado

- **Transactional Outbox:** un cliente nunca queda guardado sin su evento, aunque Kafka esté caído. El relay distingue fallos transitorios (el lote queda pendiente y se reintenta) de permanentes (se registra un error), y la métrica `outbox.pending` permite alertar si la cola no avanza.
- **Productor idempotente** con `acks=all` y plazos acotados de envío.
- **Consumidor con reintentos bloqueantes** (backoff exponencial de 1 s a 30 s, unos 3 minutos por mensaje) y luego `customer-events.DLT`. Los reintentos no alteran el orden por cliente.
- **Consumidor idempotente:** los eventos duplicados o antiguos se ignoran por versión, y el snapshot se actualiza con bloqueo de fila.
- **Concurrencia sobre saldos:** bloqueo pesimista con lock timeout de 2 s. Una prueba lanza 50 retiros simultáneos de 30 sobre una cuenta de 1000: se aceptan 33, se rechazan 17 y el saldo final es exactamente 10.00.
- **Invariantes en tres niveles:** Bean Validation en los DTOs, reglas en las entidades y restricciones `CHECK` en la base.
- **Healthchecks y arranque ordenado:** PostgreSQL y Kafka deben estar sanos antes de arrancar los servicios, y los servicios exponen `/actuator/health`.

### Contemplado, no implementado

- **Fallback síncrono con circuit breaker:** si el snapshot no existe, `account-service` podría consultar a `customer-service` protegido por un circuit breaker (Resilience4j). Se descartó para no acoplar la disponibilidad de ambos servicios; hoy se responde 422 `CUSTOMER_NOT_SYNCHRONIZED` y el cliente reintenta.
- **Trazas distribuidas con interfaz gráfica:** el `traceId` ya viaja en las respuestas de error, en la fila del outbox, en la cabecera del evento y en los logs de ambos servicios. El siguiente paso sería exportar los spans por OTLP a un visor como Tempo o Jaeger y migrar la cabecera propia a `traceparent` W3C, para que el consumo del evento aparezca como span hijo de la petición original.
- **OAuth2/JWT tras un API Gateway:** el reto no exige autenticación. Las contraseñas se guardan con BCrypt y nunca se devuelven ni se registran.
- **Caché (descartada):** invalidar saldos en caché es arriesgado en un core bancario; se prioriza medir consultas e índices.
- **Kafka con replicación:** se usa un solo nodo; en producción se usarían al menos tres brokers con factor de replicación 3.
- **Control de concurrencia en la API** con `ETag` e `If-Match`, para detectar ediciones sobre datos leídos hace tiempo.

## Rendimiento

El efecto de cada optimización se midió con k6 sobre una instancia limitada, en rondas sucesivas que cambian una sola cosa cada vez. Los resúmenes de k6 están en `load-tests/results/` y las capturas de Grafana de cada ronda en `docs/images/perf-R<n>-<escenario>-{1,2}.png`.

### Entorno y advertencia

- k6, los servicios, PostgreSQL, Kafka y Prometheus corren en la misma máquina: 6 núcleos y unos 4,8 GB para WSL 2.
- Límites de `docker-compose.perf.yml`: `customer-service` y `account-service` con 1 CPU y 768 MB cada uno; PostgreSQL con 1 CPU y 512 MB; Kafka con 1 CPU y 768 MB; k6 con 1 CPU.
- La red es local y Kafka tiene un solo nodo. Los números sirven para **comparar rondas entre sí**, no como capacidad de producción.
- Cada ronda parte de bases vacías (`down -v`), siembra sus datos por la API y calienta la JVM durante 60 s antes de medir. Grafana se levanta después de cada ronda, para no competir por CPU durante la medición.

### Escenarios

| Escenario | Carga | Qué mide |
|---|---|---|
| `realistic.js` | Hasta 40 usuarios virtuales durante 4 min, con pausas de 1 a 3 s, sobre 50 clientes con 3 cuentas cada uno: 50 % consulta de saldo, 20 % historial, 20 % movimientos de ±10 y 10 % reportes de 30 días | Latencia de un uso normal |
| `hotspot.js` | 500 retiros de 1,00 lanzados por 20 usuarios virtuales contra una única cuenta con saldo 300 | El bloqueo pesimista: deben aplicarse exactamente 300 y rechazarse 200, con el saldo final en 0 |
| `stress.js` | Tasa de llegada creciente: 25, 50, 75, 100, 150 y 200 peticiones/s, 40 s por nivel, hasta 120 usuarios virtuales | El punto de quiebre |

Criterios de aprobación (umbrales de k6): p95 < 500 ms, p99 < 1 s y errores < 1 %.

### Rondas

| Ronda | Configuración |
|---|---|
| R0a, R0b | Rama `perf/baseline`: Open Session in View activo, reporte con 1 + N consultas, historial sin `join fetch` y sin el índice `(account_id, occurred_at)`. Hilos de plataforma, pool de 10 y SerialGC |
| R1 | Código de `main`: sin Open Session in View, reporte con 2 consultas, `join fetch` e índice |
| R2 | R1 + hilos virtuales |
| R3 | R2 + pool de Hikari de 3 conexiones (punto de partida de la fórmula de HikariCP para una base de 1 núcleo) |
| R4 | R2 + G1GC (`-XX:+UseG1GC`) |

R0 se ejecutó dos veces para medir el ruido del propio entorno. R0a corrió con el servidor de lenguaje Java del editor activo; desde R0b se desactivó. Los archivos `R0-*` corresponden a R0b; de R0a solo se conservan las cifras de estas tablas.

### Resultados

Latencia en milisegundos (p95 / p99):

| Ronda | realistic | hotspot | stress | Primer nivel de stress que incumple |
|---|---|---|---|---|
| R0a | 61 / 657 | 403 / 474 | 926 / 2072 | 150 req/s |
| R0b | 81 / 1268 | 564 / 854 | 1496 / 2393 | 150 req/s |
| R1 | 34 / 341 | 670 / 804 | 373 / 965 | 200 req/s (\*) |
| **R2** | **29 / 51** | **294 / 321** | **22 / 111** | ninguno hasta 200 req/s (\*) |
| R3 | 34 / 99 | 506 / 710 | 347 / 758 | 150 req/s |
| R4 | 33 / 224 | 803 / 1097 | 93 / 373 | ninguno hasta 200 req/s |

(\*) Sin contar 100 req/s, que en R1 y R2 incumple solo el p99 por un bloqueo aislado (máximo 3,3 y 3,6 s; ver hallazgos).

Recursos durante el escenario stress, medidos con `load-tests/snap.sh` antes y después de cada escenario. La columna req/s divide el total de peticiones entre los 240 s de los seis niveles; la carga media ofrecida es de 100 req/s. Los deltas de `snap.sh` incluyen también la siembra y el calentamiento del escenario:

| Ronda | Peticiones (req/s) | Iteraciones que k6 no pudo lanzar | Espera media por una conexión de Hikari (account) | Periodos de CPU frenados por el cgroup (account) |
|---|---|---|---|---|
| R0a | 22 337 (93,1) | 1661 | 77 ms | 22,7 % |
| R0b | 21 579 (89,9) | 2419 | 198 ms | 35,6 % |
| R1 | 23 850 (99,4) | 147 | 27 ms | 16,3 % |
| **R2** | **23 767 (99,0)** | **232** | **3,2 ms** | **5,0 %** |
| R3 | 23 067 (96,1) | 929 | 40 ms | 9,4 % |
| R4 | 23 881 (99,5) | 118 | 5,2 ms | 7,5 % |

En todas las rondas hubo 0 % de errores, ningún timeout de Hikari y el escenario hotspot dejó el saldo exacto: 300 retiros aplicados y 200 rechazados por fondos insuficientes.

### Margen de ruido

R0a y R0b tienen la misma configuración y difieren hasta 2,6 veces (p99 de realistic: 657 frente a 1268 ms; espera de Hikari en stress: 77 frente a 198 ms). Por eso solo se considera efecto real una diferencia mayor que ese margen y que se repite en varias métricas. Lo estable entre ambas corridas es el punto de quiebre, el 0 % de errores, el saldo exacto y la cola en el pool de conexiones.

### Conclusiones

1. **Open Session in View y N+1 (R0 → R1):** el quiebre pasa de 150 a 200 req/s y el p95 de stress baja de 926–1496 ms a 373 ms. Con Open Session in View, cada petición retiene su conexión hasta enviar la respuesta: con 10 conexiones y 120 usuarios virtuales, el panel de Hikari llega a unas 100 peticiones en espera. El escenario hotspot no mejora, porque su cuello de botella es el bloqueo de la fila, no el pool.
2. **Hilos virtuales (R1 → R2):** es la mejora más grande. El p95 de stress baja de 373 a 22 ms (17 veces, muy por encima del ruido) y el nivel de 200 req/s cumple los criterios. Hotspot pasa a aprobar, pero esa mejora (2,3 veces) está dentro del margen de ruido y no se atribuye a este cambio. Con hilos de plataforma, account llegaba a unos 150 hilos compitiendo por 1 CPU y el cgroup frenaba el contenedor con frecuencia. Si lo frenaba mientras un hilo tenía una conexión o el bloqueo de la cuenta, ese recurso quedaba retenido más tiempo. Con hilos virtuales, account se mantiene en unos 30 hilos, el throttling baja a un tercio y la espera de Hikari a la octava parte. La hipótesis inicial era que los hilos virtuales no reducirían la espera del pool; la medición la desmintió. Por eso se activaron en `main`.
3. **Pool de 3 conexiones (R2 → R3):** empeora el escenario stress (p95 16 veces mayor y vuelve a quebrar a 150 req/s); el empeoramiento de hotspot (1,7 veces) queda dentro del ruido. La fórmula de HikariCP cuenta las consultas activas en la base, pero cada transacción de account retiene su conexión durante varios viajes de red (`SELECT … FOR UPDATE`, insert, update y commit). En producción, además, los 3 consumidores de Kafka comparten ese pool. Se mantiene el valor por defecto de 10.
4. **G1 con 1 CPU (R2 → R4):** el p95 de stress es 4 veces mayor y hotspot vuelve a incumplir. G1 hace parte de su trabajo con hilos concurrentes, que compiten con la aplicación por la única CPU. Las diferencias a su favor (peor caso de 993 frente a 3625 ms, 118 frente a 232 iteraciones perdidas) están dentro del ruido. No se fija ningún recolector: con 1 CPU y 768 MB la JVM elige SerialGC, y con 2 o más CPU elegiría G1, que ahí es la opción adecuada.

![Stress en R0b: latencia, peticiones por debajo de 500 ms y pool de Hikari](docs/images/perf-R0-stress-1.png)

![Stress en R1: código optimizado con hilos de plataforma](docs/images/perf-R1-stress-1.png)

![Stress en R2: hilos virtuales](docs/images/perf-R2-stress-1.png)

### Hallazgos sin resolver

- **Bloqueos esporádicos de 1 a 3 s:** aparecen en todas las rondas, afectan a todos los endpoints a la vez (también a la consulta de saldo, que no bloquea filas) y coinciden con pausas de GC inferiores a 35 ms por segundo. No se debían a los procesos del editor, que se descartaron en R0b. Las causas candidatas son el throttling del cgroup y el autovacuum de PostgreSQL, que revisa las tablas cada minuto. Son la principal fuente de ruido entre corridas.
- **A esta escala, el índice no se distingue del resto de cambios de R1:** con 150 cuentas y unos miles de movimientos, el recorrido completo de la tabla cuesta pocos milisegundos, y el cuello de botella es la CPU.

### Reproducir una ronda

```bash
docker compose -f docker-compose.yml -f docker-compose.perf.yml down -v
docker compose -f docker-compose.yml -f docker-compose.perf.yml up -d --wait
docker compose -f docker-compose.yml -f docker-compose.perf.yml --profile observability up -d prometheus

source load-tests/snap.sh
export ROUND=R2
k6r() { docker compose -f docker-compose.yml -f docker-compose.perf.yml --profile perf run --rm -e ROUND="$ROUND" k6 run "/scripts/$1.js"; }
snap before-realistic; k6r realistic; snap after-realistic; k6r hotspot; snap after-hotspot; k6r stress; snap after-stress
```

Las variables `PERF_VIRTUAL_THREADS` (por defecto `true`), `PERF_POOL_SIZE` (por defecto `10`) y `PERF_JAVA_TOOL_OPTIONS` cambian la configuración sin recompilar:

| Ronda | Variables |
|---|---|
| R0, R1 | `PERF_VIRTUAL_THREADS=false` |
| R2 | Valores por defecto |
| R3 | `PERF_POOL_SIZE=3` |
| R4 | `PERF_JAVA_TOOL_OPTIONS=-XX:+UseG1GC` |

Deben exportarse antes de levantar el stack y mantenerse al ejecutar k6; si no, Compose recrea los servicios con otra configuración. La ronda R0 requiere construir las imágenes desde la rama `perf/baseline`, publicada en el repositorio pero no integrada en `main`.

Los comandos se ejecutan desde la raíz del repositorio. `snap.sh` lee el throttling en `/sys/fs/cgroup/system.slice/docker-<id>.scope/cpu.stat`, la ruta de Docker con cgroup v2 y el driver systemd. El contenedor de k6 escribe en `load-tests/results/` con el usuario `PERF_UID:PERF_GID` (por defecto `1000:1000`); si el usuario local es otro, se exportan `PERF_UID=$(id -u)` y `PERF_GID=$(id -g)`.

## Pruebas y cobertura

| Nivel | Herramienta | Qué cubre |
|---|---|---|
| Dominio | JUnit 5 | Invariantes de entidades y value objects (cédula, saldo, reversos, periodo del reporte) |
| Casos de uso | Mockito | Orquestación, transacciones y errores |
| Web | `@WebMvcTest` | Contratos JSON, validaciones y Problem Details |
| Persistencia | `@DataJpaTest` + Testcontainers (PostgreSQL) | Consultas, restricciones, bloqueos, aislamiento del reporte y número de consultas |
| Integración | `@SpringBootTest` + Testcontainers (PostgreSQL y Kafka) | Outbox, consumo de eventos, concurrencia y reporte de extremo a extremo |
| Arquitectura | ArchUnit | Reglas de dependencia entre capas |
| Extremo a extremo | Postman / Newman | Los 5 casos de uso del documento |

Cobertura de JaCoCo (el build falla por debajo del 80 %):

| Servicio | Instrucciones | Ramas |
|---|---|---|
| `customer-service` | 100 % | 98,1 % |
| `account-service` | 100 % | 99,4 % |

```bash
./mvnw verify
```

Requiere Docker para Testcontainers. `verify` compila, ejecuta todas las pruebas, comprueba el formato con Spotless y aplica el umbral de cobertura.

## Despliegue

Requisitos: Docker con Docker Compose v2. Java 25 solo hace falta para compilar o ejecutar las pruebas fuera de Docker; Maven no es necesario porque el repositorio incluye Maven Wrapper.

```bash
cp .env.example .env
docker compose up -d --build
docker compose ps
```

Los cuatro servicios (`postgres`, `kafka`, `customer-service` y `account-service`) deben quedar `healthy`, normalmente en menos de dos minutos. Las imágenes de los servicios se construyen con un Dockerfile multi-etapa, se ejecutan con un usuario sin privilegios y limitan su memoria a 768 MB.

| Servicio | URL |
|---|---|
| customer-service | `http://localhost:8081/api/clientes` |
| account-service | `http://localhost:8082/api/cuentas` |
| Salud | `http://localhost:8081/actuator/health`, `http://localhost:8082/actuator/health` |

Para detener el entorno: `docker compose down`. Para borrar además los datos: `docker compose down -v`.

### Observabilidad (perfil `observability`)

Prometheus y Grafana solo se levantan con el perfil `observability`, para no consumir memoria cuando no se necesitan:

```bash
docker compose --profile observability up -d --build
docker compose --profile observability ps
```

Para detenerlos, el perfil también se indica: `docker compose --profile observability down` (sin él, Compose solo detiene el núcleo).

Compose valida las variables de todo el archivo aunque el perfil no esté activo: un `.env` creado antes de añadir Grafana no tiene `GRAFANA_ADMIN_PASSWORD` y hace fallar incluso `docker compose up`. Se resuelve copiando de nuevo `.env.example` o añadiendo esa variable.

| Herramienta | URL | Uso |
|---|---|---|
| Grafana | `http://localhost:3000` | Dashboard "Core Banking Overview" como página de inicio, visible sin iniciar sesión (rol Viewer). El usuario `admin` usa `GRAFANA_ADMIN_PASSWORD` de `.env` |
| Prometheus | `http://localhost:9090` | Recoge `/actuator/prometheus` de ambos servicios cada 5 s |
| Métricas en crudo | `http://localhost:8081/actuator/prometheus`, `http://localhost:8082/actuator/prometheus` | Formato de exposición de Prometheus |

El dashboard se aprovisiona desde `infra/grafana/` y no se edita desde la interfaz: un `down -v` seguido de `up` lo deja igual. Sus paneles muestran:

- peticiones por segundo, p95 y p99 por endpoint, y el porcentaje de peticiones atendidas en menos de 500 ms;
- errores 5xx por segundo;
- pool de HikariCP: conexiones activas, pendientes y máximas;
- JVM: heap, pausas de GC e hilos;
- lag del consumidor de `customer-events` por partición;
- estado de los dos objetivos de Prometheus.

![Peticiones y latencias por endpoint](docs/images/grafana-http.png)

![Pool de conexiones, JVM y objetivos](docs/images/grafana-pool-jvm.png)

![Lag del consumidor de Kafka y objetivos](docs/images/grafana-kafka-targets.png)

Las capturas se tomaron en un equipo con 5 GB para WSL y los seis contenedores levantados: los huecos de las series y el objetivo `customer-service` en DOWN corresponden a recolecciones que superaron el límite de 4 s mientras el sistema usaba memoria de intercambio.

Dentro de Compose los logs salen en JSON (ECS) e incluyen `traceId` y `spanId`. Para seguir un error se toma el `traceId` del Problem Details y se busca en los logs:

```bash
docker compose logs account-service | grep <traceId>
```

Un cliente nuevo se sigue de la misma forma de extremo a extremo: el `traceId` del `POST /api/clientes` queda en la fila del outbox, viaja en la cabecera `traceId` del evento y aparece en la línea `Customer snapshot … captured` de `account-service`.

### Carga manual del esquema (`BaseDatos.sql`)

El esquema lo crea Flyway al arrancar cada servicio. `database/BaseDatos.sql` contiene el mismo esquema consolidado, con las dos bases y sus usuarios, para cargarlo en un PostgreSQL vacío sin levantar los servicios:

```bash
psql -U postgres -v ON_ERROR_STOP=1 -f database/BaseDatos.sql
```

## Postman

La carpeta `postman/` contiene dos archivos que se importan en Postman 9 o superior:

| Archivo | Contenido |
|---|---|
| `corebanking.postman_collection.json` | Colección "Core bancario - casos de uso" (formato v2.1) con 14 peticiones y sus pruebas |
| `corebanking.postman_environment.json` | Entorno "Core bancario - local" con `servidor=localhost`, `puertoClientes=8081` y `puertoCuentas=8082` |

La colección reproduce los 5 casos de uso del documento y verifica los resultados esperados:

1. Creación de los clientes Jose Lema, Marianela Montalvo y Juan Osorio.
2. Creación de las cuentas 478758, 225487, 495878 y 496825.
3. Nueva cuenta corriente 585545 para Jose Lema.
4. Movimientos, con saldos resultantes de 1425, 700, 150 y 0, y un retiro rechazado con "Saldo no disponible".
5. Reporte de movimientos de Marianela Montalvo entre ayer y hoy.

Las peticiones se encadenan: cada creación de cliente guarda su `customerId` en una variable de la colección (`joseLemaId`, `marianelaMontalvoId`, `juanOsorioId`) que usan las cuentas y el reporte.

### Preparación

Los datos son los del documento, y la cédula y el número de cuenta son únicos, por lo que la colección se ejecuta sobre un entorno recién creado. Una segunda ejecución sobre los mismos datos responde 409.

```bash
docker compose down -v
docker compose up -d --build
docker compose ps
```

Se espera a que los cuatro servicios aparezcan como `healthy`. Para ver la ejecución en Grafana, los mismos comandos llevan el perfil:

```bash
docker compose --profile observability down -v
docker compose --profile observability up -d --build
```

### En la aplicación de Postman

1. **Import** → seleccionar los dos archivos de la carpeta `postman/`.
2. Elegir el entorno **Core bancario - local** en el selector de entornos. Si los servicios corren en otra máquina, se cambia el valor de `servidor`.
3. Abrir la colección **Core bancario - casos de uso** → **Run** y ejecutarla completa, en el orden mostrado, con el Collection Runner.
4. Todas las pruebas deben quedar en verde. La primera cuenta de algún cliente puede aparecer dos veces: es el reintento mientras `account-service` recibe el evento del cliente (consistencia eventual).

Se usa la aplicación de escritorio, que llega a `localhost` directamente; la versión web necesita Postman Agent. Los reintentos automáticos solo funcionan con el Collection Runner. Si se envían las peticiones una a una con **Send**, se respeta el orden de las carpetas y, si una cuenta responde 422 `CUSTOMER_NOT_SYNCHRONIZED`, basta con esperar unos segundos y volver a enviarla.

### Desde la línea de comandos (Newman)

Con Docker Engine en Linux:

```bash
docker run --rm --network host -v "$PWD/postman:/etc/newman" postman/newman:6 run corebanking.postman_collection.json -e corebanking.postman_environment.json
```

Con Node.js, en cualquier sistema operativo:

```bash
npx newman run postman/corebanking.postman_collection.json -e postman/corebanking.postman_environment.json
```

El resultado esperado es de 31 aserciones sin fallos.

## Limitaciones conocidas

- **Consistencia eventual:** durante los segundos que tarda el evento de un cliente nuevo, abrir una cuenta responde 422 `CUSTOMER_NOT_SYNCHRONIZED`.
- **Caída prolongada de la base de `account-service`:** si dura más de unos 3 minutos, los eventos válidos agotan sus reintentos y terminan en `customer-events.DLT`; se reprocesan manualmente.
- **Evento que el broker nunca acepta:** detiene la cola del outbox (se registra como error y se refleja en `outbox.pending`). Moverlo a una tabla de fallidos rompería el orden por cliente.
- **Kafka de un solo nodo**, sin replicación. `/actuator/health` refleja el estado de PostgreSQL, pero no el de Kafka.
- **Saldo del reporte:** `availableBalance` es el saldo a la fecha de la consulta, no al cierre del periodo. `occurredAt` se expresa en UTC aunque el periodo se interpreta en `America/Guayaquil`.
- **Corrección de un movimiento (`PUT`):** primero se aplica el reverso y luego el monto nuevo; si el reverso dejaría el saldo negativo se rechaza, aunque el saldo final fuera positivo.
- **Montos muy grandes:** un saldo de más de 13 dígitos enteros supera `NUMERIC(15,2)` y responde 500.
- **Edad:** se guarda la edad, como pide el documento, por lo que se desactualiza con el tiempo; guardar la fecha de nacimiento lo resolvería.
- **Trazas:** `account-service` registra sus logs con el `traceId` de `customer-service`, pero no crea un span hijo: sin un visor de trazas solo se correlacionan logs. Los logs de los reintentos y de la DLT quedan fuera de ese contexto.
- **Sin autenticación** en la API, y Swagger queda habilitado; en producción se desactivaría (`springdoc.api-docs.enabled=false`). `/actuator/prometheus` también está abierto en los puertos 8081 y 8082; en producción iría en un puerto de gestión no publicado o tras autenticación.
- **Observabilidad en equipos con poca memoria:** con el perfil `observability` corren seis contenedores. Con unos 5 GB disponibles, el sistema usa memoria de intercambio, el arranque de los servicios se alarga y algunas recolecciones de Prometheus superan su límite de 4 s, lo que deja huecos en las gráficas. El healthcheck de Kafka arranca una JVM en cada comprobación y puede marcar el broker como `unhealthy` aunque funcione.
- **Mediciones de rendimiento en una sola máquina:** k6 comparte CPU y memoria con los servicios, y las corridas idénticas varían hasta 2,6 veces. Las cifras de la sección Rendimiento comparan rondas entre sí; no son una capacidad de producción.
- **Hilos virtuales en `customer-service` sin medir:** las rondas solo cargan ese servicio durante la siembra. Con 1 CPU hay un único hilo de plataforma que ejecuta los hilos virtuales, y BCrypt lo ocupa varias decenas de milisegundos por cada alta sin cederlo; con muchas altas concurrentes frenaría las demás peticiones y el relay del outbox. Queda pendiente un escenario de altas concurrentes; si empeorara, se asignaría más de 1 CPU al servicio o se limitaría la concurrencia del hash.
- **`BaseDatos.sql` es una alternativa a Flyway:** si se carga y después se arrancan los servicios sobre la misma base, Flyway encuentra tablas sin su historial y no arranca.
