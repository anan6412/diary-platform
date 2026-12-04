package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.daytrace.application.port.DiaryQueryPort;
import com.daytrace.application.query.DiaryDetail;
import com.daytrace.application.query.DiaryListItem;
import com.daytrace.application.query.DiarySearchQuery;
import com.daytrace.application.query.DiarySearchScope;
import com.daytrace.application.query.PageResult;
import com.daytrace.domain.model.DiaryStatus;
import com.daytrace.domain.model.Tag;
import com.daytrace.domain.repository.DiaryTagRepository;
import com.daytrace.infrastructure.persistence.mapper.DiaryMapper;
import com.daytrace.infrastructure.persistence.po.DiaryPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 日记读模型的查询实现。
 *
 * <p>三个值得说明的取舍：
 * <ol>
 *   <li><b>正文在 SQL 里截断</b>：列表只要开头 160 字，取 {@code LEFT(content, 161)} 再在内存补省略号，
 *       比"整段捞出来再 substring"省掉绝大部分网络传输；</li>
 *   <li><b>范围条件由 scope 决定，不由调用方传参决定</b>：{@code OWN} 强制拼 {@code author_id = 当前用户}，
 *       即使前端伪造了 {@code authorId} 参数也看不到别人的草稿；</li>
 *   <li><b>标签按当前页批量查</b>：先用 {@code IN (当前页 ID)} 查关联表，再一次查出标签，
 *       总共两条 SQL，不会随页码增长。</li>
 * </ol>
 *
 * <p><b>为什么这里用 {@code QueryWrapper} 而不是 {@code LambdaQueryWrapper}</b>：
 * 只有前者能在 {@code select()} 里写 SQL 表达式（{@code LEFT(content, 161) AS content}）。
 * 代价是列名变成字符串、编译期不再校验 —— 所以列名集中写在 {@link #LIST_COLUMNS} 常量里，
 * 改表结构时只需要改一处。逻辑删除条件仍由 MyBatis-Plus 自动追加，不受影响。
 */
@Repository
@RequiredArgsConstructor
public class DiaryQueryAdapter implements DiaryQueryPort {

    /** 多取一个字用来判断"是否被截断"，避免把正好 160 字的正文也加上省略号。 */
    private static final int EXCERPT_LENGTH = 160;

    /** 列表投影：不取 summary/mood 之外的大字段，正文只取前 161 个字符。 */
    private static final String[] LIST_COLUMNS = {
            "id", "author_id", "title",
            "LEFT(content, " + (EXCERPT_LENGTH + 1) + ") AS content",
            "summary", "mood", "visibility", "status", "diary_date",
            "word_count", "published_at", "created_at", "updated_at"
    };

    private final DiaryMapper diaryMapper;
    private final DiaryTagRepository diaryTagRepository;

    @Override
    public PageResult<DiaryListItem> search(DiarySearchQuery query) {
        if (query.scope() == DiarySearchScope.OWN && query.authorId() == null) {
            // 没有作者就没有"我的日记"，直接返回空页，而不是退化成"查全部"
            return PageResult.empty(query.page(), query.size());
        }

        QueryWrapper<DiaryPO> wrapper = Wrappers.query();
        applyScope(wrapper, query);

        if (query.status() != null) {
            wrapper.eq("status", query.status());
        }
        if (query.keyword() != null) {
            String keyword = query.keyword();
            wrapper.and(w -> w.like("title", keyword).or().like("content", keyword));
        }
        if (query.tagId() != null) {
            // 用子查询而不是 JOIN：JOIN 会让"多标签"变成多行，分页 total 随之虚高
            wrapper.inSql("id", "SELECT diary_id FROM diary_tag WHERE tag_id = " + query.tagId());
        }

        wrapper.select(LIST_COLUMNS);

        if (query.scope() == DiarySearchScope.PENDING) {
            // 待审队列先来先审，避免早提交的内容被后来的不断插队
            wrapper.orderByAsc("created_at").orderByAsc("id");
        } else {
            wrapper.orderByDesc("diary_date").orderByDesc("id");
        }

        Page<DiaryPO> page = diaryMapper.selectPage(new Page<>(query.page(), query.size()), wrapper);
        List<DiaryPO> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        Map<Long, List<Tag>> tagsByDiary = diaryTagRepository.findTagsByDiaryIds(
                records.stream().map(DiaryPO::getId).toList());

        List<DiaryListItem> items = records.stream()
                .map(po -> toItem(po, tagsByDiary.getOrDefault(po.getId(), List.of())))
                .toList();
        return PageResult.of(items, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public Optional<DiaryDetail> findDetail(Long diaryId) {
        if (diaryId == null) {
            return Optional.empty();
        }
        DiaryPO po = diaryMapper.selectById(diaryId);
        if (po == null) {
            return Optional.empty();
        }
        return Optional.of(toDetail(po, diaryTagRepository.findTagsByDiaryId(diaryId)));
    }

    /**
     * 数据权限只在这里落地。
     *
     * <p>{@code PUBLIC} 额外要求 {@code visibility = 1}：只判状态不判可见性，
     * 会把"作者收回私密"的内容重新暴露到公开流。
     */
    private static void applyScope(QueryWrapper<DiaryPO> wrapper, DiarySearchQuery query) {
        switch (query.scope()) {
            case OWN -> wrapper.eq("author_id", query.authorId());
            case PUBLIC -> wrapper.eq("visibility", 1)
                    .eq("status", DiaryStatus.PUBLISHED.name());
            case PENDING -> wrapper.eq("status", DiaryStatus.PENDING.name());
            case ALL -> {
                // 管理端全量：不加额外条件，但仍受逻辑删除过滤
            }
        }
    }

    private static DiaryListItem toItem(DiaryPO po, List<Tag> tags) {
        return new DiaryListItem(
                po.getId(),
                po.getTitle(),
                excerpt(po.getContent()),
                po.getMood(),
                po.getStatus(),
                po.getVisibility() != null && po.getVisibility() == 1,
                po.getDiaryDate(),
                po.getWordCount() == null ? 0 : po.getWordCount(),
                tags,
                po.getPublishedAt(),
                po.getCreatedAt(),
                po.getUpdatedAt());
    }

    private static DiaryDetail toDetail(DiaryPO po, List<Tag> tags) {
        return new DiaryDetail(
                po.getId(),
                po.getAuthorId(),
                po.getTitle(),
                po.getContent(),
                po.getSummary(),
                po.getMood(),
                po.getStatus(),
                po.getVisibility() != null && po.getVisibility() == 1,
                po.getDiaryDate(),
                po.getWordCount() == null ? 0 : po.getWordCount(),
                tags,
                po.getPublishedAt(),
                po.getCreatedAt(),
                po.getUpdatedAt());
    }

    /**
     * 截断到 160 个字（按码点算，不会把 emoji 切成两半）。
     *
     * <p>SQL 已经取到 161 个字符，所以这里只要能判断"长度超过 160"就说明原文更长。
     */
    private static String excerpt(String content) {
        if (content == null || content.isEmpty()) {
            return "";
        }
        String text = content.strip();
        if (text.codePointCount(0, text.length()) <= EXCERPT_LENGTH) {
            return text;
        }
        int end = text.offsetByCodePoints(0, EXCERPT_LENGTH);
        return text.substring(0, end) + "…";
    }
}
