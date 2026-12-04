package com.daytrace.application.event;

import com.daytrace.domain.model.DiaryAction;
import com.daytrace.domain.model.DiaryStatus;

/**
 * 日记状态变更事件。
 *
 * <p>审核结果需要通知作者（"你的日记通过了"），但通知方式可能变（站内信、WebSocket、邮件），
 * 而日记模块不该知道这些。所以这里只发一个事件，谁关心谁订阅。
 *
 * <p>发布时机在事务内，订阅方若要做"提交后才发消息"的动作，用
 * {@code @TransactionalEventListener(phase = AFTER_COMMIT)} —— 否则事务回滚了消息却已经发出去，
 * 用户会收到一条"审核通过"但日记其实还是待审核。
 */
public record DiaryStatusChangedEvent(
        Long diaryId,
        Long authorId,
        DiaryStatus fromStatus,
        DiaryStatus toStatus,
        DiaryAction action,
        Long operatorId,
        String remark
) {
}
