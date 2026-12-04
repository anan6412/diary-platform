package com.daytrace.application.service;

import com.daytrace.application.dto.DiaryAuditRecordVO;
import com.daytrace.application.dto.DiaryDetailVO;
import com.daytrace.application.dto.DiarySummaryVO;
import com.daytrace.application.dto.TagVO;
import com.daytrace.application.event.DiaryStatusChangedEvent;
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
import com.daytrace.domain.model.Role;
import com.daytrace.domain.repository.DiaryAuditRepository;
import com.daytrace.domain.repository.DiaryRepository;
import com.daytrace.domain.statemachine.DiaryStateMachine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * 日记审核用例（审核员 / 管理员视角）。
 *
 * <p>与作者侧最大的不同：<b>操作的不是自己的数据</b>。因此这里没有归属校验，
 * 取而代之的是一条反向约束 —— 不能审自己的日记。少了这条，一个同时有
 * {@code diary:audit} 权限的作者就能自己写完自己过审，审核环节形同虚设。
 *
 * <p>每次流转都写一条 {@code diary_audit_record}：状态字段只保留"现在是什么"，
 * 流水回答"怎么变成这样的"。两者缺一不可 —— 只有状态，出问题无法追溯；
 * 只有流水，每次查当前状态都要扫全表历史。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DiaryAuditService {

    private static final String PERM_AUDIT = "diary:audit";
    private static final String PERM_TAKEDOWN = "diary:takedown";

    private final DiaryRepository diaryRepository;
    private final DiaryAuditRepository auditRepository;
    private final DiaryQueryPort diaryQueryPort;
    private final ApplicationEventPublisher eventPublisher;

    /** 待审队列：先提交先审，避免早提交的内容一直排在后面。 */
    @Transactional(readOnly = true)
    public PageResult<DiarySummaryVO> pendingQueue(int page, int size, String keyword) {
        PageResult<DiaryListItem> result =
                diaryQueryPort.search(DiarySearchQuery.pending(page, size, keyword));
        return PageResult.of(result.records().stream().map(DiaryApplicationService::toSummaryVO).toList(),
                result.total(), result.page(), result.size());
    }

    /** 审核台详情：动作列表按操作人实际拥有的权限过滤，没权限的按钮不会出现。 */
    @Transactional(readOnly = true)
    public DiaryDetailVO detail(LoginUser operator, Long diaryId) {
        DiaryDetail detail = requireDetail(diaryId);
        return toDetailVO(detail, actionableFor(operator, DiaryStatus.of(detail.status())));
    }

    /**
     * 审核通过：待审核 → 已发布。
     *
     * @param remark 审核意见，可空
     */
    @Transactional(rollbackFor = Exception.class)
    public DiaryDetailVO approve(LoginUser operator, Long diaryId, String remark) {
        return transit(operator, diaryId, DiaryAction.APPROVE, remark);
    }

    /**
     * 审核驳回：待审核 → 已驳回。
     *
     * <p>理由必填。没有理由的驳回对作者等于"不告诉你哪里有问题，重写一遍再猜"，
     * 是审核流程里最容易被投诉的一环。
     */
    @Transactional(rollbackFor = Exception.class)
    public DiaryDetailVO reject(LoginUser operator, Long diaryId, String remark) {
        if (remark == null || remark.isBlank()) {
            throw new BusinessException(ErrorCode.REJECT_REASON_REQUIRED);
        }
        return transit(operator, diaryId, DiaryAction.REJECT, remark);
    }

    /**
     * 强制下架：已发布 → 已下架（终态）。
     *
     * <p>与作者"转为私密"的区别在于留痕与不可逆：下架是平台对内容作出的处置，
     * 作者不能自己撤销；私密是作者自己的选择，随时可以重新提交审核。
     */
    @Transactional(rollbackFor = Exception.class)
    public DiaryDetailVO takedown(LoginUser operator, Long diaryId, String remark) {
        return transit(operator, diaryId, DiaryAction.TAKEDOWN, remark);
    }

    /** 审核流水，按时间正序，前端直接渲染时间线。 */
    @Transactional(readOnly = true)
    public List<DiaryAuditRecordVO> records(Long diaryId) {
        requireDetail(diaryId);
        return auditRepository.findByDiaryId(diaryId).stream()
                .map(DiaryAuditService::toRecordVO)
                .toList();
    }

    /* ---------------- 内部 ---------------- */

    private DiaryDetailVO transit(LoginUser operator, Long diaryId, DiaryAction action, String remark) {
        Diary diary = diaryRepository.findById(diaryId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DIARY_NOT_FOUND));

        if (Objects.equals(diary.getAuthorId(), operator.id())) {
            throw new BusinessException(ErrorCode.CANNOT_AUDIT_OWN_DIARY);
        }

        DiaryStatus from = diary.getStatus();
        Diary changed = switch (action) {
            case APPROVE -> diary.approve();
            case REJECT -> diary.reject();
            case TAKEDOWN -> diary.takedown();
            default -> throw new BusinessException(ErrorCode.ILLEGAL_STATE_TRANSITION,
                    "审核侧不能执行「" + action.getLabel() + "」");
        };
        diaryRepository.save(changed);

        String roleSnapshot = roleOf(operator);
        auditRepository.append(DiaryAuditRecord.of(diaryId, from, changed.getStatus(),
                action, operator.id(), roleSnapshot, remark));
        eventPublisher.publishEvent(new DiaryStatusChangedEvent(diaryId, changed.getAuthorId(),
                from, changed.getStatus(), action, operator.id(), remark));

        log.info("日记审核：diaryId={}, {}->{}, action={}, operatorId={}",
                diaryId, from, changed.getStatus(), action.getCode(), operator.id());
        return detail(operator, diaryId);
    }

    /**
     * 审核员的角色快照优先取 REVIEWER：管理员代审时也记 REVIEWER 会更贴近事实吗？
     * 不 —— 记 ADMIN 才能体现"这次是管理员直接处理的"。所以这里按权限来源取，
     * 谁能做这个动作就记谁的身份。
     */
    private static String roleOf(LoginUser operator) {
        if (operator.roles() != null && operator.roles().contains(Role.REVIEWER)) {
            return Role.REVIEWER;
        }
        return OperatorSnapshot.roleOf(operator);
    }

    private static List<String> actionableFor(LoginUser operator, DiaryStatus status) {
        return DiaryStateMachine.allowedActions(status).stream()
                .filter(action -> switch (action) {
                    case APPROVE, REJECT -> operator.hasPermission(PERM_AUDIT);
                    case TAKEDOWN -> operator.hasPermission(PERM_TAKEDOWN);
                    default -> false;
                })
                .map(Enum::name)
                .toList();
    }

    private DiaryDetail requireDetail(Long diaryId) {
        return diaryQueryPort.findDetail(diaryId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DIARY_NOT_FOUND));
    }

    private static DiaryDetailVO toDetailVO(DiaryDetail detail, List<String> actions) {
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
                detail.tags() == null ? List.of() : detail.tags().stream().map(TagVO::of).toList(),
                actions,
                detail.publishedAt(),
                detail.createdAt(),
                detail.updatedAt());
    }

    private static DiaryAuditRecordVO toRecordVO(DiaryAuditRecord record) {
        return new DiaryAuditRecordVO(
                record.id(),
                record.diaryId(),
                record.fromStatus() == null ? null : record.fromStatus().name(),
                record.toStatus() == null ? null : record.toStatus().name(),
                record.action().getCode(),
                record.action().getLabel(),
                record.operatorId(),
                record.operatorRole(),
                record.remark(),
                record.createdAt());
    }
}
