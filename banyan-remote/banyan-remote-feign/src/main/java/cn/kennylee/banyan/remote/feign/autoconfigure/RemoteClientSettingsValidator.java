package cn.kennylee.banyan.remote.feign.autoconfigure;

import cn.kennylee.banyan.remote.RemoteClientConfig;
import cn.kennylee.banyan.remote.RemoteClientDefinition;
import cn.kennylee.banyan.remote.TriState;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import java.util.Set;

/**
 * 超时与连接池配置的启动期校验。
 *
 * <p>任何一项不通过都抛出 {@link IllegalStateException}，使应用启动失败。只在模块启用时调用。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class RemoteClientSettingsValidator {

    /**
     * 不使用连接池。
     */
    public static final String IMPL_NONE = RemoteConnectionPoolResolver.IMPL_NONE;

    /**
     * Apache HttpClient 5。
     */
    public static final String IMPL_HTTP_CLIENT5 = RemoteConnectionPoolResolver.IMPL_HTTP_CLIENT5;

    /**
     * OkHttp。
     */
    public static final String IMPL_OKHTTP = RemoteConnectionPoolResolver.IMPL_OKHTTP;

    private static final Set<String> IMPLEMENTATIONS = Set.of(IMPL_NONE, IMPL_HTTP_CLIENT5, IMPL_OKHTTP);

    private static final String HC5_CLIENT = "org.apache.hc.client5.http.impl.classic.CloseableHttpClient";

    private static final String HC5_ADAPTER = "feign.hc5.ApacheHttp5Client";

    private static final String OKHTTP_CLIENT = "okhttp3.OkHttpClient";

    private static final String OKHTTP_ADAPTER = "feign.okhttp.OkHttpClient";

    private static final String HC5_COORDINATE =
            "org.apache.httpcomponents.client5:httpclient5 and io.github.openfeign:feign-hc5";

    private static final String OKHTTP_COORDINATE =
            "com.squareup.okhttp3:okhttp and io.github.openfeign:feign-okhttp";

    private final RemoteFeignProperties properties;

    private final ClassLoader classLoader;

    /**
     * 构造校验器。
     *
     * @param properties 配置
     * @param classLoader 用于判断实现依赖是否在 classpath 中
     */
    public RemoteClientSettingsValidator(RemoteFeignProperties properties, ClassLoader classLoader) {
        this.properties = properties;
        this.classLoader = classLoader;
    }

    /**
     * 校验与具体接口无关的全局配置。
     *
     * @throws IllegalStateException 超时不是正整数或连接池取值不合法时抛出
     */
    public void validateGlobal() {
        if (properties.getConnectTimeout() <= 0) {
            throw new IllegalStateException("Invalid " + RemoteClientConfig.PREFIX + ".connect-timeout="
                    + properties.getConnectTimeout() + "; it must be a positive number of milliseconds.");
        }
        if (properties.getReadTimeout() <= 0) {
            throw new IllegalStateException("Invalid " + RemoteClientConfig.PREFIX + ".read-timeout="
                    + properties.getReadTimeout() + "; it must be a positive number of milliseconds.");
        }
        if (!IMPLEMENTATIONS.contains(properties.getConnectionPool())) {
            throw new IllegalStateException("Invalid " + RemoteClientConfig.PREFIX + ".connection-pool="
                    + properties.getConnectionPool() + "; allowed values are " + IMPLEMENTATIONS + ".");
        }
    }

    /**
     * 校验单个接口的超时与连接池设置。
     *
     * @param definition 解析完成的客户端描述
     * @throws IllegalStateException 超时非法、连接池设置矛盾或选择的实现不在 classpath 中时抛出
     */
    public void validate(RemoteClientDefinition definition) {
        String clientName = definition.clientType().getName();
        validateAnnotationTimeout(clientName, "connectTimeout", definition.connectTimeout());
        validateAnnotationTimeout(clientName, "readTimeout", definition.readTimeout());

        boolean poolNamePresent = StringUtils.hasText(definition.connectionPool());
        if (definition.connectionPoolEnabled() == TriState.DISABLED && poolNamePresent) {
            throw new IllegalStateException("Remote client " + clientName
                    + " sets connectionPoolEnabled=false and connectionPool=\""
                    + definition.connectionPool() + "\" at the same time; use only one of them.");
        }
        boolean globalPoolEnabled = !RemoteConnectionPoolResolver.IMPL_NONE.equals(properties.getConnectionPool());
        if (definition.connectionPoolEnabled() == TriState.ENABLED && !poolNamePresent && !globalPoolEnabled) {
            throw new IllegalStateException("Remote client " + clientName
                    + " sets connectionPoolEnabled=true but no connectionPool is configured;"
                    + " set connectionPool or configure " + RemoteClientConfig.PREFIX + ".connection-pool.");
        }
        RemoteConnectionPoolSettings settings = RemoteConnectionPoolResolver.resolve(definition, properties);
        if (settings == null) {
            return;
        }
        checkDependency(clientName, settings.poolName(), settings.implementation());
    }

    private void validateAnnotationTimeout(String clientName, String attribute, int value) {
        if (value == -1) {
            return;
        }
        if (value <= 0) {
            throw new IllegalStateException("Remote client " + clientName + " has " + attribute + "=" + value
                    + "; it must be a positive number of milliseconds, or -1 to use the configured value.");
        }
    }

    private void checkDependency(String clientName, String poolName, String implementation) {
        String coordinate;
        boolean present;
        if (IMPL_HTTP_CLIENT5.equals(implementation)) {
            coordinate = HC5_COORDINATE;
            present = ClassUtils.isPresent(HC5_CLIENT, classLoader) && ClassUtils.isPresent(HC5_ADAPTER, classLoader);
        } else if (IMPL_OKHTTP.equals(implementation)) {
            coordinate = OKHTTP_COORDINATE;
            present = ClassUtils.isPresent(OKHTTP_CLIENT, classLoader)
                    && ClassUtils.isPresent(OKHTTP_ADAPTER, classLoader);
        } else {
            return;
        }
        if (!present) {
            String target = StringUtils.hasText(poolName)
                    ? "Connection pool \"" + poolName + "\""
                    : "Remote client " + clientName;
            throw new IllegalStateException(target + " requires " + implementation
                    + ", but it is not on the classpath; add " + coordinate + ".");
        }
    }
}
