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
class BackupServiceMariaDbTest extends BackupServiceTest {
    private static final java.util.List<String> targets=new java.util.ArrayList<>();
    private static String database;
    private static String url;
    private static Connection admin() throws SQLException {
        return DriverManager.getConnection(url,System.getenv("DIMPAGE_TEST_MARIADB_USER"),System.getenv("DIMPAGE_TEST_MARIADB_PASSWORD"));
    }
    @DynamicPropertySource
    static void isolatedDatabase(DynamicPropertyRegistry properties) throws SQLException {
        url=System.getenv("DIMPAGE_TEST_MARIADB_URL");
        if(!url.matches("jdbc:mariadb://(127\\.0\\.0\\.1|localhost):[0-9]+/?"))throw new IllegalArgumentException("Dedicated loopback MariaDB required");
        database="dimpage_backup_"+UUID.randomUUID().toString().replace("-","");
        try(var connection=admin();var statement=connection.createStatement()){statement.execute("CREATE DATABASE "+database+" CHARACTER SET utf8mb4");}
        properties.add("spring.datasource.url",()->url.replaceAll("/+$","")+"/"+database);
        properties.add("spring.datasource.username",()->System.getenv("DIMPAGE_TEST_MARIADB_USER"));
        properties.add("spring.datasource.password",()->System.getenv("DIMPAGE_TEST_MARIADB_PASSWORD"));
    }
    @Override javax.sql.DataSource targetDataSource(){
        String target="dimpage_restore_"+UUID.randomUUID().toString().replace("-","");
        try(var connection=admin();var statement=connection.createStatement()){statement.execute("CREATE DATABASE "+target+" CHARACTER SET utf8mb4");targets.add(target);}
        catch(SQLException e){throw new IllegalStateException("Isolated fixture database creation failed");}
        return new org.springframework.jdbc.datasource.DriverManagerDataSource(url.replaceAll("/+$","")+"/"+target,System.getenv("DIMPAGE_TEST_MARIADB_USER"),System.getenv("DIMPAGE_TEST_MARIADB_PASSWORD"));
    }
    @org.junit.jupiter.api.Test void standaloneMariaDbCliUsesSecretEnvironmentAndRestoresIntoNewH2()throws Exception {
        var member=account();pages.create(member.ownerId(),java.util.Map.of("space","s","title","CLI cross-engine fixture"));
        String sourceUrl=url.replaceAll("/+$","")+"/"+database;
        var full=cli(java.util.List.of("backup","--store="+directory.resolve("store"),"--key-file="+key,"--database-url="+sourceUrl,"--database-user="+System.getenv("DIMPAGE_TEST_MARIADB_USER")));
        var ledger=cli(java.util.List.of("ledger","--store="+directory.resolve("journal"),"--key-file="+key,"--database-url="+sourceUrl,"--database-user="+System.getenv("DIMPAGE_TEST_MARIADB_USER")));
        var result=cli(java.util.List.of("restore","--store="+directory.resolve("store"),"--key-file="+key,"--archive="+full.get("id"),"--ledger-store="+directory.resolve("journal"),"--ledger="+ledger.get("id"),"--target-dir="+directory.resolve("cli-restored")));
        org.junit.jupiter.api.Assertions.assertEquals("ISOLATED_RESTORED",result.get("status"));
        var restored=new org.springframework.jdbc.core.JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource("jdbc:h2:file:"+directory.resolve("cli-restored/dimpage")+";MODE=MariaDB;IFEXISTS=TRUE;DB_CLOSE_ON_EXIT=FALSE","sa",""));
        org.junit.jupiter.api.Assertions.assertEquals("CLI cross-engine fixture",restored.queryForObject("SELECT title FROM dim_pages",String.class));
        org.junit.jupiter.api.Assertions.assertEquals("RECOVERY_RESET_REQUIRED",restored.queryForObject("SELECT password_hash FROM dim_users",String.class));
        org.junit.jupiter.api.Assertions.assertEquals("ACTIVE",users.findUser(member.getUsername()).get("status"));
    }
    private java.util.Map<?,?> cli(java.util.List<String> args)throws Exception {
        var command=new java.util.ArrayList<String>();command.add(java.nio.file.Path.of(System.getProperty("java.home"),"bin/java").toString());command.add("-cp");command.add(System.getProperty("dimpage.test.runtimeClasspath"));command.add("com.dimpage.BackupMaintenance");command.addAll(args);
        var builder=new ProcessBuilder(command).redirectErrorStream(true);builder.environment().put("DIMPAGE_MAINTENANCE_DB_PASSWORD",System.getenv("DIMPAGE_TEST_MARIADB_PASSWORD"));
        for(String name:java.util.List.of("DIMPAGE_ADMIN_MFA_KEY","DIMPAGE_MEMBER_MFA_KEY","DIMPAGE_PUSH_PUBLIC_KEY","DIMPAGE_PUSH_PRIVATE_KEY","DIMPAGE_PUSH_SUBJECT","DIMPAGE_PUSH_STORAGE_KEY"))builder.environment().put(name,"");
        var output=directory.resolve("cli-"+java.util.UUID.randomUUID()+".log");builder.redirectOutput(output.toFile());var process=builder.start();
        if(!process.waitFor(60,java.util.concurrent.TimeUnit.SECONDS)){process.destroyForcibly();throw new AssertionError("Owned maintenance subprocess timeout");}
        org.junit.jupiter.api.Assertions.assertEquals(0,process.exitValue(),"Owned maintenance subprocess failed");String text=java.nio.file.Files.readString(output);
        org.junit.jupiter.api.Assertions.assertFalse(text.contains("Tomcat started on port"));var receipt=text.lines().filter(line->line.startsWith("DIMPAGE_RESULT=")).findFirst().orElseThrow();return new tools.jackson.databind.ObjectMapper().readValue(receipt.substring("DIMPAGE_RESULT=".length()),java.util.Map.class);
    }
    @AfterAll static void removeOwnedDatabase() throws SQLException {
        for(String target:targets)try(var connection=admin();var statement=connection.createStatement()){statement.execute("DROP DATABASE "+target);}
        if(database!=null)try(var connection=admin();var statement=connection.createStatement()){statement.execute("DROP DATABASE "+database);}
    }
}
