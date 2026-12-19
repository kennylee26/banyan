package cn.kennylee.banyan.spring.gateway.cors;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;
import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayProperties;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.ArrayList;
import java.util.List;

/**
 * 网关跨域过滤器构造：单一全局配置、启动期校验凭据与通配来源组合。
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class GatewayCorsSupport {

    /** 统一作用于全部路径的匹配模式。 */
    private static final String ALL_PATHS = "/**";

    /** 通配值（来源或方法）。 */
    private static final String WILDCARD = "*";

    private GatewayCorsSupport() {
    }

    /**
     * 按配置构造跨域过滤器。
     *
     * @param cors 跨域配置
     * @return 跨域过滤器
     * @throws IllegalStateException 允许携带凭据时来源包含通配值
     */
    public static CorsWebFilter createFilter(GatewayProperties.Cors cors) {
        validate(cors);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration(ALL_PATHS, toConfiguration(cors));
        return new CorsWebFilter(source);
    }

    private static void validate(GatewayProperties.Cors cors) {
        if (cors.isAllowCredentials() && cors.getAllowedOrigins().contains(WILDCARD)) {
            throw new IllegalStateException(Messages.get(ErrorCode.SPRING_GATEWAY_CORS_CREDENTIALS_WILDCARD));
        }
    }

    private static CorsConfiguration toConfiguration(GatewayProperties.Cors cors) {
        CorsConfiguration configuration = new CorsConfiguration();
        if (!cors.getAllowedOrigins().isEmpty()) {
            configuration.setAllowedOrigins(new ArrayList<>(cors.getAllowedOrigins()));
        }
        if (!cors.getAllowedOriginPatterns().isEmpty()) {
            configuration.setAllowedOriginPatterns(new ArrayList<>(cors.getAllowedOriginPatterns()));
        }
        configuration.setAllowedMethods(cors.getAllowedMethods().isEmpty()
                ? List.of(WILDCARD) : new ArrayList<>(cors.getAllowedMethods()));
        if (!cors.getAllowedHeaders().isEmpty()) {
            configuration.setAllowedHeaders(new ArrayList<>(cors.getAllowedHeaders()));
        }
        configuration.setAllowCredentials(cors.isAllowCredentials());
        configuration.setMaxAge(cors.getMaxAge().toSeconds());
        return configuration;
    }
}
