package com.nanacocoa.server.products.storage;

import com.nanacocoa.server.common.exception.NanacocoaException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.web.MockMultipartFile;

import static com.nanacocoa.server.common.exception.ErrorCode.PRODUCT_IMAGE_UPLOAD_FAILED;
import static org.assertj.core.api.Assertions.*;

class LocalProductImageStorageTest {
    @TempDir Path dir;
    private final String url = "https://shop.example.test/product-images";
    private final MockMultipartFile file = new MockMultipartFile("image", "../bad.jpg", "image/jpeg", new byte[]{1,2,3});
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ProductImageStorageConfig.class, LocalProductImageStorage.class)
            .withPropertyValues("product-image.storage-mode=local");

    @Test
    void requiresBothSettings() {
        for (String property : new String[]{"product-image.local-dir=" + dir, "product-image.public-base-url=" + url}) {
            runner.withPropertyValues(property).run(ctx -> assertThat(ctx.getStartupFailure())
                    .hasRootCauseInstanceOf(IllegalStateException.class)
                    .hasStackTraceContaining("PRODUCT_IMAGE_LOCAL_DIR"));
        }
    }

    @Test
    void publishesAndDeletesOnlyGeneratedKeys() {
        runner.withPropertyValues("product-image.local-dir=" + dir, "product-image.public-base-url=" + url + "/")
                .run(ctx -> {
                    var storage = ctx.getBean(ProductImageStorage.class);
                    for (var format : ProductImageFormat.values()) {
                        var saved = storage.upload(file, format);
                        String key = saved.objectKey();
                        assertThat(key).matches("products/[0-9]{4}/[0-9]{2}/[0-9a-f-]{36}[.]" + format.getExtension());
                        assertThat(saved.publicUrl()).isEqualTo(url + "/" + key);
                        Path path = dir.resolve(key);
                        storage.delete("products/../" + key);
                        storage.delete(path.toString());
                        assertThat(Files.readAllBytes(path)).isEqualTo(file.getBytes());
                        storage.delete(key);
                        assertThat(path.getParent()).isEmptyDirectory();
                    }
                });
    }

    @Test
    void rejectsSymlinkEscapeAndCleansFailedWrites() throws IOException {
        Path base = dir.resolve("base");
        var settings = new ProductImageProperties();
        settings.setPublicBaseUrl(url);
        var storage = new LocalProductImageStorage(base, settings);
        var broken = new MockMultipartFile("image", new byte[1]) {
            @Override public java.io.InputStream getInputStream() throws IOException { throw new IOException(); }
        };
        assertThatThrownBy(() -> storage.upload(broken, ProductImageFormat.PNG))
                .isInstanceOfSatisfying(NanacocoaException.class, e -> assertThat(e.getErrorCode()).isEqualTo(PRODUCT_IMAGE_UPLOAD_FAILED));
        try (var paths = Files.walk(base)) {
            assertThat(paths.filter(Files::isRegularFile)).isEmpty();
        }
        var saved = storage.upload(file, ProductImageFormat.PNG);
        Path outside = dir.resolve("outside");
        Files.move(base.resolve("products"), outside);
        Files.createSymbolicLink(base.resolve("products"), outside);
        storage.delete(saved.objectKey());
        assertThat(base.resolve(saved.objectKey())).exists();
        assertThatThrownBy(() -> storage.upload(file, ProductImageFormat.PNG)).isInstanceOf(NanacocoaException.class);
    }
}
