package com.daytrace.interfaces.controller;

import com.daytrace.application.query.OperationLogItem;
import com.daytrace.application.query.OperationLogQuery;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.service.OperationLogService;
import com.daytrace.interfaces.dto.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 操作审计日志接口（后台）。
 *
 * <p><b>只读，且只有 {@code audit:log:view} 能看。</b>这条权限在种子数据里只给了 ADMIN：
 * 审计日志会记录"谁禁用了谁、谁改了什么权限"，属于管理员之间的互相监督材料。
 * 让运营能看管理员的操作，等于把监督关系反过来。
 *
 * <p>没有提供删除接口，也没有提供"清空"按钮 —— 见 {@code OperationLogService} 的说明。
 */
@Tag(name = "审计日志", description = "后台操作留痕查询：谁、什么时候、做了什么、成没成")
@RestController
@RequestMapping("/api/admin/operation-logs")
@RequiredArgsConstructor
@Validated
@SecurityRequirement(name = "bearerAuth")
public class AdminOperationLogController {

    private final OperationLogService operationLogService;

    @Operation(summary = "分页查询操作日志",
            description = "按发生时间倒序。可按模块、操作人、成功与否、关键词与时间范围筛选。"
                    + "关键词对请求路径、动作描述、操作人登录名做模糊匹配。")
    @GetMapping
    @PreAuthorize("hasPermission(null, 'audit:log:view')")
    public R<PageResult<OperationLogItem>> list(
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") @Min(1) int page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "20")
            @Min(1) @Max(100) int size,
            @Parameter(description = "业务模块，如「日记」「审核」") @RequestParam(required = false) String module,
            @Parameter(description = "操作人用户 ID") @RequestParam(required = false) Long userId,
            @Parameter(description = "true 只看成功，false 只看失败") @RequestParam(required = false) Boolean success,
            @Parameter(description = "关键词：请求路径/动作/登录名") @RequestParam(required = false) String keyword,
            @Parameter(description = "起始时间，ISO-8601，如 2026-12-06T00:00:00")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @Parameter(description = "结束时间，ISO-8601，与 from 传反会自动对调")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return R.ok(operationLogService.search(
                new OperationLogQuery(page, size, module, userId, success, keyword, from, to)));
    }

    @Operation(summary = "已出现过的模块名", description = "供筛选下拉使用，只返回实际有日志的模块。")
    @GetMapping("/modules")
    @PreAuthorize("hasPermission(null, 'audit:log:view')")
    public R<List<String>> modules() {
        return R.ok(operationLogService.modules());
    }
}
