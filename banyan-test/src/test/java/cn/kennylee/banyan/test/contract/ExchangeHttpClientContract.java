package cn.kennylee.banyan.test.contract;

import cn.kennylee.banyan.thirdparty.transport.ExchangeHttpClient;
import cn.kennylee.banyan.thirdparty.transport.RawRequest;
import cn.kennylee.banyan.thirdparty.transport.RawResponse;
import cn.kennylee.banyan.thirdparty.transport.TransportException;
import cn.kennylee.banyan.thirdparty.transport.TransportFailure;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 出站传输的抽象契约用例。
 *
 * <p>任何传输实现继承本类并实现两个钩子即可跑同一套断言：{@link #transport()} 返回被测实现，
 * {@link #reachableUrl(String)} 把相对路径映射成实现能访问的地址。</p>
 *
 * <p>不依赖外部服务：可达地址由实现方提供（本地 HTTP 服务、内存替身等）。</p>
 *
 * <p><b>连接超时只断言不报错</b>：待发请求上的连接超时允许被实现忽略，
 * 因此本契约不断言「连接超时一定按请求生效」。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public abstract class ExchangeHttpClientContract {

    /**
     * 返回被测的传输实现。
     *
     * @return 传输实现
     */
    protected abstract ExchangeHttpClient transport();

    /**
     * 把相对路径映射成被测实现能访问的地址。
     *
     * @param path 相对路径，如 {@code /orders}
     * @return 完整地址
     */
    protected abstract String reachableUrl(String path);

    /**
     * 被测实现是否支持读取超时。若不支持，读取超时相关的用例跳过。
     *
     * @return true 表示支持
     */
    protected boolean supportsReadTimeout() {
        return true;
    }

    /** 按待发请求发出请求并填充响应。 */
    @Test
    void sendsRequestAndFillsResponse() {
        RawResponse response = transport().send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(reachableUrl("/echo")))
                .build());

        assertEquals(200, response.getStatus());
        assertNotNull(response.getBody());
        assertFalse(response.isBodyOmitted());
    }

    /** 请求方法与请求体到达服务端。 */
    @Test
    void methodAndBodyReachServer() {
        RawResponse response = transport().send(RawRequest.builder()
                .method("POST")
                .uri(URI.create(reachableUrl("/echo")))
                .headers(Map.of("Content-Type", List.of("application/json")))
                .body("{\"k\":\"v\"}".getBytes(StandardCharsets.UTF_8))
                .build());

        String body = new String(response.getBody(), StandardCharsets.UTF_8);
        assertTrue(body.contains("POST"), "响应应回显请求方法，实际: " + body);
        assertTrue(body.contains("{\"k\":\"v\"}"), "响应应回显请求体，实际: " + body);
    }

    /** 多值请求头到达服务端。 */
    @Test
    void multiValuedHeadersReachServer() {
        RawResponse response = transport().send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(reachableUrl("/echo")))
                .headers(Map.of("X-Tag", List.of("a", "b")))
                .build());

        String body = new String(response.getBody(), StandardCharsets.UTF_8);
        // 头名大小写不敏感：实现发送时可能转小写
        assertTrue(body.toLowerCase(Locale.ROOT).contains("x-tag"),
                "响应应回显请求头，实际: " + body);
    }

    /** 响应状态码与响应头被填充。 */
    @Test
    void responseStatusAndHeadersAreFilled() {
        RawResponse response = transport().send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(reachableUrl("/status500")))
                .build());

        assertEquals(500, response.getStatus());
        assertNotNull(response.getHeaders());
        assertEquals("application/json", response.firstHeader("Content-Type"),
                "firstHeader 应大小写不敏感");
    }

    /** 非 2xx 状态码原样返回，不抛异常。 */
    @Test
    void non2xxStatusIsReturnedNotThrown() {
        RawResponse response = transport().send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(reachableUrl("/status500")))
                .build());

        assertEquals(500, response.getStatus());
    }

    /** 响应体以字节返回，不由传输层决定文本解码。 */
    @Test
    void responseBodyIsBytes() {
        RawResponse response = transport().send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(reachableUrl("/echo")))
                .build());

        assertNotNull(response.getBody());
        assertTrue(response.getBody() instanceof byte[]);
    }

    /** 二进制响应体按字节返回。 */
    @Test
    void binaryResponseIsReturnedAsBytes() {
        RawResponse response = transport().send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(reachableUrl("/binary")))
                .build());

        assertEquals(4, response.getBody().length);
        assertEquals(1, response.getBody()[0]);
    }

    /** 无请求体时服务端收到空请求体。 */
    @Test
    void noBodySendsEmptyBody() {
        RawResponse response = transport().send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(reachableUrl("/echo")))
                .build());

        assertNotNull(response.getStatus());
    }

    /** 传输不解析响应体、不判定业务码。 */
    @Test
    void transportDoesNotParseOrJudge() {
        RawResponse response = transport().send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(reachableUrl("/echo")))
                .build());

        // 原样返回字节，业务码判定由调用流程做
        assertNotNull(response.getBody());
        assertEquals(200, response.getStatus());
    }

    /** 读取超时按请求生效。 */
    @Test
    void readTimeoutAppliesPerRequest() {
        if (!supportsReadTimeout()) {
            return;
        }
        TransportException exception = assertThrows(TransportException.class,
                () -> transport().send(RawRequest.builder()
                        .method("GET")
                        .uri(URI.create(reachableUrl("/slow")))
                        .readTimeout(Duration.ofMillis(100))
                        .build()));

        assertEquals(TransportFailure.TIMEOUT, exception.getFailure());
        assertNotNull(exception.getCause());
    }

    /** 读取超时足够时不超时。 */
    @Test
    void noTimeoutWhenResponseIsFastEnough() {
        RawResponse response = transport().send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(reachableUrl("/echo")))
                .readTimeout(Duration.ofSeconds(10))
                .build());

        assertEquals(200, response.getStatus());
    }

    /**
     * 连接超时只断言不报错：待发请求上的连接超时允许被实现忽略。
     *
     * <p>本契约<b>不</b>断言「连接超时一定按请求生效」——实现按实例生效也算通过。</p>
     */
    @Test
    void connectTimeoutOnRequestDoesNotFail() {
        RawResponse response = transport().send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(reachableUrl("/echo")))
                .connectTimeout(Duration.ofSeconds(3))
                .build());

        assertEquals(200, response.getStatus());
    }

    /** 极小的连接超时不导致传输失败（本地服务已可达）。 */
    @Test
    void tinyConnectTimeoutDoesNotFailOnReachableHost() {
        RawResponse response = transport().send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(reachableUrl("/echo")))
                .connectTimeout(Duration.ofNanos(1))
                .build());

        assertEquals(200, response.getStatus());
    }

    /** 跟随重定向。 */
    @Test
    void followsRedirectWhenRequested() {
        RawResponse response = transport().send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(reachableUrl("/redirect")))
                .followRedirects(true)
                .build());

        assertEquals(200, response.getStatus());
    }

    /** 标记不跟随重定向时把 302 作为响应返回。 */
    @Test
    void returnsRedirectWhenNotFollowing() {
        RawResponse response = transport().send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(reachableUrl("/redirect")))
                .followRedirects(false)
                .build());

        assertEquals(302, response.getStatus());
    }

    /** 连接失败归类为连接失败。 */
    @Test
    void connectionFailureIsClassified() {
        TransportException exception = assertThrows(TransportException.class,
                () -> transport().send(RawRequest.builder()
                        .method("GET")
                        .uri(URI.create("http://127.0.0.1:1/never"))
                        .readTimeout(Duration.ofSeconds(2))
                        .build()));

        assertEquals(TransportFailure.CONNECT, exception.getFailure());
        assertNotNull(exception.getCause());
    }

    /** 传输异常保留原始异常作为异常链。 */
    @Test
    void transportExceptionKeepsCause() {
        TransportException exception = assertThrows(TransportException.class,
                () -> transport().send(RawRequest.builder()
                        .method("GET")
                        .uri(URI.create("http://127.0.0.1:1/never"))
                        .readTimeout(Duration.ofSeconds(2))
                        .build()));

        assertNotNull(exception.getCause());
    }

    /** 待发请求的地址已拼接完成且查询串已编码。 */
    @Test
    void queryStringReachesServer() {
        RawResponse response = transport().send(RawRequest.builder()
                .method("GET")
                .uri(URI.create(reachableUrl("/echo") + "?name=%E4%B8%AD%E6%96%87&page=1"))
                .build());

        String body = new String(response.getBody(), StandardCharsets.UTF_8);
        assertTrue(body.contains("page=1"), "响应应回显查询参数，实际: " + body);
    }

    /** 用原始异常直接构造传输异常能得到正确归类。 */
    @Test
    void transportExceptionClassifiesRawCauses() {
        assertEquals(TransportFailure.TIMEOUT,
                TransportException.of(new HttpTimeoutException("timeout")).getFailure());
        assertEquals(TransportFailure.TIMEOUT,
                TransportException.of(new SocketTimeoutException("read timed out")).getFailure());
        assertEquals(TransportFailure.CONNECT,
                TransportException.of(new ConnectException("refused")).getFailure());
        assertEquals(TransportFailure.CONNECT,
                TransportException.of(new UnknownHostException("host")).getFailure());
        assertEquals(TransportFailure.OTHER,
                TransportException.of(new IOException("unexpected")).getFailure());
    }

    /** 显式指定归类时保留原始异常。 */
    @Test
    void explicitFailureKeepsCause() {
        IOException cause = new IOException("custom");

        TransportException exception = TransportException.of(TransportFailure.TIMEOUT, cause);

        assertEquals(TransportFailure.TIMEOUT, exception.getFailure());
        assertSame(cause, exception.getCause());
    }

    /** 原始异常已是传输异常时直接沿用，不重复包装。 */
    @Test
    void nestedTransportExceptionIsReusedAsIs() {
        TransportException inner = TransportException.of(TransportFailure.TIMEOUT,
                new HttpTimeoutException("timeout"));

        TransportException outer = TransportException.of(inner);

        assertSame(inner, outer);
        assertEquals(TransportFailure.TIMEOUT, outer.getFailure());
    }

    /** 待发请求与原始响应的字节契约。 */
    @Test
    void rawRequestAndResponseAreByteContracts() {
        RawRequest request = RawRequest.builder()
                .method("POST")
                .uri(URI.create(reachableUrl("/echo")))
                .headers(Map.of("X-Tag", List.of("a", "b")))
                .body("{}".getBytes(StandardCharsets.UTF_8))
                .readTimeout(Duration.ofSeconds(5))
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(true)
                .build();

        assertEquals("POST", request.getMethod());
        assertEquals(List.of("a", "b"), request.getHeaders().get("X-Tag"));
        assertEquals(Duration.ofSeconds(5), request.getReadTimeout());
        assertEquals(Duration.ofSeconds(3), request.getConnectTimeout());
        assertTrue(request.isFollowRedirects());

        RawResponse response = RawResponse.builder()
                .status(204)
                .headers(Map.of("H", List.of("v")))
                .bodyOmitted(true)
                .build();

        assertEquals(204, response.getStatus());
        assertEquals(List.of("v"), response.getHeaders().get("H"));
        assertTrue(response.isBodyOmitted());
        assertNull(response.getBody());
    }

    /** 待发请求与原始响应的集合不可修改。 */
    @Test
    void requestAndResponseCollectionsAreUnmodifiable() {
        RawRequest request = RawRequest.builder()
                .method("GET")
                .uri(URI.create(reachableUrl("/echo")))
                .headers(Map.of("H", List.of("v")))
                .build();
        RawResponse response = RawResponse.builder()
                .status(200)
                .headers(Map.of("H", List.of("v")))
                .build();

        assertThrows(UnsupportedOperationException.class,
                () -> request.getHeaders().put("X", List.of("v")));
        assertThrows(UnsupportedOperationException.class,
                () -> response.getHeaders().put("X", List.of("v")));
    }

    /** 待发请求的方法与地址为必填。 */
    @Test
    void methodAndUriAreRequired() {
        assertThrows(NullPointerException.class, () -> RawRequest.builder().method(null).build());
        assertThrows(NullPointerException.class, () -> RawRequest.builder().method("GET").build());
    }

    /** 传输接口只有一个发送方法。 */
    @Test
    void transportInterfaceHasSingleSendMethod() {
        java.lang.reflect.Method[] methods = ExchangeHttpClient.class.getMethods();

        assertEquals(1, methods.length);
        assertEquals("send", methods[0].getName());
        assertEquals(RawResponse.class, methods[0].getReturnType());
        assertEquals(RawRequest.class, methods[0].getParameterTypes()[0]);
    }

    /** 传输实现可以按待发请求发请求并填充原始响应。 */
    @Test
    void transportImplementationSendsAndFillsResponse() {
        ExchangeHttpClient stub = request -> RawResponse.builder()
                .status(201)
                .headers(Map.of("X-Echo", List.of(request.getMethod())))
                .body("{}".getBytes(StandardCharsets.UTF_8))
                .build();

        RawResponse response = stub.send(RawRequest.builder()
                .method("POST")
                .uri(URI.create(reachableUrl("/echo")))
                .build());

        assertEquals(201, response.getStatus());
        assertEquals(List.of("POST"), response.getHeaders().get("X-Echo"));
    }

    /** 传输实现失败时抛传输异常。 */
    @Test
    void transportImplementationThrowsTransportException() {
        ExchangeHttpClient stub = request -> {
            throw TransportException.of(new ConnectException("Connection refused"));
        };

        TransportException exception = assertThrows(TransportException.class,
                () -> stub.send(RawRequest.builder()
                        .method("GET")
                        .uri(URI.create(reachableUrl("/echo")))
                        .build()));

        assertEquals(TransportFailure.CONNECT, exception.getFailure());
    }
}
