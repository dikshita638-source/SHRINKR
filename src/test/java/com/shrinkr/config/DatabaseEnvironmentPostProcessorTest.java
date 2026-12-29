package com.shrinkr.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class DatabaseEnvironmentPostProcessorTest {

    private final DatabaseEnvironmentPostProcessor processor = new DatabaseEnvironmentPostProcessor();

    @Test
    void convertsRenderMysqlUrlAndRequiresSslByDefault() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("DATABASE_URL",
                        "mysql://shrinkr_user:s3cr%40t@mysql-abc.render.com:3306/shrinkr_db");

        processor.postProcessEnvironment(environment, null);

        assertThat(environment.getProperty("spring.datasource.url"))
                .startsWith("jdbc:mysql://mysql-abc.render.com:3306/shrinkr_db?")
                .contains("sslMode=REQUIRED")
                .contains("connectTimeout=10000")
                .contains("socketTimeout=30000")
                .doesNotContain("createDatabaseIfNotExist");
        assertThat(environment.getProperty("spring.datasource.username")).isEqualTo("shrinkr_user");
        assertThat(environment.getProperty("spring.datasource.password")).isEqualTo("s3cr@t");
        assertThat(environment.getProperty("spring.datasource.driver-class-name"))
                .isEqualTo("com.mysql.cj.jdbc.Driver");
    }

    @Test
    void normalizesAivenSslModeQueryParameter() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("DATABASE_URL",
                        "mysql://user:pass@aiven-host:12345/shrinkr?ssl-mode=REQUIRED&useSSL=true");

        processor.postProcessEnvironment(environment, null);

        assertThat(environment.getProperty("spring.datasource.url"))
                .startsWith("jdbc:mysql://aiven-host:12345/shrinkr?")
                .contains("sslMode=REQUIRED")
                .doesNotContain("useSSL=true")
                .doesNotContain("ssl-mode=");
    }

    @Test
    void supportsHostOnlyRemoteConfiguration() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("DB_HOST", "db.example.com")
                .withProperty("DB_PORT", "3307")
                .withProperty("DB_NAME", "links")
                .withProperty("DB_USERNAME", "app")
                .withProperty("DB_PASSWORD", "secret");

        processor.postProcessEnvironment(environment, null);

        assertThat(environment.getProperty("spring.datasource.url"))
                .startsWith("jdbc:mysql://db.example.com:3307/links?")
                .contains("sslMode=REQUIRED")
                .doesNotContain("createDatabaseIfNotExist");
        assertThat(environment.getProperty("spring.datasource.username")).isEqualTo("app");
        assertThat(environment.getProperty("spring.datasource.password")).isEqualTo("secret");
    }

    @Test
    void keepsLocalConfigurationWithoutSsl() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("DB_URL", "jdbc:mysql://localhost:3307/shrinkr?useSSL=false");

        processor.postProcessEnvironment(environment, null);

        assertThat(environment.getProperty("spring.datasource.url"))
                .startsWith("jdbc:mysql://localhost:3307/shrinkr?")
                .contains("createDatabaseIfNotExist=true")
                .contains("sslMode=DISABLED")
                .doesNotContain("useSSL=");
    }

    @Test
    void doesNothingWhenNoDatabaseConfigurationIsPresent() {
        MockEnvironment environment = new MockEnvironment();

        processor.postProcessEnvironment(environment, null);

        assertThat(environment.getPropertySources().contains("shrinkrDatabase")).isFalse();
    }

    @Test
    void explicitEnvironmentCredentialsWinOverUrlCredentials() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("DATABASE_URL", "mysql://url_user:url_pass@db.example.com:3306/shrinkr")
                .withProperty("DB_USERNAME", "env_user")
                .withProperty("DB_PASSWORD", "env_pass");

        processor.postProcessEnvironment(environment, null);

        assertThat(environment.getProperty("spring.datasource.username")).isEqualTo("env_user");
        assertThat(environment.getProperty("spring.datasource.password")).isEqualTo("env_pass");
    }
}
