# Selassie's Table API Test Plan

## Introduction

This plan describes the black-box REST Assured and JUnit 5 suite for the running Selassie's Table API. Tests send HTTP requests to the application and assert the current OpenAPI contract. The API source is not modified by this project.

## Tools

| Tool | Use |
|---|---|
| Maven | Compile and run the suite with `mvn clean verify`; write Allure results without generating a report |
| JUnit 5 | Discover and execute independent test cases |
| REST Assured | Send requests and assert status, headers, and response fields |
| Allure | Produce test results and, through a separate CLI step, an HTML report; attach sanitized exchanges on test failure |
| Docker | Run the Maven test project in a Java 21 container |
| GitHub Actions | Start the CI database and API, run tests on pushes, and upload reports |

## Test scope

The separate REST Assured project tests the running Selassie's Table API through HTTP. The API source is not modified for testing.

The suite covers every endpoint exposed by the API:

| Method | Endpoint | Behavior |
|---|---|---|
| GET | `/api/tables` | Lists active tables |
| GET | `/api/tables/{id}` | Reads a table |
| POST | `/api/tables` | Creates a table |
| PUT | `/api/tables/{id}` | Updates a table |
| DELETE | `/api/tables/{id}` | Retires a table |
| GET | `/api/availability` | Finds available tables |
| GET | `/api/reservations` | Lists active reservations |
| GET | `/api/reservations/{id}` | Reads a reservation |
| POST | `/api/reservations` | Creates or replays a reservation |
| PUT | `/api/reservations/{id}` | Updates a reservation |
| DELETE | `/api/reservations/{id}` | Cancels a reservation |

The tests cover successful requests, invalid input, unknown resources, table-capacity conflicts, occupied-slot conflicts, idempotent retries, response headers, and response bodies.

REST Assured and JUnit 5 provide the automated suite.

## Test approach

The tests use the REST Assured `given / when / then` structure. Each test focuses on one behavior and uses a name that states what it proves.

The suite uses:

- a configurable `API_BASE_URL`;
- generated test data instead of fixed database IDs;
- unique idempotency keys for new create requests;
- future dates and valid times for reservation scenarios;
- public API calls for setup and cleanup;
- contract-focused assertions instead of complete raw JSON string comparisons.

The tests are independent. Each test creates or identifies the data it needs and does not depend on another test running first.

The GitHub Actions workflow has completed successfully on `main` against the API repository. GitHub Pages deployment was added afterward and still needs a successful `main` run after the repository Pages source is set to GitHub Actions.

## Test data

The tests create a unique table through `POST /api/tables` and use the returned table ID for reservation scenarios. Reservation dates, times, guest details, and idempotency keys are generated for each scenario so that previous runs do not cause false conflicts.

Created reservations are cancelled during cleanup. Created tables are retired after their reservations are cancelled. A failed cleanup is reported as a test lifecycle failure.

The PostgreSQL test database is isolated from any developer database and is initialized from the API repository's `db/schema.sql`.

## Contract assertions

The tests assert the exact status code for each scenario. Successful creation tests also assert the `Location` header and verify that it identifies the resource returned in the response body.

The reservation response contains these contract fields:

```json
{
  "id": 1,
  "tableId": 1,
  "date": "2035-06-18",
  "time": "19:15:00",
  "partySize": 2,
  "guestName": "API Test Guest",
  "phone": "+233 20 123 4567"
}
```

The table response contains `id`, `label`, `seats`, and `area`.

Error responses contain the shared fields:

```json
{
  "timestamp": "2035-06-18T19:15:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Invalid request",
  "fields": {}
}
```

Error tests verify the status, error fields, message presence, and relevant entries in `fields`. They do not compare dynamic timestamps or complete raw JSON strings.

The assertions check the fields required by the current contract. Additional fields introduced by a future waitlist feature do not break unrelated reservation tests.

## Table endpoint scenarios

