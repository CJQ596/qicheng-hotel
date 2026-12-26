package com.hotel.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hotel.system.entity.Cleaner;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Map;
import java.util.List;
import java.util.Set;
import java.time.LocalDate;

@Mapper
public interface CleanerMapper extends BaseMapper<Cleaner> {
    List<Map<String, Object>> options();

    long eligibleCount(@Param("id") Long id);

    List<Long> lockUser(@Param("id") Long id);

    List<Long> lockProfile(@Param("id") Long id);

    List<Long> exclusiveRoleIds(@Param("role") String role,
                                @Param("permission") String permission);

    Set<String> management(@Param("id") Long id,
                           @Param("staff") String staff,
                           @Param("dispatch") String dispatch);

    List<Map<String, Object>> lookup(@Param("phone") String phone);

    long countFiltered(@Param("status") Integer status,
                       @Param("name") String name,
                       @Param("phone") String phone,
                       @Param("number") String number);

    List<Map<String, Object>> profiles(@Param("status") Integer status,
                                       @Param("name") String name,
                                       @Param("phone") String phone,
                                       @Param("number") String number,
                                       @Param("size") int size,
                                       @Param("offset") long offset);

    List<Map<String, Object>> counts(@Param("users") Set<Long> users);

    List<Map<String, Object>> detail(@Param("id") long id);

    long countEvents(@Param("id") long id);

    List<Map<String, Object>> history(@Param("id") long id,
                                      @Param("size") int size,
                                      @Param("offset") long offset);

    int hire(@Param("uid") long uid,
             @Param("number") String number,
             @Param("name") String name,
             @Param("remark") String remark,
             @Param("date") LocalDate date);

    long staffId(@Param("uid") long uid);

    List<Long> owners(@Param("id") long id);

    List<Long> lockCurrent(@Param("id") long id,
                           @Param("uid") long uid,
                           @Param("status") int status,
                           @Param("version") long version);

    int edit(@Param("name") String name,
             @Param("remark") String remark,
             @Param("id") long id,
             @Param("version") long version);

    List<Integer> lockPending(@Param("uid") long uid);

    List<Long> activeAccount(@Param("uid") long uid);

    int rehire(@Param("date") LocalDate date,
               @Param("id") long id,
               @Param("version") long version);

    int leave(@Param("date") LocalDate date,
              @Param("id") long id,
              @Param("version") long version);
}
