package cn.kennylee.banyan.remote.feign.fixture.forced;

import org.springframework.stereotype.Service;

/**
 * 强制开启服务端的实现。
 *
 * @author kennylee
 * @since 0.1.0
 */
@Service
public class ForcedServerApiImpl implements ForcedServerApi {

    @Override
    public String get() {
        return "forced";
    }
}
