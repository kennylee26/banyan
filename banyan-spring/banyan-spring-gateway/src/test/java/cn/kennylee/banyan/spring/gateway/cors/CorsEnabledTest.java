package cn.kennylee.banyan.spring.gateway.cors;

import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayAutoConfiguration;
import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayMissingClassAutoConfiguration;
import cn.kennylee.banyan.spring.gateway.filter.GatewayRequestLogFilter;
import cn.kennylee.banyan.spring.gateway.support.LogCapture;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.server.WebFilterChain;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 启用跨域后的行为测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class CorsEnabledTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    GatewayAutoConfiguration.class, GatewayMissingClassAutoConfiguration.class))
            .withPropertyValues(
                    "banyan.spring.gateway.cors.enabled=true",
                    "banyan.spring.gateway.cors.allowed-origins[0]=https://a.example.com",
                    "banyan.spring.gateway.cors.allowed-origins[1]=https://b.example.com",
                    "banyan.spring.gateway.cors.allowed-methods[0]=GET",
                    "banyan.spring.gateway.cors.allowed-methods[1]=POST",
                    "banyan.spring.gateway.cors.allowed-headers[0]=X-Token",
                    "banyan.spring.gateway.cors.allow-credentials=true",
                    "banyan.spring.gateway.cors.max-age=600s");

    /** 任意路径都按同一组来源放行；未列出的来源被拒。 */
    @Test
    void appliesSingleConfigurationToAllPaths() {
        // when
        runner.run(context -> {
            CorsWebFilter corsFilter = context.getBean(CorsWebFilter.class);

            MockServerWebExchange first = MockServerWebExchange.from(
                    MockServerHttpRequest.get("http://localhost/api/orders")
                            .header(HttpHeaders.ORIGIN, "https://a.example.com").build());
            AtomicBoolean firstDownstream = new AtomicBoolean();
            corsFilter.filter(first, ex -> {
                firstDownstream.set(true);
                ex.getResponse().setStatusCode(HttpStatus.OK);
                return ex.getResponse().setComplete();
            }).block();

            MockServerWebExchange second = MockServerWebExchange.from(
                    MockServerHttpRequest.get("http://localhost/deep/other")
                            .header(HttpHeaders.ORIGIN, "https://b.example.com").build());
            AtomicBoolean secondDownstream = new AtomicBoolean();
            corsFilter.filter(second, ex -> {
                secondDownstream.set(true);
                ex.getResponse().setStatusCode(HttpStatus.OK);
                return ex.getResponse().setComplete();
            }).block();

            MockServerWebExchange denied = MockServerWebExchange.from(
                    MockServerHttpRequest.get("http://localhost/api/orders")
                            .header(HttpHeaders.ORIGIN, "https://evil.example.com").build());
            AtomicBoolean deniedDownstream = new AtomicBoolean();
            corsFilter.filter(denied, ex -> {
                deniedDownstream.set(true);
                ex.getResponse().setStatusCode(HttpStatus.OK);
                return ex.getResponse().setComplete();
            }).block();

            // then
            assertThat(firstDownstream).isTrue();
            assertThat(first.getResponse().getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                    .isEqualTo("https://a.example.com");
            assertThat(first.getResponse().getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS))
                    .isEqualTo("true");

            assertThat(secondDownstream).isTrue();
            assertThat(second.getResponse().getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                    .isEqualTo("https://b.example.com");

            assertThat(deniedDownstream).isFalse();
            assertThat(denied.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(denied.getResponse().getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                    .isNull();
        });
    }

    /** 来源为空时不放行。 */
    @Test
    void rejectsAllOriginsWhenNoOriginsConfigured() {
        // when
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        GatewayAutoConfiguration.class, GatewayMissingClassAutoConfiguration.class))
                .withPropertyValues("banyan.spring.gateway.cors.enabled=true")
                .run(context -> {
                    CorsWebFilter corsFilter = context.getBean(CorsWebFilter.class);
                    MockServerWebExchange exchange = MockServerWebExchange.from(
                            MockServerHttpRequest.get("http://localhost/api/demo")
                                    .header(HttpHeaders.ORIGIN, "https://a.example.com").build());
                    AtomicBoolean downstreamCalled = new AtomicBoolean();

                    corsFilter.filter(exchange, ex -> {
                        downstreamCalled.set(true);
                        ex.getResponse().setStatusCode(HttpStatus.OK);
                        return ex.getResponse().setComplete();
                    }).block();

                    // then
                    assertThat(downstreamCalled).isFalse();
                    assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(exchange.getResponse().getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                            .isNull();
                });
    }

    /** 预检请求由跨域过滤器直接应答、不转发到下游、不产生本模块日志。 */
    @Test
    void answersPreflightWithoutReachingDownstreamOrLogging() {
        // given
        LogCapture logs = LogCapture.attach(GatewayRequestLogFilter.class);
        try {
            // when
            runner.run(context -> {
                CorsWebFilter corsFilter = context.getBean(CorsWebFilter.class);
                GatewayRequestLogFilter logFilter = context.getBean(GatewayRequestLogFilter.class);
                MockServerWebExchange exchange = MockServerWebExchange.from(
                        MockServerHttpRequest.options("http://localhost/api/orders")
                                .header(HttpHeaders.ORIGIN, "https://a.example.com")
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.POST.name())
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "X-Token")
                                .build());
                AtomicBoolean downstreamCalled = new AtomicBoolean();
                WebFilterChain chain = ex -> logFilter.filter(ex, logEx -> {
                    downstreamCalled.set(true);
                    logEx.getResponse().setStatusCode(HttpStatus.OK);
                    return logEx.getResponse().setComplete();
                });

                corsFilter.filter(exchange, chain).block();

                // then
                assertThat(downstreamCalled).isFalse();
                HttpHeaders headers = exchange.getResponse().getHeaders();
                assertThat(headers.getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                        .isEqualTo("https://a.example.com");
                assertThat(headers.getAccessControlAllowMethods()).contains(HttpMethod.POST);
                assertThat(headers.getAccessControlAllowHeaders()).contains("X-Token");
                assertThat(headers.getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS)).isEqualTo("true");
                assertThat(headers.getFirst(HttpHeaders.ACCESS_CONTROL_MAX_AGE)).isEqualTo("600");
                assertThat(logs.events()).isEmpty();
            });
        } finally {
            logs.close();
        }
    }

    /** 允许方法为空时视为不限，常见请求方法与预检方法都能通过。 */
    @Test
    void allowsAnyMethodWhenAllowedMethodsEmpty() {
        // when
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        GatewayAutoConfiguration.class, GatewayMissingClassAutoConfiguration.class))
                .withPropertyValues(
                        "banyan.spring.gateway.cors.enabled=true",
                        "banyan.spring.gateway.cors.allowed-origins[0]=https://a.example.com")
                .run(context -> {
                    CorsWebFilter corsFilter = context.getBean(CorsWebFilter.class);

                    MockServerWebExchange simplePost = MockServerWebExchange.from(
                            MockServerHttpRequest.post("http://localhost/api/orders")
                                    .header(HttpHeaders.ORIGIN, "https://a.example.com").build());
                    AtomicBoolean simpleDownstream = new AtomicBoolean();
                    corsFilter.filter(simplePost, ex -> {
                        simpleDownstream.set(true);
                        ex.getResponse().setStatusCode(HttpStatus.OK);
                        return ex.getResponse().setComplete();
                    }).block();

                    MockServerWebExchange preflight = MockServerWebExchange.from(
                            MockServerHttpRequest.options("http://localhost/api/orders")
                                    .header(HttpHeaders.ORIGIN, "https://a.example.com")
                                    .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.DELETE.name())
                                    .build());
                    corsFilter.filter(preflight, ex -> {
                        ex.getResponse().setStatusCode(HttpStatus.OK);
                        return ex.getResponse().setComplete();
                    }).block();

                    // then
                    assertThat(simpleDownstream).isTrue();
                    assertThat(simplePost.getResponse().getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                            .isEqualTo("https://a.example.com");
                    assertThat(preflight.getResponse().getHeaders().getAccessControlAllowMethods())
                            .contains(HttpMethod.DELETE);
                });
    }
}
