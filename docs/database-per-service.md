# Database per Service in SmartDesk

## What problem does the pattern solve?

Ticket Service needs to know whether a technician can claim a ticket. If it queried `user_accounts` directly, it would depend on the account schema and duplicate the rules for checking active accounts and roles. A change to how User Service represents an active account could then break ticket assignment.

SmartDesk uses the **database server per service** variant of Chris Richardson's [Database per Service pattern](https://microservices.io/patterns/data/database-per-service.html). Each service owns its persistent data and runs transactions against its own database. When Ticket Service needs current account information, it requests it through the User Service API.

## Where is the boundary implemented?

The [Compose configuration](../docker-compose.yml) runs two PostgreSQL 17 instances. Each Spring Boot service receives its own JDBC connection settings and application credentials. Both databases listen on port 5432 inside their respective containers.

| Resource                  | User Service                                                                                          | Ticket Service                                                                                                             |
|---------------------------|-------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------|
| Database container        | `user-db`                                                                                             | `ticket-db`                                                                                                                |
| Database                  | `smartdesk_users`                                                                                     | `smartdesk_tickets`                                                                                                        |
| Application role          | [smartdesk_user](../backend/docker/user-db/01-create-role.sql)                                        | [smartdesk_ticket](../backend/docker/ticket-db/01-create-role.sql)                                                         |
| Named volume              | `user-data`                                                                                           | `ticket-data`                                                                                                              |
| Host port for local tools | 5433                                                                                                  | 5434                                                                                                                       |
| Tables created by Flyway  | [user_accounts](../backend/user-service/src/main/resources/db/migration/V1__create_user_accounts.sql) | [tickets and ticket_history](../backend/ticket-service/src/main/resources/db/migration/V1__create_tickets_and_history.sql) |

In the [ER diagram](er-diagram.svg), `requester_id`, `assignee_id` and `actor_id` identify accounts outside the ticket database. PostgreSQL cannot enforce those references across the two instances. In contrast, `ticket_history.ticket_id` and `tickets.id` belong to the same database, so a foreign key prevents orphan history entries.

## How names reach the dashboard

The right-pointing arrow in the [diagram](architecture.svg) shows User Service calling Ticket Service. For a [display name request](api.md#read-display-names), it forwards the same bearer token to `GET /api/tickets`. Ticket Service filters the list by requester or technician privileges. User Service collects the distinct requester and assignee IDs plus the caller's ID and queries its own accounts. It never reads the ticket tables.

This repeats the list request that the dashboard makes and transfers full ticket objects even though the lookup uses only IDs. The cost grows with the number of visible tickets. A failed lookup leaves the caller's name available. The list operation validates the JWT locally, so it does not call back into User Service.

## Follow a ticket assignment

The left-pointing arrow in the [architecture diagram](architecture.svg) represents the account check in step 2.

1. Carlos sends `POST /api/tickets/{id}/assign` with his bearer token. Ticket Service validates the signed token and requires the TECHNICIAN role.
2. [TechnicianVerifier](../backend/ticket-service/src/main/java/pt/ulusofona/smartdesk/ticket/service/TechnicianVerifier.java) forwards the token to `GET http://user-service:8081/api/users/me`. [CurrentUserService](../backend/user-service/src/main/java/pt/ulusofona/smartdesk/user/service/CurrentUserService.java) checks the current account and role against its own database. Ticket Service compares the returned ID and role with the authenticated identity.
3. [TicketAssignmentService](../backend/ticket-service/src/main/java/pt/ulusofona/smartdesk/ticket/service/TicketAssignmentService.java) calls [TicketService.assignToMe](../backend/ticket-service/src/main/java/pt/ulusofona/smartdesk/ticket/service/TicketService.java) only after verification succeeds. For an open ticket, one local transaction saves Carlos as the assignee, changes the status to IN_PROGRESS and records the history event.

## What does this choice cost?

The services can evolve their schemas independently while keeping the API contract stable. The account check adds a network call and makes assignment depend on User Service availability. Ticket Service performs the call before opening the assignment transaction, so it holds no ticket transaction open while waiting. The account check and the ticket update are separate operations. An account could change between them.

During the outage demonstration, a technician with a valid token received **503 Service Unavailable** when User Service was stopped. Verification failed before the ticket update. By comparison, reading a visible ticket with a valid token requires only local JWT validation and the ticket database. See the [security guide](security.md) for token expiry and the [API reference](api.md#claim-a-ticket) for assignment responses.
