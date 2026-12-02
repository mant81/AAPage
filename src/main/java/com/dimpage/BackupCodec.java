package com.dimpage;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.Instant;
import java.util.*;

/** Typed, bounded data only. Archive text can never become SQL identifiers or statements. */
final class BackupCodec {
    static final List<String> TABLES=List.of("dim_users","dim_workspaces","dim_auth_tokens","dim_audit","dim_auth_devices","dim_spaces","dim_pages","dim_page_revisions","dim_page_tags","dim_page_visits","dim_reminders","dim_notifications","dim_data_transfers","dim_admin_roles","dim_admin_recovery","dim_admin_audit","dim_deletion_ledger","dim_templates","dim_page_shares","dim_attachments","dim_member_mfa","dim_member_recovery","dim_push_subscriptions","dim_push_jobs","dim_customer_portals","dim_portal_members","dim_portal_qas","dim_portal_email_invites");
    static final List<String> LEDGER=List.of("dim_deletion_ledger");
    private static final int END=0x44494d50,MAX_FIELD=16*1024*1024;
    private static final byte TEXT=1,NUMBER=2,BOOLEAN=3,TIME=4;
    record Column(String name,byte kind) {}
    @FunctionalInterface interface RowVisitor {void accept(String table,List<Column> columns,List<Object> values)throws Exception;}
    private static Calendar utc(){return Calendar.getInstance(TimeZone.getTimeZone("UTC"));}
    static void checkSchema(Connection connection)throws SQLException {
        String product=connection.getMetaData().getDatabaseProductName();if(!Set.of("H2","MariaDB").contains(product))throw BackupStore.failure("지원하는 H2/MariaDB가 필요합니다.");
        var found=new HashSet<String>();try(var rows=connection.getMetaData().getTables(connection.getCatalog(),null,"%",new String[]{"TABLE"})){while(rows.next()){String name=rows.getString("TABLE_NAME").toLowerCase(Locale.ROOT);if(name.startsWith("dim_"))found.add(name);}}
        if(!found.equals(new HashSet<>(TABLES)))throw BackupStore.failure("백업 대상 스키마 정의를 갱신해야 합니다.");
        if(product.equals("MariaDB"))try(var statement=connection.createStatement();var rows=statement.executeQuery("SELECT ENGINE FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND LEFT(TABLE_NAME,4)='dim_'")){while(rows.next())if(!"InnoDB".equalsIgnoreCase(rows.getString(1)))throw BackupStore.failure("일관된 백업에는 InnoDB가 필요합니다.");}
    }
    static List<Column> columns(Connection c,String table)throws SQLException {
        if(!TABLES.contains(table))throw BackupStore.failure("알 수 없는 백업 테이블입니다.");
        try(var statement=c.createStatement();var rows=statement.executeQuery("SELECT * FROM "+table+" WHERE 1=0")){
            var meta=rows.getMetaData();var columns=new ArrayList<Column>();
            for(int i=1;i<=meta.getColumnCount();i++){
                String name=meta.getColumnName(i).toLowerCase(Locale.ROOT);byte kind;
                if(name.equals("enabled")||name.equals("snoozed"))kind=BOOLEAN;
                else kind=switch(meta.getColumnType(i)){case Types.BOOLEAN,Types.BIT->BOOLEAN;case Types.TINYINT,Types.SMALLINT,Types.INTEGER,Types.BIGINT->NUMBER;case Types.TIMESTAMP->TIME;case Types.CHAR,Types.VARCHAR,Types.LONGVARCHAR,Types.NVARCHAR,Types.LONGNVARCHAR,Types.CLOB->TEXT;default->throw BackupStore.failure("지원하지 않는 백업 필드입니다.");};
                if(!name.matches("[a-z_]+"))throw BackupStore.failure("필드 이름을 확인하세요.");columns.add(new Column(name,kind));
            }return List.copyOf(columns);
        }
    }
    static void write(Connection c,List<String> tables,DataOutputStream out)throws Exception {
        checkSchema(c);out.writeInt(tables.size());
        for(String table:tables){var columns=columns(c,table);out.writeUTF(table);out.writeInt(columns.size());for(var column:columns){out.writeUTF(column.name);out.writeByte(column.kind);}
            try(var statement=c.prepareStatement("SELECT * FROM "+table,ResultSet.TYPE_FORWARD_ONLY,ResultSet.CONCUR_READ_ONLY)){statement.setFetchSize(100);try(var rows=statement.executeQuery()){while(rows.next()){out.writeBoolean(true);for(int i=0;i<columns.size();i++){
                var column=columns.get(i);Object raw=rows.getObject(i+1);out.writeBoolean(raw!=null);if(raw==null)continue;
                switch(column.kind){case TEXT->string(out,rows.getString(i+1));case NUMBER->out.writeLong(rows.getLong(i+1));case BOOLEAN->out.writeBoolean(rows.getBoolean(i+1));case TIME->string(out,rows.getTimestamp(i+1,utc()).toInstant().toString());default->throw BackupStore.failure("필드 형식을 확인하세요.");}
            }}}}out.writeBoolean(false);
        }out.writeInt(END);
    }
    private static void string(DataOutputStream out,String value)throws IOException {byte[] bytes=value.getBytes(StandardCharsets.UTF_8);if(bytes.length>MAX_FIELD)throw BackupStore.failure("백업 필드 한도를 초과했습니다.");out.writeInt(bytes.length);out.write(bytes);}
    private static String string(DataInputStream in)throws IOException {int length=in.readInt();if(length<0||length>MAX_FIELD)throw BackupStore.failure("백업 필드 길이를 확인하세요.");byte[] data=in.readNBytes(length);if(data.length!=length)throw new EOFException();return new String(data,StandardCharsets.UTF_8);}
    static long read(Connection c,List<String> expected,DataInputStream in,RowVisitor visitor)throws Exception {
        if(in.readInt()!=expected.size())throw BackupStore.failure("백업 종류/테이블 수를 확인하세요.");long count=0;
        for(String table:expected){if(!table.equals(in.readUTF()))throw BackupStore.failure("백업 테이블 순서를 확인하세요.");var columns=columns(c,table);if(in.readInt()!=columns.size())throw BackupStore.failure("백업 필드 수를 확인하세요.");for(var column:columns)if(!column.name.equals(in.readUTF())||column.kind!=in.readByte())throw BackupStore.failure("백업 스키마가 현재 DB와 다릅니다.");
            while(in.readBoolean()){if(++count>20_000_000)throw BackupStore.failure("백업 행 수를 확인하세요.");var values=new ArrayList<Object>();for(var column:columns){if(!in.readBoolean()){values.add(null);continue;}values.add(switch(column.kind){case TEXT->string(in);case NUMBER->in.readLong();case BOOLEAN->in.readBoolean();case TIME->Timestamp.from(Instant.parse(string(in)));default->throw BackupStore.failure("알 수 없는 필드입니다.");});}visitor.accept(table,columns,values);}
        }
        if(in.readInt()!=END||in.read()!=-1)throw BackupStore.failure("백업 종료 표식을 확인하세요.");return count;
    }
    static void insert(Connection c,String table,List<Column> columns,List<Object> values,boolean detachParent)throws SQLException {
        String names=String.join(",",columns.stream().map(Column::name).toList()),parameters=String.join(",",Collections.nCopies(columns.size(),"?"));
        try(var statement=c.prepareStatement("INSERT INTO "+table+" ("+names+") VALUES ("+parameters+")")){for(int i=0;i<columns.size();i++){Object value=detachParent&&columns.get(i).name.equals("parent_id")?null:values.get(i);if(value instanceof Timestamp timestamp)statement.setTimestamp(i+1,timestamp,utc());else statement.setObject(i+1,value);}statement.executeUpdate();}
    }
    static Object value(List<Column> columns,List<Object> row,String name){for(int i=0;i<columns.size();i++)if(columns.get(i).name.equals(name))return row.get(i);throw BackupStore.failure("필수 필드가 없습니다.");}
}
