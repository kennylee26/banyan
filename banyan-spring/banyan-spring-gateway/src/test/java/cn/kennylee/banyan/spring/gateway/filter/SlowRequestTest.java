package cn.kennylee.banyan.spring.gateway.filter;

import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayProperties;
import cn.kennylee.banyan.spring.gateway.support.GatewayFilterTestSupport;
import cn.kennylee.banyan.spring.gateway.support.LogCapture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 慢请求 WARN 测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class SlowRequestTest {

    private LogCapture logs;

    @BeforeEach
    void attachLogCapture() {
        logs = LogCapture.attach(GatewayRequestLogFilter.class);
    }

    @AfterEach
    void detachLogCapture() {
        logs.close();
    }

    /** 耗时低于阈值时只有 DEBUG 日志，没有 WARN。 */
    @Test
    void doesNotWarnWhenRequestIsFast() {
        // given
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(new GatewayProperties(), exchange -> null);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("/api/fast").build());

        // when
        filter.filter(exchange, GatewayFilterTestSupport.jsonChain("{}")).block();

        // then
        assertThat(logs.warnMessages()).isEmpty();
        assertThat(logs.debugMessages()).hasSize(2);
    }

    /** 耗时超过阈值时输出一条含耗时与路径的 WARN。 */
    @Test
    void warnsWhenRequestIsSlow() {
        // given
        GatewayProperties properties = new GatewayProperties();
        properties.getRequestLog().setSlowThreshold(Duration.ofMillis(1));
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(properties, exchange -> null);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("/api/slow").build());
        GatewayFilterChain chain = ex -> {
            ex.getResponse().setStatusCode(HttpStatus.OK);
            return Mono.delay(Duration.ofMillis(20)).then(ex.getResponse().setComplete());
        };

        // when
        filter.filter(exchange, chain).block();

        // then
        assertThat(logs.warnMessages()).singleElement().asString()
                .contains("网关慢请求")
                .contains("path=/api/slow")
                .contains("cost=")
                .contains("threshold=1ms");
    }
}
