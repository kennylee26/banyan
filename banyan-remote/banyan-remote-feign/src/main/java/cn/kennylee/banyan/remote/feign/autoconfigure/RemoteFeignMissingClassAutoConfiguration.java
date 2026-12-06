package cn.kennylee.banyan.remote.feign.autoconfigure;

import cn.kennylee.banyan.remote.RemoteClientConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/**
 * classpath 缺少 Feign 时跳过装配并打印 WARN，应用正常启动。
 *
 * @author kennylee
 * @since 0.1.0
 */
@AutoConfiguration
@ConditionalOnMissingClass("feign.Feign")
@ConditionalOnProperty(prefix = RemoteClientConfig.PREFIX, name = "enabled", matchIfMissing = true)
public class RemoteFeignMissingClassAutoConfiguration {

    private static final Logger LOG = LoggerFactory.getLogger(RemoteFeignMissingClassAutoConfiguration.class);

    /**
     * 打印跳过提示。
     */
    public RemoteFeignMissingClassAutoConfiguration() {
        LOG.warn("feign.Feign not found on classpath; {} skipped.", RemoteClientConfig.PREFIX);
    }
}
