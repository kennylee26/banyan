package cn.kennylee.banyan.remote.feign.fixture.server;

import cn.kennylee.banyan.remote.RemoteClient;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 带校验注解的服务端样例接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
@RemoteClient(name = "server-validated")
public interface ValidatedApi {

    /**
     * 接收载体。
     *
     * @param payload 载体
     * @return 名称
     */
    @PostMapping("/remote/validated")
    String create(@Validated @RequestBody Payload payload);
}
