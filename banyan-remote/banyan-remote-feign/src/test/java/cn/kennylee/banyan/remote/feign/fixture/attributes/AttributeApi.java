package cn.kennylee.banyan.remote.feign.fixture.attributes;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 带 Feign 专属属性的客户端接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "sample", url = "http://localhost:18080", primary = true,
        configuration = AttributeFeignConfig.class, fallback = AttributeApiFallback.class)
public interface AttributeApi {

    /**
     * 无参方法。
     *
     * @return 文本
     */
    @GetMapping("/fixture/attributes")
    String get();
}
