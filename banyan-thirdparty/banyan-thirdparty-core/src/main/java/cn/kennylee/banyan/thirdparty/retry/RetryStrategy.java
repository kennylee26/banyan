package cn.kennylee.banyan.thirdparty.retry;

/**
 * 重试策略：决定要不要再试、试几次、等多久。
 *
 * <p>策略只负责循环控制，MUST NOT 负责降级与日志摘要——降级由流程在策略返回失败后处理，
 * 摘要日志由流程在策略返回后输出。</p>
 *
 * <p>核心模块提供不依赖任何第三方重试库的默认实现；使用方可全局或按第三方替换。
 * 泛型在接口层而非方法层，因此本接口可以用 lambda 实现。</p>
 *
 * @param <T> 结果类型
 * @author kennylee
 * @since 0.1.0
 */
@FunctionalInterface
public interface RetryStrategy<T> {

    /**
     * 执行带重试的操作。
     *
     * @param operation 一次完整尝试的回调、判定、重试前副作用与重试设置
     * @return 操作结果
     * @throws Exception 重试用尽后的失败，或硬上限被触发
     */
    T execute(RetryOperation<T> operation) throws Exception;
}
