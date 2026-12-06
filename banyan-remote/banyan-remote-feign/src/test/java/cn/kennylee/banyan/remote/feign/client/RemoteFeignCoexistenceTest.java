package cn.kennylee.banyan.remote.feign.client;

import cn.kennylee.banyan.remote.RemoteClientConfig;
import cn.kennylee.banyan.remote.feign.fixture.coexist.PlainFeignApi;
import cn.kennylee.banyan.remote.feign.fixture.coexist.RemoteBesideApi;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.openfeign.EnableFeignClients;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 原生 Feign 接口与本组件接口并存的测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
@SpringBootTest(classes = RemoteFeignCoexistenceTest.App.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = RemoteClientConfig.PREFIX + ".client.base-packages=cn.kennylee."
                + "banyan.remote.feign.fixture.coexist")
class RemoteFeignCoexistenceTest {

    @Autowired
    private PlainFeignApi plainFeignApi;

    @Autowired
    private RemoteBesideApi remoteBesideApi;

    /**
     * 两种接口各自注册，互不干扰。
     */
    @Test
    void registersBothKindsOfClients() {
        assertThat(plainFeignApi).isNotNull();
        assertThat(remoteBesideApi).isNotNull();
    }

    /**
     * 样例应用：同时开启原生 Feign 扫描。
     */
    @SpringBootApplication(scanBasePackages = "cn.kennylee.banyan"
            + ".remote.feign.fixture.coexist")
    @EnableFeignClients(basePackages = "cn.kennylee.banyan"
            + ".remote.feign.fixture.coexist")
    static class App {
    }
}
