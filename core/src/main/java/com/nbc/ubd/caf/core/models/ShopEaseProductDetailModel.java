package com.nbc.ubd.caf.core.models;

import java.util.Optional;

import javax.annotation.PostConstruct;

import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.models.annotations.Model;
import org.apache.sling.models.annotations.injectorspecific.Self;

/**
 * Resolves the current product for the product details page from the {@code product} query parameter.
 */
@Model(adaptables = SlingHttpServletRequest.class)
public class ShopEaseProductDetailModel {

    private static final String PARAM_PRODUCT = "product";

    @Self
    private SlingHttpServletRequest request;

    private ShopEaseProduct product;

    @PostConstruct
    protected void init() {
        String slug = request.getParameter(PARAM_PRODUCT);
        product = ShopEaseProductRepository.findBySlug(slug).orElse(null);
    }

    public ShopEaseProduct getProduct() {
        return product;
    }

    public boolean hasProduct() {
        return product != null;
    }

    public String getRequestedSlug() {
        return Optional.ofNullable(request.getParameter(PARAM_PRODUCT)).orElse("");
    }
}
