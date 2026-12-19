package cn.kennylee.banyan.spring.gateway.cors;

import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayAutoConfiguration;
import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayMissingClassAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 跨域默认关闭测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class CorsDisabledByDefaultTest {

    /** 未开启时无跨域过滤器，响应不含本模块追加的跨域头。 */
    @Test
    void doesNotRegisterCorsFilterByDefault() {
        // when
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        GatewayAutoConfiguration.class, GatewayMissingClassAutoConfiguration.class))
                .run(context -> {
                    // then
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(CorsWebFilter.class);

                    MockServerWebExchange exchange = MockServerWebExchange.from(
                            MockServerHttpRequest.get("/api/demo")
                                    .header(HttpHeaders.ORIGIN, "https://a.example.com")
                                    .build());
                    AtomicBoolean downstreamCalled = new AtomicBoolean();
                    runAllWebFilters(context.getBeansOfType(WebFilter.class).values(), exchange, ex -> {
                        downstreamCalled.set(true);
                        ex.getResponse().setStatusCode(HttpStatus.OK);
                        return ex.getResponse().setComplete();
                    });
                    assertThat(downstreamCalled).isTrue();
                    assertThat(exchange.getResponse().getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                            .isNull();
                });
    }

    private static void runAllWebFilters(Iterable<WebFilter> filters, MockServerWebExchange exchange,
                                         WebFilterChain terminal) {
        List<WebFilter> ordered = new ArrayList<>();
        filters.forEach(ordered::add);
        ordered.sort(Comparator.comparingInt(CorsDisabledByDefaultTest::order));
        WebFilterChain chain = terminal;
        for (int i = ordered.size() - 1; i >= 0; i--) {
            WebFilter filter = ordered.get(i);
            WebFilterChain next = chain;
            chain = ex -> filter.filter(ex, next);
        }
        chain.filter(exchange).block();
    }

    private static int order(WebFilter filter) {
        if (filter instanceof Ordered) {
            return ((Ordered) filter).getOrder();
        }
        Order annotation = filter.getClass().getAnnotation(Order.class);
        if (annotation != null) {
            return annotation.value();
        }
        return Ordered.LOWEST_PRECEDENCE;
    }
}
