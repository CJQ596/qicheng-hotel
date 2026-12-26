package com.hotel.system.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

@Mapper
public interface CleanerAuditMapper {
    int staff(@Param("title") String title,
              @Param("method") String method,
              @Param("id") long id,
              @Param("target") long target,
              @Param("version") long version,
              @Param("now") LocalDateTime now,
              @Param("actor") Long actor);

    int dispatch(@Param("title") String title,
                 @Param("method") String method,
                 @Param("task") long task,
                 @Param("from") Long from,
                 @Param("to") Long to,
                 @Param("status") int status,
                 @Param("version") long version,
                 @Param("previous") Long previous,
                 @Param("now") LocalDateTime now,
                 @Param("actor") Long actor);
}
