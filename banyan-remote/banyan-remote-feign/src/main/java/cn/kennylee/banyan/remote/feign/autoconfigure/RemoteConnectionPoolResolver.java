package cn.kennylee.banyan.remote.feign.autoconfigure;

import cn.kennylee.banyan.remote.RemoteClientConfig;
import cn.kennylee.banyan.remote.RemoteClientDefinition;
import cn.kennylee.banyan.remote.TriState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;

import java.util.concurrent.TimeUnit;

/**
 * 计算接口实际使用的连接池。
 *
 * <p>关闭连接池时返回 {@code null}；池名未定义、类型不合法、属性与实现不匹配时抛出
 * {@link IllegalStateException}。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class RemoteConnectionPoolResolver {

    private static final Logger LOG = LoggerFactory.getLogger(RemoteConnectionPoolResolver.class);

    /**
     * 不使用连接池。
     */
    public static final String IMPL_NONE = "none";

    /**
     * Apache HttpClient 5。
     */
    public static final String IMPL_HTTP_CLIENT5 = "http-client5";

    /**
     * OkHttp。
     */
    public static final String IMPL_OKHTTP = "okhttp";

    private static final int DEFAULT_MAX_CONNECTIONS = 200;

    private static final int DEFAULT_MAX_CONNECTIONS_PER_ROUTE = 50;

    private static final long DEFAULT_TIME_TO_LIVE = 900L;

    private static final int DEFAULT_CONNECTION_REQUEST_TIMEOUT = 3;

    private static final String DEFAULT_POOL_REUSE_POLICY = "fifo";

    private static final String DEFAULT_POOL_CONCURRENCY_POLICY = "strict";

    private RemoteConnectionPoolResolver() {
    }

    /**
     * 计算接口实际使用的连接池。
     *
     * @param definition 客户端描述
     * @param properties 配置
     * @return 连接池设置；不使用连接池时返回 {@code null}
     * @throws IllegalStateException 池名未定义、类型不合法、属性与实现不匹配或没有可用的实现时抛出
     */
    public static RemoteConnectionPoolSettings resolve(RemoteClientDefinition definition,
                                                       RemoteFeignProperties properties) {
        boolean poolNamePresent = StringUtils.hasText(definition.connectionPool());
        boolean globalPoolEnabled = !IMPL_NONE.equals(properties.getConnectionPool());
        boolean enabled = switch (definition.connectionPoolEnabled()) {
            case DISABLED -> false;
            case ENABLED -> true;
            case FOLLOW -> poolNamePresent || globalPoolEnabled;
        };
        if (!enabled) {
            return null;
        }
        RemoteFeignProperties.Pool pool = poolNamePresent
                ? requirePool(definition.clientType().getName(), definition.connectionPool(), properties)
                : null;
        String implementation = pool == null || !StringUtils.hasText(pool.getType())
                ? properties.getConnectionPool()
                : pool.getType();
        if (pool != null && StringUtils.hasText(pool.getType())) {
            if (!IMPL_HTTP_CLIENT5.equals(implementation) && !IMPL_OKHTTP.equals(implementation)) {
                throw new IllegalStateException("Connection pool \"" + definition.connectionPool() + "\" has type="
                        + pool.getType() + "; allowed values are " + IMPL_HTTP_CLIENT5 + " and " + IMPL_OKHTTP + ".");
            }
            rejectUnsupportedAttributes(definition.connectionPool(), implementation, pool);
        }
        if (!IMPL_HTTP_CLIENT5.equals(implementation) && !IMPL_OKHTTP.equals(implementation)) {
            throw new IllegalStateException("Connection pool \"" + definition.connectionPool()
                    + "\" is used but has no type, and " + RemoteClientConfig.PREFIX
                    + ".connection-pool is " + IMPL_NONE + "; set type on the pool or enable a global pool.");
        }
        if (pool != null && !StringUtils.hasText(pool.getType()) && IMPL_OKHTTP.equals(implementation)) {
            warnUnsupportedAttributes(definition.connectionPool(), pool);
        }
        return settings(definition.connectionPool(), implementation, pool);
    }

    private static RemoteFeignProperties.Pool requirePool(String clientName, String poolName,
                                                          RemoteFeignProperties properties) {
        RemoteFeignProperties.Pool pool = properties.getPools().get(poolName);
        if (pool == null) {
            throw new IllegalStateException("Remote client " + clientName + " references connection pool \""
                    + poolName + "\" which is not defined; defined pools: "
                    + properties.getPools().keySet() + ".");
        }
        return pool;
    }

    private static void rejectUnsupportedAttributes(String poolName, String implementation,
                                                    RemoteFeignProperties.Pool pool) {
        if (!IMPL_OKHTTP.equals(implementation)) {
            return;
        }
        String unsupported = firstUnsupportedOkHttpAttribute(pool);
        if (unsupported != null) {
            throw new IllegalStateException("Connection pool \"" + poolName + "\" is type=" + IMPL_OKHTTP
                    + " but sets " + unsupported + ", which is only supported by " + IMPL_HTTP_CLIENT5 + ".");
        }
    }

    private static void warnUnsupportedAttributes(String poolName, RemoteFeignProperties.Pool pool) {
        String unsupported = firstUnsupportedOkHttpAttribute(pool);
        if (unsupported != null) {
            LOG.warn("Connection pool \"{}\" uses the global type {} but sets {}, which is only supported by {}; "
                    + "the attribute will not take effect.", poolName, IMPL_OKHTTP, unsupported, IMPL_HTTP_CLIENT5);
        }
    }

    private static String firstUnsupportedOkHttpAttribute(RemoteFeignProperties.Pool pool) {
        if (pool.getMaxConnectionsPerRoute() != null) {
            return "max-connections-per-route";
        }
        if (pool.getConnectionRequestTimeout() != null) {
            return "connection-request-timeout";
        }
        if (pool.getConnectionRequestTimeoutUnit() != null) {
            return "connection-request-timeout-unit";
        }
        if (StringUtils.hasText(pool.getPoolReusePolicy())) {
            return "pool-reuse-policy";
        }
        if (StringUtils.hasText(pool.getPoolConcurrencyPolicy())) {
            return "pool-concurrency-policy";
        }
        return null;
    }

    private static RemoteConnectionPoolSettings settings(String poolName, String implementation,
                                                         RemoteFeignProperties.Pool pool) {
        return new RemoteConnectionPoolSettings(poolName, implementation,
                pool == null || pool.getMaxConnections() == null
                        ? DEFAULT_MAX_CONNECTIONS : pool.getMaxConnections(),
                pool == null || pool.getMaxConnectionsPerRoute() == null
                        ? DEFAULT_MAX_CONNECTIONS_PER_ROUTE : pool.getMaxConnectionsPerRoute(),
                pool == null || pool.getTimeToLive() == null ? DEFAULT_TIME_TO_LIVE : pool.getTimeToLive(),
                pool == null || pool.getTimeToLiveUnit() == null ? TimeUnit.SECONDS : pool.getTimeToLiveUnit(),
                pool == null || pool.getConnectionRequestTimeout() == null
                        ? DEFAULT_CONNECTION_REQUEST_TIMEOUT : pool.getConnectionRequestTimeout(),
                pool == null || pool.getConnectionRequestTimeoutUnit() == null
                        ? TimeUnit.MINUTES : pool.getConnectionRequestTimeoutUnit(),
                pool == null || !StringUtils.hasText(pool.getPoolReusePolicy())
                        ? DEFAULT_POOL_REUSE_POLICY : pool.getPoolReusePolicy(),
                pool == null || !StringUtils.hasText(pool.getPoolConcurrencyPolicy())
                        ? DEFAULT_POOL_CONCURRENCY_POLICY : pool.getPoolConcurrencyPolicy());
    }
}
