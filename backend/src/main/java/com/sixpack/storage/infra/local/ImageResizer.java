package com.sixpack.storage.infra.local;

import com.sixpack.shared.ApiException;
import com.sixpack.storage.ImageType;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** Decodes an upload and re-encodes it at 1600, 960 and 480 px (longest side, never upscaled). No metadata survives. */
final class ImageResizer {

    static final int[] SIZES = {1600, 960, 480};
    /** Refuses decompression bombs: a tiny PNG can declare billions of pixels. */
    static final long MAX_PIXELS = 40_000_000L;
    private static final float JPEG_QUALITY = 0.82f;

    record Sized(int size, String extension, byte[] bytes) {
    }

    private ImageResizer() {
    }

    /** Empty when the upload should be stored as-is (WEBP, or ImageIO cannot decode it). */
    static Optional<List<Sized>> resize(byte[] content, ImageType type) {
        if (type == ImageType.WEBP) {
            return Optional.empty();
        }
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                return Optional.empty();
            }
            ImageReader reader = readers.next();
            BufferedImage src;
            try {
                reader.setInput(in, true, true);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels > MAX_PIXELS) {
                    throw ApiException.badRequest("photo: image too large (max 40 megapixels)");
                }
                src = reader.read(0);
            } finally {
                reader.dispose();
            }
            boolean keepPng = type != ImageType.JPEG && hasTransparency(src);
            return Optional.of(encodeAll(src, keepPng));
        } catch (ApiException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    private static List<Sized> encodeAll(BufferedImage src, boolean png) throws IOException {
        int type = png ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage current = draw(src, src.getWidth(), src.getHeight(), type,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        List<Sized> out = new ArrayList<>();
        for (int size : SIZES) {
            int longest = Math.max(current.getWidth(), current.getHeight());
            if (longest > size) { // scale down from the previous (larger) result, never up
                current = scale(current, Math.max(1, Math.round((float) current.getWidth() * size / longest)),
                        Math.max(1, Math.round((float) current.getHeight() * size / longest)), type);
            }
            out.add(new Sized(size, png ? "png" : "jpg", png ? writePng(current) : writeJpeg(current)));
        }
        return out;
    }

    /** Any transparent pixel; an alpha channel that is fully opaque counts as opaque. */
    private static boolean hasTransparency(BufferedImage img) {
        if (!img.getColorModel().hasAlpha()) {
            return false;
        }
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                if ((img.getRGB(x, y) >>> 24) != 0xFF) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Halves while at least twice the target (box-like quality), then one bicubic step to the exact size. */
    private static BufferedImage scale(BufferedImage src, int w, int h, int type) {
        BufferedImage cur = src;
        while (cur.getWidth() / 2 >= w && cur.getHeight() / 2 >= h) {
            cur = draw(cur, cur.getWidth() / 2, cur.getHeight() / 2, type,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        }
        return draw(cur, w, h, type, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    }

    private static BufferedImage draw(BufferedImage src, int w, int h, int type, Object interpolation) {
        BufferedImage dst = new BufferedImage(w, h, type);
        Graphics2D g = dst.createGraphics();
        try {
            if (type == BufferedImage.TYPE_INT_RGB) {
                g.setColor(Color.WHITE); // JPEG has no alpha: flatten onto white
                g.fillRect(0, 0, w, h);
            }
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, interpolation);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        return dst;
    }

    private static byte[] writePng(BufferedImage img) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(img, "png", out)) {
            throw new IOException("No PNG writer");
        }
        return out.toByteArray();
    }

    private static byte[] writeJpeg(BufferedImage img) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(JPEG_QUALITY);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(out)) {
            writer.setOutput(ios);
            writer.write(null, new IIOImage(img, null, null), param); // null metadata: nothing carried over
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }
}
