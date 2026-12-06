package cn.kennylee.banyan.remote.feign.fixture.server;

import org.springframework.stereotype.Service;

/**
 * 服务端样例实现。
 *
 * @author kennylee
 * @since 0.1.0
 */
@Service
public class ServerApiImpl implements ServerApi {

    @Override
    public String echo(String body) {
        return "impl:" + body;
    }
}
