package com.orderapp.mapper;

import com.orderapp.dto.response.customer.CustomerResponses;
import com.orderapp.model.entity.Customer;
import com.orderapp.repository.projection.CustomerSelection;

public final class CustomerMapper {

    private CustomerMapper() {
    }

    public static CustomerResponses.Detail toDetail(Customer customer) {
        return new CustomerResponses.Detail(customer.getId(), customer.getCustomerNumber(), customer.getName(),
                customer.getEmail(), customer.getPhone(), customer.getBillingAddress(), customer.getArchivedAt(),
                customer.getCreatedAt(), customer.getUpdatedAt(), customer.getVersion());
    }

    public static CustomerResponses.ListItem toListItem(Customer customer) {
        return new CustomerResponses.ListItem(customer.getId(), customer.getCustomerNumber(), customer.getName(),
                customer.getEmail(), customer.getPhone(), customer.getArchivedAt(), customer.getVersion());
    }

    public static CustomerResponses.Selection toSelection(CustomerSelection customer) {
        return new CustomerResponses.Selection(customer.getId(), customer.getCustomerNumber(), customer.getName());
    }
}
