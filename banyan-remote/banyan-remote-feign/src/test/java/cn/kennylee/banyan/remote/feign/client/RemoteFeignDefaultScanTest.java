package cn.kennylee.banyan.remote.feign.client;

import cn.kennylee.banyan.remote.feign.fixture.defaultscan.DefaultScanApi;
import cn.kennylee.banyan.remote.feign.fixture.defaultscan.DefaultScanApp;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 未配置扫描包时默认扫描启动类所在包的测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
@SpringBootTest(classes = DefaultScanApp.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
class RemoteFeignDefaultScanTest {

    @Autowired
    private DefaultScanApi defaultScanApi;

    /**
     * 默认扫描启动类所在包。
     */
    @Test
    void scansApplicationPackageByDefault() {
        assertThat(defaultScanApi).isNotNull();
    }
}
