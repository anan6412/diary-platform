package com.daytrace.infrastructure.persistence.repository;

import com.daytrace.application.port.ResourceOwnershipChecker;
import com.daytrace.infrastructure.persistence.mapper.ResourceOwnershipMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 资源归属校验实现。
 *
 * <p>未注册的资源类型一律返回 {@code false}，这是刻意选择的"默认拒绝"：
 * 新增了资源却忘了注册，表现是"接口 403"而不是"所有人都能改别人的数据"。
 * 前者是开发期就能发现的 bug，后者是安全事故。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ResourceOwnershipCheckerImpl implements ResourceOwnershipChecker {

    private static final String RESOURCE_DIARY = "diary";

    private final ResourceOwnershipMapper ownershipMapper;

    @Override
    public boolean isOwnedBy(String resourceType, Long resourceId, Long userId) {
        if (resourceType == null || resourceId == null || userId == null) {
            return false;
        }
        return switch (resourceType) {
            case RESOURCE_DIARY -> ownershipMapper.countDiaryOwnedBy(resourceId, userId) > 0;
            default -> {
                log.warn("未注册归属校验的资源类型：{}（已按拒绝处理）", resourceType);
                yield false;
            }
        };
    }
}
