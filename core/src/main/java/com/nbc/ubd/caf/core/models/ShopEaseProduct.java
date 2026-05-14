package com.nbc.ubd.caf.core.models;

import java.util.Locale;
import java.util.Objects;

/**
 * Demo catalog entry for ShopEase ecommerce HTL components.
 */
public final class ShopEaseProduct {

    private final String slug;
    private final String name;
    private final String category;
    private final String imageUrl;
    private final double listPrice;
    private final int discountPercent;
    private final String rating;

    public ShopEaseProduct(
            String slug,
            String name,
            String category,
            String imageUrl,
            double listPrice,
            int discountPercent,
            String rating) {
        this.slug = Objects.requireNonNull(slug);
        this.name = Objects.requireNonNull(name);
        this.category = Objects.requireNonNull(category);
        this.imageUrl = Objects.requireNonNull(imageUrl);
        this.listPrice = listPrice;
        this.discountPercent = discountPercent;
        this.rating = Objects.requireNonNull(rating);
    }

    public String getSlug() {
        return slug;
    }

    public String getName() {
        return name;
    }

    public String getCategory() {
        return category;
    }

    public String getCategoryLabel() {
        if (category.isEmpty()) {
            return category;
        }
        return category.substring(0, 1).toUpperCase(Locale.ROOT) + category.substring(1);
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public double getListPrice() {
        return listPrice;
    }

    public int getDiscountPercent() {
        return discountPercent;
    }

    public String getRating() {
        return rating;
    }

    public boolean isOnSale() {
        return discountPercent > 0;
    }

    public double getSalePrice() {
        if (!isOnSale()) {
            return listPrice;
        }
        double raw = listPrice * (100 - discountPercent) / 100.0d;
        return Math.round(raw * 100.0d) / 100.0d;
    }

    public String getListPriceLabel() {
        return String.format(Locale.US, "%.2f", listPrice);
    }

    public String getSalePriceLabel() {
        return String.format(Locale.US, "%.2f", getSalePrice());
    }
}
