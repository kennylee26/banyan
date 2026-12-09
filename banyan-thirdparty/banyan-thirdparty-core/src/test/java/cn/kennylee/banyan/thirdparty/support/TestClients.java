package cn.kennylee.banyan.thirdparty.support;

import cn.kennylee.banyan.thirdparty.client.ThirdPartyClientBuilder;
import cn.kennylee.banyan.thirdparty.client.ThirdPartyClients;

/**
 * 测试用的客户端构建辅助：统一带上 JSON 编解码替身。
 *
 * <p>生产代码的默认编解码由 Spring 装配模块提供（委托 commons-spring 的 JsonCodec），
 * 核心模块本身不内置 JSON 实现；核心模块的流程测试用这里的替身。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class TestClients {

    /** 编解码替身单例。 */
    private static final HutoolJsonCodec CODEC = new HutoolJsonCodec();

    private TestClients() {
    }

    /**
     * 开始声明一个第三方客户端，并带上测试用的 JSON 编解码替身。
     *
     * @param name 客户端名称
     * @return 已带编解码替身的构建器
     */
    public static ThirdPartyClientBuilder builder(String name) {
        return ThirdPartyClients.builder(name).jsonCodec(CODEC);
    }
}
