package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.daytrace.domain.model.Notification;
import com.daytrace.domain.model.NotificationType;
import com.daytrace.domain.repository.NotificationRepository;
import com.daytrace.infrastructure.persistence.mapper.NotificationMapper;
import com.daytrace.infrastructure.persistence.po.NotificationPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 站内通知仓储的 MyBatis-Plus 实现。
 *
 * <p>两个实现细节值得单独说明：
 *
 * <p><b>1. 标已读不能靠影响行数判断归属。</b>MySQL 在"值本来就等于目标值"时
 * 可能返回 0 行受影响（JDBC 驱动对 {@code useAffectedRows} 的处理），
 * 于是"重复点一下已读"会被误判成"通知不存在"，接口回 404。
 * 所以这里先查一次归属，再无条件更新 —— 两次 SQL 换一个确定的行为。
 *
 * <p><b>2. 排序带 {@code id} 兜底。</b>同一秒插入的多条通知（一次审核批处理）
 * {@code created_at} 完全相同，只按时间排会得到不稳定的顺序，翻页时同一条可能
 * 出现两次、另一条消失。
 */
@Repository
@RequiredArgsConstructor
public class NotificationRepositoryImpl implements NotificationRepository {

    private final NotificationMapper notificationMapper;

    @Override
    public Notification save(Notification notification) {
        NotificationPO po = new NotificationPO();
        po.setUserId(notification.getUserId());
        po.setType(notification.getType().name());
        po.setTitle(notification.getTitle());
        po.setContent(notification.getContent());
        po.setLink(notification.getLink());
        po.setBizType(notification.getBizType());
        po.setBizId(notification.getBizId());
        po.setReadFlag(notification.isRead() ? 1 : 0);
        // 显式给时间，而不是依赖列默认值：insert 之后 PO 里拿不到库生成的默认值，
        // 若再 selectById 一次只为了拿 created_at，等于每条通知多一次往返
        po.setCreatedAt(LocalDateTime.now());
        notificationMapper.insert(po);
        return toDomain(po);
    }

    @Override
    public List<Notification> findPage(Long userId, boolean unreadOnly, int page, int size) {
        Page<NotificationPO> query = new Page<>(Math.max(page, 1), Math.max(size, 1));
        return notificationMapper.selectPage(query, Wrappers.<NotificationPO>lambdaQuery()
                        .eq(NotificationPO::getUserId, userId)
                        .eq(unreadOnly, NotificationPO::getReadFlag, 0)
                        .orderByDesc(NotificationPO::getCreatedAt)
                        .orderByDesc(NotificationPO::getId))
                .getRecords().stream()
                .map(NotificationRepositoryImpl::toDomain)
                .toList();
    }

    @Override
    public long count(Long userId, boolean unreadOnly) {
        Long total = notificationMapper.selectCount(Wrappers.<NotificationPO>lambdaQuery()
                .eq(NotificationPO::getUserId, userId)
                .eq(unreadOnly, NotificationPO::getReadFlag, 0));
        return total == null ? 0L : total;
    }

    @Override
    public long countUnread(Long userId) {
        return count(userId, true);
    }

    @Override
    public int markRead(Long id, Long userId) {
        if (id == null || userId == null) {
            return 0;
        }
        Long owned = notificationMapper.selectCount(Wrappers.<NotificationPO>lambdaQuery()
                .eq(NotificationPO::getId, id)
                .eq(NotificationPO::getUserId, userId));
        if (owned == null || owned == 0) {
            return 0;
        }
        notificationMapper.update(null, Wrappers.<NotificationPO>lambdaUpdate()
                .eq(NotificationPO::getId, id)
                .set(NotificationPO::getReadFlag, 1));
        return 1;
    }

    @Override
    public int markAllRead(Long userId) {
        if (userId == null) {
            return 0;
        }
        long unread = countUnread(userId);
        if (unread == 0) {
            return 0;
        }
        notificationMapper.update(null, Wrappers.<NotificationPO>lambdaUpdate()
                .eq(NotificationPO::getUserId, userId)
                .eq(NotificationPO::getReadFlag, 0)
                .set(NotificationPO::getReadFlag, 1));
        return (int) unread;
    }

    private static Notification toDomain(NotificationPO po) {
        return Notification.restore(
                po.getId(),
                po.getUserId(),
                NotificationType.of(po.getType()),
                po.getTitle(),
                po.getContent(),
                po.getLink(),
                po.getBizType(),
                po.getBizId(),
                Integer.valueOf(1).equals(po.getReadFlag()),
                po.getCreatedAt());
    }
}
