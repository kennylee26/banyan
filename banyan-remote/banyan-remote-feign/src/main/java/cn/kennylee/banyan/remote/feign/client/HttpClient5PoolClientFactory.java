package cn.kennylee.banyan.remote.feign.client;

import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteConnectionPoolSettings;
import feign.Client;
import feign.hc5.ApacheHttp5Client;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.pool.PoolConcurrencyPolicy;
import org.apache.hc.core5.pool.PoolReusePolicy;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;

import java.util.Locale;

/**
 * 用 Apache HttpClient 5 创建连接池客户端。
 *
 * <p>只有确定使用 HttpClient 5 时才会加载本类，避免应用缺少该依赖时触发类加载失败。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class HttpClient5PoolClientFactory {

    private HttpClient5PoolClientFactory() {
    }

    /**
     * 创建一个使用连接池的 Feign 客户端。
     *
     * @param settings 连接池设置
     * @return Feign 客户端及其需要释放的资源
     */
    public static PooledClient create(RemoteConnectionPoolSettings settings) {
        PoolingHttpClientConnectionManager manager = PoolingHttpClientConnectionManagerBuilder.create()
                .setMaxConnTotal(settings.maxConnections())
                .setMaxConnPerRoute(settings.maxConnectionsPerRoute())
                .setConnPoolPolicy(poolReusePolicy(settings))
                .setPoolConcurrencyPolicy(poolConcurrencyPolicy(settings))
                .setConnectionTimeToLive(TimeValue.of(settings.timeToLive(), settings.timeToLiveUnit()))
                .build();
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectionRequestTimeout(Timeout.of(settings.connectionRequestTimeout(),
                        settings.connectionRequestTimeoutUnit()))
                .build();
        CloseableHttpClient httpClient = HttpClients.custom()
                .setConnectionManager(manager)
                .setDefaultRequestConfig(requestConfig)
                .build();
        return new PooledClient(new ApacheHttp5Client(httpClient), httpClient);
    }

    private static PoolReusePolicy poolReusePolicy(RemoteConnectionPoolSettings settings) {
        try {
            return PoolReusePolicy.valueOf(settings.poolReusePolicy().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Connection pool \"" + settings.poolName()
                    + "\" has invalid pool-reuse-policy=" + settings.poolReusePolicy() + ".", exception);
        }
    }

    private static PoolConcurrencyPolicy poolConcurrencyPolicy(RemoteConnectionPoolSettings settings) {
        try {
            return PoolConcurrencyPolicy.valueOf(settings.poolConcurrencyPolicy().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Connection pool \"" + settings.poolName()
                    + "\" has invalid pool-concurrency-policy=" + settings.poolConcurrencyPolicy() + ".", exception);
        }
    }
}
