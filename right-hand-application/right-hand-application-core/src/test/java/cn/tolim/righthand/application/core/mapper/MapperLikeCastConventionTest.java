package cn.tolim.righthand.application.core.mapper;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.xml.sax.InputSource;

class MapperLikeCastConventionTest {

    private static final Pattern UNTYPED_LIKE_CONCAT =
            Pattern.compile("(?i)concat\\(\\s*'%'\\s*,\\s*#\\{[^}]+}\\s*,\\s*'%'\\s*\\)");
    private static final Pattern CAST_LIKE_CONCAT = Pattern.compile(
            "(?i)concat\\(\\s*'%'\\s*,\\s*CAST\\(\\s*#\\{[^}]+}\\s+AS\\s+VARCHAR\\s*\\)\\s*,\\s*'%'\\s*\\)");

    @Test
    void allLikeConcatParametersAreCastToVarchar() throws Exception {
        Path root = findRepoRoot();
        List<Path> mapperFiles = new ArrayList<>();
        for (String module : List.of(
                "right-hand-application",
                "right-hand-mgt",
                "right-hand-consumer",
                "right-hand-core",
                "right-hand-communal")) {
            Path moduleRoot = root.resolve(module);
            if (!Files.isDirectory(moduleRoot)) {
                continue;
            }
            try (Stream<Path> paths = Files.walk(moduleRoot)) {
                paths.filter(Files::isRegularFile)
                        .filter(path -> !path.toString().replace('\\', '/').contains("/build/"))
                        .filter(this::isMapperSource)
                        .forEach(mapperFiles::add);
            }
        }
        assertFalse(mapperFiles.isEmpty(), "mapper source files should be discoverable");
        assertTrue(
                mapperFiles.stream()
                        .anyMatch(file -> file.getFileName().toString().equals("SysUserMapper.xml")),
                "SysUserMapper.xml should be included");

        int castCount = 0;
        for (Path file : mapperFiles) {
            String text = Files.readString(file);
            Matcher untyped = UNTYPED_LIKE_CONCAT.matcher(text);
            if (untyped.find()) {
                throw new AssertionError(
                        relative(root, file) + " still contains an untyped LIKE concat parameter: " + untyped.group());
            }
            Matcher cast = CAST_LIKE_CONCAT.matcher(text);
            while (cast.find()) {
                castCount++;
            }
            if (file.getFileName().toString().endsWith(".xml")) {
                assertWellFormedXml(file, text);
            }
        }
        assertTrue(
                castCount >= 52, "expected all LIKE concat parameters to use CAST(... AS VARCHAR), got " + castCount);

        String sysUserMapper = Files.readString(
                root.resolve(
                        "right-hand-application/right-hand-application-core/src/main/resources/mapper/system/SysUserMapper.xml"));
        assertTrue(sysUserMapper.contains("concat('%', CAST(#{userName} AS VARCHAR), '%')"));
        assertTrue(sysUserMapper.contains("concat('%', CAST(#{phonenumber} AS VARCHAR), '%')"));
    }

    private boolean isMapperSource(Path file) {
        String normalized = file.toString().replace('\\', '/');
        if (normalized.contains("/src/main/resources/mapper/") && normalized.endsWith(".xml")) {
            return true;
        }
        return normalized.endsWith(
                "/right-hand-application-core/src/main/java/cn/tolim/righthand/application/core/canvas/model/mapper/CanvasModelLibraryMapper.java");
    }

    private void assertWellFormedXml(Path file, String text) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setValidating(false);
        factory.setNamespaceAware(false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        assertNotNull(
                factory.newDocumentBuilder().parse(new InputSource(new StringReader(text))),
                "mapper XML should parse: " + relative(findRepoRoot(), file));
    }

    private Path findRepoRoot() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null && !Files.exists(current.resolve("settings.gradle"))) {
            current = current.getParent();
        }
        assertNotNull(current, "repository root containing settings.gradle not found");
        return current;
    }

    private String relative(Path root, Path file) {
        return root.relativize(file).toString().replace('\\', '/');
    }
}
