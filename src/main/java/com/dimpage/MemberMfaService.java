package com.dimpage;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Clock;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MemberMfaService {
 private final JdbcTemplate db;private final WorkspaceMapper users;private final AuthService auth;private final AuthMapper authMapper;private final Clock clock;private final AdminMfaCipher cipher;private final TransactionTemplate tx;
 public MemberMfaService(JdbcTemplate db,WorkspaceMapper users,AuthService auth,AuthMapper authMapper,Clock clock,PlatformTransactionManager manager,@Value("${dimpage.member.mfa-key:${dimpage.admin.mfa-key:}}")String key){this.db=db;this.users=users;this.auth=auth;this.authMapper=authMapper;this.clock=clock;cipher=new AdminMfaCipher(key);tx=new TransactionTemplate(manager);}
 private static class Rejected extends RuntimeException{}
 private record Outcome(Object value,int error){}
 private interface Work {Object apply(Map<String,Object> row);}
 private static boolean on(Object v){return Boolean.TRUE.equals(v)||(v instanceof Number n&&n.intValue()==1);}
 private static long n(Map<String,Object> row,String key){return ((Number)row.get(key)).longValue();}
 public boolean enabled(String owner){return db.queryForObject("SELECT COUNT(*) FROM dim_member_mfa WHERE owner_id=? AND enabled=TRUE",Integer.class,owner)>0;}
 private Object run(AccountPrincipal p,boolean attempt,Work work){
  var outcome=tx.execute(s->{
   var userRows=db.queryForList("SELECT status,session_version,verified_at FROM dim_users WHERE id=? FOR UPDATE",p.ownerId());if(userRows.isEmpty()||!"ACTIVE".equals(userRows.getFirst().get("status"))||userRows.getFirst().get("verified_at")==null||n(userRows.getFirst(),"session_version")!=p.sessionVersion())fail(401,"다시 로그인하세요.");
   var rows=db.queryForList("SELECT * FROM dim_member_mfa WHERE owner_id=? FOR UPDATE",p.ownerId());if(rows.isEmpty()){db.update("INSERT INTO dim_member_mfa(owner_id) VALUES(?)",p.ownerId());rows=db.queryForList("SELECT * FROM dim_member_mfa WHERE owner_id=? FOR UPDATE",p.ownerId());}
   var row=rows.getFirst();if(attempt&&n(row,"locked_until")>clock.millis())return new Outcome(null,429);
   try{return new Outcome(work.apply(row),0);}catch(Rejected failure){int count=n(row,"locked_until")>0&&n(row,"locked_until")<=clock.millis()?1:(int)n(row,"failures")+1;long until=count>=5?clock.millis()+900000:0;db.update("UPDATE dim_member_mfa SET failures=?,locked_until=? WHERE owner_id=?",count,until,p.ownerId());auth.audit(p.ownerId(),"MEMBER_MFA_REJECTED");return new Outcome(null,count>=5?429:403);}
  });
  if(outcome.error!=0)fail(outcome.error,outcome.error==429?"추가 인증 시도가 제한되었습니다. 15분 후 다시 시도하세요.":"비밀번호와 인증앱 번호/복구 코드를 확인하세요.");return outcome.value;
 }
 private void password(AccountPrincipal p,Object value){try{auth.checkPassword(users.findUser(p.getUsername()),value instanceof String s?s:null);}catch(ResponseStatusException e){throw new Rejected();}}
 private static String hash(String owner,String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(("DIMPage:member:mfa:"+owner+":"+value).getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException e){throw new IllegalStateException();}}
 public Object status(AccountPrincipal p){return run(p,false,row->Map.of("enabled",on(row.get("enabled")),"keyConfigured",cipher.available(),"pending",row.get("pending_cipher")!=null&&n(row,"pending_until")>clock.millis(),"recoveryRemaining",db.queryForObject("SELECT COUNT(*) FROM dim_member_recovery WHERE owner_id=? AND used_ms IS NULL",Integer.class,p.ownerId())));}
 public Object enroll(AccountPrincipal p,String session,Map<String,Object>b){return run(p,true,row->{if(on(row.get("enabled")))fail(409,"기존 MFA를 해제한 뒤 다시 등록하세요.");password(p,b.get("password"));byte[] seed=AdminTotp.newSeed();try{String secret=AdminTotp.encode(seed);db.update("UPDATE dim_member_mfa SET pending_cipher=?,pending_binding=?,pending_until=? WHERE owner_id=?",cipher.encrypt("member:"+p.ownerId(),seed),hash(p.ownerId(),session),clock.millis()+300000,p.ownerId());return Map.of("secret",secret,"uri","otpauth://totp/DIMPage%20member:"+java.net.URLEncoder.encode(p.getUsername(),StandardCharsets.UTF_8)+"?issuer=DIMPage&secret="+secret+"&algorithm=SHA1&digits=6&period=30");}finally{Arrays.fill(seed,(byte)0);}});}
 private List<String> codes(String owner){db.update("DELETE FROM dim_member_recovery WHERE owner_id=?",owner);var codes=new ArrayList<String>();for(int i=0;i<10;i++){String code=AdminTotp.recoveryCode();codes.add(code);db.update("INSERT INTO dim_member_recovery(owner_id,code_hash) VALUES(?,?)",owner,hash(owner,code));}return codes;}
 public Object confirm(AccountPrincipal p,String session,Map<String,Object>b){return run(p,true,row->{if(on(row.get("enabled"))||row.get("pending_cipher")==null||n(row,"pending_until")<=clock.millis()||!hash(p.ownerId(),session).equals(row.get("pending_binding")))fail(403,"등록 세션이 만료되었습니다. 다시 시작하세요.");byte[] seed=cipher.decrypt("member:"+p.ownerId(),row.get("pending_cipher").toString());try{long counter=AdminTotp.match(seed,Objects.toString(b.get("code"),""),clock.millis(),-1);if(counter<0)throw new Rejected();db.update("UPDATE dim_member_mfa SET enabled=TRUE,secret_cipher=pending_cipher,pending_cipher=NULL,pending_binding=NULL,pending_until=0,last_counter=?,failures=0,locked_until=0 WHERE owner_id=?",counter,p.ownerId());var codes=codes(p.ownerId());authMapper.revokeSessions(p.ownerId());auth.audit(p.ownerId(),"MEMBER_MFA_ENABLED");return Map.of("enabled",true,"recoveryCodes",codes);}finally{Arrays.fill(seed,(byte)0);}});}
 private void factor(AccountPrincipal p,Map<String,Object> row,Map<String,Object>b,boolean recoveryAllowed){
  if(!on(row.get("enabled")))fail(409,"MFA가 등록되지 않았습니다.");
  String recovery=Objects.toString(b.get("recovery"),""),code=Objects.toString(b.get("code"),"");
  if(!recovery.isBlank()){String normalized=recovery.strip().replace("-","").toUpperCase(Locale.ROOT);if(!recoveryAllowed||!code.isBlank()||!normalized.matches("[A-Z2-7]{26}")||db.update("UPDATE dim_member_recovery SET used_ms=? WHERE owner_id=? AND code_hash=? AND used_ms IS NULL",clock.millis(),p.ownerId(),hash(p.ownerId(),normalized))!=1)throw new Rejected();auth.audit(p.ownerId(),"MEMBER_MFA_RECOVERY_USED");}
  else{byte[] seed=cipher.decrypt("member:"+p.ownerId(),row.get("secret_cipher").toString());try{long counter=AdminTotp.match(seed,code,clock.millis(),n(row,"last_counter"));if(counter<0)throw new Rejected();db.update("UPDATE dim_member_mfa SET last_counter=? WHERE owner_id=?",counter,p.ownerId());}finally{Arrays.fill(seed,(byte)0);}}
  db.update("UPDATE dim_member_mfa SET failures=0,locked_until=0 WHERE owner_id=?",p.ownerId());
 }
 public void verify(AccountPrincipal p,Map<String,Object>b){run(p,true,row->{factor(p,row,b,true);auth.audit(p.ownerId(),"MEMBER_MFA_VERIFIED");return true;});}
 public Object renew(AccountPrincipal p,Map<String,Object>b){return run(p,true,row->{password(p,b.get("password"));factor(p,row,b,false);var result=codes(p.ownerId());authMapper.revokeSessions(p.ownerId());auth.audit(p.ownerId(),"MEMBER_MFA_RECOVERY_RENEWED");return Map.of("recoveryCodes",result);});}
 public void disable(AccountPrincipal p,Map<String,Object>b){run(p,true,row->{password(p,b.get("password"));factor(p,row,b,true);db.update("DELETE FROM dim_member_recovery WHERE owner_id=?",p.ownerId());db.update("DELETE FROM dim_member_mfa WHERE owner_id=?",p.ownerId());authMapper.revokeSessions(p.ownerId());auth.audit(p.ownerId(),"MEMBER_MFA_DISABLED");return true;});}
 private static void fail(int code,String message){throw new ResponseStatusException(HttpStatus.valueOf(code),message);}
}
