package cn.kennylee.banyan.spring.gateway.filter;

import cn.kennylee.banyan.commons.log.LogSanitizer;
import cn.kennylee.banyan.commons.log.LoggingOptions;
import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayProperties;
import cn.kennylee.banyan.spring.gateway.support.ContentKind;
import cn.kennylee.banyan.spring.gateway.support.TraceIdSource;
import lombok.extern.slf4j.Slf4j;
import org.reactivestreams.Publisher;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferFactory;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.lang.NonNull;
import org.springframework.util.MultiValueMap;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 网关请求/响应日志过滤器。
 *
 * <p>以 DEBUG 级别记录入参与响应；慢请求额外 WARN。不写入日志框架的线程上下文。
 * traceId 由 {@link TraceIdSource} 提供，缺失时不输出 traceId 字段。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@Slf4j
public class GatewayRequestLogFilter implements GlobalFilter, Ordered {

    /** exchange 属性：本模块已输出该请求的入参日志。 */
    public static final String REQUEST_LOGGED_ATTRIBUTE = GatewayRequestLogFilter.class.getName() + ".requestLogged";

    /** 纳秒到毫秒的换算。 */
    private static final long NANOS_PER_MILLI = 1_000_000L;

    /** UTF-8 单字符最大字节数，用于估算响应体捕获上限。 */
    private static final int UTF8_MAX_BYTES_PER_CHAR = 4;

    private final GatewayProperties properties;

    private final TraceIdSource traceIdSource;

    /**
     * 构造实例。
     *
     * @param properties    网关配置
     * @param traceIdSource traceId 取值入口
     */
    public GatewayRequestLogFilter(GatewayProperties properties, TraceIdSource traceIdSource) {
        this.properties = properties;
        this.traceIdSource = traceIdSource;
    }

    @Override
    @NonNull
    public Mono<Void> filter(@NonNull ServerWebExchange exchange, @NonNull GatewayFilterChain chain) {
        GatewayProperties.RequestLog config = properties.getRequestLog();
        LoggingOptions logging = config.getLogging();
        long startNanos = System.nanoTime();
        String traceId = TraceIdSource.normalize(
                traceIdSource == null ? null : traceIdSource.resolveTraceId(exchange));
        ServerHttpRequest request = exchange.getRequest();
        if (!log.isDebugEnabled()) {
            return forward(exchange, chain, startNanos, traceId, request);
        }

        ServerHttpResponseDecorator responseDecorator = new ResponseBodyRecorder(exchange.getResponse(), logging);
        ServerWebExchange decoratedExchange = exchange.mutate().response(responseDecorator).build();
        Long contentLength = contentLength(request.getHeaders());
        ContentKind kind = ContentKind.of(request.getHeaders().getContentType());
        long maxBodyLength = config.getMaxRequestBodyLength();

        if (contentLength != null && contentLength > 0) {
            if (maxBodyLength >= 0 && contentLength > maxBodyLength) {
                log.warn("网关请求体超过上限，不记录请求体: {}path={}, contentLength={}, limit={}",
                        tracePrefix(traceId), request.getPath().value(), contentLength, maxBodyLength);
                logRequest(exchange, traceId, "", logging);
                return forward(decoratedExchange, chain, startNanos, traceId, request);
            }
            if (kind == ContentKind.TEXT) {
                return DataBufferUtils.join(request.getBody(), joinLimit(maxBodyLength))
                        .map(GatewayRequestLogFilter::readAndRelease)
                        .defaultIfEmpty(new byte[0])
                        .flatMap(bytes -> {
                            logRequest(exchange, traceId, LogSanitizer.body(
                                    new String(bytes, StandardCharsets.UTF_8), logging), logging);
                            ServerHttpRequest decoratedRequest = replayRequest(request, bytes,
                                    responseBufferFactory(exchange));
                            ServerWebExchange mutated = decoratedExchange.mutate().request(decoratedRequest).build();
                            return forward(mutated, chain, startNanos, traceId, request);
                        });
            }
        }

        logRequest(exchange, traceId, "", logging);
        return forward(decoratedExchange, chain, startNanos, traceId, request);
    }

    /**
     * 输出入参日志并标记该请求已记录入参。
     *
     * <p>供统一异常处理器在请求未进入过滤器链（如路由未匹配）时补打一条 body 为空的入参日志。</p>
     *
     * @param exchange 请求交换对象
     * @param traceId  traceId，可为 null
     * @param body     已脱敏/截断的请求体文本
     * @param logging  日志脱敏与截断选项
     */
    public static void logRequest(ServerWebExchange exchange, String traceId, String body, LoggingOptions logging) {
        exchange.getAttributes().put(REQUEST_LOGGED_ATTRIBUTE, Boolean.TRUE);
        if (!log.isDebugEnabled()) {
            return;
        }
        ServerHttpRequest request = exchange.getRequest();
        String headers = LogSanitizer.headers(request.getHeaders().toSingleValueMap(), logging);
        String method = request.getMethod() == null ? "" : request.getMethod().name();
        String path = request.getPath().value();
        String query = queryString(request.getQueryParams());
        log.debug("网关请求 {}method={}, path={}, query={}, headers={}, body={}",
                tracePrefix(traceId), method, path, query, headers, body);
    }

    private Mono<Void> forward(ServerWebExchange exchange, GatewayFilterChain chain,
                               long startNanos, String traceId, ServerHttpRequest request) {
        GatewayProperties.RequestLog config = properties.getRequestLog();
        return chain.filter(exchange)
                .then(Mono.fromRunnable(() -> logResponse(exchange, request, traceId, startNanos, config)));
    }

