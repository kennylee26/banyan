package cn.kennylee.banyan.thirdparty.retry;

import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpTimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 重试默认行为测试：默认不重试，默认可重试类别只有连接失败与读取超时。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RetryDefaultsTest {

    /** 默认不重试：普通预算为 1。 */
    @Test
    void defaultsDoNotRetry() {
        // when
        assertEquals(1, RetrySettings.defaults().getMaxAttempts());
        assertEquals(1, RetrySettings.defaults().getMaxAuthRetries());
    }

    /** 默认可重试类别只有连接失败与读取超时。 */
    @Test
    void defaultRetryOnIsTransportAndTimeoutOnly() {
        // given
        RetrySettings settings = RetrySettings.defaults();

        // when
        assertEquals(2, settings.getRetryOn().size());
        assertTrue(settings.getRetryOn().contains(FailureCategory.TRANSPORT));
        assertTrue(settings.getRetryOn().contains(FailureCategory.TIMEOUT));
    }

    /** 连接失败在默认可重试类别里：预算大于 1 时可重试。 */
    @Test
    void transportFailureIsRetryableByDefault() {
        // given
        ThirdPartyException failure = retryable(Failure.of(FailureCategory.TRANSPORT));
        // 默认可重试类别要配合预算 > 1 才有意义；默认预算 1 时本来就不重试
        RetrySettings withBudget = RetrySettings.defaults().maxAttempts(2);

        // when
        assertTrue(RetryDecisions.decide(failure, 1, 0, withBudget).isRetry());
    }

    /** 读取超时在默认可重试类别里：预算大于 1 时可重试。 */
    @Test
    void timeoutIsRetryableByDefault() {
        // given
        ThirdPartyException failure = retryable(Failure.of(FailureCategory.TIMEOUT));
        RetrySettings withBudget = RetrySettings.defaults().maxAttempts(2);

        // when
        assertTrue(RetryDecisions.decide(failure, 1, 0, withBudget).isRetry());
    }

    /** HTTP 状态码异常默认不重试。 */
    @Test
    void httpStatusIsNotRetryableByDefault() {
        // given
        ThirdPartyException failure = retryable(Failure.of(FailureCategory.HTTP_STATUS));
        // 预算给足 2 次仍不重试，说明是类别被排除而非预算用尽
        RetrySettings withBudget = RetrySettings.defaults().maxAttempts(2);

        // when
        assertFalse(RetryDecisions.decide(failure, 1, 0, withBudget).isRetry());
    }

    /** 响应无法解析默认不重试。 */
    @Test
    void unparseableIsNotRetryableByDefault() {
        // given
        ThirdPartyException failure = retryable(Failure.of(FailureCategory.UNPARSEABLE));
        // 预算给足 2 次仍不重试，说明是类别被排除而非预算用尽
        RetrySettings withBudget = RetrySettings.defaults().maxAttempts(2);

        // when
        assertFalse(RetryDecisions.decide(failure, 1, 0, withBudget).isRetry());
    }

    /** 业务失败默认不重试。 */
    @Test
    void businessFailureIsNotRetryableByDefault() {
        // given
        ThirdPartyException failure = retryable(Failure.of(FailureCategory.BUSINESS));
        // 预算给足 2 次仍不重试，说明是类别被排除而非预算用尽
        RetrySettings withBudget = RetrySettings.defaults().maxAttempts(2);

        // when
        assertFalse(RetryDecisions.decide(failure, 1, 0, withBudget).isRetry());
    }

    /** 限流默认不重试。 */
    @Test
    void rateLimitedIsNotRetryableByDefault() {
        // given
        ThirdPartyException failure = retryable(Failure.of(FailureCategory.RATE_LIMITED));
        // 预算给足 2 次仍不重试，说明是类别被排除而非预算用尽
        RetrySettings withBudget = RetrySettings.defaults().maxAttempts(2);

        // when
        assertFalse(RetryDecisions.decide(failure, 1, 0, withBudget).isRetry());
    }

    /** 鉴权失效走令牌失效预算：预算为 0 时不重试。 */
    @Test
    void authFailureUsesOwnBudget() {
        // given
        ThirdPartyException failure = retryable(Failure.of(FailureCategory.AUTH));

        // when
        // 默认令牌失效预算 1：可重试，且要求先失效令牌
        RetryDecision withBudget = RetryDecisions.decide(failure, 1, 0, RetrySettings.defaults());

        // then
        assertTrue(withBudget.isRetry());
        assertTrue(withBudget.isEvictToken());

        // 预算为 0：不重试
        RetrySettings noAuthRetry = RetrySettings.defaults().maxAuthRetries(0);
        assertFalse(RetryDecisions.decide(failure, 1, 0, noAuthRetry).isRetry());
    }

    /** 鉴权失效不消耗普通预算：普通预算用尽后仍可凭令牌失效预算重试。 */
    @Test
    void authFailureDoesNotConsumeNormalBudget() {
        // given
        ThirdPartyException failure = retryable(Failure.of(FailureCategory.AUTH));
        RetrySettings settings = RetrySettings.defaults().maxAttempts(1);

        // when
        // 普通预算 1 已用尽（第 1 次），但令牌失效预算未用尽
        assertTrue(RetryDecisions.decide(failure, 1, 0, settings).isRetry());
    }

    /** 显式把某类别加入可重试类别后生效。 */
    @Test
    void explicitRetryOnTakesEffect() {
        // given
        ThirdPartyException failure = retryable(Failure.of(FailureCategory.HTTP_STATUS));
        RetrySettings settings = RetrySettings.defaults()
                .maxAttempts(2)
                .retryOn(java.util.Set.of(FailureCategory.HTTP_STATUS));

        // when
        assertTrue(RetryDecisions.decide(failure, 1, 0, settings).isRetry());
    }

    /** 更细的判定函数生效：不满足时不重试。 */
    @Test
    void retryIfPredicateTakesEffect() {
        // given
        ThirdPartyException failure = retryable(Failure.of(FailureCategory.TIMEOUT, "504", "网关超时"));

        // when
        RetrySettings settings = RetrySettings.defaults()
                .maxAttempts(2)
                .retryIf(f -> "504".equals(f.getVendorCode()));

        // then
        assertTrue(RetryDecisions.decide(failure, 1, 0, settings).isRetry());

        RetrySettings rejecting = RetrySettings.defaults()
                .maxAttempts(2)
                .retryIf(f -> false);
        assertFalse(RetryDecisions.decide(failure, 1, 0, rejecting).isRetry());
    }

    /** 普通预算用尽后不重试。 */
    @Test
    void normalBudgetExhaustedStopsRetry() {
        // given
        ThirdPartyException failure = retryable(Failure.of(FailureCategory.TIMEOUT));
        RetrySettings settings = RetrySettings.defaults().maxAttempts(2);

        // when
        assertTrue(RetryDecisions.decide(failure, 1, 0, settings).isRetry());
        assertFalse(RetryDecisions.decide(failure, 2, 0, settings).isRetry());
    }

    /** 不可重试的失败一律不重试。 */
    @Test
    void nonRetryableFailureStopsRetry() {
        // given
        ThirdPartyException failure = ThirdPartyException.ofServer("mixue",
                Failure.of(FailureCategory.TIMEOUT), new HttpTimeoutException("timeout"));
        RetrySettings settings = RetrySettings.defaults().maxAttempts(3);

        // when
        assertFalse(RetryDecisions.decide(failure, 1, 0, settings).isRetry());
    }

    /** 非第三方异常不重试。 */
    @Test
    void nonThirdPartyExceptionStopsRetry() {
        // when
        assertFalse(RetryDecisions.decide(new IOException("io"), 1, 0,
                RetrySettings.defaults().maxAttempts(3)).isRetry());
        assertFalse(RetryDecisions.decide(new ConnectException("refused"), 1, 0,
                RetrySettings.defaults().maxAttempts(3)).isRetry());
    }

    /** 普通预算不能小于 1。 */
    @Test
    void maxAttemptsMustBeAtLeastOne() {
        // when
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> RetrySettings.defaults().maxAttempts(0));
    }

    /** 令牌失效预算不能为负。 */
    @Test
    void maxAuthRetriesMustNotBeNegative() {
        // when
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> RetrySettings.defaults().maxAuthRetries(-1));
    }

    /** 可重试类别集合不可修改。 */
    @Test
    void retryOnIsUnmodifiable() {
        // given
        RetrySettings settings = RetrySettings.defaults();

        // when
        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class,
                () -> settings.getRetryOn().add(FailureCategory.BUSINESS));
    }

    private static ThirdPartyException retryable(Failure failure) {
        return ThirdPartyException.ofServer("mixue", failure, null).asRetryable();
    }
}