| ID | Request | Scenario | Expected result |
|---|---|---|---|
| `TC-TABLE-GET-001` | `GET /api/tables` | Lists active tables | `200` with table response objects |
| `TC-TABLE-GET-002` | `GET /api/tables/{id}` | Reads an existing table | `200` with the requested table |
| `TC-TABLE-GET-003` | `GET /api/tables/{id}` | Uses a non-numeric ID | `400` with the error contract |
| `TC-TABLE-GET-004` | `GET /api/tables/{id}` | Reads an unknown table | `404` with the error contract |
| `TC-TABLE-POST-001` | `POST /api/tables` | Creates a valid table with `Idempotency-Key` | `201`, `Location`, and a complete table body |
| `TC-TABLE-POST-002` | `POST /api/tables` twice | Repeats the same body with the same key | Both responses replay the same table and `Location` |
| `TC-TABLE-POST-003` | `POST /api/tables` | Reuses a successful key with a different body | `409` with the error contract |
| `TC-TABLE-POST-004` | `POST /api/tables` | Submits invalid table data | `400` with relevant field errors |
| `TC-TABLE-POST-005` | `POST /api/tables` | Omits, blanks, or exceeds the key length | `400` with the relevant header error |
| `TC-TABLE-PUT-001` | `PUT /api/tables/{id}` | Updates an existing table | `200` with the updated table |
| `TC-TABLE-PUT-002` | `PUT /api/tables/{id}` | Submits invalid table data | `400` with relevant field errors |
| `TC-TABLE-PUT-003` | `PUT /api/tables/{id}` | Updates an unknown table | `404` with the error contract |
| `TC-TABLE-PUT-004` | `PUT /api/tables/{id}` | Reduces capacity below an active reservation | `409`; the table remains unchanged |
| `TC-TABLE-DELETE-001` | `DELETE /api/tables/{id}` | Retires an active table | `204`; later GET returns `404` |
| `TC-TABLE-DELETE-002` | `DELETE /api/tables/{id}` | Uses a non-numeric ID | `400` with the error contract |
| `TC-TABLE-DELETE-003` | `DELETE /api/tables/{id}` | Retires an unknown or retired table | `404` with the error contract |

## Availability endpoint scenarios

| ID | Request | Scenario | Expected result |
|---|---|---|---|
| `TC-AVAIL-001` | `GET /api/availability` | Finds tables that fit an available slot | `200` with suitable tables |
| `TC-AVAIL-002` | `GET /api/availability` | Queries a slot occupied by an active reservation | `200`; the occupied table is absent |
| `TC-AVAIL-003` | `GET /api/availability` | Requests more seats than available | `200` with an empty array |
| `TC-AVAIL-004` | `GET /api/availability` | Uses zero or negative `partySize` | `400` with `fields.partySize` |
| `TC-AVAIL-005` | `GET /api/availability` | Omits or corrupts `date` | `400` with the date error |
| `TC-AVAIL-006` | `GET /api/availability` | Omits or corrupts `time` | `400` with the time error |

Availability is a snapshot, not a reservation hold. The reservation create endpoint remains responsible for rejecting a slot that becomes occupied after an availability request.

## Reservation read scenarios

| ID | Request | Scenario | Expected result |
|---|---|---|---|
| `TC-RES-GET-001` | `GET /api/reservations` | Lists active reservations | `200` with reservation response objects |
| `TC-RES-GET-002` | `GET /api/reservations?date={date}` | Filters by a valid date | `200`; returned reservations match the date |
| `TC-RES-GET-003` | `GET /api/reservations?date={date}` | Uses an invalid date | `400` with `fields.date` |
| `TC-RES-GET-004` | `GET /api/reservations/{id}` | Reads an existing reservation | `200` with the complete reservation |
| `TC-RES-GET-005` | `GET /api/reservations/{id}` | Uses a non-numeric ID | `400` with `fields.id` |
| `TC-RES-GET-006` | `GET /api/reservations/{id}` | Reads an unknown reservation | `404` with the error contract |
| `TC-RES-GET-007` | `GET /api/reservations/{id}` | Reads a cancelled reservation | `404` with the error contract |

## Reservation creation scenarios

| ID | Request | Scenario | Expected result |
|---|---|---|---|
| `TC-RES-POST-001` | `POST /api/reservations` | Creates a valid reservation | `201`, `Location`, and a complete reservation body |
| `TC-RES-POST-002` | `POST /api/reservations` | Omits `Idempotency-Key` | `400` with the missing-header error |
| `TC-RES-POST-003` | `POST /api/reservations` | Uses a blank or overlong key | `400` with the relevant error |
| `TC-RES-POST-004` | `POST /api/reservations` | Submits invalid reservation data | `400` with relevant field errors |
| `TC-RES-POST-005` | `POST /api/reservations` | Uses an unknown table ID | `404` with the error contract |
| `TC-RES-POST-006` | `POST /api/reservations` | Uses a party size above table capacity | `409` with the capacity conflict |
| `TC-RES-RETRY-001` | `POST /api/reservations` twice | Repeats the same body with the same key | Both responses are `201`; bodies and `Location` values match; one active reservation exists |
| `TC-RES-RETRY-002` | `POST /api/reservations` | Reuses a successful key with a different body | `409`; no second reservation is created |
| `TC-RES-CONFLICT-001` | `POST /api/reservations` twice | Uses different keys for the same table, date, and time | First request succeeds; second request returns `409` |

## Reservation update scenarios

