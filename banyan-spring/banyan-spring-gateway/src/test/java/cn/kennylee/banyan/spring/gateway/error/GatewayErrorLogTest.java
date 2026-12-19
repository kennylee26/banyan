package cn.kennylee.banyan.spring.gateway.error;

import ch.qos.logback.classic.Level;
import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayProperties;
import cn.kennylee.banyan.spring.gateway.filter.GatewayRequestLogFilter;
import cn.kennylee.banyan.spring.gateway.support.GatewayFilterTestSupport;
import cn.kennylee.banyan.spring.gateway.support.LogCapture;
import cn.kennylee.banyan.spring.gateway.support.TraceModuleTraceIdSource;
import cn.kennylee.banyan.trace.autoconfigure.TraceProperties;
import cn.kennylee.banyan.trace.filter.ReactiveTraceFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 错误路径日志测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class GatewayErrorLogTest {

    private static final String TRACE_HEADER = "X-Trace-Id";

    private LogCapture requestLogs;
    private LogCapture errorLogs;

    @BeforeEach
    void attachLogCapture() {
        requestLogs = LogCapture.attach(GatewayRequestLogFilter.class);
        errorLogs = LogCapture.attach(GatewayErrorWebExceptionHandler.class);
    }

    @AfterEach
    void detachLogCapture() {
        requestLogs.close();
        errorLogs.close();
    }

    /** 异常被承接时输出含 traceId、路径、状态码、异常类名的错误日志，且可按同一 traceId 检索到入参与错误两条。 */
    @Test
    void logsErrorWithFieldsAndSameTraceIdAsRequest() {
        // given
        TraceModuleTraceIdSource traceSource = new TraceModuleTraceIdSource();
        GatewayRequestLogFilter logFilter = new GatewayRequestLogFilter(new GatewayProperties(), traceSource);
        GatewayErrorWebExceptionHandler errorHandler = new GatewayErrorWebExceptionHandler(new GatewayProperties(), traceSource);
        ReactiveTraceFilter traceFilter = new ReactiveTraceFilter(new TraceProperties());
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("http://localhost/api/order")
                        .header(TRACE_HEADER, "trace-err-1")
                        .build());

        // when
        WebFilterChain chain = mutated -> logFilter.filter(mutated, ex -> Mono.error(new IllegalStateException("boom")))
                .onErrorResume(error -> errorHandler.handle(exchange, error));
        traceFilter.filter(exchange, chain).block();

        // then
        assertThat(requestLogs.debugMessages())
                .filteredOn(m -> m.startsWith("网关请求"))
                .singleElement()
                .asString()
                .contains("traceId=trace-err-1")
                .contains("path=/api/order");
        assertThat(errorLogs.messages(Level.ERROR))
                .singleElement()
                .asString()
                .contains("traceId=trace-err-1")
                .contains("path=/api/order")
                .contains("status=500")
                .contains("IllegalStateException");
        List<String> matched = new ArrayList<>();
        matched.addAll(requestLogs.debugMessages());
        matched.addAll(errorLogs.messages(Level.ERROR));
        assertThat(matched).filteredOn(m -> m.contains("traceId=trace-err-1")).hasSize(2);
    }

    /** 路由未匹配等未经过滤器链的请求由异常处理器补打入参日志，与错误日志成对。 */
    @Test
    void logsFallbackRequestWhenFilterChainNotReached() {
        // given
        GatewayErrorWebExceptionHandler errorHandler = new GatewayErrorWebExceptionHandler(
                new GatewayProperties(), new TraceModuleTraceIdSource());
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("http://localhost/api/missing")
                        .header(TRACE_HEADER, "trace-404")
                        .build());

        // when
        errorHandler.handle(exchange, new ResponseStatusException(HttpStatus.NOT_FOUND)).block();

        // then
        assertThat(requestLogs.debugMessages())
                .filteredOn(m -> m.startsWith("网关请求"))
                .singleElement()
                .asString()
                .contains("traceId=trace-404")
                .contains("path=/api/missing");
        assertThat(errorLogs.messages(Level.ERROR))
                .singleElement()
                .asString()
                .contains("traceId=trace-404")
                .contains("path=/api/missing")
                .contains("status=404")
                .contains("ResponseStatusException");
    }
}
