# Core bancario en microservicios

Solución de core bancario compuesta por dos microservicios Spring Boot: `customer-service` gestiona clientes y `account-service` gestiona cuentas, movimientos y reportes. Los servicios se comunican de forma asíncrona mediante eventos publicados en Kafka.

## Requisitos

- Java 25
- Docker con Docker Compose v2

No se requiere instalar Maven: el repositorio incluye Maven Wrapper (`./mvnw`).

## Ejecución local

```bash
cp .env.example .env
docker compose up -d
./mvnw verify
```