    private void logResponse(ServerWebExchange exchange, ServerHttpRequest request, String traceId,
                             long startNanos, GatewayProperties.RequestLog config) {
        long costMs = (System.nanoTime() - startNanos) / NANOS_PER_MILLI;
        if (log.isDebugEnabled()) {
            ServerHttpResponse response = exchange.getResponse();
            HttpStatusCode status = response.getStatusCode();
            String statusText = status == null ? "" : String.valueOf(status.value());
            LoggingOptions logging = config.getLogging();
            String headers = LogSanitizer.headers(response.getHeaders().toSingleValueMap(), logging);
            ResponseBodyRecorder recorder = response instanceof ResponseBodyRecorder
                    ? (ResponseBodyRecorder) response : null;
            String body = recorder == null ? "" : recorder.bodyText(logging);
            long totalBytes = recorder == null ? 0L : recorder.totalBytes();
            log.debug("网关响应 {}status={}, cost={}ms, path={}, headers={}, body={}, totalBytes={}",
                    tracePrefix(traceId), statusText, costMs, request.getPath().value(), headers, body, totalBytes);
        }
        long thresholdMs = config.getSlowThreshold().toMillis();
        if (costMs > thresholdMs) {
            log.warn("网关慢请求 {}path={}, cost={}ms, threshold={}ms",
                    tracePrefix(traceId), request.getPath().value(), costMs, thresholdMs);
        }
    }

    @Override
    public int getOrder() {
        return properties.getRequestLog().getOrder();
    }

    private static String tracePrefix(String traceId) {
        return traceId == null ? "" : "traceId=" + traceId + ", ";
    }

    private static Long contentLength(HttpHeaders headers) {
        String raw = headers.getFirst(HttpHeaders.CONTENT_LENGTH);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            // 长度头不合法按长度未知处理，交给容器与网关裁决
            return null;
        }
    }

    private static int joinLimit(long maxBodyLength) {
        if (maxBodyLength < 0) {
            return -1;
        }
        return maxBodyLength > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) maxBodyLength;
    }

    private static byte[] readAndRelease(DataBuffer dataBuffer) {
        byte[] bytes = new byte[dataBuffer.readableByteCount()];
        dataBuffer.read(bytes);
        DataBufferUtils.release(dataBuffer);
        return bytes;
    }

    private static ServerHttpRequest replayRequest(ServerHttpRequest request, byte[] bytes,
                                                   DataBufferFactory bufferFactory) {
        return new ServerHttpRequestDecorator(request) {
            @Override
            @NonNull
            public Flux<DataBuffer> getBody() {
                return Flux.defer(() -> Flux.just(bufferFactory.wrap(bytes)));
            }
        };
    }

    private static DataBufferFactory responseBufferFactory(ServerWebExchange exchange) {
        return exchange.getResponse().bufferFactory();
    }

    private static String queryString(MultiValueMap<String, String> queryParams) {
        if (queryParams == null || queryParams.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        queryParams.forEach((key, values) -> {
            for (String value : values) {
                if (sb.length() > 0) {
                    sb.append('&');
                }
                sb.append(key).append('=').append(value);
            }
        });
        return sb.toString();
    }

    /**
     * 记录响应体、响应总字节数的响应装饰器。
     */
    private static final class ResponseBodyRecorder extends ServerHttpResponseDecorator {

        private final LoggingOptions logging;
        private final AtomicLong totalBytes = new AtomicLong();
        private final ByteArrayOutputStream captured = new ByteArrayOutputStream();
        private final int captureLimitBytes;
        private final AtomicReference<ContentKind> kindRef = new AtomicReference<>();

        ResponseBodyRecorder(ServerHttpResponse delegate, LoggingOptions logging) {
            super(delegate);
            this.logging = logging;
            long limit = (long) Math.max(0, logging.getMaxBodyLength()) * UTF8_MAX_BYTES_PER_CHAR + 1;
            this.captureLimitBytes = (int) Math.min(limit, Integer.MAX_VALUE);
        }

        @Override
        @NonNull
        public Mono<Void> writeWith(@NonNull Publisher<? extends DataBuffer> body) {
            return super.writeWith(observe(body));
        }

        @Override
        @NonNull
        public Mono<Void> writeAndFlushWith(@NonNull Publisher<? extends Publisher<? extends DataBuffer>> body) {
            return super.writeAndFlushWith(Flux.from(body).map(this::observe));
        }

        private Flux<? extends DataBuffer> observe(Publisher<? extends DataBuffer> body) {
            ContentKind kind = ContentKind.of(getHeaders().getContentType());
            kindRef.set(kind);
            if (kind != ContentKind.TEXT) {
                return Flux.from(body).doOnNext(buf -> totalBytes.addAndGet(buf.readableByteCount()));
            }
            return Flux.from(body).doOnNext(buf -> {
                int n = buf.readableByteCount();
                totalBytes.addAndGet(n);
                capture(buf, n);
            });
        }

        private void capture(DataBuffer buf, int readable) {
            if (readable <= 0) {
                return;
            }
            int room = captureLimitBytes - captured.size();
            if (room <= 0) {
                return;
            }
            int toCopy = Math.min(room, readable);
            byte[] chunk = new byte[toCopy];
            buf.asByteBuffer(buf.readPosition(), toCopy).get(chunk);
            captured.write(chunk, 0, toCopy);
        }

        String bodyText(LoggingOptions options) {
            if (kindRef.get() != ContentKind.TEXT) {
                return "";
            }
            return LogSanitizer.body(captured.toString(StandardCharsets.UTF_8), options);
        }

        long totalBytes() {
            return totalBytes.get();
        }
    }
}
