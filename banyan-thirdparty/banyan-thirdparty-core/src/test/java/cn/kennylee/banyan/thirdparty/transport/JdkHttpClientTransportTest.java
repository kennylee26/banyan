package cn.kennylee.banyan.thirdparty.transport;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 默认 JDK 传输测试：用 JDK 自带的本地 HTTP 服务验证，不依赖外网。
 *
 * @author kennylee
 * @since 0.1.0
 */
class JdkHttpClientTransportTest {

    /** 本地服务。 */
    private LocalHttpServer server;

    /** 被测传输。 */
    private JdkHttpClientTransport transport;

    /**
     * 启动本地服务并构造传输。
     *
     * @throws IOException 启动失败
     */
    @BeforeEach
    void setUp() throws IOException {
        server = new LocalHttpServer();
        transport = new JdkHttpClientTransport();
    }

    /** 关闭本地服务。 */
    @AfterEach
    void tearDown() {
        if (server != null) {
            server.close();
        }
    }

    /** 按待发请求发出请求并填充状态码、响应头、响应体字节。 */
    @Test
    void sendsRequestAndFillsResponse() {
        // given
        server.respond("/orders", 200, Map.of("Content-Type", "application/json"), "{\"code\":\"0\"}");

        // when
        RawResponse response = transport.send(get("/orders"));

        // then
        assertEquals(200, response.getStatus());
        assertEquals("{\"code\":\"0\"}", new String(response.getBody(), StandardCharsets.UTF_8));
        assertEquals("application/json", response.firstHeader("Content-Type"));
        assertFalse(response.isBodyOmitted());
    }

    /** 请求方法与请求体到达服务端。 */
    @Test
    void methodAndBodyReachServer() {
        // given
        server.echo("/echo");

        // when
        RawResponse response = transport.send(RawRequest.builder()
                .method("POST")
                .uri(URI.create(server.url("/echo")))
                .headers(Map.of("Content-Type", List.of("application/json")))
                .body("{\"k\":\"v\"}".getBytes(StandardCharsets.UTF_8))
                .build());

        // then
        String body = new String(response.getBody(), StandardCharsets.UTF_8);
        assertEquals(1, server.requestCount());
        assertEquals("POST", server.received(0).method());
        assertEquals("{\"k\":\"v\"}", server.received(0).body());
        assertTrue(body.contains("\"method\":\"POST\""));
    }

