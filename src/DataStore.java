
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class DataStore {

    public static final String[] CATEGORIES = {
            "Coffee",
            "Non-Coffee",
            "Frappes",
            "Snacks",
            "Signature Drinks"
    };

    private static final DataStore INSTANCE = new DataStore();

    private final List<MenuItem> menu = new ArrayList<>();
    private final List<Order> orders = new ArrayList<>();

    private int nextItemId = 1;
    private int nextOrderNo = 1;

    public static DataStore get() {
        return INSTANCE;
    }

    private DataStore() {

        try (Connection conn = DatabaseConnection.getConnection()) {

            loadMenu(conn);
            loadOrders(conn);

            System.out.println("SipSync MySQL data loaded!");

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Cannot load SipSync database.", e
            );
        }

        // Automatically save changes every 2 seconds.
        Thread saver = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(2000);
                    save();
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "sipsync-autosave");

        saver.setDaemon(true);
        saver.start();

        Runtime.getRuntime().addShutdownHook(
                new Thread(this::save)
        );
    }

    // ================= MENU =================

    public synchronized List<MenuItem> getMenu() {
        return new ArrayList<>(menu);
    }

    public synchronized MenuItem findByName(String name) {

        for (MenuItem m : menu) {
            if (m.getName().equalsIgnoreCase(name)) {
                return m;
            }
        }

        return null;
    }

    public synchronized MenuItem addMenuItem(
            String name,
            String category,
            double price,
            String imageFile
    ) {

        MenuItem m = new MenuItem(
                nextItemId++,
                name,
                category,
                price,
                imageFile
        );

        menu.add(m);

        try {
            saveToDatabase();
            return m;
        } catch (SQLException e) {
            menu.remove(m);
            throw new IllegalStateException(
                    "Could not add menu item.", e
            );
        }
    }

    private void loadMenu(Connection conn)
            throws SQLException {

        String sql = "SELECT * FROM menu_items ORDER BY item_id";

        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {

                MenuItem m = new MenuItem(
                        rs.getInt("item_id"),
                        rs.getString("name"),
                        rs.getString("category"),
                        rs.getDouble("price"),
                        rs.getString("image_path")
                );

                m.setAvailability(
                        rs.getBoolean("is_available")
                );

                menu.add(m);

                nextItemId = Math.max(
                        nextItemId,
                        m.getItemId() + 1
                );
            }
        }
    }

    private void saveMenu(Connection conn)
            throws SQLException {

        String sql = """
                INSERT INTO menu_items
                (item_id, name, category, price,
                 is_available, image_path)
                VALUES (?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    name = VALUES(name),
                    category = VALUES(category),
                    price = VALUES(price),
                    is_available = VALUES(is_available),
                    image_path = VALUES(image_path)
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            for (MenuItem m : menu) {

                ps.setInt(1, m.getItemId());
                ps.setString(2, m.getName());
                ps.setString(3, m.getCategory());
                ps.setDouble(4, m.getPrice());
                ps.setBoolean(5, m.isAvailable());
                ps.setString(6, m.getImageFile());

                ps.addBatch();
            }

            ps.executeBatch();
        }
    }

    // ================= ORDERS =================

    public synchronized Order placeOrder(
            List<OrderItem> items,
            String paymentMethod
    ) {

        Order o = new Order(
                nextOrderNo++,
                items,
                paymentMethod
        );

        orders.add(o);

        try {
            saveToDatabase();
            return o;
        } catch (SQLException e) {
            orders.remove(o);
            throw new IllegalStateException(
                    "Could not save order.", e
            );
        }
    }

    public synchronized List<Order> getOrders() {
        return new ArrayList<>(orders);
    }

    // ================= SAVE DATABASE =================

    public synchronized void save() {

        try {
            saveToDatabase();
        } catch (SQLException e) {
            System.err.println(
                    "Could not save database: " + e.getMessage()
            );
        }
    }

    private void saveToDatabase() throws SQLException {

        try (Connection conn = DatabaseConnection.getConnection()) {

            conn.setAutoCommit(false);

            try {

                saveMenu(conn);

                for (Order o : orders) {
                    saveOrder(conn, o);
                }

                conn.commit();

            } catch (SQLException | RuntimeException e) {

                conn.rollback();
                throw e;
            }
        }
    }

    private void saveOrder(Connection conn, Order o)
            throws SQLException {

        int orderId = findOrderId(
                conn, o.getOrderNumber()
        );

        if (orderId == -1) {

            String sql = """
                    INSERT INTO orders
                    (order_number, order_date, status, total_amount)
                    VALUES (?, ?, ?, ?)
                    """;

            try (PreparedStatement ps = conn.prepareStatement(
                    sql, Statement.RETURN_GENERATED_KEYS)) {

                ps.setString(1,
                        String.valueOf(o.getOrderNumber()));

                ps.setTimestamp(2,
                        Timestamp.valueOf(o.getOrderDate()));

                ps.setString(3, o.getStatus().name());
                ps.setDouble(4, o.getTotalAmount());

                ps.executeUpdate();

                try (ResultSet keys = ps.getGeneratedKeys()) {

                    if (!keys.next()) {
                        throw new SQLException(
                                "Order ID was not generated."
                        );
                    }

                    orderId = keys.getInt(1);
                }
            }

            for (OrderItem item : o.getItems()) {
                saveOrderItem(conn, orderId, item);
            }

        } else {

            String sql = """
                    UPDATE orders
                    SET status = ?, total_amount = ?
                    WHERE order_id = ?
                    """;

            try (PreparedStatement ps = conn.prepareStatement(sql)) {

                ps.setString(1, o.getStatus().name());
                ps.setDouble(2, o.getTotalAmount());
                ps.setInt(3, orderId);

                ps.executeUpdate();
            }
        }

        savePayment(conn, orderId, o);
        saveReceipt(conn, orderId, o);
    }

    private int findOrderId(Connection conn, int orderNumber)
            throws SQLException {

        String sql = """
                SELECT order_id FROM orders
                WHERE order_number = ?
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, String.valueOf(orderNumber));

            try (ResultSet rs = ps.executeQuery()) {

                if (rs.next()) {
                    return rs.getInt("order_id");
                }
            }
        }

        return -1;
    }

    // ================= ORDER ITEMS =================

    private void saveOrderItem(
            Connection conn,
            int orderId,
            OrderItem item
    ) throws SQLException {

        String sql = """
                INSERT INTO order_items
                (order_id, item_id, quantity, unit_price, subtotal)
                VALUES (?, ?, ?, ?, ?)
                """;

        int orderItemId;

        try (PreparedStatement ps = conn.prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt(1, orderId);
            ps.setInt(2, item.getItem().getItemId());
            ps.setInt(3, item.getQuantity());
            ps.setDouble(4, item.getUnitPrice());
            ps.setDouble(5, item.calculateSubtotal());

            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {

                if (!keys.next()) {
                    throw new SQLException(
                            "Order item ID was not generated."
                    );
                }

                orderItemId = keys.getInt(1);
            }
        }

        if (item.getCustomization() != null) {

            saveCustomization(
                    conn,
                    orderItemId,
                    item.getCustomization()
            );
        }
    }

    // ================= CUSTOMIZATIONS =================

    private void saveCustomization(
            Connection conn,
            int orderItemId,
            Customization c
    ) throws SQLException {

        String sql = """
                INSERT INTO customizations
                (order_item_id, size, temperature,
                 milk_type, sweetness)
                VALUES (?, ?, ?, ?, ?)
                """;

        int customizationId;

        try (PreparedStatement ps = conn.prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt(1, orderItemId);
            ps.setString(2, c.getSize());
            ps.setString(3, c.getTemperature());
            ps.setString(4, c.getMilkType());
            ps.setString(5, c.getSweetness());

            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {

                if (!keys.next()) {
                    throw new SQLException(
                            "Customization ID was not generated."
                    );
                }

                customizationId = keys.getInt(1);
            }
        }

        String addonSql = """
                INSERT INTO customization_addons
                (customization_id, addon_name)
                VALUES (?, ?)
                """;

        try (PreparedStatement ps =
                     conn.prepareStatement(addonSql)) {

            for (String addon : c.getAddOns()) {

                ps.setInt(1, customizationId);
                ps.setString(2, addon);
                ps.addBatch();
            }

            ps.executeBatch();
        }
    }

    // ================= PAYMENTS =================

    private void savePayment(
            Connection conn,
            int orderId,
            Order o
    ) throws SQLException {

        String sql = """
                INSERT INTO payments
                (order_id, method, amount, is_confirmed)
                VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    method = VALUES(method),
                    amount = VALUES(amount),
                    is_confirmed = VALUES(is_confirmed)
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, orderId);
            ps.setString(2, o.getPayment().getMethod());
            ps.setDouble(3, o.getPayment().getAmount());
            ps.setBoolean(4, o.getPayment().isConfirmed());

            ps.executeUpdate();
        }
    }

    // ================= RECEIPTS =================

    private void saveReceipt(
            Connection conn,
            int orderId,
            Order o
    ) throws SQLException {

        String sql = """
                INSERT INTO receipts
                (order_id, date_time, total_amount)
                VALUES (?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    total_amount = VALUES(total_amount)
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, orderId);

            ps.setTimestamp(2,
                    Timestamp.valueOf(o.getOrderDate()));

            ps.setDouble(3, o.getTotalAmount());

            ps.executeUpdate();
        }
    }

    // ================= LOAD ORDERS =================

    private void loadOrders(Connection conn)
            throws SQLException {

        String sql = """
                SELECT o.*, p.method, p.is_confirmed
                FROM orders o
                JOIN payments p
                    ON o.order_id = p.order_id
                ORDER BY o.order_id
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {

                int orderId = rs.getInt("order_id");

                int orderNo = Integer.parseInt(
                        rs.getString("order_number")
                );

                LocalDateTime date = rs
                        .getTimestamp("order_date")
                        .toLocalDateTime();

                List<OrderItem> items =
                        loadOrderItems(conn, orderId);

                Order o = new Order(
                        orderNo,
                        items,
                        rs.getString("method"),
                        date
                );

                if (rs.getBoolean("is_confirmed")) {
                    o.getPayment().confirmPayment();
                }

                Order.Status target = Order.Status.valueOf(
                        rs.getString("status")
                                .toUpperCase(java.util.Locale.ROOT)
                );

                if (target == Order.Status.CANCELLED) {

                    o.cancel();

                } else {

                    for (int i = 0;
                         i < 5 && o.getStatus() != target;
                         i++) {

                        if (!o.updateStatus()) {
                            break;
                        }
                    }
                }

                orders.add(o);

                nextOrderNo = Math.max(
                        nextOrderNo, orderNo + 1
                );
            }
        }
    }

    // ================= LOAD ORDER ITEMS =================

    private List<OrderItem> loadOrderItems(
            Connection conn,
            int orderId
    ) throws SQLException {

        List<OrderItem> items = new ArrayList<>();

        String sql = """
                SELECT oi.*, m.name, m.category, m.image_path
                FROM order_items oi
                JOIN menu_items m
                    ON oi.item_id = m.item_id
                WHERE oi.order_id = ?
                ORDER BY oi.order_item_id
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, orderId);

            try (ResultSet rs = ps.executeQuery()) {

                while (rs.next()) {

                    Customization c = loadCustomization(
                            conn,
                            rs.getInt("order_item_id")
                    );

                    double unitPrice =
                            rs.getDouble("unit_price");

                    double basePrice = unitPrice -
                            (c == null ? 0 : c.getExtraCost());

                    MenuItem m = new MenuItem(
                            rs.getInt("item_id"),
                            rs.getString("name"),
                            rs.getString("category"),
                            basePrice,
                            rs.getString("image_path")
                    );

                    OrderItem item = new OrderItem(
                            m,
                            c,
                            rs.getInt("quantity")
                    );

                    items.add(item);
                }
            }
        }

        return items;
    }

    // ================= LOAD CUSTOMIZATION =================

    private Customization loadCustomization(
            Connection conn,
            int orderItemId
    ) throws SQLException {

        String sql = """
                SELECT * FROM customizations
                WHERE order_item_id = ?
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, orderItemId);

            try (ResultSet rs = ps.executeQuery()) {

                if (!rs.next()) {
                    return null;
                }

                Customization c = new Customization();

                c.setSize(rs.getString("size"));
                c.setTemperature(rs.getString("temperature"));
                c.setMilkType(rs.getString("milk_type"));
                c.setSweetness(rs.getString("sweetness"));

                int customizationId =
                        rs.getInt("customization_id");

                String addonSql = """
                        SELECT addon_name
                        FROM customization_addons
                        WHERE customization_id = ?
                        ORDER BY addon_id
                        """;

                try (PreparedStatement addonPs =
                             conn.prepareStatement(addonSql)) {

                    addonPs.setInt(1, customizationId);

                    try (ResultSet addonRs =
                                 addonPs.executeQuery()) {

                        while (addonRs.next()) {

                            c.getAddOns().add(
                                    addonRs.getString("addon_name")
                            );
                        }
                    }
                }

                return c;
            }
        }
    }
}
