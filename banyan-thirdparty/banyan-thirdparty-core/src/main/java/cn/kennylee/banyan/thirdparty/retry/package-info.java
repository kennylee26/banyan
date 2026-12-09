/**
 * 调用失败后的重试契约：普通预算与令牌失效预算各自独立计数，重试策略可替换。
 *
 * <p>策略只负责「要不要再试、试几次、等多久」，不负责降级与日志摘要；调用流程对尝试次数设硬上限。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
package cn.kennylee.banyan.thirdparty.retry;
