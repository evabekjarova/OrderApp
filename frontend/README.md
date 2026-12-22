# OrderApp frontend

OrderApp is a React and TypeScript workspace for managing medical supply orders. Orders includes the server-backed order list, selected-order details, and order workflows. Customers and Products provide catalog management. Inventory provides stock records, restocking, corrections, and movement history.

## Local development on Windows CMD

Use Node.js 22.15.0 and npm 10.9.2, or a compatible later version. From the project checkout:

    cd /d "%USERPROFILE%\Desktop\OrderApp\frontend"
    npm ci
    npm run dev

Open `http://localhost:5173`. Vite uses a strict port because Spring Boot's default CORS policy accepts that exact origin. If port 5173 is occupied, stop the other process before restarting. Use `localhost` in the browser for API requests under the default backend configuration.

The Orders workspace requires the running backend. The default API URL is `http://localhost:8080/api`. To override it, use the ignored frontend environment file:

    copy .env.example .env.local

Edit `VITE_API_BASE_URL` in `.env.local` and restart Vite. Vite exposes `VITE_*` values to the browser. Keep database credentials and other secrets outside the frontend environment.

## Source layout

- `src/app/` contains providers, route configuration, and navigation metadata. The root path redirects to `/orders`. Unknown paths render the shared layout and a recovery link.
- `src/components/layout/` contains the responsive shell and page header. `src/components/ui/` contains local shadcn-style primitives configured through `components.json`, with Radix UI for interactive controls. `src/components/shared/` contains loading, empty, and error displays.
- `src/features/` contains the Orders, Customers, Products, and Inventory pages. Keep future feature API functions, types, validation, forms, and queries with their feature.
- `src/lib/api-client.ts` wraps the native Fetch API. It sends JSON, encodes query parameters, accepts an abort signal, and returns `undefined` for an empty body. It preserves the HTTP status, parsed ProblemDetail, code, detail, and field errors. Abort errors pass through to the caller. Shared pagination, error, and money types are in `src/types/api.ts`. Keep money as decimal strings at the API boundary.
- `src/index.css` holds Tailwind CSS v4 theme tokens. The `@/` alias points to `src/` in TypeScript, Vite, and shadcn configuration.

The Query client uses a 30-second freshness window and one retry for network or 5xx query failures. Mutation retries are disabled. Sonner handles notifications and React Hook Form, Zod, and the resolver package are available for feature forms. See the backend [API contract](../backend/API.md).

## Verification

    npm exec -- tsc -b
    npm run build
    npm run lint

When the backend and existing demo data are available, follow the manual [Orders checklist](ORDERS_TESTING.md) and the [Customers, Products and Inventory checklist](MANAGEMENT_TESTING.md).

The production host must serve `index.html` as the SPA fallback for client-side route URLs such as `/orders`.
