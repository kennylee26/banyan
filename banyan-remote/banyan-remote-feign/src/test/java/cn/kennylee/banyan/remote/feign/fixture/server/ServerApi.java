package cn.kennylee.banyan.remote.feign.fixture.server;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 服务端样例接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "server-sample")
public interface ServerApi {

    /**
     * 回显。
     *
     * @param body 请求体
     * @return 前缀加原文
     */
    @PostMapping("/remote/echo")
    String echo(@RequestBody String body);
}
