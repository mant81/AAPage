package com.dimpage;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.*;
import java.time.Clock;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** A local, explicitly initialized store; never manages arbitrary existing backups. */
public final class BackupStore {
    static final long DAY=86_400_000L, MAX_BYTES=1L<<30;
    private static final byte[] MAGIC="DIMPageBackup\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private final Path root;
    private final String storeId,keyId;
    private final SecretKey key;
    private final Clock clock;
    public record Header(int version,long created,String schema,String kind,String storeId,String keyId,byte[] iv) {}
    public record Receipt(String id,String kind,long createdAt,long expiresAt,String schema,String sha256) {}
    public record PrunePlan(List<String> candidates,String digest) {}
    @FunctionalInterface interface Writer {void write(DataOutputStream stream)throws Exception;}
    @FunctionalInterface interface Reader<T> {T read(DataInputStream stream)throws Exception;}
    @FunctionalInterface interface Operation<T> {T run()throws Exception;}
    public static final class Failure extends RuntimeException {Failure(String message){super(message);}}
    static Failure failure(String message){return new Failure(message);}

    static Path absolute(Path path){return path.toAbsolutePath().normalize();}
    static void privateFile(Path path)throws IOException {
        if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.isSymbolicLink(path)||!path.toRealPath().equals(absolute(path)))throw failure("일반 로컬 파일만 사용할 수 있습니다.");
        var permissions=Files.getPosixFilePermissions(path);
        if(permissions.stream().anyMatch(p->p.name().startsWith("GROUP_")||p.name().startsWith("OTHERS_")))throw failure("키/관리 파일의 접근 권한을 제한하세요.");
    }
    public static String createKey(Path target)throws IOException {
        Path path=absolute(target);if(!path.getParent().toRealPath().equals(path.getParent()))throw failure("키 디렉터리를 확인하세요.");
        byte[] raw=new byte[32];new SecureRandom().nextBytes(raw);
        try{try(var out=FileChannel.open(path,Set.of(StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE),PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))){var buffer=ByteBuffer.wrap(raw);while(buffer.hasRemaining())out.write(buffer);out.force(true);}try(var parent=FileChannel.open(path.getParent(),StandardOpenOption.READ)){parent.force(true);}return keyId(raw);}
        finally{Arrays.fill(raw,(byte)0);}
    }
    public static void initialize(Path directory)throws IOException {
        Path path=absolute(directory);if(!path.getParent().toRealPath().equals(path.getParent()))throw failure("저장소 디렉터리를 확인하세요.");
        Files.createDirectory(path,PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        Files.writeString(path.resolve(".dimpage-store"),UUID.randomUUID()+"\n",StandardOpenOption.CREATE_NEW);
        Files.setPosixFilePermissions(path.resolve(".dimpage-store"),PosixFilePermissions.fromString("rw-------"));
        try(var marker=FileChannel.open(path.resolve(".dimpage-store"),StandardOpenOption.WRITE)){marker.force(true);}
        try(var directoryChannel=FileChannel.open(path,StandardOpenOption.READ);var parent=FileChannel.open(path.getParent(),StandardOpenOption.READ)){directoryChannel.force(true);parent.force(true);}
    }
    public BackupStore(Path directory,Path keyFile,Clock clock)throws IOException {
        root=absolute(directory);Path secret=absolute(keyFile);this.clock=clock;
        if(Files.isSymbolicLink(root)||!root.toRealPath().equals(root)||!Files.isDirectory(root)||secret.startsWith(root))throw failure("전용 저장소와 별도 키 경로가 필요합니다.");
        if(Files.getPosixFilePermissions(root).stream().anyMatch(p->p.name().startsWith("GROUP_")||p.name().startsWith("OTHERS_")))throw failure("저장소 권한은 소유자 전용이어야 합니다.");
        privateFile(root.resolve(".dimpage-store"));privateFile(secret);
        if(!Files.getOwner(root).equals(Files.getOwner(secret)))throw failure("키와 저장소 소유자를 확인하세요.");
        if(Files.size(root.resolve(".dimpage-store"))>64)throw failure("저장소 표식을 확인하세요.");
        storeId=Files.readString(root.resolve(".dimpage-store")).strip();UUID.fromString(storeId);
        if(Files.size(secret)!=32)throw failure("백업 키는 정확히 32바이트여야 합니다.");
        byte[] raw=Files.readAllBytes(secret);try{keyId=keyId(raw);key=new SecretKeySpec(raw,"AES");}finally{Arrays.fill(raw,(byte)0);}
    }
    private static String keyId(byte[] raw){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw)).substring(0,24);}catch(GeneralSecurityException e){throw failure("백업 암호화 환경을 확인하세요.");}}
    private Path archive(String id){if(!id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))throw failure("백업 식별자를 확인하세요.");return root.resolve(id+".dimbak");}
    private Path checked(String id)throws IOException {Path path=archive(id);privateFile(path);if(Files.size(path)>MAX_BYTES||Files.size(path)<64)throw failure("백업 크기를 확인하세요.");return path;}
    private <T>T exclusive(Operation<T> operation)throws Exception {
        Path lock=root.resolve(".lock");
        if(Files.exists(lock,LinkOption.NOFOLLOW_LINKS))privateFile(lock);
        try(var channel=FileChannel.open(lock,Set.of(StandardOpenOption.CREATE,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS),PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));var held=channel.lock()){return operation.run();}
    }
    private byte[] headerBytes(Header h)throws IOException {var buffer=new ByteArrayOutputStream();try(var out=new DataOutputStream(buffer)){out.write(MAGIC);out.writeInt(h.version);out.writeLong(h.created);out.writeUTF(h.schema);out.writeUTF(h.kind);out.writeUTF(h.storeId);out.writeUTF(h.keyId);out.write(h.iv);}return buffer.toByteArray();}
    private Header header(DataInputStream in)throws IOException {
        byte[] magic=in.readNBytes(MAGIC.length);if(!Arrays.equals(magic,MAGIC))throw failure("지원하지 않는 백업입니다.");
        int version=in.readInt();long created=in.readLong();String schema=in.readUTF(),kind=in.readUTF(),store=in.readUTF(),id=in.readUTF();byte[] iv=in.readNBytes(12);
        if(version!=1||created<0||created>clock.millis()+60_000||!schema.matches("[0-9.]{1,20}")||!Set.of("FULL","LEDGER").contains(kind)||!store.equals(storeId)||!id.equals(keyId)||iv.length!=12)throw failure("백업 형식/저장소/키/시각을 확인하세요.");
        return new Header(version,created,schema,kind,store,id,iv);
    }
    boolean sameIdentity(BackupStore other){return storeId.equals(other.storeId);}
    public Receipt write(String schema,String kind,Writer writer)throws Exception {
        if(!schema.matches("[0-9.]{1,20}")||!Set.of("FULL","LEDGER").contains(kind))throw failure("백업 종류/스키마를 확인하세요.");
        return exclusive(()->{
            String id=UUID.randomUUID().toString();Path partial=root.resolve(id+".partial");byte[] iv=new byte[12];new SecureRandom().nextBytes(iv);Header h=new Header(1,clock.millis(),schema,kind,storeId,keyId,iv);byte[] prefix=headerBytes(h);boolean published=false;
            try{
                try(var channel=FileChannel.open(partial,Set.of(StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE),PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))){
                    var prefixBuffer=ByteBuffer.wrap(prefix);while(prefixBuffer.hasRemaining())channel.write(prefixBuffer);var cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key,new GCMParameterSpec(128,iv));cipher.updateAAD(prefix);
                    var sink=java.nio.channels.Channels.newOutputStream(channel);
                    var keepOpen=new FilterOutputStream(sink){long written=prefix.length;@Override public void write(byte[] bytes,int offset,int length)throws IOException{if((written+=length)>MAX_BYTES)throw failure("백업 크기 한도를 초과했습니다.");out.write(bytes,offset,length);}@Override public void write(int value)throws IOException{if(++written>MAX_BYTES)throw failure("백업 크기 한도를 초과했습니다.");out.write(value);}@Override public void close()throws IOException{flush();}};
                    try(var out=new DataOutputStream(new CipherOutputStream(keepOpen,cipher))){writer.write(out);}
                    channel.force(true);if(channel.size()>MAX_BYTES)throw failure("백업 크기 한도를 초과했습니다.");
                }
                // Authenticate the final tag before publishing a completed artifact.
                authenticated(partial,(stream)->{stream.transferTo(OutputStream.nullOutputStream());return null;});
                Files.move(partial,archive(id),StandardCopyOption.ATOMIC_MOVE);published=true;
                try(var directory=FileChannel.open(root,StandardOpenOption.READ)){directory.force(true);}
                return receipt(id,h);
            }finally{if(!published)Files.deleteIfExists(partial);}
        });
    }
    private <T>T authenticated(Path file,Reader<T> reader)throws Exception {
        try(var raw=new DataInputStream(new BufferedInputStream(Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)))){
            Header h=header(raw);var cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,h.iv));cipher.updateAAD(headerBytes(h));
            try(var input=new DataInputStream(new CipherInputStream(raw,cipher))){T value=reader.read(input);input.transferTo(OutputStream.nullOutputStream());return value;}
        }catch(Failure e){throw e;}catch(Exception e){throw failure("백업 무결성 또는 키를 확인하세요.");}
    }
    public Header verify(String id,boolean requireUnexpired)throws Exception {
        Path path=checked(id);Header h;try(var in=new DataInputStream(Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS))){h=header(in);}
        authenticated(path,input->{input.transferTo(OutputStream.nullOutputStream());return null;});
        if(requireUnexpired&&h.created+35*DAY<=clock.millis())throw failure("보존 기한이 지난 백업은 복구할 수 없습니다.");return h;
    }
    <T>T readVerified(String id,Reader<T> reader)throws Exception{return authenticated(checked(id),reader);}
    private Receipt receipt(String id,Header h)throws Exception {
        var digest=MessageDigest.getInstance("SHA-256");try(var in=Files.newInputStream(archive(id))){byte[] buffer=new byte[65536];for(int n;(n=in.read(buffer))!=-1;)digest.update(buffer,0,n);}
        return new Receipt(id,h.kind,h.created,h.created+35*DAY,h.schema,HexFormat.of().formatHex(digest.digest()));
    }
    private PrunePlan plan()throws Exception {
        var candidates=new ArrayList<String>();var digest=MessageDigest.getInstance("SHA-256");
        try(var files=Files.list(root)){
            for(Path file:files.sorted().toList()){
                String name=file.getFileName().toString();if(!name.endsWith(".dimbak"))continue;String id=name.substring(0,name.length()-7);Header h=verify(id,false);
                if(h.created+35*DAY<=clock.millis()){candidates.add(id);digest.update((id+":"+receipt(id,h).sha256+"\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));}
            }
        }
        return new PrunePlan(List.copyOf(candidates),HexFormat.of().formatHex(digest.digest()));
    }
    public PrunePlan prunePlan()throws Exception{return exclusive(this::plan);}
    public int prune(String expectedDigest)throws Exception{return exclusive(()->{PrunePlan plan=plan();if(!MessageDigest.isEqual(plan.digest.getBytes(java.nio.charset.StandardCharsets.US_ASCII),Objects.toString(expectedDigest,"").getBytes(java.nio.charset.StandardCharsets.US_ASCII)))throw failure("백업 삭제 후보가 변경되었습니다. 새 계획을 확인하세요.");for(String id:plan.candidates)Files.delete(checked(id));try(var directory=FileChannel.open(root,StandardOpenOption.READ)){directory.force(true);}return plan.candidates.size();});}
}
