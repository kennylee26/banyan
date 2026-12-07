package cn.kennylee.banyan.remote.feign.fixture.undefinedpool;

import cn.kennylee.banyan.remote.RemoteClient;

/**
 * 引用了未定义连接池的客户端，用于校验启动失败。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "pool-sample", connectionPool = "missing-pool")
public interface UndefinedPoolApi {
}
