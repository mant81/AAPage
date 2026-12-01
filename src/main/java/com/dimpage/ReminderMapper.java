package com.dimpage;
import java.util.*;
import org.apache.ibatis.annotations.*;
@Mapper
public interface ReminderMapper {
    int activeOwner(String owner);
    List<String> owners();
    List<Map<String,Object>> jobs(String owner);
    Map<String,Object> job(@Param("owner")String owner,@Param("id")String id);
    Map<String,Object> lockJob(@Param("owner")String owner,@Param("id")String id);
    void insertJob(Map<String,Object> value);
    void updateJob(Map<String,Object> value);
    List<Map<String,Object>> due(long now);
    List<Map<String,Object>> notifications(String owner);
    Map<String,Object> notification(@Param("owner")String owner,@Param("id")String id);
    void insertNotification(Map<String,Object> value);
    int read(@Param("owner")String owner,@Param("id")String id,@Param("now")long now);
    void readAll(@Param("owner")String owner,@Param("now")long now);
    void removeUnread(@Param("owner")String owner,@Param("id")String id);
}
