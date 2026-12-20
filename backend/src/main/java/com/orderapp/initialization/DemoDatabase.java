package com.orderapp.initialization;

import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Set;

@Configuration(proxyBeanMethods = false)
@Profile("demo & !test")
class DemoDatabase {

    private static final Set<String> LOOPBACK = Set.of("127.0.0.1", "::1", "::ffff:127.0.0.1");

    @Bean
    FlywayMigrationStrategy demoFlywayMigrationStrategy() {
        return flyway -> {
            try (var connection = flyway.getConfiguration().getDataSource().getConnection()) {
                verify(connection);
            } catch (SQLException failure) {
                throw new IllegalStateException("Could not verify the local demo database before Flyway.");
            }
            flyway.migrate();
        };
    }

    static void verify(Connection connection) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.setQueryTimeout(5);
            try (var result = statement.executeQuery("""
                    SELECT DB_NAME(), CONVERT(varchar(48), CONNECTIONPROPERTY('local_net_address')),
                           CONVERT(varchar(48), CONNECTIONPROPERTY('client_net_address'))
                    """)) {
                if (result.next() && "OrderAppDB".equals(result.getString(1))
                        && isLoopback(result.getString(2)) && isLoopback(result.getString(3))) {
                    return;
                }
            }
        }
        throw new IllegalStateException("Demo initialization requires OrderAppDB on a local loopback SQL Server connection.");
    }

    private static boolean isLoopback(String address) {
        return address != null && LOOPBACK.contains(address);
    }

    static void lock(Connection connection) throws SQLException {
        // The caller holds this connection separately from the transactions opened by application services.
        try (var statement = connection.createStatement()) {
            statement.setQueryTimeout(5);
            try (var result = statement.executeQuery("""
                    IF @@TRANCOUNT = 0 BEGIN TRANSACTION;
                    DECLARE @result int;
                    EXEC @result = sys.sp_getapplock @Resource = N'OrderApp.DemoData',
                         @LockMode = 'Exclusive', @LockOwner = 'Transaction', @LockTimeout = 0;
                    SELECT @result;
                    """)) {
                if (result.next() && result.getInt(1) >= 0) {
                    return;
                }
            }
        }
        throw new IllegalStateException("Could not acquire the demo data lock. Stop other demo runs and retry.");
    }
}
