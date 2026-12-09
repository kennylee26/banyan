package cn.kennylee.banyan.thirdparty.fallback;

import cn.kennylee.banyan.thirdparty.exchange.ExchangeSnapshot;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.failure.Failure;

import java.util.Objects;

/**
 * 降级策略可读取的失败上下文。
 *
 * <p>降级策略据此决定是否降级以及返回什么值：例如只对某个路径的请求降级、
 * 只对某类失败降级、只对某种目标返回类型降级。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class FailureContext {

    /** 客户端名称。 */
    private final String clientName;

    /** 本次调用的请求描述。 */
    private final HttpRequestSpec spec;

    /** 本次调用的目标返回类型。 */
    private final Class<?> targetType;

    /** 失败分类与第三方原始信息。 */
    private final Failure failure;

    /** 交换快照。 */
    private final ExchangeSnapshot snapshot;

    /**
     * 构造失败上下文。
     *
     * @param clientName 客户端名称
     * @param spec       请求描述
     * @param targetType 目标返回类型
     * @param failure    失败分类，非空
     * @param snapshot   交换快照
     */
    public FailureContext(String clientName, HttpRequestSpec spec, Class<?> targetType,
                          Failure failure, ExchangeSnapshot snapshot) {
        this.clientName = clientName;
        this.spec = spec;
        this.targetType = targetType;
        this.failure = Objects.requireNonNull(failure, "失败分类不能为空");
        this.snapshot = snapshot;
    }

    /**
     * 获取客户端名称。
     *
     * @return 客户端名称
     */
    public String getClientName() {
        return clientName;
    }

    /**
     * 获取本次调用的请求描述，可据此判断是哪个接口。
     *
     * @return 请求描述
     */
    public HttpRequestSpec getSpec() {
        return spec;
    }

    /**
     * 获取本次调用的目标返回类型。
     *
     * @return 目标返回类型
     */
    public Class<?> getTargetType() {
        return targetType;
    }

    /**
     * 获取失败分类与第三方原始信息。
     *
     * @return 失败对象
     */
    public Failure getFailure() {
        return failure;
    }

    /**
     * 获取交换快照，含已尝试次数与最后一次尝试的报文。
     *
     * @return 交换快照；组装阶段失败时可能为 null
     */
    public ExchangeSnapshot getSnapshot() {
        return snapshot;
    }
}
