package com.sixpack.product.application;

import com.sixpack.product.application.CategoryService.CategoryCommand;
import com.sixpack.product.application.ProductService.DetailsCommand;
import com.sixpack.product.application.ProductService.ProductCommand;
import com.sixpack.product.domain.Category;
import com.sixpack.product.domain.ProductRepository;
import com.sixpack.shared.tenant.DefaultTenant;
import com.sixpack.shared.tenant.TenantContext;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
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

    private record Item(String name, double price, int stock, String description) {
    }

    private record Section(String category, float hue, List<Item> items) {
    }

    private static final List<Section> CATALOG = List.of(
            new Section("Apparel", 0.58f, List.of(
                    new Item("Everyday Cotton Tee", 499, 120, "Soft 180 GSM cotton tee with a relaxed fit."),
                    new Item("Classic Denim Jacket", 2499, 40, "Mid-wash denim jacket with button front."),
                    new Item("Linen Summer Shirt", 1299, 60, "Breathable linen shirt for warm days."),
                    new Item("Fleece Hoodie", 1799, 75, "Brushed fleece hoodie with a kangaroo pocket."))),
            new Section("Footwear", 0.05f, List.of(
                    new Item("Trail Running Shoes", 3499, 50, "Grippy outsole and cushioned midsole."),
                    new Item("Canvas Sneakers", 1499, 90, "Low-top canvas sneakers for every day."),
                    new Item("Leather Sandals", 1199, 70, "Hand-stitched leather sandals."),
                    new Item("Slip-on Loafers", 2199, 35, "Suede loafers with a padded insole."))),
            new Section("Accessories", 0.33f, List.of(
                    new Item("Everyday Backpack", 1999, 55, "20 L water-resistant backpack with laptop sleeve."),
                    new Item("Steel Water Bottle", 699, 150, "Insulated 750 ml bottle, keeps cold 24 h."),
                    new Item("Analog Wrist Watch", 2999, 25, "Minimal dial with a genuine leather strap."),
                    new Item("Wool Beanie", 599, 80, "Rib-knit merino wool beanie."))));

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
        }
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
                    DetailsCommand details = new DetailsCommand(null, null, item.description(), "6Pack Demo", null,
                            null, null, null, List.of("demo"), category.id(), null, null, null);
                    productService.create(new ProductCommand(item.name(), item.price(), item.stock(),
                            section.category(), image(section.hue(), i + 1), details));
                    created++;
                }
            }
            log.info("Demo catalog: created {} products in {} categories", created, CATALOG.size());
            return created;
        });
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
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(img, "png", out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }
}
