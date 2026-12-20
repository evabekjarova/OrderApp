package com.orderapp.testsupport;

import com.orderapp.OrderappApplication;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
@EnabledIfEnvironmentVariable(named = "ORDERAPP_RUN_REPOSITORY_TESTS", matches = "true")
@SpringBootTest(classes = {OrderappApplication.class, SqlServerTestDataSourceConfiguration.class,
        SqlFailure.Configuration.class}, webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "spring.config.location=classpath:/sql-server-integration.properties",
                "spring.config.additional-location=",
                "spring.config.import=",
                "spring.flyway.enabled=false",
                "spring.sql.init.mode=never",
                "spring.mail.test-connection=false"
        })
@AutoConfigureMockMvc
@ActiveProfiles("test")
public @interface SqlServerBackendTest {
}
