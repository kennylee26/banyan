package cn.kennylee.banyan.thirdparty.transport;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 基于 JDK 自带 HTTP 客户端的默认传输。
 *
 * <p>零第三方依赖。传输只负责收发字节：不解析响应体、不判定业务码、不打交换日志、不做重试；
 * 耗时由调用流程测量。</p>
 *
 * <p><b>限制（如实说明）</b>：JDK 的连接超时、HTTP 版本与重定向策略都是实例级的，
 * 因此本实现<b>忽略</b>待发请求上的连接超时，取实例构造时的值；读取超时遵守待发请求。
 * 需要按第三方设连接超时的，用 {@link #withConnectTimeout(Duration)} 单独构造实例，
 * 或换自定义传输。</p>
 *
 * <p>底层客户端按「连接超时 + HTTP 版本 + 是否跟随重定向」缓存，上限 8，超出按 LRU 淘汰；
 * 不每次新建实例。连接池大小等调优走 JVM 系统属性，<b>不暴露为本模块配置项</b>。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class JdkHttpClientTransport implements ExchangeTransport {

    /** 默认连接超时。 */
    private static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(3);

    /** 实例的连接超时。 */
    private final Duration connectTimeout;

    /** 实例的 HTTP 版本。 */
    private final HttpClientVersion version;

    /** 底层客户端缓存。 */
    private final HttpClientCache cache;

    /**
     * 构造默认传输：连接超时 3 秒、HTTP/2、跟随重定向。
     */
    public JdkHttpClientTransport() {
        this(DEFAULT_CONNECT_TIMEOUT, HttpClientVersion.HTTP_2, HttpClientCache.DEFAULT_LIMIT);
    }

    /**
     * 构造指定配置的传输。
     *
     * @param connectTimeout 连接超时，非空
     * @param version        HTTP 版本，非空
     * @param cacheLimit     底层客户端缓存上限
     */
    public JdkHttpClientTransport(Duration connectTimeout, HttpClientVersion version, int cacheLimit) {
        this.connectTimeout = connectTimeout;
        this.version = version;
        this.cache = new HttpClientCache(cacheLimit);
    }

    /**
     * 构造指定连接超时的传输实例，供某个第三方单独使用。
     *
     * @param connectTimeout 连接超时，非空
     * @return 传输实例
     */
    public static JdkHttpClientTransport withConnectTimeout(Duration connectTimeout) {
        return new JdkHttpClientTransport(connectTimeout, HttpClientVersion.HTTP_2,
                HttpClientCache.DEFAULT_LIMIT);
    }

    /**
     * 构造指定 HTTP 版本的传输实例，供对 h2 升级有问题的第三方使用。
     *
     * @param version HTTP 版本，非空
     * @return 传输实例
     */
    public static JdkHttpClientTransport withVersion(HttpClientVersion version) {
        return new JdkHttpClientTransport(DEFAULT_CONNECT_TIMEOUT, version,
                HttpClientCache.DEFAULT_LIMIT);
    }

    @Override
    public RawResponse send(RawRequest request) {
        HttpClient client = cache.get(connectTimeout, version, request.isFollowRedirects());
        HttpRequest.Builder builder = HttpRequest.newBuilder(request.getUri())
                .method(request.getMethod(), bodyPublisher(request.getBody()));
        request.getHeaders().forEach((name, values) -> {
            if (name != null) {
                values.forEach(value -> builder.header(name, value));
            }
        });
        if (request.getReadTimeout() != null) {
            builder.timeout(request.getReadTimeout());
        }
        try {
            HttpResponse<byte[]> response = client.send(builder.build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            return RawResponse.builder()
                    .status(response.statusCode())
                    .headers(toMultiValue(response.headers().map()))
                    .body(response.body())
                    .build();
        } catch (IOException e) {
            throw TransportException.of(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw TransportException.of(e);
        }
    }

    /**
     * 获取实例的连接超时。
     *
     * @return 连接超时
     */
    public Duration getConnectTimeout() {
        return connectTimeout;
    }

    /**
     * 获取实例的 HTTP 版本。
     *
     * @return HTTP 版本
     */
    public HttpClientVersion getVersion() {
        return version;
    }

    /**
     * 获取底层客户端缓存。
     *
     * @return 缓存
     */
    public HttpClientCache cache() {
        return cache;
    }

    private static HttpRequest.BodyPublisher bodyPublisher(byte[] body) {
        return body == null || body.length == 0
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofByteArray(body);
    }

    private static Map<String, List<String>> toMultiValue(Map<String, List<String>> headers) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        headers.forEach((name, values) -> {
            if (name != null) {
                result.put(name, new ArrayList<>(values));
            }
        });
        return result;
    }
}
