package com.nanacocoa.server.support.service;

import com.nanacocoa.server.common.exception.NanacocoaException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.springframework.web.multipart.MultipartFile;

import static com.nanacocoa.server.common.exception.ErrorCode.SUPPORT_IMAGE_INVALID;
import static com.nanacocoa.server.common.exception.ErrorCode.SUPPORT_IMAGE_TOO_LARGE;

final class InquiryImage {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final byte[] PNG = HexFormat.of().parseHex("89504e470d0a1a0a");
    private static final byte[] JPEG = HexFormat.of().parseHex("ffd8ff");
    private static final int MAX_SIDE = 4096;
    private static final long MAX_PIXELS = 8_000_000;

    record Prepared(String mediaType, String sourceSha256, byte[] content) {}

    private InquiryImage() {}

    static Prepared prepare(MultipartFile file) {
        if (file.getSize() > MAX_BYTES) throw new NanacocoaException(SUPPORT_IMAGE_TOO_LARGE);
        try (var upload = file.getInputStream()) {
            byte[] original = upload.readNBytes(MAX_BYTES + 1);
            if (original.length > MAX_BYTES) throw new NanacocoaException(SUPPORT_IMAGE_TOO_LARGE);
            byte[] signature;
            if ("image/png".equalsIgnoreCase(file.getContentType())) signature = PNG;
            else if ("image/jpeg".equalsIgnoreCase(file.getContentType())) signature = JPEG;
            else throw new NanacocoaException(SUPPORT_IMAGE_INVALID);
            if (original.length < signature.length ||
                    !Arrays.equals(original, 0, signature.length, signature, 0, signature.length)) {
                throw new NanacocoaException(SUPPORT_IMAGE_INVALID);
            }
            return decode(original);
        } catch (IOException | IllegalArgumentException invalid) {
            throw new NanacocoaException(SUPPORT_IMAGE_INVALID);
        }
    }

    private static Prepared decode(byte[] original) throws IOException {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(original))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new NanacocoaException(SUPPORT_IMAGE_INVALID);
            var reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!format.equals("png") && !format.equals("jpeg")) throw new NanacocoaException(SUPPORT_IMAGE_INVALID);
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > MAX_SIDE || height > MAX_SIDE || (long) width * height > MAX_PIXELS) {
                    throw new NanacocoaException(SUPPORT_IMAGE_INVALID);
                }
                var warning = new AtomicBoolean();
                reader.addIIOReadWarningListener((source, message) -> warning.set(true));
                BufferedImage decoded = reader.read(0);
                if (decoded == null || warning.get()) throw new NanacocoaException(SUPPORT_IMAGE_INVALID);
                int orientation = format.equals("jpeg") ? JpegOrientation.read(original) : 1;
                byte[] content = encode(decoded, format, orientation);
                return new Prepared("image/" + format, sha256(original), content);
            } finally {
                reader.dispose();
            }
        }
    }

    private static byte[] encode(BufferedImage decoded, String format, int orientation) throws IOException {
        int mode = format.equals("png") && decoded.getColorModel().hasAlpha()
                ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        int width = decoded.getWidth(), height = decoded.getHeight();
        boolean swap = orientation >= 5;
        BufferedImage normalized = new BufferedImage(swap ? height : width, swap ? width : height, mode);
        var canvas = normalized.createGraphics();
        try {
            canvas.drawImage(decoded, JpegOrientation.transform(orientation, width, height), null);
        } finally {
            canvas.dispose();
        }
        var bytes = new ByteArrayOutputStream();
        try (var output = new MemoryCacheImageOutputStream(bytes)) {
            if (!ImageIO.write(normalized, format, output)) throw new NanacocoaException(SUPPORT_IMAGE_INVALID);
        }
        if (bytes.size() > MAX_BYTES) throw new NanacocoaException(SUPPORT_IMAGE_TOO_LARGE);
        return bytes.toByteArray();
    }

    private static String sha256(byte[] input) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input));
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime", unavailable);
        }
    }
}
