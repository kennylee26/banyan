package cn.kennylee.banyan.remote.feign.client;

import cn.kennylee.banyan.remote.RemoteClientDefinition;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 注册阶段的结果，供服务端生成 controller 时使用。
 *
 * @author kennylee
 * @since 0.1.0
 */
public class RemoteClientRegistry {

    private final Set<String> clientBeanNames = new LinkedHashSet<>();

    private final List<RemoteClientDefinition> serverDefinitions = new ArrayList<>();

    /**
     * 记录一个已注册的客户端 bean 名称。
     *
     * @param beanName bean 名称
     */
    public void addClientBeanName(String beanName) {
        clientBeanNames.add(beanName);
    }

    /**
     * 记录一个需要生成 controller 的接口。
     *
     * @param definition 客户端描述
     */
    public void addServerDefinition(RemoteClientDefinition definition) {
        serverDefinitions.add(definition);
    }

    /**
     * 已注册的客户端 bean 名称。
     *
     * @return bean 名称集合
     */
    public Set<String> findClientBeanNames() {
        return clientBeanNames;
    }

    /**
     * 需要生成 controller 的接口。
     *
     * @return 客户端描述列表
     */
    public List<RemoteClientDefinition> findServerDefinitions() {
        return serverDefinitions;
    }
}
