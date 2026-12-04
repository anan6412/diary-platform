package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * 编辑日记请求体（全量覆盖）。
 *
 * <p>字段与新建完全一致，但单独建一个类型而不是复用：
 * 两者将来会分化（例如新建可以带"草稿模板 ID"，编辑不可以），
 * 提前合并只会让后面加字段时互相牵制。
 */
@Schema(description = "编辑日记")
public record UpdateDiaryRequest(
        @Schema(description = "标题，最多 100 字")
        @NotBlank(message = "标题不能为空")
        @Size(max = 100, message = "标题最多 100 个字")
        String title,

        @Schema(description = "正文，最多 20000 字")
        @NotBlank(message = "正文不能为空")
        @Size(max = 20000, message = "正文最多 20000 个字")
        String content,

        @Schema(description = "日记归属日期")
        @PastOrPresent(message = "日记日期不能晚于今天")
        LocalDate diaryDate,

        @Schema(description = "是否希望公开")
        Boolean publicVisible,

        @Schema(description = "标签 ID（覆盖式，传空数组表示清空）")
        @Size(max = 5, message = "最多选择 5 个标签")
        List<Long> tagIds
) {
}
