package cn.kennylee.banyan.remote.feign.fixture.noon;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 没有实现 bean 的服务端接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "server-no-impl")
public interface NoImplApi {

    /**
     * 无实现的方法。
     *
     * @return 文本
     */
    @GetMapping("/remote/no-impl")
    String get();
}
