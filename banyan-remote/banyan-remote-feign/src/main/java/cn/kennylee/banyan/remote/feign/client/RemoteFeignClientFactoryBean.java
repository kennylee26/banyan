package cn.kennylee.banyan.remote.feign.client;

import feign.Feign;
import feign.Request;
import org.springframework.cloud.openfeign.FeignClientFactory;
import org.springframework.cloud.openfeign.FeignClientFactoryBean;

/**
 * 在 OpenFeign 完成 yaml 配置之后，用算好的超时覆盖客户端选项。
 *
 * <p>注解的超时优先于 OpenFeign 原生按客户端配置与本模块的全局配置，因此必须在最后一处覆盖。
 * {@link FeignClientFactoryBean#configureFeign} 在配置完成后、构建客户端之前调用，是合适的覆盖点。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
final class RemoteFeignClientFactoryBean extends FeignClientFactoryBean {

    private final Request.Options options;

    /**
     * 构造客户端工厂 bean。
     *
     * @param options 实际生效的超时选项
     */
    RemoteFeignClientFactoryBean(Request.Options options) {
        this.options = options;
    }

    @Override
    protected void configureFeign(FeignClientFactory context, Feign.Builder builder) {
        super.configureFeign(context, builder);
        builder.options(options);
    }
}
