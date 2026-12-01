package com.dimpage;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/push")
public class PushController {
 private final PushService service;public PushController(PushService service){this.service=service;}
 @GetMapping("/config")public Object config(){return service.config();}
 @GetMapping("/subscriptions")public Object list(@AuthenticationPrincipal AccountPrincipal p){return service.list(p.ownerId());}
 @PostMapping("/subscriptions")public Object subscribe(@AuthenticationPrincipal AccountPrincipal p,@RequestBody Map<String,Object> body){return service.subscribe(p.ownerId(),body);}
 @DeleteMapping("/subscriptions/{id}")@ResponseStatus(HttpStatus.NO_CONTENT)public void remove(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id){service.unsubscribe(p.ownerId(),id);}
}
