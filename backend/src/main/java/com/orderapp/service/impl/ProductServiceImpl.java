package com.orderapp.service.impl;

import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.SelectionRequest;
import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.product.ProductRequests;
import com.orderapp.dto.response.PageResponse;
import com.orderapp.dto.response.product.ProductResponses;
import com.orderapp.exception.ResourceNotFoundException;
import com.orderapp.mapper.PageMapper;
import com.orderapp.mapper.ProductMapper;
import com.orderapp.model.entity.Product;
import com.orderapp.model.entity.StockMovement;
import com.orderapp.repository.ProductRepository;
import com.orderapp.repository.StockMovementRepository;
import com.orderapp.service.ProductService;
import jakarta.validation.Validator;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class ProductServiceImpl implements ProductService {

    private static final String RESOURCE = "Product";

    private final ProductRepository products;
    private final StockMovementRepository stockMovements;
    private final Validator validator;

    public ProductServiceImpl(ProductRepository products, StockMovementRepository stockMovements, Validator validator) {
        this.products = products;
        this.stockMovements = stockMovements;
        this.validator = validator;
    }

    @Override
    @Transactional
    public ProductResponses.Detail create(ProductRequests.Create request) {
        ServiceChecks.validate(validator, request);
        Product product = new Product(request.name(), request.unitPrice(), request.initialStock(),
                request.lowStockThreshold());
        Product saved = products.saveAndFlush(product);
        if (saved.getStockQuantity() > 0) {
            stockMovements.save(StockMovement.initialStock(saved));
        }
        return ProductMapper.toDetail(saved);
    }

    @Override
    @Transactional
    public ProductResponses.Detail update(long productId, ProductRequests.Update request) {
        ServiceChecks.validate(validator, request);
        Product product = requireCurrentProduct(productId, request.expectedVersion());
        product.updateDetails(request.name(), request.unitPrice(), request.lowStockThreshold());
        return flushAndMap(product, productId, request.expectedVersion());
    }

    @Override
    public ProductResponses.Detail getById(long productId) {
        return ProductMapper.toDetail(requireProduct(productId));
    }

    @Override
    public PageResponse<ProductResponses.ListItem> search(ProductRequests.Search request) {
        ServiceChecks.validate(validator, request);
        var pageable = PageMapper.toPageable(request.page(), request.sortBy().property(), request.direction());
        return PageMapper.toResponse(products.search(request.search(), request.archived(), pageable),
                ProductMapper::toListItem);
    }

    @Override
    public List<ProductResponses.Selection> selectActive(SelectionRequest request) {
        ServiceChecks.validate(validator, request);
        return products.selectActiveProducts(request.prefix(), PageRequest.of(0, PageOptions.DEFAULT.pageSize()))
                .map(ProductMapper::toSelection).getContent();
    }

    @Override
    public PageResponse<ProductResponses.ListItem> getLowStock(ProductRequests.LowStockSearch request) {
        ServiceChecks.validate(validator, request);
        var pageable = PageMapper.toPageable(request.page(), request.sortBy().property(), request.direction());
        return PageMapper.toResponse(products.findLowStock(pageable), ProductMapper::toListItem);
    }

    @Override
    @Transactional
    public ProductResponses.Detail archive(long productId, VersionRequest request) {
        ServiceChecks.validate(validator, request);
        Product product = requireCurrentProduct(productId, request.expectedVersion());
        product.archive(LocalDateTime.now(ZoneOffset.UTC));
        return flushAndMap(product, productId, request.expectedVersion());
    }

    @Override
    @Transactional
    public ProductResponses.Detail reactivate(long productId, VersionRequest request) {
        ServiceChecks.validate(validator, request);
        Product product = requireCurrentProduct(productId, request.expectedVersion());
        product.reactivate();
        return flushAndMap(product, productId, request.expectedVersion());
    }

    @Override
    @Transactional
    public ProductResponses.Detail restock(long productId, ProductRequests.Restock request) {
        ServiceChecks.validate(validator, request);
        Product product = lockCurrentProduct(productId, request.expectedVersion());
        long balanceBefore = product.restock(request.quantity());
        return recordStockChange(product, productId, request.expectedVersion(),
                StockMovement.restock(product, balanceBefore));
    }

    @Override
    @Transactional
    public ProductResponses.Detail adjustStock(long productId, ProductRequests.AdjustStock request) {
        ServiceChecks.validate(validator, request);
        Product product = lockCurrentProduct(productId, request.expectedVersion());
        long balanceBefore = product.adjustStock(request.quantityDelta());
        return recordStockChange(product, productId, request.expectedVersion(),
                StockMovement.adjustment(product, balanceBefore, request.reason()));
    }

    private Product requireProduct(long productId) {
        return products.findById(productId).orElseThrow(() -> new ResourceNotFoundException(RESOURCE, productId));
    }

    private Product requireCurrentProduct(long productId, long expectedVersion) {
        Product product = requireProduct(productId);
        ServiceChecks.requireVersion(RESOURCE, productId, expectedVersion, product.getVersion());
        return product;
    }

    private Product lockCurrentProduct(long productId, long expectedVersion) {
        Product product = products.findLockedById(productId)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE, productId));
        ServiceChecks.requireVersion(RESOURCE, productId, expectedVersion, product.getVersion());
        return product;
    }

    private ProductResponses.Detail flushAndMap(Product product, long productId, long expectedVersion) {
        ServiceChecks.flushVersioned(products::flush, RESOURCE, productId, expectedVersion);
        return ProductMapper.toDetail(product);
    }

    private ProductResponses.Detail recordStockChange(Product product, long productId, long expectedVersion,
                                                        StockMovement movement) {
        ServiceChecks.flushVersioned(products::flush, RESOURCE, productId, expectedVersion);
        stockMovements.save(movement);
        return ProductMapper.toDetail(product);
    }
}
