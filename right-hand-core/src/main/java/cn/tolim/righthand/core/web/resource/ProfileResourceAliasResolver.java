package cn.tolim.righthand.core.web.resource;

import jakarta.servlet.http.HttpServletRequest;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.StringJoiner;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.resource.ResourceResolver;
import org.springframework.web.servlet.resource.ResourceResolverChain;
import org.springframework.web.util.UriUtils;

public class ProfileResourceAliasResolver implements ResourceResolver {

    private static final char COLON = ':';
    private static final char FULLWIDTH_COLON = '\uFF1A';

    private final boolean windowsPlatform;

    public ProfileResourceAliasResolver() {
        this(File.separatorChar == '\\');
    }

    public ProfileResourceAliasResolver(boolean windowsPlatform) {
        this.windowsPlatform = windowsPlatform;
    }

    @Override
    public Resource resolveResource(
            HttpServletRequest request,
            String requestPath,
            List<? extends Resource> locations,
            ResourceResolverChain chain) {
        Resource resource = chain.resolveResource(request, requestPath, locations);
        if (resource != null) {
            return resource;
        }
        return aliasPath(requestPath)
                .map(path -> chain.resolveResource(request, path, locations))
                .orElse(null);
    }

    @Override
    public String resolveUrlPath(String resourcePath, List<? extends Resource> locations, ResourceResolverChain chain) {
        String urlPath = chain.resolveUrlPath(resourcePath, locations);
        if (urlPath != null) {
            return urlPath;
        }
        return aliasPath(resourcePath)
                .map(path -> chain.resolveUrlPath(path, locations))
                .orElse(null);
    }

    Optional<String> aliasPath(String requestPath) {
        if (!windowsPlatform || requestPath == null || requestPath.isEmpty()) {
            return Optional.empty();
        }
        String lowerCasePath = requestPath.toLowerCase(Locale.ROOT);
        if (lowerCasePath.contains("%2f") || lowerCasePath.contains("%5c")) {
            return Optional.empty();
        }
        String decodedPath;
        try {
            decodedPath = UriUtils.decode(requestPath, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
        if (!isSafeRelativePath(decodedPath) || decodedPath.indexOf(COLON) < 0) {
            return Optional.empty();
        }
        String[] segments = decodedPath.split("/", -1);
        StringJoiner aliasPath = new StringJoiner("/");
        for (String segment : segments) {
            aliasPath.add(UriUtils.encodePathSegment(segment.replace(COLON, FULLWIDTH_COLON), StandardCharsets.UTF_8));
        }
        return Optional.of(aliasPath.toString());
    }

    private static boolean isSafeRelativePath(String decodedPath) {
        if (decodedPath.isEmpty()
                || decodedPath.startsWith("/")
                || decodedPath.indexOf('\\') >= 0
                || decodedPath.indexOf('\0') >= 0) {
            return false;
        }
        String probe = decodedPath;
        for (int pass = 0; pass < 3; pass++) {
            for (String segment : probe.split("/", -1)) {
                if (segment.equals(".") || segment.equals("..")) {
                    return false;
                }
            }
            if (probe.indexOf('%') < 0) {
                return true;
            }
            try {
                probe = UriUtils.decode(probe, StandardCharsets.UTF_8);
            } catch (IllegalArgumentException ex) {
                return false;
            }
            if (probe.indexOf('\\') >= 0 || probe.indexOf('\0') >= 0) {
                return false;
            }
        }
        return false;
    }
}
