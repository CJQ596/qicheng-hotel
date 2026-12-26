package com.hotel.system.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Map;
import java.util.List;
import java.time.LocalDate;

@Mapper
public interface OperationsMapper {
    Map<String, Object> overview(@Param("arrival") LocalDate arrival,
                                 @Param("departure") LocalDate departure,
                                 @Param("start") LocalDate start,
                                 @Param("end") LocalDate end);

    List<Map<String, Object>> trend(@Param("start") LocalDate start,
                                    @Param("end") LocalDate end);

    List<Map<String, Object>> typeOptions();

    List<Map<String, Object>> rooms();

    List<Map<String, Object>> dispatchRooms();

    List<Map<String, Object>> members();

    List<Map<String, Object>> accounts(@Param("search") String search);
}
