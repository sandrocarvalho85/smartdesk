# SmartDesk — IT Helpdesk

SmartDesk is a REST application for reporting and resolving IT incidents. A requester can follow a ticket from the initial report to the technician's resolution. Both services run independently with Java 21 and Spring Boot. Use the web dashboard to work with tickets or Postman to inspect the REST API.

[Setup](#setup) · [Run with Docker Compose](#run-with-docker-compose) · [API walkthrough](#api-walkthrough) · [Tests and CI](#tests-and-ci) · [IntelliJ](#run-with-intellij-or-java)

## Repository layout

- `backend/user-service` and `backend/ticket-service` are independent Maven applications.
- `backend/docker` contains database initialization scripts. `backend/scripts` contains the key generator and PostgreSQL test.
- [Frontend](frontend/README.md) uses both APIs. Open http://127.0.0.1:8080/ after starting Compose. The image includes Node.js 24. Ticket changes are persisted.
- `docs`, Docker Compose, the environment template and CI configuration are shared at the repository root.

For a portable source snapshot use `git archive --format=zip --prefix=SmartDesk/ -o ../SmartDesk.zip HEAD` after committing the desired version. Extract the entire archive. Recreate local credentials and keys following Setup. Neither PostgreSQL volumes nor local secrets belong in the archive.

## Five main use cases

| Task             | Who                 | Result                                                                                                    |
|------------------|---------------------|-----------------------------------------------------------------------------------------------------------|
| Sign in          | Both roles          | Obtain a signed access token valid for 15 minutes.                                                        |
| Open a ticket    | USER                | Record an incident with a title and description.                                                          |
| Consult tickets  | Both roles          | Read a list, ticket details and status history. Users see their own tickets. Technicians see all tickets. |
| Claim a ticket   | TECHNICIAN          | Become the assignee and move an open ticket to IN_PROGRESS.                                               |
| Resolve a ticket | Assigned TECHNICIAN | Record the solution and move the ticket to RESOLVED.                                                      |

## Services and data ownership

The [technical decisions and limitations](docs/technical-decisions.md) explain the service boundaries, access rules, concurrent ticket claims, test coverage and local deployment.

The [Database per Service note](docs/database-per-service.md) traces a ticket assignment across the two services and explains what happens when account verification is unavailable.

![SmartDesk architecture showing five containers, the browser proxy, both REST calls between services and two PostgreSQL databases](docs/architecture.svg)

[Open the full-size architecture diagram](docs/architecture.svg)

1. The browser connects to [SmartDesk Web](http://127.0.0.1:8080/). The Node.js server delivers the interface and forwards login to User Service on port 8081. The browser holds the signed JWT in memory.
2. The browser sends the token with protected requests. The proxy routes ticket operations to Ticket Service on port 8082. Each Java service validates the JWT and enforces its own access rules.
3. To show names, User Service requests the caller's visible tickets from Ticket Service. It looks up account names in its own database. See [display names](docs/api.md#read-display-names).
4. Before a claim, Ticket Service asks User Service to confirm the technician's current identity. If verification is unavailable, the claim returns 503 and the ticket stays unchanged.

Postman can call the published API ports directly. The walkthrough below uses those ports.

| Application                                      | Host URL              | PostgreSQL 17 database | Host port | Application role |
|--------------------------------------------------|-----------------------|------------------------|-----------|------------------|
| [User Service](backend/user-service/pom.xml)     | http://localhost:8081 | smartdesk_users        | 5433      | smartdesk_user   |
| [Ticket Service](backend/ticket-service/pom.xml) | http://localhost:8082 | smartdesk_tickets      | 5434      | smartdesk_ticket |

SmartDesk uses **Database per Service**. User Service owns accounts and issues JWTs. Ticket Service owns tickets and their history. Each service runs its own Flyway migrations and validates its JPA mappings with Hibernate. Ticket Service stores account IDs as external references and calls User Service over HTTP to verify a technician before assignment. This keeps database schemas independent but makes assignment depend on User Service availability.

## Relational model

![User accounts in one database and the one-to-many relationship between tickets and history in the other](docs/er-diagram.svg)

[Open the full-size ER diagram](docs/er-diagram.svg) · [User migration](backend/user-service/src/main/resources/db/migration/V1__create_user_accounts.sql) · [Ticket migration](backend/ticket-service/src/main/resources/db/migration/V1__create_tickets_and_history.sql)

- **Accounts.** Each account has a unique, lowercase, trimmed email and a role of `USER` or `TECHNICIAN`. New accounts default to active.
- **Tickets.** A requester can open multiple tickets. An open ticket has no assignee. A ticket in progress requires an assignee. Resolution also requires a solution and a timestamp. The `version` column supports optimistic locking.
- **History.** The foreign key `ticket_history.ticket_id → tickets.id` links each event to exactly one ticket. SQL permits zero or more events per ticket. The application creates the first event in the same transaction as the ticket, so the normal lifecycle starts with one event. Only that event has a null previous status.
- **Account references.** The requester, optional assignee and history actor IDs refer to accounts owned by User Service. Ticket Service uses verified identities without joining the two databases.

## Course modules in SmartDesk

| Module                 | Where to see it                                                                                                                                                                                                                                                                                                                                                        |
|------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 01 · Java              | [Ticket](backend/ticket-service/src/main/java/pt/ulusofona/smartdesk/ticket/domain/Ticket.java) uses an enum, a history collection and domain exceptions to enforce the ticket lifecycle.                                                                                                                                                                              |
| 02 · Spring Boot       | [TicketController](backend/ticket-service/src/main/java/pt/ulusofona/smartdesk/ticket/controller/TicketController.java) validates request records and delegates business rules to injected services. [ApiExceptionHandler](backend/ticket-service/src/main/java/pt/ulusofona/smartdesk/ticket/error/ApiExceptionHandler.java) maps failures to HTTP responses.         |
| 03 · JPA and Hibernate | The [relational model](#relational-model) links tickets to events. [TicketService](backend/ticket-service/src/main/java/pt/ulusofona/smartdesk/ticket/service/TicketService.java) saves changes and history in one transaction.                                                                                                                                        |
| 04 · Testing           | [UserAccountServiceTests](backend/user-service/src/test/java/pt/ulusofona/smartdesk/user/service/UserAccountServiceTests.java) isolate the repository with Mockito. [Spring context tests](backend/ticket-service/src/test/java/pt/ulusofona/smartdesk/ticket/TicketServiceApplicationTests.java) check web components, persistence and Flyway with JUnit and AssertJ. |
| 05 · Security          | The [access matrix](docs/security.md) explains how JWT validation, roles and ownership protect each operation.                                                                                                                                                                                                                                                         |
| 06 · Microservices     | [Database per Service](docs/database-per-service.md) keeps account data private while allowing technician verification through REST.                                                                                                                                                                                                                                   |
| 07 · Containers and CI | [Compose](docker-compose.yml) starts five containers. [GitHub Actions](.github/workflows/ci.yml) builds and tests each application independently.                                                                                                                                                                                                                      |

## Setup

These instructions use Windows PowerShell from the repository root. Start Docker Desktop in Linux container mode. Install Git, JDK 21 with `JAVA_HOME` pointing to the JDK, and Docker Compose with support for `--wait`. The included Maven Wrappers download Maven 3.9.16. Allow internet access for the first build and image pulls. Postman is optional.

```powershell
git clone --branch codex/frontend-integration https://github.com/sandrocarvalho85/smartdesk.git
cd smartdesk
```

If you have the project folder or extracted ZIP, skip cloning and open its root in PowerShell.

### Automatic startup on Windows

With JDK 21, JAVA_HOME and Docker Desktop ready, run this from the project root instead of the manual setup below.

```powershell
.\Start-SmartDesk.ps1
```

The script checks prerequisites, creates a missing `.env` with eight random passwords on a fresh installation, generates or verifies the default JWT keys under `%USERPROFILE%\.smartdesk\keys`, runs both Maven verification builds and starts the five containers. It waits for their health checks and opens the published frontend URL. Pass `-NoBrowser` to print the URL without opening a browser. Use the manual setup for custom key directories.

Sign in with `ana@smartdesk.test` or `carlos@smartdesk.test` using the matching `DEMO_ANA_PASSWORD` or `DEMO_CARLOS_PASSWORD` in the local `.env`. Keep the file private. The script reuses existing settings and keys. If a database volume exists but the file is missing, restore the original credentials. An existing incomplete file must be filled in manually. To change the frontend port, set `$env:FRONTEND_PORT = '18080'` before running the script.

### Manual setup

Check your environment before building.

```powershell
java -version
javac -version
docker version
docker compose version
if (!(Test-Path .env)) { Copy-Item .env.example .env }
```

### Local credentials

Edit only your local `.env` file. Fill all eight password fields listed in [the template](.env.example). Compose validates them even for database-only startup. Use distinct random passwords. A 32-character alphanumeric value per entry avoids quoting differences between Compose and Spring properties. Keep the file, tokens and private keys out of Git.

| Database  | Administrator password   | Application password |
|-----------|--------------------------|----------------------|
| user-db   | USER_DB_ADMIN_PASSWORD   | USER_DB_PASSWORD     |
| ticket-db | TICKET_DB_ADMIN_PASSWORD | TICKET_DB_PASSWORD   |

Reserve administrator credentials for PostgreSQL initialization. Demo passwords must fit within 72 UTF-8 bytes.

| Email                 | Role       | Password variable    |
|-----------------------|------------|----------------------|
| ana@smartdesk.test    | USER       | DEMO_ANA_PASSWORD    |
| bruno@smartdesk.test  | USER       | DEMO_BRUNO_PASSWORD  |
| carlos@smartdesk.test | TECHNICIAN | DEMO_CARLOS_PASSWORD |
| diana@smartdesk.test  | TECHNICIAN | DEMO_DIANA_PASSWORD  |

Compose enables the `demo` profile. It inserts missing accounts with BCrypt password hashes. Existing accounts keep their roles and passwords. PostgreSQL initialization scripts run only on empty volumes. Changing `.env` alone does not reset existing database or account passwords.

### Local JWT keys

From the repository root in PowerShell, with `JAVA_HOME` pointing to JDK 21, run the first command only if you have no key pair. For an existing installation, run only the second command to verify the pair.

```powershell
& "$env:JAVA_HOME\bin\java.exe" .\backend\scripts\GenerateJwtKeys.java
& "$env:JAVA_HOME\bin\java.exe" .\backend\scripts\GenerateJwtKeys.java --verify
```

The generator creates a 3072-bit RSA pair under `~/.smartdesk/keys` and refuses to replace an existing directory. It verifies the signature using SHA-256 and rejects a modified message. Keep the unencrypted PKCS#8 private key outside Git and restrict access to its owner.

User Service loads `private.pem` on demand and derives its verification key. Ticket Service uses `public.pem` for verification. Override the paths with `USER_JWT_PRIVATE_KEY_PATH` and `TICKET_JWT_PUBLIC_KEY_PATH` respectively. Use absolute paths with forward slashes in .env files. Restart both services after key rotation.

Compose mounts each key read-only. For a custom key directory, set `SMARTDESK_KEYS_DIR` to an absolute path containing both PEM files. Make sure the mounted files are readable by container UID 10001.

## Run with Docker Compose

Stop any standalone frontend or IntelliJ services using ports 8080, 8081 and 8082. The [Compose file](docker-compose.yml) binds all five host ports to loopback. Run the following steps from the repository root.

### Build and test both JARs

The [User Service Dockerfile](backend/user-service/Dockerfile) and [Ticket Service Dockerfile](backend/ticket-service/Dockerfile) package the JARs from their respective `target` directories. Repeat this step after Java changes. Continue only if both builds report `BUILD SUCCESS`.

```powershell
foreach ($service in 'user-service', 'ticket-service') {
    Push-Location "backend/$service"
    try {
        .\mvnw.cmd verify
        if ($LASTEXITCODE -ne 0) { throw "Build failed for $service" }
    } finally { Pop-Location }
}
```

### Start and check the stack

```powershell
docker compose config --quiet
docker compose up -d --build --wait --wait-timeout 240
docker compose ps
```

Expect five healthy containers. User Service waits for user-db. Ticket Service waits for ticket-db and User Service. Both Java services run as UID 10001 and reach their databases on port 5432. The frontend waits for both APIs and runs as the unprivileged Node.js user.

Open [SmartDesk Web](http://127.0.0.1:8080/) and sign in. The default browser port is 8080. If it is busy, set `FRONTEND_PORT=18080` in `.env` before starting Compose and use http://127.0.0.1:18080/. The frontend forwards API requests to `http://user-service:8081` and `http://ticket-service:8082` on the Compose network. No local Node.js installation is needed for Docker. After frontend changes, run `docker compose up -d --build --wait frontend`.

Open [User Service health](http://localhost:8081/actuator/health) and [Ticket Service health](http://localhost:8082/actuator/health). Both should return `"status": "UP"`. If startup fails, inspect `docker compose ps -a` and `docker compose logs --tail 80 frontend user-service ticket-service`. Check for missing JARs, occupied ports, key paths and mismatched credentials. Redact sensitive values before sharing logs.

### Try the dashboard

1. Sign in as Ana using the [demo accounts](#local-credentials). Choose **Novo chamado**, enter a title and description, and record the new ticket ID.
2. Select **Sair** and sign in as Carlos. Open that ID in **Todos os chamados**, choose **Assumir chamado**, enter a solution and select **Resolver chamado**.
3. Sign back in as Ana. Open the ticket and verify its solution and three history entries. This walkthrough writes to the local ticket database.

### Stop and resume

On Windows, run `.\Stop-SmartDesk.ps1` from the project root with Docker Desktop running. Use the same `COMPOSE_PROJECT_NAME` environment variable as at startup if you set one. The script stops only the five SmartDesk services and checks that none are running. It keeps the containers, database volumes, local `.env` and JWT keys. Running it again is safe. It leaves Docker Desktop and applications launched from IntelliJ running.

Use `.\Start-SmartDesk.ps1` to build and start again. For manual shutdown, run

```powershell
docker compose stop
```

Resume an unchanged stack with `docker compose up -d --wait --wait-timeout 240`. Preserve the named volumes to retain tickets and accounts. To build just one image after packaging its JAR, use `docker compose build user-service` or `docker compose build ticket-service`.

## API walkthrough

See the [security guide and role matrix](docs/security.md) for account permissions, JWT validation, assignment checks and access limitations.

The [REST API reference](docs/api.md) covers all eight endpoints, request validation, permissions, response examples and error handling.

### Sign in

In Postman, choose **POST** `http://localhost:8081/api/auth/login`, **No Auth** and **Body → raw → JSON**. Create a local Vault secret named `DEMO_ANA_PASSWORD` with Ana's original demo password. Postman Vault is separate from the project's `.env` file.

```json
{"email":"ana@smartdesk.test","password":"{{vault:DEMO_ANA_PASSWORD}}"}
```

HTTP 200 returns `accessToken`, `tokenType` (Bearer) and `expiresIn` (900 seconds). Keep tokens private. The RS256 token carries issuer `smartdesk-user-service`, audiences `smartdesk-ticket-service` and `smartdesk-user-service`, account ID as `sub`, stored `role`, issue time and expiry. There is no refresh token. Invalid credentials and inactive accounts return HTTP 401 with the same generic JSON message. Malformed JSON returns 400. Use HTTPS beyond local development.

For each other account, change both the email and the Vault secret name. Send the token for the acting account on every protected request. For JSON requests, use `Content-Type: application/json`.

### Verify identity

Send `GET http://localhost:8081/api/users/me` with `Authorization: Bearer <accessToken>`. In Postman use Authorization → Bearer Token and provide just the token. Do not save live tokens in shared collections.

Example success (200), with an illustrative account ID:

```json
{"id":3,"role":"TECHNICIAN"}
```

Missing or invalid credentials return 401. A valid token for a removed or inactive account or an outdated role returns 403. Both services require their own audience and synchronized clocks.

Before claiming a ticket, TicketAssignmentService forwards the verified technician token to the trusted User Service and checks the ID and role before starting the database transaction. Set `USER_SERVICE_URL` (default `http://127.0.0.1:8081`) only to a trusted destination. Redirects are disabled. `USER_SERVICE_TIMEOUT` defaults to `2s` for connection and response. Identity mismatches deny access (403). Outages and timeouts block assignment (503). Other local token checks may reflect an old role until token expiry.

### Ticket operations

Append each path to `http://localhost:8082`. Send a fresh Bearer token on every request. Use JSON for creation and resolution. IDs below are placeholders. Use the actual ID returned on creation.

| Method | Path                      | Authorization                                    | Success                 |
|--------|---------------------------|--------------------------------------------------|-------------------------|
| POST   | /api/tickets              | USER                                             | 201 and Location header |
| GET    | /api/tickets              | USER sees own tickets, TECHNICIAN sees all       | 200 array               |
| GET    | /api/tickets/{id}         | Requester or TECHNICIAN                          | 200 ticket              |
| GET    | /api/tickets/{id}/history | Requester or TECHNICIAN                          | 200 ordered transitions |
| POST   | /api/tickets/{id}/assign  | Active TECHNICIAN claims an open ticket, no body | 200 updated ticket      |
| PATCH  | /api/tickets/{id}/status  | Assigned TECHNICIAN                              | 200 updated ticket      |

**POST** `http://localhost:8082/api/tickets` as Ana with a title of 5–150 characters and description of 10–4000 characters after trimming:

```json
{"title":"Printer offline","description":"Cannot print monthly reports"}
```

As Carlos, send **POST** `http://localhost:8082/api/tickets/{id}/assign` without a body. Then send **PATCH** `http://localhost:8082/api/tickets/{id}/status` with this body. Only RESOLVED is accepted and resolution must contain 10–4000 characters after trimming.

```json
{"status":"RESOLVED","resolution":"Printer reconnected"}
```

As Ana, read the history and check the newStatus sequence OPEN, IN_PROGRESS, RESOLVED. As Bruno, the ticket and its history should both return 404. Requester, assignee and actor identities are derived from the token.

### Ticket lifecycle

The Ticket Service migration `V1__create_tickets_and_history.sql` creates `tickets` and `ticket_history`. Each ticket starts unassigned in `OPEN`. Claiming it sets the assignee and changes the status to `IN_PROGRESS`. Only the same assignee ID can resolve it, and a resolution is required. `RESOLVED` is final.

Opening, assignment and resolution each append a history entry. The local foreign key links each entry to its ticket. Requester, assignee and actor IDs are external references. The service layer uses verified token identities and enforces roles. JPA optimistic locking rejects updates based on stale versions.

### API errors

Both services return the following JSON structure for handled API errors. The path excludes query parameters. Clients should use the HTTP status for decisions.

```json
{
  "timestamp": "2026-12-17T23:10:00Z",
  "status": 401,
  "error": "Unauthorized",
  "message": "Authentication required or credentials invalid.",
  "path": "/api/tickets/1"
}
```

| HTTP | Meaning                                                                            |
|------|------------------------------------------------------------------------------------|
| 400  | Malformed JSON, invalid ticket fields or invalid path parameters.                  |
| 401  | Invalid login or missing, expired or invalid bearer token.                         |
| 403  | Authenticated account lacks permission for this action.                            |
| 404  | Resource missing or ticket hidden from another requester.                          |
| 409  | Invalid ticket transition or concurrent change. Reload the ticket before retrying. |
| 503  | User Service could not verify the technician. Retry later.                         |

### Verify the Compose stack with Postman

Use the login and ticket examples above with a separate bearer token per account. Keep passwords in Postman Vault and avoid saving token values in shared collections. Use the ID returned by the new request throughout this check.

1. Check both health endpoints (8081 and 8082) for `UP`. Log in as Ana, Bruno, Carlos and Diana on 8081.
2. On 8082, create a ticket as Ana (201). Check that Ana sees it in her list. Bruno must not see it in his list and should receive 404 for both the ticket and its history.
3. Try assigning the ticket as Ana (403), then as Carlos (200). Try resolving it as Diana (403), then as Carlos (200). A second assignment by Carlos should return 409.
4. As Ana, record the resolution and the three history entries, including their IDs, actors and timestamps.
5. Run `docker compose stop` followed by `docker compose up -d --wait --wait-timeout 240`. Check all five services with `docker compose ps`. Refresh expired tokens if necessary.
6. Retrieve the same ticket and history as Ana. Confirm the saved resolution, status `RESOLVED` and unchanged history in order (`OPEN`, `IN_PROGRESS`, `RESOLVED`).

## Tests and CI

### GitHub Actions and local tests

The [SmartDesk CI workflow](.github/workflows/ci.yml) runs on pushes, pull requests targeting main and manual dispatch. In GitHub, open **Actions → SmartDesk CI** and select a run. Check all three independent jobs. **Verify user-service** and **Verify ticket-service** each run the Maven Wrapper on Ubuntu with Temurin 21.

**Verify frontend** installs the locked dependencies with Node.js 24 and pnpm 11, then runs the [browser tests](frontend/README.md#automated-browser-tests) in headless Chromium. Playwright intercepts API calls, so this job needs no running services or credentials. These tests cover the interface independently of the PostgreSQL end-to-end check.

The Maven tests use isolated test data, H2 and test keys. No local .env file, production credentials or running Compose stack is required. To reproduce a job, run `sh ./mvnw --batch-mode --no-transfer-progress verify` in the service directory on Linux or `.\mvnw.cmd verify` on Windows. The PostgreSQL end-to-end check below runs separately.

The Maven suites cover domain rules, persistence, Spring contexts, request validation, signed tokens and authorization. The assignment tests verify optimistic locking and transaction rollback using H2 in PostgreSQL compatibility mode.

### End-to-end test on Windows

Use Java 21 (JAVA_HOME), PowerShell 7.4 or newer, Docker Desktop with the local postgres:17 image, and free ports 18081 and 18082. Build both JARs first. From the repository root, run:

```powershell
docker pull postgres:17
pwsh -NoProfile -File .\backend\scripts\Test-EndToEnd.ps1
```

Run the script in a separate process as shown because it sets test environment variables. It starts two temporary PostgreSQL containers and two local Java processes with disposable credentials and RSA keys. The IntelliJ instances and Compose databases can stay running.

The test logs in four accounts, checks requester isolation and technician permissions, and verifies the resolution and ordered history after restarting Ticket Service. Both services must accept a separate test token during its six-second lifetime and return HTTP 401 after it expires. Normal login tokens still last 900 seconds. Expect `End-to-end checks passed`. The script stops its own processes and containers and removes temporary keys on exit.

## Run with IntelliJ or Java

For local development, keep only the databases in Docker. After setup, run the following from the repository root.

```powershell
docker compose stop ticket-service user-service
docker compose up -d --wait user-db ticket-db
```

Open the root folder in IntelliJ IDEA, select JDK 21 and load [backend/user-service/pom.xml](backend/user-service/pom.xml) and [backend/ticket-service/pom.xml](backend/ticket-service/pom.xml) as Maven projects. Use the repository root as the working directory. Run `UserServiceApplication` followed by `TicketServiceApplication`. For an empty user database, add `--spring.profiles.active=demo` to the User Service program arguments for the first run. Remove it once the accounts exist.

Alternatively, after building both JARs, run each command in its own terminal from the root. Append the same demo argument to the first command if needed.

```powershell
java -jar backend/user-service/target/user-service-0.0.1-SNAPSHOT.jar
java -jar backend/ticket-service/target/ticket-service-0.0.1-SNAPSHOT.jar
```

Both services read local properties from the repository root when started there or inside a service directory. They also support service-local `.env` files. Launch from the repository root or the corresponding service directory. Environment variables override file values. Override the JDBC URL, username and password using `USER_DB_URL`, `USER_DB_USERNAME` and `USER_DB_PASSWORD` for users, or `TICKET_DB_URL`, `TICKET_DB_USERNAME` and `TICKET_DB_PASSWORD` for tickets.

To override ports, set `USER_SERVICE_PORT` and `TICKET_SERVICE_PORT`. Update `USER_SERVICE_URL` if the User Service address changes. Stop the applications with Ctrl+C or IntelliJ Stop, then run `docker compose stop user-db ticket-db`.
