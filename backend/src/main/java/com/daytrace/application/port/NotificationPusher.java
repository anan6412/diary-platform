package com.daytrace.application.port;

import com.daytrace.application.dto.NotificationVO;

/**
 * 站内通知的实时推送端口。
 *
 * <p>通知本身已经落库（{@code notification} 表），推送只是"让用户在页面上不刷新就看到"的加速层。
 * 因此这个端口有三个必须遵守的语义，实现在写的时候不能自作主张改：
 *
 * <p><b>1. 允许静默失败。</b>用户没开页面、连接已断、网络抖动，都不该让业务上下文抛异常。
 * 推送是"锦上添花"，丢一条推送不影响任何数据一致性 —— 下次进站拉列表照样看得到。
 *
 * <p><b>2. 不能阻塞调用方。</b>推送发生在事务提交之后的事件线程里，一次慢连接不应该拖住
 * 整个审核接口的响应。实现要么自己保证非阻塞，要么在内部把超时压到很小。
 *
 * <p><b>3. 不感知传输方式。</b>端口在应用层，只描述"给某个用户推一条通知"。
 * 用 WebSocket、SSE 还是长轮询，是基础设施层的选择，换实现不需要改调用方。
 */
public interface NotificationPusher {

    /**
     * 把一条已落库的通知推给指定用户。
     *
     * @param userId       接收者；为空时直接忽略
     * @param notification 已带主键的通知视图对象
     */
    void push(Long userId, NotificationVO notification);
}
