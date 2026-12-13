package cn.kennylee.banyan.spring.configencryption;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.Ordered;

/**
 * 补扫 Environment 装配之后才注入的配置源。
 *
 * <p>老式 Spring Cloud bootstrap 的远程配置源由 {@code PropertySourceBootstrapConfiguration}
 * 在 {@code ApplicationContextInitializer} 阶段注入，order 为
 * {@code Ordered.HIGHEST_PRECEDENCE + 10}，晚于所有 EPP——EPP 抓不到它们。
 * 本初始化器取更小的 order，在它之前再跑一次同一段扫描逻辑。</p>
 *
 * <p>排序用常量表达而不是引入 {@code spring-cloud-context} 依赖：那个类只在老式 bootstrap 下出现，
 * 为排序引一个第三方依赖不划算。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public class ConfigEncryptionBootstrapInitializer
        implements ApplicationContextInitializer<ConfigurableApplicationContext>, Ordered {

    /**
     * {@code PropertySourceBootstrapConfiguration} 的 order，取自 spring-cloud-context。
     * 本初始化器必须早于它。
     */
    static final int BOOTSTRAP_INJECTION_ORDER = Ordered.HIGHEST_PRECEDENCE + 10;

    /** 本初始化器的 order：比 bootstrap 注入者早一步。 */
    static final int ORDER = BOOTSTRAP_INJECTION_ORDER - 1;

    @Override
    public void initialize(ConfigurableApplicationContext applicationContext) {
        ConfigEncryptionEnvironmentPostProcessor.apply(applicationContext.getEnvironment());
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
