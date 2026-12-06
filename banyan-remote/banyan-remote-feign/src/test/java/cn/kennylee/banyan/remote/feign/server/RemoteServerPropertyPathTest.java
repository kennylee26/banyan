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
 * 服务端映射路径的占位符解析测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
@SpringBootTest(classes = RemoteServerPropertyPathTest.App.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                RemoteClientConfig.PREFIX + ".client.enabled=false",
                RemoteClientConfig.PREFIX + ".server.enabled=true",
                RemoteClientConfig.PREFIX + ".server.base-packages=cn.kennylee.banyan"
                        + ".remote.feign.fixture.propertypath",
                "server.base-path=/resolved"
        })
@AutoConfigureMockMvc
class RemoteServerPropertyPathTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * 接口上的路径占位符按环境解析后再注册。
     *
     * @throws Exception 请求失败
     */
    @Test
    void resolvesPathPlaceholder() throws Exception {
        mockMvc.perform(get("/resolved/echo"))
                .andExpect(status().isOk())
                .andExpect(content().string("resolved-path"));
    }

    /**
     * 样例应用。
     */
    @SpringBootApplication(scanBasePackages = "cn.kennylee.banyan"
            + ".remote.feign.fixture.propertypath")
    static class App {
    }
}
