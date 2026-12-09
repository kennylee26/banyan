package cn.kennylee.banyan.thirdparty.retry;

import cn.kennylee.banyan.thirdparty.client.ThirdPartyClient;
import cn.kennylee.banyan.thirdparty.exchange.ExchangeResult;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;
import cn.kennylee.banyan.thirdparty.support.ScriptedTransport;
import cn.kennylee.banyan.thirdparty.support.TestClients;
import org.junit.jupiter.api.Test;

import java.net.http.HttpTimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 两条独立重试预算测试：普通预算与令牌失效预算各自计数。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RetryBudgetTest {

    /** 普通预算 1 + 令牌失效预算 1：令牌失效后还能再试一次，共两次。 */
    @Test
    void authRetryUsesOwnBudgetWhenNormalBudgetIsOne() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = authClient(transport, RetrySettings.defaults().maxAttempts(1));

        // when
        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(2, transport.callCount());
        assertEquals(2, result.getSnapshot().getAttempts());
        assertEquals(1, result.getSnapshot().getAuthRetries());
        assertEquals(1, result.getSnapshot().getMaxAttempts());
    }

    /** 普通预算 2 + 令牌失效预算 1：先令牌失效、再读取超时，共尝试三次。 */
    @Test
    void authThenTimeoutConsumesBothBudgets() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .failWith(new HttpTimeoutException("timeout"))
                .respondOk("{\"code\":\"0\"}");

        // 普通预算含首次：第 2 次超时已用尽预算 2，要再试一次需预算 3
        ThirdPartyClient client = authClient(transport, RetrySettings.defaults().maxAttempts(3));

        // when
        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(3, transport.callCount());
        assertEquals(3, result.getSnapshot().getAttempts());
        assertEquals(1, result.getSnapshot().getAuthRetries());
        assertEquals(3, result.getSnapshot().getMaxAttempts());
    }

    /** 令牌失效预算为 0 时不重试。 */
    @Test
    void zeroAuthBudgetStopsAuthRetry() {
        // given
        ScriptedTransport transport = new ScriptedTransport().respondOk("{\"code\":\"400001\"}");

        ThirdPartyClient client = authClient(transport,
                RetrySettings.defaults().maxAttempts(2).maxAuthRetries(0));

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertEquals(1, transport.callCount());
    }

    /** 令牌失效预算用尽后不再重试。 */
    @Test
    void exhaustedAuthBudgetStopsFurtherAuthRetry() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"400001\"}");

        ThirdPartyClient client = authClient(transport,
                RetrySettings.defaults().maxAttempts(3).maxAuthRetries(1));

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        // 令牌失效预算 1：第二次仍鉴权失效后不再重试，普通预算 3 未用完也不继续
        assertEquals(2, transport.callCount());
    }

    /** 单次调用覆盖重试次数只覆盖普通预算，不覆盖令牌失效预算。 */
    @Test
    void perCallOverrideAffectsNormalBudgetOnly() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");

        // 客户端的令牌失效预算为 0
        ThirdPartyClient client = authClient(transport,
                RetrySettings.defaults().maxAttempts(1).maxAuthRetries(0));

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertEquals(1, transport.callCount());

        // 单次覆盖普通预算为 5，令牌失效预算仍为 0
        ScriptedTransport second = new ScriptedTransport().respondOk("{\"code\":\"400001\"}");
        ThirdPartyClient secondClient = authClient(second,
                RetrySettings.defaults().maxAttempts(1).maxAuthRetries(0));

        assertThrows(ThirdPartyException.class,
                () -> secondClient.execute(HttpRequestSpec.get("/orders").maxAttempts(5), String.class));
        assertEquals(1, second.callCount());
    }

    /** 快照口径分别报实际尝试次数、生效的普通预算、实际令牌失效重试次数。 */
    @Test
    void snapshotReportsThreeNumbersSeparately() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = authClient(transport, RetrySettings.defaults().maxAttempts(3));

        // when
        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(2, result.getSnapshot().getAttempts());
        assertEquals(3, result.getSnapshot().getMaxAttempts());
        assertEquals(1, result.getSnapshot().getAuthRetries());
    }

    /** 尝试记录条数等于实际尝试次数。 */
    @Test
    void attemptRecordsMatchAttemptCount() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .failWith(new HttpTimeoutException("timeout"))
                .respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = authClient(transport, RetrySettings.defaults().maxAttempts(3));

        // when
        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(3, result.getSnapshot().getAttemptRecords().size());
        assertEquals(FailureCategory.AUTH, result.getSnapshot().getAttemptRecords().get(0).getCategory());
        assertEquals(FailureCategory.TIMEOUT, result.getSnapshot().getAttemptRecords().get(1).getCategory());
        assertTrue(result.getSnapshot().getAttemptRecords().get(2).isSuccess());
    }

    /** 失败时的快照同样报三个数。 */
    @Test
    void failedSnapshotReportsThreeNumbers() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"400001\"}");

        ThirdPartyClient client = authClient(transport,
                RetrySettings.defaults().maxAttempts(3).maxAuthRetries(1));

        // when
        ThirdPartyException exception = assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertEquals(2, exception.getSnapshot().getAttempts());
        assertEquals(3, exception.getSnapshot().getMaxAttempts());
        assertEquals(1, exception.getSnapshot().getAuthRetries());
    }

    /**
     * 令牌失效不消耗普通预算：普通预算 3 + 令牌预算 1，「先 AUTH、再两次超时」共四次尝试。
     *
     * <p>若令牌失效错误地消耗了普通预算，第 2 次超时后就会停（只剩 3 次）。</p>
     */
    @Test
    void authRetryDoesNotConsumeNormalBudgetInMixedSequence() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .failWith(new HttpTimeoutException("timeout"))
                .failWith(new HttpTimeoutException("timeout"))
                .respondOk("{\"code\":\"0\"}");

        // 普通预算 3（含首次普通尝试）+ 令牌失效预算 1
        ThirdPartyClient client = authClient(transport,
                RetrySettings.defaults().maxAttempts(3).maxAuthRetries(1));

        // when
        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        // 第 1 次 AUTH（令牌预算）→ 第 2、3 次超时（普通预算）→ 第 4 次成功
        assertEquals(4, transport.callCount());
        assertEquals(4, result.getSnapshot().getAttempts());
        assertEquals(1, result.getSnapshot().getAuthRetries());
        assertEquals(3, result.getSnapshot().getMaxAttempts());
    }

    /** 普通预算含首次：预算 2 时，两次普通失败后不再重试（令牌预算未用也不触发）。 */
    @Test
    void normalBudgetCountsFirstAttempt() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .failWith(new HttpTimeoutException("timeout"))
                .failWith(new HttpTimeoutException("timeout"));

        ThirdPartyClient client = authClient(transport,
                RetrySettings.defaults().maxAttempts(2).maxAuthRetries(1));

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        // 第 1 次 AUTH（令牌预算）+ 2 次普通尝试 = 3 次
        assertEquals(3, transport.callCount());
    }

    /** 两次令牌失效消耗两次令牌预算，普通预算一次都不用。 */
    @Test
    void twoAuthRetriesConsumeOnlyAuthBudget() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"400001\"}")
                .respondOk("{\"code\":\"0\"}");

        ThirdPartyClient client = authClient(transport,
                RetrySettings.defaults().maxAttempts(1).maxAuthRetries(2));

        // when
        ExchangeResult<String> result = client.execute(HttpRequestSpec.get("/orders"), String.class);

        // then
        assertEquals(3, transport.callCount());
        assertEquals(2, result.getSnapshot().getAuthRetries());
    }

    /** 普通预算用尽后不重试，令牌失效预算未用也不触发。 */
    @Test
    void normalBudgetExhaustedWithoutAuthFailure() {
        // given
        ScriptedTransport transport = new ScriptedTransport()
                .failWith(new HttpTimeoutException("timeout"))
                .failWith(new HttpTimeoutException("timeout"));

        ThirdPartyClient client = TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .retry(RetrySettings.defaults().maxAttempts(2))
                .build();

        // when
        assertThrows(ThirdPartyException.class,
                () -> client.execute(HttpRequestSpec.get("/orders"), String.class));

        // then
        assertEquals(2, transport.callCount());
    }

    private static ThirdPartyClient authClient(ScriptedTransport transport, RetrySettings settings) {
        return TestClients.builder("mixue")
                .baseUrl("https://api.example.com")
                .transport(transport)
                .tokenSupplier(() -> "token", () -> {
                })
                .authApplier((request, token) -> request.header("token", token))
                .errorClassifier(response -> "400001".equals(response.json().path("code").asText())
                        ? Failure.of(FailureCategory.AUTH, "400001", "令牌失效") : null)
                .successWhen(response -> "0".equals(response.json().path("code").asText()))
                .retry(settings)
                .build();
    }
}
