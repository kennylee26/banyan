package cn.kennylee.banyan.thirdparty.transport;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 默认传输的底层 HTTP 客户端实例缓存。
 *
 * <p>JDK 的 {@link HttpClient} 的连接超时、HTTP 版本与重定向策略都是<b>实例级</b>的，
 * 不能按请求设置。因此按「连接超时 + HTTP 版本 + 是否跟随重定向」三元组缓存实例，
 * 相同配置的调用复用同一实例，不每次新建（避免每次调用起 selector 线程）。</p>
 *
 * <p>缓存数量有上限，超出时按 LRU 淘汰旧实例。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class HttpClientCache {

    /** 默认缓存上限。 */
    public static final int DEFAULT_LIMIT = 8;

    /** 缓存上限。 */
    private final int limit;

    /** 实例表，按访问顺序排列（LinkedHashMap 的访问序即 LRU）。 */
    private final Map<Key, HttpClient> clients = new LinkedHashMap<>(16, 0.75f, true);

    /**
     * 构造缓存。
     *
     * @param limit 缓存上限；为 0 时不缓存
     */
    public HttpClientCache(int limit) {
        this.limit = Math.max(0, limit);
    }

    /**
     * 按配置取底层客户端实例，相同配置复用同一实例。
     *
     * @param connectTimeout   连接超时
     * @param version          HTTP 版本
     * @param followRedirects  是否跟随重定向
     * @return 底层客户端实例
     */
    public synchronized HttpClient get(Duration connectTimeout, HttpClientVersion version,
                                       boolean followRedirects) {
        Key key = new Key(connectTimeout, version, followRedirects);
        if (limit == 0) {
            return create(connectTimeout, version, followRedirects);
        }
        HttpClient client = clients.get(key);
        if (client != null) {
            return client;
        }
        client = create(connectTimeout, version, followRedirects);
        clients.put(key, client);
        while (clients.size() > limit) {
            Key oldest = clients.keySet().iterator().next();
            clients.remove(oldest);
        }
        return client;
    }

    /**
     * 当前缓存的实例数。
     *
     * @return 实例数
     */
    public synchronized int size() {
        return clients.size();
    }

    /** 清空缓存。 */
    public synchronized void clear() {
        clients.clear();
    }

    /**
     * 获取缓存上限。
     *
     * @return 缓存上限
     */
    public int getLimit() {
        return limit;
    }

    private static HttpClient create(Duration connectTimeout, HttpClientVersion version,
                                     boolean followRedirects) {
        return HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .version(version == HttpClientVersion.HTTP_1_1
                        ? HttpClient.Version.HTTP_1_1
                        : HttpClient.Version.HTTP_2)
                .followRedirects(followRedirects
                        ? HttpClient.Redirect.NORMAL
                        : HttpClient.Redirect.NEVER)
                .build();
    }

    /** 缓存键：连接超时 + HTTP 版本 + 是否跟随重定向。 */
    /**
     * 嵌套类型 Key。
     *
     * @author kennylee
     * @since 0.1.0
     */
    private static final class Key {

        private final Duration connectTimeout;

        private final HttpClientVersion version;

        private final boolean followRedirects;

        private Key(Duration connectTimeout, HttpClientVersion version, boolean followRedirects) {
            this.connectTimeout = connectTimeout;
            this.version = version;
            this.followRedirects = followRedirects;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Key that)) {
                return false;
            }
            return followRedirects == that.followRedirects
                    && Objects.equals(connectTimeout, that.connectTimeout)
                    && version == that.version;
        }

        @Override
        public int hashCode() {
            return Objects.hash(connectTimeout, version, followRedirects);
        }
    }
}
