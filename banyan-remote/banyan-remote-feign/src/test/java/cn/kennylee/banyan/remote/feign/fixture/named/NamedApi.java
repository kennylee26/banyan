package cn.kennylee.banyan.remote.feign.fixture.named;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 显式填写名称的客户端接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "sample", url = "http://localhost:18080")
public interface NamedApi {

    /**
     * 回显。
     *
     * @param body 请求体
     * @return 原文
     */
    @PostMapping("/sample/echo")
    String echo(@RequestBody String body);
}
