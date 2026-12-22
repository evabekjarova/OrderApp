package com.orderapp.service.impl;

import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.SelectionRequest;
import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.customer.CustomerRequests;
import com.orderapp.dto.response.PageResponse;
import com.orderapp.dto.response.customer.CustomerResponses;
import com.orderapp.exception.DuplicateCustomerEmailException;
import com.orderapp.exception.ResourceNotFoundException;
import com.orderapp.mapper.CustomerMapper;
import com.orderapp.mapper.PageMapper;
import com.orderapp.model.entity.Customer;
import com.orderapp.repository.CustomerRepository;
import com.orderapp.service.CustomerService;
import jakarta.validation.Validator;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class CustomerServiceImpl implements CustomerService {

    private static final String RESOURCE = "Customer";

    private final CustomerRepository customers;
    private final Validator validator;

    public CustomerServiceImpl(CustomerRepository customers, Validator validator) {
        this.customers = customers;
        this.validator = validator;
    }

    @Override
    @Transactional
    public CustomerResponses.Detail create(CustomerRequests.Create request) {
        ServiceChecks.validate(validator, request);
        if (customers.existsByEmailKey(request.email())) {
            throw new DuplicateCustomerEmailException();
        }
        var customer = new Customer(request.name(), request.email(), request.phone(), request.billingAddress());
        return CustomerMapper.toDetail(customers.saveAndFlush(customer));
    }

    @Override
    @Transactional
    public CustomerResponses.Detail update(long customerId, CustomerRequests.Update request) {
        ServiceChecks.validate(validator, request);
        Customer customer = requireCurrentCustomer(customerId, request.expectedVersion());
        if (customers.existsByEmailKeyExcludingCustomer(request.email(), customerId)) {
            throw new DuplicateCustomerEmailException();
        }
        customer.updateDetails(request.name(), request.email(), request.phone(), request.billingAddress());
        return flushAndMap(customer, customerId, request.expectedVersion());
    }

    @Override
    public CustomerResponses.Detail getById(long customerId) {
        return CustomerMapper.toDetail(requireCustomer(customerId));
    }

    @Override
    public PageResponse<CustomerResponses.ListItem> search(CustomerRequests.Search request) {
        ServiceChecks.validate(validator, request);
        var pageable = PageMapper.toPageable(request.page(), request.sortBy().property(), request.direction());
        return PageMapper.toResponse(customers.search(request.search(), request.archived(), pageable),
                CustomerMapper::toListItem);
    }

    @Override
    public List<CustomerResponses.Selection> selectActive(SelectionRequest request) {
        ServiceChecks.validate(validator, request);
        return customers.selectActiveCustomers(request.prefix(), PageRequest.of(0, PageOptions.DEFAULT.pageSize()))
                .map(CustomerMapper::toSelection).getContent();
    }

    @Override
    @Transactional
    public CustomerResponses.Detail archive(long customerId, VersionRequest request) {
        ServiceChecks.validate(validator, request);
        Customer customer = requireCurrentCustomer(customerId, request.expectedVersion());
        customer.archive(LocalDateTime.now(ZoneOffset.UTC));
        return flushAndMap(customer, customerId, request.expectedVersion());
    }

    @Override
    @Transactional
    public CustomerResponses.Detail reactivate(long customerId, VersionRequest request) {
        ServiceChecks.validate(validator, request);
        Customer customer = requireCurrentCustomer(customerId, request.expectedVersion());
        customer.reactivate();
        return flushAndMap(customer, customerId, request.expectedVersion());
    }

    private Customer requireCustomer(long customerId) {
        return customers.findById(customerId).orElseThrow(() -> new ResourceNotFoundException(RESOURCE, customerId));
    }

    private Customer requireCurrentCustomer(long customerId, long expectedVersion) {
        Customer customer = requireCustomer(customerId);
        ServiceChecks.requireVersion(RESOURCE, customerId, expectedVersion, customer.getVersion());
        return customer;
    }

    private CustomerResponses.Detail flushAndMap(Customer customer, long customerId, long expectedVersion) {
        ServiceChecks.flushVersioned(customers::flush, RESOURCE, customerId, expectedVersion);
        return CustomerMapper.toDetail(customer);
    }
}
