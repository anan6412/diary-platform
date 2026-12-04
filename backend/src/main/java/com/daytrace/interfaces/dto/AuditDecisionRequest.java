package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/**
 * 审核决定请求体。
 *
 * <p>{@code remark} 在通过时可空、驳回时必填 —— 这条规则放在应用层判断而不是注解，
 * 因为注解无法表达"取决于调用的是哪个接口"。<b>不要</b>为了省事在两个接口上加同一个
 * {@code @NotBlank}：通过审核时被迫写一句话，只会让人随手敲个"ok"。
 */
@Schema(description = "审核决定")
public record AuditDecisionRequest(
        @Schema(description = "审核意见 / 驳回理由，驳回时必填", example = "措辞不当，不适合公开展示")
        @Size(max = 500, message = "审核意见最多 500 字")
        String remark
) {

    public static AuditDecisionRequest empty() {
        return new AuditDecisionRequest(null);
    }
}
