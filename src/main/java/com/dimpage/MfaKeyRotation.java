package com.dimpage;

import java.security.*;
import java.time.Clock;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Maintenance only. No HTTP grant, seed output or implicit key change. */
@Service
public class MfaKeyRotation {
    private final JdbcTemplate db;private final TransactionTemplate tx;private final Clock clock;
    public MfaKeyRotation(JdbcTemplate db,PlatformTransactionManager manager,Clock clock){this.db=db;this.tx=new TransactionTemplate(manager);this.clock=clock;}
    public record Receipt(String kind,int rows,int affectedAccounts,int pendingRegistrations,boolean applied,String oldKeyId,String newKeyId){}
    private String identifier(String key){try{byte[] value=Base64.getDecoder().decode(key);try{if(value.length!=32)throw new IllegalArgumentException();return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value)).substring(0,24);}finally{Arrays.fill(value,(byte)0);}}catch(GeneralSecurityException e){throw new IllegalStateException(e);}}
    public Receipt rotate(String kind,String oldKey,String newKey,boolean apply){
        if(!Set.of("admin","member").contains(kind))throw new IllegalArgumentException("MFA kind required");String oldId=identifier(oldKey),newId=identifier(newKey);if(oldId.equals(newId))throw new IllegalArgumentException("Different keys required");
        var before=new AdminMfaCipher(oldKey);var after=new AdminMfaCipher(newKey);String table=kind.equals("admin")?"dim_admin_roles":"dim_member_mfa";
        return tx.execute(status->{
            db.queryForList("SELECT id FROM dim_users ORDER BY id FOR UPDATE");
            var entries=db.queryForList("SELECT owner_id,secret_cipher,pending_cipher FROM "+table+" ORDER BY owner_id FOR UPDATE");
            int changed=0,pending=0;for(var row:entries) {
                if(row.get("pending_cipher")!=null)pending++;
                String owner=row.get("owner_id").toString(),aad=kind.equals("member")?"member:"+owner:owner;
                if(row.get("secret_cipher")!=null){byte[] seed=before.decrypt(aad,row.get("secret_cipher").toString());try{String rotated=after.encrypt(aad,seed);if(apply)db.update("UPDATE "+table+" SET secret_cipher=? WHERE owner_id=?",rotated,owner);changed++;}finally{Arrays.fill(seed,(byte)0);}}
            }
            if(apply){
                if(kind.equals("admin"))db.update("UPDATE dim_admin_roles SET revision=revision+1,pending_cipher=NULL,pending_session=NULL,pending_until=NULL");
                else db.update("UPDATE dim_member_mfa SET pending_cipher=NULL,pending_binding=NULL,pending_until=0");
                db.update("UPDATE dim_users SET session_version=session_version+1 WHERE id IN (SELECT owner_id FROM "+table+")");
                db.update("INSERT INTO dim_admin_audit(id,actor_id,action,outcome,reason_code,occurred_ms) VALUES(?,'maintenance','MFA_KEY_ROTATED','SUCCESS',?,?)",UUID.randomUUID().toString(),kind.equals("admin")?"ADMIN_KEY":"MEMBER_KEY",clock.millis());
            }
            return new Receipt(kind,changed,entries.size(),pending,apply,oldId,newId);
        });
    }
}
