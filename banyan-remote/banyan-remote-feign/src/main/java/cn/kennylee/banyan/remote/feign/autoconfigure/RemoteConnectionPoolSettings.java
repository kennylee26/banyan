package cn.kennylee.banyan.remote.feign.autoconfigure;

import java.util.concurrent.TimeUnit;

/**
 * 一个接口实际使用的连接池设置，未填写的属性已补齐默认值。
 *
 * @param poolName 池名，使用全局默认池时为空
 * @param implementation 实现类型，{@code http-client5} 或 {@code okhttp}
 * @param maxConnections 最大连接数
 * @param maxConnectionsPerRoute 每个路由的最大连接数，仅 HttpClient 5
 * @param timeToLive 连接存活时间
 * @param timeToLiveUnit 连接存活时间的单位
 * @param connectionRequestTimeout 等待空闲连接的最长时间，仅 HttpClient 5
 * @param connectionRequestTimeoutUnit 等待空闲连接时间的单位，仅 HttpClient 5
 * @param poolReusePolicy 空闲连接取用顺序，仅 HttpClient 5
 * @param poolConcurrencyPolicy 连接池并发策略，仅 HttpClient 5
 * @author kennylee
 * @since 0.1.0
 */
public record RemoteConnectionPoolSettings(String poolName, String implementation, int maxConnections,
                                           int maxConnectionsPerRoute, long timeToLive, TimeUnit timeToLiveUnit,
                                           int connectionRequestTimeout, TimeUnit connectionRequestTimeoutUnit,
                                           String poolReusePolicy, String poolConcurrencyPolicy) {
}
