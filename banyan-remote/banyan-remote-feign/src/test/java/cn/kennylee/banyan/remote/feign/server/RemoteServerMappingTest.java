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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 服务端生成 controller 的测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
@SpringBootTest(classes = RemoteServerMappingTest.App.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                RemoteClientConfig.PREFIX + ".client.enabled=false",
                RemoteClientConfig.PREFIX + ".server.enabled=true",
                RemoteClientConfig.PREFIX + ".server.base-packages=cn.kennylee.banyan"
                        + ".remote.feign.fixture.server"
        })
@AutoConfigureMockMvc
class RemoteServerMappingTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * 不写 controller 即可调用到实现 bean。
     *
     * @throws Exception 请求失败
     */
    @Test
    void routesToImplementation() throws Exception {
        mockMvc.perform(post("/remote/echo")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("x"))
                .andExpect(status().isOk())
                .andExpect(content().string("impl:x"));
    }

    /**
     * 接口参数上的校验注解生效，实现类无需重复标注。
     *
     * @throws Exception 请求失败
     */
    @Test
    void appliesValidationFromInterface() throws Exception {
        // when / then
        mockMvc.perform(post("/remote/validated")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/remote/validated")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"a\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string("ok:a"));
    }

    /**
     * 样例应用。
     */
    @SpringBootApplication(scanBasePackages = "cn.kennylee.banyan.remote.feign.fixture.server")
    static class App {
    }
}
