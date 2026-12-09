package cn.kennylee.banyan.thirdparty.retry;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 退避计算测试：初始退避、倍数与最大退避。
 *
 * @author kennylee
 * @since 0.1.0
 */
class BackoffTest {

    /** 倍数为 1 时固定退避。 */
    @Test
    void fixedBackoffWhenMultiplierIsOne() {
        // given
        RetrySettings settings = RetrySettings.defaults()
                .initialBackoff(Duration.ofSeconds(1))
                .backoffMultiplier(1.0);

        // when
        assertEquals(Duration.ofSeconds(1), settings.backoffFor(1));
        assertEquals(Duration.ofSeconds(1), settings.backoffFor(2));
        assertEquals(Duration.ofSeconds(1), settings.backoffFor(5));
    }

    /** 倍数大于 1 时指数增长。 */
    @Test
    void exponentialBackoffWhenMultiplierGreaterThanOne() {
        // given
        RetrySettings settings = RetrySettings.defaults()
                .initialBackoff(Duration.ofSeconds(1))
                .backoffMultiplier(2.0)
                .maxBackoff(Duration.ofMinutes(1));

        // when
        assertEquals(Duration.ofSeconds(1), settings.backoffFor(1));
        assertEquals(Duration.ofSeconds(2), settings.backoffFor(2));
        assertEquals(Duration.ofSeconds(4), settings.backoffFor(3));
        assertEquals(Duration.ofSeconds(8), settings.backoffFor(4));
    }

    /** 退避不超过最大退避。 */
    @Test
    void backoffIsCappedByMaxBackoff() {
        // given
        RetrySettings settings = RetrySettings.defaults()
                .initialBackoff(Duration.ofSeconds(1))
                .backoffMultiplier(2.0)
                .maxBackoff(Duration.ofSeconds(3));

        // when
        assertEquals(Duration.ofSeconds(1), settings.backoffFor(1));
        assertEquals(Duration.ofSeconds(2), settings.backoffFor(2));
        assertEquals(Duration.ofSeconds(3), settings.backoffFor(3));
        assertEquals(Duration.ofSeconds(3), settings.backoffFor(10));
    }

    /** 重试序号小于 1 时不等待。 */
    @Test
    void nonPositiveRetryNumberWaitsZero() {
        // given
        RetrySettings settings = RetrySettings.defaults().initialBackoff(Duration.ofSeconds(1));

        // when
        assertEquals(Duration.ZERO, settings.backoffFor(0));
        assertEquals(Duration.ZERO, settings.backoffFor(-1));
    }

    /** 默认初始退避为 1 秒，倍数为 1。 */
    @Test
    void defaultsAreOneSecondFixed() {
        // given
        RetrySettings settings = RetrySettings.defaults();

        // when
        assertEquals(Duration.ofSeconds(1), settings.getInitialBackoff());
        assertEquals(1.0, settings.getBackoffMultiplier());
    }

