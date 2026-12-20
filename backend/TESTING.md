# Backend tests

## Offline verification

```cmd
mvnw.cmd -o -B -ntp -DskipTests clean test-compile
mvnw.cmd -o -B -ntp -Dtest=DemoDataInitializerTest,ApiMvcTest,DtoValidationTest,DtoMappingTest,CustomerServiceTest,ProductServiceTest,StockMovementServiceTest,OrderServicesTest,OrderStatusServiceTest test
```

These commands compile the SQL Server test sources and run the unit and isolated MockMvc tests. They do not run the database suites.

The initializer unit tests use simulated database and service responses. See [DEMO_DATA.md](DEMO_DATA.md) for the local demo profile and its separate approval requirement.

## SQL Server suites

The database suites require approval before execution. The only target is the existing local `OrderAppRepositoryTestDB` at `localhost:1433`. Its dedicated login needs access to that database, permissions for the fixture operations, and permissions to apply any pending Flyway migrations. Grant access only on the test database. The test DataSource uses the existing Microsoft JDBC driver with bounded timeouts.

From Windows CMD, set the opt-in and credentials after approval. Enter the test password at the prompt. CMD displays the prompt input. These variables are local to the CMD session.

```cmd
cd /d "%USERPROFILE%\Desktop\OrderApp\backend"
set "ORDERAPP_RUN_REPOSITORY_TESTS=true"
set "ORDERAPP_TEST_DB_USERNAME=orderapp_test_user"
set "ORDERAPP_TEST_DB_PASSWORD="
set /p "ORDERAPP_TEST_DB_PASSWORD=Enter the dedicated SQL Server test password: "
```

Run the repository tests, the full-backend tests, or the complete suite with the corresponding command.

```cmd
mvnw.cmd -o -B -ntp -Dtest=RepositoryIntegrationTest test
mvnw.cmd -o -B -ntp -Dtest=OrderappApplicationTests,BackendCrudIntegrationTest,BackendWorkflowIntegrationTest,BackendConcurrencyIntegrationTest test
mvnw.cmd -o -B -ntp clean test
```

Clear the variables when finished or close the CMD session.

```cmd
set "ORDERAPP_TEST_DB_PASSWORD="
set "ORDERAPP_TEST_DB_USERNAME="
set "ORDERAPP_RUN_REPOSITORY_TESTS="
```

## Isolation

- All database tests require the explicit environment opt-in. The context smoke test also uses the guarded SQL Server configuration. Its default application configuration is replaced by a test-only classpath file.
- Every connection verifies `DB_NAME()` before it is returned to Flyway, Hibernate, or the tests. The target URL is fixed. Flyway clean is disabled, and the migration history is preserved.
- MockMvc uses the full application context with the real controllers, services, repositories, and transactions. API fixtures are committed by the application and cleaned up by unique fixture name in foreign key order. SQL Server identity and sequence counters can advance during the suite.
- Rollback tests use a request-thread Hibernate statement inspector to redirect a selected write to a verified missing table. SQL Server raises the failure during the normal application transaction. The tests verify the persisted outcome in a new transaction. The injector requires no test triggers, schema changes, service mocks, or production code.
- The concurrency cases run in separate MockMvc worker threads with a start barrier and bounded client and JDBC timeouts. Run this suite against the dedicated database without other processes writing to its fixtures.
