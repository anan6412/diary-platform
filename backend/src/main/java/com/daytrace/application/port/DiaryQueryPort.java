package com.daytrace.application.port;

import com.daytrace.application.query.DiaryDetail;
import com.daytrace.application.query.DiaryListItem;
import com.daytrace.application.query.DiarySearchQuery;
import com.daytrace.application.query.PageResult;

import java.util.Optional;

/**
 * 日记读模型查询端口。
 *
 * <p>写侧走聚合（{@code DiaryRepository}），读侧走这个端口直接查视图。
 * 分开的理由很实际：列表页要 JOIN 标签表、要截断正文、要按范围过滤，
 * 把日记还原成聚合再逐条组装标签，既慢又绕。
 */
public interface DiaryQueryPort {

    /**
     * 按范围分页查询。
     *
     * <p>实现必须把 {@code scope} 翻译成对应的数据权限条件，不能只依赖调用方传对 {@code authorId}。
     */
    PageResult<DiaryListItem> search(DiarySearchQuery query);

    /** 单篇详情（含标签），逻辑删除的返回空。 */
    Optional<DiaryDetail> findDetail(Long diaryId);
}
