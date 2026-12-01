package com.dimpage;

import java.nio.file.*;
import java.util.*;
import org.springframework.boot.*;
import tools.jackson.databind.ObjectMapper;

/** Operator-controlled offline/maintenance-window key rotation; never changes the runtime key binding. */
public final class MfaKeyMaintenance {
 public static void main(String[] args){try{execute(args);}catch(Exception failure){System.err.println("MFA 키 작업을 완료하지 못했습니다. 유지보수 상태·DB·키·권한·무결성을 확인하세요.");System.exit(1);}}
 private static void execute(String[] args)throws Exception {
  var options=new HashMap<String,String>();Set<String> allowed=Set.of("kind","old-key-file","new-key-file","database-url","database-user","apply");
  for(String arg:args){int index=arg.indexOf('=');if(!arg.startsWith("--")||index<3||!allowed.contains(arg.substring(2,index))||options.put(arg.substring(2,index),arg.substring(index+1))!=null)throw new IllegalArgumentException();}
  String url=required(options,"database-url");if(!url.matches("jdbc:h2:file:[^;\\r\\n]+(;MODE=MariaDB)?(;DB_CLOSE_ON_EXIT=FALSE)?")&&!url.matches("jdbc:mariadb://(127\\.0\\.0\\.1|localhost):[0-9]+/[A-Za-z0-9_]+"))throw new IllegalArgumentException();if(url.startsWith("jdbc:h2:file:"))url+=";IFEXISTS=TRUE";
  String oldKey=key(required(options,"old-key-file")),newKey=key(required(options,"new-key-file"));boolean apply=options.containsKey("apply");if(apply&&!"true".equals(options.get("apply")))throw new IllegalArgumentException();
  var app=new SpringApplication(DimPageApplication.class);app.setWebApplicationType(WebApplicationType.NONE);var environment=new org.springframework.core.env.StandardEnvironment();environment.getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource("mfaMaintenanceCredentials",Map.of("spring.datasource.password",Objects.toString(System.getenv("DIMPAGE_MAINTENANCE_DB_PASSWORD"),""))));app.setEnvironment(environment);
  try(var context=app.run("--spring.profiles.active=maintenance","--spring.main.web-application-type=none","--dimpage.scheduling.enabled=false","--dimpage.backup.enabled=false","--dimpage.reminders.enabled=false","--dimpage.retention.enabled=false","--dimpage.push.enabled=false","--dimpage.mail.mode=file","--dimpage.maintenance.read-only=true","--spring.datasource.url="+url,"--spring.datasource.username="+options.getOrDefault("database-user","sa"))){System.out.println("DIMPAGE_RESULT="+new ObjectMapper().writeValueAsString(context.getBean(MfaKeyRotation.class).rotate(required(options,"kind"),oldKey,newKey,apply)));}
 }
 private static String key(String value)throws Exception {Path path=BackupStore.absolute(Path.of(value));BackupStore.privateFile(path);if(Files.size(path)>128)throw new IllegalArgumentException();return Files.readString(path).strip();}
 private static String required(Map<String,String> options,String key){String value=options.get(key);if(value==null||value.isBlank())throw new IllegalArgumentException();return value;}
}
