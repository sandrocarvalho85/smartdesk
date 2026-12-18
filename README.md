# SmartDesk

SmartDesk is an IT helpdesk project. Both Spring Boot applications expose health checks. User Service authenticates accounts and issues access tokens. Ticket Service models tickets and their status history. Both services validate JWTs. The ticket API supports opening, reading, claiming and resolving tickets.

## Local JWT keys

From the repository root in PowerShell, with `JAVA_HOME` pointing to JDK 21, run the first command once per developer account. The second command verifies an existing pair without writing files.

```powershell
& "$env:JAVA_HOME\bin\java.exe" .\scripts\GenerateJwtKeys.java
& "$env:JAVA_HOME\bin\java.exe" .\scripts\GenerateJwtKeys.java --verify
```

The generator creates a 3072-bit RSA pair under `~/.smartdesk/keys` and refuses to replace an existing directory. It verifies a SHA-256 signature and rejects a modified message. Keep the unencrypted PKCS#8 private key outside Git and restrict access to its owner.

User Service loads `private.pem` on demand and derives its verification key. Ticket Service uses `public.pem` for verification. Override the paths with `USER_JWT_PRIVATE_KEY_PATH` and `TICKET_JWT_PUBLIC_KEY_PATH` respectively. Use absolute paths with forward slashes in .env files. Restart both services after key rotation.

## Login

After generating keys and provisioning demo accounts, send a JSON POST to `http://localhost:8081/api/auth/login`. In Postman set a local secret variable named `DEMO_ANA_PASSWORD` to the password used when Ana was created.

```json
{"email":"ana@smartdesk.test","password":"{{DEMO_ANA_PASSWORD}}"}
```

HTTP 200 returns `accessToken`, `tokenType` (Bearer) and `expiresIn` (900 seconds). Keep tokens private. The RS256 token carries issuer `smartdesk-user-service`, audiences `smartdesk-ticket-service` and `smartdesk-user-service`, account ID as `sub`, stored `role`, issue time and expiry. There is no refresh token. Invalid credentials and inactive accounts return HTTP 401 with the same generic JSON message. Malformed JSON returns 400. Use HTTPS beyond local development.

## API errors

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

| HTTP | Meaning |
| --- | --- |
| 400 | Malformed JSON, invalid ticket fields or invalid path parameters. |
| 401 | Invalid login or missing, expired or invalid bearer token. |
| 403 | Authenticated account lacks permission for this action. |
| 404 | Resource missing or ticket hidden from another requester. |
| 409 | Invalid ticket transition or concurrent change. Reload the ticket before retrying. |
| 503 | User Service could not verify the technician. Retry later. |

## Current account and assignment security

Restart User Service after upgrading and obtain a fresh token. Send `GET http://localhost:8081/api/users/me` with `Authorization: Bearer <accessToken>`. In Postman use Authorization → Bearer Token and provide just the token. Do not save live tokens in shared collections.

Example success (200), with an illustrative account ID:

```json
{"id":3,"role":"TECHNICIAN"}
```

Missing or invalid credentials return 401. A valid token for a removed or inactive account or an outdated role returns 403. Both services require their own audience and synchronized clocks.

Before claiming a ticket, TicketAssignmentService forwards the verified technician token to the trusted User Service and checks the ID and role before starting the database transaction. Set `USER_SERVICE_URL` (default `http://127.0.0.1:8081`) only to a trusted destination. Redirects are disabled. `USER_SERVICE_TIMEOUT` defaults to `2s` for connection and response. Identity mismatches deny access (403). Outages and timeouts block assignment (503). Other local token checks may reflect an old role until token expiry. Use the assignment endpoint below with a fresh technician token.

## Full local stack with Docker Compose

