package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.SysUserPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 用户表 Mapper。
 *
 * <p>两个 {@code countByXxxIgnoreDeleted} 刻意绕开 MyBatis-Plus 的逻辑删除拼接：
 * 唯一索引不区分 {@code deleted}，被逻辑删除的账号仍然占着用户名，
 * 若按 {@code deleted = 0} 判断"不重复"，插入时就会撞 {@code DuplicateKeyException}。
 */
@Mapper
public interface SysUserMapper extends BaseMapper<SysUserPO> {

    @Select("SELECT COUNT(1) FROM sys_user WHERE username = #{username}")
    long countByUsernameIgnoreDeleted(@Param("username") String username);

    @Select("SELECT COUNT(1) FROM sys_user WHERE email = #{email}")
    long countByEmailIgnoreDeleted(@Param("email") String email);
}
