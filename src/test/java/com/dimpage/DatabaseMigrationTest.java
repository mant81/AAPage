package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import java.sql.*;
import java.util.*;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class DatabaseMigrationTest {
    private Flyway migration(DataSource source) {
        return Flyway.configure().dataSource(source).baselineVersion("0").cleanDisabled(true).load();
    }

    private DataSource h2() {
        return new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MariaDB;DB_CLOSE_DELAY=-1", "sa", "");
    }

    @Test
    void createsFreshSchemaAndRepeatsWithoutChanges() {
        checkFresh(h2());
    }

    @Test
    void preservesLegacyWorkspaceAndAddsAuthenticationFields() {
        checkLegacy(h2());
    }

    @Test
    void refusesUnknownSchemaWithoutCreatingApplicationTables() {
        DataSource source = h2();
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE TABLE unrelated(id INTEGER)");
        assertThrows(IllegalStateException.class, () -> DatabaseMigration.migrate(migration(source)));
        assertThrows(org.springframework.dao.DataAccessException.class, () -> jdbc.queryForObject("SELECT COUNT(*) FROM dim_users", Integer.class));
    }

    @Test
    @EnabledIfEnvironmentVariable(named="DIMPAGE_TEST_MARIADB_URL",matches=".+")
    void mariaDbFreshSchemaIsRepeatable() { withMaria(this::checkFresh); }

    @Test
    @EnabledIfEnvironmentVariable(named="DIMPAGE_TEST_MARIADB_URL",matches=".+")
    void mariaDbLegacyWorkspaceIsPreserved() { withMaria(this::checkLegacy); }

    @Test void readOnlyMaintenanceRefusesPendingMigrationsWithoutApplyingThem(){
        DataSource source=h2();var initial=Flyway.configure().dataSource(source).target("1").load();initial.migrate();var current=migration(source);assertThrows(RuntimeException.class,()->DatabaseMigration.validateOnly(current));assertEquals("1",current.info().current().getVersion().toString());assertThrows(org.springframework.dao.DataAccessException.class,()->new JdbcTemplate(source).queryForObject("SELECT COUNT(*) FROM dim_auth_devices",Integer.class));
    }

    @Test void upgradesV12WithoutChangingPrivateWorkspace(){checkPortalUpgrade(h2());}
    @Test @EnabledIfEnvironmentVariable(named="DIMPAGE_TEST_MARIADB_URL",matches=".+")
    void mariaDbV12PortalUpgradePreservesPrivateWorkspace(){withMaria(this::checkPortalUpgrade);}
    private void checkPortalUpgrade(DataSource source){
        Flyway.configure().dataSource(source).target("12").load().migrate();var db=new JdbcTemplate(source);
        db.update("INSERT INTO dim_users(id,email,display_name,password_hash) VALUES('portal-legacy','portal-legacy@example.test','기존 회원','unchanged-hash')");
        String payload="{\"projects\":[{\"id\":\"private-A\",\"name\":\"비공개 프로젝트\"}],\"qas\":[{\"title\":\"자동 공개 금지\"}]}";
        db.update("INSERT INTO dim_workspaces(owner_id,revision,payload) VALUES('portal-legacy',41,?)",payload);
        var current=migration(source);DatabaseMigration.migrate(current);assertEquals("14",current.info().current().getVersion().toString());
        assertEquals(payload,db.queryForObject("SELECT payload FROM dim_workspaces WHERE owner_id='portal-legacy'",String.class));assertEquals(41,db.queryForObject("SELECT revision FROM dim_workspaces WHERE owner_id='portal-legacy'",Integer.class));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM dim_customer_portals",Integer.class));assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM dim_portal_qas",Integer.class));
        assertTrue(current.validateWithResult().validationSuccessful);
    }

    private void checkFresh(DataSource source) {
        Flyway flyway = migration(source);
        DatabaseMigration.migrate(flyway);
        DatabaseMigration.migrate(flyway);
        var jdbc = new JdbcTemplate(source);
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM dim_users", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM dim_auth_devices", Integer.class));
        assertEquals("14", flyway.info().current().getVersion().toString());
        assertTrue(flyway.validateWithResult().validationSuccessful);
    }

    private void checkLegacy(DataSource source) {
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE TABLE dim_users(id VARCHAR(36) PRIMARY KEY,email VARCHAR(254) NOT NULL UNIQUE,display_name VARCHAR(80) NOT NULL,password_hash VARCHAR(255) NOT NULL,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
        jdbc.execute("CREATE TABLE dim_workspaces(owner_id VARCHAR(36) PRIMARY KEY REFERENCES dim_users(id),revision BIGINT NOT NULL DEFAULT 0,payload LONGTEXT NOT NULL,updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
        String payload = "{\"schemaVersion\":1,\"pages\":[{\"id\":\"legacy\",\"title\":\"한글 보존\"}],\"vault\":{\"version\":1,\"ciphertext\":\"unchanged-fixture\"}}";
        jdbc.update("INSERT INTO dim_users(id,email,display_name,password_hash) VALUES(?,?,?,?)","legacy-user","legacy@example.test","기존 사용자","fixture-hash");
        jdbc.update("INSERT INTO dim_workspaces(owner_id,revision,payload) VALUES(?,?,?)","legacy-user",37,payload);
        Flyway flyway = migration(source);
        DatabaseMigration.migrate(flyway);
        DatabaseMigration.migrate(flyway);
        assertEquals(payload,jdbc.queryForObject("SELECT payload FROM dim_workspaces WHERE owner_id='legacy-user'",String.class));
        assertEquals(37,jdbc.queryForObject("SELECT revision FROM dim_workspaces WHERE owner_id='legacy-user'",Long.class));
        assertEquals(0,jdbc.queryForObject("SELECT session_version FROM dim_users WHERE id='legacy-user'",Long.class));
        assertNull(jdbc.queryForObject("SELECT verified_at FROM dim_users WHERE id='legacy-user'",Timestamp.class));
        assertEquals("ACTIVE",jdbc.queryForObject("SELECT status FROM dim_users WHERE id='legacy-user'",String.class));
        assertTrue(flyway.validateWithResult().validationSuccessful);
    }

    private void withMaria(Consumer<DataSource> check) {
        String url = System.getenv("DIMPAGE_TEST_MARIADB_URL");
        if (!url.matches("jdbc:mariadb://(127\\.0\\.0\\.1|localhost):[0-9]+/?"))
            throw new IllegalArgumentException("MariaDB tests require a dedicated loopback server URL without a database");
        String user = System.getenv("DIMPAGE_TEST_MARIADB_USER");
        String password = System.getenv("DIMPAGE_TEST_MARIADB_PASSWORD");
        String database = "dimpage_test_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection admin = DriverManager.getConnection(url,user,password);
             Statement statement = admin.createStatement()) {
            statement.execute("CREATE DATABASE " + database + " CHARACTER SET utf8mb4");
            try {
                check.accept(new DriverManagerDataSource(url.replaceAll("/+$","")+"/"+database,user,password));
            } finally {
                statement.execute("DROP DATABASE " + database);
            }
        } catch (SQLException exception) { throw new IllegalStateException("Isolated MariaDB migration test failed",exception); }
    }
}
