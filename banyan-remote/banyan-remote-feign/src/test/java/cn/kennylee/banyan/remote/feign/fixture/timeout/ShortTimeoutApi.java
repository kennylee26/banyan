package cn.kennylee.banyan.remote.feign.fixture.timeout;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 读取超时较短的客户端，用于验证超时生效。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "short-timeout", url = "${test.remote.url}", readTimeout = 100)
public interface ShortTimeoutApi {

    /**
     * 调用服务端。
     *
     * @return 响应内容
     */
    @GetMapping("/slow")
    String call();
}
