package cn.kennylee.banyan.remote.feign.fixture.coexist;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 与原生 Feign 接口并存的声明式接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "remote-beside", url = "http://localhost:18080")
public interface RemoteBesideApi {

    /**
     * 无参方法。
     *
     * @return 文本
     */
    @GetMapping("/beside")
    String get();
}
