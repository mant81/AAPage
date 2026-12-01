package com.dimpage;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/templates")
public class TemplateController {
 private final TemplateService service;public TemplateController(TemplateService service){this.service=service;}
 @GetMapping public Object list(@AuthenticationPrincipal AccountPrincipal p){return service.list(p.ownerId());}
 @PutMapping("/{id}") public Object save(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@RequestBody Map<String,Object> body){return service.save(p.ownerId(),id,body);}
 @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@RequestBody Map<String,Object> body){service.delete(p.ownerId(),id,body.get("revision"));}
 @PostMapping("/{id}/pages") public Object create(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@RequestBody Map<String,Object> body){return service.instantiate(p.ownerId(),id,body);}
}
