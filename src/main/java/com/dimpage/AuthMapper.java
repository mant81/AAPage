package com.dimpage;

import java.util.*;
import org.apache.ibatis.annotations.*;

@Mapper
public interface AuthMapper {
    String lockUser(String owner);
    int findDevice(@Param("owner") String owner, @Param("hash") String hash);
    void insertDevice(@Param("owner") String owner, @Param("hash") String hash);
    void touchDevice(@Param("owner") String owner, @Param("hash") String hash);
    void insertToken(Map<String, Object> token);
    Map<String, Object> findToken(@Param("hash") String hash, @Param("purpose") String purpose);
    int consumeToken(String hash);
    void invalidateTokens(@Param("owner") String owner, @Param("purpose") String purpose);
    void verify(String owner);
    void password(@Param("owner") String owner, @Param("hash") String hash);
    void revokeSessions(String owner);
    void profile(@Param("owner") String owner, @Param("name") String name);
    void deactivate(String owner);
    void audit(@Param("id") String id, @Param("owner") String owner, @Param("action") String action);
    List<Map<String, Object>> events(String owner);
}
