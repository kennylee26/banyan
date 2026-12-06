package cn.kennylee.banyan.remote.feign.fixture.forced;

import cn.kennylee.banyan.remote.RemoteClient;
import cn.kennylee.banyan.remote.TriState;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 注解强制开启服务端的接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "server-forced", server = TriState.ENABLED)
public interface ForcedServerApi {

    /**
     * 无参方法。
     *
     * @return 文本
     */
    @GetMapping("/remote/forced")
    String get();
}
