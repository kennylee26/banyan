package cn.kennylee.banyan.spring.gateway.filter;

import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayProperties;
import cn.kennylee.banyan.spring.gateway.support.GatewayFilterTestSupport;
import cn.kennylee.banyan.spring.gateway.support.LogCapture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 分块响应与流式响应日志测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ResponseBodyChunksTest {

    private LogCapture logs;

    @BeforeEach
    void attachLogCapture() {
        logs = LogCapture.attach(GatewayRequestLogFilter.class);
    }

    @AfterEach
    void detachLogCapture() {
        logs.close();
    }

    /** 多块响应按拼接结果记录，总字节数为各块之和。 */
    @Test
    void accumulatesMultiChunkResponse() {
        // given
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(new GatewayProperties(), exchange -> null);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("/api/demo").build());
        GatewayFilterChain chain = ex -> {
            ex.getResponse().setStatusCode(HttpStatus.OK);
            ex.getResponse().getHeaders().setContentType(MediaType.TEXT_PLAIN);
            return ex.getResponse().writeWith(Flux.just(
                    ex.getResponse().bufferFactory().wrap("hello ".getBytes(StandardCharsets.UTF_8)),
                    ex.getResponse().bufferFactory().wrap("world".getBytes(StandardCharsets.UTF_8))));
        };

        // when
        filter.filter(exchange, chain).block();

        // then
        String responseLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关响应")).findFirst().orElseThrow();
        assertThat(responseLog).contains("body=hello world").contains("totalBytes=11");
    }

    /** 流式响应不记录 body，客户端仍能收到完整内容。 */
    @Test
    void skipsStreamingResponseBody() {
        // given
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(new GatewayProperties(), exchange -> null);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("/api/stream").build());
        GatewayFilterChain chain = ex -> {
            ex.getResponse().setStatusCode(HttpStatus.OK);
            ex.getResponse().getHeaders().setContentType(MediaType.TEXT_EVENT_STREAM);
            return ex.getResponse().writeWith(Flux.just(
                    ex.getResponse().bufferFactory().wrap("data: a\n\n".getBytes(StandardCharsets.UTF_8)),
                    ex.getResponse().bufferFactory().wrap("data: b\n\n".getBytes(StandardCharsets.UTF_8))));
        };

        // when
        filter.filter(exchange, chain).block();

        // then
        String responseLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关响应")).findFirst().orElseThrow();
        assertThat(responseLog).doesNotContain("data:").contains("totalBytes=18");
        assertThat(GatewayFilterTestSupport.responseText(exchange)).isEqualTo("data: a\n\ndata: b\n\n");
    }

    /** 超上限的响应体被截断。 */
    @Test
    void truncatesOversizedResponseBody() {
        // given
        GatewayProperties properties = new GatewayProperties();
        properties.getRequestLog().getLogging().setMaxBodyLength(5);
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(properties, exchange -> null);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("/api/demo").build());

        // when
        filter.filter(exchange, GatewayFilterTestSupport.jsonChain("0123456789")).block();

        // then
        String responseLog = logs.debugMessages().stream()
                .filter(m -> m.startsWith("网关响应")).findFirst().orElseThrow();
        assertThat(responseLog).contains("01234...<truncated>").doesNotContain("0123456789");
    }
}
