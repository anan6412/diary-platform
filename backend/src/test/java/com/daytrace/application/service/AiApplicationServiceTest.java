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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AI 用例测试。
 *
 * <p>重点不在“能不能调模型”（那是端口的事，已 mock），而在这三条业务铁律：
 * <ol>
 *   <li><b>数据归属</b>：只能处理自己的日记 —— 越权必须被拦，这是任务书必测场景；</li>
 *   <li><b>失败不降级</b>：真实 API 失败就返回 503，绝不用本地拼出的结果冒充大模型；</li>
 *   <li><b>调用必审计</b>：成功记 token、失败记原因，一次调用一条记录。</li>
 * </ol>
 */
@ExtendWith(MockitoExtension.class)
class AiApplicationServiceTest {

    private static final Long ME = 100L;
    private static final Long OTHER = 200L;
    private static final Long DIARY_ID = 1000L;

    @Mock
    private DiaryQueryPort diaryQueryPort;

    @Mock
    private AiProvider aiProvider;

    @Mock
    private AiCallLogPort aiCallLogPort;

    @InjectMocks
    private AiApplicationService service;

    private LoginUser me() {
        return new LoginUser(ME, "alice", List.of("USER"), List.of("ai:summary"), "jti", 0L);
    }

    private DiaryDetail myDiary() {
        return diary(ME, "今天去跑步了，很开心，还吃了美食。");
    }

    private DiaryDetail diary(Long authorId, String content) {
        return new DiaryDetail(DIARY_ID, authorId, "标题", content, null, null,
                "PUBLISHED", false, LocalDate.now(), 20, List.of(),
                LocalDateTime.now(), LocalDateTime.now(), LocalDateTime.now());
    }

    private AiCompletion realCompletion() {
        return new AiCompletion("今天跑步很开心。", "qwen", "qwen3.7-plus", 10, 20, 123L);
    }

    @Test
    @DisplayName("摘要成功：返回真实模型结果，审计记一条成功")
    void summarySuccess() {
        when(diaryQueryPort.findDetail(DIARY_ID)).thenReturn(Optional.of(myDiary()));
        when(aiProvider.complete(eq(AiScene.SUMMARY), any(), any())).thenReturn(realCompletion());

        AiResultVO result = service.summary(me(), DIARY_ID);

        assertEquals("今天跑步很开心。", result.content());
        assertEquals("qwen", result.provider());
        assertEquals("qwen3.7-plus", result.model());
        verify(aiCallLogPort).record(eq(ME), eq(DIARY_ID), eq(AiScene.SUMMARY),
                any(AiCompletion.class), eq(true), eq(null));
    }

    @Test
    @DisplayName("越权：AI 处理他人日记被拒绝，且不调用模型、不记调用审计")
    void rejectsOtherUsersDiary() {
        when(diaryQueryPort.findDetail(DIARY_ID)).thenReturn(Optional.of(diary(OTHER, "别人的正文")));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.summary(me(), DIARY_ID));

        assertEquals(ErrorCode.DIARY_NOT_OWNED, ex.getErrorCode());
        verify(aiProvider, never()).complete(any(), any(), any());
        verify(aiCallLogPort, never()).record(any(), any(), any(), any(), anyBoolean(), any());
    }

    @Test
    @DisplayName("日记不存在：抛 DIARY_NOT_FOUND")
    void diaryNotFound() {
        when(diaryQueryPort.findDetail(DIARY_ID)).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.summary(me(), DIARY_ID));

        assertEquals(ErrorCode.DIARY_NOT_FOUND, ex.getErrorCode());
    }

    @Test
    @DisplayName("正文为空：拒绝调用，避免在空文本上浪费模型额度")
    void rejectsBlankContent() {
        when(diaryQueryPort.findDetail(DIARY_ID)).thenReturn(Optional.of(diary(ME, "   ")));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.summary(me(), DIARY_ID));

        assertEquals(ErrorCode.AI_NO_CONTENT, ex.getErrorCode());
        verify(aiProvider, never()).complete(any(), any(), any());
    }

    @Test
    @DisplayName("模型调用失败：抛 AI_UNAVAILABLE，不做本地降级，审计记录失败原因")
    void providerFailureIsAudited() {
        when(diaryQueryPort.findDetail(DIARY_ID)).thenReturn(Optional.of(myDiary()));
        when(aiProvider.complete(eq(AiScene.SUMMARY), any(), any()))
                .thenThrow(new AiProviderException("上游超时"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.summary(me(), DIARY_ID));

        assertEquals(ErrorCode.AI_UNAVAILABLE, ex.getErrorCode());
        ArgumentCaptor<String> reason = ArgumentCaptor.forClass(String.class);
        verify(aiCallLogPort).record(eq(ME), eq(DIARY_ID), eq(AiScene.SUMMARY),
                eq(null), eq(false), reason.capture());
        assertTrue(reason.getValue().contains("超时"));
    }

    @Test
    @DisplayName("未配置 API Key：明确报 503，不返回任何伪装的本地结果")
    void missingApiKeyIsReportedAsUnavailable() {
        when(diaryQueryPort.findDetail(DIARY_ID)).thenReturn(Optional.of(myDiary()));
        when(aiProvider.complete(eq(AiScene.SUMMARY), any(), any()))
                .thenThrow(new AiProviderException("未配置 AI API Key，请在环境变量中设置 DASHSCOPE_API_KEY"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.summary(me(), DIARY_ID));

        assertEquals(ErrorCode.AI_UNAVAILABLE, ex.getErrorCode());
        ArgumentCaptor<String> reason = ArgumentCaptor.forClass(String.class);
        verify(aiCallLogPort).record(eq(ME), eq(DIARY_ID), eq(AiScene.SUMMARY),
                eq(null), eq(false), reason.capture());
        assertTrue(reason.getValue().contains("DASHSCOPE_API_KEY"));
    }

    @Test
    @DisplayName("标签推荐：解析逗号分隔输出，去空去重并最多保留 5 个")
    void suggestTagsParsesAndDeduplicates() {
        when(diaryQueryPort.findDetail(DIARY_ID)).thenReturn(Optional.of(myDiary()));
        when(aiProvider.complete(eq(AiScene.TAG_SUGGEST), any(), any())).thenReturn(
                new AiCompletion("学习, 学习,，运动,美食,,旅行,心情,生活,多余标签",
                        "qwen", "qwen3.7-plus", 10, 20, 100L));

        AiResultVO result = service.suggestTags(me(), DIARY_ID);

        assertEquals(List.of("学习", "运动", "美食", "旅行", "心情"), result.tags());
        verify(aiCallLogPort).record(eq(ME), eq(DIARY_ID), eq(AiScene.TAG_SUGGEST),
                any(AiCompletion.class), eq(true), eq(null));
    }
}
