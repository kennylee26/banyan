package cn.kennylee.banyan.remote.feign.autoconfigure;

import cn.kennylee.banyan.remote.RemoteClientConfig;
import cn.kennylee.banyan.remote.RemoteClientFactory;
import cn.kennylee.banyan.remote.feign.client.FeignRemoteClientFactory;
import cn.kennylee.banyan.remote.feign.client.RemoteClientRegistrar;
import cn.kennylee.banyan.remote.feign.client.RemoteConnectionPoolClients;
import cn.kennylee.banyan.remote.feign.client.RemoteClientRegistry;
import cn.kennylee.banyan.remote.feign.server.RemoteResponseBodyRegistrar;
import cn.kennylee.banyan.remote.feign.server.RemoteServerRegistrar;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * 远程客户端的 Feign 实现：客户端注册与服务端 controller 生成。
 *
 * @author kennylee
 * @since 0.1.0
 */
@AutoConfiguration
@ConditionalOnClass(name = "feign.Feign")
@ConditionalOnProperty(prefix = RemoteClientConfig.PREFIX, name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(RemoteFeignProperties.class)
@Import(RemoteClientRegistrar.class)
public class RemoteFeignAutoConfiguration {

    /**
     * 属性解析器。
     *
     * @param context 应用上下文
     * @return 属性解析器
     */
    @Bean
    @ConditionalOnMissingBean
    public RemoteClientValueResolver remoteClientValueResolver(ApplicationContext context) {
        return new RemoteClientValueResolver(context.getEnvironment(), context);
    }

    /**
     * Feign 客户端工厂。
     *
     * @param context 应用上下文
     * @param resolver 属性解析器
     * @return 客户端工厂
     */
    @Bean
    @ConditionalOnMissingBean(RemoteClientFactory.class)
    public RemoteClientFactory remoteClientFactory(ApplicationContext context,
                                                   RemoteClientValueResolver resolver) {
        return new FeignRemoteClientFactory(context, resolver);
    }

    /**
     * 按池名缓存连接池客户端，应用关闭时释放。
     *
     * @return 连接池客户端缓存
     */
    @Bean
    @ConditionalOnMissingBean
    public RemoteConnectionPoolClients remoteConnectionPoolClients() {
        return new RemoteConnectionPoolClients();
    }

    /**
     * 服务端注册器：只在 Servlet MVC 场景下装配。
     *
     * @param context 应用上下文
     * @return 服务端注册器
     */
    @Bean
    @ConditionalOnClass(name = "org.springframework.web.servlet.DispatcherServlet")
    @ConditionalOnMissingBean
    public RemoteServerRegistrar remoteServerRegistrar(ApplicationContext context,
                                                       RemoteClientValueResolver resolver) {
        return new RemoteServerRegistrar(context, context.getBean(RemoteClientRegistry.class), resolver);
    }

    /**
     * 把远程客户端接口的返回值一律按响应体处理。
     *
     * @param context 应用上下文
     * @return 响应体处理器注册器
     */
    @Bean
    @ConditionalOnClass(name = "org.springframework.web.servlet.DispatcherServlet")
    @ConditionalOnMissingBean
    public RemoteResponseBodyRegistrar remoteResponseBodyRegistrar(ApplicationContext context) {
        return new RemoteResponseBodyRegistrar(context);
    }
}