Use Docker Desktop with Linux containers, Docker Compose v2 or newer, Java 21 and PowerShell. From the repository root, copy `.env.example` to `.env` only on a fresh checkout. Fill all four database and four demo passwords. Keep existing credentials for existing volumes. Generate or verify the RSA keys as described above. Compose defaults to the current user's `.smartdesk/keys` directory. To override it, set SMARTDESK_KEYS_DIR to an absolute directory containing private.pem and public.pem.

Stop any IntelliJ instances on ports 8081 and 8082. Build the two executable JARs before the first start and after Java changes. Run each step only after the previous one succeeds.

```powershell
Push-Location user-service
.\mvnw.cmd verify
Pop-Location
Push-Location ticket-service
.\mvnw.cmd verify
Pop-Location
docker compose config --quiet
docker compose up -d --build --wait --wait-timeout 240
docker compose ps
```

Expect four healthy containers. User Service waits for user-db. Ticket Service waits for ticket-db and User Service. The applications use the internal database port 5432 and communicate via HTTP at `http://user-service:8081`. Host ports 5433, 5434, 8081 and 8082 bind to loopback. Only User Service receives the private key. Ticket Service receives the public key. Both mounts are read-only.

Compose activates the local demo profile to create missing accounts. Existing accounts keep their passwords. Test both health endpoints and obtain a fresh login token. Stop the stack with `docker compose stop` and resume with `docker compose up -d --wait --wait-timeout 240`. Preserve the named volumes. To return to IntelliJ while keeping the databases running, use `docker compose stop ticket-service user-service`.

### Verify the Compose stack with Postman

Use the login and ticket examples below with a separate bearer token per account. Keep passwords in Postman Vault and avoid saving token values in shared collections. Use the ID returned by the new request throughout this check.

1. Check both health endpoints (8081 and 8082) for `UP`. Log in as Ana, Bruno, Carlos and Diana on 8081.
2. On 8082, create a ticket as Ana (201). Check that Ana sees it in her list. Bruno must not see it in his list and should receive 404 for both the ticket and its history.
3. Try assigning the ticket as Ana (403), then as Carlos (200). Try resolving it as Diana (403), then as Carlos (200). A second assignment by Carlos should return 409.
4. As Ana, record the resolution and the three history entries, including their IDs, actors and timestamps.
5. Run `docker compose stop` followed by `docker compose up -d --wait --wait-timeout 240`. Check all four services with `docker compose ps`. Refresh expired tokens if necessary.
6. Retrieve the same ticket and history as Ana. Confirm the saved resolution, status `RESOLVED` and unchanged history in order (`OPEN`, `IN_PROGRESS`, `RESOLVED`).

## Local databases

Docker Compose runs two PostgreSQL 17 instances with separate credentials and persistent volumes. Start user-db before launching the User Service and ticket-db before launching the Ticket Service.

Compose validates all eight password variables even when starting a single service. Reserve the admin passwords for database administration. Never commit the local file.

From the repository root, run:

```powershell
docker compose up -d --wait user-db ticket-db
docker compose ps
```

In IntelliJ IDEA, create PostgreSQL data sources at `127.0.0.1` using the following application credentials. Each health check runs a SQL query as the corresponding application role.

| Service | Host port | Database | Role | Password variable |
|---|---|---|---|---|
| user-db | 5433 | smartdesk_users | smartdesk_user | USER_DB_PASSWORD |
| ticket-db | 5434 | smartdesk_tickets | smartdesk_ticket | TICKET_DB_PASSWORD |

Use `docker compose stop user-db ticket-db` to stop both databases. The named volumes retain their data. PostgreSQL runs each initialization script only on an empty volume. Editing passwords in `.env` alone does not rotate existing database credentials.

Both services read local properties from the parent and current directories' optional `.env` files. Launch from the repository root or the corresponding service directory. Environment variables override file values. Override the JDBC URL, username and password using `USER_DB_URL`, `USER_DB_USERNAME` and `USER_DB_PASSWORD` for users, or `TICKET_DB_URL`, `TICKET_DB_USERNAME` and `TICKET_DB_PASSWORD` for tickets. Flyway manages schema changes independently in each database and Hibernate validates mappings.

