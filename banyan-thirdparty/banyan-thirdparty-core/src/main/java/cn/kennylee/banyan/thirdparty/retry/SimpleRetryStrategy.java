package cn.kennylee.banyan.thirdparty.retry;

/**
 * 默认重试策略：手写循环，不依赖任何第三方重试库。
 *
 * <p>失败后判定是否重试 → 调用重试前的副作用 → 按建议等待 → 再次尝试。
 * 调用流程侧的硬上限兜底，防止无限重试。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class SimpleRetryStrategy<T> implements RetryStrategy<T> {

    /** 等待的执行器，便于测试替换。 */
    private final Sleeper sleeper;

    /**
     * 构造默认策略，实际等待。
     */
    public SimpleRetryStrategy() {
        this(duration -> {
            try {
                Thread.sleep(Math.max(0L, duration.toMillis()));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("重试等待被中断", e);
            }
        });
    }

    /**
     * 构造默认策略，使用给定的等待方式。
     *
     * @param sleeper 等待方式，非空
     */
    public SimpleRetryStrategy(Sleeper sleeper) {
        this.sleeper = sleeper;
    }

    @Override
    public T execute(RetryOperation<T> operation) throws Exception {
        int attemptNumber = 0;
        while (true) {
            attemptNumber++;
            if (attemptNumber > operation.hardLimit()) {
                throw new RetryLimitExceededException(operation.hardLimit(), attemptNumber);
            }
            try {
                return operation.attempt();
            } catch (Exception failure) {
                RetryDecision decision = operation.decide(failure, attemptNumber);
                if (!decision.isRetry()) {
                    throw failure;
                }
                operation.beforeRetry(failure, attemptNumber);
                sleeper.sleep(decision.getSuggestedBackoff());
            }
        }
    }

    /**
     * 等待方式。
     */
    @FunctionalInterface
    /**
     * 嵌套类型 Sleeper。
     *
     * @author kennylee
     * @since 0.1.0
     */
    public interface Sleeper {

        /**
         * 等待一段时间。
         *
         * @param duration 等待时长
         */
        void sleep(java.time.Duration duration);
    }

    /**
     * 尝试次数超过硬上限。
     * @author kennylee
     * @since 0.1.0
     */
    public static final class RetryLimitExceededException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        /** 硬上限。 */
        private final int hardLimit;

        /** 实际尝试次数。 */
        private final int attempts;

        /**
         * 构造异常。
         *
         * @param hardLimit 硬上限
         * @param attempts  实际尝试次数
         */
        public RetryLimitExceededException(int hardLimit, int attempts) {
            super("尝试次数超过硬上限: 上限=" + hardLimit + ", 实际=" + attempts);
            this.hardLimit = hardLimit;
            this.attempts = attempts;
        }

        /**
         * 获取硬上限。
         *
         * @return 硬上限
         */
        public int getHardLimit() {
            return hardLimit;
        }

        /**
         * 获取实际尝试次数。
         *
         * @return 实际尝试次数
         */
        public int getAttempts() {
            return attempts;
        }
    }
}
