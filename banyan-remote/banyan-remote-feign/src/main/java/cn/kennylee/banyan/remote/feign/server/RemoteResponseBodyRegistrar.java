package cn.kennylee.banyan.remote.feign.server;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.web.method.support.HandlerMethodReturnValueHandler;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;
import org.springframework.web.servlet.mvc.method.annotation.RequestResponseBodyMethodProcessor;

import java.util.ArrayList;
import java.util.List;

/**
 * 把 {@link RemoteResponseBodyHandler} 插到返回值处理器链最前面。
 *
 * @author kennylee
 * @since 0.1.0
 */
public class RemoteResponseBodyRegistrar implements SmartInitializingSingleton {

    private static final Logger LOG = LoggerFactory.getLogger(RemoteResponseBodyRegistrar.class);

    private final ApplicationContext context;

    /**
     * 构造注册器。
     *
     * @param context 应用上下文
     */
    public RemoteResponseBodyRegistrar(ApplicationContext context) {
        this.context = context;
    }

    @Override
    public void afterSingletonsInstantiated() {
        RequestMappingHandlerAdapter adapter = findAdapter();
        if (adapter == null) {
            LOG.debug("No RequestMappingHandlerAdapter found; remote response body handler not installed.");
            return;
        }
        List<HandlerMethodReturnValueHandler> existing = adapter.getReturnValueHandlers();
        if (existing == null) {
            return;
        }
        for (HandlerMethodReturnValueHandler handler : existing) {
            if (handler instanceof RemoteResponseBodyHandler) {
                return;
            }
        }
        List<HandlerMethodReturnValueHandler> handlers = new ArrayList<>(existing.size() + 1);
        handlers.add(new RemoteResponseBodyHandler(
                new RequestResponseBodyMethodProcessor(adapter.getMessageConverters())));
        handlers.addAll(existing);
        adapter.setReturnValueHandlers(handlers);
    }

    private RequestMappingHandlerAdapter findAdapter() {
        String[] names = context.getBeanNamesForType(RequestMappingHandlerAdapter.class);
        return names.length == 0 ? null : context.getBean(names[0], RequestMappingHandlerAdapter.class);
    }
}
