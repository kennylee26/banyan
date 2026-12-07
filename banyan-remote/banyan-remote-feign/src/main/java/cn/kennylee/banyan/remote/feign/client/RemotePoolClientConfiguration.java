package cn.kennylee.banyan.remote.feign.client;

import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteConnectionPoolRegistry;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteConnectionPoolSettings;
import feign.Client;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;

/**
 * 在客户端自己的子上下文中注册连接池客户端。
 *
 * <p>OpenFeign 按 {@code contextId} 从客户端子上下文取 {@code feign.Client}，因此把连接池注册在这里，
 * 既能按接口使用不同的池，也不会影响应用中原生的 {@code @FeignClient} 接口。</p>
 *
 * <p>底层连接池由父上下文按池名缓存，同名池的接口共用同一个；这里注册的主候选 bean 覆盖
 * OpenFeign 默认按 classpath 选出的客户端。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@Configuration(proxyBeanMethods = false)
public class RemotePoolClientConfiguration {

    private static final String CLIENT_NAME_PROPERTY = "spring.cloud.openfeign.client.name";

    /**
     * 注册该客户端使用的连接池客户端。
     *
     * @param environment 子上下文环境，其中的名字即该客户端的 {@code contextId}
     * @param applicationContext 子上下文
     * @return 连接池客户端
     */
    @Bean
    @Primary
    public Client remotePoolClient(Environment environment, ApplicationContext applicationContext) {
        String contextId = environment.getProperty(CLIENT_NAME_PROPERTY);
        ApplicationContext parent = applicationContext.getParent();
        if (parent == null) {
            throw new IllegalStateException("Remote connection pool requires a parent application context.");
        }
        RemoteConnectionPoolSettings settings = parent.getBean(RemoteConnectionPoolRegistry.class).get(contextId);
        if (settings == null) {
            throw new IllegalStateException("No connection pool settings for remote client " + contextId + ".");
        }
        Client client = parent.getBean(RemoteConnectionPoolClients.class).client(settings);
        return RemoteLoadBalancerClientWrapper.wrap(client, parent);
    }
}
