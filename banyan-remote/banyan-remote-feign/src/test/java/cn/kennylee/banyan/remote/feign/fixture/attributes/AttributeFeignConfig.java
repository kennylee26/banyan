package cn.kennylee.banyan.remote.feign.fixture.attributes;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 客户端级 Feign 配置。
 *
 * @author kennylee
 * @since 0.1.0
 */
@Configuration(proxyBeanMethods = false)
public class AttributeFeignConfig {

    /**
     * 标记 bean，用于验证配置类被注册到客户端子上下文。
     *
     * @return 标记
     */
    @Bean
    public String attributeMarker() {
        return "attribute-marker";
    }
}
