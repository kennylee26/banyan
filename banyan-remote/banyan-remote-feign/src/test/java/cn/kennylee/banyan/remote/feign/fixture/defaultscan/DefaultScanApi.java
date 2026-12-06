package cn.kennylee.banyan.remote.feign.fixture.defaultscan;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 未配置扫描包时应被默认扫描到的接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "default-scan", url = "http://localhost:18080")
public interface DefaultScanApi {

    /**
     * 无参方法。
     *
     * @return 文本
     */
    @GetMapping("/default-scan")
    String get();
}
