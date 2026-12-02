package com.dimpage;

import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/customer-portals")
public class CustomerPortalController {
 private final CustomerPortalService service;
 public CustomerPortalController(CustomerPortalService service){this.service=service;}
 @GetMapping public Object list(@AuthenticationPrincipal AccountPrincipal p){return service.list(p.ownerId());}
 @PostMapping public Object create(@AuthenticationPrincipal AccountPrincipal p,@RequestBody Map<String,Object> b){return service.create(p.ownerId(),b);}
 @GetMapping("/{portal}") public Object read(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String portal){return service.read(p.ownerId(),portal);}
 @PostMapping("/{portal}/accept") public Object accept(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String portal){return service.accept(p.ownerId(),portal);}
 @GetMapping("/{portal}/members") public Object members(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String portal){return service.members(p.ownerId(),portal);}
 @PostMapping("/{portal}/members") public Object invite(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String portal,@RequestBody Map<String,Object> b){return service.invite(p.ownerId(),portal,b);}
 @PostMapping("/{portal}/members/bulk") public Object bulk(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String portal,@RequestBody Map<String,Object> b){return service.bulkInvite(p.ownerId(),portal,b);}
 @GetMapping("/{portal}/stats") public Object stats(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String portal,@RequestParam(defaultValue="") String from,@RequestParam(defaultValue="") String to){return service.stats(p.ownerId(),portal,from,to);}
 @DeleteMapping("/{portal}/members/{member}") @ResponseStatus(HttpStatus.NO_CONTENT) public void revoke(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String portal,@PathVariable String member){service.revoke(p.ownerId(),portal,member);}
 @GetMapping("/{portal}/qas") public Object qas(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String portal,@RequestParam(defaultValue="") String search,@RequestParam(defaultValue="") String status,@RequestParam(defaultValue="0") long before,@RequestParam(defaultValue="") String requester){return service.qas(p.ownerId(),portal,search,status,before,requester);}
 @PostMapping("/{portal}/qas") public Object submit(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String portal,@RequestBody Map<String,Object> b){return service.submit(p.ownerId(),portal,b);}
 @GetMapping("/{portal}/qas/{qa}") public Object qa(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String portal,@PathVariable String qa){return service.qa(p.ownerId(),portal,qa);}
 @PatchMapping("/{portal}/qas/{qa}") public Object update(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String portal,@PathVariable String qa,@RequestBody Map<String,Object> b){return service.update(p.ownerId(),portal,qa,b);}
}
