package cn.kennylee.banyan.spring.gateway.filter;

import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayProperties;
import cn.kennylee.banyan.spring.gateway.support.GatewayFilterTestSupport;
import cn.kennylee.banyan.spring.gateway.support.LogCapture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 日志字段与脱敏测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class LogFieldsTest {

    private LogCapture logs;

    @BeforeEach
    void attachLogCapture() {
        logs = LogCapture.attach(GatewayRequestLogFilter.class);
    }

    @AfterEach
    void detachLogCapture() {
        logs.close();
    }

    /** 入参与响应日志字段齐全，敏感头与敏感字段被脱敏。 */
    @Test
    void logsAllFieldsAndMasksSensitiveValues() {
        // given
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(new GatewayProperties(), exchange -> "trace-1");
        String requestBody = "{\"password\":\"secret\",\"name\":\"n\"}";
        MockServerHttpRequest request = MockServerHttpRequest.post("/api/orders?status=paid")
                .header("X-Tenant", "t1")
                .header(HttpHeaders.AUTHORIZATION, "Bearer secret")
                .contentType(MediaType.APPLICATION_JSON)
                .contentLength(requestBody.getBytes(StandardCharsets.UTF_8).length)
                .body(requestBody);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(request);
        GatewayFilterChain chain = ex -> {
            ex.getResponse().setStatusCode(HttpStatus.CREATED);
            ex.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
            ex.getResponse().getHeaders().set(HttpHeaders.SET_COOKIE, "s=1");
            ex.getResponse().getHeaders().set("X-Resp", "r1");
            return ex.getResponse().writeWith(Flux.just(
                    ex.getResponse().bufferFactory().wrap("{\"id\":1}".getBytes(StandardCharsets.UTF_8))));
        };

        // when
        filter.filter(exchange, chain).block();

        // then
        String requestLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关请求")).findFirst().orElseThrow();
        assertThat(requestLog)
                .contains("traceId=trace-1")
                .contains("method=POST")
                .contains("path=/api/orders")
                .contains("query=status=paid")
                .contains("X-Tenant=t1")
                .contains("Authorization=***")
                .contains("\"password\":\"***\"")
                .doesNotContain("Bearer secret")
                .doesNotContain("secret\"");
        String responseLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关响应")).findFirst().orElseThrow();
        assertThat(responseLog)
                .contains("traceId=trace-1")
                .contains("status=201")
                .contains("cost=")
                .contains("X-Resp=r1")
                .contains("Set-Cookie=***")
                .contains("body={\"id\":1}")
                .contains("totalBytes=8")
                .doesNotContain("s=1");
    }

    /** ignored-headers 里的头连名字都不出现。 */
    @Test
    void hidesIgnoredHeadersEntirely() {
        // given
        GatewayProperties properties = new GatewayProperties();
        properties.getRequestLog().getLogging().setIgnoredHeaders(List.of("X-Ignored"));
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(properties, exchange -> null);
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/demo")
                .header("X-Ignored", "hidden-value")
                .header("X-Keep", "keep-value")
                .build();
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(request);

        // when
        filter.filter(exchange, GatewayFilterTestSupport.jsonChain("{}")).block();

        // then
        String requestLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关请求")).findFirst().orElseThrow();
        assertThat(requestLog).contains("X-Keep=keep-value")
                .doesNotContain("X-Ignored")
                .doesNotContain("hidden-value");
    }

    /** 自定义 masked-headers 生效。 */
    @Test
    void masksConfiguredHeaders() {
        // given
        GatewayProperties properties = new GatewayProperties();
        properties.getRequestLog().getLogging().setMaskedHeaders(List.of("X-Tenant"));
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(properties, exchange -> null);
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/demo")
                .header("X-Tenant", "tenant-secret")
                .build();
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(request);

        // when
        filter.filter(exchange, GatewayFilterTestSupport.jsonChain("{}")).block();

        // then
        String requestLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关请求")).findFirst().orElseThrow();
        assertThat(requestLog).contains("X-Tenant=***").doesNotContain("tenant-secret");
    }

    /** 超长请求体与响应体被截断并带标记。 */
    @Test
    void truncatesOversizedBodies() {
        // given
        GatewayProperties properties = new GatewayProperties();
        properties.getRequestLog().getLogging().setMaxBodyLength(5);
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(properties, exchange -> null);
        MockServerHttpRequest request = MockServerHttpRequest.post("/api/demo")
                .contentType(MediaType.TEXT_PLAIN)
                .contentLength(8)
                .body("abcdefgh");
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(request);

        // when
        filter.filter(exchange, GatewayFilterTestSupport.jsonChain("0123456789")).block();

        // then
        String requestLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关请求")).findFirst().orElseThrow();
        String responseLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关响应")).findFirst().orElseThrow();
        assertThat(requestLog).contains("abcde...<truncated>").doesNotContain("abcdefgh");
        assertThat(responseLog).contains("01234...<truncated>").doesNotContain("0123456789");
    }
}
