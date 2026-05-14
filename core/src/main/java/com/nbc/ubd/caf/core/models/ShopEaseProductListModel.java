package com.nbc.ubd.caf.core.models;

import java.util.List;

import org.apache.sling.api.resource.Resource;
import org.apache.sling.models.annotations.Model;

/**
 * Supplies the static ShopEase catalog for the product list HTL component.
 */
@Model(adaptables = Resource.class)
public class ShopEaseProductListModel {

    public List<ShopEaseProduct> getProducts() {
        return ShopEaseProductRepository.all();
    }
}
