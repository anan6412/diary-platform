package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.SysUserPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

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

    /** 统计仍可登录的管理员数量，用于"不能把最后一个管理员禁用/降权"的前置判断。 */
    @Select("""
            SELECT COUNT(DISTINCT u.id)
            FROM sys_user u
            JOIN sys_user_role ur ON ur.user_id = u.id
            JOIN sys_role r ON r.id = ur.role_id
            WHERE r.code = #{roleCode}
              AND u.deleted = 0
              AND u.status = 1
              AND (u.locked_until IS NULL OR u.locked_until < NOW())
              AND u.id <> #{excludeUserId}
            """)
    long countUsableAdmins(@Param("roleCode") String roleCode, @Param("excludeUserId") Long excludeUserId);

    /**
     * 批量把令牌版本 +1。
     *
     * <p>用一条 UPDATE 而不是先查再逐条 update：一次角色权限调整可能牵连几十上百个用户，
     * 逐条更新既慢又会让"部分成功"的中间态暴露在并发请求下。
     */
    @Update("""
            <script>
            UPDATE sys_user SET token_version = token_version + 1
            WHERE id IN
            <foreach collection="userIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    int bumpTokenVersionByUserIds(@Param("userIds") List<Long> userIds);
}
