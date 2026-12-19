package cn.kennylee.banyan.spring.gateway.error;

import cn.kennylee.banyan.commons.error.Messages;
import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayProperties;
import cn.kennylee.banyan.spring.gateway.support.GatewayFilterTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ResponseStatusException;

import java.net.ConnectException;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 网关统一异常处理测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class GatewayErrorHandlerTest {

    private Locale previousLocale;

    @BeforeEach
    void fixLocale() {
        previousLocale = Messages.getLocale();
        Messages.setLocale(Locale.SIMPLIFIED_CHINESE);
    }

    @AfterEach
    void restoreLocale() {
        Messages.setLocale(previousLocale);
    }

    /** 路由未匹配时写出 404 与固定响应体。 */
    @Test
    void writesNotFoundForRouteNotFound() {
        // given
        GatewayErrorWebExceptionHandler handler = new GatewayErrorWebExceptionHandler(new GatewayProperties(), exchange -> null);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("http://localhost/api/missing").build());

        // when
        handler.handle(exchange, new ResponseStatusException(HttpStatus.NOT_FOUND)).block();

        // then
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(exchange.getResponse().getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_JSON);
        assertThat(GatewayFilterTestSupport.responseText(exchange)).isEqualTo(
                "{\"code\":\"banyan.spring.gateway.route-not-found\",\"message\":\"请求的资源不存在\"}");
    }

    /** 下游连接失败时状态码反映连接失败。 */
    @Test
    void writesServiceUnavailableWhenDownstreamConnectFails() {
        // given
        GatewayErrorWebExceptionHandler handler = new GatewayErrorWebExceptionHandler(new GatewayProperties(), exchange -> null);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("http://localhost/api/orders").build());

        // when
        handler.handle(exchange, new ConnectException("Connection refused: 10.0.0.1:8080")).block();

        // then
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        String body = GatewayFilterTestSupport.responseText(exchange);
        assertThat(body).contains("\"code\":\"banyan.spring.gateway.internal-error\"")
                .doesNotContain("Connection refused", "10.0.0.1", "ConnectException");
    }

    /** 带状态码的异常按其状态码返回，不回显异常消息。 */
    @Test
    void keepsStatusFromResponseStatusException() {
        // given
        GatewayErrorWebExceptionHandler handler = new GatewayErrorWebExceptionHandler(new GatewayProperties(), exchange -> null);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("http://localhost/api/orders").build());

        // when
        handler.handle(exchange, new ResponseStatusException(HttpStatus.BAD_GATEWAY, "upstream-secret-detail")).block();

        // then
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(GatewayFilterTestSupport.responseText(exchange)).isEqualTo(
                "{\"code\":\"banyan.spring.gateway.internal-error\",\"message\":\"系统内部错误\"}");
    }

    /** 无状态码的异常返回 500，响应体不含原始异常消息、类名与堆栈。 */
    @Test
    void writesInternalErrorForUnknownException() {
        // given
        GatewayErrorWebExceptionHandler handler = new GatewayErrorWebExceptionHandler(new GatewayProperties(), exchange -> null);
        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                MockServerHttpRequest.get("http://localhost/api/orders").build());

        // when
        handler.handle(exchange, new IllegalStateException("internal-secret-detail")).block();

        // then
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        String body = GatewayFilterTestSupport.responseText(exchange);
        assertThat(body).isEqualTo(
                        "{\"code\":\"banyan.spring.gateway.internal-error\",\"message\":\"系统内部错误\"}")
                .doesNotContain("internal-secret-detail", "IllegalStateException", "at cn.kennylee",
                        "java.lang.IllegalStateException");
    }
}
