package cn.kennylee.banyan.remote.feign.server;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.core.MethodParameter;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodReturnValueHandler;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.mvc.method.annotation.RequestResponseBodyMethodProcessor;

import java.lang.reflect.Method;

/**
 * 把远程客户端接口的返回值一律按响应体处理。
 *
 * <p>生成的 controller 没有 {@code @RestController} 所在的类，返回对象默认会被当成视图名；
 * 这里对注解了 {@link RemoteClient} 的接口强制走响应体处理。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public class RemoteResponseBodyHandler implements HandlerMethodReturnValueHandler {

    private final RequestResponseBodyMethodProcessor delegate;

    /**
     * 构造处理器。
     *
     * @param delegate 响应体处理委托
     */
    public RemoteResponseBodyHandler(RequestResponseBodyMethodProcessor delegate) {
        this.delegate = delegate;
    }

    @Override
    public boolean supportsReturnType(MethodParameter returnType) {
        Method method = returnType.getMethod();
        return method != null && method.getDeclaringClass().isAnnotationPresent(RemoteClient.class);
    }

    @Override
    public void handleReturnValue(Object returnValue, MethodParameter returnType,
                                  ModelAndViewContainer mavContainer, NativeWebRequest webRequest)
            throws Exception {
        delegate.handleReturnValue(returnValue, returnType, mavContainer, webRequest);
    }
}
