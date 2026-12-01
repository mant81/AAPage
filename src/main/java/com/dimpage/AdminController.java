package com.dimpage;

import jakarta.servlet.http.*;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private static final String GRANT="DIMPage.adminGrant";
    private final AdminService service;
    public AdminController(AdminService service){this.service=service;}
    private AdminService.Grant grant(HttpServletRequest request){var session=request.getSession(false);return session!=null&&session.getAttribute(GRANT) instanceof AdminService.Grant value?value:null;}
    private void accept(HttpServletRequest request,AdminService.Grant grant){request.changeSessionId();request.getSession().setAttribute(GRANT,grant);}
    private ResponseEntity<Object> noStore(Object value){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("Pragma","no-cache").body(value);}
    @GetMapping("/auth") public Object status(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest request){return noStore(service.authStatus(p,grant(request),request.getSession().getId()));}
    @PostMapping("/auth/enroll") public Object enroll(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest request,@RequestBody Map<String,Object> body){return noStore(service.enroll(p,grant(request),request.getSession().getId(),body.get("password")));}
    @PostMapping("/auth/confirm") public Object confirm(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest request,@RequestBody Map<String,Object> body){var value=service.confirm(p,grant(request),request.getSession().getId(),body.get("code"));accept(request,value.grant());return noStore(Map.of("enrolled",true,"expiresAt",value.grant().expiresAt(),"recoveryCodes",value.recoveryCodes()));}
    @PostMapping("/auth/verify") public Object verify(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest request,@RequestBody Map<String,Object> body){var value=service.verify(p,body);accept(request,value);return noStore(Map.of("verified",true,"expiresAt",value.expiresAt()));}
    @PostMapping("/auth/recovery-codes") public Object recovery(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest request,@RequestBody Map<String,Object> body){var value=service.renewRecovery(p,grant(request),body);accept(request,value.grant());return noStore(Map.of("expiresAt",value.grant().expiresAt(),"recoveryCodes",value.recoveryCodes()));}
    @PostMapping("/auth/lock") public Object lock(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest request){service.lock(p);request.getSession().removeAttribute(GRANT);return noStore(Map.of("verified",false));}
    @GetMapping("/overview") public Object overview(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest request){return noStore(service.overview(p,grant(request)));}
    @GetMapping("/statistics") public Object statistics(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest request){return noStore(service.statistics(p,grant(request)));}
    @GetMapping("/users") public Object users(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest request,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="") String status,@RequestParam(defaultValue="") String after){return noStore(service.users(p,grant(request),q,status,after));}
    @PatchMapping("/users/{id}/status") public Object status(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest request,@PathVariable String id,@RequestBody Map<String,Object> body){return noStore(service.changeStatus(p,grant(request),id,body));}
    @GetMapping("/audit") public Object audit(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest request,@RequestParam(defaultValue="9223372036854775807") long before,@RequestParam(defaultValue="~") String beforeId,@RequestParam(defaultValue="") String action){return noStore(service.audits(p,grant(request),before,beforeId,action));}
}
