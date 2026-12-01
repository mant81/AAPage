package com.dimpage;

import jakarta.servlet.http.*;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/account")
public class RetentionController {
 private final RetentionService service;
 public RetentionController(RetentionService service){this.service=service;}
 @GetMapping("/retention") public Object policy(){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.policy());}
 @PostMapping("/deletion") public Object delete(@AuthenticationPrincipal AccountPrincipal principal,@RequestBody Map<String,String> body,HttpServletRequest request){
  var result=service.request(principal,body);SecurityContextHolder.clearContext();var session=request.getSession(false);if(session!=null)session.invalidate();
  return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).body(result);
 }
}
