package com.dimpage;
import jakarta.servlet.http.*;
import java.util.*;
import java.time.Clock;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController
@RequestMapping("/api/mfa")
public class MemberMfaController {
 private final MemberMfaService service;private final Clock clock;public MemberMfaController(MemberMfaService service,Clock clock){this.service=service;this.clock=clock;}
 private Object noStore(Object result){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);}
 private void invalidate(HttpServletRequest request){SecurityContextHolder.clearContext();var s=request.getSession(false);if(s!=null)s.invalidate();}
 @GetMapping("/challenge")public Object challenge(HttpServletRequest request){Object until=request.getSession().getAttribute(MemberMfaFilter.PENDING);return noStore(Map.of("required",until instanceof Long,"expiresAt",until instanceof Long?until:0));}
 @PostMapping("/challenge")public Object verify(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest req,@RequestBody Map<String,Object>b){Object until=req.getSession().getAttribute(MemberMfaFilter.PENDING);if(!(until instanceof Long v)||v<=clock.millis())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"비밀번호 로그인부터 다시 진행하세요.");service.verify(p,b);req.changeSessionId();req.getSession().removeAttribute(MemberMfaFilter.PENDING);return noStore(Map.of("verified",true));}
 @GetMapping public Object status(@AuthenticationPrincipal AccountPrincipal p){return noStore(service.status(p));}
 @PostMapping("/enroll")public Object enroll(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest req,@RequestBody Map<String,Object>b){return noStore(service.enroll(p,req.getSession().getId(),b));}
 @PostMapping("/confirm")public Object confirm(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest req,@RequestBody Map<String,Object>b){var result=service.confirm(p,req.getSession().getId(),b);invalidate(req);return noStore(result);}
 @PostMapping("/recovery-codes")public Object renew(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest req,@RequestBody Map<String,Object>b){var result=service.renew(p,b);invalidate(req);return noStore(result);}
 @PostMapping("/disable")public Object disable(@AuthenticationPrincipal AccountPrincipal p,HttpServletRequest req,@RequestBody Map<String,Object>b){service.disable(p,b);invalidate(req);return noStore(Map.of("enabled",false));}
}
