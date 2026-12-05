# b2b-oms

Orders service. It consumes order commands from Kafka and exposes order queries.

## Local run

    make infra-up        # from the colima folder: database, storage and Kafka
    ./mvnw spring-boot:run

It also needs `b2b-auth` (tokens) and `b2b-pim` (stock) running. In production set `SPRING_PROFILES_ACTIVE=prod`,
`OMS_DB_PASSWORD`, `KAFKA_BOOTSTRAP_SERVERS`, `AUTH_BASE_URL`, `B2B_OMS_CLIENT_SECRET` and `PIM_BASE_URL`.

## Tests

    make test       # unit and component tests
    make test-u     # unit tests only
    make test-ct    # component tests only (needs Docker)

## Contracts

- `contracts/oms-order-commands.yaml`: Kafka commands from b2b-bff and their replies (AsyncAPI).
- `contracts/oms-orders.yaml`: order queries (OpenAPI).
- `contracts/auth-token.yaml`: copy of the one in `b2b-auth`, which owns it.
