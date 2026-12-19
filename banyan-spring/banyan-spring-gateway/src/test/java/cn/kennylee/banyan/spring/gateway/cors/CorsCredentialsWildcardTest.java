package cn.kennylee.banyan.spring.gateway.cors;

import cn.kennylee.banyan.commons.error.Messages;
import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayAutoConfiguration;
import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayMissingClassAutoConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.cors.reactive.CorsWebFilter;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 凭据与通配来源组合校验测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class CorsCredentialsWildcardTest {

    private Locale previousLocale;

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    GatewayAutoConfiguration.class, GatewayMissingClassAutoConfiguration.class));

    @BeforeEach
    void fixLocale() {
        previousLocale = Messages.getLocale();
        Messages.setLocale(Locale.SIMPLIFIED_CHINESE);
    }

    @AfterEach
    void restoreLocale() {
        Messages.setLocale(previousLocale);
    }

    /** 凭据为 true 且来源为 * 时启动失败，错误信息指明组合非法。 */
    @Test
    void failsStartupForCredentialsWithWildcardOrigin() {
        // when
        runner.withPropertyValues(
                        "banyan.spring.gateway.cors.enabled=true",
                        "banyan.spring.gateway.cors.allowed-origins[0]=*",
                        "banyan.spring.gateway.cors.allow-credentials=true")
                .run(context -> {
                    // then
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).rootCause()
                            .hasMessageContaining("跨域配置组合非法")
                            .hasMessageContaining("allow-credentials")
                            .hasMessageContaining("allowed-origins");
                });
    }

    /** 凭据为 true 且来源明确时正常启动。 */
    @Test
    void startsForCredentialsWithExplicitOrigins() {
        // when
        runner.withPropertyValues(
                        "banyan.spring.gateway.cors.enabled=true",
                        "banyan.spring.gateway.cors.allowed-origins[0]=https://a.example.com",
                        "banyan.spring.gateway.cors.allow-credentials=true")
                .run(context -> {
                    // then
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(CorsWebFilter.class);
                });
    }
}