Both services run context tests with isolated H2 databases in PostgreSQL compatibility mode. Run `.\mvnw.cmd verify` in each service directory without requiring Docker. For a live database check, start each service and inspect its startup log for the PostgreSQL connection and Flyway initialization.

Migration `V1__create_user_accounts.sql` creates the empty `user_accounts` table. Account emails are stored in lowercase and must be unique.

## Ticket API

Use `http://localhost:8082/api/tickets` as the base URL. Send a fresh Bearer token on every request. Use JSON for creation and resolution. IDs below are placeholders. Use the actual ID returned on creation.

| Method | Path | Authorization | Success |
|---|---|---|---|
| POST | /api/tickets | USER | 201 and Location header |
| GET | /api/tickets | USER sees own tickets, TECHNICIAN sees all | 200 array |
| GET | /api/tickets/{id} | Requester or TECHNICIAN | 200 ticket |
| GET | /api/tickets/{id}/history | Requester or TECHNICIAN | 200 ordered transitions |
| POST | /api/tickets/{id}/assign | Active TECHNICIAN claims an open ticket, no body | 200 updated ticket |
| PATCH | /api/tickets/{id}/status | Assigned TECHNICIAN | 200 updated ticket |

Create as Ana with a title of 5–150 characters and description of 10–4000 characters after trimming:

```json
{"title":"Printer offline","description":"Cannot print monthly reports"}
```

As Carlos, claim the returned ticket and then send this PATCH body. Only RESOLVED is accepted and resolution must contain 10–4000 characters after trimming.

```json
{"status":"RESOLVED","resolution":"Printer reconnected"}
```

As Ana, read the history and check the newStatus sequence OPEN, IN_PROGRESS, RESOLVED. As Bruno, the ticket and its history should both return 404. Requester, assignee and actor identities are derived from the token. Invalid input returns 400, invalid authentication 401, forbidden operations 403, missing or hidden tickets 404, invalid lifecycle transitions 409 and unavailable identity verification 503.

## Ticket lifecycle

The Ticket Service migration `V1__create_tickets_and_history.sql` creates `tickets` and `ticket_history`. Each ticket starts unassigned in `OPEN`. Claiming it sets the assignee and changes the status to `IN_PROGRESS`. Only the same assignee ID can resolve it, and a resolution is required. `RESOLVED` is final.

Opening, assignment and resolution each append a history entry. The local foreign key links each entry to its ticket. Requester, assignee and actor IDs are external references. The service layer uses verified token identities and enforces roles. JPA optimistic locking rejects updates based on stale versions.

Run `.\mvnw.cmd verify` in ticket-service to test transitions, persistence, history ordering, invalid states, the foreign key and stale updates.

## Build the User Service image

From the repository root in PowerShell, run these steps after each source change. Continue to the Docker build only if Maven reports BUILD SUCCESS.

```powershell
Push-Location user-service
.\mvnw.cmd verify
Pop-Location
docker build -t smartdesk-user:local ./user-service
```

The image runs the packaged JAR on Java 21 as UID 10001 and exposes port 8081. Supply the database connection at runtime and mount the private PEM file read-only at a path readable by UID 10001. Set USER_JWT_PRIVATE_KEY_PATH to that container path. Use a database hostname reachable from the container. The image does not include local credentials or keys.

## Build the Ticket Service image

Run these commands from the repository root in PowerShell. Build the image only after Maven reports BUILD SUCCESS.

```powershell
Push-Location ticket-service
.\mvnw.cmd verify
Pop-Location
docker build -t smartdesk-ticket:local ./ticket-service
```

