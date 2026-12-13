package com.daytrace.application.service;

import com.daytrace.application.command.DiaryCreateCommand;
import com.daytrace.application.command.DiaryUpdateCommand;
import com.daytrace.application.dto.DiaryDetailVO;
import com.daytrace.application.dto.DiarySummaryVO;
import com.daytrace.application.dto.TagVO;
import com.daytrace.application.event.DiaryStatusChangedEvent;
import com.daytrace.application.port.DiaryDetailCache;
import com.daytrace.application.port.DiaryQueryPort;
import com.daytrace.application.query.DiaryDetail;
import com.daytrace.application.query.DiaryListItem;
import com.daytrace.application.query.DiarySearchQuery;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Diary;
import com.daytrace.domain.model.DiaryAction;
import com.daytrace.domain.model.DiaryAuditRecord;
import com.daytrace.domain.model.DiaryStatus;
import com.daytrace.domain.model.Tag;
import com.daytrace.domain.repository.DiaryAuditRepository;
import com.daytrace.domain.repository.DiaryRepository;
import com.daytrace.domain.repository.DiaryTagRepository;
import com.daytrace.domain.repository.TagRepository;
import com.daytrace.domain.statemachine.DiaryStateMachine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 日记用例（作者视角）。
 *
 * <p>职责边界：这里是"用户对自己的日记做什么"，审核别人的日记在 {@link DiaryAuditService}。
 * 分成两个类不是为了让文件变多，而是因为两者的权限来源完全不同 ——
 * 作者靠归属（是不是他的），审核员靠角色（有没有 diary:audit），混在一起必然写出
 * "审核接口忘了校验归属"这类漏洞。
 *
 * <p><b>两道防线</b>：方法上的 {@code @PreAuthorize} 拦住"没有权限码的人"，
 * 本类里的 {@code assertOwnedBy} 拦住"有权限码但改的是别人数据的人"。
 * 只做前者，攻击者把 URL 里的 ID 改一下就能越权；只做后者，普通用户也能进到方法里来。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DiaryApplicationService {

    private static final String PERM_READ_ALL = "diary:read:all";
    private static final String PERM_SUBMIT = "diary:submit";
    private static final String PERM_AUDIT = "diary:audit";
    private static final String PERM_TAKEDOWN = "diary:takedown";

    private final DiaryRepository diaryRepository;
    private final DiaryTagRepository diaryTagRepository;
    private final DiaryAuditRepository auditRepository;
    private final TagRepository tagRepository;
    private final DiaryQueryPort diaryQueryPort;
    private final DiaryDetailCache diaryDetailCache;
    private final ApplicationEventPublisher eventPublisher;

    /* ---------------- 写 ---------------- */

    /**
     * 新建日记。
     *
     * <p>无论作者是否勾选公开，落到库里都是 {@code DRAFT}。想公开必须走 submit → 审核，
     * 这条路径不能被"新建时直接传 PUBLISHED"绕过。
     */
    @Transactional(rollbackFor = Exception.class)
    public DiaryDetailVO create(LoginUser operator, DiaryCreateCommand command) {
        Diary diary = Diary.draft(operator.id(), command.title(), command.content(),
                command.diaryDate(), command.publicWanted());
        List<Long> tagIds = command.normalizedTagIds();
        assertTagsExist(tagIds);

        Diary saved = diaryRepository.save(diary);
        diaryTagRepository.replaceTags(saved.getId(), tagIds);
        log.info("新建日记：diaryId={}, authorId={}, publicWanted={}",
                saved.getId(), saved.getAuthorId(), command.publicWanted());
        return detailOf(saved.getId(), operator, true);
    }

    /**
     * 编辑日记。
     *
     * <p>归属校验顺序很关键：<b>先查存在、再判归属、最后判状态</b>。
     * 如果先判状态，别人就能通过"这篇是已发布状态吗"这类报错差异，探测出不属于自己的日记存在。
     */
    @Transactional(rollbackFor = Exception.class)
    public DiaryDetailVO update(LoginUser operator, DiaryUpdateCommand command) {
        Diary diary = requireDiary(command.diaryId());
        diary.assertOwnedBy(operator.id());

        List<Long> tagIds = command.normalizedTagIds();
        assertTagsExist(tagIds);

        Diary edited = diary.edit(command.title(), command.content(),
                command.diaryDate(), command.publicWanted());
        diaryRepository.save(edited);
        diaryTagRepository.replaceTags(edited.getId(), tagIds);
        log.info("编辑日记：diaryId={}, operatorId={}", edited.getId(), operator.id());
        return detailOf(edited.getId(), operator, true);
    }

    /**
     * 删除日记（逻辑删除）。
     *
     * <p>不做状态限制：作者对自己的内容有删除权，"必须先撤回才能删"纯属为难用户。
     * 已发布的日记删除后不会再出现在公开流，读侧查询天然带 {@code deleted = 0}。
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(LoginUser operator, Long diaryId) {
        Diary diary = requireDiary(diaryId);
        diary.assertOwnedBy(operator.id());
        diaryRepository.softDelete(diaryId);
        log.info("删除日记：diaryId={}, operatorId={}", diaryId, operator.id());
    }

    /** 提交公开申请：草稿 / 驳回 / 私密 → 待审核。 */
    @Transactional(rollbackFor = Exception.class)
    public DiaryDetailVO submit(LoginUser operator, Long diaryId) {
        return transit(operator, diaryId, DiaryAction.SUBMIT, null);
    }

    /** 撤回申请：待审核 → 草稿。 */
    @Transactional(rollbackFor = Exception.class)
    public DiaryDetailVO withdraw(LoginUser operator, Long diaryId) {
        return transit(operator, diaryId, DiaryAction.WITHDRAW, null);
    }

    /** 作者收回：已发布 → 私密。 */
    @Transactional(rollbackFor = Exception.class)
    public DiaryDetailVO unpublish(LoginUser operator, Long diaryId) {
        return transit(operator, diaryId, DiaryAction.UNPUBLISH, null);
    }

    /* ---------------- 读 ---------------- */

    /**
     * 详情。
     *
     * <p>可见性三选一：作者本人 / 有 {@code diary:read:all} / 已发布且公开。
     * 三者都不满足时返回 403 而不是 404 —— 日记 ID 是连续自增的，
     * 隐藏"存在"没有意义，明确告诉前端"这篇不对你开放"更好排查。
     */
    @Transactional(readOnly = true)
    public DiaryDetailVO detail(LoginUser viewer, Long diaryId) {
        DiaryDetail detail = requireDetail(diaryId);
        boolean isAuthor = detail.authorId().equals(viewer.id());
        boolean canReadAll = viewer.hasPermission(PERM_READ_ALL);
        boolean isOpen = detail.publicVisible()
                && DiaryStatus.PUBLISHED.name().equals(detail.status());
        if (!isAuthor && !canReadAll && !isOpen) {
            throw new BusinessException(ErrorCode.DIARY_NOT_VISIBLE);
        }
        return toDetailVO(detail, viewer, isAuthor);
    }

    /** 我的日记（含草稿与驳回），强制按当前用户过滤。 */
    @Transactional(readOnly = true)
    public PageResult<DiarySummaryVO> listOwn(LoginUser operator, int page, int size,
                                              String keyword, String status, Long tagId) {
        return mapPage(diaryQueryPort.search(
                DiarySearchQuery.own(operator.id(), page, size, keyword, status, tagId)));
    }

    /** 公开流：只有已发布且公开的内容。 */
    @Transactional(readOnly = true)
    public PageResult<DiarySummaryVO> publicFeed(int page, int size, String keyword, Long tagId) {
        return mapPage(diaryQueryPort.search(DiarySearchQuery.publicFeed(page, size, keyword, tagId)));
    }

    /* ---------------- 内部 ---------------- */

    /**
     * 作者侧状态流转的统一入口。
     *
     * <p>三个动作（提交 / 撤回 / 收回）共用同一段流程：判归属 → 状态机算下一状态 →
     * 落库 → 记流水 → 发事件。差异只在调用哪个聚合方法，用 switch 表达比复制三遍更不容易漏。
     */
    private DiaryDetailVO transit(LoginUser operator, Long diaryId, DiaryAction action, String remark) {
        Diary diary = requireDiary(diaryId);
        diary.assertOwnedBy(operator.id());

        DiaryStatus from = diary.getStatus();
        Diary changed = switch (action) {
            case SUBMIT -> diary.submit();
            case WITHDRAW -> diary.withdraw();
            case UNPUBLISH -> diary.unpublish();
            default -> throw new BusinessException(ErrorCode.ILLEGAL_STATE_TRANSITION,
                    "作者不能执行「" + action.getLabel() + "」");
        };
        diaryRepository.save(changed);
        appendAudit(changed, from, action, operator, remark);
        publish(changed, from, action, operator, remark);
        log.info("日记状态变更：diaryId={}, {}->{}, action={}, operatorId={}",
                diaryId, from, changed.getStatus(), action.getCode(), operator.id());
        return detailOf(diaryId, operator, true);
    }

    private void appendAudit(Diary diary, DiaryStatus from, DiaryAction action,
                             LoginUser operator, String remark) {
        auditRepository.append(DiaryAuditRecord.of(diary.getId(), from, diary.getStatus(),
                action, operator.id(), OperatorSnapshot.roleOf(operator), remark));
    }

    private void publish(Diary diary, DiaryStatus from, DiaryAction action,
                         LoginUser operator, String remark) {
        eventPublisher.publishEvent(new DiaryStatusChangedEvent(diary.getId(), diary.getAuthorId(),
                from, diary.getStatus(), action, operator.id(), remark));
    }

    private Diary requireDiary(Long diaryId) {
        return diaryRepository.findById(diaryId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DIARY_NOT_FOUND));
    }

    private DiaryDetail requireDetail(Long diaryId) {
        // 先看缓存，未命中再回源。缓存里的是读模型，可见性判断仍然在 detail() 里按登录态重算，
        // 所以缓存对鉴权完全透明 —— 不会出现"别人读过一次、你就能看到"的情况。
        return diaryDetailCache.get(diaryId)
                .orElseGet(() -> {
                    DiaryDetail loaded = diaryQueryPort.findDetail(diaryId)
                            .orElseThrow(() -> new BusinessException(ErrorCode.DIARY_NOT_FOUND));
                    diaryDetailCache.put(loaded);
                    return loaded;
                });
    }

    /**
     * 标签 ID 必须全部存在。
     *
     * <p>不做"存在几个挂几个"的宽容处理：前端提交了一个已删除的标签，
     * 说明它的标签列表是过期的，静默丢弃会让用户以为标签加上了。
     */
    private void assertTagsExist(List<Long> tagIds) {
        if (tagIds.isEmpty()) {
            return;
        }
        List<Tag> found = tagRepository.findByIds(tagIds);
        if (found.size() == tagIds.size()) {
            return;
        }
        List<Long> known = found.stream().map(Tag::id).toList();
        Long missing = tagIds.stream().filter(id -> !known.contains(id)).findFirst().orElse(null);
        throw new BusinessException(ErrorCode.TAG_NOT_FOUND, "标签不存在：" + missing);
    }

    private DiaryDetailVO detailOf(Long diaryId, LoginUser operator, boolean isAuthor) {
        return toDetailVO(requireDetail(diaryId), operator, isAuthor);
    }

    /**
     * 组装详情视图，并附上"这个人现在能对这篇做什么"。
     *
     * <p>动作必须按权限过滤，不能把状态机的全部动作原样丢给前端：
     * 作者看到自己草稿上有个「审核通过」按钮，点下去只会得到 403。
     */
    private static DiaryDetailVO toDetailVO(DiaryDetail detail, LoginUser operator, boolean isAuthor) {
        DiaryStatus status = DiaryStatus.of(detail.status());
        return new DiaryDetailVO(
                detail.id(),
                detail.authorId(),
                detail.title(),
                detail.content(),
                detail.summary(),
                detail.mood(),
                status.name(),
                status.getLabel(),
                detail.publicVisible(),
                detail.diaryDate(),
                detail.wordCount(),
                toTagVOs(detail.tags()),
                actionableFor(operator, isAuthor, status),
                detail.publishedAt(),
                detail.createdAt(),
                detail.updatedAt());
    }

    /**
     * 过滤出当前身份真正可用的动作。
     *
     * <p>作者动作要求「是作者 + 有 diary:submit」，审核动作要求「不是作者 + 对应权限」——
     * 后者与 {@code DiaryAuditService} 里"不能审自己的日记"是同一规则的两处体现，
     * 一处挡按钮，一处挡请求。
     */
    private static List<String> actionableFor(LoginUser operator, boolean isAuthor, DiaryStatus status) {
        return DiaryStateMachine.allowedActions(status).stream()
                .filter(action -> switch (action) {
                    case SUBMIT, WITHDRAW, UNPUBLISH ->
                            isAuthor && operator.hasPermission(PERM_SUBMIT);
                    case APPROVE, REJECT ->
                            !isAuthor && operator.hasPermission(PERM_AUDIT);
                    case TAKEDOWN ->
                            !isAuthor && operator.hasPermission(PERM_TAKEDOWN);
                })
                .map(Enum::name)
                .toList();
    }

    private static PageResult<DiarySummaryVO> mapPage(PageResult<DiaryListItem> page) {
        return PageResult.of(page.records().stream().map(DiaryApplicationService::toSummaryVO).toList(),
                page.total(), page.page(), page.size());
    }

    static DiarySummaryVO toSummaryVO(DiaryListItem item) {
        DiaryStatus status = DiaryStatus.of(item.status());
        return new DiarySummaryVO(
                item.id(),
                item.title(),
                item.excerpt(),
                item.mood(),
                status.name(),
                status.getLabel(),
                item.publicVisible(),
                item.diaryDate(),
                item.wordCount(),
                toTagVOs(item.tags()),
                item.publishedAt(),
                item.createdAt(),
                item.updatedAt());
    }

    private static List<TagVO> toTagVOs(List<Tag> tags) {
        if (tags == null || tags.isEmpty()) {
            return List.of();
        }
        return tags.stream().map(TagVO::of).toList();
    }
}
