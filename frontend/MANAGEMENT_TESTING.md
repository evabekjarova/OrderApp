# Customers, Products and Inventory manual verification

Start the backend in its normal profile with the existing development database. From the frontend directory, run `npm ci` and `npm run dev`. Open `http://localhost:5173`.

## Read-only checks with existing demo data

- On **Customers**, search by customer name, customer number, email and phone. Change the status filter, sort direction, and rows per page. Open a complete billing address and confirm keyboard focus returns to the invoking control when the dialog closes.
- On **Products**, search by name or product number and verify catalog prices, thresholds, lifecycle status and stock badges. Zero stock shows **Out of stock**. Positive stock at or below the threshold shows **Low stock**.
- On **Inventory**, switch quickly between two products. Confirm the history always belongs to the currently selected product. Filter movements by type and local calendar dates, change their order, and paginate. Check signed changes, balances, reasons and related order references. Movement timestamps remain in UTC.
- Set **From date** and **To date** to the same local day and check that the range includes the whole day. If checking the request in browser developer tools, verify `fromTime` is local midnight converted to UTC and `toTime` is the next local midnight converted to UTC. Use a daylight-saving transition date to verify that both UTC offsets are respected. Try an end date before the start, then clear the movement filters.
- Switch **Stock level** to **Low stock only**. Verify the page contains active products at or below threshold. This endpoint supports sorting and pagination. Search and archive filters are available in **All stock levels**.
- Open Orders, Customers, Products and Inventory at desktop and mobile widths. Check that filter controls and action buttons are visible, wide tables scroll within their cards, and keyboard focus returns after closing dialogs.

## Write checks with disposable records

- Create a temporary customer using all four required fields. Edit it, archive it, and verify it is excluded from a new order's customer selection. Reactivate it and verify it can be selected again. Keep existing demo customers unchanged.
- Create a temporary product with a positive initial balance, then edit its catalog price and threshold. Verify the existing stock stays the same. Archive and reactivate it, checking that order item selection reflects the current state.
- Select the temporary product in Inventory and verify its initial movement. Restock with a positive quantity and compare the before and after values in movement history. The backend restock request has no reason field.
- Try a correction below zero and a correction without a reason. Enter a valid signed correction with a reason, review the expected balance, then confirm. Reopen Products and an Orders product picker and verify the stock refreshes.
- Use two browser tabs to edit the same temporary record. Save in one tab, then attempt to save the stale form in the other. Verify the conflict preserves entered values and blocks reusing the stale version.
- Create a disposable order using only your temporary customer and product. Confirm, then cancel where allowed. Verify Inventory and movement history after each transition. Use dedicated temporary catalog stock for these checks.

The product and inventory forms restrict stock inputs and previews to JavaScript-safe integers. Backend DTOs represent stock as SQL Server-compatible 64-bit integers.
