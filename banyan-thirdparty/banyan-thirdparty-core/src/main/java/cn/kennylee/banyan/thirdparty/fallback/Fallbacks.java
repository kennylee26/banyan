package cn.kennylee.banyan.thirdparty.fallback;

import cn.kennylee.banyan.thirdparty.failure.FailureCategory;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * 降级策略的工厂。
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class Fallbacks {

    /** 默认可降级类别：服务器类失败。 */
    private static final Set<FailureCategory> DEFAULT_CATEGORIES = Collections.unmodifiableSet(
            new LinkedHashSet<>(Set.of(FailureCategory.TRANSPORT, FailureCategory.TIMEOUT,
                    FailureCategory.HTTP_STATUS, FailureCategory.UNPARSEABLE,
                    FailureCategory.ASSEMBLY)));

    private Fallbacks() {
    }

    /**
     * 默认可降级类别：连接失败、读取超时、HTTP 状态码异常、响应无法解析、组装或签名失败。
     *
     * <p>业务类失败不在其中：第三方明确拒绝了请求，静默返回假值会掩盖问题。</p>
     *
     * @return 默认可降级类别，不可修改
     */
    public static Set<FailureCategory> defaultCategories() {
        return DEFAULT_CATEGORIES;
    }

    /**
     * 固定降级值。
     *
     * @param value 降级值
     * @return 降级策略
     */
    public static Fallback value(Object value) {
        return context -> value;
    }

    /**
     * 按失败上下文给降级值。
     *
     * @param supplier 取值函数，非空
     * @return 降级策略
     */
    public static Fallback supply(Function<FailureContext, Object> supplier) {
        Objects.requireNonNull(supplier, "取值函数不能为空");
        return supplier::apply;
    }

    /**
     * 不降级。
     *
     * @return 降级策略
     */
    public static Fallback none() {
        return context -> null;
    }

    /**
     * 只对指定失败类别降级。
     *
     * @param categories 可降级类别，非空
     * @param fallback   命中类别时的降级策略，非空
     * @return 降级策略
     */
    public static Fallback on(Set<FailureCategory> categories, Fallback fallback) {
        Objects.requireNonNull(categories, "可降级类别不能为空");
        Objects.requireNonNull(fallback, "降级策略不能为空");
        Set<FailureCategory> allowed = Collections.unmodifiableSet(new LinkedHashSet<>(categories));
        return context -> allowed.contains(context.getFailure().getCategory())
                ? fallback.fallback(context)
                : null;
    }

    /**
     * 声明目标类型的降级值：只有本次调用的目标返回类型与声明一致时才降级。
     *
     * @param type  目标类型，非空
     * @param value 降级值
     * @return 降级策略
     */
    public static Fallback typed(Class<?> type, Object value) {
        Objects.requireNonNull(type, "目标类型不能为空");
        return context -> type.equals(context.getTargetType()) ? value : null;
    }

    /**
     * 按目标类型分派降级值。
     *
     * @param valuesByType 目标类型到降级值的映射，非空
     * @return 降级策略
     */
    public static Fallback byType(java.util.Map<Class<?>, Object> valuesByType) {
        Objects.requireNonNull(valuesByType, "类型映射不能为空");
        return context -> valuesByType.get(context.getTargetType());
    }
}
