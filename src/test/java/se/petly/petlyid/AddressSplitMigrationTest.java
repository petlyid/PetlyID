package se.petly.petlyid;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V25 splits the home address into street, postcode and town. Addresses saved as one line are
 * split when they clearly end in a postcode and a town; anything else stays in the street field.
 * Runs the real migrations on its own empty PostgreSQL: up to V24, insert rows, then the rest.
 */
class AddressSplitMigrationTest {

    @Test
    void oneLineAddressesAreSplitWhenTheyEndInPostcodeAndTown() {
        DriverManagerDataSource db = new DriverManagerDataSource(
                "jdbc:tc:postgresql:17:///address_split_migration?TC_DAEMON=true", "test", "test");
        Flyway.configure().dataSource(db).target("24").load().migrate();

        JdbcTemplate jdbc = new JdbcTemplate(db);
        insert(jdbc, "COMMA001", "Storgatan 12, 123 45 Lund");
        insert(jdbc, "NOSPACE1", "Storgatan 12 B 12345 Upplands Väsby");
        insert(jdbc, "LGH00001", "Lgh 1102/3, Storgatan 5, 211 22 Malmö");
        insert(jdbc, "STREET01", "Storgatan 12");
        insert(jdbc, "TOWNONLY", "Storgatan 12, Lund");
        insert(jdbc, "EMPTY001", null);

        Flyway.configure().dataSource(db).load().migrate();

        assertThat(row(jdbc, "COMMA001")).containsEntry("contact_address", "Storgatan 12")
                .containsEntry("contact_postcode", "123 45").containsEntry("contact_city", "Lund");
        assertThat(row(jdbc, "NOSPACE1")).containsEntry("contact_address", "Storgatan 12 B")
                .containsEntry("contact_postcode", "123 45").containsEntry("contact_city", "Upplands Väsby");
        assertThat(row(jdbc, "LGH00001")).containsEntry("contact_address", "Lgh 1102/3, Storgatan 5")
                .containsEntry("contact_postcode", "211 22").containsEntry("contact_city", "Malmö");
        // Not clear enough to split: left as it was, the owner adds the rest on the next save
        assertThat(row(jdbc, "STREET01")).containsEntry("contact_address", "Storgatan 12")
                .containsEntry("contact_postcode", null).containsEntry("contact_city", null);
        assertThat(row(jdbc, "TOWNONLY")).containsEntry("contact_address", "Storgatan 12, Lund")
                .containsEntry("contact_postcode", null).containsEntry("contact_city", null);
        assertThat(row(jdbc, "EMPTY001")).containsEntry("contact_address", null)
                .containsEntry("contact_postcode", null).containsEntry("contact_city", null);
    }

    private static void insert(JdbcTemplate jdbc, String code, String address) {
        jdbc.update("insert into pet (code, contact_address, created_at, updated_at) "
                + "values (?, ?, current_timestamp, current_timestamp)", code, address);
    }

    private static Map<String, Object> row(JdbcTemplate jdbc, String code) {
        return jdbc.queryForMap("select contact_address, contact_postcode, contact_city from pet where code = ?", code);
    }
}
