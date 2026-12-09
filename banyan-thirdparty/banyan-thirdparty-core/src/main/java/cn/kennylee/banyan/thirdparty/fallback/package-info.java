/**
 * 调用失败后的降级契约：应用级、客户端级、接口级三层配置，高优先级层整体覆盖低优先级层。
 *
 * <p>默认只对服务器类失败降级；降级结果保留原始失败与快照，降级自身失败不吞掉原始失败。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
package cn.kennylee.banyan.thirdparty.fallback;
