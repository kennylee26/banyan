package cn.kennylee.banyan.remote;

/**
 * 配置前缀常量。
 *
 * <p>传输实现与配置参考文件共用这一份前缀，避免两处写法漂移。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class RemoteClientConfig {

    /**
     * 配置前缀。
     */
    public static final String PREFIX = "banyan.remote";

    private RemoteClientConfig() {
    }
}
