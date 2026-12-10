package cn.kennylee.banyan.trace.autoconfigure;

import cn.kennylee.banyan.commons.util.Strings;
import cn.kennylee.banyan.trace.context.TraceContext;
import cn.kennylee.banyan.trace.support.TraceSettings;
import io.micrometer.context.ThreadLocalAccessor;
import org.slf4j.MDC;

/**
 * 把 TraceId 线程上下文接入 Reactor 自动上下文传播。
 *
 * @author kennylee
 * @since 0.1.0
 */
class TraceIdThreadLocalAccessor implements ThreadLocalAccessor<String> {

    @Override
    public Object key() {
        return TraceContext.CONTEXT_KEY;
    }

    @Override
    public String getValue() {
        return TraceContext.getTraceId();
    }

    @Override
    public void setValue(String value) {
        TraceContext.setTraceId(value);
        String mdcKey = TraceSettings.getMdcKey();
        if (Strings.isNotBlank(mdcKey) && Strings.isNotBlank(value)) {
            MDC.put(mdcKey, value);
        }
    }

    @Override
    public void setValue() {
        String mdcKey = TraceSettings.getMdcKey();
        if (Strings.isNotBlank(mdcKey)) {
            MDC.remove(mdcKey);
        }
        TraceContext.clear();
    }
}
