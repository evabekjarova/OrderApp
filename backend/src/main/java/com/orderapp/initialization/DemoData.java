package com.orderapp.initialization;

import com.orderapp.dto.request.customer.CustomerRequests;
import com.orderapp.dto.request.product.ProductRequests;
import com.orderapp.model.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import static com.orderapp.model.enums.OrderStatus.*;

final class DemoData {

    static final List<CustomerRequests.Create> CUSTOMERS = List.of(
            customer(1, "Alderbrook Family Clinic", "14 Lantern Lane, Alderbrook"),
            customer(2, "Juniper Gate Pharmacy", "82 Juniper Walk, Alderbrook"),
            customer(3, "Northmere Diagnostic Laboratory", "36 Glasshouse Road, Northmere"),
            customer(4, "Silverfen Medical Center", "105 Heron Avenue, Silverfen"),
            customer(5, "Cedar Reach Community Health Trust", "7 Cedar Quay, Cedar Reach"),
            customer(6, "Larchwell Dermatology Clinic", "51 Larchwell Crescent, Northmere"),
            customer(7, "Harbor Lantern Pharmacy", "23 Beacon Parade, Cedar Reach"),
            customer(8, "Blue Orchard Pathology Laboratory", "61 Orchard Square, Silverfen"),
            customer(9, "Westwillow Outpatient Center", "28 Willow Court, Westwillow"),
            customer(10, "Meadowglass Rehabilitation Institute", "94 Meadowglass Drive, Westwillow")
    );

    static final List<ProductRequests.Create> PRODUCTS = List.of(
            product(1, "Powder-Free Nitrile Gloves, Medium (100)", "8.95", 320, 45),
            product(2, "Powder-Free Nitrile Gloves, Large (100)", "9.15", 280, 40),
            product(3, "Type IIR Surgical Masks (50)", "6.80", 400, 55),
            product(4, "Sterile Gauze Swabs, 10 cm (25)", "5.20", 230, 35),
            product(5, "Disposable Luer-Lock Syringes, 5 mL (100)", "17.60", 165, 25),
            product(6, "Disposable Luer-Lock Syringes, 10 mL (100)", "21.40", 140, 20),
            product(7, "Digital Probe Thermometer", "9.30", 75, 12),
            product(8, "Automatic Upper-Arm Blood Pressure Monitor", "46.50", 62, 8),
            product(9, "Medical Surface Disinfectant, 1 L", "11.25", 155, 24),
            product(10, "Alcohol Hand Rub, 500 mL", "4.85", 210, 35),
            product(11, "Examination Couch Roll, 50 cm", "6.90", 140, 18),
            product(12, "Disposable Examination Gowns (10)", "13.50", 115, 15),
            product(13, "Sterile Saline Ampoules, 20 mL (20)", "7.45", 145, 20),
            product(14, "Non-Adherent Wound Dressings (20)", "12.80", 106, 15),
            product(15, "Hydrocolloid Dressings, 10 cm (5)", "16.35", 95, 12),
            product(16, "Cohesive Bandage, 7.5 cm (12)", "14.20", 120, 18),
            product(17, "Nitrile Specimen Collection Cups (50)", "19.40", 84, 10),
            product(18, "Sharps Container, 2 L", "4.60", 92, 14),
            product(19, "Disposable Tongue Depressors (100)", "3.55", 130, 20),
            product(20, "Adult Finger Pulse Oximeter", "25.90", 65, 9),
            product(21, "Paper Medical Tape, 2.5 cm (12)", "8.75", 115, 16),
            product(22, "Sampling Swabs with Transport Tubes (50)", "24.30", 98, 15),
            product(23, "Reusable Cold Pack, Small", "3.90", 0, 8),
            product(24, "Sterile Eye Pads (25)", "7.30", 0, 10),
            product(25, "Silicone Foam Dressings, Heel (5)", "22.90", 12, 5)
    );

