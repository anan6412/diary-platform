package com.daytrace.application.query;

/**
 * 日记列表的查询范围。
 *
 * <p>用一个枚举把"看谁的、能不能看草稿"这件事显式化，而不是在 SQL 拼装处靠一堆
 * {@code if (authorId != null && status != null)} 猜意图。范围一旦确定，
 * 数据权限就是确定的，不会因为某个参数传空而意外放开。
 */
public enum DiarySearchScope {

    /** 我在写的：只含本人，草稿/待审/驳回都能看到。 */
    OWN,

    /** 公开流：已发布且公开，任何登录用户可见。 */
    PUBLIC,

    /** 审核队列：只有待审核的，供审核员处理。 */
    PENDING,

    /** 全量：管理端排查用，含所有状态与所有作者。 */
    ALL
}
