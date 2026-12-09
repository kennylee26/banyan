package cn.kennylee.banyan.thirdparty.exchange;

import cn.kennylee.banyan.thirdparty.failure.Failure;

import java.util.Objects;

/**
 * 一次调用的结果：业务数据与交换快照。
 *
 * <p>调用返回本对象而不是裸业务对象，因此任何返回形态都能取到交换快照。
 * 降级生效时标记已降级、业务数据为降级值，同时保留原始失败与最后一次尝试的快照。</p>
 *
 * @param <T> 业务数据类型
 * @author kennylee
 * @since 0.1.0
 */
public final class ExchangeResult<T> {

    /** 业务数据；降级时为降级值。 */
    private final T data;

    /** 交换快照，永不为 null。 */
    private final ExchangeSnapshot snapshot;

    /** 降级时保留的原始失败；成功时为 null。 */
    private final Failure failure;

    private ExchangeResult(T data, ExchangeSnapshot snapshot, Failure failure) {
        this.data = data;
        this.snapshot = Objects.requireNonNull(snapshot, "交换快照不能为空");
        this.failure = failure;
    }

    /**
     * 构造成功结果。
     *
     * @param data     业务数据，可为 null
     * @param snapshot 交换快照，非空
     * @param <T>      业务数据类型
     * @return 结果对象
     */
    public static <T> ExchangeResult<T> of(T data, ExchangeSnapshot snapshot) {
        return new ExchangeResult<>(data, snapshot, null);
    }

    /**
     * 构造降级结果。
     *
     * @param data     降级值，可为 null
     * @param snapshot 交换快照，非空
     * @param failure  原始失败，非空
     * @param <T>      业务数据类型
     * @return 结果对象
     */
    public static <T> ExchangeResult<T> degraded(T data, ExchangeSnapshot snapshot, Failure failure) {
        return new ExchangeResult<>(data, snapshot, Objects.requireNonNull(failure, "原始失败不能为空"));
    }

    /**
     * 获取业务数据。
     *
     * @return 业务数据；降级时为降级值
     */
    public T getData() {
        return data;
    }

    /**
     * 获取交换快照，含原始请求与响应报文、header、耗时与尝试记录。
     *
     * @return 交换快照，永不为 null
     */
    public ExchangeSnapshot getSnapshot() {
        return snapshot;
    }

    /**
     * 是否走了降级。
     *
     * @return true 表示业务数据来自降级
     */
    public boolean isDegraded() {
        return failure != null;
    }

    /**
     * 获取降级时保留的原始失败。
     *
     * @return 原始失败；成功时为 null
     */
    public Failure getFailure() {
        return failure;
    }

    @Override
    public String toString() {
        return "ExchangeResult{degraded=" + isDegraded() + ", snapshot=" + snapshot + '}';
    }
}
