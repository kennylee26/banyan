package cn.kennylee.banyan.remote.feign.client;

import cn.kennylee.banyan.remote.RemoteClientDefinition;
import org.springframework.cloud.openfeign.FeignClientProperties;

/**
 * 按优先级计算接口实际生效的超时。
 *
 * <p>连接超时与读取超时各自独立取值，顺序为：注解属性、OpenFeign 原生按客户端配置、本模块的全局配置。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
final class RemoteTimeoutResolver {

    private RemoteTimeoutResolver() {
    }

    /**
     * 计算实际生效的超时。
     *
     * @param definition 客户端描述
     * @param properties OpenFeign 原生配置，可为 {@code null}
     * @param globalConnect 本模块的全局连接超时
     * @param globalRead 本模块的全局读取超时
     * @return 实际生效的超时
     */
    static Timeouts resolve(RemoteClientDefinition definition, FeignClientProperties properties,
                            int globalConnect, int globalRead) {
        FeignClientProperties.FeignClientConfiguration config = nativeConfig(definition, properties);
        Integer nativeConnect = config == null ? null : config.getConnectTimeout();
        Integer nativeRead = config == null ? null : config.getReadTimeout();
        int connect = definition.connectTimeout() != -1
                ? definition.connectTimeout()
                : nativeConnect != null ? nativeConnect : globalConnect;
        int read = definition.readTimeout() != -1
                ? definition.readTimeout()
                : nativeRead != null ? nativeRead : globalRead;
        return new Timeouts(connect, read);
    }

    private static FeignClientProperties.FeignClientConfiguration nativeConfig(RemoteClientDefinition definition,
                                                                               FeignClientProperties properties) {
        if (properties == null) {
            return null;
        }
        // OpenFeign 4.x 按 contextId 查配置；contextId 未命中再回落到 name
        FeignClientProperties.FeignClientConfiguration byContextId =
                properties.getConfig().get(definition.contextId());
        if (byContextId != null) {
            return byContextId;
        }
        return properties.getConfig().get(definition.name());
    }

    /**
     * 是否跟随重定向，未配置时默认 true。
     *
     * @param definition 客户端描述
     * @param properties 原生配置
     * @return 是否跟随重定向
     */
    static boolean followRedirects(RemoteClientDefinition definition, FeignClientProperties properties) {
        FeignClientProperties.FeignClientConfiguration config = nativeConfig(definition, properties);
        Boolean value = config == null ? null : config.isFollowRedirects();
        return value == null || value;
    }

    /**
     * 实际生效的超时，单位毫秒。
     *
     * @param connectTimeout 连接超时
     * @param readTimeout 读取超时
     * @author kennylee
     * @since 0.1.0
     */
    record Timeouts(int connectTimeout, int readTimeout) {
    }
}
