package cn.kennylee.banyan.thirdparty.support;

import cn.hutool.json.JSONConfig;
import cn.hutool.json.JSONUtil;
import cn.kennylee.banyan.thirdparty.json.ThirdPartyJsonCodec;
import cn.kennylee.banyan.thirdparty.json.TypeReference;

import java.lang.reflect.Type;

/**
 * 测试用的 JSON 编解码替身：基于测试装备自带的 hutool。
 *
 * <p>只用于测试。生产代码的默认编解码由 Spring 装配模块提供（委托 commons-spring 的 JsonCodec）；
 * 核心模块本身不内置任何 JSON 实现。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class HutoolJsonCodec implements ThirdPartyJsonCodec {

    /** 解析配置：日期格式与旧实现一致。 */
    private static final JSONConfig CONFIG = JSONConfig.create()
            .setDateFormat("yyyy-MM-dd HH:mm:ss");

    @Override
    public String toJson(Object value) {
        return JSONUtil.toJsonStr(value, CONFIG);
    }

    @Override
    public <T> T fromJson(String json, Class<T> type) {
        if (json == null) {
            return null;
        }
        return JSONUtil.toBean(json, CONFIG, type);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T fromJson(String json, TypeReference<T> type) {
        if (json == null) {
            return null;
        }
        Type resolved = type.getType();
        if (resolved instanceof Class<?> clazz) {
            return (T) JSONUtil.toBean(json, CONFIG, clazz);
        }
        return (T) JSONUtil.toBean(json, resolved, false);
    }
}
