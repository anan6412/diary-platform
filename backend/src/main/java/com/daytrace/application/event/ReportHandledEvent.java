package com.daytrace.application.event;

/**
 * 举报处理完成事件。
 *
 * <p>为什么不在 Service 里直接给举报人发通知：处理动作本身已经完成，
 * "通知"是它的后果，不是它的一部分。用事件把它们分开，D9 接 WebSocket 时
 * 只要加一个监听器，举报流程的代码一行都不用改。
 *
 * @param diaryTookDown 本次处理是否联动下架了日记；日记已被作者删除或转私密时为 false
 */
public record ReportHandledEvent(
        Long reportId,
        Long diaryId,
        Long reporterId,
        String status,
        Long handlerId,
        String remark,
        boolean diaryTookDown
) {
}
