package cn.kennylee.banyan.remote.feign.fixture.server;

import org.springframework.stereotype.Service;

/**
 * 带校验注解的服务端样例实现，故意不重复标注校验注解。
 *
 * @author kennylee
 * @since 0.1.0
 */
@Service
public class ValidatedApiImpl implements ValidatedApi {

    @Override
    public String create(Payload payload) {
        return "ok:" + payload.name();
    }
}
