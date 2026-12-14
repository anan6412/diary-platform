package com.daytrace.application.service;

import com.daytrace.application.dto.AiResultVO;
import com.daytrace.application.port.AiCallLogPort;
import com.daytrace.application.port.AiCompletion;
import com.daytrace.application.port.AiProvider;
import com.daytrace.application.port.AiProviderException;
import com.daytrace.application.port.DiaryQueryPort;
import com.daytrace.application.query.DiaryDetail;
import com.daytrace.application.query.LoginUser;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.AiScene;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;

/**
 * AI 能力用例（日记摘要 / 标签推荐 / 情绪报告）。
 *
 * <p><b>三条不可让渡的规则：</b>
 * <ol>
 *   <li><b>先校验归属，再送文本。</b>只有日记作者本人能让 AI 处理这篇日记。
 *       绝不能因为接口传了个 diaryId 就把别人的正文 send 给模型 —— 这属于数据越权，
 *       而且泄露发生在系统之外，比普通越权更严重。</li>
 *   <li><b>失败要降级，不要 500。</b>上游超时/限流时切到本地确定性实现，
 *       并把 {@code degraded=true} 如实回给前端；答辩现场没有 API Key 也能演示完整链路。</li>
 *   <li><b>调用必留痕。</b>成功记 token 与耗时，失败记原因，统一落 {@code ai_call_log}。</li>
 * </ol>
 *
 * <p>本类不依赖任何 HTTP 客户端或厂商 SDK，只依赖 {@link AiProvider} 端口；
 * 权限的能力级判定在 Controller 的 {@code @PreAuthorize}（{@code ai:summary}）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiApplicationService {

    private final DiaryQueryPort diaryQueryPort;
    private final AiProvider aiProvider;
    private final AiCallLogPort aiCallLogPort;

    /** 摘要指令：要求简短、只基于原文、不编造事实。 */
    private static final String SUMMARY_INSTRUCTION =
            "你是日记摘要助手。请用不超过 80 字概括这篇日记的主要内容。"
                    + "只依据原文，不要编造原文没有的信息，直接输出摘要文本，不要加标题或解释。";

    /** 标签推荐指令：要求输出逗号分隔的短语，便于结构化解析。 */
    private static final String TAG_INSTRUCTION =
            "你是标签推荐助手。请根据日记内容推荐 3 到 5 个中文标签，"
                    + "每个标签不超过 6 个字，用英文逗号分隔输出，不要编号、不要解释。";

    /** 情绪报告指令。 */
    private static final String MOOD_INSTRUCTION =
            "你是情绪分析助手。请判断这篇日记的主要情绪，"
                    + "用「情绪：XX。依据：……」的格式输出，不超过 60 字，只依据原文。";

    /** 单篇日记摘要。 */
    @Transactional(readOnly = true)
    public AiResultVO summary(LoginUser operator, Long diaryId) {
        DiaryDetail diary = requireOwnedDiary(operator.id(), diaryId);
        AiCompletion completion = call(AiScene.SUMMARY, operator.id(), diaryId,
                SUMMARY_INSTRUCTION, diary.content());
        return AiResultVO.of(completion, isDegraded(completion));
    }

    /** 根据正文推荐标签，并把模型输出解析成结构化列表。 */
    @Transactional(readOnly = true)
    public AiResultVO suggestTags(LoginUser operator, Long diaryId) {
        DiaryDetail diary = requireOwnedDiary(operator.id(), diaryId);
        AiCompletion completion = call(AiScene.TAG_SUGGEST, operator.id(), diaryId,
                TAG_INSTRUCTION, diary.content());
        List<String> tags = parseTags(completion.content());
        return AiResultVO.of(completion, isDegraded(completion), tags);
    }

    /** 单篇日记的情绪分析。 */
    @Transactional(readOnly = true)
    public AiResultVO moodReport(LoginUser operator, Long diaryId) {
        DiaryDetail diary = requireOwnedDiary(operator.id(), diaryId);
        AiCompletion completion = call(AiScene.MOOD_REPORT, operator.id(), diaryId,
                MOOD_INSTRUCTION, diary.content());
        return AiResultVO.of(completion, isDegraded(completion));
    }

    /* ---------------- 内部 ---------------- */

    /**
     * 归属校验：日记不存在按 404，存在但不是本人的按 403。
     *
     * <p>这里直接用读模型的 {@code authorId} 判定，与列表查询共用同一份数据，
     * 不必再单独查一次归属表；语义上等价于 {@code ResourceOwnershipChecker}。
     */
    private DiaryDetail requireOwnedDiary(Long userId, Long diaryId) {
        DiaryDetail diary = diaryQueryPort.findDetail(diaryId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DIARY_NOT_FOUND));
        if (!userId.equals(diary.authorId())) {
            // 与日记模块保持一致：专属错误码，不泄露"这篇日记存在但属于别人"以外的信息
            throw new BusinessException(ErrorCode.DIARY_NOT_OWNED);
        }
        if (diary.content() == null || diary.content().isBlank()) {
            throw new BusinessException(ErrorCode.AI_NO_CONTENT);
        }
        return diary;
    }

    /**
     * 调用 AI 并落审计：成功记 token/耗时，失败记原因后抛出领域异常。
     *
     * <p>真实模型不可用时，降级由端口层的 {@code FallbackAiProvider} 完成 ——
     * 它对上层仍返回一个正常的 {@link AiCompletion}（只是 provider 标为 local-fallback），
     * 所以这里只有"连本地兜底都失败"这种极端情况才会走到 catch，不是常规路径。
     */
    private AiCompletion call(AiScene scene, Long userId, Long diaryId,
                              String instruction, String text) {
        try {
            AiCompletion completion = providerCall(scene, instruction, text);
            aiCallLogPort.record(userId, diaryId, scene, completion, true, null);
            return completion;
        } catch (AiProviderException ex) {
            aiCallLogPort.record(userId, diaryId, scene, null, false, ex.getMessage());
            throw new BusinessException(com.daytrace.domain.exception.ErrorCode.INTERNAL_ERROR,
                    "AI 服务暂时不可用：" + ex.getMessage());
        }
    }

    /** 单独抽出便于测试替换（也避免把端口异常和领域异常混在一个方法里）。 */
    private AiCompletion providerCall(AiScene scene, String instruction, String text) {
        return aiProvider.complete(scene, instruction, text);
    }

    /** 把"摘要/标签/情绪"三处共用的降级标识收敛为一次判断。 */
    private boolean isDegraded(AiCompletion completion) {
        return completion.provider().equals("local-fallback");
    }

    /** 解析逗号分隔的标签，去空、去重、限 5 个，防止模型输出失控。 */
    private List<String> parseTags(String content) {
        if (content == null || content.isBlank()) {
            return List.of();
        }
        return Arrays.stream(content.split("[,，、]"))
                .map(String::trim)
                .filter(s -> !s.isEmpty() && s.length() <= 12)
                .distinct()
                .limit(5)
                .toList();
    }
}
