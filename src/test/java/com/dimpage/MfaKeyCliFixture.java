package com.dimpage;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;
public final class MfaKeyCliFixture {
 static String key(Path root,String file)throws Exception{return Files.readString(root.resolve(file));}
 public static void main(String[] args)throws Exception {
  Path root=Path.of(args[1]).toRealPath();if(!root.getParent().equals(Path.of(System.getProperty("java.io.tmpdir")).toRealPath())||!root.getFileName().toString().startsWith("dimpage-mfa-key-cli-"))throw new IllegalArgumentException();
  String mode=args[0],url="jdbc:h2:file:"+root.resolve("db")+";MODE=MariaDB;DB_CLOSE_ON_EXIT=FALSE";byte[] seed=new byte[20];Arrays.fill(seed,(byte)3);
  if(mode.equals("seed")){if(Files.exists(root.resolve("db.mv.db")))throw new IllegalArgumentException();for(String name:List.of("old","new")){byte[] value=new byte[32];new java.security.SecureRandom().nextBytes(value);Files.writeString(root.resolve(name),Base64.getEncoder().encodeToString(value),StandardOpenOption.CREATE_NEW);Files.setPosixFilePermissions(root.resolve(name),java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));Arrays.fill(value,(byte)0);}Flyway.configure().dataSource(url,"sa","").load().migrate();}else url+=";IFEXISTS=TRUE";
  try(var c=DriverManager.getConnection(url,"sa","");var s=c.createStatement()){
   if(mode.equals("seed")){s.execute("INSERT INTO dim_users(id,email,display_name,password_hash,verified_at) VALUES('a','a@example.test','synthetic','fixture',CURRENT_TIMESTAMP),('b','b@example.test','synthetic','fixture',CURRENT_TIMESTAMP)");var cipher=new AdminMfaCipher(key(root,"old"));try(var q=c.prepareStatement("INSERT INTO dim_admin_roles(owner_id,secret_cipher,created_ms) VALUES('a',?,0)")){q.setString(1,cipher.encrypt("a",seed));q.executeUpdate();}try(var q=c.prepareStatement("INSERT INTO dim_member_mfa(owner_id,enabled,secret_cipher) VALUES('b',TRUE,?)")){q.setString(1,cipher.encrypt("member:b",seed));q.executeUpdate();}}
   else if(mode.equals("inspect")||mode.equals("inspect-old")){var cipher=new AdminMfaCipher(key(root,mode.equals("inspect")?"new":"old"));try(var r=s.executeQuery("SELECT secret_cipher FROM dim_admin_roles")){r.next();if(!Arrays.equals(seed,cipher.decrypt("a",r.getString(1))))throw new AssertionError();}try(var r=s.executeQuery("SELECT secret_cipher FROM dim_member_mfa")){r.next();if(!Arrays.equals(seed,cipher.decrypt("member:b",r.getString(1))))throw new AssertionError();}try(var r=s.executeQuery("SELECT SUM(session_version) FROM dim_users")){r.next();if(r.getInt(1)!=(mode.equals("inspect")?2:0))throw new AssertionError();}}
   else if(!mode.equals("source-check"))throw new IllegalArgumentException();
  }
  System.out.println("MFA_KEY_FIXTURE_OK");
 }
}
