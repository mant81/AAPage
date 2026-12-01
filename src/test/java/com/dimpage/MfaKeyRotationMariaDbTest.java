package com.dimpage;

import java.sql.*;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

@EnabledIfEnvironmentVariable(named="DIMPAGE_TEST_MARIADB_URL",matches=".+")
class MfaKeyRotationMariaDbTest extends MfaKeyRotationTest {
    private static final java.util.List<String> targets=new java.util.ArrayList<>();
    private static String database;
    private static String url;
    private static Connection admin() throws SQLException {
        return DriverManager.getConnection(url,System.getenv("DIMPAGE_TEST_MARIADB_USER"),System.getenv("DIMPAGE_TEST_MARIADB_PASSWORD"));
    }
    @org.junit.jupiter.api.BeforeAll static void configuredDatabase(){url=System.getenv("DIMPAGE_TEST_MARIADB_URL");if(!url.matches("jdbc:mariadb://(127\\.0\\.0\\.1|localhost):[0-9]+/?"))throw new IllegalArgumentException("Loopback fixture required");}
    @Override javax.sql.DataSource dataSource(){
        String target="dimpage_rekey_"+UUID.randomUUID().toString().replace("-","");
        try(var connection=admin();var statement=connection.createStatement()){statement.execute("CREATE DATABASE "+target+" CHARACTER SET utf8mb4");targets.add(target);}catch(SQLException failure){throw new IllegalStateException(failure);}
        return new org.springframework.jdbc.datasource.DriverManagerDataSource(url.replaceAll("/+$","")+"/"+target,System.getenv("DIMPAGE_TEST_MARIADB_USER"),System.getenv("DIMPAGE_TEST_MARIADB_PASSWORD"));
    }
    @AfterAll static void removeOwnedDatabases()throws SQLException{if(url!=null)try(var connection=admin();var statement=connection.createStatement()){for(String target:targets)statement.execute("DROP DATABASE "+target);if(database!=null)statement.execute("DROP DATABASE "+database);}}
}
