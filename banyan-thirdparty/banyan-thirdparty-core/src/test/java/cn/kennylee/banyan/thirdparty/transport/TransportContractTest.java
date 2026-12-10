package cn.kennylee.banyan.thirdparty.transport;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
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
 * 传输契约测试：待发请求、原始响应、传输异常与失败归类。
 *
 * @author kennylee
 * @since 0.1.0
 */
class TransportContractTest {

    /** 待发请求包含方法、绝对地址、多值头、请求体字节、读取超时、连接超时、是否跟随重定向。 */
    @Test
    void rawRequestCarriesAllFields() {
        // given
        byte[] body = "{\"k\":\"v\"}".getBytes(StandardCharsets.UTF_8);

        // when
        RawRequest request = RawRequest.builder()
                .method("POST")
                .uri(URI.create("https://api.example.com/orders?page=1"))
                .headers(Map.of("Content-Type", List.of("application/json"),
                        "X-Tag", List.of("a", "b")))
                .body(body)
                .readTimeout(Duration.ofSeconds(5))
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(true)
                .build();

        // then
        assertEquals("POST", request.getMethod());
        assertEquals(URI.create("https://api.example.com/orders?page=1"), request.getUri());
        assertEquals(List.of("application/json"), request.getHeaders().get("Content-Type"));
        assertEquals(List.of("a", "b"), request.getHeaders().get("X-Tag"));
        assertEquals(body, request.getBody());
        assertEquals(Duration.ofSeconds(5), request.getReadTimeout());
        assertEquals(Duration.ofSeconds(3), request.getConnectTimeout());
        assertTrue(request.isFollowRedirects());
    }

    /** 待发请求的查询串已编码。 */
    @Test
    void rawRequestUriQueryIsAlreadyEncoded() {
        // given
        RawRequest request = RawRequest.builder()
                .method("GET")
                .uri(URI.create("https://api.example.com/a?name=%E4%B8%AD%E6%96%87"))
                .build();

        // then
        assertTrue(request.getUri().toString().contains("%E4%B8%AD%E6%96%87"));
    }

    /** 待发请求的请求体为字节，不由传输层决定文本解码。 */
    @Test
    void rawRequestBodyIsBytes() {
        // given
        byte[] body = "中文".getBytes(StandardCharsets.UTF_8);

        // when
        RawRequest request = RawRequest.builder()
                .method("POST")
                .uri(URI.create("https://api.example.com/a"))
                .body(body)
                .build();

        // then
        assertTrue(request.getBody() instanceof byte[]);
        assertEquals(6, request.getBody().length);
    }

    /** 无请求体时为 null。 */
    @Test
    void rawRequestWithoutBodyHasNullBody() {
        // when
        assertNull(RawRequest.builder()
                .method("GET")
                .uri(URI.create("https://api.example.com/a"))
                .build()
                .getBody());
    }

    /** 待发请求的请求头为多值且不可修改。 */
    @Test
    void rawRequestHeadersAreMultiValuedAndUnmodifiable() {
        // given
        RawRequest request = RawRequest.builder()
                .method("GET")
                .uri(URI.create("https://api.example.com/a"))
                .headers(Map.of("X-Tag", List.of("a", "b")))
                .build();

        // then
        assertEquals(List.of("a", "b"), request.getHeaders().get("X-Tag"));
        assertThrows(UnsupportedOperationException.class,
                () -> request.getHeaders().put("X", List.of("v")));
    }

    /** 待发请求的方法为必填。 */
    @Test
    void rawRequestMethodIsRequired() {
        // when
        assertThrows(NullPointerException.class, () -> RawRequest.builder().method(null).build());
    }

    /** 待发请求的地址为必填。 */
    @Test
    void rawRequestUriIsRequired() {
        // when
        assertThrows(NullPointerException.class, () -> RawRequest.builder().method("GET").build());
    }

