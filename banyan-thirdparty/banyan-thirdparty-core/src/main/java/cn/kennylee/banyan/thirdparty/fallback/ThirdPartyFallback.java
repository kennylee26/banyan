package cn.kennylee.banyan.thirdparty.fallback;

/**
 * 应用级降级策略：跨第三方的默认降级，按客户端名称或请求描述分派降级值。
 *
 * <p>只在应用级降级开关开启时生效（Spring 装配层读取配置后决定是否注入）；
 * 客户端级与接口级的降级不受该开关影响。</p>
 *
 * <p>查找顺序：接口级、客户端级、应用级。高优先级整体覆盖低优先级，不叠加。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@FunctionalInterface
public interface ThirdPartyFallback extends Fallback {
}
