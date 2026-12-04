package com.daytrace.domain.model;

/**
 * 标签（简单值对象）。
 *
 * <p>标签的增删改由运营维护，属于独立模块；日记这边只需要读取并按 ID 关联，
 * 因此这里刻意保持最小：没有状态、没有生命周期，只有一个名字和一个展示色。
 *
 * @param color 展示色值，形如 {@code #378ADD}，可空（前端会回落到默认色）
 */
public record Tag(
        Long id,
        String name,
        String color
) {
}
