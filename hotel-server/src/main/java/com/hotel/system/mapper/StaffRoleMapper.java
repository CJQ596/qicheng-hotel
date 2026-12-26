package com.hotel.system.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface StaffRoleMapper {
    List<String> lockRole(@Param("id") long id);

    int staffGrants(@Param("id") long id,
                    @Param("key") String key);

    List<Long> lockMemberships(@Param("uid") long uid);

    List<Long> lockStaffPermission(@Param("id") long id);

    int grant(@Param("uid") long uid,
              @Param("role") long role);

    int revoke(@Param("uid") long uid,
               @Param("role") long role);
}
