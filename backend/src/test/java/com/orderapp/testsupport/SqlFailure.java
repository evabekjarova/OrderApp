package com.orderapp.testsupport;

import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Replaces one Hibernate write with SQL targeting a missing table, on the request thread only. */
public final class SqlFailure implements StatementInspector {

    public static final String MISSING_TABLE = "dbo.__orderapp_phase6_failure";

    private static final Pattern WRITE = Pattern.compile(
            "(?i)^\\s*(insert\\s+into|update)\\s+([\\w.\\[\\]]+)(?=\\s|\\()");

    private final ThreadLocal<Attempt> active = new ThreadLocal<>();

    public Attempt failOn(String table, int occurrence) {
        if (active.get() != null) {
            throw new IllegalStateException("A SQL failure is already armed on this thread.");
        }
        var attempt = new Attempt(table, occurrence);
        active.set(attempt);
        return attempt;
    }

    @Override
    public String inspect(String sql) {
        var attempt = active.get();
        if (attempt == null || attempt.triggered) {
            return sql;
        }
        var match = WRITE.matcher(sql);
        if (!match.find()) {
            return sql;
        }

        String qualified = match.group(2).replace("[", "").replace("]", "").toLowerCase(Locale.ROOT);
        String table = qualified.substring(qualified.lastIndexOf('.') + 1);
        if (table.equals(attempt.table) && ++attempt.matches == attempt.occurrence) {
            attempt.triggered = true;
            return sql.substring(0, match.start(2)) + MISSING_TABLE + sql.substring(match.end(2));
        }
        attempt.priorWrites.add(table);
        return sql;
    }

    public final class Attempt implements AutoCloseable {

        private final String table;
        private final int occurrence;
        private final List<String> priorWrites = new ArrayList<>();
        private int matches;
        private boolean triggered;

        private Attempt(String table, int occurrence) {
            this.table = table;
            this.occurrence = occurrence;
        }

        public boolean triggered() {
            return triggered;
        }

        public List<String> priorWrites() {
            return List.copyOf(priorWrites);
        }

        @Override
        public void close() {
            active.remove();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Configuration {

        @Bean
        SqlFailure sqlFailure() {
            return new SqlFailure();
        }

        @Bean
        HibernatePropertiesCustomizer sqlFailureInspector(SqlFailure inspector) {
            return properties -> properties.put("hibernate.session_factory.statement_inspector", inspector);
        }
    }
}
