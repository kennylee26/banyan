package cn.kennylee.banyan.remote;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明一个远程调用接口。
 *
 * <p>方法上的 HTTP 映射与参数绑定沿用 Spring MVC 注解，本注解只描述接口级别的属性。
 * 属性值支持 {@code ${}} 占位符与 {@code #{}} 表达式，由具体传输实现解析。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface RemoteClient {

    /**
     * 服务名，即注册中心里使用的名称。
     *
     * <p>未填写时的行为由 {@code auto-name} 决定：关闭时启动失败，开启时按接口所在包截取。</p>
     *
     * @return 服务名，默认空
     */
    String name() default "";

    /**
     * 远程调用的地址前缀。
     *
     * <p>为空表示通过注册中心发现服务。</p>
     *
     * @return 地址前缀，默认空
     */
    String url() default "";

    /**
     * 客户端标识，用于区分同一服务下的多个接口。
     *
     * @return 客户端标识，未填写时取接口全限定名把点换成短横线
     */
    String contextId() default "";

    /**
     * 接口级别的基础路径，会拼在方法上的映射之前。
     *
     * @return 基础路径，默认空
     */
    String path() default "";

    /**
     * 调用端是否注册客户端。
     *
     * @return 三态开关，默认跟随 yaml
     */
    TriState client() default TriState.FOLLOW;

    /**
     * 服务端是否生成 controller。
     *
     * @return 三态开关，默认跟随 yaml
     */
    TriState server() default TriState.FOLLOW;

    /**
     * 该客户端的 Feign 配置类，用于覆盖默认编码器、解码器、拦截器等。
     *
     * @return 配置类，默认空
     */
    Class<?>[] configuration() default {};

    /**
     * 降级实现类，必须实现该接口。
     *
     * <p>只有引入断路器实现时才会生效。</p>
     *
     * @return 降级实现，默认不使用
     */
    Class<?> fallback() default void.class;

    /**
     * 降级工厂，用于按异常生成降级实现。
     *
     * <p>只有引入断路器实现时才会生效。</p>
     *
     * @return 降级工厂，默认不使用
     */
    Class<?> fallbackFactory() default void.class;

    /**
     * 客户端 bean 是否为候选中的首选。
     *
     * <p>与 {@code @FeignClient} 的默认值不同，这里默认 {@code false}：同一接口既有实现 bean
     * 又有客户端 bean 时，默认应注入实现 bean。</p>
     *
     * @return 是否首选，默认 false
     */
    boolean primary() default false;

    /**
     * 连接超时，单位毫秒。
     *
     * <p>{@code -1} 表示未设置，按全局配置与 Feign 默认值取值；其余非正数在启动时被拒绝。</p>
     *
     * @return 连接超时，默认 -1
     */
    int connectTimeout() default -1;

    /**
     * 读取超时，单位毫秒。
     *
     * <p>{@code -1} 表示未设置，按全局配置与 Feign 默认值取值；其余非正数在启动时被拒绝。</p>
     *
     * @return 读取超时，默认 -1
     */
    int readTimeout() default -1;

    /**
     * 连接池的名字，对应配置中的 {@code pools.<名字>}。
     *
     * <p>为空表示使用全局默认的连接池。</p>
     *
     * @return 连接池名，默认空
     */
    String connectionPool() default "";

    /**
     * 是否使用连接池的三态开关。
     *
     * <p>未填写时跟随全局默认；填 {@code false} 时该接口不使用连接池，此时不能同时填写
     * {@link #connectionPool()}。</p>
     *
     * @return 三态开关，默认跟随 yaml
     */
    TriState connectionPoolEnabled() default TriState.FOLLOW;
}
