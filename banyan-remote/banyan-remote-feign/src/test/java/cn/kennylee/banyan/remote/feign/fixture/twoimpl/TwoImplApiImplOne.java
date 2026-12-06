package cn.kennylee.banyan.remote.feign.fixture.twoimpl;

import org.springframework.stereotype.Service;

/**
 * 第一个实现。
 *
 * @author kennylee
 * @since 0.1.0
 */
@Service
public class TwoImplApiImplOne implements TwoImplApi {

    @Override
    public String get() {
        return "one";
    }
}
