package com.hotel.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hotel.system.entity.CleanTask;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Set;
import java.time.LocalDateTime;
import com.hotel.system.vo.CleanTaskVO;

@Mapper
public interface CleanTaskMapper extends BaseMapper<CleanTask> {
    List<Long> roomIds(@Param("id") Long id);

    CleanTask lockTask(@Param("id") Long id);

    int assign(@Param("to") Long to,
               @Param("now") LocalDateTime now,
               @Param("id") Long id,
               @Param("version") Long version,
               @Param("status") int status,
               @Param("from") Long from);

    int accept(@Param("now") LocalDateTime now,
               @Param("id") Long id,
               @Param("version") Long version,
               @Param("owner") Long owner);

    int reportError(@Param("reason") String reason,
                    @Param("id") Long id,
                    @Param("version") Long version,
                    @Param("owner") Long owner);

    int finish(@Param("now") LocalDateTime now,
               @Param("id") Long id,
               @Param("version") Long version,
               @Param("owner") Long owner);

    List<CleanTaskVO> details(@Param("ids") Set<Long> ids);
}
