package cn.kennylee.banyan.spring.gateway.autoconfigure;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

/**
 * 缺少 Spring Cloud Gateway 核心类时跳过装配并告警，应用正常启动。
 *
 * @author kennylee
 * @since 0.1.0
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(prefix = "banyan.spring.gateway", name = "enabled", matchIfMissing = true)
public class GatewayMissingClassAutoConfiguration {

    /**
     * 缺少 Spring Cloud Gateway 核心类。
     *
     * @author kennylee
     * @since 0.1.0
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnMissingClass("org.springframework.cloud.gateway.filter.GlobalFilter")
    static class SpringCloudGatewayMissing {

        /**
         * 构造实例并告警。
         */
        SpringCloudGatewayMissing() {
            log.warn(Messages.get(ErrorCode.AUTO_CONFIG_SKIPPED, "Spring Cloud Gateway", "banyan-spring-gateway"));
        }
    }
}
