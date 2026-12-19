package cn.kennylee.banyan.spring.gateway.error;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;
import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayProperties;
import cn.kennylee.banyan.spring.gateway.filter.GatewayRequestLogFilter;
import cn.kennylee.banyan.spring.gateway.support.TraceIdSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.lang.NonNull;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.ConnectException;
import java.nio.charset.StandardCharsets;

/**
 * 网关统一异常处理器：保留真实 HTTP 状态码，响应体只含错误码与固定文案，并补打一条错误日志。
 *
 * @author kennylee
 * @since 0.1.0
 */
@Slf4j
public class GatewayErrorWebExceptionHandler implements ErrorWebExceptionHandler, Ordered {

    /** 处理顺序，早于 Spring Boot 默认错误处理器（-1）。 */
    public static final int ORDER = -2;

    private final GatewayProperties properties;

    private final TraceIdSource traceIdSource;

    /**
     * 构造实例。
     *
     * @param properties    网关配置
     * @param traceIdSource traceId 取值入口
     */
    public GatewayErrorWebExceptionHandler(GatewayProperties properties, TraceIdSource traceIdSource) {
        this.properties = properties;
        this.traceIdSource = traceIdSource;
    }

    @Override
    @NonNull
    public Mono<Void> handle(@NonNull ServerWebExchange exchange, @NonNull Throwable ex) {
        ServerHttpResponse response = exchange.getResponse();
        if (response.isCommitted()) {
            return Mono.error(ex);
        }
        HttpStatusCode status = resolveStatus(ex);
        ErrorCode code = status.value() == HttpStatus.NOT_FOUND.value()
                ? ErrorCode.SPRING_GATEWAY_ROUTE_NOT_FOUND : ErrorCode.SPRING_GATEWAY_INTERNAL_ERROR;
        logError(exchange, ex, status);
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] bytes = new GatewayErrorResponse(code.messageKey(), Messages.get(code))
                .toJson().getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(bytes)));
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    private void logError(ServerWebExchange exchange, Throwable ex, HttpStatusCode status) {
        String traceId = TraceIdSource.normalize(traceIdSource == null ? null : traceIdSource.resolveTraceId(exchange));
        if (properties.getRequestLog().isEnabled() && !Boolean.TRUE.equals(
                exchange.getAttributes().get(GatewayRequestLogFilter.REQUEST_LOGGED_ATTRIBUTE))) {
            GatewayRequestLogFilter.logRequest(exchange, traceId, "", properties.getRequestLog().getLogging());
        }
        String handled = Messages.get(ErrorCode.SPRING_GATEWAY_EXCEPTION_HANDLED, className(ex));
        String path = exchange.getRequest().getPath().value();
        if (traceId != null) {
            log.error("{} traceId={}, path={}, status={}", handled, traceId, path, status.value());
        } else {
            log.error("{} path={}, status={}", handled, path, status.value());
        }
    }

    private static String className(Throwable ex) {
        String simpleName = ex.getClass().getSimpleName();
        return simpleName.isEmpty() ? ex.getClass().getName() : simpleName;
    }

    private static HttpStatusCode resolveStatus(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof ResponseStatusException responseStatusException) {
                return responseStatusException.getStatusCode();
            }
            if (current instanceof ConnectException) {
                return HttpStatus.SERVICE_UNAVAILABLE;
            }
            Throwable cause = current.getCause();
            if (cause == current) {
                break;
            }
            current = cause;
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }
}
