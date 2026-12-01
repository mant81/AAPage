package com.dimpage;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api")
public class ShareController {
 private final ShareService service;public ShareController(ShareService service){this.service=service;}
 @GetMapping("/pages/{page}/shares") public Object owned(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String page){return service.owned(p.ownerId(),page);}
 @PostMapping("/pages/{page}/shares") public Object invite(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String page,@RequestBody Map<String,String>b){return service.invite(p.ownerId(),page,b.get("email"));}
 @GetMapping("/shares") public Object received(@AuthenticationPrincipal AccountPrincipal p){return service.received(p.ownerId());}
 @PostMapping("/shares/{id}/accept") public Object accept(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id){return service.accept(p.ownerId(),id);}
 @GetMapping("/shares/{id}/page") public Object read(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id){return service.read(p.ownerId(),id);}
 @PatchMapping("/shares/{id}/page") public Object edit(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@RequestBody Map<String,Object>b){return service.edit(p.ownerId(),id,b);}
 @DeleteMapping("/shares/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void revoke(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id){service.revoke(p.ownerId(),id);}
}
