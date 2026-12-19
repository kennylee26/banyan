package cn.kennylee.banyan.spring.gateway.filter;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayAutoConfiguration;
import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayMissingClassAutoConfiguration;
import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayProperties;
import cn.kennylee.banyan.spring.gateway.support.GatewayFilterTestSupport;
import cn.kennylee.banyan.spring.gateway.support.LogCapture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 请求/响应日志过滤器基础行为测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RequestLogFilterTest {

    private LogCapture logs;

    @BeforeEach
    void attachLogCapture() {
        logs = LogCapture.attach(GatewayRequestLogFilter.class);
    }

    @AfterEach
    void detachLogCapture() {
        logs.close();
    }

    /** 默认开启时每个请求各产生一条入参与一条响应日志。 */
    @Test
    void logsRequestAndResponseByDefault() {
        // given
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(new GatewayProperties(), exchange -> null);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("/api/demo").build());

        // when
        filter.filter(exchange, GatewayFilterTestSupport.jsonChain("{\"ok\":true}")).block();

        // then
        List<String> debug = logs.debugMessages();
        assertThat(debug).filteredOn(m -> m.startsWith("网关请求")).hasSize(1);
        assertThat(debug).filteredOn(m -> m.startsWith("网关响应")).hasSize(1);
        assertThat(logs.warnMessages()).isEmpty();
    }

    /** 默认 order 能记录下游响应体。 */
    @Test
    void defaultOrderRecordsDownstreamResponseBody() {
        // given
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(new GatewayProperties(), exchange -> null);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("/api/demo").build());

        // when
        filter.filter(exchange, GatewayFilterTestSupport.jsonChain("{\"ok\":true}")).block();

        // then
        assertThat(filter.getOrder()).isEqualTo(-20000);
        assertThat(logs.debugMessages())
                .filteredOn(m -> m.startsWith("网关响应"))
                .singleElement()
                .asString()
                .contains("body={\"ok\":true}")
                .contains("totalBytes=11");
    }

    /** 自定义 order 生效。 */
    @Test
    void customOrderTakesEffect() {
        // given
        GatewayProperties properties = new GatewayProperties();
        properties.getRequestLog().setOrder(12345);

        // when
        GatewayRequestLogFilter filter = new GatewayRequestLogFilter(properties, exchange -> null);

        // then
        assertThat(filter.getOrder()).isEqualTo(12345);
    }

    /** 关闭日志子开关后不注册日志过滤器。 */
    @Test
    void registersNoFilterWhenSubSwitchDisabled() {
        // when
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        GatewayAutoConfiguration.class, GatewayMissingClassAutoConfiguration.class))
                .withPropertyValues("banyan.spring.gateway.request-log.enabled=false")
                .run(context -> {
                    // then
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(GatewayRequestLogFilter.class);
                });
    }

    /** 关闭总开关后不注册本模块任何 bean。 */
    @Test
    void registersNoBeanWhenMasterSwitchDisabled() {
        // when
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        GatewayAutoConfiguration.class, GatewayMissingClassAutoConfiguration.class))
                .withPropertyValues("banyan.spring.gateway.enabled=false")
                .run(context -> {
                    // then
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(GatewayRequestLogFilter.class);
                    assertThat(context).doesNotHaveBean(GatewayProperties.class);
                });
    }

    /** DEBUG 关闭时不读取请求体也不装饰请求，慢请求 WARN 仍走原请求。 */
    @Test
    void doesNotReadRequestBodyWhenDebugDisabled() {
        // given
        Logger logger = (Logger) LoggerFactory.getLogger(GatewayRequestLogFilter.class);
        logger.setLevel(Level.INFO);
        try {
            GatewayRequestLogFilter filter = new GatewayRequestLogFilter(new GatewayProperties(), exchange -> null);
            MockServerHttpRequest request = MockServerHttpRequest.post("/api/demo")
                    .contentType(MediaType.TEXT_PLAIN)
                    .contentLength(5)
                    .body("hello");
            MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(request);
            AtomicReference<ServerHttpRequest> seen = new AtomicReference<>();

            // when
            filter.filter(exchange, ex -> {
                seen.set(ex.getRequest());
                ex.getResponse().setStatusCode(HttpStatus.OK);
                return ex.getResponse().setComplete();
            }).block();

            // then
            assertThat(seen.get()).isSameAs(request);
            assertThat(logs.debugMessages()).isEmpty();
        } finally {
            logger.setLevel(Level.DEBUG);
        }
    }
}
