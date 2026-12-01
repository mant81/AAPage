package com.dimpage;

import java.security.Principal;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class PageController {
    private final PageService pages;
    private final WorkspaceMapper users;
    public PageController(PageService pages,WorkspaceMapper users){this.pages=pages;this.users=users;}
    private String owner(Principal principal){return users.findUser(principal.getName()).get("id").toString();}
    @GetMapping("/spaces") public Object spaces(Principal p){return pages.spaces(owner(p));}
    @PostMapping("/spaces") public Object createSpace(Principal p,@RequestBody Map<String,Object>b){return pages.createSpace(owner(p),b);}
    @PatchMapping("/spaces/{id}") public Object updateSpace(Principal p,@PathVariable String id,@RequestBody Map<String,Object>b){return pages.updateSpace(owner(p),id,b);}
    @DeleteMapping("/spaces/{id}") public Object deleteSpace(Principal p,@PathVariable String id,@RequestBody Map<String,Object>b){return pages.deleteSpace(owner(p),id,b);}
    @GetMapping("/pages") public Object list(Principal p){return pages.allPages(owner(p));}
    @PostMapping("/pages") public Object create(Principal p,@RequestBody Map<String,Object>b){return pages.create(owner(p),b);}
    @GetMapping("/pages/{id}") public Object read(Principal p,@PathVariable String id){return pages.read(owner(p),id);}
    @PatchMapping("/pages/{id}") public Object patch(Principal p,@PathVariable String id,@RequestBody Map<String,Object>b){return pages.patch(owner(p),id,b);}
    @DeleteMapping("/pages/{id}") public Object delete(Principal p,@PathVariable String id,@RequestBody Map<String,Object>b){return pages.deletePage(owner(p),id,b);}
    @PostMapping("/pages/{id}/move") public Object move(Principal p,@PathVariable String id,@RequestBody Map<String,Object>b){return pages.move(owner(p),id,b);}
    @PostMapping("/pages/{id}/duplicate") public Object duplicate(Principal p,@PathVariable String id,@RequestBody Map<String,Object>b){return pages.duplicate(owner(p),id,b);}
    @GetMapping("/pages/{id}/revisions") public Object revisions(Principal p,@PathVariable String id){return pages.revisions(owner(p),id);}
    @GetMapping("/pages/{id}/revisions/{version}") public Object version(Principal p,@PathVariable String id,@PathVariable long version){return pages.revision(owner(p),id,version);}
    @PostMapping("/pages/{id}/restore") public Object restoreVersion(Principal p,@PathVariable String id,@RequestBody Map<String,Object>b){return pages.restoreRevision(owner(p),id,b);}
    @PostMapping("/trash/{id}/restore") public Object restoreTrash(Principal p,@PathVariable String id){return pages.restoreTrash(owner(p),id);}
    @GetMapping("/search") public Object search(Principal p,@RequestParam(defaultValue="")String q,
        @RequestParam(defaultValue="")String space,@RequestParam(defaultValue="all")String type,
        @RequestParam(defaultValue="")String tag,@RequestParam(defaultValue="")String modifiedAfter,
        @RequestParam(defaultValue="0")int offset){return pages.search(owner(p),q,space,type,tag,modifiedAfter,offset);}
}
