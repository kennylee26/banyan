package cn.kennylee.banyan.remote;

import java.util.Map;

/**
 * 与服务名解析相关的配置。
 *
 * @param autoName 是否按包名截取服务名
 * @param serviceNameDepth 截取的段数
 * @param services 按服务标识配置的名称与地址
 * @author kennylee
 * @since 0.1.0
 */
public record RemoteNameSettings(boolean autoName, int serviceNameDepth, Map<String, ServiceName> services) {

    /**
     * 单个服务的配置。
     *
     * @param name 服务名
     * @author kennylee
     * @since 0.1.0
     */
    public record ServiceName(String name) {
    }
}
