package cn.kennylee.banyan.remote.feign.server;

import cn.kennylee.banyan.remote.RemoteClientConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 服务端默认关闭的测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
@SpringBootTest(classes = RemoteServerDisabledTest.App.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                RemoteClientConfig.PREFIX + ".client.enabled=false",
                RemoteClientConfig.PREFIX + ".server.base-packages=cn.kennylee.banyan"
                        + ".remote.feign.fixture.server"
        })
@AutoConfigureMockMvc
class RemoteServerDisabledTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * 未开启服务端时不生成映射。
     *
     * @throws Exception 请求失败
     */
    @Test
    void generatesNothingByDefault() throws Exception {
        mockMvc.perform(post("/remote/echo")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("x"))
                .andExpect(status().isNotFound());
    }

    /**
     * 样例应用。
     */
    @SpringBootApplication(scanBasePackages = "cn.kennylee.banyan.remote.feign.fixture.server")
    static class App {
    }
}
