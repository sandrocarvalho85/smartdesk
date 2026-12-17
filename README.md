# SmartDesk

SmartDesk is an IT helpdesk project. Both Spring Boot applications expose health checks. The User Service persists accounts in PostgreSQL. Login and ticket management are pending.

## User database

Docker Desktop with Compose runs PostgreSQL 17 for the User Service. Start it before launching the User Service. The Ticket Service still runs independently.

On a fresh checkout, copy `.env.example` to `.env` and fill in two distinct random passwords before starting the database. Keep an existing `.env` intact. Only the local database administrator uses `USER_DB_ADMIN_PASSWORD`. The application role uses `USER_DB_PASSWORD`. Never commit the local file.

From the repository root, run:

```powershell
docker compose up -d --wait user-db
docker compose ps
```

In IntelliJ IDEA, create a PostgreSQL data source using host `127.0.0.1`, port `5433`, database `smartdesk_users`, user `smartdesk_user` and the local application password. The health check runs a SQL query as this role.

Use `docker compose stop user-db` to stop the database. The named volume retains its data. PostgreSQL runs the initialization script only on an empty volume. Editing passwords in `.env` alone does not rotate existing database credentials.

The User Service reads local properties from the parent and current directories' optional `.env` files. Launch from the repository root or the user-service directory. Environment variables override file values. Set `USER_DB_URL`, `USER_DB_USERNAME` and `USER_DB_PASSWORD` to use another PostgreSQL database. Flyway manages schema changes and Hibernate validates mappings. Before the first migration, only the Flyway history table is expected.

The User Service context tests use an isolated H2 database in PostgreSQL compatibility mode. Run `.\mvnw.cmd verify` in user-service without requiring Docker. For a live database check, start the service and inspect the startup log for the PostgreSQL connection and Flyway initialization.

Migration `V1__create_user_accounts.sql` creates the empty `user_accounts` table. Account emails are stored in lowercase and must be unique.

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
