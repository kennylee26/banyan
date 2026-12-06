package cn.kennylee.banyan.remote.feign.autoconfigure;

import cn.kennylee.banyan.remote.RemoteClientConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/**
 * classpath 缺少 Spring MVC 时只跳过服务端 controller 生成，客户端仍可用。
 *
 * @author kennylee
 * @since 0.1.0
 */
@AutoConfiguration
@ConditionalOnClass(name = "feign.Feign")
@ConditionalOnMissingClass("org.springframework.web.servlet.DispatcherServlet")
@ConditionalOnProperty(prefix = RemoteClientConfig.PREFIX, name = "enabled", matchIfMissing = true)
public class RemoteFeignServerMissingClassAutoConfiguration {

    private static final Logger LOG =
            LoggerFactory.getLogger(RemoteFeignServerMissingClassAutoConfiguration.class);

    /**
     * 打印跳过提示。
     */
    public RemoteFeignServerMissingClassAutoConfiguration() {
        LOG.warn("Spring MVC not found on classpath; remote server controller generation skipped.");
    }
}
