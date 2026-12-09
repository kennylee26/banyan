package cn.kennylee.banyan.thirdparty.client;

import cn.kennylee.banyan.thirdparty.exchange.ExchangeResult;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.exchange.MutableRequest;
import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyBusinessException;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyServerException;
import cn.kennylee.banyan.thirdparty.json.JsonNode;
import cn.kennylee.banyan.thirdparty.json.TypeReference;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import cn.kennylee.banyan.thirdparty.transport.RawRequest;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 调用流程正常路径测试：组装、鉴权、签名、发送、判定、解码、产出。
 *
 * @author kennylee
 * @since 0.1.0
 */
class PipelineTest {

    /** 相对路径与基础地址拼接。 */
    @Test
    void relativePathJoinsBaseUrl() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();
        client.execute(HttpRequestSpec.get("/orders/1"), String.class);

        assertEquals("https://api.example.com/orders/1",
                transport.request(0).getUri().toString());
    }

    /** 绝对地址忽略基础地址。 */
    @Test
    void absolutePathIgnoresBaseUrl() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();
        client.execute(HttpRequestSpec.post("https://auth.example.com/token"), String.class);

        assertEquals("https://auth.example.com/token", transport.request(0).getUri().toString());
    }

    /** 鉴权注入：令牌来源的返回值写进请求头。 */
    @Test
    void tokenIsInjectedAsHeader() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token-123", () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .build();
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        assertEquals("token-123", transport.firstHeaders(0).get("token"));
    }

    /** 跳过鉴权的请求不带令牌。 */
    @Test
    void skipAuthDoesNotInjectToken() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");
        AtomicInteger tokenCalls = new AtomicInteger();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> {
                    tokenCalls.incrementAndGet();
                    return "token-123";
                }, () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .build();
        client.execute(HttpRequestSpec.get("/token").skipAuth(), String.class);

        assertNull(transport.firstHeaders(0).get("token"));
        assertEquals(0, tokenCalls.get());
    }

    /** 签名函数可写查询参数。 */
    @Test
    void signerCanWriteQueryParam() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> request.query("sign", "abc"))
                .build();
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        assertTrue(transport.request(0).getUri().toString().contains("sign=abc"));
    }

    /** 签名函数可写请求头。 */
    @Test
    void signerCanWriteHeader() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> request.header("signature", "abc"))
                .build();
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        assertEquals("abc", transport.firstHeaders(0).get("signature"));
    }

    /** 签名函数可整包替换请求体。 */
    @Test
    void signerCanReplaceBody() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> request.replaceBody("{\"data\":\"cipher\"}", "application/json"))
                .build();
        client.execute(HttpRequestSpec.post("/orders").body(Map.of("k", "v")), String.class);

        assertEquals("{\"data\":\"cipher\"}",
                new String(transport.request(0).getBody(), StandardCharsets.UTF_8));
        assertEquals("application/json", transport.firstHeaders(0).get("Content-Type"));
    }

    /** 签名后流程不再改请求：替身收到的请求与签名函数所见一致。 */
    @Test
    void requestIsNotModifiedAfterSigning() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");
        MutableRequest[] seenBySigner = new MutableRequest[1];

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> {
                    seenBySigner[0] = request;
                    request.query("sign", "abc").header("signature", "def");
                })
                .build();
        client.execute(HttpRequestSpec.get("/orders").query("page", 1), String.class);

        assertEquals(seenBySigner[0].queryParams(), Map.of("page", 1, "sign", "abc"));
        assertEquals("def", seenBySigner[0].firstHeader("signature"));
        assertTrue(transport.request(0).getUri().toString().contains("sign=abc"));
        assertEquals("def", transport.firstHeaders(0).get("signature"));
    }

    /** 查询参数编码后上线。 */
    @Test
    void queryParamsAreEncodedOnTheWire() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();
        client.execute(HttpRequestSpec.get("/orders").query("name", "中 文"), String.class);

        assertTrue(transport.request(0).getUri().toString().contains("name=%E4%B8%AD+%E6%96%87"));
    }

    /** null 查询参数不发。 */
    @Test
    void nullQueryParamIsNotSent() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();
        client.execute(HttpRequestSpec.get("/orders").query("a", null).query("b", "1"), String.class);

        String uri = transport.request(0).getUri().toString();
        assertFalse(uri.contains("a="));
        assertTrue(uri.contains("b=1"));
    }

    /** JSON 请求体默认带内容类型。 */
    @Test
    void jsonBodyGetsDefaultContentType() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();
        client.execute(HttpRequestSpec.post("/orders").body(Map.of("k", "v")), String.class);

        assertEquals("application/json;charset=UTF-8", transport.firstHeaders(0).get("Content-Type"));
    }

    /** 默认分类：HTTP 非 2xx 为服务器类。 */
    @Test
    void non2xxIsServerSideFailure() {
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        ThirdPartyServerException exception = assertThrows(ThirdPartyServerException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        assertEquals(FailureCategory.HTTP_STATUS, exception.getFailure().getCategory());
        assertTrue(exception.getFailure().isServerSide());
    }

    /** 默认分类：2xx 且成功判定不通过为业务类。 */
    @Test
    void unsuccessfulBusinessCodeIsBusinessFailure() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"1001\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .build();

        ThirdPartyBusinessException exception = assertThrows(ThirdPartyBusinessException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        assertEquals(FailureCategory.BUSINESS, exception.getFailure().getCategory());
        assertFalse(exception.getFailure().isServerSide());
    }

    /** 未提供成功判定时 2xx 视为成功。 */
    @Test
    void withoutSuccessPredicateTwoHundredIsSuccess() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"1001\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        assertNotNull(client.execute(HttpRequestSpec.get("/orders"), String.class));
    }

    /** 自定义分类函数把业务码映射为鉴权失效。 */
    @Test
    void classifierMapsCodeToAuth() {
        // AUTH 默认重试一次：第一次鉴权失效，第二次仍鉴权失效（脚本给足两次应答）
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"400001\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .build();

        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        assertEquals(FailureCategory.AUTH, exception.getFailure().getCategory());
        assertEquals("400001", exception.getFailure().getVendorCode());
    }

    /** 自定义分类函数把 HTTP 401 映射为鉴权失效。 */
    @Test
    void classifierMapsHttp401ToAuth() {
        ScriptedTransport transport = new ScriptedTransport()
                .respond(401, Map.of(), "unauthorized")
                .respond(401, Map.of(), "unauthorized");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .errorClassifier(response -> response.status() == 401
                        ? Failure.of(FailureCategory.AUTH, "401", "未授权") : null)
                .build();

        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        assertEquals(FailureCategory.AUTH, exception.getFailure().getCategory());
    }

    /** 自定义分类函数映射为限流。 */
    @Test
    void classifierMapsCodeToRateLimited() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"25801\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .errorClassifier(response -> "25801".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.RATE_LIMITED, "25801", "限流") : null)
                .build();

        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        assertEquals(FailureCategory.RATE_LIMITED, exception.getFailure().getCategory());
    }

    /** 自定义分类函数映射为自定义类别与标签。 */
    @Test
    void classifierMapsToCustomTag() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"9001\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .errorClassifier(response -> "9001".equals(response.json().path("code").asText())
                        ? Failure.ofCustom("INSUFFICIENT_BALANCE", "9001", "余额不足") : null)
                .build();

        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        assertEquals(FailureCategory.CUSTOM, exception.getFailure().getCategory());
        assertEquals("INSUFFICIENT_BALANCE", exception.getFailure().getCustomTag());
    }

    /** 自定义分类函数返回空时交回默认判定。 */
    @Test
    void classifierReturningNullFallsBackToDefault() {
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .errorClassifier(response -> null)
                .build();

        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        assertEquals(FailureCategory.HTTP_STATUS, exception.getFailure().getCategory());
    }

    /** 分类函数拿到的原始响应含状态码、响应头、响应体与只读 JSON 树。 */
    @Test
    void classifierSeesRawResponseAndJsonTree() {
        ScriptedTransport transport = new ScriptedTransport()
                .respond(200, Map.of("X-Trace", List.of("t1")), "{\"code\":\"1001\",\"msg\":\"失败\"}");
        String[] seen = new String[3];

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .errorClassifier(response -> {
                    seen[0] = String.valueOf(response.status());
                    seen[1] = response.firstHeader("X-Trace");
                    seen[2] = response.json().path("msg").asText();
                    return Failure.of(FailureCategory.BUSINESS, "1001", "失败");
                })
                .build();

        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        assertEquals("200", seen[0]);
        assertEquals("t1", seen[1]);
        assertEquals("失败", seen[2]);
    }

    /** 响应解包：只取外层对象的 data 字段。 */
    @Test
    void decoderUnwrapsDataField() {
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"0\",\"data\":{\"orderNo\":\"X1\"}}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .responseDecoder((response, shape, codec) -> response.json().path("data"))
                .build();

        ExchangeResult<JsonNode> result = client.execute(HttpRequestSpec.get("/orders"), JsonNode.class);

        assertEquals("X1", result.getData().path("orderNo").asText());
    }

    /** 解包抛异常归类为响应无法解析。 */
    @Test
    void decoderFailureIsUnparseable() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .responseDecoder((response, shape, codec) -> {
                    throw new IllegalStateException("解包失败");
                })
                .build();

        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        assertEquals(FailureCategory.UNPARSEABLE, exception.getFailure().getCategory());
        assertTrue(exception.getFailure().isServerSide());
    }

    /** 指定类型的对象返回。 */
    @Test
    void returnsTypedObject() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"orderNo\":\"X1\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        ExchangeResult<OrderDto> result = client.execute(HttpRequestSpec.get("/orders"), OrderDto.class);

        assertEquals("X1", result.getData().getOrderNo());
    }

    /** 带泛型参数的类型返回。 */
    @Test
    void returnsGenericType() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("[{\"orderNo\":\"X1\"},{\"orderNo\":\"X2\"}]");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        ExchangeResult<List<OrderDto>> result = client.execute(
                HttpRequestSpec.get("/orders"), new TypeReference<List<OrderDto>>() {
                });

        assertEquals(2, result.getData().size());
        assertEquals("X2", result.getData().get(1).getOrderNo());
    }

    /** 原始文本返回。 */
    @Test
    void returnsRawText() {
        ScriptedTransport transport = new ScriptedTransport().respond(200, Map.of(), "plain text");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        ExchangeResult<String> result = client.executeForText(HttpRequestSpec.get("/orders"));

        assertEquals("plain text", result.getData());
    }

    /** 二进制返回。 */
    @Test
    void returnsBytes() {
        byte[] bytes = new byte[]{1, 2, 3};
        ScriptedTransport transport = new ScriptedTransport().respondBytes(200, bytes);

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        ExchangeResult<byte[]> result = client.executeForBytes(HttpRequestSpec.get("/orders"));

        assertEquals(bytes, result.getData());
        assertNull(result.getSnapshot().getResponseBody());
        assertEquals(3, result.getSnapshot().getResponseBodyBytes());
    }

    /** 无返回体的调用。 */
    @Test
    void returnsVoid() {
        ScriptedTransport transport = new ScriptedTransport().respond(204, Map.of(), null);

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        ExchangeResult<Void> result = client.execute(HttpRequestSpec.delete("/orders/1"));

        assertNull(result.getData());
        assertNotNull(result.getSnapshot());
    }

    /** 四种返回形态与无返回体都带快照。 */
    @Test
    void allReturnShapesCarrySnapshot() {
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport()
                        .respondOk("{\"orderNo\":\"X1\"}")
                        .respondOk("[{\"orderNo\":\"X1\"}]")
                        .respond(200, Map.of(), "text")
                        .respondBytes(200, new byte[]{1})
                        .respond(204, Map.of(), null))
                .build();

        assertNotNull(client.execute(HttpRequestSpec.get("/a"), OrderDto.class).getSnapshot());
        assertNotNull(client.execute(HttpRequestSpec.get("/b"),
                new TypeReference<List<OrderDto>>() {
                }).getSnapshot());
        assertNotNull(client.executeForText(HttpRequestSpec.get("/c")).getSnapshot());
        assertNotNull(client.executeForBytes(HttpRequestSpec.get("/d")).getSnapshot());
        assertNotNull(client.execute(HttpRequestSpec.delete("/e")).getSnapshot());
    }

    /** 耗时由流程测量，替身不提供耗时。 */
    @Test
    void durationIsMeasuredByPipeline() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        assertTrue(result.getSnapshot().getDurationMillis() >= 0);
        assertTrue(result.getSnapshot().getTotalDurationMillis() >= 0);
    }

    /** 快照含请求与响应内容。 */
    @Test
    void snapshotCarriesRequestAndResponse() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> request.query("sign", "abc"))
                .build();

        ExchangeResult<String> result = client.execute(
                HttpRequestSpec.post("/orders").body(Map.of("k", "v")), String.class);

        assertEquals("POST", result.getSnapshot().getMethod());
        assertTrue(result.getSnapshot().getUrl().contains("sign=abc"));
        assertNotNull(result.getSnapshot().getRequestBody());
        assertEquals(200, result.getSnapshot().getStatus());
        assertEquals("{\"code\":\"0\"}", result.getSnapshot().getResponseBody());
    }

    /** 客户端名称进入快照。 */
    @Test
    void clientNameEntersSnapshot() {
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(new ScriptedTransport().respondOk("{}"))
                .build();

        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/a"), String.class);

        assertEquals("mixue", result.getSnapshot().getClientName());
        assertEquals("mixue", client.name());
    }

    /** 表单请求体按表单编码发出。 */
    @Test
    void formBodyIsUrlEncoded() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();
        client.execute(HttpRequestSpec.post("/token").form(Map.of("grant_type", "client_credentials")),
                String.class);

        assertEquals("grant_type=client_credentials",
                new String(transport.request(0).getBody(), StandardCharsets.UTF_8));
        assertEquals("application/x-www-form-urlencoded;charset=UTF-8",
                transport.firstHeaders(0).get("Content-Type"));
    }

    /** 原始文本请求体原样发出。 */
    @Test
    void textBodyIsSentVerbatim() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();
        client.execute(HttpRequestSpec.post("/orders").bodyText("<xml/>", "application/xml"),
                String.class);

        assertEquals("<xml/>", new String(transport.request(0).getBody(), StandardCharsets.UTF_8));
        assertEquals("application/xml", transport.firstHeaders(0).get("Content-Type"));
    }

    /** 无请求体的 GET 不带请求体字节。 */
    @Test
    void getWithoutBodySendsNoBody() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        assertNull(transport.request(0).getBody());
    }

    /** 业务侧设置的请求头进入待发请求。 */
    @Test
    void callerHeadersReachTheWire() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();
        client.execute(HttpRequestSpec.get("/orders").header("X-Pressure-Test", "true"), String.class);

        assertEquals("true", transport.firstHeaders(0).get("X-Pressure-Test"));
    }

    /** 读取超时按请求覆盖传给传输层。 */
    @Test
    void readTimeoutOverrideReachesTransport() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();
        client.execute(HttpRequestSpec.get("/orders").timeout(java.time.Duration.ofSeconds(5)),
                String.class);

        assertEquals(java.time.Duration.ofSeconds(5), transport.request(0).getReadTimeout());
    }

    /** 客户端的连接超时与读取超时传给传输层。 */
    @Test
    void clientTimeoutsReachTransport() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .connectTimeout(java.time.Duration.ofSeconds(3))
                .readTimeout(java.time.Duration.ofSeconds(20))
                .build();
        client.execute(HttpRequestSpec.get("/orders"), String.class);

        assertEquals(java.time.Duration.ofSeconds(3), transport.request(0).getConnectTimeout());
        assertEquals(java.time.Duration.ofSeconds(20), transport.request(0).getReadTimeout());
    }

    /** 待发请求的方法进入传输层。 */
    @Test
    void methodReachesTransport() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();
        client.execute(HttpRequestSpec.put("/orders/1").body(Map.of("k", "v")), String.class);

        assertEquals("PUT", transport.request(0).getMethod());
    }

    /** 传输层未保留响应体时跳过解码。 */
    @Test
    void omittedBodySkipsDecoding() {
        ScriptedTransport transport = new ScriptedTransport().respondWithoutBody(200);

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        assertNull(result.getData());
        assertNull(result.getSnapshot().getResponseBody());
    }

    /** 响应无法解析为 JSON 时归类为响应无法解析。 */
    @Test
    void nonJsonResponseForTypedCallIsUnparseable() {
        ScriptedTransport transport = new ScriptedTransport().respond(200, Map.of(), "<html/>");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), OrderDto.class));

        assertEquals(FailureCategory.UNPARSEABLE, exception.getFailure().getCategory());
    }

    /** 待发请求传给传输层时查询串已拼接。 */
    @Test
    void rawRequestUriCarriesQueryString() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();
        client.execute(HttpRequestSpec.get("/orders").query("page", 1).query("size", 20),
                String.class);

        String uri = transport.request(0).getUri().toString();
        assertTrue(uri.contains("page=1"));
        assertTrue(uri.contains("size=20"));
    }

    /** 传输失败归类为连接失败。 */
    @Test
    void transportFailureIsClassified() {
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new java.net.ConnectException("Connection refused"));

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        assertEquals(FailureCategory.TRANSPORT, exception.getFailure().getCategory());
        assertTrue(exception.getFailure().isServerSide());
        assertEquals(0, exception.getSnapshot().getStatus());
    }

    /** 传输读取超时归类为读取超时。 */
    @Test
    void transportTimeoutIsClassified() {
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new java.net.http.HttpTimeoutException("timeout"));

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        assertEquals(FailureCategory.TIMEOUT, exception.getFailure().getCategory());
    }

    /** 异常携带快照。 */
    @Test
    void exceptionCarriesSnapshot() {
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.post("/orders").body(Map.of("k", "v")),
                        String.class));

        assertNotNull(exception.getSnapshot());
        assertEquals(500, exception.getSnapshot().getStatus());
        assertEquals("boom", exception.getSnapshot().getResponseBody());
        assertNotNull(exception.getSnapshot().getRequestBody());
    }

    /** 客户端名称为必填。 */
    @Test
    void clientNameIsRequired() {
        assertThrows(NullPointerException.class,
                () -> ThirdPartyClients.builder(null).baseUrl("https://api.example.com"));
    }

    /** 测试用的响应对象。 */
    public static final class OrderDto {

        private String orderNo;

        public String getOrderNo() {
            return orderNo;
        }

        public void setOrderNo(String orderNo) {
            this.orderNo = orderNo;
        }
    }
}
