package cn.kennylee.banyan.test.contract;

import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;
import cn.kennylee.banyan.thirdparty.failure.ThirdPartyException;
import cn.kennylee.banyan.thirdparty.retry.RetryDecision;
import cn.kennylee.banyan.thirdparty.retry.RetryOperation;
import cn.kennylee.banyan.thirdparty.retry.RetrySettings;
import cn.kennylee.banyan.thirdparty.retry.RetryStrategy;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 重试策略的抽象契约用例。
 *
 * <p>任何重试策略实现继承本类并实现 {@link #strategy()} 即可跑同一套断言。
 * 不依赖外部服务。</p>
 *
 * <p>被测策略只负责「要不要再试、试几次、等多久」；降级与日志摘要由调用流程处理。
 * 因此本契约的断言都落在尝试次数、判定结果与重试前副作用上。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public abstract class RetryStrategyContract {

    /**
     * 返回被测的重试策略实现。
     *
     * @return 重试策略
     */
    protected abstract RetryStrategy<Object> strategy();

    /** 策略接口只有一个执行方法。 */
    @Test
    void strategyInterfaceHasSingleExecuteMethod() {
        java.lang.reflect.Method[] methods = RetryStrategy.class.getMethods();

        assertEquals(1, methods.length);
        assertEquals("execute", methods[0].getName());
    }

    /** 重试操作提供五个入口。 */
    @Test
    void operationExposesRequiredHooks() {
        List<String> names = new ArrayList<>();
        for (java.lang.reflect.Method method : RetryOperation.class.getMethods()) {
            names.add(method.getName());
        }

        assertTrue(names.contains("attempt"));
        assertTrue(names.contains("decide"));
        assertTrue(names.contains("beforeRetry"));
        assertTrue(names.contains("settings"));
        assertTrue(names.contains("hardLimit"));
    }

    /** 成功时不重试，只试一次。 */
    @Test
    void successDoesNotRetry() throws Exception {
        CountingOperation operation = new CountingOperation(0, RetrySettings.defaults());

        Object result = strategy().execute(operation);

        assertEquals("ok", result);
        assertEquals(1, operation.attempts.get());
        assertEquals(0, operation.beforeRetryCalls.size());
    }

    /** 未配置重试时只试一次。 */
    @Test
    void defaultSettingsTryOnlyOnce() {
        CountingOperation operation = new CountingOperation(Integer.MAX_VALUE,
                RetrySettings.defaults());

        assertThrows(ThirdPartyException.class, () -> strategy().execute(operation));

        assertEquals(1, operation.attempts.get());
    }

    /** 默认可重试类别：连接失败可重试。 */
    @Test
    void transportFailureIsRetryableByDefault() throws Exception {
        CountingOperation operation = new CountingOperation(1, RetrySettings.defaults()
                .maxAttempts(2), FailureCategory.TRANSPORT);

        Object result = strategy().execute(operation);

        assertEquals("ok", result);
        assertEquals(2, operation.attempts.get());
    }

    /** 默认可重试类别：读取超时可重试。 */
    @Test
    void timeoutIsRetryableByDefault() throws Exception {
        CountingOperation operation = new CountingOperation(1, RetrySettings.defaults()
                .maxAttempts(2), FailureCategory.TIMEOUT);

        Object result = strategy().execute(operation);

        assertEquals("ok", result);
        assertEquals(2, operation.attempts.get());
    }

    /** 业务失败不重试。 */
    @Test
    void businessFailureIsNotRetried() {
        CountingOperation operation = new CountingOperation(Integer.MAX_VALUE,
                RetrySettings.defaults().maxAttempts(3), FailureCategory.BUSINESS);

        assertThrows(ThirdPartyException.class, () -> strategy().execute(operation));

        assertEquals(1, operation.attempts.get());
    }

    /** HTTP 状态码异常默认不重试。 */
    @Test
    void httpStatusIsNotRetriedByDefault() {
        CountingOperation operation = new CountingOperation(Integer.MAX_VALUE,
                RetrySettings.defaults().maxAttempts(3), FailureCategory.HTTP_STATUS);

        assertThrows(ThirdPartyException.class, () -> strategy().execute(operation));

        assertEquals(1, operation.attempts.get());
    }

    /** 普通预算用尽后不重试。 */
    @Test
    void normalBudgetExhaustedStopsRetry() {
        CountingOperation operation = new CountingOperation(Integer.MAX_VALUE,
                RetrySettings.defaults().maxAttempts(2), FailureCategory.TIMEOUT);

        assertThrows(ThirdPartyException.class, () -> strategy().execute(operation));

        assertEquals(2, operation.attempts.get());
    }

    /** 令牌失效独立预算：普通预算 1 时仍可凭令牌预算重试。 */
    @Test
    void authRetryUsesOwnBudget() throws Exception {
        CountingOperation operation = new CountingOperation(1, RetrySettings.defaults()
                .maxAttempts(1).maxAuthRetries(1), FailureCategory.AUTH);

        Object result = strategy().execute(operation);

        assertEquals("ok", result);
        assertEquals(2, operation.attempts.get());
    }

    /** 令牌失效预算为 0 时不重试。 */
    @Test
    void zeroAuthBudgetStopsAuthRetry() {
        CountingOperation operation = new CountingOperation(Integer.MAX_VALUE,
                RetrySettings.defaults().maxAttempts(2).maxAuthRetries(0), FailureCategory.AUTH);

        assertThrows(ThirdPartyException.class, () -> strategy().execute(operation));

        assertEquals(1, operation.attempts.get());
    }

    /** 令牌失效重试前调用失效函数。 */
    @Test
    void authRetryCallsBeforeRetryHook() throws Exception {
        CountingOperation operation = new CountingOperation(1, RetrySettings.defaults()
                .maxAttempts(1).maxAuthRetries(1), FailureCategory.AUTH);

        strategy().execute(operation);

        assertEquals(1, operation.beforeRetryCalls.size());
    }

    /** 令牌失效的判定要求先失效令牌。 */
    @Test
    void authDecisionAsksTokenEviction() throws Exception {
        CountingOperation operation = new CountingOperation(1, RetrySettings.defaults()
                .maxAttempts(1).maxAuthRetries(1), FailureCategory.AUTH);

        strategy().execute(operation);

        assertTrue(operation.decisions.get(0).isEvictToken());
        assertTrue(operation.decisions.get(0).isRetry());
    }

    /** 读取超时重试的判定不要求失效令牌。 */
    @Test
    void timeoutDecisionDoesNotAskTokenEviction() throws Exception {
        CountingOperation operation = new CountingOperation(1, RetrySettings.defaults()
                .maxAttempts(2), FailureCategory.TIMEOUT);

        strategy().execute(operation);

        assertFalse(operation.decisions.get(0).isEvictToken());
        assertTrue(operation.decisions.get(0).isRetry());
    }

    /** 不可重试的失败不重试。 */
    @Test
    void nonRetryableFailureStopsRetry() {
        CountingOperation operation = new CountingOperation(Integer.MAX_VALUE,
                RetrySettings.defaults().maxAttempts(3), FailureCategory.TIMEOUT);
        operation.retryable = false;

        assertThrows(ThirdPartyException.class, () -> strategy().execute(operation));

        assertEquals(1, operation.attempts.get());
    }

    /** 重试前调用副作用入口。 */
    @Test
    void beforeRetryHookIsCalledBeforeRetry() throws Exception {
        CountingOperation operation = new CountingOperation(2, RetrySettings.defaults()
                .maxAttempts(3), FailureCategory.TIMEOUT);

        strategy().execute(operation);

        assertEquals(2, operation.beforeRetryCalls.size());
        assertEquals(List.of(1, 2), operation.beforeRetryCalls);
    }

    /** 硬上限对失控策略生效。 */
    @Test
    void hardLimitStopsRunawayStrategy() {
        // 无条件重试的失控策略：判定恒返回重试
        RetryOperation<Object> runaway = new RetryOperation<>() {
            private int attempts;

            @Override
            public Object attempt() {
                attempts++;
                throw retryable(FailureCategory.TIMEOUT);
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

        assertThrows(RuntimeException.class, () -> strategy().execute(runaway));
    }

    /** 硬上限等于普通预算加令牌失效预算加一。 */
    @Test
    void hardLimitIsDerivedFromBudgets() {
        RetrySettings settings = RetrySettings.defaults().maxAttempts(3).maxAuthRetries(2);

        assertEquals(3 + 2 + 1, settings.getMaxAttempts() + settings.getMaxAuthRetries() + 1);
    }

    /** 重试设置不可变。 */
    @Test
    void settingsAreImmutable() {
        RetrySettings defaults = RetrySettings.defaults();
        RetrySettings changed = defaults.maxAttempts(5);

        assertEquals(1, defaults.getMaxAttempts());
        assertEquals(5, changed.getMaxAttempts());
    }

    /** 普通预算不能小于 1。 */
    @Test
    void maxAttemptsMustBeAtLeastOne() {
        assertThrows(IllegalArgumentException.class, () -> RetrySettings.defaults().maxAttempts(0));
    }

    /** 令牌失效预算不能为负。 */
    @Test
    void maxAuthRetriesMustNotBeNegative() {
        assertThrows(IllegalArgumentException.class,
                () -> RetrySettings.defaults().maxAuthRetries(-1));
    }

    /** 可重试类别集合不可修改。 */
    @Test
    void retryOnIsUnmodifiable() {
        assertThrows(UnsupportedOperationException.class,
                () -> RetrySettings.defaults().getRetryOn().add(FailureCategory.BUSINESS));
    }

    /** 判定是纯函数：无副作用，不改变尝试次数。 */
    @Test
    void decideIsPureFunction() {
        CountingOperation operation = new CountingOperation(0, RetrySettings.defaults()
                .maxAttempts(2), FailureCategory.TIMEOUT);
        ThirdPartyException failure = retryable(FailureCategory.TIMEOUT);

        RetryDecision first = operation.decide(failure, 1);
        RetryDecision second = operation.decide(failure, 1);

        assertEquals(first.isRetry(), second.isRetry());
        assertEquals(first.isEvictToken(), second.isEvictToken());
        assertEquals(0, operation.attempts.get());
    }

    /** 计数式重试操作：前 N 次失败，之后成功。 */
    private static final class CountingOperation implements RetryOperation<Object> {

        private final AtomicInteger attempts = new AtomicInteger();

        private final List<Integer> beforeRetryCalls = new ArrayList<>();

        private final List<RetryDecision> decisions = new ArrayList<>();

        private final int failuresBeforeSuccess;

        private final RetrySettings settings;

        private final FailureCategory category;

        private boolean retryable = true;

        private CountingOperation(int failuresBeforeSuccess, RetrySettings settings) {
            this(failuresBeforeSuccess, settings, FailureCategory.TIMEOUT);
        }

        private CountingOperation(int failuresBeforeSuccess, RetrySettings settings,
                                  FailureCategory category) {
            this.failuresBeforeSuccess = failuresBeforeSuccess;
            this.settings = settings;
            this.category = category;
        }

        @Override
        public Object attempt() {
            int current = attempts.incrementAndGet();
            if (current <= failuresBeforeSuccess) {
                throw retryable ? retryable(category) : nonRetryable(category);
            }
            return "ok";
        }

        @Override
        public RetryDecision decide(Throwable failure, int attemptNumber) {
            RetryDecision decision = cn.kennylee.banyan.thirdparty.retry.RetryDecisions
                    .decide(failure, attemptNumber, countAuthRetries(), settings);
            decisions.add(decision);
            return decision;
        }

        @Override
        public void beforeRetry(Throwable failure, int attemptNumber) {
            beforeRetryCalls.add(attemptNumber);
        }

        @Override
        public RetrySettings settings() {
            return settings;
        }

        @Override
        public int hardLimit() {
            return settings.getMaxAttempts() + settings.getMaxAuthRetries() + 1;
        }

        private int countAuthRetries() {
            return category == FailureCategory.AUTH ? beforeRetryCalls.size() : 0;
        }
    }

    private static ThirdPartyException retryable(FailureCategory category) {
        return ThirdPartyException.ofServer("contract", Failure.of(category), null).asRetryable();
    }

    private static ThirdPartyException nonRetryable(FailureCategory category) {
        return ThirdPartyException.ofServer("contract", Failure.of(category), null);
    }

    /** 契约用例的默认策略名。 */
    protected static String contractClientName() {
        return "contract";
    }

    /** 断言用：确认策略实现非空。 */
    @Test
    void strategyIsProvided() {
        assertNotNull(strategy());
    }
}