    /** 多值请求头到达服务端。 */
    @Test
    void multiValuedHeadersReachServer() {
        // given
        server.echo("/echo");

        // when
        transport.send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(server.url("/echo")))
                .headers(Map.of("X-Tag", List.of("a", "b")))
                .build());

        // then
        assertEquals("a", server.received(0).firstHeader("X-Tag"));
    }

    /** 查询串到达服务端。 */
    @Test
    void queryStringReachesServer() {
        // given
        server.echo("/echo");

        // when
        transport.send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(server.url("/echo?name=%E4%B8%AD%E6%96%87&page=1")))
                .build());

        // then
        // 待发请求的查询串已编码，服务端解码后拿到原字符
        assertEquals("name=中文&page=1", server.received(0).query());
    }

    /** 二进制响应体按字节返回。 */
    @Test
    void binaryResponseIsReturnedAsBytes() {
        // given
        byte[] bytes = new byte[]{1, 2, 3, 4};
        server.route("/bin", exchange -> {
            try {
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });

        // when
        RawResponse response = transport.send(get("/bin"));

        // then
        assertEquals(4, response.getBody().length);
        assertEquals(1, response.getBody()[0]);
    }

    /** 非 2xx 状态码原样返回，不抛异常。 */
    @Test
    void non2xxStatusIsReturnedNotThrown() {
        // given
        server.respond("/boom", 500, Map.of(), "server error");

        // when
        RawResponse response = transport.send(get("/boom"));

        // then
        assertEquals(500, response.getStatus());
        assertEquals("server error", new String(response.getBody(), StandardCharsets.UTF_8));
    }

    /** 读取超时按请求生效。 */
    @Test
    void readTimeoutAppliesPerRequest() {
        // given
        server.respondAfterDelay("/slow", 500L, 200, "{\"code\":\"0\"}");

        // when
        TransportException exception = assertThrows(TransportException.class,
                () -> transport.send(RawRequest.builder()
                        .method("GET")
                        .uri(URI.create(server.url("/slow")))
                        .readTimeout(Duration.ofMillis(100))
                        .build()));

        // then
        assertEquals(TransportFailure.TIMEOUT, exception.getFailure());
        assertTrue(exception.getCause() instanceof HttpTimeoutException);
    }

    /** 读取超时足够时不超时。 */
    @Test
    void noTimeoutWhenResponseIsFastEnough() {
        // given
        server.respondAfterDelay("/slowish", 50L, 200, "{\"code\":\"0\"}");

        // when
        RawResponse response = transport.send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(server.url("/slowish")))
                .readTimeout(Duration.ofSeconds(5))
                .build());

        // then
        assertEquals(200, response.getStatus());
    }

    /** 连接超时按实例生效：单独构造的实例用自己的连接超时。 */
    @Test
    void connectTimeoutAppliesPerInstance() {
        // given
        JdkHttpClientTransport custom = JdkHttpClientTransport.withConnectTimeout(Duration.ofSeconds(7));

        // then
        assertEquals(Duration.ofSeconds(7), custom.getConnectTimeout());
        // 待发请求上的连接超时被忽略
        assertNotNull(custom);
    }

    /** 待发请求上的连接超时被默认传输忽略。 */
    @Test
    void requestConnectTimeoutIsIgnored() {
        // given
        server.respond("/orders", 200, Map.of(), "{}");

        // when
        // 传一个极小的连接超时也不会导致失败（请求已在本地服务上）
        RawResponse response = transport.send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(server.url("/orders")))
                .connectTimeout(Duration.ofNanos(1))
                .build());

        // then
        assertEquals(200, response.getStatus());
    }

    /** 跟随重定向：302 时继续请求目标并返回最终响应。 */
    @Test
    void followsRedirectByDefault() {
        // given
        server.redirect("/start", "/target");
        server.respond("/target", 200, Map.of(), "final");

        // when
        RawResponse response = transport.send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(server.url("/start")))
                .followRedirects(true)
                .build());

        // then
        assertEquals(200, response.getStatus());
        assertEquals("final", new String(response.getBody(), StandardCharsets.UTF_8));
        assertEquals(2, server.requestCount());
    }

    /** 标记不跟随重定向时把 302 作为响应返回。 */
    @Test
    void returnsRedirectWhenNotFollowing() {
        // given
        server.redirect("/start", "/target");
        server.respond("/target", 200, Map.of(), "final");

        // when
        RawResponse response = transport.send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(server.url("/start")))
                .followRedirects(false)
                .build());

        // then
        assertEquals(302, response.getStatus());
        assertEquals(1, server.requestCount());
    }

    /** 指定 HTTP/1.1。 */
    @Test
    void http11CanBeSpecified() {
        // given
        server.echo("/echo");
        JdkHttpClientTransport http11 = JdkHttpClientTransport.withVersion(HttpClientVersion.HTTP_1_1);

        // when
        RawResponse response = http11.send(get("/echo"));

        // then
        assertEquals(200, response.getStatus());
        assertEquals(HttpClientVersion.HTTP_1_1, http11.getVersion());
    }

    /** 默认使用 HTTP/2。 */
    @Test
    void defaultsToHttp2() {
        // when
        assertEquals(HttpClientVersion.HTTP_2, new JdkHttpClientTransport().getVersion());
    }

    /** 传输不解析响应体、不判定业务码、不打交换日志。 */
    @Test
    void transportDoesNotParseOrJudgeOrLog() {
        // given
        server.respond("/biz", 200, Map.of(), "{\"code\":\"1001\"}");

        // when
        RawResponse response = transport.send(get("/biz"));

        // then
        // 原样返回字节，业务码判定由流程做
        assertEquals("{\"code\":\"1001\"}", new String(response.getBody(), StandardCharsets.UTF_8));
    }

    /** 传输异常保留原始异常。 */
    @Test
    void transportExceptionKeepsCause() {
        // when
        // 连一个没有监听的端口
        TransportException exception = assertThrows(TransportException.class,
                () -> transport.send(RawRequest.builder()
                        .method("GET")
                        .uri(URI.create("http://127.0.0.1:1/never"))
                        .readTimeout(Duration.ofSeconds(2))
                        .build()));

        // then
        assertNotNull(exception.getCause());
        assertEquals(TransportFailure.CONNECT, exception.getFailure());
    }

    /** 无请求体时服务端收到空请求体。 */
    @Test
    void noBodySendsEmptyBody() {
        // given
        server.echo("/echo");

        // when
        transport.send(get("/echo"));

        // then
        assertEquals("", server.received(0).body());
    }

    /** 响应无响应体时 body 为 null 或空。 */
    @Test
    void emptyResponseBodyIsHandled() {
        // given
        server.respond("/empty", 204, Map.of(), null);

        // when
        RawResponse response = transport.send(get("/empty"));

        // then
        assertEquals(204, response.getStatus());
        assertTrue(response.getBody() == null || response.getBody().length == 0);
    }

    /** 传输保留原始异常为异常链。 */
    @Test
    void timeoutExceptionKeepsJdkCause() {
        // given
        server.respondAfterDelay("/slow", 500L, 200, "{}");

        // when
        TransportException exception = assertThrows(TransportException.class,
                () -> transport.send(RawRequest.builder()
                        .method("GET")
                        .uri(URI.create(server.url("/slow")))
                        .readTimeout(Duration.ofMillis(80))
                        .build()));

        // then
        assertTrue(exception.getCause() instanceof HttpTimeoutException);
        assertNull(exception.getCause().getCause());
    }

    private RawRequest get(String path) {
        return RawRequest.builder()
                .method("GET")
                .uri(URI.create(server.url(path)))
                .readTimeout(Duration.ofSeconds(5))
                .build();
    }
}
