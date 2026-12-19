package com.orderapp.repository;

import com.orderapp.model.entity.Product;
import com.orderapp.repository.projection.ProductSelection;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    Optional<Product> findByProductNumber(String productNumber);

    default Page<Product> findActiveProducts(Pageable pageable) {
        return search(null, false, pageable);
    }

    // archived: null includes both active and archived products.
    default Page<Product> search(String search, Boolean archived, Pageable pageable) {
        return searchMatching(RepositoryQuerySupport.contains(search), archived,
                RepositoryQuerySupport.stable(pageable, Sort.by("name")));
    }

    @Query("""
            select p from Product p
            where (:archived is null
                or (:archived = true and p.archivedAt is not null)
                or (:archived = false and p.archivedAt is null))
              and (:pattern is null
                or lower(p.name) like lower(:pattern) escape '!'
                or lower(p.productNumber) like lower(:pattern) escape '!')
            """)
    Page<Product> searchMatching(@Param("pattern") String pattern, @Param("archived") Boolean archived,
                                 Pageable pageable);

    default Slice<ProductSelection> selectActiveProducts(String prefix, Pageable pageable) {
        return selectActiveMatching(RepositoryQuerySupport.startsWith(prefix),
                RepositoryQuerySupport.withSort(pageable, Sort.unsorted()));
    }

    @Query("""
            select p.id as id, p.productNumber as productNumber, p.name as name,
                   p.unitPrice as unitPrice, p.stockQuantity as stockQuantity
            from Product p
            where p.archivedAt is null
              and (:pattern is null or lower(p.name) like lower(:pattern) escape '!'
                or lower(p.productNumber) like lower(:pattern) escape '!')
            order by p.name, p.id
            """)
    Slice<ProductSelection> selectActiveMatching(@Param("pattern") String pattern, Pageable pageable);

    default Page<Product> findLowStock(Pageable pageable) {
        return findActiveBelowStockThreshold(RepositoryQuerySupport.stable(pageable, Sort.by("stockQuantity")));
    }

    @Query("""
            select p from Product p
            where p.archivedAt is null and p.stockQuantity <= p.lowStockThreshold
            """)
    Page<Product> findActiveBelowStockThreshold(Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Transactional(propagation = Propagation.MANDATORY)
    Optional<Product> findLockedById(Long id);

    /**
     * Returns one on success and zero if the product or quantity cannot be used.
     * Refresh an already managed Product before reading it again in the same transaction.
     */
    @Modifying(flushAutomatically = true)
    @Transactional(propagation = Propagation.MANDATORY)
    @Query(value = """
            update dbo.products
            set stock_quantity = stock_quantity - :quantity,
                version = version + 1,
                updated_at = SYSUTCDATETIME()
            where id = :productId and archived_at is null
              and :quantity > 0 and stock_quantity >= :quantity
            """, nativeQuery = true)
    int deductAvailableStock(@Param("productId") long productId, @Param("quantity") long quantity);
}
