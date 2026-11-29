package com.daytrace.infrastructure.config;

import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.format.DateTimeFormatter;

/**
 * Jackson 全局配置。
 *
 * <p>{@code spring.jackson.date-format} 只对 {@code java.util.Date} 生效，{@code LocalDateTime}
 * 默认会被序列化成 ISO-8601（带 T，如 {@code 2026-11-29T22:30:00}）。前端不想为两种格式写两套解析，
 * 所以在这里统一成 {@code yyyy-MM-dd HH:mm:ss}。
 *
 * <p>反序列化用同一个格式：接收前端传来的时间串时不必再单独写 {@code @JsonFormat}。
 */
@Configuration
public class JacksonConfig {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer localDateTimeCustomizer() {
        return builder -> {
            builder.serializers(new LocalDateTimeSerializer(DATE_TIME_FORMATTER));
            builder.deserializers(new LocalDateTimeDeserializer(DATE_TIME_FORMATTER));
        };
    }
}
