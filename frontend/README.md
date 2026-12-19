# SmartDesk Web

## Login and ticket dashboard

Follow the [project setup](../README.md) to prepare the environment, keys and Java JARs. Start the entire stack from the repository root with `docker compose up -d --build --wait --wait-timeout 240`. The [Dockerfile](Dockerfile) packages the web server and static assets without test dependencies. Use `docker compose stop` to stop the stack.

For development outside Docker, start only the APIs and databases with `docker compose up -d --wait user-service ticket-service`. If the frontend container is already running, stop it with `docker compose stop frontend` to free port 8080. With Node.js 24 installed, run the following command from the repository root.

```powershell
node frontend/server.mjs
```

The default port is 8080. For another free port, set `$env:FRONTEND_PORT = "18080"` in PowerShell before starting Compose or Node.js, then open http://127.0.0.1:18080/. Compose keeps port 8080 inside the container. Use the exact configured address for Host and Origin checks. The proxy preserves successful HTTP status codes, including 201 on ticket creation.

With the default settings, open http://127.0.0.1:8080/ in Edge or Chrome. Use a configured demo account such as `ana@smartdesk.test` with the local value of `DEMO_ANA_PASSWORD`. For a technician, use `carlos@smartdesk.test` with `DEMO_CARLOS_PASSWORD`. Keep passwords out of Git. Stop the standalone Node.js process with Ctrl+C.

The [architecture diagram](../docs/architecture.svg) shows the proxy and both service calls. The server published on the host loopback interface serves a fixed list of assets and forwards POST /api/auth/login and GET /api/users/me to port 8081. Ticket requests go to port 8082. The browser confirms the account ID and role with the API. The bearer token stays in memory. Signing out clears it locally without revoking the issued token. Reloading requires a new login. Use this HTTP setup for local development only.

Check an invalid password, then each role and the sign-out button. Requesters can open and view their tickets. Technicians can claim and resolve tickets. History and changes use the real database. Sign out to change accounts. Opening index.html directly is unsupported.

The dashboard loads [display names](../docs/api.md#read-display-names) from GET /api/users/display-names. Only the current account and participants in tickets visible to that account are included. Numeric IDs remain a fallback if names are unavailable.

## Automated browser tests

Use Node.js 24 and pnpm 11. From the repository root, install the locked development dependencies once.

```sh
pnpm --dir frontend install --frozen-lockfile
```

Windows uses installed Microsoft Edge by default. On Linux and macOS, install Chromium once with `pnpm --dir frontend exec playwright install chromium`. On Windows you can also select that installation with `$env:SMARTDESK_BROWSER = 'chromium'` in PowerShell.

Run from the root after setup.

```sh
node --test frontend/tests/dashboard.test.cjs
```

Run `pnpm --dir frontend test` for both the dashboard and proxy suites. The proxy tests start local HTTP servers with a simulated API to check alternate ports, status codes and origin restrictions. Each dashboard test uses a fresh browser context. Playwright serves the local HTML, CSS and JavaScript and intercepts all API requests. No running server, Docker, credentials or database are needed. The tests cover login, logout, session expiry, requester and technician workflows, history, display names, filters, pagination and error messages. They do not validate server-side permissions or persistence.
