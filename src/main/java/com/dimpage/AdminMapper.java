package com.dimpage;

import java.util.*;
import org.apache.ibatis.annotations.*;

@Mapper
public interface AdminMapper {
    Map<String,Object> role(String owner);
    Map<String,Object> lockRole(String owner);
    Map<String,Object> lockUser(String owner);
    Map<String,Object> lockTarget(String owner);
    void pending(Map<String,Object> value);
    void activate(Map<String,Object> value);
    void counter(@Param("owner") String owner,@Param("counter") long counter);
    void failure(@Param("owner") String owner,@Param("failures") int failures,@Param("until") long until);
    void clearRecovery(String owner);
    void insertRecovery(@Param("owner") String owner,@Param("hash") String hash);
    int consumeRecovery(@Param("owner") String owner,@Param("hash") String hash,@Param("now") long now);
    int recoveryRemaining(String owner);
    void rotateRecovery(String owner);
    List<Map<String,Object>> users(@Param("query") String query,@Param("status") String status,@Param("after") String after);
    int changeStatus(@Param("target") String target,@Param("revision") long revision,@Param("status") String status);
    Map<String,Object> footprint();
    Map<String,Object> dayStats(@Param("start") java.sql.Timestamp start,@Param("end") java.sql.Timestamp end);
    Map<String,Object> metrics(@Param("now") long now);
    void audit(Map<String,Object> value);
    List<Map<String,Object>> audits(@Param("before") long before,@Param("id") String id,@Param("action") String action);
}
