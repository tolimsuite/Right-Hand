package cn.tolim.righthand.communal.utils.file;

import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.constant.Constants;
import cn.tolim.righthand.communal.exception.file.FileNameLengthLimitExceededException;
import cn.tolim.righthand.communal.exception.file.FileSizeLimitExceededException;
import cn.tolim.righthand.communal.exception.file.InvalidExtensionException;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.communal.utils.uuid.Seq;
import cn.tolim.righthand.support.util.IdUtils;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.commons.io.FilenameUtils;
import org.springframework.web.multipart.MultipartFile;

public class FileUploadUtils {
    public static final long DEFAULT_MAX_SIZE = 50 * 1024 * 1024L;

    public static final int DEFAULT_FILE_NAME_LENGTH = 100;

    private static String defaultBaseDir = RightHandAppConfig.getProfile();

    public static void setDefaultBaseDir(String defaultBaseDir) {
        FileUploadUtils.defaultBaseDir = defaultBaseDir;
    }

    public static String getDefaultBaseDir() {
        return defaultBaseDir;
    }

    public static final String upload(MultipartFile file) throws IOException {
        try {
            return upload(getDefaultBaseDir(), file, MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION);
        } catch (Exception e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    public static final String upload(String baseDir, MultipartFile file) throws IOException {
        try {
            return upload(baseDir, file, MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION);
        } catch (Exception e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    public static final String upload(String baseDir, MultipartFile file, String[] allowedExtension)
            throws FileSizeLimitExceededException, IOException, FileNameLengthLimitExceededException,
                    InvalidExtensionException {
        return upload(baseDir, file, allowedExtension, false);
    }

    public static final String upload(
            String baseDir, MultipartFile file, String[] allowedExtension, boolean useCustomNaming)
            throws FileSizeLimitExceededException, IOException, FileNameLengthLimitExceededException,
                    InvalidExtensionException {
        int fileNameLength = Objects.requireNonNull(file.getOriginalFilename()).length();
        if (fileNameLength > FileUploadUtils.DEFAULT_FILE_NAME_LENGTH) {
            throw new FileNameLengthLimitExceededException(FileUploadUtils.DEFAULT_FILE_NAME_LENGTH);
        }

        assertAllowed(file, allowedExtension);

        String fileName = useCustomNaming ? uuidFilename(file) : extractFilename(file);

        String absPath = getAbsoluteFile(baseDir, fileName).getAbsolutePath();
        file.transferTo(Paths.get(absPath));
        return getPathFileName(baseDir, fileName);
    }

    public static final String extractFilename(MultipartFile file) {
        return StringUtils.format(
                "{}/{}_{}.{}",
                DateUtils.datePath(),
                FilenameUtils.getBaseName(file.getOriginalFilename()),
                Seq.getId(Seq.uploadSeqType),
                getExtension(file));
    }

    public static final String uuidFilename(MultipartFile file) {
        return StringUtils.format("{}/{}.{}", DateUtils.datePath(), IdUtils.fastSimpleUUID(), getExtension(file));
    }

    public static final File getAbsoluteFile(String uploadDir, String fileName) throws IOException {
        File desc = new File(uploadDir + File.separator + fileName);

        if (!desc.exists()) {
            if (!desc.getParentFile().exists()) {
                desc.getParentFile().mkdirs();
            }
        }
        return desc;
    }

    public static final String getPathFileName(String uploadDir, String fileName) throws IOException {
        int dirLastIndex = RightHandAppConfig.getProfile().length() + 1;
        String currentDir = StringUtils.substring(uploadDir, dirLastIndex);
        return Constants.RESOURCE_PREFIX + "/" + currentDir + "/" + fileName;
    }

    public static final void assertAllowed(MultipartFile file, String[] allowedExtension)
            throws FileSizeLimitExceededException, InvalidExtensionException {
        long size = file.getSize();
        if (size > DEFAULT_MAX_SIZE) {
            throw new FileSizeLimitExceededException(DEFAULT_MAX_SIZE / 1024 / 1024);
        }

        assertFileTypeAllowed(file, allowedExtension);
    }

    public static void assertFileTypeAllowed(MultipartFile file, String[] allowedExtension)
            throws InvalidExtensionException {
        String fileName = file.getOriginalFilename();
        String extension = getExtension(file);
        if (allowedExtension != null && !isAllowedExtension(extension, allowedExtension)) {
            if (allowedExtension == MimeTypeUtils.IMAGE_EXTENSION) {
                throw new InvalidExtensionException.InvalidImageExtensionException(
                        allowedExtension, extension, fileName);
            } else if (allowedExtension == MimeTypeUtils.FLASH_EXTENSION) {
                throw new InvalidExtensionException.InvalidFlashExtensionException(
                        allowedExtension, extension, fileName);
            } else if (allowedExtension == MimeTypeUtils.MEDIA_EXTENSION) {
                throw new InvalidExtensionException.InvalidMediaExtensionException(
                        allowedExtension, extension, fileName);
            } else if (allowedExtension == MimeTypeUtils.VIDEO_EXTENSION) {
                throw new InvalidExtensionException.InvalidVideoExtensionException(
                        allowedExtension, extension, fileName);
            } else {
                throw new InvalidExtensionException(allowedExtension, extension, fileName);
            }
        }

        assertMagicBytesMatch(file, extension, fileName);
    }

    private static final Map<String, byte[][]> MAGIC_BYTES = buildMagicBytesMap();

    private static Map<String, byte[][]> buildMagicBytesMap() {
        Map<String, byte[][]> map = new HashMap<>();
        map.put("png", new byte[][] {new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}});
        byte[] jpg = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
        map.put("jpg", new byte[][] {jpg});
        map.put("jpeg", new byte[][] {jpg});
        map.put("gif", new byte[][] {
            new byte[] {0x47, 0x49, 0x46, 0x38, 0x37, 0x61},
            new byte[] {0x47, 0x49, 0x46, 0x38, 0x39, 0x61}
        });
        map.put("bmp", new byte[][] {new byte[] {0x42, 0x4D}});
        map.put("webp", new byte[][] {new byte[] {0x52, 0x49, 0x46, 0x46}});
        map.put("pdf", new byte[][] {new byte[] {0x25, 0x50, 0x44, 0x46, 0x2D}});
        return map;
    }

    private static final List<String> NEEDS_MAGIC_CHECK =
            Arrays.asList("png", "jpg", "jpeg", "gif", "bmp", "webp", "pdf");

    private static void assertMagicBytesMatch(MultipartFile file, String extension, String fileName)
            throws InvalidExtensionException {
        if (extension == null) {
            return;
        }
        String ext = extension.toLowerCase();
        if (!NEEDS_MAGIC_CHECK.contains(ext)) {
            return;
        }
        byte[][] expected = MAGIC_BYTES.get(ext);
        if (expected == null || expected.length == 0) {
            return;
        }
        byte[] head;
        try (InputStream is = file.getInputStream()) {
            head = is.readNBytes(16);
        } catch (IOException e) {
            throw new InvalidExtensionException(new String[] {ext}, ext, fileName);
        }
        for (byte[] sig : expected) {
            if (head.length >= sig.length) {
                boolean match = true;
                for (int i = 0; i < sig.length; i++) {
                    if (head[i] != sig[i]) {
                        match = false;
                        break;
                    }
                }
                if (match) {
                    return;
                }
            }
        }
        throw new InvalidExtensionException(new String[] {ext}, ext, fileName);
    }

    public static final boolean isAllowedExtension(String extension, String[] allowedExtension) {
        for (String str : allowedExtension) {
            if (str.equalsIgnoreCase(extension)) {
                return true;
            }
        }
        return false;
    }

    public static final String getExtension(MultipartFile file) {
        String extension = FilenameUtils.getExtension(file.getOriginalFilename());
        if (StringUtils.isEmpty(extension)) {
            extension = MimeTypeUtils.getExtension(Objects.requireNonNull(file.getContentType()));
        }
        return extension;
    }
}
