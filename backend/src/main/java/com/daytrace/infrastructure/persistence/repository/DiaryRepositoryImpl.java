package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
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

    @Override
    public Optional<Diary> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(diaryMapper.selectById(id)).map(DiaryRepositoryImpl::toDomain);
    }

    @Override
    public Diary save(Diary diary) {
        return diary.getId() == null ? insert(diary) : update(diary);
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
