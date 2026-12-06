package cn.kennylee.banyan.remote;

/**
 * 创建远程客户端实例的扩展点。
 *
 * <p>每种传输方式提供一个实现：Feign 返回 Feign 客户端，Dubbo 返回 Dubbo 引用代理。
 * 传输实现同时负责注册期间的 Spring 侧工作，本接口只承担「按描述造出实例」。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public interface RemoteClientFactory {

    /**
     * 创建一个远程客户端实例。
     *
     * @param definition 解析完成的客户端描述
     * @return 实现了 {@code definition.clientType()} 的实例
     */
    Object create(RemoteClientDefinition definition);
}
