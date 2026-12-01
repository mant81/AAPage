package com.dimpage;

import java.nio.file.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import tools.jackson.databind.ObjectMapper;

/** Local benchmark-only seed. No production datasource or credentials are accepted. */
public final class PerformanceFixture {
    public static void main(String[] args)throws Exception {
        if(args.length<1||args.length>2||(args.length==2&&!Set.of("concurrent","ui","soak").contains(args[1])))throw new IllegalArgumentException("Benchmark mode required");
        Path root=Path.of(args[0]).toRealPath();if(!root.getFileName().toString().startsWith("dimpage-phase3-load-")||!root.startsWith(Path.of(System.getProperty("java.io.tmpdir")).toRealPath())||Files.exists(root.resolve("db.mv.db")))throw new IllegalArgumentException("New owned benchmark directory required");
        boolean soak=args.length==2&&"soak".equals(args[1]);String supplied=System.getenv("DIMPAGE_SOAK_MARIADB_URL");
        String url=soak&&supplied!=null?supplied:"jdbc:h2:file:"+root.resolve("db")+";MODE=MariaDB;DB_CLOSE_ON_EXIT=FALSE";
        if(soak&&supplied!=null&&!url.matches("jdbc:mariadb://127\\.0\\.0\\.1:[0-9]+/dimpage_soak_[a-f0-9]+"))throw new IllegalArgumentException("Owned loopback soak DB required");
        String user=soak&&supplied!=null?"root":"sa",password=soak&&supplied!=null?"dimpage-soak-fixture":"";
        Flyway.configure().dataSource(url,user,password).load().migrate();var json=new ObjectMapper();String hash=Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8().encode("Browser-fixture-password-2026");String now=Instant.now().toString();
        try(var c=DriverManager.getConnection(url,user,password)){
            c.setAutoCommit(false);
            try(var users=c.prepareStatement("INSERT INTO dim_users(id,email,display_name,password_hash,verified_at) VALUES(?,?,?,?,CURRENT_TIMESTAMP)");var workspaces=c.prepareStatement("INSERT INTO dim_workspaces(owner_id,payload,pages_protocol) VALUES(?,?,2)");var spaces=c.prepareStatement("INSERT INTO dim_spaces(owner_id,id,name,color,position,revision) VALUES(?,'s','synthetic','purple',0,1)");var pages=c.prepareStatement("INSERT INTO dim_pages(owner_id,id,space_id,title,body,page_json,revision,position,updated_at) VALUES(?,?,'s',?,?,?,1,0,CURRENT_TIMESTAMP)")){
                for(int i=0;i<10000;i++){
                    String owner=UUID.nameUUIDFromBytes(("benchmark-owner-"+i).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString(),id="load-page-"+i,title="synthetic-page-"+i,body="isolated synthetic search marker-"+i+"-end";
                    users.setString(1,owner);users.setString(2,"benchmark-"+i+"@example.test");users.setString(3,"synthetic member");users.setString(4,hash);users.addBatch();
                    workspaces.setString(1,owner);workspaces.setString(2,"{\"tasks\":[],\"events\":[],\"trash\":[],\"vault\":null,\"taskProtocol\":2,\"calendarProtocol\":2,\"notificationProtocol\":2}");workspaces.addBatch();spaces.setString(1,owner);spaces.addBatch();
                    var page=new LinkedHashMap<String,Object>();page.put("id",id);page.put("space","s");page.put("parent",null);page.put("title",title);page.put("body",body);page.put("content",Map.of("type","doc","content",List.of(Map.of("type","paragraph","content",List.of(Map.of("type","text","text",body))))));page.put("favorite",false);page.put("tags",List.of());page.put("vaultRefs",List.of());page.put("schemaVersion",1);page.put("updated",now);
                    pages.setString(1,owner);pages.setString(2,id);pages.setString(3,title);pages.setString(4,body);pages.setString(5,json.writeValueAsString(page));pages.addBatch();
                }
                users.executeBatch();workspaces.executeBatch();spaces.executeBatch();pages.executeBatch();
                if(args.length==2) {
                    for(int count:new int[]{1000,10000}) {
                        int member=count==1000?9997:9998;
                        String owner=UUID.nameUUIDFromBytes(("benchmark-owner-"+member).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
                        for(int i=0;i<count;i++) {
                            String id="hot-"+count+"-"+i,body="isolated hot marker "+i;
                            var page=new LinkedHashMap<String,Object>();page.put("id",id);page.put("space","s");page.put("parent",null);page.put("title",id);page.put("body",body);page.put("content",Map.of("type","doc","content",List.of(Map.of("type","paragraph","content",List.of(Map.of("type","text","text",body))))));page.put("favorite",false);page.put("tags",List.of());page.put("vaultRefs",List.of());page.put("schemaVersion",1);page.put("updated",now);
                            if("ui".equals(args[1])){int index=i%100;page.put("parent",index==0?null:"hot-"+count+"-"+(index<10?i-1:i-index));page.put("position",i);page.put("tags",List.of("load-tag-"+(i%10)));}
                            pages.setString(1,owner);pages.setString(2,id);pages.setString(3,id);pages.setString(4,body);pages.setString(5,json.writeValueAsString(page));pages.addBatch();
                        }
                        pages.executeBatch();
                        if("ui".equals(args[1]))try(var parents=c.prepareStatement("UPDATE dim_pages SET parent_id=?,position=? WHERE owner_id=? AND id=?");var tags=c.prepareStatement("INSERT INTO dim_page_tags(owner_id,page_id,tag) VALUES(?,?,?)")) {
                            for(int i=0;i<count;i++){String id="hot-"+count+"-"+i;int index=i%100;parents.setString(1,index==0?null:"hot-"+count+"-"+(index<10?i-1:i-index));parents.setInt(2,i);parents.setString(3,owner);parents.setString(4,id);parents.addBatch();tags.setString(1,owner);tags.setString(2,id);tags.setString(3,"load-tag-"+(i%10));tags.addBatch();}parents.executeBatch();tags.executeBatch();
                        }
                    }
                }
                if(soak) {
                    var due=java.time.LocalDateTime.now(java.time.ZoneOffset.UTC).plusSeconds(30).withNano(0);
                    try(var update=c.prepareStatement("UPDATE dim_workspaces SET payload=? WHERE owner_id=?")) {
                        for(int i=0;i<100;i++) {
                            var metadata=new LinkedHashMap<String,Object>();metadata.put("taskProtocol",2);metadata.put("calendarProtocol",2);metadata.put("notificationProtocol",2);metadata.put("trash",List.of());metadata.put("vault",null);
                            metadata.put("tasks",List.of(Map.of("id","soak-task","page","load-page-"+i,"title","synthetic due task","revision",1,"status","예정","due",due.toLocalDate().toString(),"reminderTime",due.toLocalTime().toString(),"timezone","UTC","remindMinutes",0)));
                            var event=CalendarRules.normalize(new LinkedHashMap<>(Map.of("page","load-page-"+i,"title","synthetic due event","timezone","UTC","localStart",due.toString(),"localEnd",due.plusMinutes(10).toString(),"remindMinutes",0)));event.put("id","soak-event");event.put("revision",1);metadata.put("events",List.of(event));
                            update.setString(1,json.writeValueAsString(metadata));update.setString(2,UUID.nameUUIDFromBytes(("benchmark-owner-"+i).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString());update.addBatch();
                        }update.executeBatch();
                    }
                    BackupStore.createKey(root.resolve("backup.key"));BackupStore.initialize(root.resolve("full"));BackupStore.initialize(root.resolve("ledger"));
                }
                c.commit();
            }catch(Exception e){c.rollback();throw e;}
        }
        System.out.println("PERFORMANCE_FIXTURE_READY users=10000 pages="+(args.length==2?21000:10000));
    }
}
