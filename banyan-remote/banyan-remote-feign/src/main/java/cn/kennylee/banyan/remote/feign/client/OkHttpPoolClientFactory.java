package cn.kennylee.banyan.remote.feign.client;

import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteConnectionPoolSettings;
import feign.Client;
import feign.okhttp.OkHttpClient;
import okhttp3.ConnectionPool;

/**
 * 用 OkHttp 创建连接池客户端。
 *
 * <p>只有确定使用 OkHttp 时才会加载本类，避免应用缺少该依赖时触发类加载失败。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class OkHttpPoolClientFactory {

    private OkHttpPoolClientFactory() {
    }

    /**
     * 创建一个使用连接池的 Feign 客户端。
     *
     * <p>OkHttp 的连接池只有「最大空闲连接数」与「保活时间」两个参数，
     * {@code max-connections} 在这里表示最大空闲连接数。</p>
     *
     * @param settings 连接池设置
     * @return Feign 客户端及其需要释放的资源
     */
    public static PooledClient create(RemoteConnectionPoolSettings settings) {
        ConnectionPool pool = new ConnectionPool(settings.maxConnections(),
                settings.timeToLive(), settings.timeToLiveUnit());
        okhttp3.OkHttpClient httpClient = new okhttp3.OkHttpClient.Builder()
                .connectionPool(pool)
                .build();
        return new PooledClient(new OkHttpClient(httpClient), () -> {
            httpClient.dispatcher().executorService().shutdown();
            pool.evictAll();
            if (httpClient.cache() != null) {
                httpClient.cache().close();
            }
        });
    }
}
