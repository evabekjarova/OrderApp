package com.orderapp.service;

import com.orderapp.dto.request.SelectionRequest;
import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.customer.CustomerRequests;
import com.orderapp.dto.response.PageResponse;
import com.orderapp.dto.response.customer.CustomerResponses;

import java.util.List;

public interface CustomerService {

    CustomerResponses.Detail create(CustomerRequests.Create request);

    CustomerResponses.Detail update(long customerId, CustomerRequests.Update request);

    CustomerResponses.Detail getById(long customerId);

    PageResponse<CustomerResponses.ListItem> search(CustomerRequests.Search request);

    List<CustomerResponses.Selection> selectActive(SelectionRequest request);

    CustomerResponses.Detail archive(long customerId, VersionRequest request);

    CustomerResponses.Detail reactivate(long customerId, VersionRequest request);
}
