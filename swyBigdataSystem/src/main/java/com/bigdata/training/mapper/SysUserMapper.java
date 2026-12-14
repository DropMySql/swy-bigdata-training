package com.bigdata.training.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bigdata.training.entity.SysUser;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface SysUserMapper extends BaseMapper<SysUser> {

    @Select("SELECT * FROM sys_user WHERE username = #{username} AND deleted = 0 LIMIT 1")
    SysUser selectByUsername(@Param("username") String username);

    @Select("SELECT COUNT(*) FROM sys_user u JOIN sys_user_role ur ON ur.user_id = u.id " +
            "JOIN sys_role r ON r.id = ur.role_id " +
            "WHERE u.id = #{userId} AND u.deleted = 0 AND r.deleted = 0 AND r.role_code = #{roleCode}")
    int countByRole(@Param("userId") Long userId, @Param("roleCode") String roleCode);
}
