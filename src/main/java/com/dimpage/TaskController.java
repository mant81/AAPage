package com.dimpage;

import java.security.Principal;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {
    private final TaskService tasks;private final WorkspaceMapper users;
    public TaskController(TaskService tasks,WorkspaceMapper users){this.tasks=tasks;this.users=users;}
    private String owner(Principal p){return users.findUser(p.getName()).get("id").toString();}
    @GetMapping public Object list(Principal p){return tasks.list(owner(p));}
    @GetMapping("/{id}") public Object read(Principal p,@PathVariable String id){return tasks.read(owner(p),id);}
    @PostMapping public Object create(Principal p,@RequestBody Map<String,Object> body){return tasks.create(owner(p),body);}
    @PatchMapping("/{id}") public Object patch(Principal p,@PathVariable String id,@RequestBody Map<String,Object> body){return tasks.patch(owner(p),id,body);}
    @DeleteMapping("/{id}") public Map<String,String> delete(Principal p,@PathVariable String id,@RequestBody Map<String,Object> body){tasks.delete(owner(p),id,PageContent.revision(body.get("revision")));return Map.of("status","deleted");}
}
