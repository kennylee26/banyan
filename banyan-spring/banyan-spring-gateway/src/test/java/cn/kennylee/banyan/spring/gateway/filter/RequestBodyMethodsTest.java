package cn.kennylee.banyan.spring.gateway.filter;

import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayProperties;
import cn.kennylee.banyan.spring.gateway.support.GatewayFilterTestSupport;
import cn.kennylee.banyan.spring.gateway.support.LogCapture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 请求体记录覆盖的方法范围与不读 body 场景测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RequestBodyMethodsTest {

    private LogCapture logs;

    @BeforeEach
    void attachLogCapture() {
        logs = LogCapture.attach(GatewayRequestLogFilter.class);
    }

    @AfterEach
    void detachLogCapture() {
        logs.close();
    }

    /** PATCH 带请求体时入参日志包含请求体。 */
    @Test
    void logsPatchRequestBody() {
        // given
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(new GatewayProperties(), exchange -> null);
        MockServerHttpRequest request = MockServerHttpRequest.patch("/api/items/1")
                .contentType(MediaType.TEXT_PLAIN)
                .contentLength(5)
                .body("patch");
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(request);

        // when
        filter.filter(exchange, GatewayFilterTestSupport.echoBodyChain()).block();

        // then
        String requestLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关请求")).findFirst().orElseThrow();
        assertThat(requestLog).contains("method=PATCH").contains("body=patch");
    }

    /** DELETE 带请求体时入参日志包含请求体。 */
    @Test
    void logsDeleteRequestBody() {
        // given
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(new GatewayProperties(), exchange -> null);
        MockServerHttpRequest request = MockServerHttpRequest.method(HttpMethod.DELETE, "/api/items/1")
                .contentType(MediaType.TEXT_PLAIN)
                .contentLength(6)
                .body("delete");
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(request);

        // when
        filter.filter(exchange, GatewayFilterTestSupport.echoBodyChain()).block();

        // then
        String requestLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关请求")).findFirst().orElseThrow();
        assertThat(requestLog).contains("method=DELETE").contains("body=delete");
    }

    /** 无 body 的请求不读、不替换原始请求体。 */
    @Test
    void doesNotTouchRequestWithoutBody() {
        // given
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(new GatewayProperties(), exchange -> null);
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/items").build();
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(request);
        AtomicReference<ServerHttpRequest> seen = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            seen.set(ex.getRequest());
            ex.getResponse().setStatusCode(HttpStatus.OK);
            return ex.getResponse().setComplete();
        };

        // when
        filter.filter(exchange, chain).block();

        // then
        assertThat(seen.get()).isSameAs(request);
        String requestLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关请求")).findFirst().orElseThrow();
        assertThat(requestLog).endsWith("body=");
    }
}