    /** 倍数不能小于 1。 */
    @Test
    void multiplierMustNotBeBelowOne() {
        // when
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> RetrySettings.defaults().backoffMultiplier(0.5));
    }

    /** 初始退避与最大退避为必填。 */
    @Test
    void backoffDurationsAreRequired() {
        // when
        org.junit.jupiter.api.Assertions.assertThrows(NullPointerException.class,
                () -> RetrySettings.defaults().initialBackoff(null));
        org.junit.jupiter.api.Assertions.assertThrows(NullPointerException.class,
                () -> RetrySettings.defaults().maxBackoff(null));
    }

    /** 默认策略按建议的等待时间等待。 */
    @Test
    void defaultStrategyWaitsBySuggestedBackoff() throws Exception {
        // given
        List<Duration> waits = new ArrayList<>();
        SimpleRetryStrategy<String> strategy = new SimpleRetryStrategy<String>(waits::add);

        RetryOperation<String> operation = new RetryOperation<>() {
            private int attempts;

            @Override
            public String attempt() {
                attempts++;
                if (attempts < 3) {
                    throw new IllegalStateException("第 " + attempts + " 次失败");
                }
                return "ok";
            }

            @Override
            public RetryDecision decide(Throwable failure, int attemptNumber) {
                return attemptNumber < 3
                        ? RetryDecision.retry(false, Duration.ofMillis(100L * attemptNumber), "测试")
                        : RetryDecision.stop();
            }

            @Override
            public void beforeRetry(Throwable failure, int attemptNumber) {
                // 无副作用
            }

            @Override
            public RetrySettings settings() {
                return RetrySettings.defaults();
            }

            @Override
            public int hardLimit() {
                return 10;
            }
        };

        // when
        String result = strategy.execute(operation);

        // then
        assertEquals("ok", result);
        assertEquals(List.of(Duration.ofMillis(100), Duration.ofMillis(200)), waits);
    }

    /** 默认策略在判定不重试时原样抛出失败。 */
    @Test
    void defaultStrategyRethrowsWhenNotRetryable() {
        // given
        SimpleRetryStrategy<String> strategy = new SimpleRetryStrategy<String>(duration -> {
        });
        IllegalStateException failure = new IllegalStateException("boom");

        RetryOperation<String> operation = new RetryOperation<>() {
            @Override
            public String attempt() {
                throw failure;
            }

            @Override
            public RetryDecision decide(Throwable f, int attemptNumber) {
                return RetryDecision.stop();
            }

            @Override
            public void beforeRetry(Throwable f, int attemptNumber) {
                // 不应被调用
            }

            @Override
            public RetrySettings settings() {
                return RetrySettings.defaults();
            }

            @Override
            public int hardLimit() {
                return 5;
            }
        };

        // when
        IllegalStateException thrown = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class, () -> strategy.execute(operation));

        // then
        assertEquals(failure, thrown);
    }

    /** 默认策略在重试前调用副作用入口。 */
    @Test
    void defaultStrategyCallsBeforeRetryHook() throws Exception {
        // given
        List<Integer> beforeRetryCalls = new ArrayList<>();
        SimpleRetryStrategy<String> strategy = new SimpleRetryStrategy<String>(duration -> {
        });

        RetryOperation<String> operation = new RetryOperation<>() {
            private int attempts;

            @Override
            public String attempt() {
                attempts++;
                if (attempts < 2) {
                    throw new IllegalStateException("失败");
                }
                return "ok";
            }

            @Override
            public RetryDecision decide(Throwable failure, int attemptNumber) {
                return RetryDecision.retry(true, Duration.ZERO, "测试");
            }

            @Override
            public void beforeRetry(Throwable failure, int attemptNumber) {
                beforeRetryCalls.add(attemptNumber);
            }

            @Override
            public RetrySettings settings() {
                return RetrySettings.defaults();
            }

            @Override
            public int hardLimit() {
                return 5;
            }
        };

        // when
        strategy.execute(operation);

        // then
        assertEquals(List.of(1), beforeRetryCalls);
    }

    /** 硬上限对失控策略生效。 */
    @Test
    void hardLimitStopsRunawayStrategy() {
        // given
        SimpleRetryStrategy<String> strategy = new SimpleRetryStrategy<String>(duration -> {
        });

        RetryOperation<String> operation = new RetryOperation<>() {
            @Override
            public String attempt() {
                throw new IllegalStateException("一直失败");
            }

            @Override
            public RetryDecision decide(Throwable failure, int attemptNumber) {
                return RetryDecision.retry(false, Duration.ZERO, "无条件重试");
            }

            @Override
            public void beforeRetry(Throwable failure, int attemptNumber) {
                // 无副作用
            }

            @Override
            public RetrySettings settings() {
                return RetrySettings.defaults();
            }

            @Override
            public int hardLimit() {
                return 3;
            }
        };

        // when
        SimpleRetryStrategy.RetryLimitExceededException thrown =
                org.junit.jupiter.api.Assertions.assertThrows(
                        SimpleRetryStrategy.RetryLimitExceededException.class,
                        () -> strategy.execute(operation));

        // then
        assertEquals(3, thrown.getHardLimit());
        assertTrue(thrown.getAttempts() > 3);
    }
}
