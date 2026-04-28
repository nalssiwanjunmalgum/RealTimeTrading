package com.example.trading.common.runtime;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

public class ServiceRoleCondition implements Condition {

    private static final String ROLE_PROPERTY = "trading.service.role";
    private static final String DEFAULT_ROLE = "all";

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        Map<String, Object> attributes = metadata.getAnnotationAttributes(ConditionalOnServiceRole.class.getName());
        if (attributes == null) {
            return false;
        }
        Object raw = attributes.get("value");
        if (!(raw instanceof String[] acceptedRoles)) {
            return false;
        }
        String currentRole = context.getEnvironment().getProperty(ROLE_PROPERTY, DEFAULT_ROLE);
        Set<String> normalized = Arrays.stream(acceptedRoles).map(String::trim).collect(Collectors.toSet());
        return normalized.contains(currentRole);
    }
}
