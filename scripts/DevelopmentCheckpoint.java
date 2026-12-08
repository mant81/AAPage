import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.security.*;
import java.time.Instant;
import java.util.*;
import java.util.jar.JarFile;

/** Local, closed H2 + matching executable snapshot. Never starts or restores an application. */
public final class DevelopmentCheckpoint {
    private static final Set<PosixFilePermission> DIRECTORY = PosixFilePermissions.fromString("rwx------");
    private static final Set<PosixFilePermission> FILE = PosixFilePermissions.fromString("rw-------");
    private static final List<String> NAMES = List.of("DIMPage.jar", "dimpage.mv.db", "manifest.properties");
    private static final Set<String> FIELDS = Set.of("format", "version", "status", "createdAt", "jar.sha256", "database.sha256");
    private static final class Rejected extends RuntimeException { Rejected(String message) { super(message); } }
    private static void reject(String message) { throw new Rejected(message); }
    public static void main(String[] args) {
        try {
            var options = new HashMap<String,String>();
            for (String arg : args) {
                int separator = arg.indexOf('=');
                if (!arg.startsWith("--") || separator < 3 || separator == arg.length()-1) reject("INVALID_ARGUMENTS");
                String key = arg.substring(2, separator);
                if (!Set.of("jar", "database", "directory", "verify").contains(key) || options.putIfAbsent(key,arg.substring(separator+1)) != null) reject("INVALID_ARGUMENTS");
            }
            if (options.keySet().equals(Set.of("verify"))) {
                verify(Path.of(options.get("verify")));
                System.out.println("DIMPAGE_CHECKPOINT=VERIFIED");
            } else if (options.keySet().equals(Set.of("jar", "database", "directory"))) {
                create(Path.of(options.get("jar")), Path.of(options.get("database")), Path.of(options.get("directory")));
                System.out.println("DIMPAGE_CHECKPOINT=READY");
            } else reject("INVALID_ARGUMENTS");
        } catch (Rejected e) {
            System.err.println("DIMPAGE_CHECKPOINT_ERROR=" + e.getMessage());
            System.exit(1);
        } catch (Exception e) {
            // Do not print source paths, database content, environment values or stack traces.
            System.err.println("DIMPAGE_CHECKPOINT_ERROR=CHECKPOINT_FAILED");
            System.exit(1);
        }
    }
    private static Path safe(Path path, boolean directory) throws IOException {
        Path absolute = path.toAbsolutePath().normalize();
        for (Path p=absolute; p!=null; p=p.getParent()) if (Files.isSymbolicLink(p)) reject("SYMLINK_NOT_ALLOWED");
        var attrs=Files.readAttributes(absolute, PosixFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (directory ? !attrs.isDirectory() : !attrs.isRegularFile()) reject("INVALID_FILE_TYPE");
        String user=ProcessHandle.current().info().user().orElseThrow(() -> new Rejected("OWNER_UNAVAILABLE"));
        var principal=FileSystems.getDefault().getUserPrincipalLookupService().lookupPrincipalByName(user);
        if (!attrs.owner().equals(principal)) reject("FOREIGN_OWNER");
        return absolute;
    }
    private static void permissions(Path path, Set<PosixFilePermission> required) throws IOException {
        if (!Files.getPosixFilePermissions(path,LinkOption.NOFOLLOW_LINKS).equals(required)) reject("UNSAFE_PERMISSIONS");
    }
    private static FileLock lock(FileChannel channel) throws IOException {
        FileLock result=channel.tryLock();
        if (result==null) reject("SOURCE_IN_USE");
        return result;
    }
    private static String digest(FileChannel channel) throws Exception {
        var hash=MessageDigest.getInstance("SHA-256");
        var buffer=ByteBuffer.allocate(65536);channel.position(0);
        while(channel.read(buffer)!=-1){buffer.flip();hash.update(buffer);buffer.clear();}
        return HexFormat.of().formatHex(hash.digest());
    }
    private static String digest(Path path) throws Exception {
        try(var channel=FileChannel.open(path,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){return digest(channel);}
    }
    private static void jar(Path path) throws IOException {
        try(var jar=new JarFile(path.toFile())) {
            var manifest=jar.getManifest();
            if(manifest==null || !"com.dimpage.DimPageApplication".equals(manifest.getMainAttributes().getValue("Start-Class")) || jar.getJarEntry("BOOT-INF/classes/com/dimpage/DimPageApplication.class")==null) reject("INVALID_DIMPAGE_JAR");
        }
    }
    private static String copy(FileChannel source, Path original, Path target) throws Exception {
        var before=Files.readAttributes(original,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
        String hash=digest(source);source.position(0);
        try(var output=FileChannel.open(target,Set.of(StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE),PosixFilePermissions.asFileAttribute(FILE))) {
            var buffer=ByteBuffer.allocate(65536);
            while(source.read(buffer)!=-1){buffer.flip();while(buffer.hasRemaining())output.write(buffer);buffer.clear();}
            output.force(true);
        }
        var after=Files.readAttributes(original,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
        if(!Objects.equals(before.fileKey(),after.fileKey()) || !before.lastModifiedTime().equals(after.lastModifiedTime()) || before.size()!=after.size() || !hash.equals(digest(source)) || !hash.equals(digest(target))) reject("SOURCE_CHANGED");
        permissions(target,FILE);return hash;
    }
    private static void create(Path jarInput,Path databaseInput,Path directoryInput) throws Exception {
        Path executable=safe(jarInput,false), database=safe(databaseInput,false);
        if(!database.getFileName().toString().endsWith(".mv.db") || Files.isSameFile(executable,database)) reject("INVALID_DATABASE");
        jar(executable);
        Path directory=directoryInput.toAbsolutePath().normalize();
        safe(directory.getParent(),true);
        if(Files.exists(directory,LinkOption.NOFOLLOW_LINKS)) reject("TARGET_EXISTS");
        // H2 uses the same advisory FileChannel lock. Hold it until all bytes/receipt are durable.
        try(var db=FileChannel.open(database,StandardOpenOption.READ,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS);
            var held=lock(db);
            var executableChannel=FileChannel.open(executable,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)) {
            Files.createDirectory(directory,PosixFilePermissions.asFileAttribute(DIRECTORY));
            try {
                String databaseHash=copy(db,database,directory.resolve("dimpage.mv.db"));
                String jarHash=copy(executableChannel,executable,directory.resolve("DIMPage.jar"));
                jar(directory.resolve("DIMPage.jar"));
                String manifest="format=DIMPage-development-checkpoint\nversion=1\nstatus=READY\ncreatedAt="+Instant.now()+"\njar.sha256="+jarHash+"\ndatabase.sha256="+databaseHash+"\n";
                try(var out=FileChannel.open(directory.resolve("manifest.properties"),Set.of(StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE),PosixFilePermissions.asFileAttribute(FILE))) {
                    ByteBuffer bytes=ByteBuffer.wrap(manifest.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    while(bytes.hasRemaining())out.write(bytes);out.force(true);
                }
                verify(directory);
            } catch(Exception failure) {
                // Only delete the three files this invocation can create, never recursively delete a tree.
                for(String name:NAMES) Files.deleteIfExists(directory.resolve(name));
                Files.delete(directory);
                throw failure;
            }
        }
    }
    private static void verify(Path input) throws Exception {
        Path directory=safe(input,true);permissions(directory,DIRECTORY);
        for(String name:NAMES)permissions(safe(directory.resolve(name),false),FILE);
        var manifest=new Properties();
        try(var in=Files.newInputStream(directory.resolve("manifest.properties"),LinkOption.NOFOLLOW_LINKS)){manifest.load(in);}
        if(!manifest.stringPropertyNames().equals(FIELDS) || !"DIMPage-development-checkpoint".equals(manifest.getProperty("format")) || !"1".equals(manifest.getProperty("version")) || !"READY".equals(manifest.getProperty("status"))) reject("INVALID_MANIFEST");
        Instant.parse(manifest.getProperty("createdAt"));
        for(String key:List.of("jar.sha256","database.sha256"))if(!manifest.getProperty(key).matches("[a-f0-9]{64}"))reject("INVALID_MANIFEST");
        if(!manifest.getProperty("jar.sha256").equals(digest(directory.resolve("DIMPage.jar"))) || !manifest.getProperty("database.sha256").equals(digest(directory.resolve("dimpage.mv.db"))))reject("DIGEST_MISMATCH");
        jar(directory.resolve("DIMPage.jar"));
    }
}
