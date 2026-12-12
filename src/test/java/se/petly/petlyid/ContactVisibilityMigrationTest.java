package se.petly.petlyid;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V22 removes the "Visa på djurets sida" switches. A name or address an owner had hidden is
 * deleted rather than made public; everything that was shown stays. Runs the real migrations
 * on its own empty PostgreSQL: up to V19, insert rows with the old switches, then the rest.
 */
class ContactVisibilityMigrationTest {

    @Test
    void hiddenDetailsAreDeletedAndShownOnesKept() {
        DriverManagerDataSource db = new DriverManagerDataSource(
                "jdbc:tc:postgresql:17:///contact_visibility_migration?TC_DAEMON=true", "test", "test");
        Flyway.configure().dataSource(db).target("19").load().migrate();

        JdbcTemplate jdbc = new JdbcTemplate(db);
        insert(jdbc, "SHOWN001", true, true, true);
        insert(jdbc, "HIDDEN01", false, false, false);

        Flyway.configure().dataSource(db).load().migrate();

        assertThat(row(jdbc, "SHOWN001"))
                .containsEntry("contact_name", "Anna")
                .containsEntry("contact_phone", "0701234567")
                .containsEntry("contact_address", "Storgatan 1");
        assertThat(row(jdbc, "HIDDEN01"))
                .containsEntry("contact_name", null)
                .containsEntry("contact_phone", "0701234567") // the phone was always shown
                .containsEntry("contact_address", null);
        assertThat(jdbc.queryForObject("select count(*) from information_schema.columns "
                + "where table_name = 'pet' and column_name like 'show_contact_%'", Integer.class)).isZero();
    }

    private static void insert(JdbcTemplate jdbc, String code, boolean name, boolean phone, boolean address) {
        jdbc.update("insert into pet (code, contact_name, contact_phone, contact_address, show_contact_name, "
                + "show_contact_phone, show_contact_address, created_at, updated_at) "
                + "values (?, 'Anna', '0701234567', 'Storgatan 1', ?, ?, ?, current_timestamp, current_timestamp)",
                code, name, phone, address);
    }

    private static Map<String, Object> row(JdbcTemplate jdbc, String code) {
        return jdbc.queryForMap("select contact_name, contact_phone, contact_address from pet where code = ?", code);
    }
}
