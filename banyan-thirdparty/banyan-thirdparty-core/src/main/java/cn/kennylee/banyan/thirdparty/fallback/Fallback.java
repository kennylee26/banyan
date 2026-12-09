package cn.kennylee.banyan.thirdparty.fallback;

/**
 * 调用失败后的降级策略。
 *
 * <p>降级只在重试用尽之后执行。策略先判断是否对这次失败降级，再给出降级值；
 * 决定不降级或返回空时，调用继续抛出原始失败。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@FunctionalInterface
public interface Fallback {

    /**
     * 判断是否对这次失败降级并给出降级值。
     *
     * @param context 失败上下文，含客户端名称、请求描述、目标返回类型、失败分类与交换快照
     * @return 降级值；返回 null 表示不降级，调用继续抛出原始失败
     */
    Object fallback(FailureContext context);
}
