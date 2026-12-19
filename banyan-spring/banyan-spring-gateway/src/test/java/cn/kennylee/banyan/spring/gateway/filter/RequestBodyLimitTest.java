package cn.kennylee.banyan.spring.gateway.filter;

import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayProperties;
import cn.kennylee.banyan.spring.gateway.support.GatewayFilterTestSupport;
import cn.kennylee.banyan.spring.gateway.support.LogCapture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 请求体读取上限与长度未知场景测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RequestBodyLimitTest {

    private LogCapture logs;

    @BeforeEach
    void attachLogCapture() {
        logs = LogCapture.attach(GatewayRequestLogFilter.class);
    }

    @AfterEach
    void detachLogCapture() {
        logs.close();
    }

    /** 已知 Content-Length 超上限时不读请求体、日志无 body、有含实际长度的 WARN、请求照常到达下游。 */
    @Test
    void skipsBodyLogAndWarnsWhenContentLengthExceedsLimit() {
        // given
        GatewayProperties properties = new GatewayProperties();
        properties.getRequestLog().setMaxRequestBodyLength(5);
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(properties, exchange -> null);
        String body = "0123456789";
        MockServerHttpRequest request = MockServerHttpRequest.post("/api/demo")
                .contentType(MediaType.TEXT_PLAIN)
                .contentLength(body.getBytes(StandardCharsets.UTF_8).length)
                .body(body);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(request);

        // when
        filter.filter(exchange, GatewayFilterTestSupport.echoBodyChain()).block();

        // then
        String requestLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关请求")).findFirst().orElseThrow();
        assertThat(requestLog).doesNotContain(body);
        assertThat(logs.warnMessages()).singleElement().asString()
                .contains("contentLength=10")
                .contains("limit=5");
        assertThat(GatewayFilterTestSupport.responseText(exchange)).isEqualTo(body);
    }

    /** 上限配为 -1 时不约束请求体日志。 */
    @Test
    void logsBodyWithoutLimitWhenMaxIsMinusOne() {
        // given
        GatewayProperties properties = new GatewayProperties();
        properties.getRequestLog().setMaxRequestBodyLength(-1);
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(properties, exchange -> null);
        String body = "0123456789";
        MockServerHttpRequest request = MockServerHttpRequest.post("/api/demo")
                .contentType(MediaType.TEXT_PLAIN)
                .contentLength(body.length())
                .body(body);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(request);

        // when
        filter.filter(exchange, GatewayFilterTestSupport.echoBodyChain()).block();

        // then
        String requestLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关请求")).findFirst().orElseThrow();
        assertThat(requestLog).contains(body);
        assertThat(logs.warnMessages()).isEmpty();
        assertThat(GatewayFilterTestSupport.responseText(exchange)).isEqualTo(body);
    }

    /** 分块传输（长度未知）不读请求体、日志无 body、请求照常到达下游。 */
    @Test
    void doesNotReadChunkedRequestBody() {
        // given
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(new GatewayProperties(), exchange -> null);
        String body = "chunked-body";
        MockServerHttpRequest request = MockServerHttpRequest.post("/api/demo")
                .header(HttpHeaders.TRANSFER_ENCODING, "chunked")
                .contentType(MediaType.TEXT_PLAIN)
                .body(body);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(request);

        // when
        filter.filter(exchange, GatewayFilterTestSupport.echoBodyChain()).block();

        // then
        String requestLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关请求")).findFirst().orElseThrow();
        assertThat(requestLog).doesNotContain(body);
        assertThat(GatewayFilterTestSupport.responseText(exchange)).isEqualTo(body);
    }

    /** Content-Length 非数字时按长度未知处理且请求不失败。 */
    @Test
    void treatsInvalidContentLengthAsUnknown() {
        // given
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(new GatewayProperties(), exchange -> null);
        String body = "payload-xyz";
        MockServerHttpRequest request = MockServerHttpRequest.post("/api/demo")
                .contentType(MediaType.TEXT_PLAIN)
                .header(HttpHeaders.CONTENT_LENGTH, "not-a-number")
                .body(body);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(request);

        // when
        filter.filter(exchange, GatewayFilterTestSupport.echoBodyChain()).block();

        // then
        String requestLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关请求")).findFirst().orElseThrow();
        assertThat(requestLog).doesNotContain(body);
        assertThat(GatewayFilterTestSupport.responseText(exchange)).isEqualTo(body);
    }

    /** 二进制请求体超上限时同样不记 body 并输出含实际长度的 WARN。 */
    @Test
    void warnsForOverLimitBinaryBody() {
        // given
        GatewayProperties properties = new GatewayProperties();
        properties.getRequestLog().setMaxRequestBodyLength(5);
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(properties, exchange -> null);
        String body = "0123456789";
        MockServerHttpRequest request = MockServerHttpRequest.post("/api/upload")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(body.getBytes(StandardCharsets.UTF_8).length)
                .body(body);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(request);

        // when
        filter.filter(exchange, GatewayFilterTestSupport.echoBodyChain()).block();

        // then
        assertThat(logs.warnMessages()).singleElement().asString()
                .contains("contentLength=10")
                .contains("limit=5");
        assertThat(GatewayFilterTestSupport.responseText(exchange)).isEqualTo(body);
    }

    /** Content-Length 声明大于 0 但请求体流为空时仍应转发到下游而不是挂起。 */
    @Test
    void forwardsEmptyBodyWhenDeclaredContentLengthWithoutBody() {
        // given
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(new GatewayProperties(), exchange -> null);
        MockServerHttpRequest request = MockServerHttpRequest.post("/api/demo")
                .contentType(MediaType.TEXT_PLAIN)
                .contentLength(5)
                .body(Flux.empty());
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(request);

        // when
        filter.filter(exchange, GatewayFilterTestSupport.echoBodyChain()).block();

        // then
        String requestLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关请求")).findFirst().orElseThrow();
        assertThat(requestLog).endsWith("body=");
        assertThat(GatewayFilterTestSupport.responseText(exchange)).isEmpty();
    }
}
