# SmartDesk REST API

[Setup and demo accounts](../README.md#local-credentials) · [Errors](#errors) · [Demo checks](#demo-checks)

The examples follow one incident from login to resolution. IDs and timestamps are illustrative. Replace `{id}` with the positive integer returned by **Open a ticket**. In the examples, Ana is requester 1, Carlos is technician 3 and the ticket ID is 42.

| Service | Local base URL | Health check (no token) |
| --- | --- | --- |
| User Service | `http://localhost:8081` | [GET /actuator/health](http://localhost:8081/actuator/health) |
| Ticket Service | `http://localhost:8082` | [GET /actuator/health](http://localhost:8082/actuator/health) |

The table lists the direct API contracts. The [web client](../frontend/README.md) calls the same paths through `http://127.0.0.1:8080`. The proxy forwards the bearer token and JSON responses. It returns upstream error statuses without the API error body. Connection failures and timeouts at the proxy return 502. Use the direct ports for Actuator and detailed error examples.

| Method | Path | Who can use it | Success |
| --- | --- | --- | --- |
| POST | [/api/auth/login](#sign-in) | Public | 200 |
| GET | [/api/users/me](#check-the-current-account) | Both roles | 200 |
| GET | [/api/users/display-names](#read-display-names) | Both roles, visible participants only | 200 |
| POST | [/api/tickets](#open-a-ticket) | USER | 201 |
| GET | [/api/tickets](#list-tickets) | Both roles, filtered by ownership | 200 |
| GET | [/api/tickets/{id}](#read-a-ticket) | Requester or any TECHNICIAN | 200 |
| POST | [/api/tickets/{id}/assign](#claim-a-ticket) | Active TECHNICIAN | 200 |
| PATCH | [/api/tickets/{id}/status](#resolve-a-ticket) | Assigned TECHNICIAN | 200 |
| GET | [/api/tickets/{id}/history](#read-the-history) | Requester or any TECHNICIAN | 200 |

## Request conventions

- Send JSON bodies with `Content-Type: application/json`. In Postman choose **Body → raw → JSON**. Leave the body empty for GET requests and assignment.
- Except for login and health, send `Authorization: Bearer <accessToken>`. In Postman select **Authorization → Bearer Token** and paste only the token. Never share a live token or commit a password.
- The server derives the requester, assignee and history actor from the verified token. Do not send account IDs or roles in the request body.
- All ticket IDs must fit in a positive signed 64-bit integer. Timestamps are ISO 8601 instants in UTC. Fractional precision can vary.
- Protected operations can return 401. Invalid JSON, invalid ticket fields and invalid path IDs can return 400. Additional errors appear under each operation.

## User Service

### Sign in

**POST** `http://localhost:8081/api/auth/login` · **No Auth**

Set the Vault secret to Ana's original demo password. For Carlos, use `carlos@smartdesk.test` and `{{vault:DEMO_CARLOS_PASSWORD}}`. Keep each account's token separate.

```json
{
  "email": "ana@smartdesk.test",
  "password": "{{vault:DEMO_ANA_PASSWORD}}"
}
```

**200 OK**

```json
{
  "accessToken": "<signed JWT>",
  "tokenType": "Bearer",
  "expiresIn": 900
}
```

The token lasts 900 seconds. Sign in again after expiry. Email and password must be nonblank. Email is limited to 255 characters before normalization and password to 72 UTF-8 bytes. Missing fields in a JSON object, invalid credentials and inactive accounts return the same 401 response. Malformed JSON returns 400.

### Check the current account

**GET** `http://localhost:8081/api/users/me` · Carlos's token

**200 OK**

```json
{"id": 3, "role": "TECHNICIAN"}
```

Returns the current account ID and role. A valid token for a missing or inactive account, or one whose role has changed, returns 403.

### Read display names

**GET** `http://localhost:8081/api/users/display-names` · Ana's token

No request body or list of account IDs is needed. When Carlos is the only technician assigned to any of Ana's tickets, the response might be

```json
{"1": "Ana Silva", "3": "Carlos Lima"}
```

**200 OK** returns a JSON object keyed by account ID. User Service checks the active account and role, then forwards the caller's token to Ticket Service. It includes the caller and the requesters and assigned technicians in the visible list. Unassigned tickets contribute no technician ID. Missing or invalid authentication returns 401. A valid token returns 403 if the account is missing, inactive or has a different role.

If the ticket lookup fails, User Service can still return the caller's own name. The dashboard falls back to numeric IDs for missing names. A list failure on the dashboard's separate ticket request still prevents loading the list.

## Ticket Service

### Open a ticket

**POST** `http://localhost:8082/api/tickets` · Ana's token

Both fields are required. After trimming whitespace, the title must contain 5–150 characters and the description 10–4000.

```json
{
  "title": "Printer offline",
  "description": "Cannot print monthly reports"
}
```

**201 Created** · `Location: /api/tickets/42`

```json
{
  "id": 42,
  "title": "Printer offline",
  "description": "Cannot print monthly reports",
  "requesterId": 1,
  "assigneeId": null,
  "status": "OPEN",
  "resolution": null,
  "createdAt": "2026-12-17T10:00:00Z",
  "updatedAt": "2026-12-17T10:00:00Z",
  "resolvedAt": null
}
```

This is the ticket response format used throughout the API. Creation also records the first history event. A technician attempting to open a ticket receives 403.

### List tickets

**GET** `http://localhost:8082/api/tickets` · Ana's token

**200 OK** returns a JSON array of complete ticket objects in the format above. A USER sees only their own tickets. A TECHNICIAN sees all tickets. The endpoint has no pagination or status filter. An account with no visible tickets receives:

```json
[]
```

### Read a ticket

**GET** `http://localhost:8082/api/tickets/42` · Ana's token

**200 OK** returns one complete ticket object with its current values. A nonexistent ticket and another requester's ticket both return 404. Technicians can read any ticket.

### Claim a ticket

**POST** `http://localhost:8082/api/tickets/42/assign` · Carlos's token · **No body**

Ticket Service forwards the bearer token to User Service to check the technician's current identity and role. The caller claims the ticket for themselves.

**200 OK** returns the complete ticket with `assigneeId` set to 3, `status` set to `IN_PROGRESS` and a new `updatedAt`. Both resolution fields remain null.

- **403** — caller is a requester or the account check denies the technician.
- **404** — ticket does not exist.
- **409** — ticket is no longer open or a concurrent update won.
- **503** — User Service is unavailable or cannot complete verification. The assignment is not applied.

### Resolve a ticket

**PATCH** `http://localhost:8082/api/tickets/42/status` · Carlos's token

The only accepted status is the exact string `RESOLVED`. Provide a nonblank resolution of 10–4000 characters after trimming.

```json
{
  "status": "RESOLVED",
  "resolution": "Printer reconnected"
}
```

**200 OK**

```json
{
  "id": 42,
  "title": "Printer offline",
  "description": "Cannot print monthly reports",
  "requesterId": 1,
  "assigneeId": 3,
  "status": "RESOLVED",
  "resolution": "Printer reconnected",
  "createdAt": "2026-12-17T10:00:00Z",
  "updatedAt": "2026-12-17T10:15:00Z",
  "resolvedAt": "2026-12-17T10:15:00Z"
}
```

A requester or a different technician receives 403. A missing ticket returns 404. Resolving an open ticket, resolving twice as the assignee or losing a concurrent update returns 409. Resolution is final.

### Read the history

**GET** `http://localhost:8082/api/tickets/42/history` · Ana's token

**200 OK** returns an ordered array of events. Each event has its own ID. Only the opening event has a null previous status. The same visibility rules and 404 response apply as for ticket details.

```json
[
  {"id": 91, "actorId": 1, "previousStatus": null, "newStatus": "OPEN", "changedAt": "2026-12-17T10:00:00Z"},
  {"id": 92, "actorId": 3, "previousStatus": "OPEN", "newStatus": "IN_PROGRESS", "changedAt": "2026-12-17T10:05:00Z"},
  {"id": 93, "actorId": 3, "previousStatus": "IN_PROGRESS", "newStatus": "RESOLVED", "changedAt": "2026-12-17T10:15:00Z"}
]
```

## Errors

Use the HTTP status to decide what to do next. Handled errors include the request path without query parameters. For example, Bruno requesting Ana's ticket receives **404 Not Found**.

```json
{
  "timestamp": "2026-12-17T10:20:00Z",
  "status": 404,
  "error": "Not Found",
  "message": "Resource not found.",
  "path": "/api/tickets/42"
}
```

| Status | Next step |
| --- | --- |
| 400 Bad Request | Check JSON, field lengths, status spelling and path ID. |
| 401 Unauthorized | Check login credentials or obtain a fresh bearer token. |
| 403 Forbidden | Check the account, role and assignee before proceeding. |
| 404 Not Found | Check the ticket ID and the requester's visibility. |
| 409 Conflict | Read the current ticket before deciding whether to retry. |
| 503 Service Unavailable | Check User Service health before retrying assignment. |

## Demo checks

Follow the [Compose and Postman walkthrough](../README.md#verify-the-compose-stack-with-postman) with a new ticket. Try Bruno's detail request after opening the ticket and Diana's resolution request after Carlos claims it. Neither attempt should add a history event.
