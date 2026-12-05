# b2b-oms

Orders service. It consumes order commands from Kafka and exposes order queries.

## Local run

    make infra-up        # from the colima folder: database, storage and Kafka
    ./dev-keys.sh        # creates keys/ (ignored by git), once; b2b-pim reads the public one
    ./mvnw spring-boot:run

It also needs `b2b-pim` running to reserve stock. In production set `SPRING_PROFILES_ACTIVE=prod`,
`OMS_DB_PASSWORD`, `KAFKA_BOOTSTRAP_SERVERS`, `PIM_BASE_URL`, `BFF_PUBLIC_KEY_LOCATION` and
`OMS_PRIVATE_KEY_LOCATION`.

## Tests

    make test       # unit and component tests
    make test-u     # unit tests only
    make test-ct    # component tests only (needs Docker)

## Contracts

- `contracts/oms-order-commands.yaml`: Kafka commands from b2b-bff and their replies (AsyncAPI).
- `contracts/oms-orders.yaml`: order queries (OpenAPI).
