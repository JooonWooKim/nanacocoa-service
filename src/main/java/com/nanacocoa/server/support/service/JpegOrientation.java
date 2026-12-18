package com.nanacocoa.server.support.service;

import java.awt.geom.AffineTransform;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Read only the primary image orientation. Never follow EXIF subdirectories or thumbnail offsets. */
final class JpegOrientation {
    private JpegOrientation() {}

    static int read(byte[] jpeg) {
        ByteBuffer input = ByteBuffer.wrap(jpeg);
        input.position(2); // SOI was checked by InquiryImage.
        while (input.hasRemaining() && input.get() == (byte) 0xff) {
            int marker;
            do {
                if (!input.hasRemaining()) return 1;
                marker = Byte.toUnsignedInt(input.get());
            } while (marker == 0xff);
            if (marker == 0xda || marker == 0xd9) break; // Start of scan or end of image
            if (marker == 0x01 || (marker >= 0xd0 && marker <= 0xd7)) continue;
            if (input.remaining() < 2) break;
            int size = Short.toUnsignedInt(input.getShort()) - 2;
            if (size < 0 || size > input.remaining()) break;
            int start = input.position();
            if (marker == 0xe1 && size >= 14 && input.getInt(start) == 0x45786966
                    && input.getShort(start + 4) == 0) { // Exif followed by two zero bytes
                return fromTiff(input.slice(start + 6, size - 6));
            }
            input.position(start + size);
        }
        return 1;
    }

    private static int fromTiff(ByteBuffer tiff) {
        int order = tiff.getShort();
        if (order == 0x4949) tiff.order(ByteOrder.LITTLE_ENDIAN);
        else if (order != 0x4d4d) return 1;
        if (tiff.getShort() != 42) return 1;
        int offset = tiff.getInt();
        if (offset < 8 || offset > tiff.limit() - 2) return 1;
        tiff.position(offset);
        int entries = Short.toUnsignedInt(tiff.getShort());
        for (int i = 0; i < entries && tiff.remaining() >= 12; i++) {
            int start = tiff.position();
            if (tiff.getShort() == 0x0112 && tiff.getShort() == 3 && tiff.getInt() == 1) {
                int value = tiff.getShort();
                return value >= 1 && value <= 8 ? value : 1;
            }
            tiff.position(start + 12);
        }
        return 1;
    }

    static AffineTransform transform(int orientation, int width, int height) {
        return switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, width, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, width, height);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, height);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, height, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, height, width);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, width);
            default -> new AffineTransform();
        };
    }
}