| ID | Request | Scenario | Expected result |
|---|---|---|---|
| `TC-RES-PUT-001` | `PUT /api/reservations/{id}` | Updates an active reservation | `200` with the updated reservation |
| `TC-RES-PUT-002` | `PUT /api/reservations/{id}` | Submits invalid reservation data | `400` with relevant field errors |
| `TC-RES-PUT-003` | `PUT /api/reservations/{id}` | Uses a non-numeric ID | `400` with `fields.id` |
| `TC-RES-PUT-004` | `PUT /api/reservations/{id}` | Updates an unknown reservation | `404` with the error contract |
| `TC-RES-PUT-005` | `PUT /api/reservations/{id}` | Updates to an occupied table slot | `409` with the error contract |
| `TC-RES-PUT-006` | `PUT /api/reservations/{id}` | Uses a party size above table capacity | `409` with the capacity conflict |
| `TC-RES-PUT-007` | `PUT /api/reservations/{id}` | Uses an unknown or retired table | `404` with the error contract |

## Reservation cancellation scenarios

| ID | Request | Scenario | Expected result |
|---|---|---|---|
| `TC-RES-DELETE-001` | `DELETE /api/reservations/{id}` | Cancels an active reservation | `204`; later GET returns `404` |
| `TC-RES-DELETE-002` | `DELETE /api/reservations/{id}` | Uses a non-numeric ID | `400` with `fields.id` |
| `TC-RES-DELETE-003` | `DELETE /api/reservations/{id}` | Cancels an unknown reservation | `404` with the error contract |
| `TC-RES-DELETE-004` | `DELETE /api/reservations/{id}` | Cancels an already cancelled reservation | `404` with the error contract |

## Mandatory business proofs

### Retry-safe reservation creation

`TC-RES-RETRY-001` proves that a repeated create request is safe.

The test sends the same valid reservation body twice with the same `Idempotency-Key`. Both responses are `201 Created`. Their bodies and `Location` headers identify the same reservation. A date-filtered reservation query confirms that the request creates only one active reservation.

The test fails if the second request creates another reservation or returns a different resource.

`TC-RES-RETRY-002` separately verifies that reusing a successful key with a different request body returns `409 Conflict`.

### Double-booking prevention

`TC-RES-CONFLICT-001` proves that a table already taken for a requested slot is rejected.

The test creates one reservation for a table, date, and time. It then sends another reservation for the same table and slot with a different idempotency key. The second request returns `409 Conflict` with the complete error response. The first reservation remains the only active reservation for that slot.

The test fails if the API accepts both reservations.

## CI and reporting behavior

The Docker image contains the test project and runs `mvn verify` against an API URL supplied at runtime. It clears old Allure results from the mounted output directory before the run. It does not contain the API, database, or Allure CLI. Maven writes fresh `target/allure-results`; report generation is not part of container startup.

The GitHub Actions workflow is configured to run on every push. It checks out the API repository specified by the `API_REPOSITORY` Actions variable, starts a temporary PostgreSQL service, initializes it from `db/schema.sql`, starts the API, waits for readiness, and runs the REST Assured suite. It then installs the pinned Allure CLI with Node and generates the HTML report in a separate step. The `API_TEST_DB_PASSWORD` secret supplies the service password. A private API repository may also require `API_REPOSITORY_TOKEN`.

The workflow generates the Allure report and uploads it with Surefire results even after test failures. On `main`, it also uploads the complete report directory as a GitHub Pages artifact and deploys it to the `github-pages` environment when that artifact is available. The Maven test step remains failed on a test failure, even if the report is deployed. Pages deployment is limited to `main` so feature-branch runs do not replace the published report. The test workflow passed before Pages was added; the Pages deployment still needs its first `main` run.

`mvn --batch-mode clean verify` completed with 48 tests passing, no failures, and no errors. Maven writes Allure result files only. The separate Allure CLI report generation and Docker container execution have both been verified. A controlled local failure confirmed the Allure attachment is created even when no HTTP exchange was recorded. The Pages deployment still needs a successful `main` run after the Pages source setting is saved.

## Test note

The suite covers table CRUD, availability, reservation CRUD, validation errors, missing resources, capacity conflicts, retry-safe reservation creation, and rejection of a second booking for an occupied slot. It does not test load or performance behavior, and it does not inspect reservation history because the API has no history endpoint. The suite does not test authentication because the current API contract does not define it.

## Rationale

The scenarios focus on risks that could disrupt restaurant operations: invalid booking data, duplicate client retries, double bookings, capacity mismatches, missing resources, and updates or cancellations that do not take effect. Assertions check the response contract and resulting public API state so a status-only response cannot hide an incorrect operation. Requests use unique test data and future dates to avoid dependence on seeded IDs and execution order.

Response assertions check only fields in the current contract rather than complete raw JSON payloads. This allows unrelated response fields to be introduced for the planned waitlist feature without requiring changes to existing reservation scenarios.

## Future waitlist changes

If waitlist endpoints are added, they receive separate test cases and are added to this plan without rewriting unrelated reservation tests.

## Plan maintenance

This file stays at the repository root and is committed before the first test-code commit. It is updated when the endpoint set, response contract, test scenarios, or test environment changes.
