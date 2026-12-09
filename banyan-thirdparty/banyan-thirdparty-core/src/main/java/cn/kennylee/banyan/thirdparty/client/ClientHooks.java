package cn.kennylee.banyan.thirdparty.client;

import cn.kennylee.banyan.thirdparty.exchange.MutableRequest;
import cn.kennylee.banyan.thirdparty.exchange.RawResponseView;
import cn.kennylee.banyan.thirdparty.exchange.Shape;
import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.json.ThirdPartyJsonCodec;
import cn.kennylee.banyan.thirdparty.json.TypeReference;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 客户端 definition 上由第三方声明的差异点。
 *
 * <p>每个接口都是可选的；未提供的项由流程使用默认行为。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class ClientHooks {

    /** 令牌来源；返回访问令牌。 */
    private final Supplier<String> tokenSupplier;

    /** 令牌失效函数；清除旧令牌。 */
    private final Runnable tokenEvictor;

    /** 鉴权注入函数；把令牌写进待发请求。 */
    private final BiConsumer<MutableRequest, String> authApplier;

    /** 签名函数；可读可写整份待发请求。 */
    private final Consumer<MutableRequest> requestSigner;

    /** 成功判定函数；判断响应是否业务成功。 */
    private final Predicate<RawResponseView> successWhen;

    /** 错误分类函数；返回空时交回默认判定。 */
    private final Function<RawResponseView, Failure> errorClassifier;

    /** 响应解包函数；把原始响应还原为业务对象。 */
    private final ResponseDecoder responseDecoder;

    ClientHooks(Supplier<String> tokenSupplier, Runnable tokenEvictor,
                BiConsumer<MutableRequest, String> authApplier, Consumer<MutableRequest> requestSigner,
                Predicate<RawResponseView> successWhen, Function<RawResponseView, Failure> errorClassifier,
                ResponseDecoder responseDecoder) {
        this.tokenSupplier = tokenSupplier;
        this.tokenEvictor = tokenEvictor;
        this.authApplier = authApplier;
        this.requestSigner = requestSigner;
        this.successWhen = successWhen;
        this.errorClassifier = errorClassifier;
        this.responseDecoder = responseDecoder;
    }

    /**
     * 是否配置了令牌来源。
     *
     * @return true 表示配置了令牌来源
     */
    public boolean hasTokenSupplier() {
        return tokenSupplier != null;
    }

    /**
     * 获取访问令牌。
     *
     * @return 访问令牌
     */
    public String token() {
        return tokenSupplier.get();
    }

    /**
     * 失效旧令牌。
     */
    public void evictToken() {
        if (tokenEvictor != null) {
            tokenEvictor.run();
        }
    }

    /**
     * 把令牌写进待发请求。
     *
     * @param request 待发请求
     * @param token   访问令牌
     */
    public void applyAuth(MutableRequest request, String token) {
        if (authApplier != null) {
            authApplier.accept(request, token);
        }
    }

    /**
     * 对待发请求签名。
     *
     * @param request 待发请求
     */
    public void sign(MutableRequest request) {
        if (requestSigner != null) {
            requestSigner.accept(request);
        }
    }

    /**
     * 是否显式配置了成功判定。
     *
     * @return true 表示配置了成功判定
     */
    public boolean hasSuccessWhen() {
        return successWhen != null;
    }

    /**
     * 判断响应是否业务成功。未配置时 2xx 视为成功。
     *
     * @param response 原始响应
     * @return true 表示业务成功
     */
    public boolean isSuccess(RawResponseView response) {
        return successWhen == null || successWhen.test(response);
    }

    /**
     * 用自定义分类函数判定失败；返回 null 表示交回默认判定。
     *
     * @param response 原始响应
     * @return 失败对象；让出判定时为 null
     */
    public Failure classify(RawResponseView response) {
        return errorClassifier == null ? null : errorClassifier.apply(response);
    }

    /**
     * 是否配置了响应解包函数。
     *
     * @return true 表示配置了解包函数
     */
    public boolean hasResponseDecoder() {
        return responseDecoder != null;
    }

    /**
     * 把原始响应解包为业务对象。
     *
     * @param response 原始响应
     * @param shape    目标形态：提供原始类型与带泛型参数的类型
     * @param codec    该客户端生效的 JSON 编解码
     * @return 解包结果
     */
    public Object decode(RawResponseView response, Shape shape, ThirdPartyJsonCodec codec) {
        return responseDecoder.decode(response, shape, codec);
    }

    /**
     * 响应解包函数。
     *
     * <p>与成功判定、错误分类不同，解包函数拿到完整形态信息：原始类型、带泛型参数的类型，
     * 以及该客户端生效的 JSON 编解码，因此能解 {@code data} 字段、数组、解密后再转换。
     * 解包函数对文本、二进制、无返回体三种形态同样生效。</p>
     */
    @FunctionalInterface
    /**
     * 嵌套类型 ResponseDecoder。
     *
     * @author kennylee
     * @since 0.1.0
     */
    public interface ResponseDecoder {

        /**
         * 把原始响应解包为业务对象。
         *
         * @param response 原始响应
         * @param shape    目标形态
         * @param codec    该客户端生效的 JSON 编解码
         * @return 解包结果；返回 null 表示交给默认解码
         */
        Object decode(RawResponseView response, Shape shape, ThirdPartyJsonCodec codec);
    }
}
