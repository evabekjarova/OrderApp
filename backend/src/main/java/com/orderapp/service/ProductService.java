package com.orderapp.service;

import com.orderapp.dto.request.SelectionRequest;
import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.product.ProductRequests;
import com.orderapp.dto.response.PageResponse;
import com.orderapp.dto.response.product.ProductResponses;

import java.util.List;

public interface ProductService {

    ProductResponses.Detail create(ProductRequests.Create request);

    ProductResponses.Detail update(long productId, ProductRequests.Update request);

    ProductResponses.Detail getById(long productId);

    PageResponse<ProductResponses.ListItem> search(ProductRequests.Search request);

    List<ProductResponses.Selection> selectActive(SelectionRequest request);

    PageResponse<ProductResponses.ListItem> getLowStock(ProductRequests.LowStockSearch request);

    ProductResponses.Detail archive(long productId, VersionRequest request);

    ProductResponses.Detail reactivate(long productId, VersionRequest request);

    ProductResponses.Detail restock(long productId, ProductRequests.Restock request);

    ProductResponses.Detail adjustStock(long productId, ProductRequests.AdjustStock request);
}
