package com.dimpage;

import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface WorkspaceMapper {
    Map<String, Object> findUser(String email);
    void insertUser(Map<String, Object> user);
    void createWorkspace(@Param("owner") String owner, @Param("payload") String payload);
    Map<String, Object> load(String owner);
    int save(@Param("owner") String owner, @Param("revision") long revision, @Param("payload") String payload);
}
