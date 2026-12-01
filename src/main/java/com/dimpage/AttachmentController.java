package com.dimpage;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api")
public class AttachmentController {
 private final AttachmentService service;public AttachmentController(AttachmentService service){this.service=service;}
 @GetMapping("/pages/{page}/attachments") public Object list(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String page){return service.list(p.ownerId(),page);}
 @PutMapping("/pages/{page}/attachments/{id}") public Object upload(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String page,@PathVariable String id,@RequestBody Map<String,Object> body){return service.upload(p.ownerId(),page,id,body);}
 @GetMapping("/attachments/{id}") public Object get(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("Content-Disposition","attachment; filename=\"attachment.dimpattachment\"").body(service.get(p.ownerId(),id));}
 @DeleteMapping("/attachments/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@RequestBody Map<String,Object> body){service.delete(p.ownerId(),id,body.get("digest"));}
}
