package io.prouzal.app;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("oracle-ci")
class OracleHibernateSchemaValidationIntegrationTest {

    @Autowired
    private Flyway flyway;

    @Test
    void startsApplicationWithOracleSchemaValidatedByHibernate() {
        MigrationInfo[] applied = flyway.info().applied();

        assertThat(applied).hasSize(29);
        assertThat(applied)
                .extracting(MigrationInfo::getState)
                .containsOnly(MigrationState.SUCCESS);
        flyway.validate();
    }
}
