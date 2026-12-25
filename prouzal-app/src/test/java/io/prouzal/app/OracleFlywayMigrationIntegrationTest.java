package io.prouzal.app;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationState;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class OracleFlywayMigrationIntegrationTest {

    @Test
    void appliesEveryVersionedMigrationToOracle() {
        String url = System.getenv("DB_URL");
        String username = System.getenv("DB_USERNAME");
        String password = System.getenv("DB_PASSWORD");
        assumeTrue(url != null && !url.isBlank(),
                "Oracle migration integration test requires DB_URL");
        assumeTrue(username != null && !username.isBlank(),
                "Oracle migration integration test requires DB_USERNAME");
        assumeTrue(password != null && !password.isBlank(),
                "Oracle migration integration test requires DB_PASSWORD");

        Flyway flyway = Flyway.configure()
                .dataSource(url, username, password)
                .locations("classpath:db/migration")
                .cleanDisabled(true)
                .load();

        flyway.migrate();

        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied).hasSize(29);
        assertThat(applied)
                .extracting(MigrationInfo::getState)
                .containsOnly(MigrationState.SUCCESS);
        flyway.validate();
    }
}
