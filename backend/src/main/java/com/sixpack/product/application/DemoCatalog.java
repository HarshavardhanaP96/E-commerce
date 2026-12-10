package com.sixpack.product.application;

import com.sixpack.product.application.CategoryService.CategoryCommand;
import com.sixpack.product.application.ProductService.DetailsCommand;
import com.sixpack.product.application.ProductService.ProductCommand;
import com.sixpack.product.domain.Category;
import com.sixpack.product.domain.Product;
import com.sixpack.product.domain.ProductSpec;
import com.sixpack.product.domain.ProductRepository;
import com.sixpack.shared.tenant.DefaultTenant;
import com.sixpack.shared.tenant.TenantContext;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Local/dev only: fills an empty default store with demo categories and products, so a fresh or wiped
 * Docker stack shows a usable shop. Off unless {@code app.products.demo-catalog} is true. Goes through the
 * normal services, so validation, quotas and the audit trail apply. Never edits or deletes anything.
 */
@Component
@Order(10)
public class DemoCatalog implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoCatalog.class);
    static final String BRAND = "6Pack Demo";
    static final int MIN_GALLERY = 5;
    static final int MAX_GALLERY = 10;
    /** Marks a demo product whose pictures are the bundled photos (resources/demo/photos/&lt;slug&gt;/1..n.jpg). */
    public static final String PHOTOS_TAG = "demo-photos";

    private record Item(String name, double price, int stock, String description, String... specs) {
        /** {@code specs} holds name, value, name, value ... */
        List<ProductSpec> specList() {
            return IntStream.range(0, specs.length / 2).mapToObj(i -> new ProductSpec(specs[2 * i], specs[2 * i + 1]))
                    .toList();
        }
    }

    private record Section(String category, float hue, List<Item> items) {
    }

    private static final List<Section> CATALOG = List.of(
            new Section("Apparel", 0.58f, List.of(
                    new Item("Everyday Cotton Tee", 499, 120, "Soft 180 GSM cotton tee with a relaxed fit.",
                            "Material", "100% combed cotton", "Fit", "Relaxed", "Neckline", "Crew", "Weight", "180 GSM", "Care", "Machine wash cold, tumble dry low"),
                    new Item("Classic Denim Jacket", 2499, 40, "Mid-wash denim jacket with button front.",
                            "Material", "98% cotton, 2% elastane denim", "Fit", "Regular", "Closure", "Button front", "Pockets", "4", "Care", "Wash inside out, cold"),
                    new Item("Linen Summer Shirt", 1299, 60, "Breathable linen shirt for warm days.",
                            "Material", "100% linen", "Fit", "Slim", "Sleeve", "Full, roll-up tab", "Collar", "Spread", "Care", "Machine wash, line dry"),
                    new Item("Fleece Hoodie", 1799, 75, "Brushed fleece hoodie with a kangaroo pocket.",
                            "Material", "80% cotton, 20% polyester fleece", "Fit", "Regular", "Hood", "Drawstring, lined", "Weight", "320 GSM", "Care", "Machine wash cold, do not bleach"))),
            new Section("Footwear", 0.05f, List.of(
                    new Item("Trail Running Shoes", 3499, 50, "Grippy outsole and cushioned midsole.",
                            "Upper", "Breathable mesh", "Sole", "Rubber, 4 mm lugs", "Drop", "8 mm", "Weight", "290 g per shoe", "Use", "Trail and road"),
                    new Item("Canvas Sneakers", 1499, 90, "Low-top canvas sneakers for every day.",
                            "Upper", "Cotton canvas", "Sole", "Vulcanised rubber", "Closure", "Lace-up", "Fit", "True to size", "Care", "Spot clean"),
                    new Item("Leather Sandals", 1199, 70, "Hand-stitched leather sandals.",
                            "Upper", "Full-grain leather", "Sole", "Rubber", "Closure", "Adjustable buckle", "Footbed", "Cushioned leather", "Care", "Wipe with a dry cloth"),
                    new Item("Slip-on Loafers", 2199, 35, "Suede loafers with a padded insole.",
                            "Upper", "Suede leather", "Lining", "Soft textile", "Insole", "Padded", "Sole", "Rubber", "Care", "Brush, avoid water"))),
            new Section("Accessories", 0.33f, List.of(
                    new Item("Everyday Backpack", 1999, 55, "20 L water-resistant backpack with laptop sleeve.",
                            "Material", "Water-resistant recycled polyester", "Capacity", "20 L", "Laptop sleeve", "Up to 15 inch", "Weight", "650 g", "Care", "Wipe clean"),
                    new Item("Steel Water Bottle", 699, 150, "Insulated 750 ml bottle, keeps cold 24 h.",
                            "Material", "18/8 stainless steel", "Capacity", "750 ml", "Insulation", "Double wall vacuum", "Cold for", "24 hours", "Care", "Hand wash"),
                    new Item("Analog Wrist Watch", 2999, 25, "Minimal dial with a genuine leather strap.",
                            "Case", "Stainless steel, 40 mm", "Strap", "Genuine leather, 20 mm", "Movement", "Quartz", "Water resistance", "3 ATM", "Glass", "Mineral"),
                    new Item("Wool Beanie", 599, 80, "Rib-knit merino wool beanie.",
                            "Material", "100% merino wool", "Fit", "One size, stretch", "Knit", "Rib", "Weight", "70 g", "Care", "Hand wash cold, dry flat"))));

    private final ProductProperties props;
    private final ProductRepository products;
    private final ProductService productService;
    private final CategoryService categoryService;
    private final DefaultTenant defaultTenant;

    DemoCatalog(ProductProperties props, ProductRepository products, ProductService productService,
                CategoryService categoryService, DefaultTenant defaultTenant) {
        this.props = props;
        this.products = products;
        this.productService = productService;
        this.categoryService = categoryService;
        this.defaultTenant = defaultTenant;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (props.demoCatalog()) {
            seedIfEmpty();
            topUpGalleries();
            topUpSpecifications();
        }
    }

    /**
     * Upgrades demo products (brand {@value #BRAND}) of a store seeded earlier: once, their generated pictures are
     * swapped for the bundled photos (tagged {@value #PHOTOS_TAG}); a demo product with no bundled photos and fewer
     * than {@value #MIN_GALLERY} pictures gets a generated 5-10 image gallery. Idempotent; never touches
     * other products. Returns how many products were updated.
     */
    public int topUpGalleries() {
        return TenantContext.callAs(defaultTenant.get(), () -> {
            int updated = 0;
            for (Product p : products.findAll()) {
                if (!BRAND.equals(p.details().brand())) {
                    continue;
                }
                List<byte[]> photos = p.details().tags().contains(PHOTOS_TAG) ? List.of() : photos(p.name());
                if (!photos.isEmpty()) { // older demo store: swap generated pictures for the bundled photos once
                    List<String> tags = new ArrayList<>(p.details().tags());
                    tags.add(PHOTOS_TAG);
                    productService.update(p.id(), new ProductCommand(null, null, null, null, photos.get(0),
                            new DetailsCommand(null, null, null, null, null, null, null, null, tags, null, null,
                                    null, photos.subList(1, photos.size()))));
                    updated++;
                    continue;
                }
                if (p.details().images().size() >= MIN_GALLERY - 1) {
                    continue;
                }
                productService.update(p.id(), new ProductCommand(null, null, null, null, null,
                        new DetailsCommand(null, null, null, null, null, null, null, null, null, null, null, null,
                                gallery(hueOf(p.category()), randomGallerySize()))));
                updated++;
            }
            if (updated > 0) {
                log.info("Demo catalog: added gallery images to {} products", updated);
            }
            return updated;
        });
    }

    /** Gives demo products with no specifications their catalogue specs, like {@link #topUpGalleries()}. Idempotent. */
    public int topUpSpecifications() {
        return TenantContext.callAs(defaultTenant.get(), () -> {
            int updated = 0;
            for (Product p : products.findAll()) {
                List<ProductSpec> specs = CATALOG.stream().flatMap(s -> s.items().stream())
                        .filter(i -> i.name().equals(p.name())).findFirst().map(Item::specList).orElse(List.of());
                if (!BRAND.equals(p.details().brand()) || !p.details().specifications().isEmpty() || specs.isEmpty()) {
                    continue;
                }
                productService.update(p.id(), new ProductCommand(null, null, null, null, null,
                        new DetailsCommand(null, null, null, null, null, null, null, null, null, null, null, null,
                                null, specs)));
                updated++;
            }
            if (updated > 0) {
                log.info("Demo catalog: added specifications to {} products", updated);
            }
            return updated;
        });
    }

    private static float hueOf(String category) {
        return CATALOG.stream().filter(s -> s.category().equalsIgnoreCase(category)).findFirst()
                .map(Section::hue).orElse(0.58f);
    }

    private static int randomGallerySize() {
        return ThreadLocalRandom.current().nextInt(MIN_GALLERY, MAX_GALLERY + 1);
    }

    private static List<byte[]> gallery(float hue, int count) {
        return IntStream.range(0, count).mapToObj(k -> galleryImage(hue, k)).toList();
    }

    /** Seeds the default store if it has no products; returns how many products were created. */
    public int seedIfEmpty() {
        return TenantContext.callAs(defaultTenant.get(), () -> {
            if (products.count() > 0) {
                return 0;
            }
            int created = 0;
            for (Section section : CATALOG) {
                Category category = categoryService.create(
                        new CategoryCommand(section.category(), null, image(section.hue(), 0)));
                for (int i = 0; i < section.items().size(); i++) {
                    Item item = section.items().get(i);
                    List<byte[]> photos = photos(item.name());
                    boolean real = !photos.isEmpty();
                    DetailsCommand details = new DetailsCommand(null, null, item.description(), BRAND, null,
                            null, null, null, real ? List.of("demo", PHOTOS_TAG) : List.of("demo"), category.id(),
                            null, null, real ? photos.subList(1, photos.size())
                                    : gallery(section.hue(), randomGallerySize()), item.specList());
                    productService.create(new ProductCommand(item.name(), item.price(), item.stock(),
                            section.category(), real ? photos.get(0) : image(section.hue(), i + 1), details));
                    created++;
                }
            }
            log.info("Demo catalog: created {} products in {} categories", created, CATALOG.size());
            return created;
        });
    }

    /** The bundled CC0 photos for a demo product, first one is the main photo; empty when none are bundled. */
    public static List<byte[]> photos(String productName) {
        String slug = productName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        List<byte[]> out = new ArrayList<>();
        for (int n = 1; n <= MAX_GALLERY; n++) {
            ClassPathResource photo = new ClassPathResource("demo/photos/" + slug + "/" + n + ".jpg");
            if (!photo.exists()) {
                break;
            }
            try (InputStream in = photo.getInputStream()) {
                out.add(in.readAllBytes());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return out;
    }

    /** A plain gradient tile per item; drawn without fonts so it works on a headless JRE with none installed. */
    static byte[] image(float hue, int variant) {
        int size = 800;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            float h = hue + variant * 0.04f;
            g.setPaint(new GradientPaint(0, 0, Color.getHSBColor(h, 0.35f, 0.97f),
                    size, size, Color.getHSBColor(h, 0.65f, 0.75f)));
            g.fillRect(0, 0, size, size);
            g.setColor(new Color(255, 255, 255, 150));
            int d = 360 + (variant % 4) * 40;
            g.fillRoundRect((size - d) / 2, (size - d) / 2, d, d, 80 + variant * 30, 80 + variant * 30);
        } finally {
            g.dispose();
        }
        return png(img);
    }

    /**
     * Gallery picture {@code k}: same colour family as the product, but the hue, shape and angle change from one
     * picture to the next so the carousel visibly moves. Shapes only, no text (no fonts on the Alpine JRE).
     */
    static byte[] galleryImage(float hue, int k) {
        int size = 1200;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            float h = hue + k * 0.07f;
            boolean flip = k % 2 == 1;
            g.setPaint(new GradientPaint(flip ? size : 0, 0, Color.getHSBColor(h, 0.25f, 0.98f),
                    flip ? 0 : size, size, Color.getHSBColor(h + 0.05f, 0.7f, 0.72f)));
            g.fillRect(0, 0, size, size);
            g.translate(size / 2.0, size / 2.0);
            g.rotate(Math.toRadians(k * 23));
            g.setColor(new Color(255, 255, 255, 170));
            int d = 420 + (k % 3) * 80;
            switch (k % 5) {
                case 0 -> g.fillOval(-d / 2, -d / 2, d, d);
                case 1 -> g.fillRoundRect(-d / 2, -d / 2, d, d, 120, 120);
                case 2 -> g.fill(new Polygon(new int[] {0, d / 2, -d / 2}, new int[] {-d / 2, d / 2, d / 2}, 3));
                case 3 -> {
                    for (int i = -2; i <= 2; i++) {
                        g.fillRect(-d / 2, i * 90 - 30, d, 60);
                    }
                }
                default -> {
                    g.setStroke(new BasicStroke(46));
                    g.setColor(new Color(255, 255, 255, 190));
                    g.drawOval(-d / 2, -d / 2, d, d);
                    g.fillOval(-d / 6, -d / 6, d / 3, d / 3);
                }
            }
        } finally {
            g.dispose();
        }
        return png(img);
    }

    private static byte[] png(BufferedImage img) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(img, "png", out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }
}
