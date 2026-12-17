package com.righthand.apps.configuration;

import com.righthand.support.ApiPaths;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        name = "springdoc.api-docs.enabled",
        havingValue = "true",
        matchIfMissing = true)
public class OperationIdConfiguration {
    private static final Pattern PATH_VARIABLE = Pattern.compile("\\{([^}/]+)}");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^A-Za-z0-9]");
    private static final Pattern AUTO_GENERATED_SUFFIX = Pattern.compile(".*_\\d+$");
    private static final List<String> HANDLER_SUFFIXES = List.of("Controller", "Endpoint", "EntryPoint");

    @Bean
    OperationCustomizer stableOperationIdCustomizer() {
        return (operation, handlerMethod) -> {
            String explicitOperationId = explicitOperationId(handlerMethod);
            operation.setOperationId(explicitOperationId.isBlank()
                    ? fromHandler(handlerMethod)
                    : explicitOperationId);
            return operation;
        };
    }

    @Bean
    GlobalOpenApiCustomizer uniqueOperationIdCustomizer() {
        return OperationIdConfiguration::ensureUnique;
    }

    private static String explicitOperationId(HandlerMethod handlerMethod) {
        io.swagger.v3.oas.annotations.Operation annotation =
                AnnotatedElementUtils.findMergedAnnotation(
                        handlerMethod.getMethod(), io.swagger.v3.oas.annotations.Operation.class);
        return annotation == null ? "" : annotation.operationId();
    }

    static String fromHandler(HandlerMethod handlerMethod) {
        String base = lowerCamel(stripHandlerSuffix(handlerMethod.getBeanType().getSimpleName()));
        String methodPart = capitalize(sanitize(handlerMethod.getMethod().getName()));
        if (base.isEmpty()) {
            return methodPart;
        }
        return base.endsWith(methodPart) ? base : base + methodPart;
    }

    static void ensureUnique(OpenAPI openApi) {
        if (openApi.getPaths() == null || openApi.getPaths().isEmpty()) {
            return;
        }
        Map<String, Long> counts = new HashMap<>();
        forEachOperation(openApi, (method, path, operation) -> {
            String operationId = operation.getOperationId();
            if (operationId != null && !operationId.isBlank()) {
                counts.merge(operationId, 1L, Long::sum);
            }
        });
        Set<String> used = new HashSet<>();
        counts.forEach((operationId, count) -> {
            if (count == 1) {
                used.add(operationId);
            }
        });
        forEachOperation(openApi, (method, path, operation) -> {
            String operationId = operation.getOperationId();
            boolean rewrite = operationId == null
                    || operationId.isBlank()
                    || counts.getOrDefault(operationId, 0L) > 1
                    || AUTO_GENERATED_SUFFIX.matcher(operationId).matches();
            if (rewrite) {
                operation.setOperationId(unique(fromPath(method, path), used));
            }
        });
    }

    private static void forEachOperation(OpenAPI openApi, OperationConsumer consumer) {
        new TreeMap<>(openApi.getPaths()).forEach((path, pathItem) -> {
            for (PathItem.HttpMethod method : PathItem.HttpMethod.values()) {
                Operation operation = pathItem.readOperationsMap().get(method);
                if (operation != null) {
                    consumer.accept(method, path, operation);
                }
            }
        });
    }

    private static String fromPath(PathItem.HttpMethod method, String path) {
        String prefix = ApiPaths.API_PATH;
        String relative = path.startsWith(prefix) ? path.substring(prefix.length()) : path;
        boolean trailingSlash = relative.length() > 1 && relative.endsWith("/");
        Matcher matcher = PATH_VARIABLE.matcher(relative);
        StringBuilder withParameters = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(withParameters, "By" + capitalize(sanitize(matcher.group(1))));
        }
        matcher.appendTail(withParameters);
        String suffix = pascalCase(withParameters.toString());
        String operationId =
                method.name().toLowerCase(Locale.ROOT) + (suffix.isEmpty() ? "Root" : suffix);
        return sanitize(trailingSlash ? operationId + "Root" : operationId);
    }

    private static String unique(String candidate, Set<String> used) {
        String operationId = candidate;
        while (!used.add(operationId)) {
            operationId = operationId + "Endpoint";
        }
        return operationId;
    }

    private static String stripHandlerSuffix(String name) {
        for (String suffix : HANDLER_SUFFIXES) {
            if (name.endsWith(suffix) && name.length() > suffix.length()) {
                return name.substring(0, name.length() - suffix.length());
            }
        }
        return name;
    }

    private static String pascalCase(String value) {
        StringBuilder result = new StringBuilder();
        for (String segment : NON_ALPHANUMERIC.split(value)) {
            if (!segment.isEmpty()) {
                result.append(capitalize(segment));
            }
        }
        return result.toString();
    }

    private static String lowerCamel(String value) {
        int index = 0;
        while (index < value.length() && Character.isUpperCase(value.charAt(index))) {
            index++;
        }
        if (index == 0) {
            return value;
        }
        if (index == 1 || index == value.length()) {
            return value.substring(0, index).toLowerCase(Locale.ROOT) + value.substring(index);
        }
        int end = Character.isLowerCase(value.charAt(index)) ? index - 1 : index;
        return value.substring(0, end).toLowerCase(Locale.ROOT) + value.substring(end);
    }

    private static String capitalize(String value) {
        if (value.isEmpty()) {
            return value;
        }
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private static String sanitize(String value) {
        return NON_ALPHANUMERIC.matcher(value).replaceAll("");
    }

    @FunctionalInterface
    private interface OperationConsumer {
        void accept(PathItem.HttpMethod method, String path, Operation operation);
    }
}
