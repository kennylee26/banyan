package cn.kennylee.banyan.remote.feign.fixture.serveronly;

import cn.kennylee.banyan.remote.RemoteClient;

/**
 * 只出现在服务端扫描包里的接口：不需要服务名，也不应注册客户端。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(url = "http://localhost:18080")
public interface ServerOnlyApi {
}
