# Selassie's Table API Tests

This repository contains REST Assured integration tests for the Selassie's Table API. The project sends HTTP requests to the API and verifies its responses. The test project remains separate from the API repository and does not modify the API source code.

## Project status

The repository currently contains the Maven test-project configuration and the API test plan. Test classes, container orchestration, GitHub Actions, and Allure reporting remain separate implementation tasks.

The test plan is available in [`TESTPLAN.md`](TESTPLAN.md).

## Technology stack

The project uses:

- Java 21
- Maven
- JUnit 5
- REST Assured 6.0.1
- Spring Boot parent 4.1.2 for dependency and plugin management

## Test scope

The test suite covers every endpoint currently exposed by the Selassie's Table API:

| Method | Endpoint |
|---|---|
| `GET` | `/api/tables` |
| `GET` | `/api/tables/{id}` |
| `POST` | `/api/tables` |
| `PUT` | `/api/tables/{id}` |
| `DELETE` | `/api/tables/{id}` |
| `GET` | `/api/availability` |
| `GET` | `/api/reservations` |
| `GET` | `/api/reservations/{id}` |
| `POST` | `/api/reservations` |
| `PUT` | `/api/reservations/{id}` |
| `DELETE` | `/api/reservations/{id}` |

The suite covers successful operations, validation failures, unknown resources, response contracts, response headers, table-capacity conflicts, occupied reservation slots, idempotent retries, and cancellation or retirement behavior.

The suite includes two key business proofs:

1. A repeated reservation request with the same `Idempotency-Key` returns the same resource and creates only one active reservation.
2. A second reservation for the same table, date, and time returns `409 Conflict` when it uses a different idempotency key.

## Test-data strategy

The isolated API test environment initializes the database separately. The tests do not depend on fixed database IDs or on a particular order of existing records.

Each scenario creates the data it needs through the public API. Test helpers generate unique table labels, reservation details, dates, times, and idempotency keys. This approach keeps the tests independent and prevents one test run from creating conflicts with another run.

The tests use API calls for setup and cleanup instead of direct database writes. Cleanup cancels created reservations and retires created tables after their reservations are cancelled. Cleanup failures remain visible and do not replace the original test failure.

## Running the tests

### Prerequisites

The test environment provides:

- Java 21 or a compatible JDK
- Maven 3.9 or later
- PostgreSQL
- A running Selassie's Table API instance

The test configuration uses `API_BASE_URL` to identify the API address. Individual tests do not contain an environment-specific host.

### Execute the Maven test phase

The developer runs the following command from the repository root:

```bash
mvn test
```

The command compiles the project and executes the JUnit 5 test suite when test classes are present.

## Test conventions

The tests follow these conventions:

- Each test proves one behavior.
- Each test name describes the behavior and expected result.
- REST Assured uses the `given`, `when`, and `then` structure.
- Assertions verify status codes, response bodies, required headers, and relevant error fields.
- Test data uses generated values instead of fixed IDs.
- Create requests use unique idempotency keys except in retry-specific scenarios.
- Assertions do not compare dynamic timestamps or complete raw JSON strings.
- Tests do not depend on execution order.
- Setup and cleanup failures remain observable.

## Test environment

The target environment contains an isolated PostgreSQL database and a running Selassie's Table API instance. The containerized environment starts the required services and waits for the API to become ready before the test suite runs.

The API exposes its OpenAPI document at:

```text
/v3/api-docs
```

The test project uses the API contract and the behavior defined in [`TESTPLAN.md`](TESTPLAN.md) as the source for endpoint and assertion coverage.

## Continuous integration and reporting

The GitHub Actions workflow runs the automated suite on every push after the CI workflow is implemented. The workflow starts the isolated services, waits for API readiness, runs the tests, generates Allure results and the readable Allure report, uploads the report artifacts, and performs cleanup after test failures.

Failed tests remain visible in the Allure results. The workflow does not use `continue-on-error` to conceal failed test outcomes.

## Repository contribution flow

The repository uses GitHub Flow:

1. A focused branch starts from `main`.
2. Each branch contains one logically related change.
3. The developer runs the relevant checks locally.
4. The developer reviews the diff and test output.
5. A pull request targets `main`.
6. The change enters `main` after the required checks pass.

The repository owner controls commits, branch pushes, and Git history changes.

## Related documentation

- [`TESTPLAN.md`](TESTPLAN.md) — endpoint coverage, scenarios, assertions, data strategy, and CI/reporting requirements.
- Selassie's Table API repository — source application, OpenAPI contract, PostgreSQL schema, and runtime configuration.
