# Orders manual verification

Use the already populated local development database. Start the backend in its normal profile and confirm it is reachable on port 8080. Start the frontend with `npm run dev` and open `http://localhost:5173/orders`.

## Read-only checks on demo records

- Confirm the first order is selected and that the order number, customer snapshot, date, note, items, totals, and status match the selected row. Rapidly switch among several rows and check that each detail panel follows the selected order.
- Search by order number and customer name. Filter by status and dates. To open orders for a specific customer, use `/orders?customerId=<id>`. Try an inverted date range and then clear the filters. Check the four sorting options, their context-specific directions, and pagination.
- Open status history for a delivered and a cancelled record. Check the chronological status changes and any cancellation reason. Confirm that terminal orders have no mutation or status actions beyond copying.
- Temporarily stop the backend if appropriate and verify that an unavailable request shows a retry action. Restore normal backend startup before continuing.

## Write checks on disposable records you create

Avoid changing existing demo orders. Use a new draft and note its generated order number.

1. In **New order**, add two distinct products, use a catalog price for one, and override the other. Verify line previews and the total. Add and remove an extra unsaved row and check duplicate, quantity, and price errors. Save once, then verify both items and the backend total in the selected draft. Check that saving an empty draft also works. Edit the date and note and then copy the draft with a different date. Verify that the new result is selected even if the active filters hide it.
2. Add an item with the catalog price, edit its quantity with the historical price retained, then remove it. Compare line totals and the order total in both sections after each operation. Try an invalid quantity, invalid price, and duplicate product.
3. For optimistic locking, open the same disposable draft in two browser tabs. Save in one tab and then submit the older form in the other. Verify that the form retains its text, the latest order is loaded, and the stale submission cannot be repeated. Close and reopen the form to review the current values.
4. Delete a disposable draft and confirm the master list selects an available order. Confirm that cancelling a draft requires a reason.
5. Verify confirmation and fulfilment only with disposable orders and dedicated disposable catalog products when an inventory write is safe. Check confirmation, processing, shipping, delivery, and post-confirmation cancellation on separate orders as appropriate. Confirm that stock and status history change through backend operations. An insufficient-stock error should leave the order as a draft. Skip this write check if only existing demo stock is available.

## Entity selection and quick customer creation

- Open the customer or product selector and search by the beginning of a name or business number. Use the arrow keys and Enter to choose a result. Press Escape to close the selector while keeping the order form open. Verify that a selected entity is still shown after a search excludes it.
- For an intentional write, fill the date and note and add an unsaved item before selecting **New customer**. Cancel once and check that values, items and focus are preserved. Test leaving required fields blank and entering malformed contact details. Next, create a disposable customer with valid name, email, phone and billing address. Verify that it is selected without submitting the order and that the unsaved item remains intact.
