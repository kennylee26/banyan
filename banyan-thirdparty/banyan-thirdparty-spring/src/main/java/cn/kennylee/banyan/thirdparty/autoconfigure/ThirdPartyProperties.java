package cn.kennylee.banyan.thirdparty.autoconfigure;

import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.retry.RetrySettings;
import lombok.Getter;
import lombok.Setter;
import org.slf4j.event.Level;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 第三方 HTTP 防腐层的配置属性。
 *
 * <p>只承载跨第三方的默认值；每家的基础地址、密钥、令牌来源、签名、成功判定、
 * 错误分类、响应解包由使用方在代码中声明，<b>不在配置文件里声明第三方客户端</b>。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "banyan.thirdparty")
public class ThirdPartyProperties {

    /** 总开关。 */
    private boolean enabled = true;

    /** 默认连接超时。 */
    private Duration connectTimeout = Duration.ofSeconds(3);

    /** 默认读取超时。 */
    private Duration readTimeout = Duration.ofSeconds(20);

    /** 重试配置。 */
    private Retry retry = new Retry();

    /** 应用级降级配置。 */
    private Fallback fallback = new Fallback();

    /** 日志配置。 */
    private Logging logging = new Logging();

    /** 快照配置。 */
    private Snapshot snapshot = new Snapshot();

    /**
     * 校验配置合法性。非法时抛异常，由自动配置让应用启动失败。
     */
    public void validate() {
        requireNonNegative(connectTimeout, "connect-timeout");
        requireNonNegative(readTimeout, "read-timeout");
        retry.validate();
        logging.validate();
        snapshot.validate();
    }

    /**
     * 转为重试设置。
     *
     * @return 重试设置
     */
    public RetrySettings toRetrySettings() {
        return RetrySettings.defaults()
                .maxAttempts(retry.getMaxAttempts())
                .initialBackoff(retry.getInitialBackoff())
                .backoffMultiplier(retry.getBackoffMultiplier())
                .maxBackoff(retry.getMaxBackoff())
                .maxAuthRetries(retry.getMaxAuthRetries());
    }

    private static void requireNonNegative(Duration value, String name) {
        if (value == null || value.isNegative()) {
            throw new IllegalArgumentException("banyan.thirdparty." + name + " 不能为负: " + value);
        }
    }

    /**
     * 重试配置。
     */
    @Getter
    @Setter
    public static class Retry {

        /** 默认重试次数（含首次）。 */
        private int maxAttempts = 1;

        /** 默认初始退避。 */
        private Duration initialBackoff = Duration.ofSeconds(1);

        /** 默认退避倍数。 */
        private double backoffMultiplier = 1.0;

        /** 默认最大退避。 */
        private Duration maxBackoff = Duration.ofSeconds(30);

        /** 默认令牌失效重试上限。 */
        private int maxAuthRetries = 1;

        /** 校验合法性。 */
        void validate() {
            if (maxAttempts < 1) {
                throw new IllegalArgumentException(
                        "banyan.thirdparty.retry.max-attempts 必须为正整数: " + maxAttempts);
            }
            if (maxAuthRetries < 0) {
                throw new IllegalArgumentException(
                        "banyan.thirdparty.retry.max-auth-retries 不能为负: " + maxAuthRetries);
            }
            if (backoffMultiplier < 1.0) {
                throw new IllegalArgumentException(
                        "banyan.thirdparty.retry.backoff-multiplier 不能小于 1.0: "
                                + backoffMultiplier);
            }
            requireNonNegative(initialBackoff, "retry.initial-backoff");
            requireNonNegative(maxBackoff, "retry.max-backoff");
        }
    }

    /**
     * 应用级降级配置。
     */
    @Getter
    @Setter
    public static class Fallback {

        /** 应用级降级总开关，默认关闭。 */
        private boolean enabled = false;

        /** 应用级可降级的失败类别，默认服务器类。 */
        private Set<FailureCategory> on = new LinkedHashSet<>(Set.of(
                FailureCategory.TRANSPORT, FailureCategory.TIMEOUT,
                FailureCategory.HTTP_STATUS, FailureCategory.UNPARSEABLE,
                FailureCategory.ASSEMBLY));

    }

    /**
     * 日志配置。
     */
    @Getter
    @Setter
    public static class Logging {

        /** 是否输出交换日志。 */
        private boolean enabled = true;

        /** 摘要层级别。 */
        private Level summaryLevel = Level.INFO;

        /** 请求头层级别。 */
        private Level headerLevel = Level.DEBUG;

        /** 报文层级别。 */
        private Level bodyLevel = Level.DEBUG;

        /** 日志报文打印上限。 */
        private int maxBodyLength = 2048;

        /** 是否对敏感头脱敏。 */
        private boolean maskSensitive = true;

        /** 脱敏头。 */
        private List<String> maskedHeaders = new ArrayList<>(List.of(
                "Authorization", "Cookie", "Set-Cookie",
                "token", "apiKey", "api-key", "privateKey", "private-key",
                "client_id", "clientId", "client_secret", "clientSecret",
                "sign", "signature", "accessToken", "access-token", "refreshToken"));

        /** 不打印的头。 */
        private List<String> ignoredHeaders = new ArrayList<>();

        /** 校验合法性。 */
        void validate() {
            if (maxBodyLength < 1) {
                throw new IllegalArgumentException(
                        "banyan.thirdparty.logging.max-body-length 必须为正整数: "
                                + maxBodyLength);
            }
        }
    }

    /**
     * 快照配置。
     */
    @Getter
    @Setter
    public static class Snapshot {

        /** 快照报文上限。 */
        private DataSize bodyLimit = DataSize.ofKilobytes(64);

        /** 校验合法性。 */
        void validate() {
            if (bodyLimit == null || bodyLimit.toBytes() < 1) {
                throw new IllegalArgumentException(
                        "banyan.thirdparty.snapshot.body-limit 必须为正: " + bodyLimit);
            }
        }
    }
}
