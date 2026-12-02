package com.dimpage;

import java.sql.*;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.annotation.DirtiesContext;

@EnabledIfEnvironmentVariable(named="DIMPAGE_TEST_MARIADB_URL",matches=".+")
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
class CustomerPortalHttpMariaDbTest extends CustomerPortalHttpTest {
    private static String database;
    private static String url;
    private static Connection admin() throws SQLException {
        return DriverManager.getConnection(url,System.getenv("DIMPAGE_TEST_MARIADB_USER"),System.getenv("DIMPAGE_TEST_MARIADB_PASSWORD"));
    }
    @DynamicPropertySource
    static void isolatedDatabase(DynamicPropertyRegistry properties) throws SQLException {
        url=System.getenv("DIMPAGE_TEST_MARIADB_URL");
        if(!url.matches("jdbc:mariadb://(127\\.0\\.0\\.1|localhost):[0-9]+/?"))throw new IllegalArgumentException("Dedicated loopback MariaDB required");
        database="dimpage_portal_http_"+UUID.randomUUID().toString().replace("-","");
        try(var connection=admin();var statement=connection.createStatement()){statement.execute("CREATE DATABASE "+database+" CHARACTER SET utf8mb4");}
        properties.add("spring.datasource.url",()->url.replaceAll("/+$","")+"/"+database);
        properties.add("spring.datasource.username",()->System.getenv("DIMPAGE_TEST_MARIADB_USER"));
        properties.add("spring.datasource.password",()->System.getenv("DIMPAGE_TEST_MARIADB_PASSWORD"));
    }
    @AfterAll static void removeOwnedDatabase() throws SQLException {
        if(database!=null)try(var connection=admin();var statement=connection.createStatement()){statement.execute("DROP DATABASE "+database);}
    }
}
