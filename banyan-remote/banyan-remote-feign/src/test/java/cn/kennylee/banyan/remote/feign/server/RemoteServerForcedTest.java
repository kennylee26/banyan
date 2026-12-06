package cn.kennylee.banyan.remote.feign.server;

import cn.kennylee.banyan.remote.RemoteClientConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 注解强制开启服务端的测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
@SpringBootTest(classes = RemoteServerForcedTest.App.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                RemoteClientConfig.PREFIX + ".client.enabled=false",
                RemoteClientConfig.PREFIX + ".server.base-packages="
                        + "cn.kennylee.banyan.remote.feign.fixture.forced"
        })
@AutoConfigureMockMvc
class RemoteServerForcedTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * yaml 未开启服务端，注解强制开启时仍然生成映射。
     *
     * @throws Exception 请求失败
     */
    @Test
    void annotationEnablesServer() throws Exception {
        mockMvc.perform(get("/remote/forced"))
                .andExpect(status().isOk())
                .andExpect(content().string("forced"));
    }

    /**
     * 样例应用。
     */
    @SpringBootApplication(scanBasePackages = "cn.kennylee.banyan.remote.feign.fixture.forced")
    static class App {
    }
}
