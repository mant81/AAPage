package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.*;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.*;
import org.springframework.mock.env.MockEnvironment;

class GmailTransportTest {
    @TempDir static Path directory;
    private static SSLContext serverTls;
    private static SSLSocketFactory trustedClient;
    private static final String ACCOUNT = "sender@example.test";
    private static final String FIXTURE_PASSWORD = "abcdefghijklmnop";

    @BeforeAll
    static void fixtureCertificate() throws Exception {
        Path keystore = directory.resolve("smtp-fixture.p12");
        var command = new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","keytool").toString(),
            "-genkeypair","-alias","localhost","-keyalg","RSA","-keysize","2048",
            "-dname","CN=localhost","-ext","SAN=DNS:localhost","-validity","1",
            "-storetype","PKCS12","-keystore",keystore.toString(),
            "-storepass","fixture-only-password","-keypass","fixture-only-password","-noprompt")
            .redirectErrorStream(true).start();
        command.getInputStream().readAllBytes();
        assertEquals(0,command.waitFor());
        KeyStore keys = KeyStore.getInstance("PKCS12");
        try (var stream = Files.newInputStream(keystore)) { keys.load(stream,"fixture-only-password".toCharArray()); }
        var managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        managers.init(keys,"fixture-only-password".toCharArray());
        serverTls = SSLContext.getInstance("TLS");
        serverTls.init(managers.getKeyManagers(),null,new SecureRandom());
        KeyStore anchors = KeyStore.getInstance(KeyStore.getDefaultType());
        anchors.load(null,null);
        anchors.setCertificateEntry("fixture",keys.getCertificate("localhost"));
        var trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(anchors);
        var client = SSLContext.getInstance("TLS");
        client.init(null,trust.getTrustManagers(),new SecureRandom());
        trustedClient = client.getSocketFactory();
    }

    private JavaMailSenderImpl gmail() {
        return new GmailMailConfiguration().gmailMailSender(new MockEnvironment()
            .withProperty("SMTP_USERNAME",ACCOUNT).withProperty("SMTP_PASSWORD","abcd efgh ijkl mnop")
            .withProperty("HTTPS_PROXY",""));
    }

    private MailDelivery delivery(JavaMailSenderImpl sender) {
        var factory = new DefaultListableBeanFactory();
        factory.registerSingleton("mail",sender);
        return new MailDelivery(factory.getBeanProvider(JavaMailSender.class),"smtp",ACCOUNT,directory.toString());
    }

    @Test
    void gmailConfigurationRequiresTlsAndNormalizesAppPassword() {
        var sender = gmail();
        assertEquals("smtp.gmail.com",sender.getHost());
        assertEquals(587,sender.getPort());
        assertEquals(FIXTURE_PASSWORD,sender.getPassword());
        assertEquals("true",sender.getJavaMailProperties().getProperty("mail.smtp.starttls.required"));
        assertEquals("true",sender.getJavaMailProperties().getProperty("mail.smtp.ssl.checkserveridentity"));
        assertEquals("false",sender.getJavaMailProperties().getProperty("mail.debug"));
        assertThrows(IllegalStateException.class,()->new GmailMailConfiguration().gmailMailSender(
            new MockEnvironment().withProperty("SMTP_USERNAME",ACCOUNT).withProperty("SMTP_PASSWORD"," ")));
    }

    @Test
    void supportsManagedHttpConnectProxyWithoutExposingProxyCredentials() {
        var sender = new GmailMailConfiguration().gmailMailSender(new MockEnvironment()
            .withProperty("SMTP_USERNAME",ACCOUNT).withProperty("SMTP_PASSWORD",FIXTURE_PASSWORD)
            .withProperty("SMTP_HTTP_PROXY","http://127.0.0.1:8123"));
        assertEquals("127.0.0.1",sender.getJavaMailProperties().getProperty("mail.smtp.proxy.host"));
        assertEquals("8123",sender.getJavaMailProperties().getProperty("mail.smtp.proxy.port"));
    }

    @Test
    void sendsVerifiedTlsAuthenticatedUtf8Mail() throws Exception {
        try (var smtp = new SmtpFixture(true,true)) {
            var sender = gmail();
            sender.setHost("localhost"); sender.setPort(smtp.port());
            sender.getJavaMailProperties().put("mail.smtp.ssl.socketFactory",trustedClient);
            delivery(sender).send("recipient@example.test","DIMPage 인증","한글 인증 메일 테스트");
            String body = smtp.message.get(5,TimeUnit.SECONDS);
            var message = new MimeMessage(Session.getInstance(new Properties()),
                new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
            assertEquals("DIMPage 인증",message.getSubject());
            assertTrue(message.getContent().toString().contains("한글 인증 메일 테스트"));
            assertTrue(smtp.authenticated.get());
            assertEquals("recipient@example.test",smtp.recipient);
        }
    }

    @Test
    void refusesServerWithoutStartTlsBeforeAuthentication() throws Exception {
        try (var smtp = new SmtpFixture(false,true)) {
            var sender = gmail();
            sender.setHost("localhost"); sender.setPort(smtp.port());
            assertThrows(MailException.class,()->delivery(sender).send("recipient@example.test","fixture","fixture"));
            assertFalse(smtp.authenticated.get());
        }
    }

    @Test
    void rejectsWrongCertificateHostnameBeforeAuthentication() throws Exception {
        try (var smtp = new SmtpFixture(true,true)) {
            var sender = gmail();
            sender.setHost("127.0.0.1"); sender.setPort(smtp.port());
            sender.getJavaMailProperties().put("mail.smtp.ssl.socketFactory",trustedClient);
            assertThrows(MailException.class,()->delivery(sender).send("recipient@example.test","fixture","fixture"));
            assertFalse(smtp.authenticated.get());
        }
    }

    @Test
    void rejectsInvalidSmtpAuthentication() throws Exception {
        try (var smtp = new SmtpFixture(true,false)) {
            var sender = gmail();
            sender.setHost("localhost"); sender.setPort(smtp.port());
            sender.getJavaMailProperties().put("mail.smtp.ssl.socketFactory",trustedClient);
            assertThrows(MailException.class,()->delivery(sender).send("recipient@example.test","fixture","fixture"));
            assertFalse(smtp.authenticated.get());
            assertFalse(smtp.message.isDone());
        }
    }

    private static final class SmtpFixture implements AutoCloseable {
        final ServerSocket server;
        final ExecutorService executor = Executors.newSingleThreadExecutor();
        final CompletableFuture<String> message = new CompletableFuture<>();
        final AtomicBoolean authenticated = new AtomicBoolean();
        volatile String recipient;
        final boolean advertiseTls;
        final boolean acceptLogin;

        SmtpFixture(boolean advertiseTls, boolean acceptLogin) throws IOException {
            this.advertiseTls=advertiseTls; this.acceptLogin=acceptLogin;
            server = new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"));
            executor.submit(this::conversation);
        }
        int port() { return server.getLocalPort(); }
        void conversation() {
            try (Socket accepted=server.accept()) {
                accepted.setSoTimeout(5000);
                Socket socket=accepted;
                BufferedReader input=reader(socket);
                BufferedWriter output=writer(socket);
                write(output,"220 localhost test SMTP");
                String line;
                boolean tls=false;
                while ((line=input.readLine())!=null) {
                    if (line.startsWith("EHLO")) {
                        write(output,"250-localhost");
                        if(advertiseTls&&!tls)write(output,"250-STARTTLS");
                        write(output,"250 AUTH LOGIN");
                    } else if (line.equals("STARTTLS")) {
                        write(output,"220 Begin TLS");
                        var secured=(SSLSocket)serverTls.getSocketFactory().createSocket(socket,"localhost",socket.getPort(),false);
                        secured.setUseClientMode(false);secured.setSoTimeout(5000);secured.startHandshake();
                        socket=secured;input=reader(socket);output=writer(socket);tls=true;
                    } else if (line.startsWith("AUTH LOGIN")) {
                        if (!tls) throw new IllegalStateException("Authentication attempted without TLS");
                        String encoded;
                        if(line.length()>11)encoded=line.substring(11).trim();
                        else {write(output,"334 VXNlcm5hbWU6");encoded=input.readLine();}
                        String account=new String(Base64.getDecoder().decode(encoded),StandardCharsets.UTF_8);
                        write(output,"334 UGFzc3dvcmQ6");
                        String password=new String(Base64.getDecoder().decode(input.readLine()),StandardCharsets.UTF_8);
                        boolean valid=acceptLogin&&ACCOUNT.equals(account)&&FIXTURE_PASSWORD.equals(password);
                        authenticated.set(valid);
                        write(output,valid?"235 Authentication successful":"535 Authentication rejected");
                    } else if(line.startsWith("MAIL FROM:")) {
                        write(output,authenticated.get()?"250 Sender accepted":"530 Authentication required");
                    } else if(line.startsWith("RCPT TO:")) {
                        recipient=line.substring(line.indexOf('<')+1,line.indexOf('>'));
                        write(output,"250 Recipient accepted");
                    } else if(line.equals("DATA")) {
                        write(output,"354 End with dot");
                        StringBuilder content=new StringBuilder();
                        while((line=input.readLine())!=null&&!line.equals("."))content.append(line).append("\r\n");
                        message.complete(content.toString());
                        write(output,"250 Message accepted");
                    } else if(line.equals("QUIT")) {write(output,"221 Bye");break;}
                    else write(output,"250 OK");
                }
            } catch (Exception exception) {
                // Negative TLS/authentication cases deliberately close the connection.
                if(authenticated.get())message.completeExceptionally(exception);
            }
        }
        static BufferedReader reader(Socket socket)throws IOException{return new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.UTF_8));}
        static BufferedWriter writer(Socket socket)throws IOException{return new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(),StandardCharsets.UTF_8));}
        static void write(BufferedWriter output,String line)throws IOException{output.write(line+"\r\n");output.flush();}
        public void close() throws Exception {server.close();executor.shutdown();if(!executor.awaitTermination(6,TimeUnit.SECONDS))executor.shutdownNow();}
    }
}
