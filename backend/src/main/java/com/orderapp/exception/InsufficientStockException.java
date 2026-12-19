package com.orderapp.exception;

public class InsufficientStockException extends InvalidInventoryOperationException {

    public InsufficientStockException(Long productId, String productName, long required, long available) {
        super("Insufficient stock for product " + productId + " (" + productName + "): required " + required
                + ", available " + available + ".");
    }
}
