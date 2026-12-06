package cn.kennylee.banyan.remote.feign.fixture.placeholder;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 校验占位符解析的客户端接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "${sample.name:fallback-name}",
        url = "${sample.url:http://localhost:18080}",
        contextId = "${sample.context:placeholder-client}")
public interface PlaceholderApi {

    /**
     * 无参方法。
     *
     * @return 文本
     */
    @GetMapping("/sample/placeholder")
    String get();
}
