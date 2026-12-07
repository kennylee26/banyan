package cn.kennylee.banyan.remote.feign.client;

import cn.kennylee.banyan.remote.RemoteClient;
import cn.kennylee.banyan.remote.RemoteClientConfig;
import cn.kennylee.banyan.remote.RemoteClientDefinition;
import cn.kennylee.banyan.remote.RemoteClientFactory;
import cn.kennylee.banyan.remote.RemoteClientResolver;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteClientSettingsValidator;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteClientValueResolver;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteConnectionPoolRegistry;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteConnectionPoolResolver;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteConnectionPoolSettings;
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
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.cloud.openfeign.FeignClientProperties;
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

    /**
     * 连接池设置的 bean 名称。
     */
    public static final String REMOTE_POOL_REGISTRY_BEAN_NAME = "remoteConnectionPoolRegistry";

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
        RemoteConnectionPoolRegistry poolRegistry = new RemoteConnectionPoolRegistry();
        registerPoolRegistry(registry, poolRegistry);
        if (!(registry instanceof BeanFactory beanFactory)) {
            throw new IllegalStateException("RemoteClientRegistrar requires a BeanFactory-based registry.");
        }
        RemoteClientSettingsValidator validator = new RemoteClientSettingsValidator(properties, classLoader);
        validator.validateGlobal();
        Set<Class<?>> clientTypes = scan(packages(properties.getClient().getBasePackages(), beanFactory));
        Set<Class<?>> serverTypes = scan(packages(properties.getServer().getBasePackages(), beanFactory));
        if (clientTypes.isEmpty() && serverTypes.isEmpty()) {
            LOG.warn("No base package to scan for @RemoteClient; set {}.client.base-packages.",
                    RemoteClientConfig.PREFIX);
            return;
        }
        Registration registration = new Registration(registry, beanFactory, registryBean, poolRegistry, properties,
                new RemoteClientValueResolver(environment, beanFactory), validator);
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
        RemoteConnectionPoolSettings poolSettings = null;
        if (clientEnabled) {
            registration.validator().validate(definition);
            poolSettings = RemoteConnectionPoolResolver.resolve(definition, registration.properties());
            if (poolSettings != null) {
                String contextId = registration.resolver().resolve(definition.contextId());
                registration.poolRegistry().put(contextId, poolSettings);
            }
            String beanName = registerClient(definition, annotation, registration, poolSettings != null);
            registration.remoteRegistry().addClientBeanName(beanName);
        }
        if (serverEnabled) {
            registration.remoteRegistry().addServerDefinition(definition);
        }
        RemoteClientValueResolver resolver = registration.resolver();
        String resolvedName = resolver.resolve(definition.name());
        RemoteTimeoutResolver.Timeouts timeouts = effectiveTimeouts(definition, resolvedName, registration);
        String poolName = poolSettings == null ? "" : orEmpty(poolSettings.poolName());
        LOG.info("Remote client registered: type={} contextId={} name={} url={} path={} client={} server={} "
                        + "nameSource={} connectTimeout={} readTimeout={} connectionPool={}",
                type.getName(), resolver.resolve(definition.contextId()), resolvedName,
                resolver.resolve(definition.url()), definition.path(), clientEnabled, serverEnabled,
                definition.nameSource(), timeouts.connectTimeout(), timeouts.readTimeout(), poolName);
        LOG.debug("Remote client detail: type={} contextId={} nameExpression={} urlExpression={} path={} "
                        + "nameSource={} connectionPool={} connectionPoolType={} maxConnections={} "
                        + "maxConnectionsPerRoute={} timeToLive={} timeToLiveUnit={} connectionRequestTimeout={} "
                        + "connectionRequestTimeoutUnit={} poolReusePolicy={} poolConcurrencyPolicy={}",
                type.getName(), definition.contextId(), definition.name(), definition.url(), definition.path(),
                definition.nameSource(), poolName,
                poolSettings == null ? null : poolSettings.implementation(),
                poolSettings == null ? null : poolSettings.maxConnections(),
                poolSettings == null ? null : poolSettings.maxConnectionsPerRoute(),
                poolSettings == null ? null : poolSettings.timeToLive(),
                poolSettings == null ? null : poolSettings.timeToLiveUnit(),
                poolSettings == null ? null : poolSettings.connectionRequestTimeout(),
                poolSettings == null ? null : poolSettings.connectionRequestTimeoutUnit(),
                poolSettings == null ? null : poolSettings.poolReusePolicy(),
                poolSettings == null ? null : poolSettings.poolConcurrencyPolicy());
    }

    private RemoteTimeoutResolver.Timeouts effectiveTimeouts(RemoteClientDefinition definition, String resolvedName,
                                                             Registration registration) {
        FeignClientProperties nativeProperties = Binder.get(environment)
                .bind("spring.cloud.openfeign.client", FeignClientProperties.class)
                .orElse(null);
        return RemoteTimeoutResolver.resolve(definition.withName(resolvedName), nativeProperties,
                registration.properties().getConnectTimeout(), registration.properties().getReadTimeout());
    }

    private String orEmpty(String value) {
        return value == null ? "" : value;
    }

    private String registerClient(RemoteClientDefinition definition, RemoteClient annotation,
                                  Registration registration, boolean connectionPoolEnabled) {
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
        registerClientConfiguration(definition, annotation, registration, connectionPoolEnabled);
        return beanName;
    }

    private void registerClientConfiguration(RemoteClientDefinition definition, RemoteClient annotation,
                                             Registration registration, boolean connectionPoolEnabled) {
        Class<?>[] annotationConfiguration = annotation.configuration();
        if (annotationConfiguration.length == 0 && !connectionPoolEnabled) {
            return;
        }
        String contextId = registration.resolver().resolve(definition.contextId());
        String specificationName = contextId + "." + FeignClientSpecification.class.getSimpleName();
        if (registration.beanRegistry().containsBeanDefinition(specificationName)) {
            return;
        }
        Class<?>[] configuration = connectionPoolEnabled
                ? append(annotationConfiguration, RemotePoolClientConfiguration.class)
                : annotationConfiguration;
        RootBeanDefinition specification = new RootBeanDefinition(FeignClientSpecification.class);
        specification.setInstanceSupplier(() -> new FeignClientSpecification(contextId,
                definition.clientType().getName(), configuration));
        registration.beanRegistry().registerBeanDefinition(specificationName, specification);
    }

    private Class<?>[] append(Class<?>[] classes, Class<?> extra) {
        Class<?>[] result = new Class<?>[classes.length + 1];
        System.arraycopy(classes, 0, result, 0, classes.length);
        result[classes.length] = extra;
        return result;
    }

    private void registerPoolRegistry(BeanDefinitionRegistry registry,
                                      RemoteConnectionPoolRegistry poolRegistry) {
        if (registry.containsBeanDefinition(REMOTE_POOL_REGISTRY_BEAN_NAME)) {
            return;
        }
        RootBeanDefinition definition = new RootBeanDefinition(RemoteConnectionPoolRegistry.class);
        definition.setInstanceSupplier(() -> poolRegistry);
        registry.registerBeanDefinition(REMOTE_POOL_REGISTRY_BEAN_NAME, definition);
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
     * @param poolRegistry 连接池设置
     * @param properties 配置
     * @param resolver 属性解析器
     * @param validator 超时与连接池校验器
     * @author kennylee
     * @since 0.1.0
     */
    private record Registration(BeanDefinitionRegistry beanRegistry, BeanFactory beanFactory,
                                RemoteClientRegistry remoteRegistry, RemoteConnectionPoolRegistry poolRegistry,
                                RemoteFeignProperties properties, RemoteClientValueResolver resolver,
                                RemoteClientSettingsValidator validator) {
    }
}
