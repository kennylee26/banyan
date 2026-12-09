package cn.kennylee.banyan.thirdparty.support;

import cn.kennylee.banyan.thirdparty.transport.RawRequest;
import cn.kennylee.banyan.thirdparty.transport.RawResponse;
import cn.kennylee.banyan.thirdparty.transport.TransportException;
import cn.kennylee.banyan.thirdparty.transport.TransportFailure;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 脚本化传输替身测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ScriptedTransportTest {

    /** 按调用序号返回预设响应。 */
    @Test
    void respondsInScriptedOrder() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(200, Map.of("X-Step", List.of("1")), "{\"code\":\"0\"}")
                .respond(500, Map.of("X-Step", List.of("2")), "boom");

        // when
        RawResponse first = transport.send(get("https://api.example.com/a"));
        RawResponse second = transport.send(get("https://api.example.com/b"));

        // then
        assertEquals(200, first.getStatus());
        assertEquals(List.of("1"), first.getHeaders().get("X-Step"));
        assertEquals("{\"code\":\"0\"}", new String(first.getBody(), StandardCharsets.UTF_8));
        assertEquals(500, second.getStatus());
        assertEquals(List.of("2"), second.getHeaders().get("X-Step"));
    }

    /** 记录收到的待发请求。 */
    @Test
    void recordsReceivedRequests() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{}")
                .respondOk("{}");

        // when
        transport.send(get("https://api.example.com/a"));
        transport.send(get("https://api.example.com/b"));

        // then
        assertEquals(2, transport.callCount());
        assertEquals(URI.create("https://api.example.com/a"), transport.request(0).getUri());
        assertEquals(URI.create("https://api.example.com/b"), transport.request(1).getUri());
        assertEquals(2, transport.requests().size());
    }

    /** 预设异常按原类型抛出。 */
    @Test
    void throwsScriptedFailure() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new ConnectException("Connection refused"));

        // when
        TransportException exception = assertThrows(TransportException.class,
                () -> transport.send(get("https://api.example.com/a")));

        // then
        assertEquals(TransportFailure.CONNECT, exception.getFailure());
        assertTrue(exception.getCause() instanceof ConnectException);
    }

    /** 预设的传输异常原样抛出。 */
    @Test
    void rethrowsScriptedTransportException() {
        // given
        TransportException scripted = TransportException.of(new IOException("custom"));
        ScriptedTransport transport = new ScriptedTransport().failWith(scripted);

        // when
        TransportException thrown = assertThrows(TransportException.class,
                () -> transport.send(get("https://api.example.com/a")));

        // then
        assertSame(scripted, thrown);
    }

    /** 脚本用尽时报错，提示第几次调用缺应答。 */
    @Test
    void exhaustedScriptFailsLoudly() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{}");

        transport.send(get("https://api.example.com/a"));

        // when
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> transport.send(get("https://api.example.com/b")));

        // then
        assertTrue(exception.getMessage().contains("第 2 次"));
    }

    /** 返回标记为未保留响应体的响应。 */
    @Test
    void respondsWithoutBody() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondWithoutBody(204);

        // when
        RawResponse response = transport.send(get("https://api.example.com/a"));

        // then
        assertEquals(204, response.getStatus());
        assertTrue(response.isBodyOmitted());
        assertNull(response.getBody());
    }

    /** 返回二进制响应体。 */
    @Test
    void respondsWithBytes() {
        // given
        byte[] bytes = new byte[]{1, 2, 3};
        ScriptedTransport transport = new ScriptedTransport().respondBytes(200, bytes);

        // when
        assertSame(bytes, transport.send(get("https://api.example.com/a")).getBody());
    }

    /** 调用前钩子可记录待发请求。 */
    @Test
    void beforeSendHookSeesRequest() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{}");
        RawRequest[] seen = new RawRequest[1];
        transport.beforeSend(request -> seen[0] = request);

        RawRequest sent = get("https://api.example.com/a");

        // when
        transport.send(sent);

        // then
        assertSame(sent, seen[0]);
    }

    /** 整理头为单值映射。 */
    @Test
    void firstHeadersCollectsSingleValues() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{}");
        transport.send(RawRequest.builder()
                .method("POST")
                .uri(URI.create("https://api.example.com/a"))
                .headers(Map.of("Content-Type", List.of("application/json")))
                .build());

        // when
        assertEquals(Map.of("Content-Type", "application/json"), transport.firstHeaders(0));
    }

    private static RawRequest get(String url) {
        return RawRequest.builder().method("GET").uri(URI.create(url)).build();
    }
}
