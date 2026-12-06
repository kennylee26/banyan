package cn.kennylee.banyan.remote;

/**
 * 解析完成的远程客户端描述，交给具体传输实现创建客户端。
 *
 * <p>各属性值可能仍含 {@code ${}} 占位符或 {@code #{}} 表达式，由传输实现负责解析。</p>
 *
 * @param clientType 接口类型
 * @param name 服务名
 * @param contextId 客户端标识
 * @param url 地址前缀，空表示走注册中心
 * @param path 接口级别的基础路径
 * @param nameSource 服务名的来源
 * @author kennylee
 * @since 0.1.0
 */
public record RemoteClientDefinition(Class<?> clientType, String name, String contextId, String url, String path,
                                     NameSource nameSource) {
}
