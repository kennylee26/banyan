package cn.kennylee.banyan.thirdparty.client;

/**
 * 第三方客户端的构造入口。
 *
 * <p>每个第三方用一个 definition 声明差异，不继承任何基类。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class ThirdPartyClients {

    private ThirdPartyClients() {
    }

    /**
     * 开始声明一个第三方客户端。
     *
     * @param name 客户端名称，非空
     * @return definition 构建器
     */
    public static ThirdPartyClientBuilder builder(String name) {
        return new ThirdPartyClientBuilder(name);
    }
}
