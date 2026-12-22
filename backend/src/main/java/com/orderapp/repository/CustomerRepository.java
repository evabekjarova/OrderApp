package com.orderapp.repository;

import com.orderapp.model.entity.Customer;
import com.orderapp.repository.projection.CustomerSelection;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    Optional<Customer> findByCustomerNumber(String customerNumber);

    @Query(value = """
            SELECT CAST(CASE WHEN EXISTS (
                SELECT 1 FROM dbo.customers WHERE email_key = :email
            ) THEN 1 ELSE 0 END AS bit)
            """, nativeQuery = true)
    boolean existsByEmailKey(@Param("email") String email);

    @Query(value = """
            SELECT CAST(CASE WHEN EXISTS (
                SELECT 1 FROM dbo.customers WHERE email_key = :email AND id <> :customerId
            ) THEN 1 ELSE 0 END AS bit)
            """, nativeQuery = true)
    boolean existsByEmailKeyExcludingCustomer(@Param("email") String email, @Param("customerId") long customerId);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Transactional(propagation = Propagation.MANDATORY)
    Optional<Customer> findLockedById(Long id);

    default Page<Customer> findActiveCustomers(Pageable pageable) {
        return search(null, false, pageable);
    }

    // archived: null includes both active and archived customers.
    default Page<Customer> search(String search, Boolean archived, Pageable pageable) {
        return searchMatching(RepositoryQuerySupport.contains(search), archived,
                RepositoryQuerySupport.stable(pageable, Sort.by("name")));
    }

    @Query("""
            select c from Customer c
            where (:archived is null
                or (:archived = true and c.archivedAt is not null)
                or (:archived = false and c.archivedAt is null))
              and (:pattern is null
                or lower(c.name) like lower(:pattern) escape '!'
                or lower(c.customerNumber) like lower(:pattern) escape '!'
                or lower(c.email) like lower(:pattern) escape '!'
                or lower(c.phone) like lower(:pattern) escape '!')
            """)
    Page<Customer> searchMatching(@Param("pattern") String pattern, @Param("archived") Boolean archived,
                                  Pageable pageable);

    default Slice<CustomerSelection> selectActiveCustomers(String prefix, Pageable pageable) {
        return selectActiveMatching(RepositoryQuerySupport.startsWith(prefix),
                RepositoryQuerySupport.withSort(pageable, Sort.unsorted()));
    }

    @Query("""
            select c.id as id, c.customerNumber as customerNumber, c.name as name
            from Customer c
            where c.archivedAt is null
              and (:pattern is null or lower(c.name) like lower(:pattern) escape '!'
                or lower(c.customerNumber) like lower(:pattern) escape '!')
            order by c.name, c.id
            """)
    Slice<CustomerSelection> selectActiveMatching(@Param("pattern") String pattern, Pageable pageable);

    @Query("""
            select case when count(c.id) > 0 then true else false end
            from Customer c
            where c.id = :customerId
              and exists (select o.id from SalesOrder o where o.customer.id = c.id)
            """)
    boolean isReferencedByOrders(@Param("customerId") long customerId);
}
