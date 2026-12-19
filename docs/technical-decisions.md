# SmartDesk technical decisions and limitations

SmartDesk supports five helpdesk tasks through a REST API. The design prioritizes a repeatable local demonstration, clear data ownership and a consistent ticket history.

## Service boundaries

Two independently runnable Spring Boot applications use Java 21 and separate Maven Wrappers. User Service owns accounts and authentication. Ticket Service owns tickets and their history. Keeping each ticket and its events in the same PostgreSQL database lets one transaction update both. Flyway versions each schema independently, and Hibernate validates the entity mappings at startup.

The [Database per Service design](database-per-service.md) prevents a local foreign key from linking tickets to accounts. To check a technician's current identity, Ticket Service calls User Service **before** starting the assignment transaction. This avoids holding a database transaction open during a network call. An outage blocks assignment with HTTP 503, and the account could change between verification and commit.

## API and access control

Java records define [request and response contracts](api.md). Clients submit incident details or a resolution. The server derives the acting account from the token. This keeps persistence details such as the optimistic lock version out of the public response. The trade-off is explicit mapping between entities and DTOs. Ticket lists currently return all visible records without pagination, which limits scalability.

User Service hashes demo passwords with BCrypt and signs JWTs with an RSA private key. Ticket Service can verify signatures with only the public key. Local verification avoids a network request on every read. Except for assignment, ticket operations may accept a role that changed after login until the token expires, at most 15 minutes. There is no immediate token revocation. See the [security guide](security.md).

## Browser and proxy

The [web server](../frontend/server.mjs) serves static files and forwards a fixed set of API requests. This lets the browser use one origin while Postman can still call either API directly. Compose supplies the internal addresses through `USER_SERVICE_URL` and `TICKET_SERVICE_URL`. The Java services remain responsible for authorization.

The dashboard filters and paginates in memory. It requests [display names](api.md#read-display-names) separately so ticket records retain only account IDs. This adds a second read of the visible ticket list. Concurrent updates can make the two snapshots differ. Refreshing the dashboard reloads both. Missing names appear as account IDs.

## Concurrent claims and history

Consider two technicians who both read the same open ticket. The [ticket entity](../backend/ticket-service/src/main/java/pt/ulusofona/smartdesk/ticket/domain/Ticket.java) uses JPA `@Version` to detect competing updates. Only one assignment can commit against that version. The losing transaction rolls back its history event, and the API returns HTTP 409. The client should reload the ticket to see who claimed it.

This approach avoids reserving tickets while technicians view them. It works best when collisions are infrequent. Repeated claims on a popular ticket can produce repeated conflicts. The [transaction tests](../backend/ticket-service/src/test/java/pt/ulusofona/smartdesk/ticket/service/TicketTransactionTests.java) exercise simultaneous claims and a failure after database flush.

## Testing and local delivery

The [CI workflow](../.github/workflows/ci.yml) runs Maven verification for both services independently. H2 in PostgreSQL compatibility mode keeps persistence tests independent of Docker. The concurrency and rollback tests run on H2. Their results do not establish identical locking behavior on PostgreSQL 17. The separate [end-to-end script](../backend/scripts/Test-EndToEnd.ps1) uses real PostgreSQL instances to check permissions, ticket history, restart persistence and token expiry.

The third CI job runs [Playwright tests](../frontend/README.md#automated-browser-tests) in Chromium with intercepted API calls. CI does not build the Docker images or start the full Compose stack.

The [Compose stack](../docker-compose.yml) runs five containers with health checks. The two Java images run as non-root users and copy prebuilt JARs. Each uses a separate PostgreSQL container. The [frontend image](../frontend/Dockerfile) runs Node.js 24 as the node user and contains only the server and static assets in its application directory. Its health check requests the login page, so API connectivity still needs a separate check. After a Java change, rebuild the JAR before rebuilding the image to avoid running stale code. The local setup uses HTTP and demo accounts. Production deployment would require transport protection and a separate credential provisioning process.
