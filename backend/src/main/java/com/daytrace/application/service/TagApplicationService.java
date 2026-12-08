package com.daytrace.application.service;

import com.daytrace.application.dto.TagVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Tag;
import com.daytrace.domain.repository.DiaryTagRepository;
import com.daytrace.domain.repository.TagRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 标签用例：读给所有人用，写只给运营。
 *
 * <p>权限不在这里做，由 Controller 的 {@code @PreAuthorize} 拦 {@code tag:manage}，
 * 与 {@code AnnouncementService} 的分工一致：应用层管顺序与事务，接口层管"谁能进"。
 *
 * <p>三个写操作都先经 {@link Tag} 的领域校验（名字非空且 ≤30 字、颜色为 #RRGGBB），
 * 再查重，最后落库。顺序不能颠倒：先构造对象才能拿到"规范化之后的名字"（trim 过、颜色转大写），
 * 拿原始入参去查重，" 日常 "和"日常"会被当成两个不同的标签。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TagApplicationService {

    private final TagRepository tagRepository;
    private final DiaryTagRepository diaryTagRepository;

    /* ---------------- 读 ---------------- */

    @Transactional(readOnly = true)
    public List<TagVO> listAll() {
        return tagRepository.findAll().stream().map(TagVO::of).toList();
    }

    /* ---------------- 写（运营） ---------------- */

    /**
     * 新建标签。
     *
     * <p>重名检查查的是"含已删除"的全集 —— {@code uk_tag_name} 不带 {@code deleted}，
     * 删掉的标签仍然占着名字。所以错误提示要说清楚，否则用户会以为系统在骗他：
     * 明明列表里看不到"日常"，却被告知"已存在"。
     */
    @Transactional(rollbackFor = Exception.class)
    public TagVO create(LoginUser operator, String name, String color) {
        Tag candidate = Tag.create(name, color, operator.id());
        if (tagRepository.existsByName(candidate.name())) {
            throw new BusinessException(ErrorCode.TAG_NAME_EXISTS,
                    "标签「" + candidate.name() + "」已存在（含已删除的标签，如需复用请改名）");
        }
        Tag saved = tagRepository.save(candidate);
        log.info("标签创建：tagId={}, name={}, operatorId={}", saved.id(), saved.name(), operator.id());
        return TagVO.of(saved);
    }

    /** 改名 / 改色。ID 不变，已引用该标签的日记自动跟随新名字。 */
    @Transactional(rollbackFor = Exception.class)
    public TagVO update(Long id, String name, String color) {
        Tag existing = tagRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.TAG_NOT_FOUND));
        Tag renamed = existing.rename(name, color);
        if (tagRepository.existsByNameExcept(renamed.name(), id)) {
            throw new BusinessException(ErrorCode.TAG_NAME_EXISTS,
                    "标签「" + renamed.name() + "」已被其他标签占用（含已删除的标签）");
        }
        tagRepository.save(renamed);
        log.info("标签修改：tagId={}, name={}", id, renamed.name());
        return TagVO.of(renamed);
    }

    /**
     * 删除标签（软删除），同时清理日记关联。
     *
     * <p>不清关联的后果：{@code tag} 是逻辑删除，外键的 {@code ON DELETE CASCADE} 不会触发，
     * {@code diary_tag} 里会留下指向已删除标签的行，后续任何"按标签统计日记数"都会多算。
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Tag existing = tagRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.TAG_NOT_FOUND));
        int removedLinks = diaryTagRepository.removeByTagId(id);
        tagRepository.deleteById(id);
        log.info("标签删除：tagId={}, name={}, 清理关联行={}", id, existing.name(), removedLinks);
    }
}
