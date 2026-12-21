package cn.tolim.righthand.application.core.canvas.runtime;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.assistant.scope.AssistantContextLimits;
import cn.tolim.righthand.application.core.assistant.source.parser.DocxSourceDocumentParser;
import cn.tolim.righthand.application.core.assistant.source.parser.PdfSourceDocumentParser;
import cn.tolim.righthand.application.core.assistant.source.parser.Utf8TextSourceDocumentParser;
import cn.tolim.righthand.application.core.assistant.source.service.SourceDocumentParser;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.CanvasResource;
import cn.tolim.righthand.application.core.canvas.service.CanvasPlainText;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.integration.oss.config.OssConfigManager;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class CanvasStoredTextResourceReader {
    private static final int FETCH_TIMEOUT_MS = 8_000;
    private static final int MAX_CONTAINER_SOURCE_BYTES = 10 * 1024 * 1024;

    private final OssTemplate ossTemplate;
    private final OssConfigManager ossConfigManager;
    private final MediaUrlResolver mediaUrlResolver;
    private final AssistantContextLimits contextLimits;
    private final Utf8TextSourceDocumentParser utf8TextParser;
    private final DocxSourceDocumentParser docxParser;
    private final PdfSourceDocumentParser pdfParser;

    public boolean supports(CanvasResource resource) {
        return resource != null
                && "DOCUMENT".equals(resource.getMediaType())
                && documentType(resource.getMimeType()) != null;
    }

    public String read(CanvasResource resource) {
        if (!supports(resource) || StrUtil.isBlank(resource.getStorageUrl())) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.runtime.canvas_stored_text_resource_reader.1"));
        }
        DocumentType type = documentType(resource.getMimeType());
        if (type == null)
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.runtime.canvas_stored_text_resource_reader.2"));
        int sourceLimit = type.compressedContainer() ? MAX_CONTAINER_SOURCE_BYTES : contextLimits.maxContextBytes();
        long declaredSize = resource.getFileSize() == null ? -1L : resource.getFileSize();
        if (declaredSize < 1)
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.runtime.canvas_stored_text_resource_reader.3"));
        if (declaredSize > sourceLimit)
            throw new AssistantServiceException(
                    HttpStatus.UNPROCESSABLE_ENTITY.value(),
                    type.compressedContainer() ? "ASSISTANT_REFERENCE_DOCUMENT_LIMIT" : "ASSISTANT_CONTEXT_TOO_LARGE",
                    Messages.get("error.application_core.canvas.runtime.canvas_stored_text_resource_reader.4"),
                    Map.of("actualBytes", declaredSize, "maxBytes", sourceLimit, "overflowPolicy", "REJECT"));
        byte[] bytes = readStored(resource.getStorageUrl(), sourceLimit);
        String text;
        SourceDocumentParser parser = switch (type) {
            case TEXT, MARKDOWN -> utf8TextParser;
            case DOCX -> docxParser;
            case PDF -> pdfParser;
        };
        String separator = type == DocumentType.PDF ? "\n\n" : "";
        text = parser.parse(bytes, Set.of()).stream()
                .map(part -> part.content() == null ? "" : part.content())
                .collect(Collectors.joining(separator));
        text = CanvasPlainText.lineFeeds(text);
        if (StrUtil.isBlank(text)) {
            if (type == DocumentType.PDF) return null;
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.runtime.canvas_stored_text_resource_reader.5"));
        }
        int actualBytes = text.getBytes(StandardCharsets.UTF_8).length;
        if (actualBytes > contextLimits.maxContextBytes())
            throw new AssistantServiceException(
                    HttpStatus.UNPROCESSABLE_ENTITY.value(),
                    "ASSISTANT_CONTEXT_TOO_LARGE",
                    Messages.get(
                            "error.application_core.canvas.runtime.canvas_assistant_context_reference_projector.1"),
                    Map.of(
                            "actualBytes",
                            actualBytes,
                            "maxBytes",
                            contextLimits.maxContextBytes(),
                            "overflowPolicy",
                            "REJECT"));
        return text;
    }

    private byte[] readStored(String storedUrl, int sourceLimit) {
        if (!mediaUrlResolver.isSiteMediaUrl(storedUrl))
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.runtime.canvas_stored_text_resource_reader.6"));
        OssProperties settings = ossConfigManager.getOssProperties();
        if (settings != null && "local".equalsIgnoreCase(settings.getUploadMode())) {
            String relative = mediaUrlResolver.toRelativePath(storedUrl);
            if (relative == null || !relative.startsWith("/profile/") || relative.contains("..")) {
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.runtime.canvas_stored_text_resource_reader.7"));
            }
            try {
                Path root = Path.of(RightHandAppConfig.getProfile()).toRealPath();
                Path path =
                        root.resolve(relative.substring("/profile/".length())).toRealPath();
                if (!path.startsWith(root) || !Files.isRegularFile(path)) throw new IOException("invalid path");
                try (InputStream input = Files.newInputStream(path)) {
                    return readLimited(input, sourceLimit);
                }
            } catch (IOException error) {
                log.error(
                        Messages.get(
                                "log.application_core.canvas.runtime.canvas_stored_text_resource_reader.1", storedUrl),
                        error);
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.runtime.canvas_stored_text_resource_reader.8"));
            }
        }
        String signed = ossTemplate.getSignedUrl(mediaUrlResolver.toFullUrl(storedUrl), 120);
        try {
            URI uri = URI.create(signed);
            if (!Set.of("http", "https").contains(uri.getScheme())
                    || uri.getHost() == null
                    || uri.getUserInfo() != null
                    || uri.getFragment() != null) {
                throw new IOException("invalid signed URL");
            }
            HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
            try {
                connection.setConnectTimeout(FETCH_TIMEOUT_MS);
                connection.setReadTimeout(FETCH_TIMEOUT_MS);
                connection.setInstanceFollowRedirects(false);
                if (connection.getContentLengthLong() > sourceLimit) tooLarge(sourceLimit);
                if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                    throw new IOException("invalid source response");
                }
                try (InputStream input = connection.getInputStream()) {
                    return readLimited(input, sourceLimit);
                }
            } finally {
                connection.disconnect();
            }
        } catch (AssistantServiceException known) {
            throw known;
        } catch (Exception error) {
            log.error(
                    Messages.get("log.application_core.canvas.runtime.canvas_stored_text_resource_reader.2", storedUrl),
                    error);
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.runtime.canvas_stored_text_resource_reader.8"));
        }
    }

    private byte[] readLimited(InputStream input, int sourceLimit) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (bytes.size() + read > sourceLimit) tooLarge(sourceLimit);
            bytes.write(buffer, 0, read);
        }
        if (bytes.size() == 0) throw new IOException("empty source");
        return bytes.toByteArray();
    }

    private void tooLarge(int sourceLimit) {
        throw new AssistantServiceException(
                HttpStatus.UNPROCESSABLE_ENTITY.value(),
                sourceLimit == MAX_CONTAINER_SOURCE_BYTES
                        ? "ASSISTANT_REFERENCE_DOCUMENT_LIMIT"
                        : "ASSISTANT_CONTEXT_TOO_LARGE",
                Messages.get("error.application_core.canvas.runtime.canvas_stored_text_resource_reader.4"),
                Map.of("maxBytes", sourceLimit, "overflowPolicy", "REJECT"));
    }

    private DocumentType documentType(String mimeType) {
        if (mimeType == null) return null;
        String normalized = mimeType.toLowerCase(Locale.ROOT);
        int parameter = normalized.indexOf(';');
        if (parameter >= 0) normalized = normalized.substring(0, parameter);
        normalized = normalized.trim();
        return switch (normalized) {
            case "text/plain" -> DocumentType.TEXT;
            case "text/markdown" -> DocumentType.MARKDOWN;
            case "application/pdf" -> DocumentType.PDF;
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> DocumentType.DOCX;
            default -> null;
        };
    }

    private enum DocumentType {
        TEXT(false),
        MARKDOWN(false),
        PDF(true),
        DOCX(true);

        private final boolean compressedContainer;

        DocumentType(boolean compressedContainer) {
            this.compressedContainer = compressedContainer;
        }

        private boolean compressedContainer() {
            return compressedContainer;
        }
    }
}
