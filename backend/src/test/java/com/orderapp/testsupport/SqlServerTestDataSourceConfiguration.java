package com.orderapp.testsupport;

import org.flywaydb.core.Flyway;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

@TestConfiguration(proxyBeanMethods = false)
public class SqlServerTestDataSourceConfiguration {

    private static final String DATABASE = "OrderAppRepositoryTestDB";
    private static final String URL = "jdbc:sqlserver://localhost:1433;databaseName=" + DATABASE
            + ";encrypt=true;trustServerCertificate=true;loginTimeout=5;lockTimeout=8000"
            + ";queryTimeout=12;cancelQueryTimeout=3;socketTimeout=20000";

    @Bean
    DataSource dataSource() throws SQLException {
        if (!"true".equals(System.getenv("ORDERAPP_RUN_REPOSITORY_TESTS"))) {
            throw new IllegalStateException("SQL Server tests require ORDERAPP_RUN_REPOSITORY_TESTS=true.");
        }

        var dataSource = new GuardedDataSource();
        dataSource.setDriverClassName("com.microsoft.sqlserver.jdbc.SQLServerDriver");
        dataSource.setUrl(URL);
        dataSource.setUsername(requiredEnvironmentVariable("ORDERAPP_TEST_DB_USERNAME"));
        dataSource.setPassword(requiredEnvironmentVariable("ORDERAPP_TEST_DB_PASSWORD"));

        try (var connection = dataSource.getConnection()) {
            // Check the target before creating or invoking Flyway.
        }
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .cleanDisabled(true).load().migrate();
        return dataSource;
    }

    private static String requiredEnvironmentVariable(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Set " + name + " for the SQL Server integration tests.");
        }
        return value;
    }

    private static final class GuardedDataSource extends DriverManagerDataSource {

        @Override
        protected Connection getConnectionFromDriver(Properties properties) throws SQLException {
            Connection connection = super.getConnectionFromDriver(properties);
            try (var statement = connection.createStatement(); var result = statement.executeQuery("SELECT DB_NAME()")) {
                if (!result.next() || !DATABASE.equals(result.getString(1))) {
                    throw new SQLException("SQL Server integration tests require " + DATABASE + ".");
                }
                return connection;
            } catch (SQLException | RuntimeException failure) {
                try {
                    connection.close();
                } catch (SQLException closeFailure) {
                    failure.addSuppressed(closeFailure);
                }
                throw failure;
            }
        }
    }
}
