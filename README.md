# OrderApp

## Project Overview

OrderApp is a web application for managing medical supply orders, customer records, products, and inventory. It opens on the Orders page and includes dedicated Customers, Products, and Inventory pages.

## Features

- Master–detail view of orders and their line items.
- Create, view, edit, and delete draft orders and order items.
- Automatic calculation of item subtotals and order totals.
- Order search, date filtering, sorting, and server-side pagination.
- Copy existing orders with their items into new drafts.
- Customer and product management with archiving and reactivation.
- Searchable customer and product selection in order forms, with quick customer creation.
- Order status management and status history.
- Automatic stock deduction on confirmation and restoration on eligible cancellation.
- Inventory management, low-stock monitoring, restocking, and stock adjustments.
- Stock movement history with filtering and sorting.
- Input validation and structured API errors.

The standard workflow is `DRAFT → CONFIRMED → PROCESSING → SHIPPED → DELIVERED`. Orders dated today or earlier are allowed. Confirmation requires at least one item, active customer and product records, and enough stock. It deducts stock. Draft, confirmed, and processing orders can be cancelled with a reason. Cancelling after confirmation restores the deducted stock.

Stock cannot fall below zero, stock adjustments require a reason, and customer email addresses are required and unique regardless of case.

## Technology Stack

| Area | Technologies |
| --- | --- |
| Backend | Java 21, Spring Boot 4.2.1, Spring MVC, Spring Data JPA, Hibernate, Maven Wrapper |
| Database | SQL Server 2022, Microsoft JDBC Driver, Flyway |
| Frontend | React 19, TypeScript 6, Vite 8, React Router, TanStack Query, Tailwind CSS, Radix UI, React Hook Form, Zod |

## Project Structure

| Path | Contents |
| --- | --- |
| `backend/src/main/java/com/orderapp/` | REST controllers, services, repositories, models, and demo initialization |
| `backend/src/main/resources/` | Application configuration and Flyway migrations in `db/migration/` |
| `frontend/src/features/` | Orders, Customers, Products, and Inventory |
| `frontend/src/app/` and `frontend/src/components/` | Routing, providers, and shared UI |

## Database Design

The `dbo` schema has six business tables. `customers` have `orders`, and `order_items` link orders to `products` and store quantities and EUR unit prices. `order_status_history` records order transitions, and `stock_movements` records product stock changes. Three sequences generate business numbers for customers, products, and orders.

## Prerequisites

- Git, JDK 21, and Node.js 22.15 or later in the 22.x release line (or a compatible newer LTS) with npm.
- A local SQL Server 2022 instance and SQL Server Management Studio (SSMS) or an equivalent SQL client.
- Access to Maven Central and the npm registry for the first run.

## Installation and Configuration

```sh
git clone https://github.com/evabekjarova/OrderApp.git
cd OrderApp
```

### SQL Server

1. Enable TCP/IP for the local instance in SQL Server Configuration Manager. Use port `1433` or set the actual TCP port in `DB_URL`. In SSMS, select **SQL Server and Windows Authentication mode** in the server's Security settings. Restart the Database Engine service after changing its settings. [TCP port setup](https://learn.microsoft.com/sql/database-engine/configure-windows/configure-a-server-to-listen-on-a-specific-tcp-port), [authentication setup](https://learn.microsoft.com/sql/relational-databases/security/choose-an-authentication-mode)
2. As a SQL Server administrator, run the following once in SSMS to create a fresh database and a dedicated login. Replace the password placeholder before executing.

   ```sql
   USE master;
   GO
   CREATE DATABASE [OrderAppDB];
   GO
   CREATE LOGIN [orderapp_local] WITH PASSWORD = N'<replace-with-a-strong-password>';
   GO
   USE [OrderAppDB];
   GO
   CREATE USER [orderapp_local] FOR LOGIN [orderapp_local] WITH DEFAULT_SCHEMA = [dbo];
   GRANT CREATE TABLE TO [orderapp_local];
   GRANT ALTER, REFERENCES, SELECT, INSERT, UPDATE, DELETE ON SCHEMA::dbo TO [orderapp_local];
   GO
   ```

   These grants are scoped to the local database. `ALTER ON SCHEMA::dbo` permits Flyway's table and index changes and sequence creation. The schema-level `UPDATE` grant permits use of the sequences. [Schema permissions](https://learn.microsoft.com/sql/t-sql/statements/grant-schema-permissions-transact-sql), [sequence creation](https://learn.microsoft.com/sql/t-sql/statements/create-sequence-transact-sql), [sequence use](https://learn.microsoft.com/sql/t-sql/functions/next-value-for-transact-sql)

3. Verify that the new login can connect to `tcp:localhost,1433` and open `OrderAppDB`. If SSMS rejects a self-signed certificate on your local instance, enable **Trust server certificate** for that local connection.

### Environment variables

Copy [`backend/.env.example`](backend/.env.example) to `backend/.env` and enter your local settings as unquoted Java properties.

```properties
DB_URL=jdbc:sqlserver://localhost:1433;databaseName=OrderAppDB;encrypt=true;trustServerCertificate=true
DB_USERNAME=orderapp_local
DB_PASSWORD=your_local_database_password
```

Spring Boot reads this file when started from `backend/`. Process environment variables take precedence. The example URL encrypts traffic and skips certificate validation for local use. Use `trustServerCertificate=false` with a trusted server certificate. Keep database credentials out of Git and frontend configuration. [JDBC connection properties](https://learn.microsoft.com/sql/connect/jdbc/setting-the-connection-properties)

The frontend defaults to `http://localhost:8080/api`. To override it, copy [`frontend/.env.example`](frontend/.env.example) to `frontend/.env.local` and set `VITE_API_BASE_URL`. If the frontend origin changes, set `ORDERAPP_CORS_ALLOWED_ORIGIN` on the backend to that exact origin without a trailing slash.

## Running the Application

**Backend** — from the repository root in Windows CMD:

```cmd
cd backend
mvnw.cmd spring-boot:run
```

On macOS or Linux, use `sh ./mvnw spring-boot:run` from `backend/`. Flyway applies migrations automatically. Check the API at [localhost:8080/api/orders](http://localhost:8080/api/orders). The orders page is empty before any orders are added.

**Frontend** — from the repository root in a second terminal:

```sh
cd frontend
npm ci
npm run dev
```

Open [localhost:5173](http://localhost:5173). Vite requires port `5173` to be free. Create a customer and a product to start entering orders, or load the sample data below.

## Demo Data

To load 10 fictional customers, 25 products, and 20 orders, stop the backend and restart it from `backend/` with the `demo` profile:

```cmd
mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=demo
```

On macOS or Linux, replace `mvnw.cmd` with `sh ./mvnw`. The profile requires a loopback TCP connection to a database named `OrderAppDB`. Wait for `Demo data initialization completed.`. See the [demo data guide](backend/DEMO_DATA.md) for verification and rerun instructions.

## API Documentation

See the [REST API reference](backend/API.md) for endpoints, request and response examples, filters, pagination, and error responses.
