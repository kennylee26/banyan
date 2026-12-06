package cn.kennylee.banyan.remote.feign.server;

import cn.kennylee.banyan.remote.RemoteClientConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 服务端存在多个实现时的启动失败测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RemoteServerMultipleImplTest {

    /**
     * 同一接口有两个实现 bean 时启动失败，错误信息列出候选 bean。
     */
    @Test
    void failsWhenMultipleImplementationsExist() {
        assertThatThrownBy(() -> new SpringApplicationBuilder(App.class).run(
                        "--server.port=0",
                        "--" + RemoteClientConfig.PREFIX + ".client.enabled=false",
                        "--" + RemoteClientConfig.PREFIX + ".server.enabled=true",
                        "--" + RemoteClientConfig.PREFIX + ".server.base-packages=cn.kennylee."
                                + "banyan.remote.feign.fixture.twoimpl"))
                .hasStackTraceContaining("Multiple implementations")
                .hasStackTraceContaining("twoImplApiImplOne")
                .hasStackTraceContaining("twoImplApiImplTwo");
    }

    /**
     * 样例应用。
     */
    @SpringBootApplication(scanBasePackages = "cn.kennylee.banyan"
            + ".remote.feign.fixture.twoimpl")
    static class App {
    }
}
