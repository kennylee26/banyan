package cn.kennylee.banyan.remote;

import java.util.Objects;

/**
 * 把接口与注解解析成远程客户端描述。
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class RemoteClientResolver {

    private RemoteClientResolver() {
    }

    /**
     * 解析远程客户端描述，要求服务名可用。
     *
     * @param clientType 接口类型
     * @param annotation 接口上的注解
     * @param settings 服务名相关配置
     * @return 解析完成的描述
     * @throws IllegalStateException {@code auto-name} 关闭且未填写 {@code name} 时抛出
     */
    public static RemoteClientDefinition resolve(Class<?> clientType, RemoteClient annotation,
                                                 RemoteNameSettings settings) {
        return resolve(clientType, annotation, settings, true);
    }

    /**
     * 解析远程客户端描述。
     *
     * <p>{@code contextId} 未填写时取接口全限定名把点换成短横线；{@code url} 未填写且
     * {@code auto-name} 开启时生成按服务配置的占位符。</p>
     *
     * @param clientType 接口类型
     * @param annotation 接口上的注解
     * @param settings 服务名相关配置
     * @param requireName 是否要求服务名可用；纯服务端接口不需要服务名
     * @return 解析完成的描述
     * @throws IllegalStateException 要求服务名、{@code auto-name} 关闭且未填写 {@code name} 时抛出
     */
    public static RemoteClientDefinition resolve(Class<?> clientType, RemoteClient annotation,
                                                 RemoteNameSettings settings, boolean requireName) {
        Objects.requireNonNull(clientType, "clientType");
        Objects.requireNonNull(annotation, "annotation");
        Objects.requireNonNull(settings, "settings");

        String contextId = isBlank(annotation.contextId())
                ? clientType.getName().replace('.', '-')
                : annotation.contextId();
        String serviceKey = settings.autoName()
                ? ServiceKey.of(clientType.getPackageName(), settings.serviceNameDepth())
                : null;

        String name = annotation.name();
        NameSource nameSource;
        if (!isBlank(name)) {
            nameSource = NameSource.ANNOTATION;
        } else if (!settings.autoName()) {
            if (requireName) {
                throw new IllegalStateException("Remote client " + clientType.getName()
                        + " does not declare a name. Set @RemoteClient(name = \"...\") or enable "
                        + RemoteClientConfig.PREFIX + ".auto-name.");
            }
            name = "";
            nameSource = NameSource.NONE;
        } else {
            name = "${" + RemoteClientConfig.PREFIX + ".services." + serviceKey + ".name:" + serviceKey + "}";
            nameSource = hasConfiguredName(settings, serviceKey) ? NameSource.YAML : NameSource.PACKAGE;
        }

        String url = annotation.url();
        if (isBlank(url) && settings.autoName()) {
            url = "${" + RemoteClientConfig.PREFIX + ".services." + serviceKey + ".url:}";
        }

        return new RemoteClientDefinition(clientType, name, contextId, url, annotation.path(),
                annotation.connectTimeout(), annotation.readTimeout(), annotation.connectionPool(),
                annotation.connectionPoolEnabled(), nameSource);
    }

    private static boolean hasConfiguredName(RemoteNameSettings settings, String serviceKey) {
        RemoteNameSettings.ServiceName service = settings.services().get(serviceKey);
        return service != null && !isBlank(service.name());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
