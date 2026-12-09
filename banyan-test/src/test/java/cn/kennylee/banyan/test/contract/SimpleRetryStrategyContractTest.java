package cn.kennylee.banyan.test.contract;

import cn.kennylee.banyan.thirdparty.retry.RetryStrategy;
import cn.kennylee.banyan.thirdparty.retry.SimpleRetryStrategy;

/**
 * 让核心模块的默认重试策略跑同一套重试契约用例。
 *
 * <p>用不实际等待的策略实例：契约只验证尝试次数、判定与重试前副作用。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class SimpleRetryStrategyContractTest extends RetryStrategyContract {

    /** 被测策略：等待替换为 no-op，避免测试耗时。 */
    private final RetryStrategy<Object> strategy = new SimpleRetryStrategy<>(duration -> {
    });

    @Override
    protected RetryStrategy<Object> strategy() {
        return strategy;
    }
}
