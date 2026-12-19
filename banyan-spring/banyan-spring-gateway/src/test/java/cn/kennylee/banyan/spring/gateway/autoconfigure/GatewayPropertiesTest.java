package cn.kennylee.banyan.spring.gateway.autoconfigure;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 网关配置默认值与绑定测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class GatewayPropertiesTest {

    /** 默认值。 */
    @Test
    void hasSensibleDefaults() {
        // given
        GatewayProperties properties = new GatewayProperties();

        // when
        assertThat(properties.isEnabled()).isTrue();
        assertThat(properties.getRequestLog().isEnabled()).isTrue();
        assertThat(properties.getRequestLog().getOrder()).isEqualTo(-20000);
        assertThat(properties.getRequestLog().getSlowThreshold()).isEqualTo(Duration.ofSeconds(20));
        assertThat(properties.getRequestLog().getMaxRequestBodyLength()).isEqualTo(262144L);
        assertThat(properties.getRequestLog().getLogging().isMaskSensitive()).isTrue();
        assertThat(properties.getRequestLog().getLogging().getMaskedHeaders())
                .containsExactly("Authorization", "Cookie", "Set-Cookie");
        assertThat(properties.getRequestLog().getLogging().getMaxBodyLength()).isEqualTo(2048);
        assertThat(properties.getCors().isEnabled()).isFalse();
        assertThat(properties.getCors().getAllowedOrigins()).isEmpty();
        assertThat(properties.getCors().isAllowCredentials()).isFalse();
        assertThat(properties.getCors().getMaxAge()).isEqualTo(Duration.ofSeconds(1800));
        assertThat(properties.getErrorHandler().isEnabled()).isTrue();
    }

    /** 属性可绑定。 */
    @Test
    void bindsCustomValues() {
        // given
        Map<String, String> values = Map.ofEntries(
                Map.entry("banyan.spring.gateway.enabled", "false"),
                Map.entry("banyan.spring.gateway.request-log.enabled", "false"),
                Map.entry("banyan.spring.gateway.request-log.order", "100"),
                Map.entry("banyan.spring.gateway.request-log.slow-threshold", "5s"),
                Map.entry("banyan.spring.gateway.request-log.max-request-body-length", "-1"),
                Map.entry("banyan.spring.gateway.request-log.logging.mask-sensitive", "false"),
                Map.entry("banyan.spring.gateway.request-log.logging.masked-headers", "X-Secret"),
                Map.entry("banyan.spring.gateway.request-log.logging.ignored-headers", "X-Ignored"),
                Map.entry("banyan.spring.gateway.request-log.logging.max-body-length", "1024"),
                Map.entry("banyan.spring.gateway.cors.enabled", "true"),
                Map.entry("banyan.spring.gateway.cors.allowed-origins", "https://a.example,https://b.example"),
                Map.entry("banyan.spring.gateway.cors.allowed-origin-patterns", "https://*.example"),
                Map.entry("banyan.spring.gateway.cors.allowed-methods", "GET,POST"),
                Map.entry("banyan.spring.gateway.cors.allowed-headers", "X-Tenant"),
                Map.entry("banyan.spring.gateway.cors.allow-credentials", "true"),
                Map.entry("banyan.spring.gateway.cors.max-age", "60s"),
                Map.entry("banyan.spring.gateway.error-handler.enabled", "false"));

        // when
        GatewayProperties properties = new Binder(new MapConfigurationPropertySource(values))
                .bind("banyan.spring.gateway", Bindable.of(GatewayProperties.class))
                .get();

        // then
        assertThat(properties.isEnabled()).isFalse();
        assertThat(properties.getRequestLog().isEnabled()).isFalse();
        assertThat(properties.getRequestLog().getOrder()).isEqualTo(100);
        assertThat(properties.getRequestLog().getSlowThreshold()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.getRequestLog().getMaxRequestBodyLength()).isEqualTo(-1L);
        assertThat(properties.getRequestLog().getLogging().isMaskSensitive()).isFalse();
        assertThat(properties.getRequestLog().getLogging().getMaskedHeaders()).isEqualTo(List.of("X-Secret"));
        assertThat(properties.getRequestLog().getLogging().getIgnoredHeaders()).isEqualTo(List.of("X-Ignored"));
        assertThat(properties.getRequestLog().getLogging().getMaxBodyLength()).isEqualTo(1024);
        assertThat(properties.getCors().isEnabled()).isTrue();
        assertThat(properties.getCors().getAllowedOrigins())
                .isEqualTo(List.of("https://a.example", "https://b.example"));
        assertThat(properties.getCors().getAllowedOriginPatterns()).isEqualTo(List.of("https://*.example"));
        assertThat(properties.getCors().getAllowedMethods()).isEqualTo(List.of("GET", "POST"));
        assertThat(properties.getCors().getAllowedHeaders()).isEqualTo(List.of("X-Tenant"));
        assertThat(properties.getCors().isAllowCredentials()).isTrue();
        assertThat(properties.getCors().getMaxAge()).isEqualTo(Duration.ofSeconds(60));
        assertThat(properties.getErrorHandler().isEnabled()).isFalse();
    }
}
