# Selassie's Table API Tests

This Maven project uses REST Assured and JUnit 5 to test the running Selassie's Table API through HTTP. It does not contain or modify the API source code.

## Current status

The local suite has 48 tests covering table operations, availability, reservation CRUD, retry safety, and reservation conflicts. A fresh `mvn --batch-mode clean verify` run completed with all 48 tests passing. Maven writes Allure result files; report generation is a separate CLI step.

The Docker image builds and runs the 48-test suite successfully against the local API. GitHub Actions passed on `main` before GitHub Pages deployment was added. The Pages deployment needs a `main` run after selecting GitHub Actions as the Pages source.

## API coverage

The suite exercises:

- Table list, get, create, update, and retire operations.
- Availability for free and occupied slots, capacity limits, and invalid query parameters.
- Reservation list, date filter, get, create, update, and cancel operations.
- Validation failures, unknown resources, capacity conflicts, and occupied-slot conflicts.
- Same-key reservation retry, changed-body key reuse, and different-key double-booking prevention.

The mandatory reservation proofs have display names `TC-RES-RETRY-001` and `TC-RES-CONFLICT-001`. The separate changed-body check is `TC-RES-RETRY-002`. See [`TESTPLAN.md`](TESTPLAN.md) for the scenario list and rationale.

## Prerequisites

- Java 21
- Maven
- A running Selassie's Table API and its PostgreSQL database for local test runs
- Docker for container runs

Start PostgreSQL and the API using the API project instructions. The API reads `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`; keep local credentials in your environment or an untracked local `.env` file.

## Run locally

From the repository root, run:

```text
mvn clean verify
```

The test base URL defaults to `http://localhost:8080`. Override it with the `API_BASE_URL` environment variable or the `api.base.url` Maven system property. Test data is created through the public API and cleaned up after each test.

Maven writes Allure results to `target/allure-results/`. Install the pinned Allure CLI and generate the report separately:

```text
npm install --global allure@3.33.0
allure generate target/allure-results --output target/allure-report --clean
```

The HTML report is written to `target/allure-report/`.

## Run in Docker

Build the test-runner image:

```text
docker build -t selassies-table-api-tests .
```

With the API running on the host, run the tests from the container:

```text
docker run --rm --add-host=host.docker.internal:host-gateway --volume "$PWD/target:/workspace/target" -e API_BASE_URL=http://host.docker.internal:8080 selassies-table-api-tests
```

The container removes previous Allure result files from the mounted `target` directory, runs `mvn verify`, and exits unsuccessfully when a test fails. Maven writes fresh `allure-results` to the mounted directory but does not install the Allure CLI or generate the HTML report. The API and PostgreSQL must already be running and reachable at `API_BASE_URL`.

## GitHub Actions

`.github/workflows/api-tests.yml` runs on every push and can also be started manually. It checks out this test project and the API project, starts a temporary PostgreSQL service, applies the API's `db/schema.sql`, starts the API, waits for `/v3/api-docs`, and runs the tests. A separate step installs the pinned Allure CLI and generates the HTML report from `target/allure-results`. Test and report files are uploaded as the `api-test-reports` artifact. On `main`, the workflow also uploads the complete `target/allure-report/` directory and deploys it to GitHub Pages. It publishes the report even when the test step fails, provided Allure results were produced.

Configure the following in the test repository's **Settings → Secrets and variables → Actions**:

| Name | Type | Value |
|---|---|---|
| `API_REPOSITORY` | Repository variable | API repository in `owner/repository` form |
| `API_REF` | Optional repository variable | API branch or tag; defaults to `main` |
| `API_TEST_DB_PASSWORD` | Repository secret | Password for the temporary CI PostgreSQL service |
| `API_REPOSITORY_TOKEN` | Optional repository secret | Read-only token if the API repository is private and the workflow token cannot read it |

Select **Settings → Pages → Build and deployment → Source → GitHub Actions**. After that setting is saved, push or rerun a workflow on `main` to verify the Pages artifact and deployment. GitHub displays the published URL in the `github-pages` environment for that run; add the confirmed URL here after the deployment succeeds. Review the report contents before sharing the URL; Pages visibility depends on the repository's plan and settings.

## One improvement beyond the brief

### Privacy-safe failure diagnostics

The brief asks for a readable pass/fail report, but a status alone often does not explain why an API test failed. When a test method fails, the REST Assured filter records its HTTP exchange and the JUnit extension attaches that exchange to the Allure result. The attachment includes the route, request content type and body, response status, selected response headers, and response body. Before attaching it, the filter replaces `guestName` and `phone` values with `[REDACTED]`.

This gives the maintainer concrete evidence for diagnosing a failed request while reducing the chance that guest contact details appear in a report shared with the team. It improves investigation of booking failures without changing the API or its behavior. Guest name, phone, and email values are redacted. A controlled failure with no HTTP exchange also produces a short context attachment; this path has been verified locally.

## Test note and limitations

The suite checks the current HTTP contract and business rules, not load or performance behavior. Reservation history has no public API endpoint and is not directly inspected. Future waitlist fields are not compared as whole-response JSON, so adding unrelated fields should not break these assertions.

## Deliverables

- [`TESTPLAN.md`](TESTPLAN.md)
- [`pom.xml`](pom.xml)
- [`Dockerfile`](Dockerfile)
- [GitHub Actions workflow](.github/workflows/api-tests.yml)
- [Table tests](src/test/java/com/selassies/table/tests/TableApiTest.java)
- [Availability tests](src/test/java/com/selassies/table/tests/AvailabilityApiTest.java)
- [Reservation tests](src/test/java/com/selassies/table/tests/ReservationApiTest.java)
- [Allure configuration](src/test/resources/allure.properties)
