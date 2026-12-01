package com.dimpage;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
public class HealthController {
    private final JdbcTemplate db;public HealthController(JdbcTemplate db){this.db=db;}
    @GetMapping("/health/live") public Map<String,String> live(){return Map.of("status","UP");}
    @GetMapping("/health/ready") public ResponseEntity<Map<String,String>> ready(){
        try{if(!Integer.valueOf(1).equals(db.queryForObject("SELECT 1",Integer.class)))throw new IllegalStateException();return ResponseEntity.ok().header("Cache-Control","no-store").body(Map.of("status","UP"));}
        catch(RuntimeException exception){return ResponseEntity.status(503).header("Cache-Control","no-store").body(Map.of("status","DOWN"));}
    }
}
