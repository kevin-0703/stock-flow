package com.stockflow.service;

import com.stockflow.dto.ApiModels.*;
import com.stockflow.entity.Inventory;
import com.stockflow.entity.Product;
import com.stockflow.exception.ApiException;
import com.stockflow.mapper.ApiMapper;
import com.stockflow.repository.*;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// A service owns the business rules and groups related database changes.
@Service
@Transactional(readOnly = true)
public class ProductService {
    private static final Set<String> SORT_FIELDS = Set.of("id", "name", "category", "unitPrice", "createdAt");
    private final ProductRepository products;
    private final InventoryRepository inventory;
    private final InventoryMovementRepository movements;
    private final CustomerOrderRepository orders;

    public ProductService(ProductRepository products, InventoryRepository inventory,
                          InventoryMovementRepository movements, CustomerOrderRepository orders) {
        this.products = products;
        this.inventory = inventory;
        this.movements = movements;
        this.orders = orders;
    }

    public ProductResponse get(Long id) {
        return ApiMapper.product(products.findById(id).orElseThrow(() -> ApiException.notFound("Product", id)));
    }

    public PageResponse<ProductResponse> list(String category, String keyword, BigDecimal minPrice,
                                              BigDecimal maxPrice, int page, int size, String sortBy,
                                              Sort.Direction direction) {
        if (!SORT_FIELDS.contains(sortBy)) {
            throw ApiException.invalid("sortBy must be id, name, category, unitPrice or createdAt");
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw ApiException.invalid("minPrice must be less than or equal to maxPrice");
        }
        Sort sort = Sort.by(direction, sortBy);
        if (!"id".equals(sortBy)) {
            sort = sort.and(Sort.by("id"));
        }
        return PageResponse.of(products.findAll(filters(category, keyword, minPrice, maxPrice),
                PageRequest.of(page, size, sort)).map(ApiMapper::product));
    }

    static Specification<Product> filters(String category, String keyword, BigDecimal min, BigDecimal max) {
        Specification<Product> spec = Specification.unrestricted();
        if (category != null && !category.isBlank()) {
            spec = spec.and((root, query, cb) ->
                    cb.equal(cb.lower(root.get("category")), category.strip().toLowerCase(Locale.ROOT)));
        }
        if (keyword != null && !keyword.isBlank()) {
            String value = "%" + keyword.strip().toLowerCase(Locale.ROOT)
                    .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), value, '!'),
                    cb.like(cb.lower(root.get("description")), value, '!'),
                    cb.like(cb.lower(root.get("sku")), value, '!')));
        }
        if (min != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("unitPrice"), min));
        }
        if (max != null) {
            spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.get("unitPrice"), max));
        }
        return spec;
    }

    // The product and its inventory row commit together.
    @Transactional
    public ProductResponse create(ProductRequest request) {
        String sku = request.sku().toUpperCase(Locale.ROOT);
        if (products.existsBySku(sku)) {
            throw ApiException.conflict("SKU already exists");
        }
        Product product = products.saveAndFlush(new Product(request.name().strip(), request.description(), sku,
                request.category().strip(), request.unitPrice()));
        inventory.save(new Inventory(product, 0, 0, 5));
        return ApiMapper.product(product);
    }

    @Transactional
    public ProductResponse update(Long id, ProductRequest request) {
        Product product = lockedProduct(id);
        String sku = request.sku().toUpperCase(Locale.ROOT);
        if (products.existsBySkuAndIdNot(sku, id)) {
            throw ApiException.conflict("SKU already exists");
        }
        product.update(request.name().strip(), request.description(), sku, request.category().strip(),
                request.unitPrice());
        products.flush();
        return ApiMapper.product(product);
    }

    @Transactional
    public void delete(Long id) {
        Product product = lockedProduct(id);
        Inventory stock = inventory.lockByProductId(id)
                .orElseThrow(() -> ApiException.notFound("Product inventory", id));
        if (stock.getQuantityAvailable() > 0 || stock.getQuantityReserved() > 0
                || orders.existsByItemsProductId(id) || movements.existsByProductId(id)) {
            throw ApiException.conflict("Product has stock, order items or inventory history");
        }
        inventory.delete(stock);
        inventory.flush();
        products.delete(product);
    }

    private Product lockedProduct(Long id) {
        return products.lockById(id).orElseThrow(() -> ApiException.notFound("Product", id));
    }
}
