package cn.kennylee.banyan.spring.gateway.autoconfigure;

import cn.kennylee.banyan.spring.gateway.cors.GatewayCorsSupport;
import cn.kennylee.banyan.spring.gateway.error.GatewayErrorWebExceptionHandler;
import cn.kennylee.banyan.spring.gateway.filter.GatewayRequestLogFilter;
import cn.kennylee.banyan.spring.gateway.support.TraceIdSource;
import cn.kennylee.banyan.spring.gateway.support.TraceModuleTraceIdSource;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.web.reactive.error.ErrorWebFluxAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.reactive.CorsWebFilter;

/**
 * 网关能力自动配置。
 *
 * @author kennylee
 * @since 0.1.0
 */
@AutoConfiguration(before = ErrorWebFluxAutoConfiguration.class)
@ConditionalOnClass(name = "org.springframework.cloud.gateway.filter.GlobalFilter")
@ConditionalOnProperty(prefix = "banyan.spring.gateway", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(GatewayProperties.class)
public class GatewayAutoConfiguration {

    /**
     * 网关请求/响应日志过滤器。
     *
     * @param properties    网关配置
     * @param traceIdSource traceId 取值入口
     * @return 日志过滤器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "banyan.spring.gateway.request-log",
            name = "enabled", havingValue = "true", matchIfMissing = true)
    public GatewayRequestLogFilter gatewayRequestLogFilter(GatewayProperties properties,
                                                           TraceIdSource traceIdSource) {
        return new GatewayRequestLogFilter(properties, traceIdSource);
    }

    /**
     * 网关跨域过滤器。
     *
     * @param properties 网关配置
     * @return 跨域过滤器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "banyan.spring.gateway.cors",
            name = "enabled", havingValue = "true")
    public CorsWebFilter gatewayCorsWebFilter(GatewayProperties properties) {
        return GatewayCorsSupport.createFilter(properties.getCors());
    }

    /**
     * 网关统一异常处理器。
     *
     * @param properties    网关配置
     * @param traceIdSource traceId 取值入口
     * @return 统一异常处理器
     */
    @Bean
    @ConditionalOnMissingBean(ErrorWebExceptionHandler.class)
    @ConditionalOnProperty(prefix = "banyan.spring.gateway.error-handler",
            name = "enabled", havingValue = "true", matchIfMissing = true)
    public GatewayErrorWebExceptionHandler gatewayErrorWebExceptionHandler(GatewayProperties properties,
                                                                           TraceIdSource traceIdSource) {
        return new GatewayErrorWebExceptionHandler(properties, traceIdSource);
    }

    /**
     * 存在 banyan-trace 时的 traceId 取值配置。
     *
     * @author kennylee
     * @since 0.1.0
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "cn.kennylee.banyan.trace.support.TraceExchange")
    static class TraceSourceConfiguration {

        /**
         * 基于 trace 模块的 traceId 取值入口。
         *
         * @return traceId 取值入口
         */
        @Bean
        @ConditionalOnMissingBean(TraceIdSource.class)
        TraceIdSource traceModuleTraceIdSource() {
            return new TraceModuleTraceIdSource();
        }
    }

    /**
     * 缺少 banyan-trace 时不启用 traceId 特性的配置。
     *
     * @author kennylee
     * @since 0.1.0
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnMissingClass("cn.kennylee.banyan.trace.support.TraceExchange")
    static class NoTraceSourceConfiguration {

        /**
         * 始终返回空的 traceId 取值入口。
         *
         * @return traceId 取值入口
         */
        @Bean
        @ConditionalOnMissingBean(TraceIdSource.class)
        TraceIdSource noTraceIdSource() {
            return exchange -> null;
        }
    }
}
