package cn.kennylee.banyan.thirdparty.retry;

import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;

import java.time.Duration;
import java.util.function.Predicate;

/**
 * 默认重试判定：两条独立预算，按失败类别决定是否重试。
 *
 * <p>令牌失效只消耗令牌失效预算，不消耗普通预算；业务类失败默认不重试。
 * 自定义策略直接复用本类的判定即可。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class RetryDecisions {

    private RetryDecisions() {
    }

    /**
     * 按默认规则判定是否重试。
     *
     * @param failure       本次失败
     * @param attemptNumber 已尝试次数，从 1 开始
     * @param authRetries   已发生的令牌失效重试次数
     * @param settings      重试设置
     * @return 重试判定
     */
    public static RetryDecision decide(Throwable failure, int attemptNumber, int authRetries,
                                       RetrySettings settings) {
        if (!(failure instanceof ThirdPartyException exception)) {
            return RetryDecision.stop();
        }
        if (!exception.isRetryable()) {
            return RetryDecision.stop();
        }
        Failure cause = exception.getFailure();
        FailureCategory category = cause.getCategory();

        // 令牌失效：独立预算，重试前失效旧令牌
        if (category == FailureCategory.AUTH) {
            if (authRetries < settings.getMaxAuthRetries()) {
                return RetryDecision.retry(true, backoff(settings, authRetries + 1), "令牌失效");
            }
            return RetryDecision.stop();
        }

        // 普通预算：按类别与更细的判定
        if (attemptNumber >= settings.getMaxAttempts()) {
            return RetryDecision.stop();
        }
        if (!settings.getRetryOn().contains(category)) {
            return RetryDecision.stop();
        }
        Predicate<Failure> retryIf = settings.getRetryIf();
        if (retryIf != null && !retryIf.test(cause)) {
            return RetryDecision.stop();
        }
        return RetryDecision.retry(false, backoff(settings, attemptNumber), category.name());
    }

    private static Duration backoff(RetrySettings settings, int retryNumber) {
        return settings.backoffFor(retryNumber);
    }
}
