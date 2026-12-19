# SmartDesk security

[Setup and keys](../README.md#local-jwt-keys) · [API examples](api.md) · [Architecture](architecture.svg)

## Accounts and access

The local Compose stack enables the demo profile. The initializer creates missing accounts and leaves existing credentials and roles unchanged. There is no public registration or role management endpoint.

| Account               | Role       | Purpose in the demonstration                             |
|-----------------------|------------|----------------------------------------------------------|
| ana@smartdesk.test    | USER       | Opens and follows an incident                            |
| bruno@smartdesk.test  | USER       | Checks that another requester's ticket stays hidden      |
| carlos@smartdesk.test | TECHNICIAN | Claims and resolves the incident                         |
| diana@smartdesk.test  | TECHNICIAN | Can read the incident but cannot resolve Carlos's ticket |

Both Spring Boot services use stateless Spring Security filter chains. The login endpoint and GET requests to `/actuator/health`, `/actuator/health/liveness` and `/actuator/health/readiness` are public. The remaining operations below require a bearer token. Unlisted routes are denied by default. The API uses the Authorization header rather than session cookies. CSRF exclusions cover the login POST and the ticket API.

| Operation                      | USER               | TECHNICIAN                                               |
|--------------------------------|--------------------|----------------------------------------------------------|
| POST /api/auth/login           | Public             | Public                                                   |
| GET /api/users/me              | Own active account | Own active account                                       |
| GET /api/users/display-names   | Self and assignees | Self and visible ticket participants                     |
| POST /api/tickets              | Open for self      | Denied                                                   |
| GET /api/tickets               | Own tickets only   | All tickets                                              |
| GET /api/tickets/{id}          | Own ticket only    | Any ticket                                               |
| GET /api/tickets/{id}/history  | Own ticket only    | Any ticket                                               |
| POST /api/tickets/{id}/assign  | Denied             | Claim an open ticket for self after account verification |
| PATCH /api/tickets/{id}/status | Denied             | Resolve only an in-progress ticket assigned to self      |

Spring Security checks authentication. [TicketService](../backend/ticket-service/src/main/java/pt/ulusofona/smartdesk/ticket/service/TicketService.java) enforces role and ownership rules. The server derives the requester, assignee and history actor from the verified identity. Requesters receive the same 404 for a missing ticket and another person's ticket, including its history.

## From password to bearer token

1. User Service looks up the normalized email. New demo passwords are hashed with BCrypt through Spring Security's [delegating password encoder](https://docs.spring.io/spring-security/reference/api/java/org/springframework/security/crypto/factory/PasswordEncoderFactories.html). The account table stores the encoded hash. The demo password limit is 72 UTF-8 bytes.
2. [LoginService](../backend/user-service/src/main/java/pt/ulusofona/smartdesk/user/service/LoginService.java) checks the password and account status. For an unknown email with well-formed credentials it still performs a password comparison against a dummy hash. Unknown accounts, wrong passwords and inactive accounts receive the same 401 message.
3. User Service signs a JWT with its RSA private key using RS256. The signature protects integrity. The payload is readable and contains neither the password nor its hash. Login returns a bearer token valid for 900 seconds. Sign in again after expiry.
4. Send `Authorization: Bearer <accessToken>` on protected requests. Both services validate the token locally. User Service derives its verification key from the private key. Ticket Service receives only the public key.

### Validation rules

The [User Service decoder](../backend/user-service/src/main/java/pt/ulusofona/smartdesk/user/config/TokenValidation.java) and [Ticket Service decoder](../backend/ticket-service/src/main/java/pt/ulusofona/smartdesk/ticket/config/TokenValidation.java) check the signature and the following claims.

| Claim        | Rule                                                                                                                             |
|--------------|----------------------------------------------------------------------------------------------------------------------------------|
| `iss`        | Must equal `smartdesk-user-service`.                                                                                             |
| `aud`        | Must include the receiving service's audience. Login includes both `smartdesk-user-service` and `smartdesk-ticket-service`.      |
| `sub`        | Positive account ID in canonical decimal form, without leading zeros.                                                            |
| `role`       | Either `USER` or `TECHNICIAN`.                                                                                                   |
| `iat`, `exp` | Both required. Reject future issue times, expired tokens and lifetimes over 900 seconds. The configured clock tolerance is zero. |

## Browser and display names

The browser stores the bearer token in memory. Signing out clears the local session. An already issued token remains usable until expiry. The [Node.js proxy](../frontend/server.mjs) accepts the configured local host `127.0.0.1:8080`, checks the origin when supplied on API requests and forwards only the supported routes. The frontend container has a read-only filesystem and receives no database credentials or RSA keys.

[DisplayNameController](../backend/user-service/src/main/java/pt/ulusofona/smartdesk/user/controller/DisplayNameController.java) checks the active identity and derives the permitted IDs from the caller's ticket list. Requesters see their name and the technicians assigned to their tickets. Technicians see their name and participants on all visible tickets. The response includes no email addresses or password hashes. See the [response example](api.md#read-display-names).

## Why assignment checks the account again

A valid signature establishes what User Service signed at login. The account may have been disabled or its role changed since then.

Before claiming a ticket, [TechnicianVerifier](../backend/ticket-service/src/main/java/pt/ulusofona/smartdesk/ticket/service/TechnicianVerifier.java) forwards the technician's bearer token to `GET /api/users/me`. [CurrentUserService](../backend/user-service/src/main/java/pt/ulusofona/smartdesk/user/service/CurrentUserService.java) checks that the account still exists, is active and has the token's role. Ticket Service requires the same account ID and the TECHNICIAN role before starting the assignment transaction.

- An invalid token at Ticket Service returns 401. A requester, a rejected account check or a mismatched identity returns 403.
- An unavailable User Service or a verification timeout returns 503. The ticket and history remain unchanged. The client disables redirects and defaults to a two-second timeout for connection and response. Configure `USER_SERVICE_URL` only for the trusted User Service.
- Other ticket operations, including resolution, use local JWT validation without this account lookup. A disabled account or old role may retain access until the token expires. There is no immediate token revocation or refresh endpoint.

## Local deployment and secrets

- Keep the eight local passwords in the untracked `.env` file. Commit only the empty [configuration template](../.env.example). PostgreSQL initialization uses administrator credentials. Each application connects using its own database role.
- The [Compose configuration](../docker-compose.yml) mounts the private and public PEM files read-only into their respective containers. Keep the unencrypted private key outside the repository. Restrict host access to its owner.
- Keep demo passwords in Postman Vault. Do not publish real tokens, passwords, private keys or screenshots containing them. Use `docker compose config --quiet` to validate configuration without printing resolved secrets.
- The demonstration uses HTTP on loopback and the local Docker network. Bearer tokens must be protected in transit. Use TLS for deployment beyond this local exercise, including service-to-service requests. See [RFC 6750, section 5](https://www.rfc-editor.org/rfc/rfc6750#section-5).

## Demonstration checklist

Use the [API walkthrough](api.md) with a new ticket. Check that the account named in each step supplies the token.

| Check                                        | Expected result                     |
|----------------------------------------------|-------------------------------------|
| Read ticket details without a token          | 401                                 |
| Ana opens a ticket and reads it              | 201 then 200                        |
| Bruno reads Ana's ticket or its history      | 404 for both                        |
| Ana tries to claim her ticket                | 403                                 |
| Carlos claims the ticket                     | 200, IN_PROGRESS                    |
| Diana tries to resolve Carlos's ticket       | 403                                 |
| Carlos resolves it and Ana reads the history | 200 for both, three events in order |
| Carlos claims the resolved ticket again      | 409                                 |

The [test instructions](../README.md#tests-and-ci) cover automated checks. The separate end-to-end script tests a short-lived signed token before and after expiration on both services.