    static final List<Order> ORDERS = List.of(
            order(1, "New treatment room opening stock.", List.of(DRAFT), null, 1, 4, 7),
            order(2, "Reserve a cold pack bundle for the next promotion.", List.of(DRAFT), null, 23, 21),
            order(3, "Consumables for the specimen intake desk.", List.of(DRAFT), null, 2, 17, 18, 22),
            order(4, "Prepare supplies for the community screening desk.", List.of(DRAFT), null, 1, 7, 8, 11, 20),
            order(5, "Quote requested for the home-care team.", List.of(DRAFT), null, 14, 16, 21),
            order(6, "Replenish dermatology procedure trolleys.", List.of(DRAFT, CONFIRMED), null, 4, 13, 15),
            order(7, "Weekly pharmacy counter replenishment.", List.of(DRAFT, CONFIRMED), null, 3, 10, 16, 21),
            order(8, "Collect the laboratory supplies at the loading dock.", List.of(DRAFT, CONFIRMED), null, 2, 17, 18),
            order(9, "Routine outpatient room supplies.", List.of(DRAFT, CONFIRMED), null, 5, 6, 11, 12, 19),
            order(10, "Pack monitoring equipment in a separate carton.", List.of(DRAFT, CONFIRMED, PROCESSING), null, 8, 20),
            order(11, "Place PPE and couch rolls on separate pick lists.", List.of(DRAFT, CONFIRMED, PROCESSING), null, 1, 3, 11),
            order(12, "Restock the first-aid section before Friday.", List.of(DRAFT, CONFIRMED, PROCESSING), null, 4, 14, 16, 21),
            order(13, "Deliver to the laboratory reception during business hours.", List.of(DRAFT, CONFIRMED, PROCESSING, SHIPPED),
                    null, 17, 18, 22),
            order(14, "Route cartons to the medical center stores.", List.of(DRAFT, CONFIRMED, PROCESSING, SHIPPED),
                    null, 2, 5, 6, 9, 12),
            order(15, "Ship wound care supplies with the next scheduled route.", List.of(DRAFT, CONFIRMED, PROCESSING, SHIPPED),
                    null, 13, 14, 15, 16),
            order(16, "Routine clinic stock delivered to reception.", List.of(DRAFT, CONFIRMED, PROCESSING, SHIPPED, DELIVERED),
                    null, 3, 4, 10),
            order(17, "Deliver examination and first-aid supplies to the dispensary.",
                    List.of(DRAFT, CONFIRMED, PROCESSING, SHIPPED, DELIVERED), null, 7, 16, 19, 21),
            order(18, "Laboratory bench and sample collection supplies.",
                    List.of(DRAFT, CONFIRMED, PROCESSING, SHIPPED, DELIVERED), null, 1, 9, 17, 18, 22),
            order(19, "Outreach clinic starter supplies.", List.of(DRAFT, CANCELLED),
                    "The outreach clinic was postponed before stock was allocated.", 7, 12, 20),
            order(20, "Replace supplies for a weekend rehabilitation session.", List.of(DRAFT, CONFIRMED, CANCELLED),
                    "The session was cancelled and the allocated stock was returned.", 4, 14, 16, 21)
    );

    private DemoData() {
    }

    static String marker(String group, int number) {
        return String.format(Locale.ROOT, "DEMO-%s%02d | ", group, number);
    }

    private static CustomerRequests.Create customer(int number, String name, String address) {
        return new CustomerRequests.Create(marker("C", number) + name,
                String.format(Locale.ROOT, "orderapp-demo-c%02d@example.com", number),
                String.format(Locale.ROOT, "+1 202 555 %04d", 100 + number),
                address + ", Fictional Healthcare District");
    }

    private static ProductRequests.Create product(int number, String name, String price, long stock, long threshold) {
        return new ProductRequests.Create(marker("P", number) + name, new BigDecimal(price), stock, threshold);
    }

    private static Order order(int number, String note, List<OrderStatus> path, String cancellation, int... products) {
        var lines = IntStream.range(0, products.length)
                .mapToObj(index -> new Line(products[index], 1 + (number + index * 3) % 9)).toList();
        return new Order(marker("O", number), marker("O", number) + note, (number - 1) % CUSTOMERS.size() + 1,
                LocalDate.of(2026, 12, number), lines, path, cancellation);
    }

    record Order(String marker, String note, int customer, LocalDate date, List<Line> lines,
                 List<OrderStatus> path, String cancellation) {
    }

    record Line(int product, int quantity) {
    }
}
