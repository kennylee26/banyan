package cn.kennylee.banyan.remote.feign.fixture.pool;

import cn.kennylee.banyan.remote.RemoteClient;
import cn.kennylee.banyan.remote.TriState;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 全局开启连接池时，显式关闭连接池的样例客户端。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "no-pool-api", url = "${test.remote.url}", connectionPoolEnabled = TriState.DISABLED)
public interface NoPoolApi {

    /**
     * 取服务端看到的来源端口。
     *
     * @return 端口
     */
    @GetMapping("/port")
    String port();
}
