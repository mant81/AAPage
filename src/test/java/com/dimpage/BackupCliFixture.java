package com.dimpage;

import java.nio.file.*;
import java.sql.*;
import org.flywaydb.core.Flyway;

/** Standalone test helper, never packaged with the application. */
public final class BackupCliFixture {
    static final String KEEP="11111111-1111-4111-8111-111111111111",DELETE="22222222-2222-4222-8222-222222222222";
    public static void main(String[] args)throws Exception {
        Path root=Path.of(args[1]).toRealPath();if(!root.getFileName().toString().startsWith("dimpage-backup-cli-")||!root.startsWith(Path.of(System.getProperty("java.io.tmpdir")).toRealPath()))throw new IllegalArgumentException("Owned temporary fixture directory required");
        String mode=args[0];Path database=root.resolve(mode.equals("inspect-member")?"member-restored/dimpage":mode.equals("inspect")?"restored/dimpage":"source");String url="jdbc:h2:file:"+database+";MODE=MariaDB;DB_CLOSE_ON_EXIT=FALSE";
        if(mode.equals("seed")){if(Files.exists(root.resolve("source.mv.db")))throw new IllegalStateException("Fixture exists");Flyway.configure().dataSource(url,"sa","").load().migrate();}
        else url+=";IFEXISTS=TRUE";
        try(var c=DriverManager.getConnection(url,"sa","")){
            if(mode.equals("seed")){
                for(String id:new String[]{KEEP,DELETE}){
                    try(var s=c.prepareStatement("INSERT INTO dim_users(id,email,display_name,password_hash,verified_at) VALUES(?,?,?,'fixture-original',CURRENT_TIMESTAMP)")){s.setString(1,id);s.setString(2,id+"@example.test");s.setString(3,"격리 백업 검증");s.executeUpdate();}
                    try(var s=c.prepareStatement("INSERT INTO dim_workspaces(owner_id,payload,pages_protocol) VALUES(?, '{\"tasks\":[],\"events\":[],\"trash\":[],\"vault\":null}',2)")){s.setString(1,id);s.executeUpdate();}
                    try(var s=c.prepareStatement("INSERT INTO dim_spaces(owner_id,id,name,color,position,revision) VALUES(?,'s','개인','purple',0,1)")){s.setString(1,id);s.executeUpdate();}
                }
                try(var s=c.prepareStatement("INSERT INTO dim_pages(owner_id,id,space_id,parent_id,title,body,page_json,revision,position,updated_at) VALUES(?,'p1','s',NULL,'private fixture title','private fixture body','{}',1,0,CURRENT_TIMESTAMP)")){s.setString(1,KEEP);s.executeUpdate();}
                try(var s=c.prepareStatement("INSERT INTO dim_pages(owner_id,id,space_id,parent_id,title,body,page_json,revision,position,updated_at) VALUES(?,'p2','s','p1','child','child body','{}',1,1,CURRENT_TIMESTAMP)")){s.setString(1,KEEP);s.executeUpdate();}
            }else if(mode.equals("request")){
                long now=System.currentTimeMillis();try(var s=c.prepareStatement("INSERT INTO dim_deletion_ledger(owner_id,requested_ms,due_ms) VALUES(?,?,?)")){s.setString(1,DELETE);s.setLong(2,now);s.setLong(3,now+7*BackupStore.DAY);s.executeUpdate();}
                try(var s=c.prepareStatement("UPDATE dim_users SET status='DELETION_PENDING',password_hash='REVOKED',session_version=1 WHERE id=?")){s.setString(1,DELETE);s.executeUpdate();}
            }else if(mode.equals("inspect")||mode.equals("inspect-member")){
                try(var s=c.createStatement();var r=s.executeQuery("SELECT parent_id FROM dim_pages WHERE id='p2'")){if(!r.next()||!"p1".equals(r.getString(1)))throw new AssertionError("Tree not restored");}
                check(c,"SELECT password_hash FROM dim_users WHERE id='"+KEEP+"'","RECOVERY_RESET_REQUIRED");
                if(mode.equals("inspect-member")){check(c,"SELECT COUNT(*) FROM dim_users","1");check(c,"SELECT COUNT(*) FROM dim_users WHERE id='"+DELETE+"'","0");check(c,"SELECT COUNT(*) FROM dim_deletion_ledger","0");}
                else check(c,"SELECT status FROM dim_users WHERE id='"+DELETE+"'","DELETION_PENDING");
            }else if(mode.equals("source-check"))check(c,"SELECT password_hash FROM dim_users WHERE id='"+KEEP+"'","fixture-original");
            else throw new IllegalArgumentException("Unknown fixture operation");
        }
        System.out.println("FIXTURE_CHECK_OK");
    }
    static void check(Connection c,String query,String expected)throws Exception{try(var s=c.createStatement();var r=s.executeQuery(query)){if(!r.next()||!expected.equals(r.getString(1)))throw new AssertionError("Fixture state mismatch");}}
}
