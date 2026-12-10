package com.sixpack.storage.infra.local;

import com.sixpack.shared.ApiException;
import com.sixpack.shared.tenant.TenantContext;
import com.sixpack.shared.tenant.TenantQuotas;
import com.sixpack.storage.FileStorage;
import com.sixpack.storage.ImageType;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
class LocalFileStorage implements FileStorage {

    static final String PUBLIC_PREFIX = "uploads/";
    private static final Pattern FULL_SIZE = Pattern.compile("(.+)-1600\\.(jpg|png)");
    private static final Logger log = LoggerFactory.getLogger(LocalFileStorage.class);

    private final Path root;
    private final TenantQuotas quotas;
    /** Bytes each tenant has stored, measured from disk once, then kept up to date by this instance. */
    private final Map<String, AtomicLong> usage = new ConcurrentHashMap<>();

    LocalFileStorage(StorageProperties props, TenantQuotas quotas) {
        this.quotas = quotas;
        this.root = Path.of(props.localDir()).toAbsolutePath().normalize();
    }

    @Override
    public String storeImage(byte[] content) {
        if (content == null || content.length == 0) {
            throw ApiException.badRequest("photo: is required");
        }
        if (content.length > MAX_IMAGE_BYTES) {
            throw ApiException.badRequest("photo: file too large (max 5 MB)");
        }
        ImageType type = ImageType.detect(content)
                .orElseThrow(() -> ApiException.badRequest("photo: only JPEG, PNG, GIF or WEBP images are allowed"));
        LocalDate today = LocalDate.now();
        String tenantFolder = TenantContext.current().map(t -> t.id() + "/").orElse("");
        String stem = "%s%d/%02d/%02d/%s".formatted(tenantFolder, today.getYear(), today.getMonthValue(),
                today.getDayOfMonth(), UUID.randomUUID());
        // relative path -> bytes; the -1600 file comes first and is the one callers keep
        Map<String, byte[]> files = new LinkedHashMap<>();
        Optional<List<ImageResizer.Sized>> resized = ImageResizer.resize(content, type);
        if (resized.isPresent()) {
            resized.get().forEach(s -> files.put("%s-%d.%s".formatted(stem, s.size(), s.extension()), s.bytes()));
        } else {
            files.put(stem + "." + type.extension(), content);
        }
        long total = files.values().stream().mapToLong(b -> b.length).sum();
        reserve(total);
        List<Path> written = new ArrayList<>();
        try {
            for (Map.Entry<String, byte[]> f : files.entrySet()) {
                Path target = root.resolve(f.getKey());
                Files.createDirectories(target.getParent());
                Files.write(target, f.getValue());
                written.add(target);
            }
        } catch (IOException e) {
            written.forEach(w -> w.toFile().delete());
            release(total);
            throw new UncheckedIOException("Could not store upload", e);
        }
        return PUBLIC_PREFIX + files.keySet().iterator().next();
    }

    @Override
    public void delete(String path) {
        if (path == null || !path.startsWith(PUBLIC_PREFIX)) {
            return; // external URL or legacy value we did not create
        }
        String relative = path.substring(PUBLIC_PREFIX.length());
        if (belongsToAnotherTenant(relative)) {
            log.warn("Refusing to delete another tenant's file: {}", path);
            return;
        }
        Path target = root.resolve(relative).normalize();
        if (!target.startsWith(root)) {
            log.warn("Refusing to delete path outside storage root: {}", path);
            return;
        }
        boolean ownFile = TenantContext.current().map(t -> target.startsWith(root.resolve(t.id()))).orElse(false);
        List<Path> targets = new ArrayList<>(List.of(target));
        Matcher m = FULL_SIZE.matcher(target.getFileName().toString());
        if (m.matches()) { // a resized upload: the other sizes go with it
            for (int size : new int[] {960, 480}) {
                targets.add(target.resolveSibling(m.group(1) + "-" + size + "." + m.group(2)));
            }
        }
        for (Path t : targets) {
            try {
                long size = Files.exists(t) ? Files.size(t) : 0;
                if (Files.deleteIfExists(t) && ownFile) {
                    release(size);
                }
            } catch (IOException e) {
                log.warn("Could not delete {}", t, e);
            }
        }
    }

    /** Tenant uploads live under {@code <tenantId>/…}; legacy files start with the year. */
    private static boolean belongsToAnotherTenant(String relative) {
        int slash = relative.indexOf('/');
        String first = slash < 0 ? relative : relative.substring(0, slash);
        if (!first.matches("[0-9a-f]{24}")) {
            return false;
        }
        return TenantContext.current().map(t -> !t.id().equals(first)).orElse(false);
    }

    @Override
    public List<String> tenantFiles() {
        Path dir = tenantDir();
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.walk(dir)) {
            return files.filter(Files::isRegularFile)
                    .map(f -> PUBLIC_PREFIX + root.relativize(f).toString().replace('\\', '/'))
                    .sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not list uploads", e);
        }
    }

    @Override
    public InputStream open(String path) {
        Path dir = tenantDir();
        Path target = path == null || !path.startsWith(PUBLIC_PREFIX) ? null
                : root.resolve(path.substring(PUBLIC_PREFIX.length())).normalize();
        if (target == null || !target.startsWith(dir)) {
            throw new IllegalArgumentException("Not a file of this tenant: " + path);
        }
        try {
            return Files.newInputStream(target);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + path, e);
        }
    }

    @Override
    public void deleteTenantFiles() {
        Path dir = tenantDir();
        usage.remove(TenantContext.require().id());
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (Stream<Path> files = Files.walk(dir)) {
            for (Path p : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(p);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not delete uploads of tenant", e);
        }
    }

    /** Counts {@code bytes} against the tenant's upload limit, or refuses them. No tenant (legacy paths): no limit. */
    private void reserve(long bytes) {
        if (TenantContext.current().isEmpty()) {
            return;
        }
        AtomicLong used = usage.computeIfAbsent(TenantContext.require().id(), id -> new AtomicLong(sizeOf(tenantDir())));
        if (used.addAndGet(bytes) > quotas.maxUploadBytes()) {
            used.addAndGet(-bytes);
            throw ApiException.forbidden("This store has used its upload storage");
        }
    }

    private void release(long bytes) {
        TenantContext.current().map(t -> usage.get(t.id())).ifPresent(used -> used.addAndGet(-bytes));
    }

    @Override
    public long usedBytes() {
        return sizeOf(tenantDir());
    }

    private static long sizeOf(Path dir) {
        if (!Files.isDirectory(dir)) {
            return 0;
        }
        try (Stream<Path> files = Files.walk(dir)) {
            return files.filter(Files::isRegularFile).mapToLong(f -> {
                try {
                    return Files.size(f);
                } catch (IOException e) {
                    return 0;
                }
            }).sum();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not measure uploads", e);
        }
    }

    /** {@code <root>/<tenantId>}; requires a tenant so a purge can never reach the shared root. */
    private Path tenantDir() {
        return root.resolve(TenantContext.require().id()).normalize();
    }

    Path root() {
        return root;
    }
}
