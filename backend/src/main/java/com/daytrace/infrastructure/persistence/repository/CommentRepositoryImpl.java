package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.daytrace.domain.model.Comment;
import com.daytrace.domain.model.CommentStatus;
import com.daytrace.domain.repository.CommentRepository;
import com.daytrace.infrastructure.persistence.mapper.CommentMapper;
import com.daytrace.infrastructure.persistence.po.CommentPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 评论仓储的 MyBatis-Plus 实现。
 *
 * <p>转换只做状态字符串与枚举的互转，不做业务判断 —— 与 {@code ReportRepositoryImpl} 同一原则。
 */
@Repository
@RequiredArgsConstructor
public class CommentRepositoryImpl implements CommentRepository {

    private final CommentMapper commentMapper;

    @Override
    public Optional<Comment> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(commentMapper.selectById(id)).map(CommentRepositoryImpl::toDomain);
    }

    @Override
    public Comment save(Comment comment) {
        return comment.getId() == null ? insert(comment) : update(comment);
    }

    private Comment insert(Comment comment) {
        CommentPO po = new CommentPO();
        po.setDiaryId(comment.getDiaryId());
        po.setAuthorId(comment.getAuthorId());
        po.setContent(comment.getContent());
        po.setStatus(comment.getStatus().name());
        commentMapper.insert(po);
        return toDomain(po);
    }

    /**
     * 更新用显式 set：hiddenBy / hiddenAt 在发表时是 null，
     * 用 updateById 会因为跳过 null 而写不进隐藏信息。
     */
    private Comment update(Comment comment) {
        commentMapper.update(null, Wrappers.<CommentPO>lambdaUpdate()
                .eq(CommentPO::getId, comment.getId())
                .set(CommentPO::getStatus, comment.getStatus().name())
                .set(CommentPO::getHiddenBy, comment.getHiddenBy())
                .set(CommentPO::getHiddenAt, comment.getHiddenAt()));
        return comment;
    }

    @Override
    public void deleteById(Long id) {
        // @TableLogic 会把 deleteById 转成逻辑删除 UPDATE，库里留痕
        commentMapper.deleteById(id);
    }

    private static Comment toDomain(CommentPO po) {
        return Comment.restore(
                po.getId(),
                po.getDiaryId(),
                po.getAuthorId(),
                po.getContent(),
                CommentStatus.of(po.getStatus()),
                po.getHiddenBy(),
                po.getHiddenAt(),
                po.getCreatedAt(),
                po.getUpdatedAt());
    }
}
