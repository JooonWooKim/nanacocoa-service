package com.nanacocoa.server.products.storage;

import com.nanacocoa.server.common.exception.NanacocoaException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import static com.nanacocoa.server.common.exception.ErrorCode.PRODUCT_IMAGE_UPLOAD_FAILED;

@Component
@ConditionalOnProperty(prefix = "product-image", name = "storage-mode", havingValue = "local")
public class LocalProductImageStorage implements ProductImageStorage {
    private static final Logger log = LoggerFactory.getLogger(LocalProductImageStorage.class);
    private static final Pattern KEY = Pattern.compile("products/[0-9]{4}/(?:0[1-9]|1[0-2])/"
            + "[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}[.](jpg|png|webp)");
    private final Path base;
    private final String publicBase;

    public LocalProductImageStorage(@Qualifier("productImageDirectory") Path base, ProductImageProperties properties) {
        this.base = base;
        this.publicBase = properties.getPublicBaseUrl().replaceAll("/+$", "");
    }

    private Path resolve(String key, boolean create) throws IOException {
        Path target = base.resolve(key).normalize();
        if (!target.startsWith(base) || Files.isSymbolicLink(base)) throw new IOException();
        if (create) Files.createDirectories(base);
        Path dir = base;
        for (Path part : base.relativize(target.getParent())) {
            dir = dir.resolve(part);
            if (create && !Files.exists(dir, LinkOption.NOFOLLOW_LINKS)) {
                try {
                    Files.createDirectory(dir);
                    Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwxr-x---"));
                } catch (FileAlreadyExistsException concurrentUpload) {
                    // 동시에 같은 월 경로를 만든 경우에도 아래에서 실제 디렉터리인지 확인한다.
                }
            }
            if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) throw new IOException();
        }
        return target;
    }

    @Override
    public StoredProductImage upload(MultipartFile image, ProductImageFormat format) {
        var today = LocalDate.now();
        String key = String.format(Locale.ROOT, "products/%04d/%02d/%s.%s",
                today.getYear(), today.getMonthValue(), UUID.randomUUID(), format.getExtension());
        try {
            Path target = resolve(key, true);
            Path temp = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
            try {
                try (var in = image.getInputStream(); var out = Files.newOutputStream(temp)) {
                    in.transferTo(out);
                }
                Files.setPosixFilePermissions(temp, PosixFilePermissions.fromString("rw-r-----"));
                // Linux ATOMIC_MOVE는 기존 파일을 교체할 수 있어 link 후 임시 이름만 제거한다.
                Files.createLink(target, temp);
                return new StoredProductImage(key, publicBase + "/" + key);
            } finally {
                remove(temp, key);
            }
        } catch (IOException | UnsupportedOperationException e) {
            throw new NanacocoaException(PRODUCT_IMAGE_UPLOAD_FAILED);
        }
    }

    @Override
    public void delete(String key) {
        if (key == null || !KEY.matcher(key).matches()) return;
        try {
            remove(resolve(key, false), key);
        } catch (IOException e) {
            log.error("상품 이미지 삭제 실패 objectKey={}", key);
        }
    }

    private void remove(Path path, String key) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.error("상품 이미지 삭제 실패 objectKey={}", key);
        }
    }
}
