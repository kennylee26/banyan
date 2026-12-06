package cn.kennylee.banyan.remote.feign.fixture.twoimpl;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 存在两个实现 bean 的服务端接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "server-two-impl")
public interface TwoImplApi {

    /**
     * 无参方法。
     *
     * @return 文本
     */
    @GetMapping("/remote/two-impl")
    String get();
}
