package com.orderapp.controller;

import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.SelectionRequest;
import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.product.ProductRequests;
import com.orderapp.dto.response.PageResponse;
import com.orderapp.dto.response.product.ProductResponses;
import com.orderapp.service.ProductService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService products;
    private final QueryValidation validation;

    public ProductController(ProductService products, QueryValidation validation) {
        this.products = products;
        this.validation = validation;
    }

    @GetMapping
    public PageResponse<ProductResponses.ListItem> search(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean archived,
            @RequestParam(required = false) ProductRequests.SortField sortBy,
            @RequestParam(required = false) PageOptions.Direction direction,
            @RequestParam(required = false) Integer pageNumber,
            @RequestParam(required = false) Integer pageSize) {
        return products.search(validation.validate(new ProductRequests.Search(search, archived, sortBy, direction,
                new PageOptions(pageNumber, pageSize))));
    }

    @GetMapping("/{productId}")
    public ProductResponses.Detail get(@PathVariable @Positive long productId) {
        return products.getById(productId);
    }

    @GetMapping("/selection")
    public List<ProductResponses.Selection> select(@Valid @ModelAttribute SelectionRequest request) {
        return products.selectActive(request);
    }

    @GetMapping("/low-stock")
    public PageResponse<ProductResponses.ListItem> lowStock(
            @RequestParam(required = false) ProductRequests.SortField sortBy,
            @RequestParam(required = false) PageOptions.Direction direction,
            @RequestParam(required = false) Integer pageNumber,
            @RequestParam(required = false) Integer pageSize) {
        return products.getLowStock(validation.validate(new ProductRequests.LowStockSearch(sortBy, direction,
                new PageOptions(pageNumber, pageSize))));
    }

    @PostMapping
    public ResponseEntity<ProductResponses.Detail> create(@Valid @RequestBody ProductRequests.Create request) {
        var product = products.create(request);
        return ResponseEntity.created(URI.create("/api/products/" + product.id())).body(product);
    }

    @PutMapping("/{productId}")
    public ProductResponses.Detail update(@PathVariable @Positive long productId,
                                          @Valid @RequestBody ProductRequests.Update request) {
        return products.update(productId, request);
    }

    @PostMapping("/{productId}/archive")
    public ProductResponses.Detail archive(@PathVariable @Positive long productId,
                                           @Valid @RequestBody VersionRequest request) {
        return products.archive(productId, request);
    }

    @PostMapping("/{productId}/reactivate")
    public ProductResponses.Detail reactivate(@PathVariable @Positive long productId,
                                              @Valid @RequestBody VersionRequest request) {
        return products.reactivate(productId, request);
    }

    @PostMapping("/{productId}/restock")
    public ProductResponses.Detail restock(@PathVariable @Positive long productId,
                                           @Valid @RequestBody ProductRequests.Restock request) {
        return products.restock(productId, request);
    }

    @PostMapping("/{productId}/stock-adjustments")
    public ProductResponses.Detail adjustStock(@PathVariable @Positive long productId,
                                               @Valid @RequestBody ProductRequests.AdjustStock request) {
        return products.adjustStock(productId, request);
    }
}
