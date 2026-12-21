package cn.tolim.righthand.support.crypto;

import cn.tolim.righthand.support.exception.ApiCryptoException;
import cn.tolim.righthand.support.i18n.Messages;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public final class GzipUtils {

    private GzipUtils() {}

    public static byte[] compress(byte[] data) {
        if (data == null || data.length == 0) {
            return new byte[0];
        }
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream(Math.max(64, data.length / 2));
                GZIPOutputStream gzip = new GZIPOutputStream(bos)) {
            gzip.write(data);
            gzip.finish();
            return bos.toByteArray();
        } catch (Exception e) {
            throw new ApiCryptoException(Messages.get("error.support.crypto.gzip_utils.1"), e);
        }
    }

    public static byte[] decompress(byte[] data) {
        if (data == null || data.length == 0) {
            return new byte[0];
        }
        try (ByteArrayInputStream bis = new ByteArrayInputStream(data);
                GZIPInputStream gzip = new GZIPInputStream(bis);
                ByteArrayOutputStream bos = new ByteArrayOutputStream(data.length * 2)) {
            byte[] buffer = new byte[4096];
            int len;
            while ((len = gzip.read(buffer)) != -1) {
                bos.write(buffer, 0, len);
            }
            return bos.toByteArray();
        } catch (Exception e) {
            throw new ApiCryptoException(Messages.get("error.support.crypto.gzip_utils.2"), e);
        }
    }
}
