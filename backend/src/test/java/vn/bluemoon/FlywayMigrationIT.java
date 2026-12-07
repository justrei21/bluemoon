package vn.bluemoon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.bluemoon.config.AppProperties;
import vn.bluemoon.config.SecretValidator;
import vn.bluemoon.support.AbstractIntegrationTest;

class FlywayMigrationIT extends AbstractIntegrationTest {

    private static final List<String> EXPECTED_PHASE1_TABLES = List.of(
            "residents",
            "users",
            "floors",
            "apartments",
            "households",
            "residency_changes",
            "temporary_residences",
            "temporary_absences",
            "vehicles",
            "fee_types",
            "fee_rates",
            "collection_periods",
            "bills",
            "invoices",
            "invoice_items",
            "contribution_types",
            "contributions",
            "resident_contributions",
            "payments",
            "payment_references",
            "audit_logs"
    );

    private static final List<String> FORBIDDEN_PHASE2_3_TABLES = List.of(
            "parking_slots",
            "parking_assignments",
            "bank_transactions",
            "notifications",
            "complaints",
            "password_reset_otps"
    );

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Environment environment;

    @Autowired
    private SecretValidator secretValidator;

    @Autowired
    private AppProperties appProperties;

    @Test
    void contextLoads_flywayAppliedV1_andExactly21Phase1TablesExist() {
        List<String> activeProfiles = Arrays.asList(environment.getActiveProfiles());
        assertThat(activeProfiles)
                .contains("test")
                .doesNotContain("dev");

        assertThatCode(() -> secretValidator.validateBootstrapAdmin(appProperties.getBootstrapAdmin()))
                .doesNotThrowAnyException();

        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied).hasSize(1);
        assertThat(applied[0].getVersion().getVersion()).isEqualTo("1");
        assertThat(applied[0].getState()).isEqualTo(MigrationState.SUCCESS);

        List<String> tables = jdbcTemplate.queryForList(
                        """
                        SELECT LOWER(table_name)
                        FROM information_schema.tables
                        WHERE table_schema = DATABASE()
                          AND table_type = 'BASE TABLE'
                        """,
                        String.class
                )
                .stream()
                .map(name -> name.toLowerCase(Locale.ROOT))
                .filter(name -> !"flyway_schema_history".equals(name))
                .toList();

        assertThat(tables)
                .hasSize(21)
                .containsExactlyInAnyOrderElementsOf(EXPECTED_PHASE1_TABLES);

        for (String forbiddenTable : FORBIDDEN_PHASE2_3_TABLES) {
            assertThat(tables).doesNotContain(forbiddenTable);
        }
    }
}
