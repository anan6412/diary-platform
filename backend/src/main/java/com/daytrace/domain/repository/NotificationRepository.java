package com.daytrace.domain.repository;

import com.daytrace.domain.model.Notification;

import java.util.List;

/**
 * 站内通知仓储。
 *
 * <p>删与改的语义只有两种：单个标已读、全部标已读。没有"删除通知"接口 ——
 * 用户能删掉的东西，平台就说不出"我们已经通知过你了"，纠纷时没有凭据。
 *
 * <p>所有读方法都以 {@code userId} 为第一个参数：通知是严格按人隔离的数据，
 * 仓储层直接用参数强制带上，避免调用方忘记加 {@code where user_id = ?}。
 */
public interface NotificationRepository {

    /** 新建，返回带主键的领域对象。 */
    Notification save(Notification notification);

    /**
     * 我的通知分页，按创建时间倒序。
     *
     * @param userId     接收者
     * @param unreadOnly true 只返回未读
     * @param page       页码，从 1 开始
     * @param size       每页条数
     */
    List<Notification> findPage(Long userId, boolean unreadOnly, int page, int size);

    /** 符合条件的总数，用于分页。 */
    long count(Long userId, boolean unreadOnly);

    /** 未读数，用于红点角标。 */
    long countUnread(Long userId);

    /**
     * 把一条通知标为已读。
     *
     * @return 实际影响行数。0 表示这条通知不存在、或不属于该用户 ——
     * 两种情况对外统一回"通知不存在"，不让人通过状态码探测别人的通知 ID
     */
    int markRead(Long id, Long userId);

    /** 把我的全部未读标为已读，返回影响行数。 */
    int markAllRead(Long userId);
}
