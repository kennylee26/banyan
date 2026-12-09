package cn.kennylee.banyan.thirdparty.autoconfigure;

import cn.kennylee.banyan.thirdparty.client.ThirdPartyClientFactory;
import cn.kennylee.banyan.thirdparty.json.ThirdPartyJsonCodec;
import cn.kennylee.banyan.thirdparty.transport.ExchangeHttpClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.FilteredClassLoader;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 缺必需类时跳过装配并告警的测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ThirdPartyMissingClassAutoConfigurationTest {

    /** 上下文运行器。 */
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ThirdPartyAutoConfiguration.class,
                    ThirdPartyMissingClassAutoConfiguration.class));

    /** 缺 JSON 数据绑定类：启动成功、bean 不存在。 */
    @Test
    void missingJacksonSkipsAssembly() {
        // when
        runner.withClassLoader(new FilteredClassLoader("com.fasterxml.jackson.databind.ObjectMapper"))
                .run(context -> {

                    // then
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(ThirdPartyJsonCodec.class);
                    assertThat(context).doesNotHaveBean(ThirdPartyClientFactory.class);
                });
    }

    /** 缺 JSON 数据绑定类时不注册默认传输。 */
    @Test
    void missingJacksonSkipsTransportToo() {
        // when
        runner.withClassLoader(new FilteredClassLoader("com.fasterxml.jackson.databind.ObjectMapper"))
                .run(context -> {

                    // then
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(ExchangeHttpClient.class);
                });
    }

    /** 类齐全时正常装配。 */
    @Test
    void classpathCompleteAssemblesNormally() {
        // when
        runner.run(context -> {

            // then
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(ThirdPartyJsonCodec.class);
            assertThat(context).hasSingleBean(ThirdPartyClientFactory.class);
        });
    }

    /** 缺类场景下应用仍可启动（不因缺类失败）。 */
    @Test
    void applicationStartsWithoutJackson() {
        // when
        runner.withClassLoader(new FilteredClassLoader("com.fasterxml.jackson.databind.ObjectMapper"))
                .run(context -> assertThat(context.getStartupFailure()).isNull());
    }
}
