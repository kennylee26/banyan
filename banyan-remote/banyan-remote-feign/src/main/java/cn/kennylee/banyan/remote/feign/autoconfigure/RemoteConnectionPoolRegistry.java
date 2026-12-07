package cn.kennylee.banyan.remote.feign.autoconfigure;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 记录每个客户端实际使用的连接池设置，供该客户端的子上下文创建连接池。
 *
 * <p>键为该客户端的 {@code contextId}，与 OpenFeign 子上下文的名称一致。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public class RemoteConnectionPoolRegistry {

    private final Map<String, RemoteConnectionPoolSettings> settings = new ConcurrentHashMap<>();

    /**
     * 记录一个客户端使用的连接池。
     *
     * @param contextId 客户端标识
     * @param poolSettings 连接池设置
     */
    public void put(String contextId, RemoteConnectionPoolSettings poolSettings) {
        settings.put(contextId, poolSettings);
    }

    /**
     * 取一个客户端使用的连接池。
     *
     * @param contextId 客户端标识
     * @return 连接池设置，未记录时返回 {@code null}
     */
    public RemoteConnectionPoolSettings get(String contextId) {
        return settings.get(contextId);
    }
}
