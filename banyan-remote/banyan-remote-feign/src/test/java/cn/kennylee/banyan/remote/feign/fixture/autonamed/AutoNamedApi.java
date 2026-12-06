package cn.kennylee.banyan.remote.feign.fixture.autonamed;

import cn.kennylee.banyan.remote.RemoteClient;

/**
 * 自动命名模式下未配置服务的客户端接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(url = "http://localhost:18080")
public interface AutoNamedApi {
}
