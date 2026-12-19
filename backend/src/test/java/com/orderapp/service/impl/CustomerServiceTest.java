package com.orderapp.service.impl;

import com.orderapp.dto.request.SelectionRequest;
import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.customer.CustomerRequests;
import com.orderapp.exception.ResourceNotFoundException;
import com.orderapp.exception.VersionConflictException;
import com.orderapp.model.entity.Customer;
import com.orderapp.repository.CustomerRepository;
import com.orderapp.repository.projection.CustomerSelection;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CustomerServiceTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final CustomerServiceImpl service = new CustomerServiceImpl(customers, FACTORY.getValidator());

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    @Test
    void createsCustomerWithNormalizedFieldsAndMapsTheGeneratedNumber() {
        when(customers.saveAndFlush(any(Customer.class))).thenAnswer(invocation -> {
            Customer customer = invocation.getArgument(0);
            ReflectionTestUtils.setField(customer, "id", 7L);
            ReflectionTestUtils.setField(customer, "customerNumber", "CUS-000007");
            return customer;
        });

        var result = service.create(new CustomerRequests.Create("  North Clinic  ", " orders@example.com ", " ", " A 1 "));

        assertThat(result.id()).isEqualTo(7L);
        assertThat(result.customerNumber()).isEqualTo("CUS-000007");
        assertThat(result.name()).isEqualTo("North Clinic");
        assertThat(result.email()).isEqualTo("orders@example.com");
        assertThat(result.phone()).isNull();
        assertThat(result.billingAddress()).isEqualTo("A 1");
    }

    @Test
    void updatesManagedCustomerAndReadsTheVersionAfterFlush() {
        Customer customer = new Customer("Original", "old@example.com", "123", null);
        when(customers.findById(7L)).thenReturn(Optional.of(customer));
        doAnswer(invocation -> {
            assertThat(customer.getName()).isEqualTo("Updated");
            ReflectionTestUtils.setField(customer, "version", 1L);
            return null;
        }).when(customers).flush();

        var result = service.update(7L, new CustomerRequests.Update(" Updated ", "  ", " 456 ", null, 0L));

        assertThat(result.email()).isNull();
        assertThat(result.phone()).isEqualTo("456");
        assertThat(result.version()).isEqualTo(1L);
        verify(customers, never()).save(any());
    }

    @Test
    void archivesAndReactivatesWithoutReplacingTheOriginalArchiveTime() {
        Customer customer = new Customer("Clinic", null, null, null);
        when(customers.findById(7L)).thenReturn(Optional.of(customer));

        LocalDateTime archivedAt = service.archive(7L, new VersionRequest(0L)).archivedAt();
        assertThat(archivedAt).isNotNull();
        assertThat(archivedAt.getNano() % 1_000_000).isZero();
        assertThat(service.archive(7L, new VersionRequest(0L)).archivedAt()).isEqualTo(archivedAt);
        assertThat(service.reactivate(7L, new VersionRequest(0L)).archivedAt()).isNull();
    }

    @Test
    void rejectsBlankNamesAndMalformedContactDataBeforePersistence() {
        assertThatThrownBy(() -> service.create(new CustomerRequests.Create("  ", "bad address", null, null)))
                .isInstanceOf(ConstraintViolationException.class)
                .hasMessageContaining("name").hasMessageContaining("email");
        verifyNoInteractions(customers);
    }

    @Test
    void rejectsStaleVersionsBeforeChangingTheEntity() {
        Customer customer = new Customer("Original", null, null, null);
        ReflectionTestUtils.setField(customer, "version", 3L);
        when(customers.findById(7L)).thenReturn(Optional.of(customer));

        assertThatThrownBy(() -> service.update(7L, new CustomerRequests.Update("New", null, null, null, 2L)))
                .isInstanceOf(VersionConflictException.class).hasMessageContaining("version 3");
        assertThat(customer.getName()).isEqualTo("Original");
        verify(customers, never()).flush();
    }

    @Test
    void translatesAnOptimisticConflictDuringFlush() {
        when(customers.findById(7L)).thenReturn(Optional.of(new Customer("Clinic", null, null, null)));
        doThrow(new OptimisticLockingFailureException("Concurrent write")).when(customers).flush();

        assertThatThrownBy(() -> service.archive(7L, new VersionRequest(0L)))
                .isInstanceOf(VersionConflictException.class)
                .hasCauseInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void reportsMissingCustomersAndReusesTheBoundedActiveSelection() {
        assertThatThrownBy(() -> service.getById(99L))
                .isInstanceOf(ResourceNotFoundException.class).hasMessageContaining("99");

        CustomerSelection selection = mock(CustomerSelection.class);
        when(selection.getId()).thenReturn(7L);
        when(selection.getName()).thenReturn("Clinic");
        when(customers.selectActiveCustomers("Cli", PageRequest.of(0, 20)))
                .thenReturn(new SliceImpl<>(List.of(selection)));

        assertThat(service.selectActive(new SelectionRequest("Cli"))).singleElement()
                .satisfies(result -> assertThat(result.id()).isEqualTo(7L));
    }
}
