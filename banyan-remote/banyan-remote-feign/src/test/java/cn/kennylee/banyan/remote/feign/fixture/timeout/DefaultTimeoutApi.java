package cn.kennylee.banyan.remote.feign.fixture.timeout;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 未填写超时的客户端，用于验证全局配置生效。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "default-timeout", url = "${test.remote.url}")
public interface DefaultTimeoutApi {

    /**
     * 调用服务端。
     *
     * @return 响应内容
     */
    @GetMapping("/slow")
    String call();
}
