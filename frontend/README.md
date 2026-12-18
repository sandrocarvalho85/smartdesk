# SmartDesk Web

Standalone optional browser interface for the SmartDesk course project. Stage 10.2 is a simulation with fictional data. Open index.html in Edge or Chrome. No server, Docker, credentials or installation is required. Keep css/ and js/ beside index.html.

## Quick check

Create a ticket as Ana. Switch to Carlos, claim it and record a resolution. Switch back to Ana and confirm three history entries. Reload to restore the initial list. No data leaves this page. Never enter real passwords into this demo.

## Layout

- index.html loads the stylesheet and deferred scripts.
- css/styles.css handles desktop and narrow screens.
- js/demo.js stores fictional accounts and tickets in memory.
- js/ui.js provides visual helpers.
- js/dashboard.js handles navigation, search, filters and pagination.
- js/dialogs.js presents forms and history.
- js/app.js binds actions and starts the dashboard.

## Running from the project root

Open frontend/index.html directly or use JDK 21 to serve only this folder from PowerShell.

```powershell
jwebserver -b 127.0.0.1 -p 8080 -d (Resolve-Path .\frontend).Path
```

Open http://127.0.0.1:8080/ and press Ctrl+C when finished. Do not serve the repository root. Compose currently runs only the two APIs and their databases.
