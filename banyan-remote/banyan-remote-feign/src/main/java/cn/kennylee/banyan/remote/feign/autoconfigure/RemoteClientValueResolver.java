package cn.kennylee.banyan.remote.feign.autoconfigure;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.config.BeanExpressionContext;
import org.springframework.beans.factory.config.BeanExpressionResolver;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * 解析属性值里的占位符与 SpEL 表达式，与 OpenFeign 注册器的解析顺序保持一致。
 *
 * @author kennylee
 * @since 0.1.0
 */
public class RemoteClientValueResolver {

    private final Environment environment;

    private final BeanFactory beanFactory;

    /**
     * 构造解析器。
     *
     * @param environment 环境
     * @param beanFactory bean 工厂，可为 null
     */
    public RemoteClientValueResolver(Environment environment, BeanFactory beanFactory) {
        this.environment = environment;
        this.beanFactory = unwrap(beanFactory);
    }

    /**
     * 应用上下文本身不是 ConfigurableBeanFactory，需要取它内部的 bean 工厂。
     *
     * @param beanFactory bean 工厂
     * @return 可配置的 bean 工厂，无法解包时原样返回
     */
    private static BeanFactory unwrap(BeanFactory beanFactory) {
        if (beanFactory instanceof ConfigurableApplicationContext context) {
            return context.getBeanFactory();
        }
        return beanFactory;
    }

    /**
     * 解析值。
     *
     * @param value 原始值，可为 null
     * @return 解析后的值，null 原样返回
     */
    public String resolve(String value) {
        if (!StringUtils.hasText(value)) {
            return value;
        }
        String resolved = environment.resolvePlaceholders(value);
        if (!(beanFactory instanceof ConfigurableBeanFactory configurable)) {
            return resolved;
        }
        BeanExpressionResolver resolver = configurable.getBeanExpressionResolver();
        if (resolver == null) {
            return resolved;
        }
        try {
            Object evaluated = resolver.evaluate(resolved,
                    new BeanExpressionContext(configurable, null));
            return evaluated == null ? null : String.valueOf(evaluated);
        } catch (BeansException exception) {
            throw new IllegalStateException("Failed to evaluate remote client value: " + value, exception);
        }
    }
}
