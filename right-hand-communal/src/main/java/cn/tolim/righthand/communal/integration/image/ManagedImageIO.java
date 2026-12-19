package cn.tolim.righthand.communal.integration.image;

import cn.tolim.righthand.communal.config.RightHandAppConfig;
import java.awt.image.BufferedImage;
import java.awt.image.RenderedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import javax.imageio.ImageIO;
import javax.imageio.stream.ImageInputStream;

public final class ManagedImageIO {
    private ManagedImageIO() {}

    private static void configureCache() throws IOException {
        ImageIO.setCacheDirectory(Files.createDirectories(
                        RightHandAppConfig.getTemporaryDirectory().resolve("imageio"))
                .toFile());
    }

    public static ImageInputStream createImageInputStream(Object input) throws IOException {
        configureCache();
        return ImageIO.createImageInputStream(input);
    }

    public static BufferedImage read(InputStream input) throws IOException {
        configureCache();
        return ImageIO.read(input);
    }

    public static boolean write(RenderedImage image, String format, OutputStream output) throws IOException {
        configureCache();
        return ImageIO.write(image, format, output);
    }
}
