package cn.kennylee.banyan.remote.feign.fixture.tristate;

import cn.kennylee.banyan.remote.RemoteClient;
import cn.kennylee.banyan.remote.TriState;

/**
 * 注解强制关闭调用端的接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "sample", url = "http://localhost:18080", client = TriState.DISABLED)
public interface ClientOffApi {
}
