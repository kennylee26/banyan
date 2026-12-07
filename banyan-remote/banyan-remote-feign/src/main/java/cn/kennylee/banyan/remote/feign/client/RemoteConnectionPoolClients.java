package cn.kennylee.banyan.remote.feign.client;

import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteConnectionPoolSettings;
import feign.Client;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.util.ClassUtils;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 按池名缓存连接池客户端，同名池的接口共用一个池；应用关闭时统一释放。
 *
 * <p>实现类按需反射加载：应用缺少某一种实现时，只有选用了它才会失败。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public class RemoteConnectionPoolClients implements DisposableBean {

    private static final Logger LOG = LoggerFactory.getLogger(RemoteConnectionPoolClients.class);

    private final Map<String, PooledClient> clients = new ConcurrentHashMap<>();

    /**
     * 取一个连接池客户端，同名的池只创建一次。
     *
     * @param settings 连接池设置
     * @return Feign 客户端
     */
    public Client client(RemoteConnectionPoolSettings settings) {
        return clients.computeIfAbsent(key(settings), ignored -> create(settings)).client();
    }

    private String key(RemoteConnectionPoolSettings settings) {
        return settings.poolName() == null || settings.poolName().isBlank()
                ? "default:" + settings.implementation()
                : "pool:" + settings.poolName();
    }

    private PooledClient create(RemoteConnectionPoolSettings settings) {
        String factoryClass = switch (settings.implementation()) {
            case "okhttp" -> OkHttpPoolClientFactory.class.getName();
            case "http-client5" -> HttpClient5PoolClientFactory.class.getName();
            default -> throw new IllegalStateException("Unsupported connection pool implementation: "
                    + settings.implementation());
        };
        try {
            Class<?> factory = ClassUtils.forName(factoryClass, getClass().getClassLoader());
            return (PooledClient) factory.getMethod("create", RemoteConnectionPoolSettings.class)
                    .invoke(null, settings);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Cannot create connection pool for " + settings.poolName(), exception);
        }
    }

    /**
     * 释放所有连接池。释放失败只记 WARN，不影响应用关闭。
     */
    @Override
    public void destroy() {
        for (Map.Entry<String, PooledClient> entry : clients.entrySet()) {
            try {
                if (entry.getValue().resource() != null) {
                    entry.getValue().resource().close();
                }
            } catch (Exception exception) {
                LOG.warn("Failed to close connection pool {}.", entry.getKey(), exception);
            }
        }
        clients.clear();
    }
}
