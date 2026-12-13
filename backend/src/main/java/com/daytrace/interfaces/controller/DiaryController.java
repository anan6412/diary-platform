package com.daytrace.interfaces.controller;

import com.daytrace.application.command.DiaryCreateCommand;
import com.daytrace.application.command.DiaryUpdateCommand;
import com.daytrace.application.dto.DiaryDetailVO;
import com.daytrace.application.dto.DiarySummaryVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.service.DiaryApplicationService;
import com.daytrace.interfaces.annotation.AuditLog;
import com.daytrace.interfaces.annotation.RateLimit;
import com.daytrace.interfaces.dto.CreateDiaryRequest;
import com.daytrace.interfaces.dto.R;
import com.daytrace.interfaces.dto.UpdateDiaryRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 日记接口（作者视角）。
 *
 * <p><b>两种权限写法在这里都有，且不能互换</b>：
 * <ul>
 *   <li>改 / 删用资源级 {@code hasPermission(#id, 'diary', 'update:own')} ——
 *       它同时校验"有没有权限码"和"这条是不是他的"，在进入方法之前就把越权挡掉；</li>
 *   <li>创建 / 提交用能力级 {@code hasPermission(null, 'diary:create')} ——
 *       此时还没有具体资源可判，归属校验放在 Service 里（{@code assertOwnedBy}）。</li>
 * </ul>
 * 两者叠加形成两道防线：注解挡住绝大多数越权请求，Service 兜住"绕过注解直接调用"的场景。
 *
 * <p>六个写操作全部带审计注解。注意"删除"和"越权删除"都会留痕：
 * 后者被 {@code @PreAuthorize} 拦下、记为失败，正是安全审计最想看到的那一条。
 */
@Tag(name = "日记", description = "我的日记：增删改查、提交审核、撤回、转为私密")
@RestController
@RequestMapping("/api/diaries")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
public class DiaryController {

    private final DiaryApplicationService diaryApplicationService;

    @Operation(summary = "新建日记", description = "新建后一律为草稿；勾选公开也需要先提交审核。")
    @PostMapping
    @PreAuthorize("hasPermission(null, 'diary:create')")
    @AuditLog(module = "日记", action = "新建日记")
    @RateLimit(key = "diary:create", limit = 20, windowSeconds = 86400,
            message = "今天写的日记有点多，明天再来吧")
    public R<DiaryDetailVO> create(@AuthenticationPrincipal LoginUser operator,
                                   @Valid @RequestBody CreateDiaryRequest request) {
        DiaryCreateCommand command = new DiaryCreateCommand(
                request.title(), request.content(),
                request.diaryDate(), request.publicVisible(), request.tagIds());
        return R.ok(diaryApplicationService.create(operator, command));
    }

    @Operation(summary = "我的日记", description = "含草稿、待审、驳回等全部状态，只返回本人的数据。")
    @GetMapping
    @PreAuthorize("hasPermission(null, 'diary:read:own')")
    public R<PageResult<DiarySummaryVO>> mine(
            @AuthenticationPrincipal LoginUser operator,
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "10") int size,
            @Parameter(description = "标题/正文关键词") @RequestParam(required = false) String keyword,
            @Parameter(description = "状态：DRAFT/PENDING/PUBLISHED/REJECTED/TAKEN_DOWN/PRIVATE")
            @RequestParam(required = false) String status,
            @Parameter(description = "标签 ID") @RequestParam(required = false) Long tagId) {
        return R.ok(diaryApplicationService.listOwn(operator, page, size, keyword, status, tagId));
    }

    @Operation(summary = "公开日记流", description = "只含已发布且作者未收回的内容，按日记日期倒序。")
    @GetMapping("/public")
    @PreAuthorize("hasPermission(null, 'diary:read:public')")
    public R<PageResult<DiarySummaryVO>> publicFeed(
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "10") int size,
            @Parameter(description = "标题/正文关键词") @RequestParam(required = false) String keyword,
            @Parameter(description = "标签 ID") @RequestParam(required = false) Long tagId) {
        return R.ok(diaryApplicationService.publicFeed(page, size, keyword, tagId));
    }

    @Operation(summary = "日记详情",
            description = "作者本人、拥有 diary:read:all 的管理员、或任何能看到公开内容的人可访问。"
                    + "返回的 allowedActions 是状态机算出的当前可执行动作。")
    @GetMapping("/{id}")
    public R<DiaryDetailVO> detail(@AuthenticationPrincipal LoginUser operator,
                                   @PathVariable Long id) {
        return R.ok(diaryApplicationService.detail(operator, id));
    }

    @Operation(summary = "编辑日记", description = "仅作者本人，且只有草稿/驳回/私密状态可编辑。")
    @PutMapping("/{id}")
    @PreAuthorize("hasPermission(#id, 'diary', 'update:own')")
    @AuditLog(module = "日记", action = "编辑日记")
    public R<DiaryDetailVO> update(@AuthenticationPrincipal LoginUser operator,
                                   @PathVariable Long id,
                                   @Valid @RequestBody UpdateDiaryRequest request) {
        DiaryUpdateCommand command = new DiaryUpdateCommand(
                id, request.title(), request.content(),
                request.diaryDate(), request.publicVisible(), request.tagIds());
        return R.ok(diaryApplicationService.update(operator, command));
    }

    @Operation(summary = "删除日记", description = "逻辑删除，仅作者本人。")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasPermission(#id, 'diary', 'delete:own')")
    @AuditLog(module = "日记", action = "删除日记")
    public R<Void> delete(@AuthenticationPrincipal LoginUser operator, @PathVariable Long id) {
        diaryApplicationService.delete(operator, id);
        return R.ok();
    }

    @Operation(summary = "提交公开申请", description = "草稿/驳回/私密 → 待审核。")
    @PostMapping("/{id}/submit")
    @PreAuthorize("hasPermission(null, 'diary:submit')")
    @AuditLog(module = "日记", action = "提交审核")
    public R<DiaryDetailVO> submit(@AuthenticationPrincipal LoginUser operator, @PathVariable Long id) {
        return R.ok(diaryApplicationService.submit(operator, id));
    }

    @Operation(summary = "撤回申请", description = "待审核 → 草稿。")
    @PostMapping("/{id}/withdraw")
    @PreAuthorize("hasPermission(null, 'diary:submit')")
    @AuditLog(module = "日记", action = "撤回审核")
    public R<DiaryDetailVO> withdraw(@AuthenticationPrincipal LoginUser operator, @PathVariable Long id) {
        return R.ok(diaryApplicationService.withdraw(operator, id));
    }

    @Operation(summary = "转为私密", description = "已发布 → 私密，从公开流移除。")
    @PostMapping("/{id}/unpublish")
    @PreAuthorize("hasPermission(null, 'diary:submit')")
    @AuditLog(module = "日记", action = "转为私密")
    public R<DiaryDetailVO> unpublish(@AuthenticationPrincipal LoginUser operator, @PathVariable Long id) {
        return R.ok(diaryApplicationService.unpublish(operator, id));
    }
}
