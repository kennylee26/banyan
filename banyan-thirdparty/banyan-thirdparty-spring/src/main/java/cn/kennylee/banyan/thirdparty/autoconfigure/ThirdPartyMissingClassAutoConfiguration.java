package cn.kennylee.banyan.thirdparty.autoconfigure;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

/**
 * 缺少必需依赖类时只打 WARN，不注册任何 bean，应用正常启动。
 *
 * @author kennylee
 * @since 0.1.0
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "banyan.thirdparty", name = "enabled", matchIfMissing = true)
public class ThirdPartyMissingClassAutoConfiguration {

    /** 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(ThirdPartyMissingClassAutoConfiguration.class);

    /**
     * 输出跳过告警。
     *
     * @param component 缺失的能力名
     */
    private static void warn(String component) {
        log.warn(Messages.get(ErrorCode.AUTO_CONFIG_SKIPPED, component,
                "banyan-thirdparty-spring"));
    }

    /**
     * 缺少 JSON 数据绑定能力。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnMissingClass("com.fasterxml.jackson.databind.ObjectMapper")
    static class JacksonMissing {

        /**
         * 构造实例并告警。
         */
        JacksonMissing() {
            warn("Jackson");
        }
    }

    /**
     * 缺少自动配置基础设施能力。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnMissingClass("org.springframework.boot.autoconfigure.AutoConfiguration")
    static class AutoConfigurationMissing {

        /**
         * 构造实例并告警。
         */
        AutoConfigurationMissing() {
            warn("Spring Boot AutoConfiguration");
        }
    }
}
