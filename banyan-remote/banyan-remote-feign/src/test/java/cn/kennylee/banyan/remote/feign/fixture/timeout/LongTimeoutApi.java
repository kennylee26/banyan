package cn.kennylee.banyan.remote.feign.fixture.timeout;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 读取超时较长的客户端，与 {@link ShortTimeoutApi} 调用同一个服务。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "long-timeout", url = "${test.remote.url}", readTimeout = 3000)
public interface LongTimeoutApi {

    /**
     * 调用服务端。
     *
     * @return 响应内容
     */
    @GetMapping("/slow")
    String call();
}
