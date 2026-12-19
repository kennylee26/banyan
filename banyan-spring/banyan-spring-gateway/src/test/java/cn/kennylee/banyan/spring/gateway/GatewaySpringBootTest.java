package cn.kennylee.banyan.spring.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * 网关模块 Spring Boot 启动与端到端行为测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
@SpringBootTest(classes = GatewaySpringBootTest.TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.main.web-application-type=reactive")
@AutoConfigureWebTestClient
class GatewaySpringBootTest {

    @Autowired
    private WebTestClient webTestClient;

    /** 路由未匹配时由本模块异常处理器写出 404 与错误响应体。 */
    @Test
    void returnsNotFoundJsonForUnmatchedRoute() {
        // when
        webTestClient.get().uri("/no-such-route")
                .exchange()
                // then
                .expectStatus().isNotFound()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody()
                .jsonPath("$.code").isEqualTo("banyan.spring.gateway.route-not-found");
    }

    /** 测试用最小 Spring Boot 应用。 */
    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
