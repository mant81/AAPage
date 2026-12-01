package com.dimpage;

import java.util.*;
import org.apache.ibatis.annotations.*;

@Mapper
public interface PageMapper {
    Map<String,Object> lockWorkspace(String owner);
    void writeMetadata(@Param("owner") String owner,@Param("revision") long revision,@Param("payload") String payload);
    void cutover(@Param("owner") String owner,@Param("payload") String payload);
    List<Map<String,Object>> spaces(String owner);
    Map<String,Object> space(@Param("owner") String owner,@Param("id") String id);
    void insertSpace(Map<String,Object> value);
    int updateSpace(Map<String,Object> value);
    List<Map<String,Object>> pages(String owner);
    Map<String,Object> page(@Param("owner") String owner,@Param("id") String id);
    void insertPage(Map<String,Object> value);
    int updatePage(Map<String,Object> value);
    void detach(@Param("owner") String owner,@Param("id") String id);
    void history(Map<String,Object> value);
    List<Map<String,Object>> revisions(@Param("owner") String owner,@Param("id") String id);
    Map<String,Object> revision(@Param("owner") String owner,@Param("id") String id,@Param("revision") long revision);
    void deleteShares(@Param("owner") String owner,@Param("id") String id);
    void deleteTags(@Param("owner") String owner,@Param("id") String id);
    void insertTag(@Param("owner") String owner,@Param("id") String id,@Param("tag") String tag);
    void deleteVisit(@Param("owner") String owner,@Param("id") String id);
    void insertVisit(@Param("owner") String owner,@Param("id") String id);
    List<String> recent(String owner);
    List<Map<String,Object>> search(@Param("owner") String owner,@Param("pattern") String pattern,
        @Param("space") String space,@Param("tag") String tag,@Param("after") java.sql.Timestamp after);
}
