package cn.kennylee.banyan.spring.gateway.support;

import org.springframework.web.server.ServerWebExchange;

/**
 * 从当前请求交换对象读取 traceId 的取值入口。
 *
 * <p>启用 traceId 特性时由 trace 模块的实现提供；否则返回 null，日志不输出 traceId 字段。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@FunctionalInterface
public interface TraceIdSource {

    /**
     * 读取本次请求的 traceId。
     *
     * @param exchange 请求交换对象
     * @return traceId；不存在时返回 null
     */
    String resolveTraceId(ServerWebExchange exchange);

    /**
     * 归一化 traceId：null 或空白统一视为无 traceId。
     *
     * @param traceId 原始 traceId
     * @return 归一化后的 traceId；无值时返回 null
     */
    static String normalize(String traceId) {
        return traceId == null || traceId.isBlank() ? null : traceId;
    }
}
