package cn.tolim.righthand.communal.moderation.util;

import cn.tolim.righthand.communal.integration.image.ManagedImageIO;
import cn.tolim.righthand.support.i18n.Messages;
import java.awt.Color;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.MediaTracker;
import java.awt.Toolkit;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ImageNormalizer {
    private ImageNormalizer() {}

    public static byte[] normalizeToJpeg(byte[] raw) {
        if (Objects.isNull(raw) || raw.length == 0) {
            return raw;
        }
        BufferedImage src = decode(raw);
        if (Objects.isNull(src)) {
            log.warn(Messages.get("log.communal.moderation.util.image_normalizer.1", raw.length));
            return raw;
        }
        BufferedImage rgb = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, src.getWidth(), src.getHeight());
            g.drawImage(src, 0, 0, null);
        } finally {
            g.dispose();
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(8192, raw.length / 4));
            if (!ManagedImageIO.write(rgb, "jpg", out)) {
                log.warn(Messages.get("log.communal.moderation.util.image_normalizer.2"));
                return raw;
            }
            return out.toByteArray();
        } catch (Exception e) {
            log.warn(Messages.get("log.communal.moderation.util.image_normalizer.3", e.getMessage()));
            return raw;
        }
    }

    private static BufferedImage decode(byte[] bytes) {
        try {
            BufferedImage img = ManagedImageIO.read(new ByteArrayInputStream(bytes));
            if (Objects.nonNull(img)) {
                return img;
            }
        } catch (Exception e) {
            log.debug(Messages.get("log.communal.moderation.util.image_normalizer.4", e.getMessage()));
        }
        PrintStream origErr = System.err;
        try {
            System.setErr(new PrintStream(new java.io.OutputStream() {
                @Override
                public void write(int b) {}
            }));
            Image awt = Toolkit.getDefaultToolkit().createImage(bytes);
            MediaTracker tracker = new MediaTracker(new Container() {
                private static final long serialVersionUID = 1L;
            });
            tracker.addImage(awt, 0);
            try {
                tracker.waitForAll();
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
            int w = awt.getWidth(null);
            int h = awt.getHeight(null);
            if (w <= 0 || h <= 0) {
                return null;
            }
            BufferedImage buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = buf.createGraphics();
            try {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, w, h);
                g.drawImage(awt, 0, 0, null);
            } finally {
                g.dispose();
            }
            return buf;
        } catch (Exception e) {
            log.warn(Messages.get("log.communal.moderation.util.image_normalizer.5", e.getMessage()));
            return null;
        } finally {
            System.setErr(origErr);
        }
    }
}
