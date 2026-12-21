package cn.tolim.righthand.consumer.diagnostics;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.diagnostics.DiagnosticCapture;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Aspect
@Component
@RequiredArgsConstructor
public class DiagnosticCaptureAspect {
    private final DiagnosticCapture capture;

    @Around("@annotation(org.springframework.web.bind.annotation.ExceptionHandler)")
    public Object handledException(ProceedingJoinPoint point) throws Throwable {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes))
            return point.proceed();
        HttpServletRequest request = attributes.getRequest();
        if (!request.getRequestURI().startsWith(API_PATH + "/")
                || request.getRequestURI().contains("/diagnostics/")) return point.proceed();
        String id = requestId(request);
        if (attributes.getResponse() != null) attributes.getResponse().setHeader("X-RightHand-Request-ID", id);
        Throwable original = null;
        for (Object arg : point.getArgs())
            if (arg instanceof Throwable error) {
                original = error;
                break;
            }
        if (!Boolean.TRUE.equals(request.getAttribute("right-hand.diagnostics.captured"))) {
            DiagnosticCapture.Context context = capture.begin(
                    id,
                    Map.of(
                            "path",
                            request.getRequestURI(),
                            "method",
                            request.getMethod(),
                            "parameters",
                            request.getParameterMap()));
            capture.finish(context, null, original, true, "server");
        }
        Object result = point.proceed();
        if (result instanceof AjaxResult ajax) {
            ajax.put("requestId", id);
            Object originalMessage = request.getAttribute("right-hand.diagnostics.originalError");
            Object safeMessage = request.getAttribute("right-hand.diagnostics.safeError");
            if (originalMessage != null && originalMessage.equals(ajax.get("msg"))) ajax.put("msg", safeMessage);
        }
        request.removeAttribute("right-hand.diagnostics.originalError");
        request.removeAttribute("right-hand.diagnostics.safeError");
        return result;
    }

    @Around(
            "@within(org.springframework.web.bind.annotation.RestController) && !within(cn.tolim.righthand.consumer.diagnostics..*)")
    public Object request(ProceedingJoinPoint point) throws Throwable {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes))
            return point.proceed();
        HttpServletRequest request = attributes.getRequest();
        String path = request.getRequestURI();
        if (!path.startsWith(API_PATH + "/") || path.contains("/diagnostics/")) return point.proceed();
        String requestId = requestId(request);
        HttpServletResponse response = attributes.getResponse();
        if (response != null) response.setHeader("X-RightHand-Request-ID", requestId);
        List<Object> args = new ArrayList<>();
        for (Object arg : point.getArgs())
            if (!(arg instanceof jakarta.servlet.ServletRequest
                    || arg instanceof jakarta.servlet.ServletResponse
                    || arg instanceof org.springframework.web.multipart.MultipartFile)) args.add(arg);
        DiagnosticCapture.Context context =
                capture.begin(requestId, Map.of("method", request.getMethod(), "path", path, "parameters", args));
        try {
            Map<String, List<String>> headers = new HashMap<>();
            for (String name : Collections.list(request.getHeaderNames()))
                headers.put(name, Collections.list(request.getHeaders(name)));
            DiagnosticCapture.registerHeaders(headers);
        } catch (Exception ignored) {
            capture.captureFailures.incrementAndGet();
        }
        Object result = null;
        Throwable error = null;
        try {
            result = point.proceed();
            if (result instanceof AjaxResult ajax) {
                ajax.put("requestId", requestId);
                Object code = ajax.get("code");
                if (context != null && context.failed
                        || code instanceof Number number && number.intValue() != 200 && number.intValue() != 0)
                    for (String key : new ArrayList<>(ajax.keySet()))
                        ajax.put(key, DiagnosticCapture.publicFailureValue(ajax.get(key)));
            }
            return result;
        } catch (Throwable thrown) {
            error = thrown;
            String safe = DiagnosticCapture.redactKnownSecrets(thrown.getMessage());
            if (!Objects.equals(safe, thrown.getMessage())) {
                request.setAttribute("right-hand.diagnostics.originalError", thrown.getMessage());
                request.setAttribute("right-hand.diagnostics.safeError", safe);
            }
            throw thrown;
        } finally {
            boolean failed = result instanceof Map<?, ?> map
                    && map.get("code") instanceof Number code
                    && code.intValue() != 200
                    && code.intValue() != 0;
            capture.finish(context, result, error, failed, "server");
            if (context != null) request.setAttribute("right-hand.diagnostics.captured", Boolean.TRUE);
        }
    }

    private String requestId(HttpServletRequest request) {
        Object existing = request.getAttribute("right-hand.diagnostics.requestId");
        if (existing instanceof String id) return id;
        String id = DiagnosticCapture.validId(request.getHeader("X-RightHand-Request-ID"));
        request.setAttribute("right-hand.diagnostics.requestId", id);
        return id;
    }

    @Around(
            "execution(* cn.tolim.righthand.application.core.media.provider..*.submit(..)) || execution(* cn.tolim.righthand.application.core.media.provider..*.query(..)) || execution(* cn.tolim.righthand.application.core.media.provider..*.chatSync(..)) || execution(* cn.tolim.righthand.application.core.media.provider..*.streamChat(..)) || execution(* cn.tolim.righthand.application.core.tokendance.provider..*.submit(..)) || execution(* cn.tolim.righthand.application.core.tokendance.provider..*.query(..)) || execution(* cn.tolim.righthand.application.core.tokendance.provider..*.streamChat(..))")
    public Object provider(ProceedingJoinPoint point) throws Throwable {
        DiagnosticCapture.Context parent = DiagnosticCapture.current();
        DiagnosticCapture.Context context = capture.beginProvider(
                parent == null ? null : parent.requestId,
                Map.of(
                        "operation",
                        point.getSignature().toShortString(),
                        "parameters",
                        Arrays.asList(point.getArgs())));
        Object result = null;
        Throwable error = null;
        try {
            result = point.proceed();
            return result;
        } catch (Throwable thrown) {
            error = thrown;
            throw thrown;
        } finally {
            boolean failed = false;
            if (result instanceof ProviderSubmitResult submitted)
                failed = submitted.getProviderTaskId() == null
                        && submitted.getDirectUrl() == null
                        && submitted.getDirectText() == null
                        && submitted.getOssUrl() == null
                        && submitted.getAudioBase64() == null
                        && (submitted.getResultUrls() == null
                                || submitted.getResultUrls().isEmpty())
                        && submitted.getToolMessage() == null;
            if (failed && result instanceof ProviderSubmitResult submitted) {
                submitted.setRawResponse(DiagnosticCapture.publicFailureJson(submitted.getRawResponse()));
                submitted.setErrorDetailJson(DiagnosticCapture.publicFailureJson(submitted.getErrorDetailJson()));
            }
            if (context != null
                    && result instanceof ProviderSubmitResult submitted
                    && submitted.getProviderTaskId() != null) context.submitted = true;
            if (result instanceof ProviderTaskResult queried)
                failed = "FAILED".equals(queried.getStatus()) || Boolean.FALSE.equals(queried.getQuerySuccessful());
            if (failed && result instanceof ProviderTaskResult queried) {
                queried.setErrorMessage(DiagnosticCapture.redactKnownSecrets(queried.getErrorMessage()));
                queried.setRawErrorMessage(DiagnosticCapture.redactKnownSecrets(queried.getRawErrorMessage()));
                if (queried.getTaskError() != null) {
                    queried.getTaskError()
                            .setUserMessage(DiagnosticCapture.redactKnownSecrets(
                                    queried.getTaskError().getUserMessage()));
                    queried.getTaskError()
                            .setRawMessage(DiagnosticCapture.redactKnownSecrets(
                                    queried.getTaskError().getRawMessage()));
                }
            }
            capture.finish(context, result, error, failed, "provider");
        }
    }
}
