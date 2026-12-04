package com.daytrace.domain.statemachine;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.DiaryAction;
import com.daytrace.domain.model.DiaryStatus;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 日记状态机 —— 全项目唯一一份"什么状态能做什么"的权威定义。
 *
 * <p><b>为什么值得单独写一个类</b>：如果把这套判断散落在各个 Service 的 {@code if} 里，
 * 迟早会出现"审核接口认为可以从 PUBLISHED 直接 approve"这种局部正确、整体矛盾的情况。
 * 集中成一张转移表之后，新增状态只需要改这里，而且可以对着表做穷举测试。
 *
 * <p>转移表（`from --action--> to`）：
 * <pre>
 * DRAFT     --submit-->    PENDING
 * REJECTED  --submit-->    PENDING      （驳回后修改重提）
 * PRIVATE   --submit-->    PENDING      （私密内容重新申请公开）
 * PENDING   --approve-->   PUBLISHED
 * PENDING   --reject-->    REJECTED
 * PENDING   --withdraw-->  DRAFT
 * PUBLISHED --unpublish--> PRIVATE
 * PUBLISHED --takedown-->  TAKEN_DOWN
 * </pre>
 *
 * <p><b>TAKEN_DOWN 是终态</b>：强制下架意味着内容本身有问题，允许作者自己再点一下就恢复公开，
 * 等于把处罚变成了一次刷新。真要恢复，走管理员人工处理，而不是暴露一个接口。
 *
 * <p>刻意做成纯静态工具：状态机没有任何外部依赖，单元测试里不需要 Spring 上下文。
 */
public final class DiaryStateMachine {

    private static final Map<DiaryStatus, Map<DiaryAction, DiaryStatus>> TRANSITIONS;

    static {
        Map<DiaryStatus, Map<DiaryAction, DiaryStatus>> table = new EnumMap<>(DiaryStatus.class);

        register(table, DiaryStatus.DRAFT, DiaryAction.SUBMIT, DiaryStatus.PENDING);

        register(table, DiaryStatus.REJECTED, DiaryAction.SUBMIT, DiaryStatus.PENDING);

        register(table, DiaryStatus.PRIVATE, DiaryAction.SUBMIT, DiaryStatus.PENDING);

        register(table, DiaryStatus.PENDING, DiaryAction.APPROVE, DiaryStatus.PUBLISHED);
        register(table, DiaryStatus.PENDING, DiaryAction.REJECT, DiaryStatus.REJECTED);
        register(table, DiaryStatus.PENDING, DiaryAction.WITHDRAW, DiaryStatus.DRAFT);

        register(table, DiaryStatus.PUBLISHED, DiaryAction.UNPUBLISH, DiaryStatus.PRIVATE);
        register(table, DiaryStatus.PUBLISHED, DiaryAction.TAKEDOWN, DiaryStatus.TAKEN_DOWN);

        table.replaceAll((status, actions) -> Collections.unmodifiableMap(actions));
        TRANSITIONS = Collections.unmodifiableMap(table);
    }

    private DiaryStateMachine() {
    }

    /**
     * 计算下一个状态。
     *
     * @throws BusinessException 当前状态不支持该动作时抛出 {@code ILLEGAL_STATE_TRANSITION}（HTTP 409）
     */
    public static DiaryStatus next(DiaryStatus from, DiaryAction action) {
        if (from == null || action == null) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE_TRANSITION, "状态与动作都必须明确");
        }
        DiaryStatus to = TRANSITIONS.getOrDefault(from, Map.of()).get(action);
        if (to == null) {
            // 错误信息里带上是哪一步走不通：前端可以直接把这句话弹给用户，不必自己维护一份映射
            throw new BusinessException(ErrorCode.ILLEGAL_STATE_TRANSITION,
                    "「%s」的日记不能执行「%s」".formatted(from.getLabel(), action.getLabel()));
        }
        return to;
    }

    /** 只判断不改状态，用于前端渲染按钮是否可用。 */
    public static boolean canTransit(DiaryStatus from, DiaryAction action) {
        return from != null && action != null
                && TRANSITIONS.getOrDefault(from, Map.of()).containsKey(action);
    }

    /** 当前状态下所有可执行的动作，供详情接口返回"下一步能做什么"。 */
    public static List<DiaryAction> allowedActions(DiaryStatus from) {
        if (from == null) {
            return List.of();
        }
        return List.copyOf(TRANSITIONS.getOrDefault(from, Map.of()).keySet());
    }

    private static void register(Map<DiaryStatus, Map<DiaryAction, DiaryStatus>> table,
                                 DiaryStatus from, DiaryAction action, DiaryStatus to) {
        table.computeIfAbsent(from, key -> new EnumMap<>(DiaryAction.class)).put(action, to);
    }
}
