package cn.kennylee.banyan.remote.feign.fixture.propertypath;

import org.springframework.stereotype.Service;

/**
 * 服务端路径占位符的实现。
 *
 * @author kennylee
 * @since 0.1.0
 */
@Service
public class PropertyPathApiImpl implements PropertyPathApi {

    @Override
    public String echo() {
        return "resolved-path";
    }
}
