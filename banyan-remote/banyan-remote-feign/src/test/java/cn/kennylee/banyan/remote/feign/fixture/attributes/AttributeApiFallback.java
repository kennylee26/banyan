package cn.kennylee.banyan.remote.feign.fixture.attributes;

/**
 * 属性测试用降级实现。
 *
 * @author kennylee
 * @since 0.1.0
 */
public class AttributeApiFallback implements AttributeApi {

    @Override
    public String get() {
        return "fallback";
    }
}
