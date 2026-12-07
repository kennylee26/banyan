package cn.kennylee.banyan.remote.feign.fixture.pool;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 使用连接池的样例客户端。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "okhttp-pool-api", url = "${test.remote.url}", connectionPool = "okhttp-pool")
public interface OkHttpPoolApi {

    /**
     * 取服务端看到的来源端口。
     *
     * @return 端口
     */
    @GetMapping("/port")
    String port();
}