    /** 原始响应包含状态码、多值头、响应体字节。 */
    @Test
    void rawResponseCarriesStatusHeadersAndBody() {
        // given
        byte[] body = "{\"code\":\"0\"}".getBytes(StandardCharsets.UTF_8);

        // when
        RawResponse response = RawResponse.builder()
                .status(200)
                .headers(Map.of("Content-Type", List.of("application/json")))
                .body(body)
                .build();

        // then
        assertEquals(200, response.getStatus());
        assertEquals(List.of("application/json"), response.getHeaders().get("Content-Type"));
        assertEquals(body, response.getBody());
        assertFalse(response.isBodyOmitted());
    }

    /** 原始响应可标记未保留响应体。 */
    @Test
    void rawResponseCanMarkBodyOmitted() {
        // given
        RawResponse response = RawResponse.builder()
                .status(200)
                .bodyOmitted(true)
                .build();

        // then
        assertTrue(response.isBodyOmitted());
        assertNull(response.getBody());
    }

    /** 原始响应的响应头不可修改。 */
    @Test
    void rawResponseHeadersAreUnmodifiable() {
        // given
        RawResponse response = RawResponse.builder()
                .status(200)
                .headers(Map.of("H", List.of("v")))
                .build();

        // then
        assertThrows(UnsupportedOperationException.class,
                () -> response.getHeaders().put("X", List.of("v")));
    }

    /** 取响应头的第一个值。 */
    @Test
    void rawResponseFirstHeader() {
        // given
        RawResponse response = RawResponse.builder()
                .status(200)
                .headers(Map.of("Content-Type", List.of("application/json;charset=UTF-8")))
                .build();

        // then
        assertEquals("application/json;charset=UTF-8", response.firstHeader("Content-Type"));
        assertNull(response.firstHeader("Absent"));
    }

    /** 读取超时归类。 */
    @Test
    void timeoutIsClassified() {
        // given
        TransportException exception = TransportException.of(
                new HttpTimeoutException("request timed out"));

        // then
        assertEquals(TransportFailure.TIMEOUT, exception.getFailure());
        assertNotNull(exception.getCause());
    }

    /** JDK 读取超时异常归类为读取超时。 */
    @Test
    void jdkHttpTimeoutIsClassified() {
        // when
        assertEquals(TransportFailure.TIMEOUT,
                TransportException.of(new HttpTimeoutException("timeout")).getFailure());
    }

    /** Socket 读取超时归类为读取超时。 */
    @Test
    void socketTimeoutIsClassified() {
        // when
        assertEquals(TransportFailure.TIMEOUT,
                TransportException.of(new SocketTimeoutException("Read timed out")).getFailure());
    }

    /** 连接被拒归类为连接失败。 */
    @Test
    void connectionRefusedIsClassified() {
        // when
        assertEquals(TransportFailure.CONNECT,
                TransportException.of(new ConnectException("Connection refused")).getFailure());
    }

    /** DNS 解析失败归类为连接失败。 */
    @Test
    void unknownHostIsClassified() {
        // when
        assertEquals(TransportFailure.CONNECT,
                TransportException.of(new UnknownHostException("api.example.com")).getFailure());
    }

    /** 无法归类时归为其它。 */
    @Test
    void unclassifiableIsOther() {
        // when
        assertEquals(TransportFailure.OTHER,
                TransportException.of(new IOException("unexpected")).getFailure());
        assertEquals(TransportFailure.OTHER,
                TransportException.of(new IllegalStateException("broken")).getFailure());
    }

    /** 传输异常保留原始异常作为异常链。 */
    @Test
    void transportExceptionKeepsCause() {
        // given
        IOException cause = new IOException("socket closed");

        // when
        TransportException exception = TransportException.of(cause);

        // then
        assertSame(cause, exception.getCause());
    }

    /** 可显式指定归类。 */
    @Test
    void transportExceptionAcceptsExplicitFailure() {
        // given
        IOException cause = new IOException("custom");

        // when
        TransportException exception = TransportException.of(TransportFailure.TIMEOUT, cause);

        // then
        assertEquals(TransportFailure.TIMEOUT, exception.getFailure());
        assertSame(cause, exception.getCause());
    }