Ticket Service runs on Java 21 as UID 10001 and exposes port 8082. Supply TICKET_DB_URL, TICKET_DB_USERNAME and TICKET_DB_PASSWORD at runtime. Mount only the matching public PEM file read-only, readable by UID 10001, and set TICKET_JWT_PUBLIC_KEY_PATH to its container path. Set USER_SERVICE_URL to the User Service address on the Docker network (for example, `http://user-service:8081`) for technician verification.

## Continuous integration

The [SmartDesk CI workflow](.github/workflows/ci.yml) runs on pushes, pull requests targeting main and manual dispatch. In GitHub, open **Actions → SmartDesk CI** and select a run. Check both **Verify user-service** and **Verify ticket-service**. Each job runs its own Maven Wrapper on Ubuntu with Temurin 21. Both jobs report results even if one fails.

The Maven tests use isolated test data, H2 and test keys. No local .env file, production credentials or running Compose stack is required. To reproduce a job, run `sh ./mvnw --batch-mode --no-transfer-progress verify` in the service directory on Linux or `.\mvnw.cmd verify` on Windows. The PostgreSQL end-to-end check below runs separately.

## End-to-end test on Windows

Use Java 21 (JAVA_HOME), PowerShell 7.4 or newer, Docker Desktop with the local postgres:17 image, and free ports 18081 and 18082. Build both JARs first. From the repository root, run:

```powershell
Push-Location user-service
.\mvnw.cmd verify
Pop-Location
Push-Location ticket-service
.\mvnw.cmd verify
Pop-Location
pwsh -NoProfile -File .\scripts\Test-EndToEnd.ps1
```

Run the script in a separate process as shown because it sets test environment variables. It starts two temporary PostgreSQL containers and two local Java processes with disposable credentials and RSA keys. The IntelliJ instances and Compose databases can stay running.

The test logs in four accounts, checks requester isolation and technician permissions, and verifies the resolution and ordered history after restarting Ticket Service. A separate six-second test token must work on both services before expiry and return 401 on both afterwards. Normal login tokens still last 900 seconds. Expect `End-to-end checks passed`. The script stops its own processes and containers and removes temporary keys on exit.

## Local demo accounts

Set four distinct random passwords in the local `.env` file before the first demo run. Use at most 72 UTF-8 bytes per password. Keep these separate from the database credentials.

| Email | Role | Password variable |
|---|---|---|
| ana@smartdesk.test | USER | DEMO_ANA_PASSWORD |
| bruno@smartdesk.test | USER | DEMO_BRUNO_PASSWORD |
| carlos@smartdesk.test | TECHNICIAN | DEMO_CARLOS_PASSWORD |
| diana@smartdesk.test | TECHNICIAN | DEMO_DIANA_PASSWORD |

In the IntelliJ run configuration for UserServiceApplication, add `--spring.profiles.active=demo` to Program arguments for one local run. Alternatively, append the same argument to the User Service JAR command below. Stop any previous instance on the same port first.

The demo profile creates missing accounts in one transaction using BCrypt hashes. Existing accounts are left untouched, including their passwords and roles. Remove the argument for normal startup. Accounts remain in PostgreSQL. Editing the environment file does not reset existing passwords.

## Run locally

Use JDK 21. The included Maven launchers use Maven 3.9.16. The first build requires internet access unless the dependencies are cached.

Open the root folder in IntelliJ IDEA and load both Maven projects. Run UserServiceApplication and TicketServiceApplication, or use two PowerShell terminals from the project root.

**User Service**

```powershell
cd user-service
.\mvnw.cmd verify
java -jar target/user-service-0.0.1-SNAPSHOT.jar
```

**Ticket Service**

```powershell
cd ticket-service
.\mvnw.cmd verify
java -jar target/ticket-service-0.0.1-SNAPSHOT.jar
```

Check [User Service health](http://localhost:8081/actuator/health) and [Ticket Service health](http://localhost:8082/actuator/health). Both should report `UP`. Override the default ports with `USER_SERVICE_PORT` and `TICKET_SERVICE_PORT`. Stop each process with Ctrl+C or the IDE Stop button.
