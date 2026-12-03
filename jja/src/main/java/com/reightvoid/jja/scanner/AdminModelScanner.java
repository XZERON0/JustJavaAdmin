package com.reightvoid.jja.scanner;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ClassUtils;

import com.reightvoid.jja.annotation.AdminModel;
import com.reightvoid.jja.api.AdminModelConfig;

/**
 * Finds @AdminModel annotations on beans and turns them into configs.
 */
public class AdminModelScanner {

    private final ApplicationContext context;

    public AdminModelScanner(ApplicationContext context) {
        this.context = context;
    }

    public Map<Class<?>, AdminModelConfig> scan() {
        Map<Class<?>, AdminModelConfig> result = new LinkedHashMap<>();

        for (String beanName : context.getBeanDefinitionNames()) {
            Class<?> beanType = context.getType(beanName, false);
            if (beanType == null) {
                continue;
            }
            Class<?> targetType = ClassUtils.getUserClass(beanType);

            Set<AdminModel> annotations =
                    AnnotatedElementUtils.findMergedRepeatableAnnotations(targetType, AdminModel.class);

            for (AdminModel a : annotations) {
                AdminModelConfig config = new AdminModelConfig();
                if (!a.name().isBlank()) {
                    config.name(a.name());
                }
                if (!a.path().isBlank()) {
                    config.path(a.path());
                }
                config.listDisplay(a.listDisplay());
                config.searchFields(a.searchFields());
                config.listFilters(a.listFilters());
                config.hideFields(a.hideFields());
                config.readOnlyFields(a.readOnlyFields());
                result.put(a.value(), config);
            }
        }
        return result;
    }
}
