package cn.kennylee.banyan.remote.feign.client;

import cn.kennylee.banyan.remote.RemoteClient;
import cn.kennylee.banyan.remote.RemoteClientConfig;
import cn.kennylee.banyan.remote.RemoteClientDefinition;
import cn.kennylee.banyan.remote.RemoteClientFactory;
import cn.kennylee.banyan.remote.RemoteClientResolver;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteClientValueResolver;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteFeignProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.BeanClassLoaderAware;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.cloud.openfeign.FeignClientSpecification;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.ResourceLoaderAware;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.lang.NonNull;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 扫描 {@link RemoteClient} 接口，注册客户端 bean，并记录需要生成 controller 的接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
public class RemoteClientRegistrar implements ImportBeanDefinitionRegistrar,
        EnvironmentAware, ResourceLoaderAware, BeanClassLoaderAware {

    /**
     * 注册结果 bean 的名称。
     */
    public static final String REGISTRY_BEAN_NAME = "remoteClientRegistry";

    private static final Logger LOG = LoggerFactory.getLogger(RemoteClientRegistrar.class);

    private Environment environment;

    private ResourceLoader resourceLoader;

    private ClassLoader classLoader;

    @Override
    public void setEnvironment(@NonNull Environment environment) {
        this.environment = environment;
    }

    @Override
    public void setResourceLoader(@NonNull ResourceLoader resourceLoader) {
        this.resourceLoader = resourceLoader;
    }

    @Override
    public void setBeanClassLoader(@NonNull ClassLoader classLoader) {
        this.classLoader = classLoader;
    }

    @Override
    public void registerBeanDefinitions(AnnotationMetadata importingClassMetadata, BeanDefinitionRegistry registry) {
        RemoteFeignProperties properties = RemoteFeignProperties.load(environment);
        RemoteClientRegistry registryBean = new RemoteClientRegistry();
        registerRegistry(registry, registryBean);
        if (!properties.isEnabled()) {
            LOG.info("Remote client disabled by {}.enabled=false; no client bean registered.",
                    RemoteClientConfig.PREFIX);
            return;
        }
        if (!(registry instanceof BeanFactory beanFactory)) {
            throw new IllegalStateException("RemoteClientRegistrar requires a BeanFactory-based registry.");
        }
        Set<Class<?>> clientTypes = scan(packages(properties.getClient().getBasePackages(), beanFactory));
        Set<Class<?>> serverTypes = scan(packages(properties.getServer().getBasePackages(), beanFactory));
        if (clientTypes.isEmpty() && serverTypes.isEmpty()) {
            LOG.warn("No base package to scan for @RemoteClient; set {}.client.base-packages.",
                    RemoteClientConfig.PREFIX);
            return;
        }
        Registration registration = new Registration(registry, beanFactory, registryBean, properties,
                new RemoteClientValueResolver(environment, beanFactory));
        Set<Class<?>> allTypes = new LinkedHashSet<>(clientTypes);
        allTypes.addAll(serverTypes);
        for (Class<?> type : allTypes) {
            registerType(type, clientTypes.contains(type), serverTypes.contains(type), registration);
        }
    }

    private void registerType(Class<?> type, boolean inClientPackages, boolean inServerPackages,
                              Registration registration) {
        RemoteClient annotation = type.getAnnotation(RemoteClient.class);
        boolean clientEnabled = inClientPackages
                && annotation.client().resolve(registration.properties().getClient().isEnabled());
        boolean serverEnabled = inServerPackages
                && annotation.server().resolve(registration.properties().getServer().isEnabled());
        if (!clientEnabled && !serverEnabled) {
            return;
        }
        RemoteClientDefinition definition = RemoteClientResolver.resolve(type, annotation,
                registration.properties().toNameSettings(), clientEnabled);
        if (clientEnabled) {
            String beanName = registerClient(definition, annotation, registration);
            registration.remoteRegistry().addClientBeanName(beanName);
        }
        if (serverEnabled) {
            registration.remoteRegistry().addServerDefinition(definition);
        }
        RemoteClientValueResolver resolver = registration.resolver();
        LOG.info("Remote client registered: type={} contextId={} name={} url={} path={} client={} server={} "
                        + "nameSource={}", type.getName(), resolver.resolve(definition.contextId()),
                resolver.resolve(definition.name()), resolver.resolve(definition.url()),
                definition.path(), clientEnabled, serverEnabled, definition.nameSource());
        LOG.debug("Remote client detail: type={} contextId={} nameExpression={} urlExpression={} path={} "
                        + "nameSource={}", type.getName(), definition.contextId(), definition.name(),
                definition.url(), definition.path(), definition.nameSource());
    }

    private String registerClient(RemoteClientDefinition definition, RemoteClient annotation,
                                  Registration registration) {
        String beanName = definition.clientType().getName();
        if (registration.beanRegistry().containsBeanDefinition(beanName)) {
            throw new IllegalStateException("Duplicate remote client bean '" + beanName
                    + "': a bean with the interface name already exists.");
        }
        RootBeanDefinition beanDefinition = new RootBeanDefinition(definition.clientType());
        BeanFactory beanFactory = registration.beanFactory();
        beanDefinition.setInstanceSupplier(() -> beanFactory.getBean(RemoteClientFactory.class).create(definition));
        beanDefinition.setPrimary(annotation.primary());
        registration.beanRegistry().registerBeanDefinition(beanName, beanDefinition);
        registerClientConfiguration(definition, annotation, registration);
        return beanName;
    }

    private void registerClientConfiguration(RemoteClientDefinition definition, RemoteClient annotation,
                                             Registration registration) {
        if (annotation.configuration().length == 0) {
            return;
        }
        String specificationName = definition.contextId() + "."
                + FeignClientSpecification.class.getSimpleName();
        if (registration.beanRegistry().containsBeanDefinition(specificationName)) {
            return;
        }
        RootBeanDefinition specification = new RootBeanDefinition(FeignClientSpecification.class);
        specification.setInstanceSupplier(() -> new FeignClientSpecification(definition.contextId(),
                definition.clientType().getName(), annotation.configuration()));
        registration.beanRegistry().registerBeanDefinition(specificationName, specification);
    }

    private void registerRegistry(BeanDefinitionRegistry registry, RemoteClientRegistry registryBean) {
        if (registry.containsBeanDefinition(REGISTRY_BEAN_NAME)) {
            return;
        }
        RootBeanDefinition definition = new RootBeanDefinition(RemoteClientRegistry.class);
        definition.setInstanceSupplier(() -> registryBean);
        registry.registerBeanDefinition(REGISTRY_BEAN_NAME, definition);
    }

    private List<String> packages(List<String> configured, BeanFactory beanFactory) {
        List<String> packages = new ArrayList<>();
        if (configured != null && !configured.isEmpty()) {
            configured.stream().filter(StringUtils::hasText).map(String::trim).forEach(packages::add);
            return packages;
        }
        try {
            packages.addAll(AutoConfigurationPackages.get(beanFactory));
        } catch (IllegalStateException exception) {
            LOG.warn("No AutoConfigurationPackages registered; set {}.client.base-packages explicitly.",
                    RemoteClientConfig.PREFIX);
        }
        return packages;
    }

    private Set<Class<?>> scan(List<String> packages) {
        if (packages.isEmpty()) {
            return Set.of();
        }
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false, environment) {
                    @Override
                    protected boolean isCandidateComponent(AnnotatedBeanDefinition beanDefinition) {
                        return beanDefinition.getMetadata().isIndependent();
                    }
                };
        scanner.addIncludeFilter(new AnnotationTypeFilter(RemoteClient.class));
        scanner.setResourceLoader(resourceLoader);
        Set<Class<?>> types = new LinkedHashSet<>();
        for (String basePackage : packages) {
            for (BeanDefinition candidate : scanner.findCandidateComponents(basePackage)) {
                types.add(loadClass(candidate.getBeanClassName()));
            }
        }
        return types;
    }

    private Class<?> loadClass(String className) {
        try {
            return ClassUtils.forName(className, classLoader);
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException("Cannot load remote client interface " + className, exception);
        }
    }

    /**
     * 注册阶段共用的协作对象。
     *
     * @param registry bean 定义注册表
     * @param beanFactory bean 工厂
     * @param registryBean 注册结果
     * @param properties 配置
     * @param resolver 属性解析器
     * @author kennylee
     * @since 0.1.0
     */
    private record Registration(BeanDefinitionRegistry beanRegistry, BeanFactory beanFactory,
                                RemoteClientRegistry remoteRegistry, RemoteFeignProperties properties,
                                RemoteClientValueResolver resolver) {
    }
}
