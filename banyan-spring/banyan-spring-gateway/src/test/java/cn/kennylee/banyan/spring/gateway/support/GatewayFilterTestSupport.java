package cn.kennylee.banyan.spring.gateway.support;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

/**
 * 网关过滤器测试辅助：构造最小交换对象与常见下游链。
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class GatewayFilterTestSupport {

    private GatewayFilterTestSupport() {
    }

    /**
     * 用 Mock 请求构造交换对象。
     *
     * @param request Mock 请求
     * @return Mock 交换对象
     */
    public static MockServerWebExchange exchangeOf(MockServerHttpRequest request) {
        return MockServerWebExchange.from(request);
    }

    /**
     * 返回 JSON 响应体的下游链。
     *
     * @param body 响应体
     * @return 下游链
     */
    public static GatewayFilterChain jsonChain(String body) {
        return exchange -> {
            exchange.getResponse().setStatusCode(HttpStatus.OK);
            exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
            return exchange.getResponse().writeWith(Flux.just(
                    exchange.getResponse().bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8))));
        };
    }

    /**
     * 原样回显请求体（纯文本响应）的下游链。
     *
     * @return 下游链
     */
    public static GatewayFilterChain echoBodyChain() {
        return exchange -> DataBufferUtils.join(exchange.getRequest().getBody())
                .map(buffer -> {
                    byte[] bytes = new byte[buffer.readableByteCount()];
                    buffer.read(bytes);
                    DataBufferUtils.release(buffer);
                    return bytes;
                })
                .defaultIfEmpty(new byte[0])
                .flatMap(bytes -> {
                    exchange.getResponse().setStatusCode(HttpStatus.OK);
                    exchange.getResponse().getHeaders().setContentType(MediaType.TEXT_PLAIN);
                    return exchange.getResponse().writeWith(Flux.just(
                            exchange.getResponse().bufferFactory().wrap(bytes)));
                });
    }

    /**
     * 读取 Mock 响应体为字符串。
     *
     * @param exchange 交换对象
     * @return 响应体文本
     */
    public static String responseText(ServerWebExchange exchange) {
        return ((org.springframework.mock.http.server.reactive.MockServerHttpResponse) exchange.getResponse())
                .getBodyAsString()
                .defaultIfEmpty("")
                .block();
    }
}
