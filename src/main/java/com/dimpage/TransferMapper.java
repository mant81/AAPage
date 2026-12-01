package com.dimpage;

import java.util.*;
import org.apache.ibatis.annotations.*;

@Mapper
public interface TransferMapper {
    void insert(Map<String,Object> row);
    Map<String,Object> lock(@Param("owner") String owner,@Param("id") String id);
    void finish(@Param("owner") String owner,@Param("id") String id,@Param("state") String state,@Param("receipt") String receipt);
    List<Map<String,Object>> history(String owner);
    void expire(long now);
    void prune(long before);
}
