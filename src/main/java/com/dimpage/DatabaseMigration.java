package com.dimpage;

import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.*;

@Configuration
public class DatabaseMigration {
    @Bean
    FlywayMigrationStrategy migrateApplicationSchema(@org.springframework.beans.factory.annotation.Value("${dimpage.maintenance.read-only:false}") boolean readOnly) {
        return readOnly ? DatabaseMigration::validateOnly : DatabaseMigration::migrate;
    }

    static void validateOnly(Flyway flyway) {
        flyway.validate();
        if(flyway.info().current()==null||flyway.info().pending().length!=0)throw new IllegalStateException("백업 전에 현재 스키마를 별도로 확인해야 합니다. 원본은 이행하지 않았습니다.");
    }

    static void migrate(Flyway flyway) {
        try (var connection = flyway.getConfiguration().getDataSource().getConnection()) {
            Set<String> tables = new HashSet<>();
            try (var result = connection.getMetaData().getTables(connection.getCatalog(),
                    connection.getSchema(), "%", new String[]{"TABLE", "BASE TABLE"})) {
                while (result.next()) tables.add(result.getString("TABLE_NAME").toLowerCase(Locale.ROOT));
            }
            if (!tables.contains("flyway_schema_history") && !tables.isEmpty()) {
                Set<String> legacy = Set.of("dim_users", "dim_workspaces", "dim_auth_tokens", "dim_audit");
                if (!legacy.containsAll(tables) || !tables.containsAll(Set.of("dim_users", "dim_workspaces"))) {
                    throw new IllegalStateException("알 수 없는 기존 스키마입니다. 백업과 수동 이행 검토가 필요합니다.");
                }
                // Validate the recognized legacy contract before recording its baseline.
                try (var statement = connection.prepareStatement(
                        "SELECT u.id,u.email,u.password_hash,w.owner_id,w.payload,w.revision FROM dim_users u LEFT JOIN dim_workspaces w ON u.id=w.owner_id WHERE 1=0")) {
                    statement.executeQuery().close();
                }
                flyway.baseline();
            }
            flyway.migrate();
        } catch (SQLException exception) {
            throw new IllegalStateException("DB 이행 전 스키마 확인에 실패했습니다.", exception);
        }
    }
}
