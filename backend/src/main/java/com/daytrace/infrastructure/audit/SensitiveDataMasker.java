package com.daytrace.infrastructure.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 请求参数脱敏器。
 *
 * <p><b>这是审计功能里最不能出错的一段。</b>审计日志的目的是追溯，不是收集凭据：
 * 一旦密码、令牌被原样写进 {@code detail}，这张表就从"安全资产"变成"泄露源"——
 * 有数据库读权限的人就能直接拿去登录，而且日志通常比业务表被更多人查看。
 *
 * <p>策略分三层，宁可多遮不可漏遮：
 * <ol>
 *   <li>字段名归一化（转小写、去掉 {@code _} 和 {@code -}），避免 {@code new_password}
 *       这类写法绕过精确匹配；</li>
 *   <li>精确命中一组固定字段名（{@code pwd}、{@code authorization} 等）；</li>
 *   <li>再做子串命中（含 {@code password}/{@code token}/{@code secret}/{@code credential}），
 *       覆盖 {@code refreshToken}、{@code apiKey}、{@code oldPassword} 这些衍生写法。</li>
 * </ol>
 *
 * <p>代价是 {@code tokenVersion} 这类无害字段也会被遮成 {@code ***}。
 * 这是有意接受的误伤：审计日志少一个字段不影响追责，多一个密码就是事故。
 *
 * <p>用 {@code ***} 而不是删除字段，是为了让读日志的人知道"这里原本有值"，
 * 而不是误以为前端没传。
 */
@Component
@RequiredArgsConstructor
public class SensitiveDataMasker {

    /** 子串命中表：字段名里出现任意一个就遮掉。 */
    private static final List<String> SENSITIVE_FRAGMENTS =
            List.of("password", "passwd", "secret", "token", "credential", "apikey");

    /** 归一化后精确命中表：这些名字不含上面的子串，但同样是凭据。 */
    private static final Set<String> SENSITIVE_EXACT =
            Set.of("pwd", "oldpwd", "newpwd", "authorization", "auth", "sign", "signature");

    private static final String MASK = "***";

    private final ObjectMapper objectMapper;

    /**
     * 把任意请求体对象转成已脱敏的 JSON 树。
     *
     * @throws IllegalArgumentException 对象无法被 Jackson 序列化时（由调用方降级处理）
     */
    public JsonNode toMaskedNode(Object value) {
        return mask(objectMapper.valueToTree(value));
    }

    /**
     * 就地脱敏：对象节点里命中的字段值替换成 {@code ***}，数组与嵌套对象递归处理。
     */
    public JsonNode mask(JsonNode node) {
        if (node instanceof ObjectNode object) {
            // 先收集字段名再改值：直接边遍历边 put 会触发 ConcurrentModificationException
            List<String> fieldNames = new ArrayList<>();
            object.fieldNames().forEachRemaining(fieldNames::add);
            for (String field : fieldNames) {
                if (isSensitive(field)) {
                    object.put(field, MASK);
                } else {
                    mask(object.get(field));
                }
            }
        } else if (node instanceof ArrayNode array) {
            array.forEach(this::mask);
        }
        return node;
    }

    /**
     * 字段名是否属于凭据类字段。
     */
    public boolean isSensitive(String fieldName) {
        if (fieldName == null || fieldName.isEmpty()) {
            return false;
        }
        String normalized = fieldName.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
        if (SENSITIVE_EXACT.contains(normalized)) {
            return true;
        }
        for (String fragment : SENSITIVE_FRAGMENTS) {
            if (normalized.contains(fragment)) {
                return true;
            }
        }
        return false;
    }
}
