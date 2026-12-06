package cn.kennylee.banyan.remote.feign.fixture.autoconfigured;

import cn.kennylee.banyan.remote.RemoteClient;

/**
 * 自动命名模式下按服务配置了名称的客户端接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(url = "http://localhost:18080")
public interface AutoConfiguredApi {
}
