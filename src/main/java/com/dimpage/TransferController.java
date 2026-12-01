package com.dimpage;

import java.io.IOException;
import java.security.Principal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class TransferController {
    private final TransferService service;private final WorkspaceMapper users;
    public TransferController(TransferService service,WorkspaceMapper users){this.service=service;this.users=users;}
    private Map<String,Object> user(Principal principal){return users.findUser(principal.getName());}
    @PostMapping("/api/exports") public Object export(Principal p,@RequestBody Map<String,Object> body){return service.export(user(p),body);}
    @PostMapping("/api/exports/{id}/download") public ResponseEntity<byte[]> download(Principal p,@PathVariable String id,@RequestBody Map<String,Object> body) {
        var value=service.download(user(p).get("id").toString(),id,body.get("token"));boolean zip="bundle".equals(value.format());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("Pragma","no-cache").header("X-Content-Type-Options","nosniff")
            .header("Content-Disposition","attachment; filename=\"DIMPage-backup."+(zip?"zip":"json")+"\"").contentType(MediaType.parseMediaType(zip?"application/zip":"application/json")).body(value.bytes());
    }
    @PostMapping("/api/imports/inspect") public Object inspect(Principal p,@RequestParam("file") MultipartFile file) throws IOException {
        try(var input=file.getInputStream()){return service.inspect(user(p).get("id").toString(),TransferFormat.bounded(input,TransferFormat.FILE_LIMIT));}
    }
    @PostMapping("/api/imports/preview") public Object preview(Principal p,@RequestBody Map<String,Object> body){return service.preview(user(p),body);}
    @PostMapping("/api/imports/{id}/commit") public Object commit(Principal p,@PathVariable String id,@RequestBody Map<String,Object> body){return service.commit(user(p).get("id").toString(),id,body.get("token"));}
    @GetMapping("/api/data-transfers") public Object history(Principal p){return service.history(user(p).get("id").toString());}
}
