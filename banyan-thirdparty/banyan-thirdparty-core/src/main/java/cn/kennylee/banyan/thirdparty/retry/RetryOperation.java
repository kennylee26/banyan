package cn.kennylee.banyan.thirdparty.retry;

/**
 * 一次完整尝试的操作：流程交给重试策略的回调。
 *
 * <p>每次调用 {@link #attempt()} 都从干净请求重新组装、重新鉴权与签名、发送、判定、解码。
 * 失败以异常抛出。</p>
 *
 * @param <T> 结果类型
 * @author kennylee
 * @since 0.1.0
 */
public interface RetryOperation<T> {

    /**
     * 执行一次完整尝试。
     *
     * @return 本次尝试的结果
     * @throws Exception 本次尝试失败
     */
    T attempt() throws Exception;

    /**
     * 判定这次失败要不要再试。纯函数，无副作用。
     *
     * @param failure       本次失败
     * @param attemptNumber 已尝试次数，从 1 开始
     * @return 重试判定
     */
    RetryDecision decide(Throwable failure, int attemptNumber);

    /**
     * 重试前的副作用：失效令牌、记录尝试。策略在再次调用 {@link #attempt()} 前必须调用。
     *
     * @param failure       本次失败
     * @param attemptNumber 已尝试次数，从 1 开始
     */
    void beforeRetry(Throwable failure, int attemptNumber);

    /**
     * 本次调用的重试设置。
     *
     * @return 重试设置
     */
    RetrySettings settings();

    /**
     * 尝试次数硬上限。超过后流程直接抛异常，防止策略写错导致无限重试。
     *
     * @return 硬上限
     */
    int hardLimit();
}
