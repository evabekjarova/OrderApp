package com.orderapp.controller;

import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.SelectionRequest;
import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.customer.CustomerRequests;
import com.orderapp.dto.response.PageResponse;
import com.orderapp.dto.response.customer.CustomerResponses;
import com.orderapp.service.CustomerService;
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
@RequestMapping("/api/customers")
public class CustomerController {

    private final CustomerService customers;
    private final QueryValidation validation;

    public CustomerController(CustomerService customers, QueryValidation validation) {
        this.customers = customers;
        this.validation = validation;
    }

    @GetMapping
    public PageResponse<CustomerResponses.ListItem> search(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean archived,
            @RequestParam(required = false) CustomerRequests.SortField sortBy,
            @RequestParam(required = false) PageOptions.Direction direction,
            @RequestParam(required = false) Integer pageNumber,
            @RequestParam(required = false) Integer pageSize) {
        return customers.search(validation.validate(new CustomerRequests.Search(search, archived, sortBy, direction,
                new PageOptions(pageNumber, pageSize))));
    }

    @GetMapping("/{customerId}")
    public CustomerResponses.Detail get(@PathVariable @Positive long customerId) {
        return customers.getById(customerId);
    }

    @GetMapping("/selection")
    public List<CustomerResponses.Selection> select(@Valid @ModelAttribute SelectionRequest request) {
        return customers.selectActive(request);
    }

    @PostMapping
    public ResponseEntity<CustomerResponses.Detail> create(@Valid @RequestBody CustomerRequests.Create request) {
        var customer = customers.create(request);
        return ResponseEntity.created(URI.create("/api/customers/" + customer.id())).body(customer);
    }

    @PutMapping("/{customerId}")
    public CustomerResponses.Detail update(@PathVariable @Positive long customerId,
                                           @Valid @RequestBody CustomerRequests.Update request) {
        return customers.update(customerId, request);
    }

    @PostMapping("/{customerId}/archive")
    public CustomerResponses.Detail archive(@PathVariable @Positive long customerId,
                                            @Valid @RequestBody VersionRequest request) {
        return customers.archive(customerId, request);
    }

    @PostMapping("/{customerId}/reactivate")
    public CustomerResponses.Detail reactivate(@PathVariable @Positive long customerId,
                                               @Valid @RequestBody VersionRequest request) {
        return customers.reactivate(customerId, request);
    }
}
