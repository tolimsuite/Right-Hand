package cn.tolim.righthand.apidocs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.core.converter.ResolvedSchema;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.BooleanSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.NumberSchema;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ValueConstants;
import org.springframework.web.multipart.MultipartFile;

public final class OpenApiDocumentGenerator {
    private static final System.Logger LOGGER = System.getLogger(OpenApiDocumentGenerator.class.getName());

    private static final String SCHEMA_REF_PREFIX = "#/components/schemas/";
    private static final Set<String> IGNORED_PARAMETER_TYPES = Set.of(
            "jakarta.servlet.ServletRequest",
            "jakarta.servlet.ServletResponse",
            "jakarta.servlet.http.HttpServletRequest",
            "jakarta.servlet.http.HttpServletResponse",
            "jakarta.servlet.http.HttpSession",
            "java.security.Principal",
            "org.springframework.security.core.Authentication",
            "org.springframework.validation.BindingResult",
            "org.springframework.validation.Errors",
            "org.springframework.ui.Model",
            "org.springframework.ui.ModelMap",
            "org.springframework.web.servlet.mvc.support.RedirectAttributes",
            "org.springframework.web.context.request.WebRequest",
            "org.springframework.web.context.request.NativeWebRequest",
            "org.springframework.http.HttpMethod",
            "org.springframework.web.util.UriComponentsBuilder",
            "java.util.Locale");

    private static final Set<String> NO_SCHEMA_RESPONSE_TYPES = Set.of(
            "org.springframework.web.servlet.mvc.method.annotation.SseEmitter",
            "org.springframework.web.context.request.async.DeferredResult",
            "org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody",
            "java.util.concurrent.Callable");

