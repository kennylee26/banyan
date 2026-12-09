package cn.kennylee.banyan.thirdparty.client;

import cn.kennylee.banyan.thirdparty.exchange.ExchangeResult;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.exchange.MutableRequest;
import cn.kennylee.banyan.thirdparty.exchange.RawResponseView;
import cn.kennylee.banyan.thirdparty.exchange.Shape;
import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;
import cn.kennylee.banyan.thirdparty.json.JsonNode;
import cn.kennylee.banyan.thirdparty.json.TypeReference;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 代入分析暴露的设计缺陷修复验证：接口级覆盖、请求侧信息、可变请求体、解包能力、非 2xx 判成功。
 *
 * @author kennylee
 * @since 0.1.0
 */
class DesignGapFixTest {

    // ===== 缺陷 6：接口级判定 / 分类 / 解包 =====

    /** 接口级成功判定覆盖客户端级。 */
    @Test
    void perCallSuccessWhenOverridesClientLevel() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"400001\"}");

        // 客户端级：code == 0 才成功 → 400001 失败
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/member"), String.class));

        // 接口级覆盖：400001 也算成功（未注册会员是有效业务答案）
        ExchangeResult<String> result = client.execute(
                HttpRequestSpec.get("/member").successWhen(response -> true), String.class);

        // then
        assertEquals("{\"code\":\"400001\"}", result.getData());
    }

    /** 客户端级判定仍对未覆盖的调用生效。 */
    @Test
    void clientLevelSuccessWhenStillAppliesWithoutOverride() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"400001\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));
    }

    /** 接口级错误分类覆盖客户端级。 */
    @Test
    void perCallErrorClassifierOverridesClientLevel() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"9001\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .errorClassifier(response -> Failure.of(FailureCategory.BUSINESS, "9001", "客户端级"))
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders").errorClassifier(
                        response -> Failure.ofCustom("INSUFFICIENT_BALANCE", "9001", "接口级")),
                        String.class));

        // then
        assertEquals(FailureCategory.CUSTOM, exception.getFailure().getCategory());
        assertEquals("INSUFFICIENT_BALANCE", exception.getFailure().getCustomTag());
    }

    /** 接口级解包覆盖客户端级。 */
    @Test
    void perCallResponseDecoderOverridesClientLevel() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"0\",\"data\":{\"orderNo\":\"X1\"}}")
                .respondOk("{\"code\":\"0\",\"data\":{\"orderNo\":\"X2\"}}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .responseDecoder((view, shape, codec) -> view.json().path("data"))
                .build();

        // when
        // 客户端级解包取 data
        ExchangeResult<JsonNode> first = client.execute(
                HttpRequestSpec.get("/a"), JsonNode.class);
        assertEquals("X1", first.getData().path("orderNo").asText());

        // 接口级解包取整包
        ExchangeResult<JsonNode> second = client.execute(
                HttpRequestSpec.get("/b").responseDecoder(
                        (view, shape, codec) -> view.json()), JsonNode.class);
        assertEquals("X2", second.getData().path("data").path("orderNo").asText());
    }

    /** 接口级签名函数覆盖客户端级。 */
    @Test
    void perCallSignerOverridesClientLevel() {
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        // given
        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> request.query("sign", "client-level"))
                .build();

        // when
        client.execute(HttpRequestSpec.get("/orders").requestSigner(
                request -> request.query("sign", "call-level")), String.class);

        // then
        assertTrue(transport.request(0).getUri().toString().contains("sign=call-level"));
        assertFalse(transport.request(0).getUri().toString().contains("sign=client-level"));
    }

    // ===== 缺陷 8：RawResponseView 的请求侧信息与 header 大小写 =====

    /** 分类函数能拿到请求路径与请求方法。 */
    @Test
    void classifierSeesRequestPathAndMethod() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(200, Map.of(), "{\"code\":\"400001\"}");
        String[] seen = new String[2];

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .errorClassifier(response -> {
                    seen[0] = response.path();
                    seen[1] = response.method();
                    return Failure.of(FailureCategory.AUTH, "400001", "令牌失效");
                })
                .retry(cn.kennylee.banyan.thirdparty.retry.RetrySettings.defaults()
                        .maxAuthRetries(0))
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.post("/wuyang-auth/checkToken"), String.class));

        // then
        assertEquals("/wuyang-auth/checkToken", seen[0]);
        assertEquals("POST", seen[1]);
    }

    /** 按路径特判成功（checkToken 的 400001 是有效答案）。 */
    @Test
    void successCanDependOnRequestPath() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .successWhen(response -> "/checkToken".equals(response.path())
                        || "0".equals(response.json().path("code").asText()))
                .build();

        // when
        ExchangeResult<String> result = client.execute(
                HttpRequestSpec.get("/checkToken"), String.class);

        // then
        assertEquals("{\"code\":\"400001\"}", result.getData());
    }

    /** firstHeader 大小写不敏感（默认 JDK 传输返回全小写键）。 */
    @Test
    void firstHeaderIsCaseInsensitive() {
        // given
        RawResponseView view = new RawResponseView("GET", "/a", 200,
                Map.of("content-type", List.of("application/json")), "{}");

        // when
        assertEquals("application/json", view.firstHeader("Content-Type"));
        assertEquals("application/json", view.firstHeader("CONTENT-TYPE"));
        assertEquals(List.of("application/json"), view.headerValues("Content-Type"));
        org.junit.jupiter.api.Assertions.assertNull(view.firstHeader("Absent"));
        assertEquals(List.of(), view.headerValues("Absent"));
    }

    // ===== 缺陷 7：表单参数可变 =====

    /** 签名函数可往表单请求体加参数（万里牛的 _sign 在表单里）。 */
    @Test
    void signerCanAddFormParam() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("hupun")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> {
                    request.formParam("_app", "appKey");
                    request.formParam("_t", "1700000000000");
                    request.formParam("_sign", "md5-value");
                })
                .build();

        // when
        client.execute(HttpRequestSpec.post("/orders")
                .form(Map.of("shopNick", "test")), String.class);

        // then
        String body = new String(transport.request(0).getBody(), StandardCharsets.UTF_8);
        assertTrue(body.contains("_app=appKey"));
        assertTrue(body.contains("_t=1700000000000"));
        assertTrue(body.contains("_sign=md5-value"));
        assertTrue(body.contains("shopNick=test"));
    }

    /** formParams 返回可变视图。 */
    @Test
    void formParamsIsMutableView() {
        // given
        MutableRequest request = HttpRequestSpec.post("/a")
                .form(Map.of("k", "v"))
                .toMutableRequest("https://api.example.com");

        // when
        request.formParams().put("added", "1");

        // then
        assertEquals("1", request.formParams().get("added"));
    }

    /** 非表单形态调 formParams 抛异常。 */
    @Test
    void formParamsOnNonFormThrows() {
        // given
        MutableRequest request = HttpRequestSpec.post("/a")
                .body(Map.of("k", "v"))
                .toMutableRequest("https://api.example.com");

        // when
        assertThrows(IllegalStateException.class, request::formParams);
    }

    // ===== 缺陷 2：JSON 请求体可在签名函数里替换 =====

    /** 签名函数可往 JSON 请求体加字段，保持 JSON 形态（行致的签名参数注入 body）。 */
    @Test
    void signerCanAddJsonField() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = TestClients.builder("xcpayment")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> {
                    request.jsonField("apiUrl", "/openApi/orderPay");
                    request.jsonField("platformId", "p1");
                    request.jsonField("timestamp", 1700000000000L);
                    request.jsonField("sign", "signature-value");
                })
                .build();

        // when
        client.execute(HttpRequestSpec.post("/openApi/orderPay")
                .body(Map.of("orderNo", "X1")), String.class);

        // then
        String body = new String(transport.request(0).getBody(), StandardCharsets.UTF_8);
        assertTrue(body.contains("\"apiUrl\":\"/openApi/orderPay\""));
        assertTrue(body.contains("\"sign\":\"signature-value\""));
        assertTrue(body.contains("\"orderNo\":\"X1\""));
        assertEquals("application/json;charset=UTF-8", transport.firstHeaders(0).get("Content-Type"));
    }

    /** replaceJsonBody 保持 JSON 形态。 */
    @Test
    void replaceJsonBodyKeepsJsonForm() {
        // given
        MutableRequest request = HttpRequestSpec.post("/a")
                .body(Map.of("k", "v"))
                .toMutableRequest("https://api.example.com");

        // when
        request.replaceJsonBody(Map.of("data", "cipher"));

        // then
        assertEquals(cn.kennylee.banyan.thirdparty.exchange.BodyForm.JSON,
                request.bodyForm());
        assertEquals(Map.of("data", "cipher"), request.bodyValue());
    }

    /** 重试时 JSON 请求体不残留上一次的签名字段。 */
    @Test
    void jsonFieldDoesNotLeakAcrossAttempts() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");
        AtomicInteger round = new AtomicInteger();

        ThirdPartyClient client = TestClients.builder("xcpayment")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .requestSigner(request -> request.jsonField("sign", "sig-" + round.incrementAndGet()))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .retry(cn.kennylee.banyan.thirdparty.retry.RetrySettings.defaults()
                        .maxAttempts(1))
                .build();

        // when
        client.execute(HttpRequestSpec.post("/pay").body(Map.of("orderNo", "X1")), String.class);

        // then
        String first = new String(transport.request(0).getBody(), StandardCharsets.UTF_8);
        String second = new String(transport.request(1).getBody(), StandardCharsets.UTF_8);
        assertTrue(first.contains("sig-1"));
        assertTrue(second.contains("sig-2"));
        // 第二次只有一个 sign 字段
        assertEquals(1, countOccurrences(second, "\"sign\""));
    }

    // ===== 缺陷 4：解包函数拿到 codec 与泛型 =====

    /** 解包函数拿到带泛型参数的类型，能解数组。 */
    @Test
    void decoderSeesGenericType() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"0\",\"data\":[{\"orderNo\":\"X1\"},{\"orderNo\":\"X2\"}]}");

        ThirdPartyClient client = TestClients.builder("wyhapp")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .responseDecoder((view, shape, codec) -> {
                    assertNotNull(shape.genericType());
                    assertNotNull(codec);
                    return codec.fromJson(view.json().path("data").toJson(),
                            castTypeReference(shape.genericType()));
                })
                .build();

        // when
        ExchangeResult<List<OrderDto>> result = client.execute(
                HttpRequestSpec.get("/orders"), new TypeReference<List<OrderDto>>() {
                });

        // then
        assertEquals(2, result.getData().size());
        assertEquals("X2", result.getData().get(1).getOrderNo());
    }

    /** 解包函数拿到该客户端生效的 codec。 */
    @Test
    void decoderSeesEffectiveCodec() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"0\",\"data\":{\"orderNo\":\"X1\"}}");
        AtomicInteger codecCalls = new AtomicInteger();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .responseDecoder((view, shape, codec) -> {
                    codecCalls.incrementAndGet();
                    return codec.fromJson(view.json().path("data").toJson(), OrderDto.class);
                })
                .build();

        // when
        ExchangeResult<OrderDto> result = client.execute(
                HttpRequestSpec.get("/orders"), OrderDto.class);

        // then
        assertEquals(1, codecCalls.get());
        assertEquals("X1", result.getData().getOrderNo());
    }

    // ===== 缺陷 5：解包函数对文本 / 二进制 / 无返回体生效 =====

    /** 解包函数对文本形态生效（汇理返回 String 的典型用法）。 */
    @Test
    void decoderAppliesToTextShape() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(200, Map.of(), "{\"data\":\"cipher-text\"}");

        ThirdPartyClient client = TestClients.builder("kst")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .responseDecoder((view, shape, codec) ->
                        "decrypted:" + view.json().path("data").asText())
                .build();

        // when
        ExchangeResult<String> result = client.executeForText(HttpRequestSpec.get("/orders"));

        // then
        // 不再静默返回密文
        assertEquals("decrypted:cipher-text", result.getData());
    }

    /** 解包函数对二进制形态生效。 */
    @Test
    void decoderAppliesToBytesShape() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondBytes(200, "raw".getBytes(StandardCharsets.UTF_8));

        ThirdPartyClient client = TestClients.builder("icbc")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .responseDecoder((view, shape, codec) -> "decoded".getBytes(StandardCharsets.UTF_8))
                .build();

        // when
        ExchangeResult<byte[]> result = client.executeForBytes(HttpRequestSpec.get("/download"));

        // then
        assertEquals("decoded", new String(result.getData(), StandardCharsets.UTF_8));
    }

    /** 解包函数对无返回体形态生效。 */
    @Test
    void decoderAppliesToNoneShape() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(204, Map.of(), null);
        AtomicInteger decoderCalls = new AtomicInteger();

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .responseDecoder((view, shape, codec) -> {
                    decoderCalls.incrementAndGet();
                    return null;
                })
                .build();

        // when
        client.execute(HttpRequestSpec.delete("/orders/1"));

        // then
        assertEquals(1, decoderCalls.get());
    }

    /** 解包函数返回 null 时交给默认解码。 */
    @Test
    void decoderReturningNullFallsBackToDefault() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"orderNo\":\"X1\"}");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .responseDecoder((view, shape, codec) -> null)
                .build();

        // when
        ExchangeResult<OrderDto> result = client.execute(
                HttpRequestSpec.get("/orders"), OrderDto.class);

        // then
        assertEquals("X1", result.getData().getOrderNo());
    }

    // ===== 缺陷 1：非 2xx 可判为成功 =====

    /** OAuth 用 4xx 表达业务错误：显式成功判定返回 true 时豁免状态码。 */
    @Test
    void non2xxCanBeJudgedSuccessful() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(400, Map.of("Content-Type", List.of("application/json")),
                        "{\"error\":\"invalid_grant\",\"error_description\":\"code expired\"}");

        ThirdPartyClient client = TestClients.builder("iam")
                .baseUrl("https://api.example.com")
                .transport(transport)
                // OAuth 的 4xx 是正常业务回调
                .successWhen(response -> response.json().path("error").isMissing()
                        || true)
                .build();

        // when
        ExchangeResult<String> result = client.execute(
                HttpRequestSpec.post("/api/login/oauth/access_token"), String.class);

        // then
        assertTrue(result.getData().contains("invalid_grant"));
    }

    /** 未配置成功判定时非 2xx 仍判失败。 */
    @Test
    void non2xxFailsWithoutExplicitSuccessWhen() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(500, Map.of(), "boom");

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertEquals(FailureCategory.HTTP_STATUS, exception.getFailure().getCategory());
    }

    /** 接口级成功判定也能豁免非 2xx。 */
    @Test
    void perCallSuccessWhenCanExemptNon2xx() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respond(401, Map.of(), "{\"error\":\"invalid_client\"}");

        ThirdPartyClient client = TestClients.builder("iam")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .build();

        // when
        ExchangeResult<String> result = client.execute(
                HttpRequestSpec.post("/token").successWhen(response -> true), String.class);

        // then
        assertTrue(result.getData().contains("invalid_client"));
    }

    /** 显式成功判定返回 false 时非 2xx 仍失败。 */
    @Test
    void explicitSuccessWhenReturningFalseKeepsFailure() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respond(401, Map.of(), "unauthorized");

        ThirdPartyClient client = TestClients.builder("iam")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .successWhen(response -> false)
                .build();

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/userinfo"), String.class));

        // then
        assertEquals(FailureCategory.HTTP_STATUS, exception.getFailure().getCategory());
    }

    @SuppressWarnings("unchecked")
    private static <T> TypeReference<T> castTypeReference(TypeReference<?> type) {
        return (TypeReference<T>) type;
    }

    private static int countOccurrences(String text, String token) {
        int count = 0;
        int index = text.indexOf(token);
        while (index >= 0) {
            count++;
            index = text.indexOf(token, index + token.length());
        }
        return count;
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
