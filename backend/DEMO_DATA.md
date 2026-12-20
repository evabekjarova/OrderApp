# Local demo data

The `demo` Spring profile seeds the local development database for frontend development and demonstrations. The normal profile leaves the initializer disabled. The SQL Server integration suite activates the `test` profile, which excludes the initializer even if `demo` is also active.

## Dataset

- 10 fictional clinics, pharmacies, laboratories, medical centers, and healthcare institutions. Contact details are fictional and use the reserved `example.com` email domain.
- 25 medical supply products with EUR prices, stock, and low-stock thresholds. The catalog includes gloves, masks, dressings, examination supplies, disinfectants, and diagnostic devices. `DEMO-P23` has zero stock, `DEMO-P24` has 6 units after restocking, and `DEMO-P25` has 3 after an adjustment.
- 20 orders dated December 1–20, 2026, with two orders per customer and two to five distinct products per order.

| Final status | Orders |
| --- | ---: |
| DRAFT | 5 |
| CONFIRMED | 4 |
| PROCESSING | 3 |
| SHIPPED | 3 |
| DELIVERED | 3 |
| CANCELLED | 2 |

One cancellation starts from a draft and the other follows confirmation and restores stock. Catalog creation, restocking, adjustment, confirmation, and cancellation produce the five inventory movement types. The normal workflow generates status history and pending outbox records.

## Safety and recovery

Spring Boot calls the `DemoDataInitializer` after the context starts. With `demo` active, the Flyway strategy first checks its actual SQL Server connection before allowing migrations. The runner verifies its own connection again. Both checks require the database name `OrderAppDB` and loopback addresses on both ends of the TCP connection. A mismatch aborts startup.

The runner holds a SQL Server application lock on a separate connection so simultaneous initializer processes cannot both seed the database. Use the project's normal connection pool with capacity for at least two connections. All data changes go through the existing services using their regular transactions and returned versions. No schema changes, Flyway clean, or identity resets are needed.

The reserved markers `DEMO-Cxx | ` and `DEMO-Pxx | ` identify customer and product names, and `DEMO-Oxx | ` identifies order notes. Keep these markers reserved and run demo initialization while nobody is editing demo rows. The runner checks for duplicate markers and incompatible records, then resumes missing items or status transitions using persisted versions and history. It recognizes the inventory examples by movement history so a retry cannot apply the same stock change twice on an unchanged dataset.

If a run is interrupted, rerun the same command. Completed service transactions are retained. If startup reports that a demo record differs from the seed plan, inspect the indicated marker before retrying. The initializer does not automatically overwrite, reactivate, or recreate a marked soft-deleted order. Keep marker text intact. The existing schema has no immutable demo key, so manually removing a marker can make the row undiscoverable. Copying a demo order can also copy its marker. For deliberate edits or copies, start in the normal profile and inspect any resulting conflicts before another demo run.

## Email

Seeding does not send email or generate PDFs. It uses reserved `example.com` recipients and leaves the workflow's outbox records in `PENDING`.

Before implementing the delivery worker, add a fail-closed check that excludes reserved example-domain recipients and orders with demo markers from SMTP delivery in **every** profile. Demo rows survive a restart without `demo`, so a profile check alone cannot protect delivery. Test the exclusion with SMTP disabled or with a local capture server.

## Start and verify from Windows CMD

Use the existing local datasource configuration for `OrderAppDB`. Wait for approval before starting the initializer against SQL Server.

    cd /d "%USERPROFILE%\Desktop\OrderApp\backend"
    mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=demo

Wait for `Demo data initialization completed.`. With the server running on its default port, open a second CMD window and verify the three counts in the `totalElements` fields.

    curl.exe "http://localhost:8080/api/customers?search=DEMO-C&pageSize=100"
    curl.exe "http://localhost:8080/api/products?search=DEMO-P&pageSize=100"
    curl.exe "http://localhost:8080/api/orders?search=DEMO-C&pageSize=100"

Expect 10 customers, 25 products, and 20 orders. Inspect the order summaries for the status distribution. Use the returned order and product IDs with the history endpoints in [API.md](API.md). A second run against an unchanged demo dataset reports zero new customers, products, and orders.

To deactivate seeding, stop the demo process with Ctrl+C, clear `SPRING_PROFILES_ACTIVE` if it was set in CMD, and start normally. Existing demo records remain available.

    set "SPRING_PROFILES_ACTIVE="
    mvnw.cmd spring-boot:run