    private final ObjectMapper mapper = Json.mapper().copy().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
    private final Map<String, Schema> schemas = new TreeMap<>();
    private final Map<String, String> tagDescriptions = new TreeMap<>();
    private final Map<String, ResolvedSchema> schemaCache = new LinkedHashMap<>();
    private final Set<String> operationIds = new HashSet<>();
    private int operations;

    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            throw new IllegalArgumentException(
                    "Usage: OpenApiDocumentGenerator <output-file> <version> <classes-dir>...");
        }
        Path output = Path.of(args[0]);
        String version = args[1];
        List<Path> classDirs = new ArrayList<>();
        for (int i = 2; i < args.length; i++) {
            classDirs.add(Path.of(args[i]));
        }
        OpenApiDocumentGenerator generator = new OpenApiDocumentGenerator();
        generator.generate(output, version, classDirs);
        LOGGER.log(
                System.Logger.Level.INFO,
                "Generated {0}: {1} paths, {2} operations, {3} schemas",
                output.toAbsolutePath(),
                generator.pathsCount,
                generator.operations,
                generator.schemas.size());
    }

    private int pathsCount;

    void generate(Path output, String version, List<Path> classDirs) throws Exception {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        List<Class<?>> controllers = discoverControllers(classDirs, loader);
        Map<String, PathItem> pathMap = new TreeMap<>();
        List<Class<?>> sortedControllers = controllers.stream()
                .sorted(Comparator.comparing(Class::getName))
                .toList();
        for (Class<?> controller : sortedControllers) {
            collectController(controller, pathMap);
        }
        this.pathsCount = pathMap.size();
        Paths paths = new Paths();
        paths.putAll(pathMap);

        OpenAPI openApi = new OpenAPI();
        openApi.setOpenapi("3.0.1");
        openApi.setInfo(new Info()
                .title("Right-Hand API")
                .description("Right-Hand backend API generated from Spring controller mappings.")
                .version(version));
        openApi.addServersItem(
                new Server().url("/").description("Right-Hand API origin; use the public domain of the deployment"));
        openApi.setPaths(paths);

        Components components = new Components();
        components.addSecuritySchemes(
                "apikey",
                new SecurityScheme()
                        .type(SecurityScheme.Type.APIKEY)
                        .name("Authorization")
                        .in(SecurityScheme.In.HEADER)
                        .description("JWT Bearer token in the Authorization header"));
        Map<String, Schema> prunedSchemas = pruneSchemas(paths);
        components.setSchemas(prunedSchemas);
        schemas.clear();
        schemas.putAll(prunedSchemas);
        openApi.setComponents(components);
        openApi.addSecurityItem(new SecurityRequirement().addList("apikey"));

        List<Tag> tags = new ArrayList<>();
        for (Map.Entry<String, String> entry : tagDescriptions.entrySet()) {
            Tag tag = new Tag().name(entry.getKey());
            if (entry.getValue() != null && !entry.getValue().isBlank()) {
                tag.setDescription(entry.getValue());
            }
            tags.add(tag);
        }
        openApi.setTags(tags);

        Files.createDirectories(output.toAbsolutePath().getParent());
        JsonNode document = mapper.valueToTree(openApi);
        normalizePatterns(document);
        String json = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(document) + "\n";
        Files.writeString(output, json, StandardCharsets.UTF_8);
    }

    private static void normalizePatterns(JsonNode node) {
        if (node.isObject()) {
            ObjectNode object = (ObjectNode) node;
            JsonNode patternNode = object.get("pattern");
            if (patternNode != null && patternNode.isTextual()) {
                String pattern = patternNode.asText();
                String normalized =
                        pattern.replace("\\p{L}", "A-Za-z\\u00C0-\\uFFFF").replace("\\p{N}", "0-9");
                if (!normalized.equals(pattern)) {
                    object.put("pattern", normalized);
                }
            }
            object.fields().forEachRemaining(entry -> normalizePatterns(entry.getValue()));
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                normalizePatterns(child);
            }
        }
    }

    private List<Class<?>> discoverControllers(List<Path> classDirs, ClassLoader loader) throws IOException {
        List<Class<?>> controllers = new ArrayList<>();
        for (Path classDir : classDirs) {
            if (!Files.isDirectory(classDir)) {
                throw new IllegalStateException("Controller classes directory does not exist: " + classDir);
            }
            List<Path> classFiles;
            try (Stream<Path> stream = Files.walk(classDir)) {
                classFiles = stream.filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().endsWith(".class"))
                        .sorted()
                        .toList();
            }
            for (Path classFile : classFiles) {
                String relative = classDir.relativize(classFile).toString();
                String className = relative.substring(0, relative.length() - ".class".length())
                        .replace(File.separatorChar, '.');
                if (className.contains("$")) {
                    continue;
                }
                try {
                    Class<?> type = Class.forName(className, false, loader);
                    if (AnnotatedElementUtils.hasAnnotation(type, RestController.class)
                            || AnnotatedElementUtils.hasAnnotation(
                                    type, org.springframework.stereotype.Controller.class)) {
                        controllers.add(type);
                    }
                } catch (Throwable problem) {
                    LOGGER.log(System.Logger.Level.WARNING, "Skipping class {0}: {1}", className, problem.toString());
                }
            }
        }
        return controllers;
    }

    private void collectController(Class<?> controller, Map<String, PathItem> paths) {
        if (controller.isAnnotationPresent(io.swagger.v3.oas.annotations.Hidden.class)) {
            return;
        }
        RequestMapping classMapping = AnnotatedElementUtils.findMergedAnnotation(controller, RequestMapping.class);
        String[] classPaths = classMapping == null ? new String[] {""} : normalizePaths(classMapping.path());

        for (Method method : mappedMethods(controller)) {
            RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
            if (mapping == null) {
                continue;
            }
            if (AnnotatedElementUtils.hasAnnotation(method, io.swagger.v3.oas.annotations.Hidden.class)) {
                continue;
            }
            io.swagger.v3.oas.annotations.Operation operationAnnotation =
                    AnnotatedElementUtils.findMergedAnnotation(method, io.swagger.v3.oas.annotations.Operation.class);
            if (operationAnnotation != null && operationAnnotation.hidden()) {
                continue;
            }
            RequestMethod[] methods = mapping.method().length == 0 ? RequestMethod.values() : mapping.method();
            methods = Arrays.stream(methods)
                    .filter(candidate -> candidate != RequestMethod.QUERY)
                    .toArray(RequestMethod[]::new);
            if (methods.length == 0) {
                continue;
            }
            String[] methodPaths = normalizePaths(mapping.path());
            boolean multipart = isMultipart(mapping, method);
            for (String classPath : classPaths) {
                for (String methodPath : methodPaths) {
                    String path = combinePaths(classPath, methodPath);
                    for (RequestMethod requestMethod : methods) {
                        PathItem pathItem = paths.computeIfAbsent(path, key -> new PathItem());
                        Operation operation =
                                buildOperation(controller, method, operationAnnotation, mapping, multipart, path);
                        Operation existing = getOperation(pathItem, requestMethod);
                        if (existing != null) {
                            mergeOperation(existing, operation);
                            LOGGER.log(
                                    System.Logger.Level.WARNING,
                                    "Merged duplicate mapping {0} {1}: {2}#{3}",
                                    requestMethod,
                                    path,
                                    controller.getName(),
                                    method.getName());
                            continue;
                        }
                        String baseId = operation.getOperationId();
                        if (methods.length > 1) {
                            baseId = baseId + "_" + requestMethod.name().toLowerCase(Locale.ROOT);
                        }
                        String operationId = uniqueOperationId(baseId);
                        operation.setOperationId(operationId);
                        setOperation(pathItem, requestMethod, operation);
                        operations++;
                    }
                }
            }
        }
    }

    private static List<Method> mappedMethods(Class<?> controller) {
        Map<String, Method> result = new LinkedHashMap<>();
        for (Class<?> type = controller; type != null && type != Object.class; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                if (method.isSynthetic() || method.isBridge()) {
                    continue;
                }
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
                if (mapping == null) {
                    continue;
                }
                String key = method.getName() + "("
                        + Arrays.stream(method.getParameterTypes())
                                .map(Class::getName)
                                .reduce((a, b) -> a + "," + b)
                                .orElse("")
                        + ")";
                result.putIfAbsent(key, method);
            }
        }
        return result.values().stream()
                .sorted(Comparator.comparing(Method::getName)
                        .thenComparing(method -> Arrays.toString(method.getParameterTypes())))
                .toList();
    }

    private Operation buildOperation(
            Class<?> controller,
            Method method,
            io.swagger.v3.oas.annotations.Operation operationAnnotation,
            RequestMapping mapping,
            boolean multipart,
            String path) {
        Operation operation = new Operation();
        String summary = operationAnnotation == null ? "" : trim(operationAnnotation.summary());
        if (summary.isEmpty()) {
            summary = humanize(method.getName());
        }
        operation.setSummary(summary);
        if (operationAnnotation != null) {
            if (!trim(operationAnnotation.description()).isEmpty()) {
                operation.setDescription(operationAnnotation.description().trim());
            }
            if (operationAnnotation.deprecated()) {
                operation.setDeprecated(true);
            }
            if (!trim(operationAnnotation.operationId()).isEmpty()) {
                operation.setOperationId(operationAnnotation.operationId().trim());
            }
        }
        if (operation.getOperationId() == null || operation.getOperationId().isBlank()) {
            operation.setOperationId(decapitalize(controller.getSimpleName()) + "_" + method.getName());
        }
        if (method.isAnnotationPresent(Deprecated.class)) {
            operation.setDeprecated(true);
        }

        List<String> tags = new ArrayList<>();
        if (operationAnnotation != null) {
            for (String tag : operationAnnotation.tags()) {
                if (!tag.isBlank()) {
                    tags.add(tag);
                }
            }
        }
        if (tags.isEmpty()) {
            addTags(operation, method);
        }
        if (operation.getTags() == null || operation.getTags().isEmpty()) {
            addTags(operation, controller);
        }
        if (operation.getTags() == null || operation.getTags().isEmpty()) {
            operation.addTagsItem(controller.getSimpleName());
            tagDescriptions.putIfAbsent(controller.getSimpleName(), "");
        }

        List<Parameter> parameters = new ArrayList<>();
        Map<String, Schema> formProperties = new LinkedHashMap<>();
        Set<String> formRequired = new LinkedHashSet<>();
        RequestBody requestBody = null;
        java.lang.reflect.Parameter[] methodParameters = method.getParameters();
        for (java.lang.reflect.Parameter methodParameter : methodParameters) {
            Type parameterType = methodParameter.getParameterizedType();
            Class<?> rawType = rawClass(parameterType);
            if (isIgnoredParameter(methodParameter, rawType)) {
                continue;
            }
            String description = parameterDescription(methodParameter);
            org.springframework.web.bind.annotation.RequestBody bodyAnnotation =
                    AnnotatedElementUtils.findMergedAnnotation(
                            methodParameter, org.springframework.web.bind.annotation.RequestBody.class);
            if (bodyAnnotation != null) {
                Schema schema = schemaFor(parameterType);
                requestBody = new RequestBody()
                        .description(description)
                        .required(bodyAnnotation.required())
                        .content(new Content().addMediaType(bodyMediaType(mapping), new MediaType().schema(schema)));
                continue;
            }
            RequestPart requestPart = AnnotatedElementUtils.findMergedAnnotation(methodParameter, RequestPart.class);
            if (requestPart != null) {
                String name = firstNonBlank(requestPart.name(), requestPart.value(), methodParameter.getName());
                addFormPart(
                        multipart,
                        formProperties,
                        formRequired,
                        parameters,
                        name,
                        parameterType,
                        requestPart.required(),
                        description);
                continue;
            }
            PathVariable pathVariable = AnnotatedElementUtils.findMergedAnnotation(methodParameter, PathVariable.class);
            if (pathVariable != null) {
                String name = firstNonBlank(pathVariable.name(), pathVariable.value(), methodParameter.getName());
                if (path.contains("{" + name + "}")) {
                    parameters.add(new Parameter()
                            .name(name)
                            .in("path")
                            .required(true)
                            .description(description)
                            .schema(schemaFor(parameterType)));
                }
                continue;
            }
            RequestParam requestParam = AnnotatedElementUtils.findMergedAnnotation(methodParameter, RequestParam.class);
            if (requestParam != null) {
                String name = firstNonBlank(requestParam.name(), requestParam.value(), methodParameter.getName());
                boolean required = requestParam.required()
                        && Objects.equals(requestParam.defaultValue(), ValueConstants.DEFAULT_NONE);
                if (multipart) {
                    addFormPart(
                            true, formProperties, formRequired, parameters, name, parameterType, required, description);
                } else {
                    parameters.add(new Parameter()
                            .name(name)
                            .in("query")
                            .required(required)
                            .description(description)
                            .schema(schemaFor(parameterType)));
                }
                continue;
            }
            RequestHeader requestHeader =
                    AnnotatedElementUtils.findMergedAnnotation(methodParameter, RequestHeader.class);
            if (requestHeader != null) {
                String name = firstNonBlank(requestHeader.name(), requestHeader.value(), methodParameter.getName());
                boolean required = requestHeader.required()
                        && Objects.equals(requestHeader.defaultValue(), ValueConstants.DEFAULT_NONE);
                parameters.add(new Parameter()
                        .name(name)
                        .in("header")
                        .required(required)
                        .description(description)
                        .schema(schemaFor(parameterType)));
                continue;
            }
            CookieValue cookieValue = AnnotatedElementUtils.findMergedAnnotation(methodParameter, CookieValue.class);
            if (cookieValue != null) {
                String name = firstNonBlank(cookieValue.name(), cookieValue.value(), methodParameter.getName());
                boolean required = cookieValue.required()
                        && Objects.equals(cookieValue.defaultValue(), ValueConstants.DEFAULT_NONE);
                parameters.add(new Parameter()
                        .name(name)
                        .in("cookie")
                        .required(required)
                        .description(description)
                        .schema(schemaFor(parameterType)));
                continue;
            }
            ModelAttribute modelAttribute =
                    AnnotatedElementUtils.findMergedAnnotation(methodParameter, ModelAttribute.class);
            if (isSimpleType(rawType)) {
                if (multipart) {
                    addFormPart(
                            true,
                            formProperties,
                            formRequired,
                            parameters,
                            methodParameter.getName(),
                            parameterType,
                            false,
                            description);
                } else {
                    parameters.add(new Parameter()
                            .name(methodParameter.getName())
                            .in("query")
                            .required(false)
                            .description(description)
                            .schema(schemaFor(parameterType)));
                }
            } else {
                if (multipart && (modelAttribute != null || isMultipartCapable(mapping))) {
                    addFormPart(
                            true,
                            formProperties,
                            formRequired,
                            parameters,
                            methodParameter.getName(),
                            parameterType,
                            modelAttribute != null && modelAttribute.binding(),
                            description);
                } else {
                    addQueryObjectParameters(parameters, methodParameter.getName(), parameterType);
                }
            }
        }

        if (!parameters.isEmpty()) {
            operation.setParameters(parameters);
        }
        if (requestBody != null) {
            operation.setRequestBody(requestBody);
        } else if (!formProperties.isEmpty()) {
            ObjectSchema formSchema = new ObjectSchema();
            formSchema.setProperties(new LinkedHashMap<>(formProperties));
            if (!formRequired.isEmpty()) {
                formSchema.setRequired(new ArrayList<>(formRequired));
            }
            RequestBody formBody = new RequestBody()
                    .required(!formRequired.isEmpty())
                    .content(new Content().addMediaType("multipart/form-data", new MediaType().schema(formSchema)));
            operation.setRequestBody(formBody);
        }

        response(operation, method, mapping);
        return operation;
    }

    private void addTags(Operation operation, java.lang.reflect.AnnotatedElement element) {
        Set<io.swagger.v3.oas.annotations.tags.Tag> tags = AnnotatedElementUtils.findMergedRepeatableAnnotations(
                element, io.swagger.v3.oas.annotations.tags.Tag.class);
        if (tags == null) {
            return;
        }
        for (io.swagger.v3.oas.annotations.tags.Tag tag : tags) {
            if (!tag.name().isBlank()) {
                operation.addTagsItem(tag.name());
                tagDescriptions.merge(
                        tag.name(),
                        trim(tag.description()),
                        (left, right) -> left == null || left.isBlank() ? right : left);
            }
        }
    }

    private void addFormPart(
            boolean multipart,
            Map<String, Schema> formProperties,
            Set<String> formRequired,
            List<Parameter> parameters,
            String name,
            Type type,
            boolean required,
            String description) {
        if (!multipart) {
            parameters.add(new Parameter()
                    .name(name)
                    .in("query")
                    .required(required)
                    .description(description)
                    .schema(isFileType(type) ? fileSchema(type) : schemaFor(type)));
            return;
        }
        formProperties.put(name, isFileType(type) ? fileSchema(type) : schemaFor(type));
        if (required) {
            formRequired.add(name);
        }
    }

    private void addQueryObjectParameters(List<Parameter> parameters, String parameterName, Type type) {
        Schema schema = schemaFor(type);
        Schema resolved = schema;
        if (schema.get$ref() != null) {
            String name = schema.get$ref().substring(schema.get$ref().lastIndexOf('/') + 1);
            resolved = schemas.get(name);
        }
        if (resolved != null
                && resolved.getProperties() != null
                && !resolved.getProperties().isEmpty()) {
            Set<String> required = resolved.getRequired() == null ? Set.of() : new HashSet<>(resolved.getRequired());
            @SuppressWarnings("unchecked")
            Map<String, Schema> properties = (Map<String, Schema>) resolved.getProperties();
            for (Map.Entry<String, Schema> property : properties.entrySet()) {
                parameters.add(new Parameter()
                        .name(property.getKey())
                        .in("query")
                        .required(required.contains(property.getKey()))
                        .description(property.getValue().getDescription())
                        .schema(property.getValue()));
            }
        } else {
            parameters.add(new Parameter()
                    .name(parameterName)
                    .in("query")
                    .required(false)
                    .schema(schema));
        }
    }

    private void response(Operation operation, Method method, RequestMapping mapping) {
        ApiResponses responses = new ApiResponses();
        ApiResponse response = new ApiResponse().description("OK");
        ResolvableType returnType = ResolvableType.forMethodReturnType(method);
        for (int depth = 0; depth < 5; depth++) {
            Class<?> raw = returnType.resolve();
            if (raw == org.springframework.http.ResponseEntity.class
                    || raw == org.springframework.http.HttpEntity.class
                    || raw == java.util.Optional.class) {
                ResolvableType nested = returnType.getGeneric(0);
                if (nested.resolve() == null) {
                    break;
                }
                returnType = nested;
            } else {
                break;
            }
        }
        Class<?> rawReturnType = returnType.resolve();
        if (rawReturnType != void.class
                && rawReturnType != Void.class
                && (rawReturnType == null || !NO_SCHEMA_RESPONSE_TYPES.contains(rawReturnType.getName()))) {
            Type responseType = returnType.getType();
            Schema schema;
            String responseContentType = firstNonBlank(firstValue(mapping.produces()), "application/json");
            if (rawReturnType != null
                    && "cn.tolim.righthand.support.result.AjaxResult".equals(rawReturnType.getName())) {
                schema = ajaxResultSchema();
            } else if (rawReturnType != null
                    && org.springframework.core.io.Resource.class.isAssignableFrom(rawReturnType)) {
                schema = new StringSchema().format("binary");
                if ("application/json".equals(responseContentType)) {
                    responseContentType = "application/octet-stream";
                }
            } else if (returnType.getType() instanceof Class<?> clazz
                    && clazz.isArray()
                    && clazz.getComponentType() == byte.class) {
                schema = new StringSchema().format("binary");
                if ("application/json".equals(responseContentType)) {
                    responseContentType = "application/octet-stream";
                }
            } else {
                schema = schemaFor(responseType);
            }
            response.setContent(new Content().addMediaType(responseContentType, new MediaType().schema(schema)));
        }
        responses.addApiResponse("200", response);
        operation.setResponses(responses);
    }

    private static Schema ajaxResultSchema() {
        ObjectSchema schema = new ObjectSchema();
        schema.setDescription("Unified response (AjaxResult)");
        Map<String, Schema> properties = new LinkedHashMap<>();
        properties.put("code", new IntegerSchema().format("int32").description("Status code"));
        properties.put("msg", new StringSchema().description("Response message"));
        properties.put("data", new ObjectSchema().description("Business data"));
        schema.setProperties(properties);
        schema.setRequired(List.of("code", "msg"));
        schema.setAdditionalProperties(new ObjectSchema().description("Additional fields"));
        return schema;
    }

    private Schema schemaFor(Type type) {
        if (type == null) {
            return new ObjectSchema();
        }
        Schema simple = simpleSchema(type);
        if (simple != null) {
            return simple;
        }
        String key = type.getTypeName();
        ResolvedSchema cached = schemaCache.get(key);
        if (cached == null) {
            try {
                cached = ModelConverters.getInstance().readAllAsResolvedSchema(type);
            } catch (Throwable problem) {
                LOGGER.log(
                        System.Logger.Level.WARNING, "Unable to resolve schema for {0}: {1}", key, problem.toString());
                return new ObjectSchema();
            }
            if (cached == null) {
                LOGGER.log(System.Logger.Level.WARNING, "No schema resolved for {0}", key);
                cached = new ResolvedSchema();
                cached.schema = new ObjectSchema();
            }
            schemaCache.put(key, cached);
            if (cached.referencedSchemas != null) {
                for (Map.Entry<String, Schema> entry : cached.referencedSchemas.entrySet()) {
                    schemas.putIfAbsent(entry.getKey(), entry.getValue());
                }
            }
        }
        if (cached.schema == null) {
            Class<?> raw = rawClass(type);
            if (raw != null && raw.isArray()) {
                cached.schema = new ArraySchema().items(schemaFor(raw.getComponentType()));
            } else if (raw != null
                    && Collection.class.isAssignableFrom(raw)
                    && type instanceof ParameterizedType parameterizedType
                    && parameterizedType.getActualTypeArguments().length == 1) {
                cached.schema =
                        new ArraySchema().items(schemaFor(parameterizedType.getActualTypeArguments()[0]));
            } else {
                cached.schema = new ObjectSchema();
            }
        }
        return cached.schema;
    }

    private Schema simpleSchema(Type type) {
        Class<?> raw = rawClass(type);
        if (raw == null) {
            return null;
        }
        if (raw == String.class || CharSequence.class.isAssignableFrom(raw)) {
            return new StringSchema();
        }
        if (raw == boolean.class || raw == Boolean.class) {
            return new BooleanSchema();
        }
        if (raw == int.class
                || raw == Integer.class
                || raw == short.class
                || raw == Short.class
                || raw == byte.class
                || raw == Byte.class) {
            return new IntegerSchema();
        }
        if (raw == long.class || raw == Long.class) {
            return new IntegerSchema().format("int64");
        }
        if (raw == float.class || raw == Float.class) {
            return new NumberSchema().format("float");
        }
        if (raw == double.class || raw == Double.class) {
            return new NumberSchema().format("double");
        }
        if (raw == java.math.BigDecimal.class || raw == java.math.BigInteger.class || raw == Number.class) {
            return new NumberSchema();
        }
        if (raw == char.class || raw == Character.class) {
            return new StringSchema();
        }
        if (raw == java.time.LocalDate.class) {
            return new StringSchema().format("date");
        }
        if (raw == java.time.LocalTime.class) {
            return new StringSchema().format("time");
        }
        if (raw == java.time.LocalDateTime.class
                || raw == java.time.OffsetDateTime.class
                || raw == java.time.ZonedDateTime.class
                || raw == java.time.Instant.class
                || java.util.Date.class.isAssignableFrom(raw)) {
            return new StringSchema().format("date-time");
        }
        if (raw == java.util.UUID.class) {
            return new StringSchema().format("uuid");
        }
        if (raw == byte[].class) {
            return new StringSchema().format("byte");
        }
        if (raw == char[].class) {
            return new StringSchema();
        }
        if (raw.isEnum()) {
            StringSchema schema = new StringSchema();
            schema.setEnum(
                    Arrays.stream(raw.getEnumConstants()).map(Object::toString).toList());
            return schema;
        }
        return null;
    }

    private static void mergeOperation(Operation target, Operation source) {
        if (source.getSummary() != null && !source.getSummary().isBlank()) {
            if (target.getSummary() == null || target.getSummary().isBlank()) {
                target.setSummary(source.getSummary());
            } else if (!target.getSummary().equals(source.getSummary())) {
                target.setSummary(target.getSummary() + " / " + source.getSummary());
            }
        }
        if (source.getDescription() != null
                && !source.getDescription().isBlank()
                && !Objects.equals(target.getDescription(), source.getDescription())) {
            target.setDescription(
                    (target.getDescription() == null || target.getDescription().isBlank()
                                    ? ""
                                    : target.getDescription() + "\n")
                            + source.getDescription());
        }
        if (source.getTags() != null) {
            for (String tag : source.getTags()) {
                if (target.getTags() == null || !target.getTags().contains(tag)) {
                    target.addTagsItem(tag);
                }
            }
        }
        if (source.getParameters() != null) {
            for (Parameter parameter : source.getParameters()) {
                boolean exists = target.getParameters() != null
                        && target.getParameters().stream()
                                .anyMatch(item -> Objects.equals(item.getName(), parameter.getName())
                                        && Objects.equals(item.getIn(), parameter.getIn()));
                if (!exists) {
                    target.addParametersItem(parameter);
                }
            }
        }
        if (target.getRequestBody() == null && source.getRequestBody() != null) {
            target.setRequestBody(source.getRequestBody());
        } else if (target.getRequestBody() != null
                && source.getRequestBody() != null
                && source.getRequestBody().getContent() != null) {
            mergeContent(
                    target.getRequestBody().getContent(),
                    source.getRequestBody().getContent());
        }
        if (target.getResponses() == null) {
            target.setResponses(source.getResponses());
            return;
        }
        if (source.getResponses() != null) {
            source.getResponses().forEach((status, response) -> {
                ApiResponse current = target.getResponses().get(status);
                if (current == null) {
                    target.getResponses().addApiResponse(status, response);
                } else if (response.getContent() != null) {
                    if (current.getContent() == null) {
                        current.setContent(response.getContent());
                    } else {
                        mergeContent(current.getContent(), response.getContent());
                    }
                }
            });
        }
        if (Boolean.TRUE.equals(source.getDeprecated())) {
            target.setDeprecated(true);
        }
    }

    private static void mergeContent(Content target, Content source) {
        source.forEach(target::addMediaType);
    }

    private Map<String, Schema> pruneSchemas(Paths paths) {
        JsonNode tree = mapper.valueToTree(paths);
        Set<String> referenced = new TreeSet<>();
        collectSchemaReferences(tree, referenced);
        Set<String> reachable = new TreeSet<>();
        List<String> queue = new ArrayList<>(referenced);
        for (int index = 0; index < queue.size(); index++) {
            String name = queue.get(index);
            if (!reachable.add(name)) {
                continue;
            }
            Schema schema = schemas.get(name);
            if (schema == null) {
                continue;
            }
            Set<String> nested = new TreeSet<>();
            collectSchemaReferences(mapper.valueToTree(schema), nested);
            for (String next : nested) {
                if (!reachable.contains(next)) {
                    queue.add(next);
                }
            }
        }
        Map<String, Schema> pruned = new TreeMap<>();
        for (String name : reachable) {
            Schema schema = schemas.get(name);
            if (schema != null) {
                pruned.put(name, schema);
            }
        }
        return pruned;
    }

    private static void collectSchemaReferences(JsonNode node, Set<String> references) {
        if (node == null) {
            return;
        }
        if (node.isObject()) {
            JsonNode ref = node.get("$ref");
            if (ref != null && ref.isTextual() && ref.asText().startsWith(SCHEMA_REF_PREFIX)) {
                references.add(ref.asText().substring(SCHEMA_REF_PREFIX.length()));
            }
            node.fields().forEachRemaining(entry -> collectSchemaReferences(entry.getValue(), references));
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                collectSchemaReferences(child, references);
            }
        }
    }

    private String uniqueOperationId(String base) {
        String candidate = base;
        int suffix = 2;
        while (!operationIds.add(candidate)) {
            candidate = base + "_" + suffix;
            suffix++;
        }
        return candidate;
    }

    private static boolean isIgnoredParameter(java.lang.reflect.Parameter parameter, Class<?> rawType) {
        if (rawType == null) {
            return false;
        }
        if (IGNORED_PARAMETER_TYPES.contains(rawType.getName())) {
            return true;
        }
        for (java.lang.annotation.Annotation annotation : parameter.getAnnotations()) {
            String name = annotation.annotationType().getName();
            if (name.endsWith(".AuthenticationPrincipal") || name.endsWith(".CurrentSecurityContext")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isMultipart(RequestMapping mapping, Method method) {
        if (Arrays.stream(mapping.consumes()).anyMatch(value -> value.contains("multipart/form-data"))) {
            return true;
        }
        for (java.lang.reflect.Parameter parameter : method.getParameters()) {
            if (isFileType(parameter.getParameterizedType())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isMultipartCapable(RequestMapping mapping) {
        return Arrays.stream(mapping.consumes()).anyMatch(value -> value.contains("multipart/form-data"));
    }

    private static String bodyMediaType(RequestMapping mapping) {
        return firstNonBlank(firstValue(mapping.consumes()), "application/json");
    }

    private static String firstValue(String[] values) {
        return values.length == 0 ? "" : values[0];
    }

    private static boolean isSimpleType(Class<?> type) {
        if (type == null) {
            return false;
        }
        return type.isPrimitive()
                || type.isEnum()
                || type.isArray() && type.getComponentType().isPrimitive()
                || Number.class.isAssignableFrom(type)
                || CharSequence.class.isAssignableFrom(type)
                || type == Boolean.class
                || type == Character.class
                || type == java.math.BigDecimal.class
                || type == java.math.BigInteger.class
                || type == java.util.Date.class
                || type == java.time.LocalDate.class
                || type == java.time.LocalDateTime.class
                || type == java.time.LocalTime.class
                || type == java.time.Instant.class
                || type == java.util.UUID.class
                || type.getName().startsWith("java.time.")
                || isFileType(type);
    }

    private static boolean isFileType(Type type) {
        Class<?> raw = rawClass(type);
        if (raw == null) {
            return false;
        }
        if (MultipartFile.class.isAssignableFrom(raw) || "jakarta.servlet.http.Part".equals(raw.getName())) {
            return true;
        }
        if (raw.isArray()) {
            return isFileType(raw.getComponentType());
        }
        if (Collection.class.isAssignableFrom(raw) && type instanceof ParameterizedType parameterizedType) {
            return isFileType(parameterizedType.getActualTypeArguments()[0]);
        }
        return false;
    }

    private static Schema fileSchema(Type type) {
        Class<?> raw = rawClass(type);
        if (raw != null && raw.isArray()) {
            return new ArraySchema().items(fileSchema(raw.getComponentType()));
        }
        if (raw != null
                && Collection.class.isAssignableFrom(raw)
                && type instanceof ParameterizedType parameterizedType) {
            return new ArraySchema().items(fileSchema(parameterizedType.getActualTypeArguments()[0]));
        }
        return new StringSchema().format("binary");
    }

    private static Class<?> rawClass(Type type) {
        if (type == null) {
            return null;
        }
        if (type instanceof Class<?> clazz) {
            return clazz;
        }
        if (type instanceof ParameterizedType parameterizedType) {
            Type raw = parameterizedType.getRawType();
            return raw instanceof Class<?> clazz ? clazz : null;
        }
        if (type instanceof GenericArrayType genericArrayType) {
            Class<?> component = rawClass(genericArrayType.getGenericComponentType());
            return component == null
                    ? null
                    : java.lang.reflect.Array.newInstance(component, 0).getClass();
        }
        if (type instanceof WildcardType wildcardType) {
            Type[] upper = wildcardType.getUpperBounds();
            return upper.length == 0 ? Object.class : rawClass(upper[0]);
        }
        return null;
    }

    private static String parameterDescription(java.lang.reflect.Parameter parameter) {
        io.swagger.v3.oas.annotations.Parameter annotation =
                AnnotatedElementUtils.findMergedAnnotation(parameter, io.swagger.v3.oas.annotations.Parameter.class);
        if (annotation == null) {
            return null;
        }
        String description = trim(annotation.description());
        return description.isEmpty() ? null : description;
    }

    private static String combinePaths(String base, String child) {
        String result = (base == null ? "" : base.trim()) + "/" + (child == null ? "" : child.trim());
        result = result.replaceAll("/{2,}", "/");
        if (!result.startsWith("/")) {
            result = "/" + result;
        }
        if (result.length() > 1 && result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private static String[] normalizePaths(String[] paths) {
        if (paths == null || paths.length == 0) {
            return new String[] {""};
        }
        String[] result = Arrays.stream(paths)
                .map(path -> path == null ? "" : path.trim())
                .distinct()
                .sorted()
                .toArray(String[]::new);
        return result.length == 0 ? new String[] {""} : result;
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return "";
    }

    private static String decapitalize(String value) {
        if (value == null || value.isEmpty()) {
            return "controller";
        }
        return Character.toLowerCase(value.charAt(0)) + value.substring(1);
    }

    private static String humanize(String methodName) {
        String words = methodName
                .replaceAll("([a-z0-9])([A-Z])", "$1 $2")
                .replaceAll("([A-Z]+)([A-Z][a-z])", "$1 $2")
                .replace('_', ' ');
        if (words.isEmpty()) {
            return methodName;
        }
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    private static Operation getOperation(PathItem pathItem, RequestMethod method) {
        return switch (method) {
            case GET -> pathItem.getGet();
            case HEAD -> pathItem.getHead();
            case POST -> pathItem.getPost();
            case PUT -> pathItem.getPut();
            case PATCH -> pathItem.getPatch();
            case DELETE -> pathItem.getDelete();
            case OPTIONS -> pathItem.getOptions();
            case TRACE -> pathItem.getTrace();
            case QUERY -> null;
        };
    }

    private static void setOperation(PathItem pathItem, RequestMethod method, Operation operation) {
        switch (method) {
            case GET -> pathItem.setGet(operation);
            case HEAD -> pathItem.setHead(operation);
            case POST -> pathItem.setPost(operation);
            case PUT -> pathItem.setPut(operation);
            case PATCH -> pathItem.setPatch(operation);
            case DELETE -> pathItem.setDelete(operation);
            case OPTIONS -> pathItem.setOptions(operation);
            case TRACE -> pathItem.setTrace(operation);
            case QUERY -> throw new IllegalStateException("HTTP QUERY is not supported by OpenAPI 3.0.1");
        }
    }
}
