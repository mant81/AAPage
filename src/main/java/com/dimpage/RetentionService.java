package com.dimpage;

import java.time.Clock;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RetentionService {
    static final long DAY=86_400_000L;
    private final JdbcTemplate db; private final Clock clock; private final AuthService auth; private final WorkspaceMapper users; private final TransactionTemplate tx;
    public RetentionService(JdbcTemplate db,Clock clock,AuthService auth,WorkspaceMapper users,PlatformTransactionManager manager){this.db=db;this.clock=clock;this.auth=auth;this.users=users;this.tx=new TransactionTemplate(manager);}
    public Map<String,Object> policy(){return Map.of("deletionDelayDays",7,"backupRetentionDays",35,"cancellationAvailable",false);}
    public Map<String,Object> request(AccountPrincipal principal,Map<String,String> body){
        return tx.execute(s->{
            String owner=principal.ownerId();
            var rows=db.queryForList("SELECT id,status,session_version FROM dim_users WHERE id=? FOR UPDATE",owner);
            if(rows.isEmpty()||!"ACTIVE".equals(rows.getFirst().get("status"))||((Number)rows.getFirst().get("session_version")).longValue()!=principal.sessionVersion())fail(401,"다시 로그인하세요.");
            auth.checkPassword(users.findUser(principal.getUsername()),body.get("password"));
            if(!"탈퇴".equals(body.get("confirmation")))fail(400,"확인 문구를 입력하세요.");
            if(db.queryForObject("SELECT COUNT(*) FROM dim_admin_roles WHERE owner_id=?",Integer.class,owner)>0)fail(409,"운영자는 별도 역할 정리 절차가 필요합니다.");
            long now=clock.millis(),due=now+7*DAY;
            db.update("INSERT INTO dim_deletion_ledger(owner_id,requested_ms,due_ms) VALUES(?,?,?)",owner,now,due);
            db.update("UPDATE dim_users SET status='DELETION_PENDING',session_version=session_version+1,status_revision=status_revision+1,password_hash='REVOKED' WHERE id=?",owner);
            db.update("DELETE FROM dim_push_jobs WHERE owner_id=?",owner);
            db.update("DELETE FROM dim_push_subscriptions WHERE owner_id=?",owner);
            db.update("DELETE FROM dim_page_shares WHERE owner_id=? OR member_id=?",owner,owner);
            db.update("DELETE FROM dim_portal_members WHERE owner_id=? OR member_id=?",owner,owner);
            db.update("DELETE FROM dim_portal_email_invites WHERE owner_id=? OR email IN(SELECT email FROM dim_users WHERE id=?)",owner,owner);
            db.update("DELETE FROM dim_auth_tokens WHERE owner_id=?",owner);
            db.update("UPDATE dim_reminders SET state='CANCELLED' WHERE owner_id=? AND state IN ('PENDING','FAILED')",owner);
            db.update("DELETE FROM dim_data_transfers WHERE owner_id=?",owner);
            return Map.of("status","DELETION_PENDING","requestedAt",now,"deleteAfter",due,"backupRetentionDays",35);
        });
    }
    public int purgeDue(){
        var owners=db.queryForList("SELECT owner_id FROM dim_deletion_ledger WHERE purged_ms IS NULL AND due_ms<=? ORDER BY due_ms LIMIT 100",String.class,clock.millis());
        int purged=0;
        for(String owner:owners)if(Boolean.TRUE.equals(tx.execute(s->purge(owner,false))))purged++;
        tx.executeWithoutResult(s->db.update("DELETE FROM dim_portal_email_invites WHERE expires_ms<=?",clock.millis()));
        tx.executeWithoutResult(s->db.update("DELETE FROM dim_deletion_ledger WHERE purged_ms IS NOT NULL AND purged_ms<=?",clock.millis()-35*DAY));
        return purged;
    }
    // Reapply a separately retained current ledger before exposing a restored database.
    public int reapply(){
        int count=0;
        for(String owner:db.queryForList("SELECT owner_id FROM dim_deletion_ledger ORDER BY due_ms",String.class)) {
            if(Boolean.TRUE.equals(tx.execute(s->{
                var user=db.queryForList("SELECT id,status FROM dim_users WHERE id=? FOR UPDATE",owner);
                var entries=db.queryForList("SELECT due_ms FROM dim_deletion_ledger WHERE owner_id=? FOR UPDATE",owner);
                if(entries.isEmpty())return false;
                if(((Number)entries.getFirst().get("due_ms")).longValue()<=clock.millis())return purge(owner,true);
                if(!user.isEmpty()&&!"DELETION_PENDING".equals(user.getFirst().get("status"))){
                    if(db.queryForObject("SELECT COUNT(*) FROM dim_admin_roles WHERE owner_id=?",Integer.class,owner)>0)throw new IllegalStateException("복구된 운영자 역할 검토가 필요합니다.");
                    db.update("UPDATE dim_users SET status='DELETION_PENDING',password_hash='REVOKED',session_version=session_version+1,status_revision=status_revision+1 WHERE id=?",owner);
                    db.update("DELETE FROM dim_push_jobs WHERE owner_id=?",owner);
            db.update("DELETE FROM dim_push_subscriptions WHERE owner_id=?",owner);
            db.update("DELETE FROM dim_page_shares WHERE owner_id=? OR member_id=?",owner,owner);
            db.update("DELETE FROM dim_portal_members WHERE owner_id=? OR member_id=?",owner,owner);
            db.update("DELETE FROM dim_portal_email_invites WHERE owner_id=? OR email IN(SELECT email FROM dim_users WHERE id=?)",owner,owner);
            db.update("DELETE FROM dim_auth_tokens WHERE owner_id=?",owner);
                    db.update("DELETE FROM dim_data_transfers WHERE owner_id=?",owner);
                    db.update("UPDATE dim_reminders SET state='CANCELLED' WHERE owner_id=? AND state IN ('PENDING','FAILED')",owner);
                }
                return true;
            })))count++;
        }
        return count;
    }
    private boolean purge(String owner,boolean restore){
        // Same lock order as authentication/admin: member first, then the owned state.
        var user=db.queryForList("SELECT id,status FROM dim_users WHERE id=? FOR UPDATE",owner);
        var entries=db.queryForList("SELECT due_ms,purged_ms FROM dim_deletion_ledger WHERE owner_id=? FOR UPDATE",owner);
        if(entries.isEmpty()||((Number)entries.getFirst().get("due_ms")).longValue()>clock.millis()||(!restore&&entries.getFirst().get("purged_ms")!=null))return false;
        if(!user.isEmpty()&&!restore&&!"DELETION_PENDING".equals(user.getFirst().get("status")))return false;
        if(db.queryForObject("SELECT COUNT(*) FROM dim_admin_roles WHERE owner_id=?",Integer.class,owner)>0)throw new IllegalStateException("운영자 역할의 별도 삭제 검토가 필요합니다.");
        db.update("DELETE FROM dim_page_shares WHERE owner_id=? OR member_id=?",owner,owner);
            db.update("DELETE FROM dim_portal_members WHERE owner_id=? OR member_id=?",owner,owner);
            db.update("DELETE FROM dim_portal_email_invites WHERE owner_id=? OR email IN(SELECT email FROM dim_users WHERE id=?)",owner,owner);
        db.update("DELETE FROM dim_portal_qas WHERE owner_id=? OR reporter_id=?",owner,owner);
        db.update("DELETE FROM dim_customer_portals WHERE owner_id=?",owner);
        for(String table:List.of("dim_push_jobs","dim_push_subscriptions","dim_member_recovery","dim_member_mfa","dim_attachments","dim_templates","dim_notifications","dim_reminders","dim_data_transfers","dim_page_visits","dim_page_tags","dim_page_revisions"))db.update("DELETE FROM "+table+" WHERE owner_id=?",owner);
        db.update("UPDATE dim_pages SET parent_id=NULL WHERE owner_id=?",owner);
        for(String table:List.of("dim_pages","dim_spaces","dim_workspaces","dim_auth_devices","dim_auth_tokens","dim_audit"))db.update("DELETE FROM "+table+" WHERE owner_id=?",owner);
        db.update("DELETE FROM dim_admin_audit WHERE actor_id=? OR target_id=?",owner,owner);
        db.update("DELETE FROM dim_users WHERE id=?",owner);
        if(entries.getFirst().get("purged_ms")==null)db.update("UPDATE dim_deletion_ledger SET purged_ms=? WHERE owner_id=?",clock.millis(),owner);
        return true;
    }
    private static void fail(int status,String message){throw new ResponseStatusException(HttpStatus.valueOf(status),message);}
}
