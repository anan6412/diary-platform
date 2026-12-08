package com.daytrace.interfaces.controller;

import com.daytrace.application.query.OpsOverview;
import com.daytrace.application.service.StatsService;
import com.daytrace.interfaces.dto.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 运营统计接口。
 *
 * <p>权限 {@code stats:view} 在播种数据里只给了 OPERATOR 与 ADMIN：
 * 审核员关心的是队列，不是增长曲线；普通用户更不该看到全站总量。
 *
 * <p>只做读，没有写 —— 统计是派生的，不需要也不应该被"编辑"。
 */
@Tag(name = "运营统计", description = "平台概览与近 N 天新增趋势")
@RestController
@RequestMapping("/api/admin/stats")
@RequiredArgsConstructor
@Validated
@SecurityRequirement(name = "bearerAuth")
public class AdminStatsController {

    private final StatsService statsService;

    @Operation(summary = "运营概览",
            description = "日记/用户/举报/公告的存量计数 + 近 N 天每日新增日记。"
                    + "趋势日期连续，缺失的日期补 0，前端可直接画折线。")
    @GetMapping("/overview")
    @PreAuthorize("hasPermission(null, 'stats:view')")
    public R<OpsOverview> overview(
            @Parameter(description = "趋势天数，1~30，默认 7")
            @RequestParam(defaultValue = "7") @Min(1) @Max(30) int days) {
        return R.ok(statsService.overview(days));
    }
}
