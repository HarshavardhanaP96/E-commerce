package com.sixpack.storage.infra.local;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sixpack.shared.ApiException;
import com.sixpack.shared.tenant.TenantContext;
import com.sixpack.shared.tenant.TenantQuotas;
import com.sixpack.shared.tenant.TenantRef;
import com.sixpack.storage.TestImages;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalFileStorageImagesTest {

    private static final TenantRef TENANT = new TenantRef("0123456789abcdef01234567", "t");

    @TempDir
    Path dir;
    long maxBytes = Long.MAX_VALUE;
    LocalFileStorage storage;

    @BeforeEach
    void setUp() {
        TenantQuotas quotas = new TenantQuotas() {
            public int maxProducts() {
                return 100;
            }

            public long maxUploadBytes() {
                return maxBytes;
            }

            public int requestsPerMinute() {
                return 100;
            }
        };
        storage = new LocalFileStorage(new StorageProperties(dir.toString()), quotas);
    }

    /** Noisy picture so JPEG cannot squeeze it to nothing. */
    static BufferedImage picture(int w, int h, int type) {
        BufferedImage img = new BufferedImage(w, h, type);
        Graphics2D g = img.createGraphics();
        g.setPaint(new GradientPaint(0, 0, Color.ORANGE, w, h, Color.BLUE));
        g.fillRect(0, 0, w, h);
        Random r = new Random(1);
        for (int i = 0; i < 400; i++) {
            g.setColor(new Color(r.nextInt(256), r.nextInt(256), r.nextInt(256)));
            g.fillOval(r.nextInt(w), r.nextInt(h), 20 + r.nextInt(80), 20 + r.nextInt(80));
        }
        g.dispose();
        return img;
    }

    static byte[] encode(BufferedImage img, String format) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, format, out);
        return out.toByteArray();
    }

    Path file(String publicPath) {
        return dir.resolve(publicPath.substring("uploads/".length()));
    }

    BufferedImage read(String publicPath) throws IOException {
        return ImageIO.read(file(publicPath).toFile());
    }

    static String sibling(String path, int size) {
        return path.replace("-1600.", "-" + size + ".");
    }

    @Test
    void largeJpegIsStoredAsThreeSmallerSizes() throws Exception {
        byte[] input = encode(picture(3000, 2000, BufferedImage.TYPE_INT_RGB), "jpg");

        String path = storage.storeImage(input);

        assertThat(path).endsWith("-1600.jpg");
        StringBuilder sizes = new StringBuilder("input=" + input.length);
        for (int size : new int[] {1600, 960, 480}) {
            String p = sibling(path, size);
            BufferedImage img = read(p);
            assertThat(Math.max(img.getWidth(), img.getHeight())).isEqualTo(size);
            long bytes = Files.size(file(p));
            assertThat(bytes).isLessThan(input.length);
            sizes.append(' ').append(size).append('=').append(bytes);
        }
        System.out.println("MEASURED " + sizes);
    }

    @Test
    void pngWithAlphaStaysPng() throws Exception {
        BufferedImage img = new BufferedImage(1000, 800, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.RED);
        g.fillOval(100, 100, 600, 600);
        g.dispose();

        String path = storage.storeImage(encode(img, "png"));

        assertThat(path).endsWith("-1600.png");
        assertThat(Files.exists(file(sibling(path, 480)))).isTrue();
        assertThat(read(path).getColorModel().hasAlpha()).isTrue();
    }

    @Test
    void opaquePngBecomesJpeg() throws Exception {
        String path = storage.storeImage(encode(picture(900, 700, BufferedImage.TYPE_INT_RGB), "png"));

        assertThat(path).endsWith("-1600.jpg");
    }

    @Test
    void smallImageIsNeverUpscaled() throws Exception {
        String path = storage.storeImage(encode(picture(300, 200, BufferedImage.TYPE_INT_RGB), "jpg"));

        for (int size : new int[] {1600, 960, 480}) {
            BufferedImage img = read(sibling(path, size));
            assertThat(img.getWidth()).isEqualTo(300);
            assertThat(img.getHeight()).isEqualTo(200);
        }
    }

    @Test
    void gifBecomesJpegFirstFrame() throws Exception {
        String path = storage.storeImage(encode(picture(500, 500, BufferedImage.TYPE_INT_RGB), "gif"));

        assertThat(path).endsWith("-1600.jpg");
    }

    @Test
    void webpIsStoredAsUploaded() throws Exception {
        byte[] webp = new byte[64];
        System.arraycopy("RIFF".getBytes(), 0, webp, 0, 4);
        System.arraycopy("WEBP".getBytes(), 0, webp, 8, 4);

        String path = storage.storeImage(webp);

        assertThat(path).endsWith(".webp").doesNotContain("-1600");
        assertThat(Files.readAllBytes(file(path))).isEqualTo(webp);
        assertThat(filesUnder(dir)).hasSize(1);
    }

    @Test
    void undecodableImageWithValidSignatureIsStoredAsUploaded() throws Exception {
        byte[] broken = new byte[64];
        broken[0] = (byte) 0xFF;
        broken[1] = (byte) 0xD8;
        broken[2] = (byte) 0xFF;

        String path = storage.storeImage(broken);

        assertThat(path).endsWith(".jpg").doesNotContain("-1600");
        assertThat(filesUnder(dir)).hasSize(1);
    }

    @Test
    void deleteRemovesTheSiblings() throws Exception {
        String path = storage.storeImage(encode(picture(2000, 1500, BufferedImage.TYPE_INT_RGB), "jpg"));
        assertThat(filesUnder(dir)).hasSize(3);

        storage.delete(path);

        assertThat(filesUnder(dir)).isEmpty();
    }

    @Test
    void quotaCountsAllThreeFilesAndIsReleasedOnDelete() throws Exception {
        byte[] input = encode(picture(2000, 1500, BufferedImage.TYPE_INT_RGB), "jpg");
        maxBytes = 1_000_000;
        TenantContext.runAs(TENANT, () -> {
            String path = storage.storeImage(input);
            assertThat(storage.usedBytes()).isEqualTo(sizeOfFiles());
            storage.delete(path);
            assertThat(storage.usedBytes()).isZero();
            // a second store only fits if the first was released from the counter
            storage.storeImage(input);
            assertThat(filesUnder(dir)).hasSize(3);
        });
    }

    @Test
    void quotaExceededByTheSiblingsRejectsAndLeavesNothing() throws Exception {
        byte[] input = encode(picture(2000, 1500, BufferedImage.TYPE_INT_RGB), "jpg");
        maxBytes = 1; // anything is over
        TenantContext.runAs(TENANT, () -> {
            assertThatThrownBy(() -> storage.storeImage(input)).isInstanceOf(ApiException.class);
            assertThat(filesUnder(dir)).isEmpty();
            assertThat(storage.usedBytes()).isZero();
        });
    }

    @Test
    void imageOverFortyMegapixelsIsRejected() throws Exception {
        byte[] input = encode(new BufferedImage(7000, 6000, BufferedImage.TYPE_BYTE_BINARY), "png"); // 42 MP, tiny file
        assertThat(input.length).isLessThan(5 * 1024 * 1024);

        assertThatThrownBy(() -> storage.storeImage(input)).isInstanceOf(ApiException.class)
                .hasMessageContaining("megapixel");
        assertThat(filesUnder(dir)).isEmpty();
    }

    @Test
    void onePixelPngStillWorks() throws Exception {
        String path = storage.storeImage(TestImages.png());

        assertThat(read(path).getWidth()).isEqualTo(1);
    }

    private long sizeOfFiles() {
        return filesUnder(dir).stream().mapToLong(p -> {
            try {
                return Files.size(p);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }).sum();
    }

    static List<Path> filesUnder(Path dir) {
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(Files::isRegularFile).toList();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
