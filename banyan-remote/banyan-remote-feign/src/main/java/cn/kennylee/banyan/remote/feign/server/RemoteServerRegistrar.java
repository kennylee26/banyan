package cn.kennylee.banyan.remote.feign.server;

import cn.kennylee.banyan.remote.RemoteClientDefinition;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteClientValueResolver;
import cn.kennylee.banyan.remote.feign.client.RemoteClientRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 为 {@code server=true} 的接口在运行期注册 Spring MVC 映射，并把调用委托给接口实现 bean。
 *
 * @author kennylee
 * @since 0.1.0
 */
public class RemoteServerRegistrar implements SmartInitializingSingleton {

    private static final Logger LOG = LoggerFactory.getLogger(RemoteServerRegistrar.class);

    private final ApplicationContext context;

    private final RemoteClientRegistry registry;

    private final RemoteClientValueResolver resolver;

    /**
     * 构造服务端注册器。
     *
     * @param context 应用上下文
     * @param registry 注册结果
     * @param resolver 属性解析器
     */
    public RemoteServerRegistrar(ApplicationContext context, RemoteClientRegistry registry,
                                 RemoteClientValueResolver resolver) {
        this.context = context;
        this.registry = registry;
        this.resolver = resolver;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (registry.findServerDefinitions().isEmpty()) {
            return;
        }
        RequestMappingHandlerMapping mapping = findMapping();
        if (mapping == null) {
            LOG.warn("Remote server enabled but no RequestMappingHandlerMapping found; no controller generated.");
            return;
        }
        for (RemoteClientDefinition definition : registry.findServerDefinitions()) {
            register(definition, mapping);
        }
    }

    private void register(RemoteClientDefinition definition, RequestMappingHandlerMapping mapping) {
        Object target = findTarget(definition);
        if (target == null) {
            LOG.warn("No implementation bean found for remote client {}; no controller generated.",
                    definition.clientType().getName());
            return;
        }
        Object proxy = Proxy.newProxyInstance(definition.clientType().getClassLoader(),
                new Class<?>[]{definition.clientType()}, new DelegatingHandler(target));
        int mappings = registerMappings(definition, mapping, proxy);
        LOG.info("Remote server controller generated: type={} target={} mappings={}",
                definition.clientType().getName(), target.getClass().getName(), mappings);
    }

    private Object findTarget(RemoteClientDefinition definition) {
        Map<String, ?> beans = context.getBeansOfType(definition.clientType());
        List<String> candidates = new ArrayList<>(beans.keySet().stream()
                .filter(name -> !registry.findClientBeanNames().contains(name))
                .toList());
        if (candidates.isEmpty()) {
            return null;
        }
        if (candidates.size() > 1) {
            throw new IllegalStateException("Multiple implementations found for remote client "
                    + definition.clientType().getName() + ": " + candidates + ". Keep exactly one.");
        }
        return beans.get(candidates.get(0));
    }

    private int registerMappings(RemoteClientDefinition definition, RequestMappingHandlerMapping mapping,
                                 Object proxy) {
        String clientPath = resolver.resolve(definition.path());
        String classPath = resolver.resolve(classPath(definition.clientType()));
        int count = 0;
        for (Method method : definition.clientType().getMethods()) {
            RequestMapping methodMapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
            if (methodMapping == null) {
                continue;
            }
            RequestMappingInfo info = mappingInfo(clientPath, classPath, methodMapping);
            mapping.registerMapping(info, proxy, method);
            count++;
        }
        return count;
    }

    private RequestMappingInfo mappingInfo(String clientPath, String classPath,
                                           RequestMapping methodMapping) {
        String[] methodPaths = pathsOf(methodMapping);
        Set<String> paths = new LinkedHashSet<>();
        if (methodPaths.length == 0) {
            paths.add(combine(clientPath, classPath));
        } else {
            for (String methodPath : methodPaths) {
                paths.add(combine(clientPath, classPath, resolver.resolve(methodPath)));
            }
        }
        RequestMappingInfo.Builder builder = RequestMappingInfo.paths(paths.toArray(String[]::new));
        RequestMethod[] methods = methodMapping.method();
        if (methods.length > 0) {
            builder.methods(methods);
        }
        if (methodMapping.params().length > 0) {
            builder.params(methodMapping.params());
        }
        if (methodMapping.headers().length > 0) {
            builder.headers(methodMapping.headers());
        }
        if (methodMapping.consumes().length > 0) {
            builder.consumes(methodMapping.consumes());
        }
        if (methodMapping.produces().length > 0) {
            builder.produces(methodMapping.produces());
        }
        return builder.build();
    }

    private String classPath(Class<?> type) {
        RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(type, RequestMapping.class);
        if (mapping == null) {
            return "";
        }
        String[] paths = pathsOf(mapping);
        return paths.length == 0 ? "" : paths[0];
    }

    private String[] pathsOf(RequestMapping mapping) {
        return mapping.path().length > 0 ? mapping.path() : mapping.value();
    }

    private String combine(String... segments) {
        StringBuilder path = new StringBuilder();
        for (String segment : segments) {
            if (!StringUtils.hasText(segment)) {
                continue;
            }
            if (!segment.startsWith("/")) {
                path.append('/');
            }
            path.append(segment);
        }
        return path.isEmpty() ? "/" : path.toString();
    }

    private RequestMappingHandlerMapping findMapping() {
        Map<String, RequestMappingHandlerMapping> mappings =
                context.getBeansOfType(RequestMappingHandlerMapping.class);
        if (mappings.containsKey("requestMappingHandlerMapping")) {
            return mappings.get("requestMappingHandlerMapping");
        }
        return mappings.isEmpty() ? null : mappings.values().iterator().next();
    }

    /**
     * 把调用转交给实现 bean 的代理处理器。
     *
     * @author kennylee
     * @since 0.1.0
     */
    private static final class DelegatingHandler implements InvocationHandler {

        private final Object target;

        private DelegatingHandler(Object target) {
            this.target = target;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "toString" -> "RemoteClientProxy(" + ClassUtils.getShortName(target.getClass()) + ")";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                };
            }
            try {
                return method.invoke(target, args);
            } catch (InvocationTargetException exception) {
                throw exception.getTargetException();
            }
        }
    }
}
