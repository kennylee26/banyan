package cn.kennylee.banyan.remote.feign.fixture.spel;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 校验 SpEL 解析的客户端接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "#{'spel' + '-name'}", url = "#{'http://localhost:' + 18080}",
        contextId = "#{'spel' + '-client'}")
public interface SpelApi {

    /**
     * 无参方法。
     *
     * @return 文本
     */
    @GetMapping("/sample/spel")
    String get();
}
