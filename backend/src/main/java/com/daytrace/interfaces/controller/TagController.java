package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.TagVO;
import com.daytrace.application.service.TagApplicationService;
import com.daytrace.interfaces.dto.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 标签接口（只读）。
 *
 * <p>标签库是有限集合，一次全量返回，前端缓存起来即可。
 * 加一个 {@code isAuthenticated} 而不是完全公开：标签本身不敏感，但也没必要对未登录者开放。
 */
@Tag(name = "标签", description = "标签库查询")
@RestController
@RequestMapping("/api/tags")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
public class TagController {

    private final TagApplicationService tagApplicationService;

    @Operation(summary = "全部标签", description = "写日记时的标签选择器数据源，按 ID 升序。")
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public R<List<TagVO>> list() {
        return R.ok(tagApplicationService.listAll());
    }
}
