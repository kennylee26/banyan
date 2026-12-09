package cn.kennylee.banyan.thirdparty.retry;

import java.time.Duration;

/**
 * 一次失败后的重试判定。
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class RetryDecision {

    /** 不重试。 */
    private static final RetryDecision STOP = new RetryDecision(false, false, Duration.ZERO, null);

    /** 是否重试。 */
    private final boolean retry;

    /** 重试前是否失效令牌。 */
    private final boolean evictToken;

    /** 建议的等待时间；策略可以忽略。 */
    private final Duration suggestedBackoff;

    /** 判定理由，进日志。 */
    private final String reason;

    private RetryDecision(boolean retry, boolean evictToken, Duration suggestedBackoff, String reason) {
        this.retry = retry;
        this.evictToken = evictToken;
        this.suggestedBackoff = suggestedBackoff;
        this.reason = reason;
    }

    /**
     * 不重试。
     *
     * @return 判定
     */
    public static RetryDecision stop() {
        return STOP;
    }

    /**
     * 重试。
     *
     * @param evictToken        重试前是否失效令牌
     * @param suggestedBackoff  建议的等待时间，非空
     * @param reason            判定理由
     * @return 判定
     */
    public static RetryDecision retry(boolean evictToken, Duration suggestedBackoff, String reason) {
        return new RetryDecision(true, evictToken, suggestedBackoff, reason);
    }

    /**
     * 是否重试。
     *
     * @return true 表示再试一次
     */
    public boolean isRetry() {
        return retry;
    }

    /**
     * 重试前是否失效令牌。
     *
     * @return true 表示先失效旧令牌
     */
    public boolean isEvictToken() {
        return evictToken;
    }

    /**
     * 获取建议的等待时间。
     *
     * @return 等待时间
     */
    public Duration getSuggestedBackoff() {
        return suggestedBackoff;
    }

    /**
     * 获取判定理由。
     *
     * @return 判定理由；不重试时为 null
     */
    public String getReason() {
        return reason;
    }

    @Override
    public String toString() {
        return "RetryDecision{retry=" + retry + ", evictToken=" + evictToken
                + ", backoff=" + suggestedBackoff + ", reason=" + reason + '}';
    }
}
