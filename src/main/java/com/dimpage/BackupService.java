package com.dimpage;

import java.sql.*;
import java.time.Clock;
import java.util.*;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class BackupService {
    private final DataSource source;private final Flyway flyway;private final JdbcTemplate db;private final RetentionService retention;private final Clock clock;private final TransactionTemplate tx;
    public record RestoreReceipt(long importedRows,int deletionEntries,long ledgerAsOf,String status) {}
    public BackupService(DataSource source,Flyway flyway,JdbcTemplate db,RetentionService retention,Clock clock,PlatformTransactionManager manager){this.source=source;this.flyway=flyway;this.db=db;this.retention=retention;this.clock=clock;tx=new TransactionTemplate(manager);}
    private String schema(){var current=flyway.info().current();if(current==null)throw BackupStore.failure("DB 스키마를 확인하세요.");return current.getVersion().toString();}
    public BackupStore.Receipt backup(BackupStore store,boolean ledger)throws Exception {
        try(var c=source.getConnection()){
            c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);c.setReadOnly(true);c.setAutoCommit(false);
            try{BackupCodec.checkSchema(c);try(var statement=c.createStatement();var ignored=statement.executeQuery("SELECT COUNT(*) FROM dim_deletion_ledger")){ignored.next();}
                return store.write(schema(),ledger?"LEDGER":"FULL",out->BackupCodec.write(c,ledger?BackupCodec.LEDGER:BackupCodec.TABLES,out));}
            finally{c.rollback();}
        }
    }
    public RestoreReceipt restore(BackupStore store,String archive,BackupStore ledgerStore,String ledger)throws Exception {
        return restoreMember(store,archive,ledgerStore,ledger,null);
    }
    private boolean owned(String table,List<BackupCodec.Column> columns,List<Object> values,String member){
        if(member==null)return true;
        if(Set.of("dim_page_shares","dim_admin_audit","dim_customer_portals","dim_portal_members","dim_portal_qas","dim_portal_email_invites").contains(table))return false;
        return member.equals(BackupCodec.value(columns,values,table.equals("dim_users")?"id":"owner_id"));
    }
    public RestoreReceipt restoreMember(BackupStore store,String archive,BackupStore ledgerStore,String ledger,String member)throws Exception {
        if(member!=null&&(member.isBlank()||member.length()>36||member.chars().anyMatch(Character::isISOControl)))throw BackupStore.failure("회원 식별자를 확인하세요.");
        if(store.sameIdentity(ledgerStore))throw BackupStore.failure("전체 백업과 삭제 원장은 별도 관리 저장소에 보관하세요.");
        var full=store.verify(archive,true);var latest=ledgerStore.verify(ledger,true);
        if(!full.kind().equals("FULL")||!latest.kind().equals("LEDGER")||!schema().equals(full.schema())||!schema().equals(latest.schema()))throw BackupStore.failure("현재 스키마의 전체 백업과 삭제 원장이 필요합니다.");
        if(latest.created()<full.created()||clock.millis()-latest.created()>300_000)throw BackupStore.failure("백업보다 새롭고 5분 이내 내보낸 삭제 원장이 필요합니다.");
        return tx.execute(status->{
            Connection c=DataSourceUtils.getConnection(source);
            try{
                BackupCodec.checkSchema(c);
                for(String table:BackupCodec.TABLES)if(db.queryForObject("SELECT COUNT(*) FROM "+table,Long.class)!=0)throw BackupStore.failure("기존 데이터가 있는 대상에는 복구하지 않습니다.");
                long[] rows={0};store.readVerified(archive,in->BackupCodec.read(c,BackupCodec.TABLES,in,(table,columns,values)->{if(owned(table,columns,values,member)){BackupCodec.insert(c,table,columns,values,table.equals("dim_pages"));rows[0]++;}}));
                if(member!=null&&db.queryForObject("SELECT COUNT(*) FROM dim_users WHERE id=?",Integer.class,member)!=1)throw BackupStore.failure("전체 사본에 선택한 회원이 없습니다.");
                // Restore self-referencing page parents only after every page exists.
                store.readVerified(archive,in->BackupCodec.read(c,BackupCodec.TABLES,in,(table,columns,values)->{if(table.equals("dim_pages")&&owned(table,columns,values,member)){Object parent=BackupCodec.value(columns,values,"parent_id");if(parent!=null)db.update("UPDATE dim_pages SET parent_id=? WHERE owner_id=? AND id=?",parent,BackupCodec.value(columns,values,"owner_id"),BackupCodec.value(columns,values,"id"));}}));
                ledgerStore.readVerified(ledger,in->BackupCodec.read(c,BackupCodec.LEDGER,in,(table,columns,values)->{
                    String owner=Objects.toString(BackupCodec.value(columns,values,"owner_id"),"");if(owner.isBlank()||owner.length()>36||owner.chars().anyMatch(Character::isISOControl))throw BackupStore.failure("삭제 원장 회원 식별자를 확인하세요.");
                    long requested=((Number)BackupCodec.value(columns,values,"requested_ms")).longValue(),due=((Number)BackupCodec.value(columns,values,"due_ms")).longValue();Object purged=BackupCodec.value(columns,values,"purged_ms");
                    if(requested<0||requested>latest.created()||due!=requested+7*BackupStore.DAY||(purged!=null&&((Number)purged).longValue()<due))throw BackupStore.failure("삭제 원장 시각을 확인하세요.");
                    if(member!=null&&!member.equals(owner))return;
                    var existing=db.queryForList("SELECT requested_ms,due_ms,purged_ms FROM dim_deletion_ledger WHERE owner_id=?",owner);
                    if(existing.isEmpty())BackupCodec.insert(c,table,columns,values,false);
                    else {var previous=existing.getFirst();if(((Number)previous.get("requested_ms")).longValue()!=requested||((Number)previous.get("due_ms")).longValue()!=due)throw BackupStore.failure("삭제 원장 기록이 충돌합니다.");if(purged!=null)db.update("UPDATE dim_deletion_ledger SET purged_ms=? WHERE owner_id=?",purged,owner);}
                }));
                // A restored database must never resurrect password/reset/session or export capabilities.
                db.update("DELETE FROM dim_portal_members");db.update("DELETE FROM dim_portal_email_invites");
                db.update("DELETE FROM dim_push_jobs");db.update("DELETE FROM dim_push_subscriptions");db.update("DELETE FROM dim_auth_tokens");db.update("DELETE FROM dim_auth_devices");db.update("DELETE FROM dim_data_transfers");
                db.update("UPDATE dim_users SET session_version=session_version+1,password_hash=CASE WHEN status='ACTIVE' THEN 'RECOVERY_RESET_REQUIRED' ELSE 'REVOKED' END");
                db.update("UPDATE dim_admin_roles SET enabled=FALSE,revision=revision+1,pending_cipher=NULL,pending_session=NULL,pending_until=NULL");
                db.update("UPDATE dim_member_mfa SET pending_cipher=NULL,pending_binding=NULL,pending_until=0");
                int entries=retention.reapply();
                return new RestoreReceipt(rows[0],entries,latest.created(),member==null?"ISOLATED_RESTORED":"ISOLATED_MEMBER_RESTORED");
            }catch(RuntimeException e){throw e;}catch(Exception e){throw BackupStore.failure("격리 복구에 실패했습니다. 원본은 변경하지 않았습니다.");}
            finally{DataSourceUtils.releaseConnection(c,source);}
        });
    }
}
