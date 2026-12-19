package cn.kennylee.banyan.spring.gateway.filter;

import ch.qos.logback.classic.spi.ILoggingEvent;
import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayProperties;
import cn.kennylee.banyan.spring.gateway.support.GatewayFilterTestSupport;
import cn.kennylee.banyan.spring.gateway.support.LogCapture;
import cn.kennylee.banyan.spring.gateway.support.TraceModuleTraceIdSource;
import cn.kennylee.banyan.trace.autoconfigure.TraceProperties;
import cn.kennylee.banyan.trace.filter.ReactiveTraceFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 有 trace 模块时的 traceId 日志字段测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class TraceIdFieldTest {

    private static final String HEADER = "X-Trace-Id";

    private LogCapture logs;

    @BeforeEach
    void attachLogCapture() {
        MDC.clear();
        logs = LogCapture.attach(GatewayRequestLogFilter.class);
    }

    @AfterEach
    void detachLogCapture() {
        logs.close();
    }

    /** 请求头带 traceId 且 accept-incoming=true 时两条日志用同一个值。 */
    @Test
    void logsIncomingTraceIdOnRequestAndResponse() {
        // given
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(
                new GatewayProperties(), new TraceModuleTraceIdSource());
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("/api/demo").header(HEADER, "upstream-1").build());
        ReactiveTraceFilter traceFilter = new ReactiveTraceFilter(new TraceProperties());

        // when
        traceFilter.filter(exchange, mutated -> filter.filter(
                mutated, GatewayFilterTestSupport.jsonChain("{}"))).block();

        // then
        List<String> debug = logs.debugMessages();
        assertThat(debug).filteredOn(m -> m.startsWith("网关请求")).singleElement().asString()
                .contains("traceId=upstream-1");
        assertThat(debug).filteredOn(m -> m.startsWith("网关响应")).singleElement().asString()
                .contains("traceId=upstream-1");
    }

    /** 请求头不带 traceId 时日志值是 trace 模块生成的值。 */
    @Test
    void logsTraceIdGeneratedByTraceModule() {
        // given
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(
                new GatewayProperties(), new TraceModuleTraceIdSource());
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("/api/demo").build());
        ReactiveTraceFilter traceFilter = new ReactiveTraceFilter(new TraceProperties());

        // when
        traceFilter.filter(exchange, mutated -> filter.filter(
                mutated, GatewayFilterTestSupport.jsonChain("{}"))).block();
        String generated = exchange.getResponse().getHeaders().getFirst(HEADER);

        // then
        assertThat(generated).isNotBlank();
        assertThat(logs.debugMessages())
                .filteredOn(m -> m.startsWith("网关请求") || m.startsWith("网关响应"))
                .hasSize(2)
                .allSatisfy(m -> assertThat(m).contains("traceId=" + generated));
    }

    /** 日志框架的线程上下文中不含本模块写入的 traceId。 */
    @Test
    void doesNotWriteTraceIdIntoMdc() {
        // given
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(
                new GatewayProperties(), new TraceModuleTraceIdSource());
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("/api/demo").header(HEADER, "upstream-2").build());
        ReactiveTraceFilter traceFilter = new ReactiveTraceFilter(new TraceProperties());

        // when
        traceFilter.filter(exchange, mutated -> filter.filter(
                mutated, GatewayFilterTestSupport.jsonChain("{}"))).block();

        // then
        assertThat(MDC.get("traceId")).isNull();
        for (ILoggingEvent event : logs.events()) {
            assertThat(event.getMDCPropertyMap()).doesNotContainKey("traceId");
        }
    }
}
