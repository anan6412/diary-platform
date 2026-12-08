package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.TagVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.service.TagApplicationService;
import com.daytrace.interfaces.annotation.AuditLog;
import com.daytrace.interfaces.dto.R;
import com.daytrace.interfaces.dto.TagRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 标签管理接口（运营 / 管理员）。
 *
 * <p>与前台 {@link TagController}（{@code /api/tags}，只读、登录即可看）分开：
 * 前台那份的返回结构是给标签选择器用的，这里则是标签库的维护入口。
 * 路径分成 {@code /api/admin/tags} 是为了让权限边界在 URL 上就能看出来，
 * 和公告的 {@code /api/admin/announcements} 保持一致。
 *
 * <p><b>读也要求 {@code tag:manage}。</b> 前台已经有只读接口，
 * 管理端这份不额外开放给普通用户，避免出现"两个口子读同一份数据、权限口径却不同"。
 *
 * <p>三个写操作都记审计：标签是全站共用的分类维度，改一个名字会影响所有引用它的日记，
 * 谁在什么时候动了标签库必须可追溯。
 */
@Tag(name = "标签管理", description = "标签库的增删改（tag:manage）")
@RestController
@RequestMapping("/api/admin/tags")
@RequiredArgsConstructor
@Validated
@SecurityRequirement(name = "bearerAuth")
public class AdminTagController {

    private final TagApplicationService tagApplicationService;

    @Operation(summary = "标签库列表", description = "按 ID 升序全量返回，含未在前台展示的维护视角。")
    @GetMapping
    @PreAuthorize("hasPermission(null, 'tag:manage')")
    public R<List<TagVO>> list() {
        return R.ok(tagApplicationService.listAll());
    }

    @Operation(summary = "新建标签",
            description = "名字全站唯一，重名返回 40910。注意重名判断包含已删除的标签。")
    @PostMapping
    @PreAuthorize("hasPermission(null, 'tag:manage')")
    @AuditLog(module = "标签", action = "创建标签")
    public R<TagVO> create(@AuthenticationPrincipal LoginUser operator,
                           @Valid @RequestBody TagRequest request) {
        return R.ok(tagApplicationService.create(operator, request.name(), request.color()));
    }

    @Operation(summary = "修改标签", description = "改名 / 改色。ID 不变，已引用它的日记自动跟随。")
    @PutMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'tag:manage')")
    @AuditLog(module = "标签", action = "修改标签")
    public R<TagVO> update(@PathVariable Long id, @Valid @RequestBody TagRequest request) {
        return R.ok(tagApplicationService.update(id, request.name(), request.color()));
    }

    @Operation(summary = "删除标签",
            description = "软删除，同时清理日记关联。标签名会一直被占用，不能删了再用同名重建。")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'tag:manage')")
    @AuditLog(module = "标签", action = "删除标签")
    public R<Void> delete(@PathVariable Long id) {
        tagApplicationService.delete(id);
        return R.ok();
    }
}