    /** 显式超时工厂归类为读取超时并保留原始异常。 */
    @Test
    void explicitTimeoutFactoryKeepsCauseAndClassifiesTimeout() {
        // given
        IOException cause = new IOException("custom timeout");

        // when
        TransportException exception = TransportException.timeout(cause);

        // then
        assertEquals(TransportFailure.TIMEOUT, exception.getFailure());
        assertSame(cause, exception.getCause());
    }

    /** 类名含 timeout 的自定义异常自动归类为读取超时。 */
    @Test
    void classNameContainingTimeoutIsClassifiedAsTimeout() {
        // when
        assertEquals(TransportFailure.TIMEOUT,
                TransportException.of(new CustomTimeoutException("slow")).getFailure());
    }

    /** 类名不含 timeout、但消息含 timeout 的异常（如 OkHttp 的 InterruptedIOException）归为读取超时。 */
    @Test
    void messageContainingTimeoutIsClassifiedAsTimeout() {
        // when
        assertEquals(TransportFailure.TIMEOUT,
                TransportException.of(new IOException("timeout")).getFailure());
    }

    /** 原始异常已是传输异常时直接沿用，不重复包装，归类与异常链都保持不变。 */
    @Test
    void nestedTransportExceptionIsReusedAsIs() {
        // given
        TransportException inner = TransportException.of(TransportFailure.TIMEOUT,
                new HttpTimeoutException("timeout"));

        // when
        TransportException outer = TransportException.of(inner);

        // then
        assertSame(inner, outer);
        assertEquals(TransportFailure.TIMEOUT, outer.getFailure());
        assertSame(inner.getCause(), outer.getCause());
    }

    /** 失败归类至少区分读取超时、连接失败、其它。 */
    @Test
    void transportFailureHasThreeKinds() {
        // then
        assertNotNull(TransportFailure.valueOf("TIMEOUT"));
        assertNotNull(TransportFailure.valueOf("CONNECT"));
        assertNotNull(TransportFailure.valueOf("OTHER"));
        assertEquals(3, TransportFailure.values().length);
    }

    /** 传输接口只有一个发送方法。 */
    @Test
    void transportInterfaceHasSingleSendMethod() {
        // given
        java.lang.reflect.Method[] methods = ExchangeHttpClient.class.getMethods();

        // then
        assertEquals(1, methods.length);
        assertEquals("send", methods[0].getName());
        assertEquals(RawResponse.class, methods[0].getReturnType());
        assertEquals(RawRequest.class, methods[0].getParameterTypes()[0]);
    }

    /** 传输实现可以按待发请求发请求并填充原始响应。 */
    @Test
    void transportImplementationSendsAndFillsResponse() {
        // given
        byte[] responseBody = "{\"code\":\"0\"}".getBytes(StandardCharsets.UTF_8);
        ExchangeHttpClient transport = request -> RawResponse.builder()
                .status(201)
                .headers(Map.of("X-Echo", List.of(request.getMethod())))
                .body(responseBody)
                .build();

        // when
        RawResponse response = transport.send(RawRequest.builder()
                .method("POST")
                .uri(URI.create("https://api.example.com/orders"))
                .body("{}".getBytes(StandardCharsets.UTF_8))
                .build());

        // then
        assertEquals(201, response.getStatus());
        assertEquals(List.of("POST"), response.getHeaders().get("X-Echo"));
        assertEquals(responseBody, response.getBody());
    }

    /** 传输实现失败时抛传输异常。 */
    @Test
    void transportImplementationThrowsTransportException() {
        // given
        ExchangeHttpClient transport = request -> {
            throw TransportException.of(new ConnectException("Connection refused"));
        };

        // when
        TransportException exception = assertThrows(TransportException.class,
                () -> transport.send(RawRequest.builder()
                        .method("GET")
                        .uri(URI.create("https://api.example.com/a"))
                        .build()));

        // then
        assertEquals(TransportFailure.CONNECT, exception.getFailure());
    }

    /** 模拟第三方 HTTP 客户端的超时异常：类名含 Timeout，但类型不在自动识别列表里。 */
    private static final class CustomTimeoutException extends RuntimeException {

        private CustomTimeoutException(String message) {
            super(message);
        }
    }
}
