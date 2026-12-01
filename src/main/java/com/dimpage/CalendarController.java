package com.dimpage;
import java.security.Principal;
import java.util.*;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api")
public class CalendarController {
    private final CalendarService calendar;private final WorkspaceMapper users;
    public CalendarController(CalendarService calendar,WorkspaceMapper users){this.calendar=calendar;this.users=users;}
    private String owner(Principal p){return users.findUser(p.getName()).get("id").toString();}
    @GetMapping("/calendar") public Object range(Principal p,@RequestParam String from,@RequestParam String to,@RequestParam(defaultValue="Asia/Seoul")String timezone){return calendar.calendar(owner(p),from,to,timezone);}
    @GetMapping("/events") public Object events(Principal p){return calendar.initialize(owner(p)).getOrDefault("events",List.of());}
    @PostMapping("/events") public Object create(Principal p,@RequestBody Map<String,Object> b){return calendar.create(owner(p),b);}
    @GetMapping("/events/{id}") public Object read(Principal p,@PathVariable String id){return calendar.read(owner(p),id);}
    @PatchMapping("/events/{id}") public Object patch(Principal p,@PathVariable String id,@RequestBody Map<String,Object>b){return calendar.patch(owner(p),id,b);}
    @DeleteMapping("/events/{id}") public Object delete(Principal p,@PathVariable String id,@RequestBody Map<String,Object>b){calendar.delete(owner(p),id,b);return Map.of("status","deleted");}
    @GetMapping("/notifications") public Object notes(Principal p){return calendar.notifications(owner(p));}
    @PostMapping("/notifications/read-all") public Object readAll(Principal p){calendar.readAll(owner(p));return Map.of("status","read");}
    @PostMapping("/notifications/{id}/read") public Object mark(Principal p,@PathVariable String id){calendar.readNotification(owner(p),id);return Map.of("status","read");}
    @PostMapping("/notifications/{id}/snooze") public Object snooze(Principal p,@PathVariable String id,@RequestBody Map<String,Object>b){return calendar.snooze(owner(p),id,b);}
    @PostMapping("/notifications/activity") public Object activity(Principal p,@RequestBody Map<String,Object>b){return calendar.activity(owner(p),b);}
    @PostMapping("/reminders/{id}/retry") public Object retry(Principal p,@PathVariable String id){return calendar.retry(owner(p),id);}
    @GetMapping("/reminders") public Object jobs(Principal p){return calendar.jobs(owner(p));}
}
