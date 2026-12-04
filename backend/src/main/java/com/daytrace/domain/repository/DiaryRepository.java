package com.daytrace.domain.repository;

import com.daytrace.domain.model.Diary;

import java.util.Optional;

/**
 * 日记聚合的写侧仓储。
 *
 * <p>只放"取聚合 / 存聚合"，查询列表走应用层的读模型端口（{@code DiaryQueryPort}）——
 * 列表页只需要十来个字段，没必要把每条日记的正文都还原成聚合再丢弃。
 */
public interface DiaryRepository {

    /** 逻辑删除的数据这里返回空，与"不存在"同义。 */
    Optional<Diary> findById(Long id);

    /**
     * 新建或更新。
     *
     * @return 带主键的聚合（新建时回填自增 ID）
     */
    Diary save(Diary diary);

    /** 逻辑删除。归属校验在应用层完成，仓储不做业务判断。 */
    void softDelete(Long id);
}
