package cn.kennylee.banyan.remote.feign.fixture.propertypath;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 服务端路径使用占位符的接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "server-property", path = "${server.base-path:/default-path}")
public interface PropertyPathApi {

    /**
     * 无参方法。
     *
     * @return 文本
     */
    @GetMapping("/echo")
    String echo();
}
