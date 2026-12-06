package cn.kennylee.banyan.remote.feign.server;

import cn.kennylee.banyan.remote.RemoteClientConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 服务端开启但找不到实现 bean 的测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
@SpringBootTest(classes = RemoteServerNoImplTest.App.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                RemoteClientConfig.PREFIX + ".client.enabled=false",
                RemoteClientConfig.PREFIX + ".server.enabled=true",
                RemoteClientConfig.PREFIX + ".server.base-packages="
                        + "cn.kennylee.banyan.remote.feign.fixture.noon"
        })
@AutoConfigureMockMvc
class RemoteServerNoImplTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * 找不到实现 bean 时跳过该接口。
     *
     * @throws Exception 请求失败
     */
    @Test
    void skipsInterfaceWithoutImplementation() throws Exception {
        mockMvc.perform(get("/remote/no-impl"))
                .andExpect(status().isNotFound());
    }

    /**
     * 样例应用，只扫描没有实现的接口包。
     */
    @SpringBootApplication(scanBasePackages = "cn.kennylee.banyan.remote.feign.fixture.noon")
    static class App {
    }
}
