package cn.kennylee.banyan.spring.gateway.support;

import cn.kennylee.banyan.trace.support.TraceExchange;
import cn.kennylee.banyan.trace.support.TraceSettings;
import org.springframework.web.server.ServerWebExchange;

/**
 * 基于 banyan-trace 的 traceId 读取实现。
 *
 * <p>只在 classpath 存在 banyan-trace 时装配；取值规则完全由 trace 模块决定，
 * 优先 exchange 属性，其次请求头。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public class TraceModuleTraceIdSource implements TraceIdSource {

    @Override
    public String resolveTraceId(ServerWebExchange exchange) {
        return TraceExchange.get(exchange, TraceSettings.getHeaderName());
    }
}
