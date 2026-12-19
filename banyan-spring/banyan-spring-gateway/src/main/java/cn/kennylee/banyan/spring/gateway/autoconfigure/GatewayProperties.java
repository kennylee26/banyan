package cn.kennylee.banyan.spring.gateway.autoconfigure;

import cn.kennylee.banyan.commons.log.LoggingOptions;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 网关能力配置。
 *
 * @author kennylee
 * @since 0.1.0
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "banyan.spring.gateway")
public class GatewayProperties {

    /** 总开关。 */
    private boolean enabled = true;

    /** 请求/响应日志配置。 */
    private RequestLog requestLog = new RequestLog();

    /** 跨域配置。 */
    private Cors cors = new Cors();

    /** 统一异常配置。 */
    private ErrorHandler errorHandler = new ErrorHandler();

    /**
     * 请求/响应日志配置。
     *
     * @author kennylee
     * @since 0.1.0
     */
    @Getter
    @Setter
    public static class RequestLog {

        /** 日志子开关。 */
        private boolean enabled = true;

        /** 日志过滤器在网关过滤器链中的顺序。 */
        private int order = -20000;

        /** 耗时超过该阈值时额外输出 WARN 告警。 */
        private Duration slowThreshold = Duration.ofSeconds(20);

        /** 请求体读取上限，单位字节；-1 表示不限。 */
        private long maxRequestBodyLength = 262144L;

        /** 日志脱敏与截断选项。 */
        private LoggingOptions logging = new LoggingOptions();
    }

    /**
     * 跨域配置。
     *
     * @author kennylee
     * @since 0.1.0
     */
    @Getter
    @Setter
    public static class Cors {

        /** 跨域子开关，默认关闭。 */
        private boolean enabled = false;

        /** 允许的来源。 */
        private List<String> allowedOrigins = new ArrayList<>();

        /** 允许的来源模式。 */
        private List<String> allowedOriginPatterns = new ArrayList<>();

        /** 允许的方法。 */
        private List<String> allowedMethods = new ArrayList<>();

        /** 允许的请求头。 */
        private List<String> allowedHeaders = new ArrayList<>();

        /** 是否允许携带凭据。 */
        private boolean allowCredentials = false;

        /** 预检结果缓存时长。 */
        private Duration maxAge = Duration.ofSeconds(1800);
    }

    /**
     * 统一异常配置。
     *
     * @author kennylee
     * @since 0.1.0
     */
    @Getter
    @Setter
    public static class ErrorHandler {

        /** 统一异常子开关。 */
        private boolean enabled = true;
    }
}
