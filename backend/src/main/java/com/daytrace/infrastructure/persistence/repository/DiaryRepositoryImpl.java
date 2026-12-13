package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.daytrace.application.port.DiaryDetailCache;
import com.daytrace.domain.model.Diary;
import com.daytrace.domain.model.DiaryStatus;
import com.daytrace.domain.repository.DiaryRepository;
import com.daytrace.infrastructure.persistence.mapper.DiaryMapper;
import com.daytrace.infrastructure.persistence.po.DiaryPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 日记仓储的 MyBatis-Plus 实现。
 *
 * <p>转换只做两件事：{@code visibility} 的 0/1 与布尔互转、状态字符串与枚举互转。
 * 这里刻意不写任何 if 判断业务规则 —— 仓储一旦开始"顺手做点校验"，
 * 就会出现"从接口改能过、从脚本改不能过"的不一致。
 */
@Repository
@RequiredArgsConstructor
public class DiaryRepositoryImpl implements DiaryRepository {

    private final DiaryMapper diaryMapper;

    /**
     * 缓存失效统一放在这里，而不是散落在各个应用服务里。
     *
     * <p>理由：日记的所有写操作（新建、编辑、删除、提交、撤回、收回、
     * 审核通过、驳回、下架）最终都会经过 {@link #save} 或 {@link #softDelete}。
     * 把 evict 挂在仓储入口，新增一条状态流转时"忘了删缓存"这件事就不可能发生；
     * 反过来，如果在每个业务方法后面补一句 evict，漏一处就是一个
     * "已经下架但详情页还是旧内容"的安全问题，而单测几乎发现不了。
     */
    private final DiaryDetailCache diaryDetailCache;

    @Override
    public Optional<Diary> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(diaryMapper.selectById(id)).map(DiaryRepositoryImpl::toDomain);
    }

    @Override
    public Diary save(Diary diary) {
        Diary saved = diary.getId() == null ? insert(diary) : update(diary);
        // 在返回前失效：调用方可能紧接着要读详情（新建/编辑接口就是这么做的），
        // 那时必须读到新值，不能命中上一次的缓存
        diaryDetailCache.evict(saved.getId());
        return saved;
    }

    private Diary insert(Diary diary) {
        DiaryPO po = new DiaryPO();
        po.setAuthorId(diary.getAuthorId());
        po.setTitle(diary.getTitle());
        po.setContent(diary.getContent());
        po.setSummary(diary.getSummary());
        po.setMood(diary.getMood());
        po.setVisibility(diary.isPublicVisible() ? 1 : 0);
        po.setStatus(diary.getStatus().name());
        po.setDiaryDate(diary.getDiaryDate());
        po.setWordCount(diary.getWordCount());
        po.setPublishedAt(diary.getPublishedAt());
        diaryMapper.insert(po);
        return toDomain(po);
    }

    /**
     * 更新用显式 {@code set} 而不是 {@code updateById}。
     *
     * <p>{@code updateById} 默认跳过 null 字段，而这里的 {@code published_at}、{@code summary}
     * 本来就是"可以没有"的：一旦用了 updateById，"清空摘要"就永远写不进去，
     * 是个很难复现的 bug。
     */
    private Diary update(Diary diary) {
        diaryMapper.update(null, Wrappers.<DiaryPO>lambdaUpdate()
                .eq(DiaryPO::getId, diary.getId())
                .set(DiaryPO::getTitle, diary.getTitle())
                .set(DiaryPO::getContent, diary.getContent())
                .set(DiaryPO::getSummary, diary.getSummary())
                .set(DiaryPO::getMood, diary.getMood())
                .set(DiaryPO::getVisibility, diary.isPublicVisible() ? 1 : 0)
                .set(DiaryPO::getStatus, diary.getStatus().name())
                .set(DiaryPO::getDiaryDate, diary.getDiaryDate())
                .set(DiaryPO::getWordCount, diary.getWordCount())
                .set(DiaryPO::getPublishedAt, diary.getPublishedAt()));
        return diary;
    }

    @Override
    public void softDelete(Long id) {
        // @TableLogic 会把它翻译成 UPDATE diary SET deleted = 1
        diaryMapper.deleteById(id);
        // 逻辑删除后详情接口会 404，但缓存里还留着旧对象，不删就会继续被读到
        diaryDetailCache.evict(id);
    }

    private static Diary toDomain(DiaryPO po) {
        return Diary.restore(
                po.getId(),
                po.getAuthorId(),
                po.getTitle(),
                po.getContent(),
                po.getSummary(),
                po.getMood(),
                po.getVisibility() != null && po.getVisibility() == 1,
                DiaryStatus.of(po.getStatus()),
                po.getDiaryDate(),
                po.getWordCount() == null ? 0 : po.getWordCount(),
                po.getPublishedAt(),
                po.getCreatedAt(),
                po.getUpdatedAt());
    }
}
