package com.daytrace.application.service;

import com.daytrace.application.dto.CommentVO;
import com.daytrace.application.event.CommentCreatedEvent;
import com.daytrace.application.port.CommentQueryPort;
import com.daytrace.application.query.CommentListItem;
import com.daytrace.application.query.CommentSearchQuery;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Comment;
import com.daytrace.domain.model.Diary;
import com.daytrace.domain.model.DiaryStatus;
import com.daytrace.domain.repository.CommentRepository;
import com.daytrace.domain.repository.DiaryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 评论用例。
 *
 * <p>三条业务规则，顺序不能换：
 * <ol>
 *   <li><b>日记存在吗</b> —— 不存在直接 404，不泄露"这篇存在但你看不到"；</li>
 *   <li><b>能不能评论</b> —— 只有已发布且公开的日记可评论，私密/待审/下架都不行；</li>
 *   <li><b>删谁的评论</b> —— 评论人或日记作者本人可删，其余一律 403。</li>
 * </ol>
 *
 * <p>发表后发 {@link CommentCreatedEvent}，由通知监听器在事务提交后决定是否通知日记作者。
 * 「自己评自己」也会发事件，但监听器会跳过 —— 给自己发通知只会训练用户忽略通知中心。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CommentApplicationService {

    private final DiaryRepository diaryRepository;
    private final CommentRepository commentRepository;
    private final CommentQueryPort commentQueryPort;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 发表评论。
     *
     * <p>日记存在性与可评论性都在这里判定 —— 评论聚合根不依赖日记，保持领域边界清晰。
     */
    @Transactional(rollbackFor = Exception.class)
    public CommentVO create(LoginUser operator, Long diaryId, String content) {
        Diary diary = diaryRepository.findById(diaryId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DIARY_NOT_FOUND));
        if (diary.getStatus() != DiaryStatus.PUBLISHED || !diary.isPublicVisible()) {
            throw new BusinessException(ErrorCode.COMMENT_DIARY_NOT_COMMENTABLE,
                    "只能评论已公开且未收回的日记，当前状态为「" + diary.getStatus().getLabel() + "」");
        }

        Comment saved = commentRepository.save(Comment.create(diaryId, operator.id(), content));
        log.info("发表评论：commentId={}, diaryId={}, authorId={}",
                saved.getId(), diaryId, operator.id());

        eventPublisher.publishEvent(new CommentCreatedEvent(
                diaryId, diary.getAuthorId(), operator.id(), saved.getId(), saved.getContent()));
        return requireVO(saved.getId(), operator.id());
    }

    /** 某篇日记的评论列表：前台只看可见的，可删标记由读模型算好。 */
    @Transactional(readOnly = true)
    public PageResult<CommentVO> listByDiary(LoginUser operator, Long diaryId, int page, int size) {
        PageResult<CommentListItem> result = commentQueryPort.search(
                CommentSearchQuery.visibleOfDiary(diaryId, operator.id(), page, size));
        return map(result);
    }

    /**
     * 删除评论。
     *
     * <p>评论人或日记作者本人可删。日记作者能清理自己日记下的评论 —— 这是自己的地盘；
     * 但审核员/管理员不能仅凭角色删评论（那要走隐藏接口，留处置痕迹）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(LoginUser operator, Long commentId) {
        Comment comment = requireComment(commentId);
        boolean isCommentAuthor = comment.isWrittenBy(operator.id());
        boolean isDiaryOwner = isDiaryOwner(comment.getDiaryId(), operator.id());
        if (!isCommentAuthor && !isDiaryOwner) {
            throw new BusinessException(ErrorCode.COMMENT_NOT_OWNED);
        }
        commentRepository.deleteById(commentId);
        log.info("删除评论：commentId={}, operatorId={}", commentId, operator.id());
    }

    /** 隐藏违规评论（管理端）：状态流转由聚合根守护，隐藏是终态。 */
    @Transactional(rollbackFor = Exception.class)
    public CommentVO hide(LoginUser operator, Long commentId) {
        Comment comment = requireComment(commentId);
        Comment hidden = commentRepository.save(comment.hide(operator.id()));
        log.info("隐藏评论：commentId={}, operatorId={}", commentId, operator.id());
        return requireVO(hidden.getId(), operator.id());
    }

    /** 管理端列表：可看被隐藏的评论，可按日记/状态筛选。 */
    @Transactional(readOnly = true)
    public PageResult<CommentVO> listForManage(LoginUser operator, Long diaryId, String status,
                                               int page, int size) {
        PageResult<CommentListItem> result = commentQueryPort.search(
                CommentSearchQuery.manage(page, size, diaryId, status, operator.id()));
        return map(result);
    }

    private boolean isDiaryOwner(Long diaryId, Long userId) {
        return diaryRepository.findById(diaryId)
                .map(diary -> diary.isOwnedBy(userId))
                .orElse(false);
    }

    private Comment requireComment(Long commentId) {
        return commentRepository.findById(commentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.COMMENT_NOT_FOUND));
    }

    private CommentVO requireVO(Long commentId, Long viewerId) {
        return commentQueryPort.findById(commentId, viewerId)
                .map(CommentVO::of)
                .orElseThrow(() -> new BusinessException(ErrorCode.COMMENT_NOT_FOUND));
    }

    private static PageResult<CommentVO> map(PageResult<CommentListItem> result) {
        return PageResult.of(result.records().stream().map(CommentVO::of).toList(),
                result.total(), result.page(), result.size());
    }
}
