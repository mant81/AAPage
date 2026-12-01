package com.dimpage;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
/** Container-local readiness probe without shell or application data access. */
public final class HealthProbe {
 public static void main(String[] args){try{var response=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build().send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:3000/health/ready")).timeout(Duration.ofSeconds(3)).GET().build(),HttpResponse.BodyHandlers.discarding());if(response.statusCode()!=200)System.exit(1);}catch(Exception failure){System.exit(1);}}
}
