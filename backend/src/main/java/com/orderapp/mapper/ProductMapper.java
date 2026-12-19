package com.orderapp.mapper;

import com.orderapp.dto.response.product.ProductResponses;
import com.orderapp.model.entity.Product;
import com.orderapp.repository.projection.ProductSelection;

public final class ProductMapper {

    private ProductMapper() {
    }

    public static ProductResponses.Detail toDetail(Product product) {
        return new ProductResponses.Detail(product.getId(), product.getProductNumber(), product.getName(),
                product.getUnitPrice(), product.getStockQuantity(), product.getLowStockThreshold(),
                product.getArchivedAt(), product.getCreatedAt(), product.getUpdatedAt(), product.getVersion());
    }

    public static ProductResponses.ListItem toListItem(Product product) {
        return new ProductResponses.ListItem(product.getId(), product.getProductNumber(), product.getName(),
                product.getUnitPrice(), product.getStockQuantity(), product.getLowStockThreshold(),
                product.getArchivedAt(), product.getVersion());
    }

    public static ProductResponses.Selection toSelection(ProductSelection product) {
        return new ProductResponses.Selection(product.getId(), product.getProductNumber(), product.getName(),
                product.getUnitPrice(), product.getStockQuantity());
    }
}
