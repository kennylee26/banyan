package cn.kennylee.banyan.thirdparty.autoconfigure;

import cn.kennylee.banyan.thirdparty.client.ThirdPartyClientFactory;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.retry.RetrySettings;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 配置项默认值与校验测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ThirdPartyPropertiesTest {

    /** 上下文运行器。 */
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ThirdPartyAutoConfiguration.class));

    /** 全部默认值与 spec 一致。 */
    @Test
    void defaultsMatchSpec() {
        // when
        runner.run(context -> {
            ThirdPartyProperties properties = context.getBean(ThirdPartyProperties.class);

            assertThat(properties.isEnabled()).isTrue();
            assertThat(properties.getConnectTimeout()).isEqualTo(Duration.ofSeconds(3));
            assertThat(properties.getReadTimeout()).isEqualTo(Duration.ofSeconds(20));
            assertThat(properties.getRetry().getMaxAttempts()).isEqualTo(1);
            assertThat(properties.getRetry().getInitialBackoff()).isEqualTo(Duration.ofSeconds(1));
            assertThat(properties.getRetry().getBackoffMultiplier()).isEqualTo(1.0);
            assertThat(properties.getRetry().getMaxAuthRetries()).isEqualTo(1);
            assertThat(properties.getFallback().isEnabled()).isFalse();
            assertThat(properties.getFallback().getOn()).containsExactlyInAnyOrder(
                    FailureCategory.TRANSPORT, FailureCategory.TIMEOUT,
                    FailureCategory.HTTP_STATUS, FailureCategory.UNPARSEABLE,
                    FailureCategory.ASSEMBLY);
            assertThat(properties.getLogging().isEnabled()).isTrue();
            assertThat(properties.getLogging().getHeaderLevel())
                    .isEqualTo(org.slf4j.event.Level.DEBUG);
            assertThat(properties.getLogging().getBodyLevel())
                    .isEqualTo(org.slf4j.event.Level.DEBUG);
            assertThat(properties.getLogging().getMaxBodyLength()).isEqualTo(2048);
            assertThat(properties.getLogging().getMaskedHeaders())
                    .contains("Authorization", "Cookie", "Set-Cookie",
                            "token", "apiKey", "privateKey", "client_id", "client_secret",
                            "sign", "signature", "accessToken", "refreshToken");
            assertThat(properties.getLogging().getIgnoredHeaders()).isEmpty();
            assertThat(properties.getSnapshot().getBodyLimit()).isEqualTo(DataSize.ofKilobytes(64));
        });
    }

    /** 配置项可从 yml 覆盖。 */
    @Test
    void valuesCanBeOverridden() {
        // when
        runner.withPropertyValues(
                "banyan.thirdparty.connect-timeout=5s",
                "banyan.thirdparty.read-timeout=30s",
                "banyan.thirdparty.retry.max-attempts=3",
                "banyan.thirdparty.retry.initial-backoff=2s",
                "banyan.thirdparty.retry.backoff-multiplier=2.0",
                "banyan.thirdparty.retry.max-auth-retries=2",
                "banyan.thirdparty.fallback.enabled=true",
                "banyan.thirdparty.logging.enabled=false",
                "banyan.thirdparty.logging.header-level=TRACE",
                "banyan.thirdparty.logging.body-level=INFO",
                "banyan.thirdparty.logging.max-body-length=4096",
                "banyan.thirdparty.snapshot.body-limit=1MB")
                .run(context -> {
                    ThirdPartyProperties properties = context.getBean(ThirdPartyProperties.class);

                    assertThat(properties.getConnectTimeout()).isEqualTo(Duration.ofSeconds(5));
                    assertThat(properties.getReadTimeout()).isEqualTo(Duration.ofSeconds(30));
                    assertThat(properties.getRetry().getMaxAttempts()).isEqualTo(3);
                    assertThat(properties.getRetry().getInitialBackoff()).isEqualTo(Duration.ofSeconds(2));
                    assertThat(properties.getRetry().getBackoffMultiplier()).isEqualTo(2.0);
                    assertThat(properties.getRetry().getMaxAuthRetries()).isEqualTo(2);
                    assertThat(properties.getFallback().isEnabled()).isTrue();
                    assertThat(properties.getLogging().isEnabled()).isFalse();
                    assertThat(properties.getLogging().getHeaderLevel())
                            .isEqualTo(org.slf4j.event.Level.TRACE);
                    assertThat(properties.getLogging().getBodyLevel())
                            .isEqualTo(org.slf4j.event.Level.INFO);
                    assertThat(properties.getLogging().getMaxBodyLength()).isEqualTo(4096);
                    assertThat(properties.getSnapshot().getBodyLimit()).isEqualTo(DataSize.ofMegabytes(1));
                });
    }

    /** 可降级类别可配置。 */
    @Test
    void fallbackCategoriesCanBeConfigured() {
        // when
        runner.withPropertyValues(
                "banyan.thirdparty.fallback.on=TRANSPORT,BUSINESS")
                .run(context -> {
                    ThirdPartyProperties properties = context.getBean(ThirdPartyProperties.class);
                    assertThat(properties.getFallback().getOn())
                            .containsExactlyInAnyOrder(FailureCategory.TRANSPORT, FailureCategory.BUSINESS);
                });
    }

    /** 脱敏头与忽略头可配置。 */
    @Test
    void maskedAndIgnoredHeadersCanBeConfigured() {
        // when
        runner.withPropertyValues(
                "banyan.thirdparty.logging.masked-headers=X-Api-Key,Authorization",
                "banyan.thirdparty.logging.ignored-headers=X-Internal")
                .run(context -> {
                    ThirdPartyProperties properties = context.getBean(ThirdPartyProperties.class);
                    assertThat(properties.getLogging().getMaskedHeaders())
                            .containsExactly("X-Api-Key", "Authorization");
                    assertThat(properties.getLogging().getIgnoredHeaders())
                            .containsExactly("X-Internal");
                });
    }

    /** 配置项绑定到重试设置。 */
    @Test
    void retrySettingsAreDerivedFromProperties() {
        runner.withPropertyValues(
                "banyan.thirdparty.retry.max-attempts=4",
                "banyan.thirdparty.retry.initial-backoff=500ms",
                "banyan.thirdparty.retry.backoff-multiplier=2.0",
                "banyan.thirdparty.retry.max-auth-retries=3")
                .run(context -> {
                    // given
                    ThirdPartyProperties properties = context.getBean(ThirdPartyProperties.class);

                    // when
                    RetrySettings settings = properties.toRetrySettings();

                    // then
                    assertThat(settings.getMaxAttempts()).isEqualTo(4);
                    assertThat(settings.getInitialBackoff()).isEqualTo(Duration.ofMillis(500));
                    assertThat(settings.getBackoffMultiplier()).isEqualTo(2.0);
                    assertThat(settings.getMaxAuthRetries()).isEqualTo(3);
                });
    }

    /** 客户端未设超时取配置项的默认值。 */
    @Test
    void clientWithoutTimeoutUsesDefaults() {
        runner.withPropertyValues("banyan.thirdparty.read-timeout=7s")
                .run(context -> {
                    // given
                    ThirdPartyClientFactory factory = context.getBean(ThirdPartyClientFactory.class);
                    java.util.concurrent.atomic.AtomicReference<Duration> seenTimeout =
                            new java.util.concurrent.atomic.AtomicReference<>();
                    var client = factory.builder("mixue")
                            .baseUrl("https://api.example.com")
                            .transport(request -> {
                                seenTimeout.set(request.getReadTimeout());
                                return cn.kennylee.banyan.thirdparty.transport.RawResponse
                                        .builder().status(200)
                                        .body("{}".getBytes(java.nio.charset.StandardCharsets.UTF_8)).build();
                            })
                            .build();

                    // when
                    client.execute(
                            cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec.get("/a"),
                            String.class);

                    // then
                    assertThat(seenTimeout.get()).isEqualTo(Duration.ofSeconds(7));
                });
    }

    /** 客户端显式设置超时覆盖配置项默认值。 */
    @Test
    void clientTimeoutOverridesDefault() {
        runner.withPropertyValues("banyan.thirdparty.read-timeout=7s")
                .run(context -> {
                    // given
                    ThirdPartyClientFactory factory = context.getBean(ThirdPartyClientFactory.class);
                    java.util.concurrent.atomic.AtomicReference<Duration> seenTimeout =
                            new java.util.concurrent.atomic.AtomicReference<>();
                    var client = factory.builder("mixue")
                            .baseUrl("https://api.example.com")
                            .readTimeout(Duration.ofSeconds(2))
                            .transport(request -> {
                                seenTimeout.set(request.getReadTimeout());
                                return cn.kennylee.banyan.thirdparty.transport.RawResponse
                                        .builder().status(200)
                                        .body("{}".getBytes(java.nio.charset.StandardCharsets.UTF_8)).build();
                            })
                            .build();

                    // when
                    client.execute(
                            cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec.get("/a"),
                            String.class);

                    // then
                    assertThat(seenTimeout.get()).isEqualTo(Duration.ofSeconds(2));
                });
    }

    /** 配置非法：超时为负时启动失败。 */
    @Test
    void negativeTimeoutFailsStartup() {
        // when
        runner.withPropertyValues("banyan.thirdparty.read-timeout=-1s")
                .run(context -> {

                    // then
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(
                            IllegalArgumentException.class);
                });
    }

    /** 配置非法：连接超时为负时启动失败。 */
    @Test
    void negativeConnectTimeoutFailsStartup() {
        // when
        runner.withPropertyValues("banyan.thirdparty.connect-timeout=-1s")
                .run(context -> assertThat(context).hasFailed());
    }

    /** 配置非法：重试次数非正时启动失败。 */
    @Test
    void nonPositiveMaxAttemptsFailsStartup() {
        // when
        runner.withPropertyValues("banyan.thirdparty.retry.max-attempts=0")
                .run(context -> {

                    // then
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(
                            IllegalArgumentException.class);
                });
    }

    /** 配置非法：报文上限非正时启动失败。 */
    @Test
    void nonPositiveBodyLimitFailsStartup() {
        // when
        runner.withPropertyValues("banyan.thirdparty.logging.max-body-length=0")
                .run(context -> assertThat(context).hasFailed());
    }

    /** 配置非法：快照上限非正时启动失败。 */
    @Test
    void nonPositiveSnapshotLimitFailsStartup() {
        // when
        runner.withPropertyValues("banyan.thirdparty.snapshot.body-limit=0")
                .run(context -> assertThat(context).hasFailed());
    }

    /** 配置非法：降级类别取值非法时启动失败。 */
    @Test
    void invalidFallbackCategoryFailsStartup() {
        // when
        runner.withPropertyValues("banyan.thirdparty.fallback.on=NOT_A_CATEGORY")
                .run(context -> assertThat(context).hasFailed());
    }

    /** 配置非法：日志级别取值非法时启动失败。 */
    @Test
    void invalidLogLevelFailsStartup() {
        // when
        runner.withPropertyValues("banyan.thirdparty.logging.body-level=VERBOSE")
                .run(context -> assertThat(context).hasFailed());
    }

    /** 配置非法：令牌失效重试上限为负时启动失败。 */
    @Test
    void negativeAuthRetriesFailsStartup() {
        // when
        runner.withPropertyValues("banyan.thirdparty.retry.max-auth-retries=-1")
                .run(context -> assertThat(context).hasFailed());
    }

    /** 配置非法：退避倍数小于 1 时启动失败。 */
    @Test
    void backoffMultiplierBelowOneFailsStartup() {
        // when
        runner.withPropertyValues("banyan.thirdparty.retry.backoff-multiplier=0.5")
                .run(context -> assertThat(context).hasFailed());
    }

    /** 合法配置正常启动。 */
    @Test
    void validConfigurationStarts() {
        // when
        runner.withPropertyValues(
                "banyan.thirdparty.read-timeout=1s",
                "banyan.thirdparty.retry.max-attempts=2",
                "banyan.thirdparty.logging.max-body-length=1024")
                .run(context -> assertThat(context).hasNotFailed());
    }

    /** 默认可降级类别只有服务器类。 */
    @Test
    void defaultFallbackCategoriesAreServerSideOnly() {
        // when
        runner.run(context -> {
            Set<FailureCategory> categories = context.getBean(ThirdPartyProperties.class)
                    .getFallback().getOn();

            assertThat(categories).allMatch(FailureCategory::isServerSide);
            assertThat(categories).doesNotContain(FailureCategory.BUSINESS);
        });
    }

    /** 默认脱敏头包含鉴权头与 Cookie 相关头。 */
    @Test
    void defaultMaskedHeadersCoverCredentials() {
        // when
        runner.run(context -> {
            List<String> masked = context.getBean(ThirdPartyProperties.class)
                    .getLogging().getMaskedHeaders();

            assertThat(masked).contains("Authorization", "Cookie", "Set-Cookie");
        });
    }
}
