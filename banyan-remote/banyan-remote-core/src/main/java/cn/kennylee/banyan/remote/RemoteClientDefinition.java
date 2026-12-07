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
 * @param connectTimeout 连接超时，毫秒，{@code -1} 表示未设置
 * @param readTimeout 读取超时，毫秒，{@code -1} 表示未设置
 * @param connectionPool 连接池名，空表示全局默认
 * @param connectionPoolEnabled 是否使用连接池的三态开关
 * @param nameSource 服务名的来源
 * @author kennylee
 * @since 0.1.0
 */
public record RemoteClientDefinition(Class<?> clientType, String name, String contextId, String url, String path,
                                     int connectTimeout, int readTimeout, String connectionPool,
                                     TriState connectionPoolEnabled, NameSource nameSource) {

    /**
     * 复制一份并替换服务名。
     *
     * @param newName 新的服务名
     * @return 新的描述
     */
    public RemoteClientDefinition withName(String newName) {
        return new RemoteClientDefinition(clientType, newName, contextId, url, path, connectTimeout, readTimeout,
                connectionPool, connectionPoolEnabled, nameSource);
    }
}
