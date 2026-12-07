package cn.kennylee.banyan.remote.feign.autoconfigure;

import cn.kennylee.banyan.remote.RemoteClientConfig;
import cn.kennylee.banyan.remote.RemoteNameSettings;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 远程客户端配置。
 *
 * <p>注册阶段用 {@link #load(Environment)} 读取，运行期作为配置属性 bean 暴露。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@Getter
@Setter
@ConfigurationProperties(prefix = RemoteClientConfig.PREFIX)
public class RemoteFeignProperties {

    /**
     * 总开关。
     */
    private boolean enabled = true;

    /**
     * 是否按包名截取服务名。
     */
    private boolean autoName = false;

    /**
     * 截取的段数。
     */
    private int serviceNameDepth = 4;

    /**
     * 按服务标识配置的名称与地址。
     */
    private Map<String, Service> services = new LinkedHashMap<>();

    /**
     * 调用端配置。
     */
    private Endpoint client = new Endpoint(true);

    /**
     * 服务端配置。
     */
    private Endpoint server = new Endpoint(false);

    /**
     * 连接超时，毫秒。默认值与 Feign 的默认值相同。
     */
    private int connectTimeout = 10000;

    /**
     * 读取超时，毫秒。默认值与 Feign 的默认值相同。
     */
    private int readTimeout = 60000;

    /**
     * 全局默认的连接池实现：{@code none}、{@code http-client5} 或 {@code okhttp}。
     */
    private String connectionPool = "none";

    /**
     * 按名字定义的连接池。
     */
    private Map<String, Pool> pools = new LinkedHashMap<>();

    /**
     * 从环境中读取配置。
     *
     * @param environment 环境
     * @return 配置，未配置任何键时返回默认值
     */
    public static RemoteFeignProperties load(Environment environment) {
        return Binder.get(environment)
                .bind(RemoteClientConfig.PREFIX, RemoteFeignProperties.class)
                .orElseGet(RemoteFeignProperties::new);
    }

    /**
     * 转换为服务名解析设置。
     *
     * @return 服务名解析设置
     */
    public RemoteNameSettings toNameSettings() {
        Map<String, RemoteNameSettings.ServiceName> naming = new LinkedHashMap<>();
        services.forEach((key, service) ->
                naming.put(key, new RemoteNameSettings.ServiceName(service.getName())));
        return new RemoteNameSettings(autoName, serviceNameDepth, naming);
    }

    /**
     * 单个服务的配置。
     *
     * @author kennylee
     * @since 0.1.0
     */
    @Getter
    @Setter
    public static class Service {

        /**
         * 服务名。
         */
        private String name;

        /**
         * 地址前缀。
         */
        private String url;
    }

    /**
     * 单个连接池的配置。
     *
     * <p>所有属性未填写时为 {@code null}，便于判断「有没有填写」。未填写时使用各自的默认值。</p>
     *
     * @author kennylee
     * @since 0.1.0
     */
    @Getter
    @Setter
    public static class Pool {

        /**
         * 实现类型：{@code http-client5} 或 {@code okhttp}，未填写时跟随全局默认。
         */
        private String type;

        /**
         * 连接池的最大连接数。
         */
        private Integer maxConnections;

        /**
         * 每个路由的最大连接数，仅 HttpClient 5 支持。
         */
        private Integer maxConnectionsPerRoute;

        /**
         * 连接的最长存活时间，未填写时使用默认值 900。
         */
        private Long timeToLive;

        /**
         * 连接存活时间的单位，未填写时使用默认值秒。
         */
        private TimeUnit timeToLiveUnit;

        /**
         * 等待空闲连接的最长时间，仅 HttpClient 5 支持。
         */
        private Integer connectionRequestTimeout;

        /**
         * 等待空闲连接时间的单位，仅 HttpClient 5 支持。
         */
        private TimeUnit connectionRequestTimeoutUnit;

        /**
         * 空闲连接的取用顺序，仅 HttpClient 5 支持。
         */
        private String poolReusePolicy;

        /**
         * 连接池的并发策略，仅 HttpClient 5 支持。
         */
        private String poolConcurrencyPolicy;
    }

    /**
     * 单侧（调用端或服务端）配置。
     *
     * @author kennylee
     * @since 0.1.0
     */
    @Getter
    @Setter
    public static class Endpoint {

        /**
         * 该侧开关。
         */
        private boolean enabled;

        /**
         * 扫描包，未配置时取启动类所在包。
         */
        private List<String> basePackages;

        /**
         * 构造默认配置。
         */
        public Endpoint() {
        }

        /**
         * 构造单侧配置。
         *
         * @param enabled 该侧开关
         */
        public Endpoint(boolean enabled) {
            this.enabled = enabled;
        }
    }
}
