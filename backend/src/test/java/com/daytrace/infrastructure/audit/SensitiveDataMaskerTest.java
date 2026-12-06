package com.daytrace.infrastructure.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 脱敏器测试。
 *
 * <p>这组用例守的是一条底线：<b>密码不许进审计表</b>。它不是"功能测试"，
 * 而是安全测试 —— 任何一条失败都意味着真实用户凭据会被写进一张只读日志表，
 * 而这张表通常比业务表被更多人查看。
 */
class SensitiveDataMaskerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SensitiveDataMasker masker = new SensitiveDataMasker(objectMapper);

    @Test
    @DisplayName("password 字段被替换成 ***，同级无害字段原样保留")
    void masksPasswordField() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", "alice");
        body.put("password", "User@123");
        body.put("age", 18);

        JsonNode masked = masker.toMaskedNode(body);

        assertEquals("***", masked.get("password").asText());
        assertEquals("alice", masked.get("username").asText());
        assertEquals(18, masked.get("age").asInt());
    }

    @Test
    @DisplayName("衍生写法同样命中：new_password / refreshToken / apiKey / authorization / pwd")
    void masksDerivedFieldNames() {
        assertTrue(masker.isSensitive("new_password"), "下划线写法");
        assertTrue(masker.isSensitive("new-password"), "连字符写法");
        assertTrue(masker.isSensitive("newPassword"), "驼峰写法");
        assertTrue(masker.isSensitive("refreshToken"));
        assertTrue(masker.isSensitive("apiKey"));
        assertTrue(masker.isSensitive("authorization"));
        assertTrue(masker.isSensitive("pwd"));
        assertTrue(masker.isSensitive("clientSecret"));
    }

    @Test
    @DisplayName("正常业务字段不被误伤：username / title / content / email")
    void keepsHarmlessFields() {
        assertFalse(masker.isSensitive("username"), "username 含 password 才算误伤，实际不含");
        assertFalse(masker.isSensitive("title"));
        assertFalse(masker.isSensitive("content"));
        assertFalse(masker.isSensitive("email"));
        assertFalse(masker.isSensitive("remark"));
        assertFalse(masker.isSensitive(null));
        assertFalse(masker.isSensitive(""));
    }

    @Test
    @DisplayName("嵌套对象里的凭据字段一样要遮")
    void masksNestedObjects() {
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("nickname", "小安");
        profile.put("secretKey", "sk-live-123");

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", "alice");
        body.put("profile", profile);

        JsonNode masked = masker.toMaskedNode(body);

        assertEquals("***", masked.get("profile").get("secretKey").asText());
        assertEquals("小安", masked.get("profile").get("nickname").asText());
    }

    @Test
    @DisplayName("数组里的对象逐个脱敏，不是只处理第一个")
    void masksObjectsInsideArrays() {
        Map<String, Object> first = Map.of("token", "abc", "name", "一");
        Map<String, Object> second = Map.of("token", "def", "name", "二");

        JsonNode masked = masker.toMaskedNode(List.of(first, second));

        assertTrue(masked.isArray());
        assertEquals(2, masked.size());
        assertEquals("***", masked.get(0).get("token").asText());
        assertEquals("***", masked.get(1).get("token").asText());
        assertEquals("一", masked.get(0).get("name").asText());
        assertEquals("二", masked.get(1).get("name").asText());
    }

    @Test
    @DisplayName("脱敏作用于序列化副本，不修改调用方传入的原对象")
    void doesNotMutateSource() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("password", "User@123");

        masker.toMaskedNode(body);

        assertEquals("User@123", body.get("password"),
                "原对象被改会导致后续业务逻辑拿到 *** 当作密码");
    }
}
