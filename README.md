# TraceLens

TraceLens is a React, JavaScript, and Vite frontend prototype for an observability workspace. It includes a responsive application shell and pages for overview, applications, logs, incidents, root cause analysis, distributed traces, metrics, AI assistance, integrations, reports, and settings.

## Run locally

```sh
npm install
npm run dev
```

Run `npm run build` for a production build and `npm run lint` for lint checks.

## Data and backend status

This repository was initialized as a frontend-only project; no Spring Boot service or API contracts were present to inspect. Telemetry visible in the interface is sample data for local preview and is labeled accordingly. RCA explanations are explicitly hypotheses, not live model output or verified findings. The assistant does not fabricate answers, and preview integrations do not contact external services.

Copy `.env.example` to `.env.local` and set `VITE_API_BASE_URL` only after confirming the backend base URL. `src/services/api.js` provides a centralized Axios client and authentication-required signal, but feature endpoints and API calls are intentionally not implemented until the backend contracts are available.

## Frontend structure

- `src/App.jsx` contains the shell, routes, shared controls, and preview workspaces.
- `src/index.css` defines the dark and light design systems and responsive layouts.
- `src/services/api.js` owns shared HTTP configuration.
