package com.daytrace.infrastructure.notification;

import com.daytrace.application.dto.NotificationVO;
import com.daytrace.application.event.CommentCreatedEvent;
import com.daytrace.application.event.DiaryStatusChangedEvent;
import com.daytrace.application.event.ReportHandledEvent;
import com.daytrace.application.port.NotificationPusher;
import com.daytrace.domain.model.DiaryStatus;
import com.daytrace.domain.model.Notification;
import com.daytrace.domain.model.NotificationType;
import com.daytrace.domain.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Objects;

/**
 * 站内通知监听器：把"业务已经发生的事"翻译成"给谁发一条什么通知"。
 *
 * <p>它是整个通知模块唯一的写入口，也是唯一同时知道日记/举报两个模块事件的地方。
 * 业务模块（{@code DiaryAuditService}、{@code ReportHandleService}）只发事件，
 * 不知道通知表的存在 —— 这正是当初埋事件的理由。
 *
 * <p>四个刻意的选择：
 *
 * <p><b>1. {@code AFTER_COMMIT} 而不是即时。</b>审核通过的事件在事务内发出，
 * 若此刻就写通知，事务后面回滚了，作者会收到"已通过"但日记其实还在待审。
 *
 * <p><b>2. {@code REQUIRES_NEW}。</b>{@code AFTER_COMMIT} 之后原事务已经结束，
 * 监听器里的写操作必须自己开一个事务，否则每条 insert 单独自动提交，
 * 一次批量审核会打出 N 次提交。
 *
 * <p><b>3. 先落库，再推送。</b>推送放在 {@code save} 之后，且用落库返回的对象
 * （带主键）去推 —— 前端收到推送后可能立刻点进详情，那一刻通知必须已经在库里，
 * 否则拉列表会差一条。顺序反过来的话，网络够快就能稳定复现这个竞态。
 *
 * <p><b>4. 异常只记日志，不往外抛。</b>通知是业务的副产品，它失败不该让
 * "审核已经成功"这件事变成前端看到的 500。丢一条通知是可接受的降级，
 * 丢一条审核结论不是。推送失败同理，且推送本身就是可丢的。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationEventListener {

    private final NotificationRepository notificationRepository;
    private final NotificationPusher notificationPusher;

    /**
     * 日记状态变更 → 通知作者。
     *
     * <p>只在"对作者有信息量"的三种终态下发：通过、驳回、下架。
     * 提交审核（DRAFT → PENDING）和撤回（PENDING → DRAFT）是作者自己点的，
     * 给自己发通知只会训练用户忽略通知中心。
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onDiaryStatusChanged(DiaryStatusChangedEvent event) {
        try {
            NotificationType type = resolveDiaryType(event.toStatus());
            if (type == null || event.authorId() == null) {
                return;
            }
            // 审核员审到自己的稿子、或作者自己触发流转，都不必通知自己
            if (Objects.equals(event.authorId(), event.operatorId())) {
                return;
            }
            String title = switch (type) {
                case DIARY_APPROVED -> "你的日记已通过审核";
                case DIARY_REJECTED -> "你的日记未通过审核";
                case DIARY_TAKEN_DOWN -> "你的日记已被下架";
                default -> "你的日记状态有更新";
            };
            String content = buildDiaryContent(type, event.remark());
            Notification saved = notificationRepository.save(Notification.create(
                    event.authorId(), type, title, content,
                    "/diaries/" + event.diaryId(), "DIARY", event.diaryId()));
            pushQuietly(event.authorId(), saved);
        } catch (RuntimeException e) {
            log.warn("生成日记状态通知失败：diaryId={}, toStatus={}", event.diaryId(), event.toStatus(), e);
        }
    }

    /**
     * 举报处理完成 → 通知举报人。
     *
     * <p>举报人未必是被举报日记的作者，所以这条通知只有"结论"没有"内容是否下架"的细节时，
     * 要在正文里补一句 —— 否则举报人看到"成立"却不知道平台到底做了什么。
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onReportHandled(ReportHandledEvent event) {
        try {
            if (event.reporterId() == null || event.status() == null) {
                return;
            }
            boolean accepted = "ACCEPTED".equalsIgnoreCase(event.status());
            NotificationType type = accepted ? NotificationType.REPORT_ACCEPTED : NotificationType.REPORT_REJECTED;
            String title = accepted ? "你的举报已成立" : "你的举报未成立";
            StringBuilder content = new StringBuilder();
            if (event.remark() != null && !event.remark().isBlank()) {
                content.append("处理说明：").append(event.remark());
            }
            if (accepted && event.diaryTookDown()) {
                content.append(content.isEmpty() ? "" : "；").append("相关内容已下架");
            }
            Notification saved = notificationRepository.save(Notification.create(
                    event.reporterId(), type, title, content.isEmpty() ? null : content.toString(),
                    "/diaries/" + event.diaryId(), "REPORT", event.reportId()));
            pushQuietly(event.reporterId(), saved);
        } catch (RuntimeException e) {
            log.warn("生成举报处理通知失败：reportId={}, status={}", event.reportId(), event.status(), e);
        }
    }

    /**
     * 日记收到新评论 → 通知作者。
     *
     * <p>同样在事务提交后才发：评论写库失败就不该有"有人评论了你"的假通知。
     * 自己评自己的跳过 —— 没必要给自己发通知。评论正文截断成摘要，
     * 具体的完整内容作者点进评论区就能看到。
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onCommentCreated(CommentCreatedEvent event) {
        try {
            if (event.diaryAuthorId() == null) {
                return;
            }
            if (Objects.equals(event.diaryAuthorId(), event.commentAuthorId())) {
                return;
            }
            String content = buildCommentSummary(event.content());
            Notification saved = notificationRepository.save(Notification.create(
                    event.diaryAuthorId(), NotificationType.COMMENT_RECEIVED,
                    "你的日记收到一条新评论", content,
                    "/diaries/" + event.diaryId(), "COMMENT", event.commentId()));
            pushQuietly(event.diaryAuthorId(), saved);
        } catch (RuntimeException e) {
            log.warn("生成评论通知失败：commentId={}, diaryId={}", event.commentId(), event.diaryId(), e);
        }
    }

    /** 评论正文取前 60 字做通知摘要，太长会撑爆 notification.content 列。 */
    private static String buildCommentSummary(String content) {
        if (content == null || content.isBlank()) {
            return null;
        }
        String trimmed = content.trim();
        return trimmed.length() <= 60 ? trimmed : trimmed.substring(0, 60) + "…";
    }

    /**
     * 推送是"已经落库之后的额外动作"，它自己出任何问题都不能影响上面两件事：
     * 通知已经在库里了，用户下次进站照样能看到。
     */
    private void pushQuietly(Long userId, Notification saved) {
        if (saved == null) {
            return;
        }
        try {
            notificationPusher.push(userId, NotificationVO.of(saved));
        } catch (RuntimeException e) {
            log.warn("通知推送失败（已落库，不影响数据一致性）：userId={}", userId, e);
        }
    }

    private static NotificationType resolveDiaryType(DiaryStatus toStatus) {
        if (toStatus == null) {
            return null;
        }
        return switch (toStatus) {
            case PUBLISHED -> NotificationType.DIARY_APPROVED;
            case REJECTED -> NotificationType.DIARY_REJECTED;
            case TAKEN_DOWN -> NotificationType.DIARY_TAKEN_DOWN;
            default -> null;
        };
    }

    /**
     * 通过时审核意见可有可无（很多审核员不写），驳回和下架的 remark 在服务层就是必填的，
     * 但这里仍不假设一定非空 —— 通知层的职责是"如实转述"，不是校验别人的业务规则。
     */
    private static String buildDiaryContent(NotificationType type, String remark) {
        boolean hasRemark = remark != null && !remark.isBlank();
        return switch (type) {
            case DIARY_APPROVED -> hasRemark ? "审核意见：" + remark : "内容符合公开规范，已进入社区";
            case DIARY_REJECTED -> hasRemark ? "审核意见：" + remark : "内容不符合公开规范，请修改后重新提交";
            case DIARY_TAKEN_DOWN -> hasRemark ? "处理说明：" + remark : "内容已按平台规范下架";
            default -> remark;
        };
    }
}
