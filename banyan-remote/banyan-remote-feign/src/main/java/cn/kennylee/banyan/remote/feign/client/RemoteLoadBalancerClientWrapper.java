package cn.kennylee.banyan.remote.feign.client;

import feign.Client;
import org.springframework.context.ApplicationContext;
import org.springframework.util.ClassUtils;

import java.lang.reflect.Constructor;

/**
 * 给连接池客户端套上负载均衡包装，使通过服务名调用时同样使用该连接池。
 *
 * <p>Spring Cloud LoadBalancer 不是本模块的必需依赖，因此这里全部通过反射访问：
 * classpath 中没有它时 {@link #wrap} 原样返回客户端，也不会因缺少类而加载失败。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class RemoteLoadBalancerClientWrapper {

    private static final String LOAD_BALANCER_CLIENT =
            "org.springframework.cloud.client.loadbalancer.LoadBalancerClient";

    private static final String LOAD_BALANCER_FACTORY =
            "org.springframework.cloud.loadbalancer.support.LoadBalancerClientFactory";

    private static final String FEIGN_LOAD_BALANCER_CLIENT =
            "org.springframework.cloud.openfeign.loadbalancer.FeignBlockingLoadBalancerClient";

    private RemoteLoadBalancerClientWrapper() {
    }

    /**
     * 存在负载均衡器时包装客户端，否则原样返回。
     *
     * @param delegate 连接池客户端
     * @param parent 父上下文
     * @return 包装后的客户端
     */
    public static Client wrap(Client delegate, ApplicationContext parent) {
        ClassLoader classLoader = RemoteLoadBalancerClientWrapper.class.getClassLoader();
        if (!ClassUtils.isPresent(LOAD_BALANCER_CLIENT, classLoader)
                || !ClassUtils.isPresent(LOAD_BALANCER_FACTORY, classLoader)
                || !ClassUtils.isPresent(FEIGN_LOAD_BALANCER_CLIENT, classLoader)) {
            return delegate;
        }
        try {
            Class<?> loadBalancerClass = ClassUtils.forName(LOAD_BALANCER_CLIENT, classLoader);
            Object loadBalancer = parent.getBeanProvider(loadBalancerClass).getIfAvailable();
            if (loadBalancer == null) {
                return delegate;
            }
            Class<?> factoryClass = ClassUtils.forName(LOAD_BALANCER_FACTORY, classLoader);
            Object factory = parent.getBean(factoryClass);
            Class<?> wrapperClass = ClassUtils.forName(FEIGN_LOAD_BALANCER_CLIENT, classLoader);
            Constructor<?> constructor = wrapperClass.getConstructor(Client.class, loadBalancerClass, factoryClass);
            return (Client) constructor.newInstance(delegate, loadBalancer, factory);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Cannot wrap connection pool client with load balancer.", exception);
        }
    }
}
