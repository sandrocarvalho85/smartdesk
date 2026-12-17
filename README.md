# SmartDesk

SmartDesk is an IT helpdesk project. Both Spring Boot applications expose health checks. User Service authenticates accounts and issues access tokens. Ticket Service models tickets and their status history. Both services validate JWTs. Ticket HTTP endpoints are pending.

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

HTTP 200 returns `accessToken`, `tokenType` (Bearer) and `expiresIn` (900 seconds). Keep tokens private. The RS256 token carries issuer `smartdesk-user-service`, audiences `smartdesk-ticket-service` and `smartdesk-user-service`, account ID as `sub`, stored `role`, issue time and expiry. There is no refresh token. Invalid credentials and inactive accounts return HTTP 401 with an empty body. Malformed JSON returns 400. Use HTTPS beyond local development.

## Current account and assignment security

Restart User Service after upgrading and obtain a fresh token. Send `GET http://localhost:8081/api/users/me` with `Authorization: Bearer <accessToken>`. In Postman use Authorization → Bearer Token and provide just the token. Do not save live tokens in shared collections.

Example success (200), with an illustrative account ID:

```json
{"id":3,"role":"TECHNICIAN"}
```

Missing or invalid credentials return 401. A valid token for a removed or inactive account or an outdated role returns 403. Both services require their own audience and synchronized clocks.

Before claiming a ticket, TicketAssignmentService forwards the verified technician token to the trusted User Service and checks the ID and role before starting the database transaction. Set `USER_SERVICE_URL` (default `http://127.0.0.1:8081`) only to a trusted destination. Redirects are disabled. `USER_SERVICE_TIMEOUT` defaults to `2s` for connection and response. Identity mismatches deny access (403). Outages and timeouts block assignment (503). Other local token checks may reflect an old role until token expiry. The assignment route currently exists only in tests.

## Local databases

Docker Compose runs two PostgreSQL 17 instances with separate credentials and persistent volumes. Start user-db before launching the User Service and ticket-db before launching the Ticket Service.

On a fresh checkout, copy `.env.example` to `.env` and set four distinct random database passwords. For an existing checkout, append only the missing `TICKET_DB_ADMIN_PASSWORD` and `TICKET_DB_PASSWORD` entries. Compose validates all four variables even when starting a single service. Reserve the admin passwords for database administration. Never commit the local file.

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

## Ticket lifecycle

The Ticket Service migration `V1__create_tickets_and_history.sql` creates `tickets` and `ticket_history`. Each ticket starts unassigned in `OPEN`. Claiming it sets the assignee and changes the status to `IN_PROGRESS`. Only the same assignee ID can resolve it, and a resolution is required. `RESOLVED` is final.

Opening, assignment and resolution each append a history entry. The local foreign key links each entry to its ticket. Requester, assignee and actor IDs are external references. The future authenticated service layer must supply verified IDs and enforce roles. JPA optimistic locking rejects updates based on stale versions.

Run `.\mvnw.cmd verify` in ticket-service to test transitions, persistence, history ordering, invalid states, the foreign key and stale updates.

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
