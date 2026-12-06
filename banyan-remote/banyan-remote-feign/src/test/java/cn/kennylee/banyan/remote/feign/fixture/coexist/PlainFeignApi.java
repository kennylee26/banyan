package cn.kennylee.banyan.remote.feign.fixture.coexist;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 原生 Feign 接口，用于验证两种接口并存。
 *
 * @author kennylee
 * @since 0.1.0
 */
@FeignClient(name = "plain-client", url = "http://localhost:18080")
public interface PlainFeignApi {

    /**
     * 无参方法。
     *
     * @return 文本
     */
    @GetMapping("/plain")
    String get();
}
