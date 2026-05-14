package com.nbc.ubd.caf.core.models;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Static demo product data aligned with ShopEase listing markup.
 */
public final class ShopEaseProductRepository {

    private static final List<ShopEaseProduct> PRODUCTS = List.of(
            new ShopEaseProduct(
                    "running-shoes",
                    "Running Shoes",
                    "shoes",
                    "https://cultstore.com/cdn/shop/files/705686_1.jpg?v=1756892031&width=5000",
                    79.99d,
                    20,
                    "4.7/5"),
            new ShopEaseProduct(
                    "casual-sneakers",
                    "Casual Sneakers",
                    "shoes",
                    "https://cultstore.com/cdn/shop/files/705684_1.jpg?v=1756892033&width=5000",
                    69.99d,
                    0,
                    "4.5/5"),
            new ShopEaseProduct(
                    "sports-trainers",
                    "Sports Trainers",
                    "shoes",
                    "https://cultstore.com/cdn/shop/files/704035_A.jpg?v=1774333476&width=1250",
                    89.99d,
                    15,
                    "4.6/5"),
            new ShopEaseProduct(
                    "leather-shoes",
                    "Leather Shoes",
                    "shoes",
                    "https://cultstore.com/cdn/shop/files/704478_1.jpg?v=1762863312&width=1250",
                    119.99d,
                    0,
                    "4.4/5"),
            new ShopEaseProduct(
                    "smart-watch",
                    "Smart Watch",
                    "watches",
                    "https://rukminim2.flixcart.com/image/612/612/xif0q/watch/y/e/g/1-me3280-fossil-men-original-imahjx3yvg9cdhcv.jpeg?q=70",
                    149.99d,
                    0,
                    "4.6/5"),
            new ShopEaseProduct(
                    "classic-watch",
                    "Classic Watch",
                    "watches",
                    "https://rukminim2.flixcart.com/image/612/612/xif0q/watch/d/n/7/-resized-2-original-imahfszdymh6nsdm.jpeg?q=70",
                    99.99d,
                    25,
                    "4.5/5"),
            new ShopEaseProduct(
                    "fitness-watch",
                    "Fitness Watch",
                    "watches",
                    "https://rukminim2.flixcart.com/image/612/612/xif0q/watch/4/l/m/1-day-date-functioning-black-silicone-strap-brand-analog-watch-original-imahm9khpgx26d2f.jpeg?q=70",
                    129.99d,
                    10,
                    "4.6/5"),
            new ShopEaseProduct(
                    "luxury-watch",
                    "Luxury Watch",
                    "watches",
                    "https://rukminim2.flixcart.com/image/612/612/xif0q/watch/j/p/r/1-fn-1604-fnb-men-original-imahgpf5sbztn6mn.jpeg?q=70",
                    249.99d,
                    0,
                    "4.8/5"),
            new ShopEaseProduct(
                    "wireless-headphones",
                    "Wireless Headphones",
                    "headphones",
                    "https://rukminim2.flixcart.com/image/612/612/xif0q/headphone/6/k/r/-original-imahg834rpafbshn.jpeg?q=70",
                    129.99d,
                    30,
                    "4.7/5"),
            new ShopEaseProduct(
                    "gaming-headset",
                    "Gaming Headset",
                    "headphones",
                    "https://rukminim2.flixcart.com/image/612/612/xif0q/headphone/r/j/4/-original-imahgfuk6dejvf74.jpeg?q=70",
                    89.99d,
                    0,
                    "4.5/5"),
            new ShopEaseProduct(
                    "bluetooth-earbuds",
                    "Bluetooth Earbuds",
                    "headphones",
                    "https://rukminim2.flixcart.com/image/612/612/xif0q/headphone/t/l/v/wireless-foldable-sports-stereo-with-microphone-memory-card-original-imahdnscr8m3nrhc.jpeg?q=70",
                    59.99d,
                    20,
                    "4.4/5"),
            new ShopEaseProduct(
                    "studio-headphones",
                    "Studio Headphones",
                    "headphones",
                    "https://rukminim2.flixcart.com/image/612/612/xif0q/headphone/r/g/5/sh12-premium-bluetooth-headset-with-noise-cancelation-technology-original-imahfj7tyzetqgjj.jpeg?q=70",
                    179.99d,
                    0,
                    "4.8/5"),
            new ShopEaseProduct(
                    "travel-bag",
                    "Travel Bag",
                    "bags",
                    "https://rukminim2.flixcart.com/image/612/612/xif0q/backpack/v/s/s/-original-imahmhd7rbbzd8rt.jpeg?q=70",
                    74.99d,
                    15,
                    "4.5/5"),
            new ShopEaseProduct(
                    "backpack",
                    "Backpack",
                    "bags",
                    "https://rukminim2.flixcart.com/image/612/612/xif0q/backpack/m/k/z/12-mia-3-0-8-4-sd8-0-08-001-backpack-american-tourister-26-17-5-original-imahmhe9a4mccsgh.jpeg?q=70",
                    49.99d,
                    0,
                    "4.4/5"),
            new ShopEaseProduct(
                    "laptop-bag",
                    "Laptop Bag",
                    "bags",
                    "https://rukminim2.flixcart.com/image/612/612/xif0q/backpack/q/f/i/7-trakking-bag-and-hikking-rucksack-travel-bag-for-men-luggage-original-imahgjm6py3qqspm.jpeg?q=70",
                    64.99d,
                    0,
                    "4.3/5"),
            new ShopEaseProduct(
                    "leather-handbag",
                    "Leather Handbag",
                    "bags",
                    "https://rukminim2.flixcart.com/image/612/612/xif0q/backpack/d/a/1/5-6-trendy-kawaii-backpack-fits-15-6-inch-laptop-college-school-original-imahhb3zgmzbz6wu.jpeg?q=70",
                    139.99d,
                    35,
                    "4.7/5"));

    private static final Map<String, ShopEaseProduct> BY_SLUG = PRODUCTS.stream()
            .collect(Collectors.toMap(p -> p.getSlug().toLowerCase(Locale.ROOT), Function.identity()));

    private ShopEaseProductRepository() {}

    public static List<ShopEaseProduct> all() {
        return Collections.unmodifiableList(PRODUCTS);
    }

    public static Optional<ShopEaseProduct> findBySlug(String rawSlug) {
        if (rawSlug == null || rawSlug.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(BY_SLUG.get(rawSlug.trim().toLowerCase(Locale.ROOT)));
    }
}
