package com.dimpage;

import java.nio.file.*;
import java.time.Clock;
import java.util.*;
import org.springframework.boot.*;
import tools.jackson.databind.ObjectMapper;

/** Intentionally has no HTTP controller or public release/overwrite operation. */
public final class BackupMaintenance {
    public static void main(String[] args){
        try{execute(args);}
        catch(Exception exception){System.err.println("DIMPage 백업 작업을 완료하지 못했습니다. 입력·권한·키·무결성·격리 대상·최신 원장을 확인하세요.");System.exit(1);}
    }
    private static void execute(String[] args)throws Exception {
        if(args.length==0)throw BackupStore.failure("명령이 필요합니다.");String command=args[0];var options=new HashMap<String,String>();
        Set<String> allowed=Set.of("key-file","store","database-url","database-user","archive","ledger-store","ledger","target-dir","apply","plan-digest","member");
        for(int i=1;i<args.length;i++){int equal=args[i].indexOf('=');if(!args[i].startsWith("--")||equal<3)throw BackupStore.failure("명령 형식을 확인하세요.");String key=args[i].substring(2,equal);if(!allowed.contains(key)||options.put(key,args[i].substring(equal+1))!=null)throw BackupStore.failure("알 수 없는/중복 옵션입니다.");}
        if(options.containsKey("member")&&!command.equals("restore"))throw BackupStore.failure("회원 선택은 격리 복구에서만 사용합니다.");
        Object result;
        if(command.equals("keygen")){result=Map.of("keyId",BackupStore.createKey(Path.of(required(options,"key-file"))),"status","KEY_CREATED");}
        else if(command.equals("init")){BackupStore.initialize(Path.of(required(options,"store")));result=Map.of("status","STORE_INITIALIZED");}
        else {
            var store=new BackupStore(Path.of(required(options,"store")),Path.of(required(options,"key-file")),Clock.systemUTC());
            result=switch(command){
                case "verify"->{var h=store.verify(required(options,"archive"),true);yield Map.of("status","VERIFIED","createdAt",h.created(),"expiresAt",h.created()+35*BackupStore.DAY,"schema",h.schema(),"kind",h.kind());}
                case "prune"->{if(options.containsKey("apply")){if(!options.get("apply").equals("true"))throw BackupStore.failure("명시적 apply=true가 필요합니다.");yield Map.of("removed",store.prune(required(options,"plan-digest")),"status","PRUNED");}yield store.prunePlan();}
                case "backup","ledger","restore"->databaseOperation(command,options,store);
                default->throw BackupStore.failure("지원하지 않는 명령입니다.");
            };
        }
        System.out.println("DIMPAGE_RESULT="+new ObjectMapper().writeValueAsString(result));
    }
    private static Object databaseOperation(String command,Map<String,String> options,BackupStore store)throws Exception {
        String url;
        if(command.equals("restore")){
            Path target=BackupStore.absolute(Path.of(required(options,"target-dir")));
            if(!target.getParent().toRealPath().equals(target.getParent()))throw BackupStore.failure("격리 대상 디렉터리를 확인하세요.");
            // Verify before creating a candidate; never accept an arbitrary restore datasource.
            store.verify(required(options,"archive"),true);
            new BackupStore(Path.of(required(options,"ledger-store")),Path.of(required(options,"key-file")),Clock.systemUTC()).verify(required(options,"ledger"),true);
            Files.createDirectory(target,java.nio.file.attribute.PosixFilePermissions.asFileAttribute(java.nio.file.attribute.PosixFilePermissions.fromString("rwx------")));
            url="jdbc:h2:file:"+target.resolve("dimpage")+";MODE=MariaDB;DB_CLOSE_ON_EXIT=FALSE";
        }else url=required(options,"database-url");
        // Local maintenance targets only; no SQL INIT options or embedded credentials.
        if(!url.matches("jdbc:h2:file:[^;\\r\\n]+(;MODE=MariaDB)?(;DB_CLOSE_ON_EXIT=FALSE)?")&&!url.matches("jdbc:mariadb://(127\\.0\\.0\\.1|localhost):[0-9]+/[A-Za-z0-9_]+"))throw BackupStore.failure("로컬 H2/격리 MariaDB 주소만 허용합니다.");
        if(!command.equals("restore")&&url.startsWith("jdbc:h2:file:"))url+=";IFEXISTS=TRUE;ACCESS_MODE_DATA=r";
        var application=new SpringApplication(DimPageApplication.class);application.setWebApplicationType(WebApplicationType.NONE);
        // Secret is consumed internally; never placed in command arguments or result output.
        var environment=new org.springframework.core.env.StandardEnvironment();
        environment.getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource("dimpageMaintenanceCredentials",Map.of("spring.datasource.password",command.equals("restore")?"":Objects.toString(System.getenv("DIMPAGE_MAINTENANCE_DB_PASSWORD"),""))));
        application.setEnvironment(environment);
        try(var context=application.run("--spring.profiles.active=maintenance","--spring.main.web-application-type=none","--dimpage.scheduling.enabled=false","--dimpage.backup.enabled=false","--dimpage.maintenance.read-only="+!command.equals("restore"),"--dimpage.mail.mode=file","--dimpage.reminders.enabled=false","--dimpage.retention.enabled=false","--dimpage.push.enabled=false","--spring.datasource.url="+url,"--spring.datasource.username="+(command.equals("restore")?"sa":options.getOrDefault("database-user","sa")))){
            var service=context.getBean(BackupService.class);
            if(command.equals("backup"))return service.backup(store,false);
            if(command.equals("ledger"))return service.backup(store,true);
            var ledgerStore=new BackupStore(Path.of(required(options,"ledger-store")),Path.of(required(options,"key-file")),Clock.systemUTC());
            return service.restoreMember(store,required(options,"archive"),ledgerStore,required(options,"ledger"),options.get("member"));
        }
    }
    private static String required(Map<String,String> options,String key){String value=options.get(key);if(value==null||value.isBlank())throw BackupStore.failure("필수 옵션을 확인하세요.");return value;}
}
