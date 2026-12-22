# Backend build and manual verification

## First build and Maven TLS errors on Windows

Run Maven online for the first build or when a dependency is missing from the local cache. Omit `-o` and check that Maven settings do not enable `<offline>true</offline>`. For example, from the backend directory in Windows CMD:

```cmd
mvnw.cmd -U -B -ntp clean verify
```

If Maven Central is reachable but Java reports `PKIX path building failed`, and the required CA is already trusted by Windows, use the Windows root certificate store for this Maven invocation:

```cmd
mvnw.cmd -U -B -ntp "-Djavax.net.ssl.trustStoreType=Windows-ROOT" "-Djavax.net.ssl.trustStore=NONE" clean verify
```

The Windows store provides the trusted certificates and TLS verification remains enabled. `NONE` indicates that the store does not use a trust-store file. The `-U` option retries previously missing artifact downloads without clearing the local cache.

## Customer contact migration

`V6__require_customer_contact_details.sql` makes email, phone, and billing address `NOT NULL` and checks all required customer fields for blank values. It stops before changing the schema if existing records are incompatible. It preserves existing records and historical order snapshots.

Before starting the updated backend on the development database, run [customer-contact-preflight.sql](customer-contact-preflight.sql) in SSMS against `OrderAppDB`, or from the backend directory in Windows CMD with a Windows account that can read the database.

```cmd
sqlcmd -S tcp:localhost,1433 -d OrderAppDB -E -N -C -b -i customer-contact-preflight.sql
```

Zero result rows means no missing or blank required values were found. If any rows appear, stop before backend startup and obtain the real missing information for the listed customer numbers. This query prints identifiers and field flags only. The application validates email and phone format on customer writes.

## Customer email uniqueness preflight

Run [customer-email-preflight.sql](customer-email-preflight.sql) in SSMS against `OrderAppDB`, or from the backend directory in Windows CMD with a Windows account that can read the database.

```cmd
sqlcmd -S tcp:localhost,1433 -d OrderAppDB -E -N -C -b -i customer-email-preflight.sql
```

The query reports groups of customer IDs and numbers without printing email addresses. An empty duplicate result allows Flyway to apply `V7__enforce_unique_customer_email.sql`. If duplicate rows appear, pause migration and obtain approval for a data correction. V7 checks the same rule and stops before adding the persisted key and unique index if any duplicates exist. The index compares trimmed addresses case-insensitively across the entire directory, including archived records. The migration leaves stored customer emails unchanged.

## Remove the retired email outbox

`V8__drop_email_notifications.sql` removes the retired outbox table and its rows, indexes, and constraints. The six business tables are `dbo.customers`, `dbo.products`, `dbo.orders`, `dbo.order_items`, `dbo.stock_movements`, and `dbo.order_status_history`. Flyway's schema history table and the business number sequences are separate from those tables.

1. Verify the target database, confirm that Flyway has successfully applied V1 through V7 on an existing installation, and take a restorable backup. Stop any running OrderApp instances, including older versions that may still access the outbox.
2. In SSMS, inspect [table dependencies](https://learn.microsoft.com/en-us/sql/relational-databases/tables/view-the-dependencies-of-a-table) for `dbo.email_notifications` with an account that can view database object definitions. Check for incoming foreign keys and for views, procedures, functions, triggers, and synonyms that use the table. Review external consumers such as SQL Agent jobs, reports, and code that builds SQL dynamically. The foreign key from the outbox to `dbo.order_status_history` belongs to the outbox. If you find an incoming reference or another consumer, resolve it before applying V8.
3. Deliberately start the backend from the `backend` directory with Flyway enabled and the normal profile, with `demo` inactive. Spring Boot applies the migration with `mvnw.cmd spring-boot:run`. Use Flyway to record the change in schema history.
4. In SSMS, check the migration record and table list. Version `8` should have `success = 1`, and the six business tables above should appear. The table list can also include Flyway metadata and any local tables.

   ```sql
   SELECT version, script, success
   FROM dbo.flyway_schema_history
   WHERE version = '8';

   SELECT name
   FROM sys.tables
   WHERE schema_id = SCHEMA_ID('dbo')
   ORDER BY name;
   ```

   Confirm that `email_notifications` is absent and open the Orders, Customers, Products, and Inventory pages to verify their lists load.
