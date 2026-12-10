package cn.kennylee.banyan.remote.feign.client;

import cn.kennylee.banyan.remote.RemoteClient;
import cn.kennylee.banyan.remote.RemoteClientDefinition;
import cn.kennylee.banyan.remote.RemoteClientFactory;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteClientValueResolver;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteFeignProperties;
import feign.Request;
import org.springframework.cloud.openfeign.FeignClientProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.concurrent.TimeUnit;

/**
 * 用 OpenFeign 创建客户端实例。
 *
 * @author kennylee
 * @since 0.1.0
 */
public class FeignRemoteClientFactory implements RemoteClientFactory {

    private final ApplicationContext context;

    private final RemoteClientValueResolver resolver;

    /**
     * 构造工厂。
     *
     * @param context 应用上下文
     * @param resolver 属性解析器
     */
    public FeignRemoteClientFactory(ApplicationContext context, RemoteClientValueResolver resolver) {
        this.context = context;
        this.resolver = resolver;
    }

    @Override
    public Object create(RemoteClientDefinition definition) {
        String name = resolver.resolve(definition.name());
        validateName(name);
        RemoteFeignClientFactoryBean factoryBean = new RemoteFeignClientFactoryBean(effectiveOptions(definition, name));
        factoryBean.setType(definition.clientType());
        factoryBean.setName(name);
        factoryBean.setContextId(orEmpty(resolver.resolve(definition.contextId())));
        factoryBean.setUrl(orEmpty(resolver.resolve(definition.url())));
        factoryBean.setPath(orEmpty(resolver.resolve(definition.path())));
        applyFeignAttributes(definition, factoryBean);
        factoryBean.setBeanFactory(context);
        factoryBean.setApplicationContext(context);
        return factoryBean.getObject();
    }

    /**
     * 计算实际生效的超时。
     *
     * @param definition 客户端描述
     * @param name 解析后的服务名
     * @return Feign 的选项
     */
    private Request.Options effectiveOptions(RemoteClientDefinition definition, String name) {
        // 使用方注册了自定义 Options 时不再覆盖
        Request.Options custom = context.getBeanProvider(Request.Options.class).getIfAvailable();
        if (custom != null) {
            return custom;
        }
        FeignClientProperties properties = context.getBeanProvider(FeignClientProperties.class).getIfAvailable();
        RemoteFeignProperties remote = context.getBeanProvider(RemoteFeignProperties.class).getIfAvailable();
        RemoteFeignProperties defaults = new RemoteFeignProperties();
        int globalConnect = remote == null ? defaults.getConnectTimeout() : remote.getConnectTimeout();
        int globalRead = remote == null ? defaults.getReadTimeout() : remote.getReadTimeout();
        RemoteTimeoutResolver.Timeouts timeouts = RemoteTimeoutResolver.resolve(
                definition.withName(name), properties, globalConnect, globalRead);
        boolean followRedirects = RemoteTimeoutResolver.followRedirects(definition, properties);
        return new Request.Options(timeouts.connectTimeout(), TimeUnit.MILLISECONDS,
                timeouts.readTimeout(), TimeUnit.MILLISECONDS, followRedirects);
    }

    /**
     * 把 Feign 专属属性透传给工厂。
     *
     * @param definition 客户端描述
     * @param factoryBean Feign 工厂
     */
    private void applyFeignAttributes(RemoteClientDefinition definition, RemoteFeignClientFactoryBean factoryBean) {
        RemoteClient annotation = definition.clientType().getAnnotation(RemoteClient.class);
        if (annotation == null) {
            return;
        }
        if (annotation.fallback() != void.class) {
            factoryBean.setFallback(annotation.fallback());
        }
        if (annotation.fallbackFactory() != void.class) {
            factoryBean.setFallbackFactory(annotation.fallbackFactory());
        }
    }

    /**
     * 校验服务名是合法主机名，与 OpenFeign 注册器的规则保持一致。
     *
     * @param name 服务名
     */
    private void validateName(String name) {
        if (!StringUtils.hasText(name)) {
            throw new IllegalStateException("Service id must not be blank");
        }
        String host = null;
        try {
            String candidate = name.startsWith("http://") || name.startsWith("https://")
                    ? name : "http://" + name;
            host = new URI(candidate).getHost();
        } catch (URISyntaxException ignored) {
            // 留给下面的统一报错
        }
        if (host == null) {
            throw new IllegalStateException("Service id not legal hostname (" + name + ")");
        }
    }

    private String orEmpty(String value) {
        return value == null ? "" : value;
    }
}
