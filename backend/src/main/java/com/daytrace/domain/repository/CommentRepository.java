package com.daytrace.domain.repository;

import com.daytrace.domain.model.Comment;

import java.util.Optional;

/**
 * 评论的写侧仓储。
 *
 * <p>列表查询走应用层读模型端口（{@code CommentQueryPort}）：评论列表要带评论人昵称与头像，
 * 那是另一张表的事，没必要先把评论还原成聚合再逐条补名字。
 */
public interface CommentRepository {

    Optional<Comment> findById(Long id);

    /** 新建或更新，返回带主键的聚合。 */
    Comment save(Comment comment);

    /** 物理删除单条评论（评论用软删除由 MyBatis-Plus @TableLogic 处理，这里执行逻辑删除）。 */
    void deleteById(Long id);
}
