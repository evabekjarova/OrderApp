package com.orderapp.repository;

import com.orderapp.model.entity.Order;
import com.orderapp.model.enums.OrderStatus;
import com.orderapp.repository.projection.OrderHeader;
import com.orderapp.repository.projection.OrderSummary;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

public interface OrderRepository extends Repository<Order, Long> {

    String SUMMARY_FILTERS = """
            where o.deletedAt is null
              and (:pattern is null or lower(o.orderNumber) like lower(:pattern) escape '!'
                or lower(o.customerName) like lower(:pattern) escape '!')
              and (:status is null or o.status = :status)
              and (:customerId is null or o.customer.id = :customerId)
              and (:fromDate is null or o.orderDate >= :fromDate)
              and (:toDate is null or o.orderDate <= :toDate)
            """;

    Set<String> SUMMARY_SORT_FIELDS = Set.of(
            "id", "orderNumber", "orderDate", "customerName", "status", "itemCount", "totalAmount", "version");

    <S extends Order> S save(S order);

    void flush();

    default Optional<Order> findById(Long id) {
        return findByIdAndDeletedAtIsNull(id);
    }

    Optional<Order> findByIdAndDeletedAtIsNull(Long id);

    Optional<Order> findByOrderNumberAndDeletedAtIsNull(String orderNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Transactional(propagation = Propagation.MANDATORY)
    Optional<Order> findLockedByIdAndDeletedAtIsNull(Long id);

    default Page<OrderSummary> findByCustomerId(long customerId, Pageable pageable) {
        return searchSummaries(null, null, customerId, null, null, pageable);
    }

    // Both order date bounds are inclusive.
    default Page<OrderSummary> searchSummaries(String search, OrderStatus status, Long customerId,
                                               LocalDate fromDate, LocalDate toDate, Pageable pageable) {
        for (Sort.Order sort : pageable.getSort()) {
            if (!SUMMARY_SORT_FIELDS.contains(sort.getProperty()) || sort.isIgnoreCase()) {
                throw new IllegalArgumentException("Unsupported order summary sort: " + sort);
            }
        }
        return querySummaries(RepositoryQuerySupport.contains(search), status, customerId, fromDate, toDate,
                RepositoryQuerySupport.stable(pageable, Sort.by(Sort.Order.desc("orderDate"), Sort.Order.desc("id"))));
    }

    @Query(value = """
            select o.id as id, o.orderNumber as orderNumber, o.orderDate as orderDate,
                   o.customerName as customerName, o.status as status, o.version as version,
                   count(i.id) as itemCount, coalesce(sum(i.unitPrice * i.quantity), 0.00BD) as totalAmount
            from SalesOrder o
            left join OrderItem i on i.order.id = o.id
            """ + SUMMARY_FILTERS + """
            group by o.id, o.orderNumber, o.orderDate, o.customerName, o.status, o.version
            """, countQuery = "select count(o.id) from SalesOrder o " + SUMMARY_FILTERS)
    Page<OrderSummary> querySummaries(@Param("pattern") String pattern, @Param("status") OrderStatus status,
                                      @Param("customerId") Long customerId, @Param("fromDate") LocalDate fromDate,
                                      @Param("toDate") LocalDate toDate, Pageable pageable);

    @Query("""
            select o.id as id, o.orderNumber as orderNumber, o.orderDate as orderDate,
                   o.customer.id as customerId, o.customerName as customerName, o.customerEmail as customerEmail,
                   o.customerBillingAddress as customerBillingAddress, o.note as note, o.currencyCode as currencyCode,
                   o.status as status, o.confirmedAt as confirmedAt, o.version as version,
                   (select coalesce(sum(i.unitPrice * i.quantity), 0.00BD)
                    from OrderItem i where i.order.id = o.id) as totalAmount
            from SalesOrder o
            where o.id = :orderId and o.deletedAt is null
            """)
    Optional<OrderHeader> findHeaderById(@Param("orderId") long orderId);
}
