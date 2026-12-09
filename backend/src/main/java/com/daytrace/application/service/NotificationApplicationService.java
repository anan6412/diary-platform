package com.daytrace.application.service;

import com.daytrace.application.dto.NotificationVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 站内通知用例。
 *
 * <p>写入口只有监听器（{@code NotificationEventListener}），用户侧只有读与标已读 ——
 * 通知不能由前端提交，也不能改内容，这是它区别于其他业务模块的地方。
 *
 * <p>所有方法都以 {@link LoginUser} 的 id 作为查询条件，不接受从参数传 userId，
 * 从签名上就堵死"传别人的 id 查别人的通知"。
 */
@Service
@RequiredArgsConstructor
public class NotificationApplicationService {

    private final NotificationRepository notificationRepository;

    /**
     * 我的通知，分页。
     *
     * @param unreadOnly 只返回未读；{@code null} 视为全部，便于前端用同一个接口做"全部/未读"两个页签
     */
    @Transactional(readOnly = true)
    public PageResult<NotificationVO> listMine(LoginUser operator, int page, int size, Boolean unreadOnly) {
        boolean onlyUnread = Boolean.TRUE.equals(unreadOnly);
        long total = notificationRepository.count(operator.id(), onlyUnread);
        if (total == 0) {
            return PageResult.empty(page, size);
        }
        List<NotificationVO> records = notificationRepository
                .findPage(operator.id(), onlyUnread, page, size).stream()
                .map(NotificationVO::of)
                .toList();
        return PageResult.of(records, total, page, size);
    }

    /** 未读数，供顶部红点角标轮询。 */
    @Transactional(readOnly = true)
    public long unreadCount(LoginUser operator) {
        return notificationRepository.countUnread(operator.id());
    }

    /**
     * 标记单条已读。
     *
     * <p>别人的通知与不存在的通知返回同一个错误码：否则拿 ID 递增试探，
     * 就能数出"平台上今天产生了多少条通知"。
     */
    @Transactional
    public void markRead(LoginUser operator, Long id) {
        if (notificationRepository.markRead(id, operator.id()) == 0) {
            throw new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND);
        }
    }

    /**
     * 全部标已读。
     *
     * @return 实际标记的条数；0 表示本来就没有未读，属于正常情况而非错误
     */
    @Transactional
    public int markAllRead(LoginUser operator) {
        return notificationRepository.markAllRead(operator.id());
    }
}
