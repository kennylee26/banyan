package cn.kennylee.banyan.thirdparty.retry;

import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 重试设置：两条独立预算与退避参数。
 *
 * <p>普通预算 {@code maxAttempts}（含首次，默认 1）与令牌失效预算 {@code maxAuthRetries}
 * （默认 1）各自独立计数。一次令牌失效失败只消耗令牌失效预算，不消耗普通预算；
 * 总尝试次数上限为两者之和。</p>
 *
 * <p>默认不重试：普通预算为 1。默认可重试类别只有连接失败与读取超时。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class RetrySettings {

    /** 默认设置：不重试。 */
    private static final RetrySettings DEFAULTS = new RetrySettings(
            1, Duration.ofSeconds(1), 1.0, Duration.ofSeconds(30),
            defaultRetryOn(), 1, null);

    /** 普通预算：含首次的次数上限。 */
    private final int maxAttempts;

    /** 初始退避。 */
    private final Duration initialBackoff;

    /** 退避倍数；大于 1 时指数增长。 */
    private final double backoffMultiplier;

    /** 最大退避。 */
    private final Duration maxBackoff;

    /** 可重试的失败类别。 */
    private final Set<FailureCategory> retryOn;

    /** 令牌失效重试上限。 */
    private final int maxAuthRetries;

    /** 更细的判定；为 null 表示只用类别判定。 */
    private final Predicate<Failure> retryIf;

    private RetrySettings(int maxAttempts, Duration initialBackoff, double backoffMultiplier,
                          Duration maxBackoff, Set<FailureCategory> retryOn, int maxAuthRetries,
                          Predicate<Failure> retryIf) {
        this.maxAttempts = maxAttempts;
        this.initialBackoff = initialBackoff;
        this.backoffMultiplier = backoffMultiplier;
        this.maxBackoff = maxBackoff;
        this.retryOn = Collections.unmodifiableSet(new LinkedHashSet<>(retryOn));
        this.maxAuthRetries = maxAuthRetries;
        this.retryIf = retryIf;
    }

    /**
     * 默认设置：不重试，令牌失效预算 1。
     *
     * @return 默认设置
     */
    public static RetrySettings defaults() {
        return DEFAULTS;
    }

    /**
     * 按普通预算构造设置，其余取默认值。
     *
     * @param maxAttempts 普通预算（含首次），正整数
     * @return 重试设置
     */
    public static RetrySettings of(int maxAttempts) {
        return defaults().maxAttempts(maxAttempts);
    }

    /**
     * 按普通预算与初始退避构造设置。
     *
     * @param maxAttempts    普通预算（含首次），正整数
     * @param initialBackoff 初始退避，非空
     * @return 重试设置
     */
    public static RetrySettings of(int maxAttempts, Duration initialBackoff) {
        return of(maxAttempts).initialBackoff(initialBackoff);
    }

    private static Set<FailureCategory> defaultRetryOn() {
        Set<FailureCategory> categories = new LinkedHashSet<>();
        categories.add(FailureCategory.TRANSPORT);
        categories.add(FailureCategory.TIMEOUT);
        return categories;
    }

    /**
     * 设置普通预算。
     *
     * @param maxAttempts 普通预算（含首次），不小于 1
     * @return 新的设置
     */
    public RetrySettings maxAttempts(int maxAttempts) {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("普通预算不能小于 1，当前为 " + maxAttempts);
        }
        return new RetrySettings(maxAttempts, initialBackoff, backoffMultiplier, maxBackoff,
                retryOn, maxAuthRetries, retryIf);
    }

    /**
     * 设置初始退避。
     *
     * @param initialBackoff 初始退避，非空
     * @return 新的设置
     */
    public RetrySettings initialBackoff(Duration initialBackoff) {
        Objects.requireNonNull(initialBackoff, "初始退避不能为空");
        return new RetrySettings(maxAttempts, initialBackoff, backoffMultiplier, maxBackoff,
                retryOn, maxAuthRetries, retryIf);
    }

    /**
     * 设置退避倍数。大于 1 时指数增长。
     *
     * @param backoffMultiplier 退避倍数，不小于 1.0
     * @return 新的设置
     */
    public RetrySettings backoffMultiplier(double backoffMultiplier) {
        if (backoffMultiplier < 1.0) {
            throw new IllegalArgumentException("退避倍数不能小于 1.0，当前为 " + backoffMultiplier);
        }
        return new RetrySettings(maxAttempts, initialBackoff, backoffMultiplier, maxBackoff,
                retryOn, maxAuthRetries, retryIf);
    }

    /**
     * 设置最大退避。
     *
     * @param maxBackoff 最大退避，非空
     * @return 新的设置
     */
    public RetrySettings maxBackoff(Duration maxBackoff) {
        Objects.requireNonNull(maxBackoff, "最大退避不能为空");
        return new RetrySettings(maxAttempts, initialBackoff, backoffMultiplier, maxBackoff,
                retryOn, maxAuthRetries, retryIf);
    }

    /**
     * 设置可重试的失败类别。
     *
     * @param retryOn 可重试类别，非空
     * @return 新的设置
     */
    public RetrySettings retryOn(Set<FailureCategory> retryOn) {
        Objects.requireNonNull(retryOn, "可重试类别不能为空");
        return new RetrySettings(maxAttempts, initialBackoff, backoffMultiplier, maxBackoff,
                retryOn, maxAuthRetries, retryIf);
    }

    /**
     * 设置令牌失效重试上限。设为 0 表示令牌失效不重试。
     *
     * @param maxAuthRetries 令牌失效重试上限，不小于 0
     * @return 新的设置
     */
    public RetrySettings maxAuthRetries(int maxAuthRetries) {
        if (maxAuthRetries < 0) {
            throw new IllegalArgumentException("令牌失效重试上限不能小于 0，当前为 " + maxAuthRetries);
        }
        return new RetrySettings(maxAttempts, initialBackoff, backoffMultiplier, maxBackoff,
                retryOn, maxAuthRetries, retryIf);
    }

    /**
     * 设置更细的判定函数。与类别判定同时满足时才重试。
     *
     * @param retryIf 判定函数；为 null 表示只用类别判定
     * @return 新的设置
     */
    public RetrySettings retryIf(
            Predicate<Failure> retryIf) {
        return new RetrySettings(maxAttempts, initialBackoff, backoffMultiplier, maxBackoff,
                retryOn, maxAuthRetries, retryIf);
    }

    /**
     * 获取普通预算（含首次）。
     *
     * @return 普通预算
     */
    public int getMaxAttempts() {
        return maxAttempts;
    }

    /**
     * 获取初始退避。
     *
     * @return 初始退避
     */
    public Duration getInitialBackoff() {
        return initialBackoff;
    }

    /**
     * 获取退避倍数。
     *
     * @return 退避倍数
     */
    public double getBackoffMultiplier() {
        return backoffMultiplier;
    }

    /**
     * 获取最大退避。
     *
     * @return 最大退避
     */
    public Duration getMaxBackoff() {
        return maxBackoff;
    }

    /**
     * 获取可重试的失败类别。返回的集合不可修改。
     *
     * @return 可重试类别
     */
    public Set<FailureCategory> getRetryOn() {
        return retryOn;
    }

    /**
     * 获取令牌失效重试上限。
     *
     * @return 令牌失效重试上限
     */
    public int getMaxAuthRetries() {
        return maxAuthRetries;
    }

    /**
     * 获取更细的判定函数。
     *
     * @return 判定函数；未设置时为 null
     */
    public Predicate<Failure> getRetryIf() {
        return retryIf;
    }

    /**
     * 计算第 n 次重试前的等待时间：初始退避 × 倍数^(n-1)，不超过最大退避。
     *
     * @param retryNumber 重试序号，从 1 开始
     * @return 等待时间
     */
    public Duration backoffFor(int retryNumber) {
        if (retryNumber < 1) {
            return Duration.ZERO;
        }
        double millis = initialBackoff.toMillis() * Math.pow(backoffMultiplier, retryNumber - 1);
        long capped = (long) Math.min(millis, maxBackoff.toMillis());
        return Duration.ofMillis(Math.max(0L, capped));
    }

    @Override
    public String toString() {
        return "RetrySettings{maxAttempts=" + maxAttempts + ", maxAuthRetries=" + maxAuthRetries
                + ", initialBackoff=" + initialBackoff + ", backoffMultiplier=" + backoffMultiplier
                + ", maxBackoff=" + maxBackoff + ", retryOn=" + retryOn + '}';
    }
}
