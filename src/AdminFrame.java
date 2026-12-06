import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseMotionAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Administrator screen: manage the menu (items, prices, availability), view the daily sales and the sales analytics. */
public class AdminFrame extends JFrame {
    private final Administrator admin;
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);

    // menu tab
    private final DefaultTableModel menuModel = new DefaultTableModel(
            new String[]{"ID", "Item", "Category", "Price", "Availability", "Actions"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private static final int ACTIONS_COL = 5;
    private static final int CELL_PAD = 8;       // space around the buttons inside the Actions cell
    private static final int CELL_GAP = 8;       // space between Manage and the trash button
    private static final int TRASH_BTN_W = 46;   // width of the trash button
    private final JTable menuTable = new JTable(menuModel);
    private List<MenuItem> menuRows;

    // sales tab
    private final DefaultTableModel salesModel = new DefaultTableModel(
            new String[]{"Order #", "Time", "Items", "Payment Method", "Total"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable salesTable = new JTable(salesModel);
    private List<Order> salesRows = new ArrayList<>(); // same order as the rows in salesTable
    private final JLabel dateLbl = Theme.label("", Font.BOLD, 30, Theme.PRIMARY);
    private final JLabel ordersLbl = Theme.label("0", Font.BOLD, 30, Theme.PRIMARY);
    private final JLabel salesLbl = Theme.label("", Font.BOLD, 30, Theme.PRIMARY);

    // analytics tab
    private final SalesDashboard analytics = new SalesDashboard();

    public AdminFrame(Administrator admin) {
        this.admin = admin;
        Theme.prep(this, "SipSync Cafe - Administrator");
        setLayout(new BorderLayout());

        Theme.Btn logout = Theme.Btn.outline("Log Out");
        logout.addActionListener(e -> { admin.logout(); dispose(); new LoginFrame("Admin").setVisible(true); });
        add(Theme.header("Administrator", logout), BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.setBackground(Theme.CREAM);
        body.setBorder(new EmptyBorder(14, 18, 14, 18));

        JPanel nav = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        nav.setOpaque(false);
        ButtonGroup g = new ButtonGroup();
        Theme.Chip menuChip = new Theme.Chip("Manage Menu");
        Theme.Chip salesChip = new Theme.Chip("Daily Sales");
        Theme.Chip analyticsChip = new Theme.Chip("Sales Analytics");
        for (Theme.Chip c : new Theme.Chip[]{menuChip, salesChip, analyticsChip}) { c.setFont(Theme.font(Font.BOLD, 17)); g.add(c); nav.add(c); }
        menuChip.setSelected(true);
        menuChip.addActionListener(e -> { cards.show(content, "menu"); refreshMenu(); });
        salesChip.addActionListener(e -> { cards.show(content, "sales"); refreshSales(); });
        analyticsChip.addActionListener(e -> { cards.show(content, "analytics"); analytics.refresh(); });
        body.add(nav, BorderLayout.NORTH);

        content.setOpaque(false);
        content.add(menuPanel(), "menu");
        content.add(salesPanel(), "sales");
        content.add(analytics, "analytics");
        body.add(content, BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);

        refreshMenu();
        refreshSales();
        new Timer(3000, e -> refreshSales()).start();
    }

    // ---------------------------------------------------------------- menu
    private JPanel menuPanel() {
        JPanel p = new JPanel(new BorderLayout(0, 10));
        p.setOpaque(false);
        Theme.styleTable(menuTable);
        menuTable.setRowSelectionAllowed(false);
        menuTable.getColumnModel().getColumn(0).setMaxWidth(70);

        // "Manage" and "Delete" buttons shown on every row, beside Availability
        TableColumn actionsCol = menuTable.getColumnModel().getColumn(ACTIONS_COL);
        actionsCol.setMaxWidth(210);
        actionsCol.setMinWidth(210);
        actionsCol.setCellRenderer(new ActionButtonsRenderer());
        menuTable.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int r = menuTable.rowAtPoint(e.getPoint());
                int c = menuTable.columnAtPoint(e.getPoint());
                if (c != ACTIONS_COL || r < 0 || r >= menuRows.size()) return;
                Rectangle cell = menuTable.getCellRect(r, c, false);
                int trashLeft = cell.x + cell.width - CELL_PAD - TRASH_BTN_W - CELL_GAP / 2;   // right edge = trash button
                if (e.getX() >= trashLeft) deleteItem(menuRows.get(r));
                else openManageDialog(menuRows.get(r));
            }
        });
        menuTable.addMouseMotionListener(new MouseMotionAdapter() {
            @Override public void mouseMoved(MouseEvent e) {
                boolean overButton = menuTable.columnAtPoint(e.getPoint()) == ACTIONS_COL && menuTable.rowAtPoint(e.getPoint()) >= 0;
                menuTable.setCursor(Cursor.getPredefinedCursor(overButton ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }
        });
        p.add(Theme.scroll(menuTable), BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 4));
        actions.setOpaque(false);
        Theme.Btn add = new Theme.Btn("Add Item");
        add.addActionListener(e -> addItem());
        actions.add(add);
        p.add(actions, BorderLayout.SOUTH);
        return p;
    }

    /** Draws "Manage" and a trash-can button side by side inside the Actions cell. */
    private static class ActionButtonsRenderer implements TableCellRenderer {
        private final JPanel cell = new JPanel(new BorderLayout(CELL_GAP, 0));

        ActionButtonsRenderer() {
            Theme.Btn manage = Theme.Btn.outline("Manage");
            manage.setFont(Theme.font(Font.BOLD, 14));
            manage.setMargin(new Insets(3, 10, 3, 10));

            Theme.Btn trash = new Theme.Btn("");
            trash.setIcon(new TrashIcon(16, Color.WHITE));
            trash.setMargin(new Insets(3, 6, 3, 6));
            trash.setPreferredSize(new Dimension(TRASH_BTN_W, 28));

            cell.add(manage, BorderLayout.CENTER);
            cell.add(trash, BorderLayout.EAST);
            cell.setBorder(new EmptyBorder(5, CELL_PAD, 5, CELL_PAD));
            cell.setOpaque(true);
            cell.setBackground(Theme.CREAM);
        }

        @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc, int r, int c) {
            return cell;
        }
    }

    /** Font Awesome "trash" (solid) icon drawn as a vector shape. Font Awesome Free, CC BY 4.0 - https://fontawesome.com/license/free */
    private static class TrashIcon implements Icon {
        private static final Path2D.Double SHAPE = new Path2D.Double();
        static {
            Path2D.Double p = SHAPE;
            p.moveTo(135.2, 17.7);
            p.lineTo(128, 32);
            p.lineTo(32, 32);
            p.curveTo(14.3, 32, 0, 46.3, 0, 64);
            p.curveTo(0, 81.7, 14.3, 96, 32, 96);
            p.lineTo(416, 96);
            p.curveTo(433.7, 96, 448, 81.7, 448, 64);
            p.curveTo(448, 46.3, 433.7, 32, 416, 32);
            p.lineTo(320, 32);
            p.lineTo(312.8, 17.7);
            p.curveTo(307.4, 6.8, 296.3, 0, 284.2, 0);
            p.lineTo(163.8, 0);
            p.curveTo(151.7, 0, 140.6, 6.8, 135.2, 17.7);
            p.closePath();
            p.moveTo(416, 128);
            p.lineTo(32, 128);
            p.lineTo(53.2, 467);
            p.curveTo(54.8, 492.3, 75.8, 512, 101.1, 512);
            p.lineTo(346.9, 512);
            p.curveTo(372.2, 512, 393.2, 492.3, 394.8, 467);
            p.lineTo(416, 128);
            p.closePath();
        }

        private final int size;     // icon height in pixels (the SVG is 448 x 512)
        private final Color color;

        TrashIcon(int size, Color color) { this.size = size; this.color = color; }

        @Override public int getIconWidth() { return Math.round(size * 448f / 512f); }
        @Override public int getIconHeight() { return size; }

        @Override public void paintIcon(Component c, Graphics g0, int x, int y) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.translate(x, y);
            g.scale(size / 512.0, size / 512.0);
            g.setColor(color);
            g.fill(SHAPE);
            g.dispose();
        }
    }

    private void deleteItem(MenuItem m) {
        if (!Theme.confirm(this, "Delete item", "Delete <b>" + m.getName() + "</b> from the menu? This can't be undone.", "Delete", "Cancel")) return;
        admin.deleteItem(m);
        refreshMenu();
    }

    private void refreshMenu() {
        menuRows = DataStore.get().getMenu();
        menuModel.setRowCount(0);
        for (MenuItem m : menuRows) {
            menuModel.addRow(new Object[]{m.getItemId(), m.getName(), m.getCategory(), Theme.peso(m.getPrice()),
                    m.isAvailable() ? "Available" : "Unavailable", "Manage"});
        }
    }

    /** Popup for one menu item: edit its price, or flip its availability with a single toggle button. */
    private void openManageDialog(MenuItem m) {
        JDialog d = Theme.baseDialog(this, "Manage item");

        JTextField price = Theme.field(10);
        price.setText(m.getPrice() == Math.rint(m.getPrice()) ? String.valueOf((int) m.getPrice()) : String.valueOf(m.getPrice()));
        Theme.Btn savePrice = Theme.Btn.outline("Save Price");
        Runnable doSave = () -> {
            try {
                double v = Double.parseDouble(price.getText().trim());
                if (v <= 0) throw new NumberFormatException();
                admin.updatePrice(m, v);
                d.dispose();
                refreshMenu();
            } catch (NumberFormatException ex) {
                Theme.info(d, "Invalid price", "Please enter a price greater than zero, for example 120.");
            }
        };
        savePrice.addActionListener(e -> doSave.run());
        price.addActionListener(e -> doSave.run());

        // one button: the label always says what the click will do
        boolean available = m.isAvailable();
        Theme.Btn toggle = available ? Theme.Btn.outline("Mark Unavailable") : new Theme.Btn("Mark Available");
        toggle.addActionListener(e -> {
            admin.updateAvailability(m, !m.isAvailable());
            d.dispose();
            refreshMenu();
        });

        Theme.Btn close = Theme.Btn.outline("Close");
        close.addActionListener(e -> d.dispose());

        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Theme.CREAM);
        p.setBorder(new CompoundBorder(new LineBorder(Theme.PRIMARY, 3), new EmptyBorder(22, 28, 20, 28)));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0; c.gridwidth = 2; c.fill = GridBagConstraints.HORIZONTAL; c.insets = new Insets(4, 0, 4, 0);
        p.add(Theme.label("Manage item", Font.BOLD, 22, Theme.PRIMARY), c);
        p.add(Theme.label(m.getName(), Font.BOLD, 18, Theme.ESPRESSO), c);
        p.add(Theme.label(m.getCategory() + "  \u2022  " + (available ? "Available" : "Unavailable"), Font.PLAIN, 15, Theme.MOCHA), c);

        c.insets = new Insets(14, 0, 4, 0);
        p.add(Theme.label("Price (\u20B1)", Font.BOLD, 15, Theme.ESPRESSO), c);
        c.insets = new Insets(4, 0, 4, 0);
        c.gridwidth = 1; c.weightx = 1;
        p.add(price, c);
        c.gridx = 1; c.weightx = 0; c.insets = new Insets(4, 10, 4, 0);
        p.add(savePrice, c);

        c.gridx = 0; c.gridwidth = 2; c.insets = new Insets(14, 0, 4, 0);
        p.add(Theme.label("Availability", Font.BOLD, 15, Theme.ESPRESSO), c);
        c.insets = new Insets(4, 0, 4, 0);
        p.add(toggle, c);

        JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        b.setOpaque(false);
        b.add(close);
        c.insets = new Insets(18, 0, 0, 0);
        p.add(b, c);

        d.setUndecorated(true);
        d.setContentPane(p);
        d.pack();
        d.setLocationRelativeTo(this);
        d.setVisible(true);
    }

    private void addItem() {
        JDialog d = Theme.baseDialog(this, "Add menu item");
        JTextField name = Theme.field(20);
        JTextField price = Theme.field(20);
        JComboBox<String> cat = new JComboBox<>(DataStore.CATEGORIES);
        cat.setFont(Theme.font(Font.PLAIN, 16));
        JTextField img = Theme.field(20);
        img.setEditable(false);
        Theme.Btn browse = Theme.Btn.outline("Browse");
        browse.setMargin(new Insets(6, 14, 6, 14));
        browse.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Images", "png", "jpg", "jpeg"));
            if (fc.showOpenDialog(d) == JFileChooser.APPROVE_OPTION) img.setText(fc.getSelectedFile().getAbsolutePath());
        });

        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Theme.CREAM);
        p.setBorder(new CompoundBorder(new LineBorder(Theme.PRIMARY, 3), new EmptyBorder(22, 28, 20, 28)));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0; c.gridwidth = 2; c.fill = GridBagConstraints.HORIZONTAL; c.insets = new Insets(4, 0, 4, 0);
        p.add(Theme.label("Add menu item", Font.BOLD, 22, Theme.PRIMARY), c);
        p.add(Theme.label("Item name", Font.BOLD, 15, Theme.ESPRESSO), c);
        p.add(name, c);
        p.add(Theme.label("Category", Font.BOLD, 15, Theme.ESPRESSO), c);
        p.add(cat, c);
        p.add(Theme.label("Price (\u20B1)", Font.BOLD, 15, Theme.ESPRESSO), c);
        p.add(price, c);
        p.add(Theme.label("Image (optional)", Font.BOLD, 15, Theme.ESPRESSO), c);
        c.gridwidth = 1; c.weightx = 1;
        p.add(img, c);
        c.gridx = 1; c.weightx = 0;
        p.add(browse, c);

        Theme.Btn cancel = Theme.Btn.outline("Cancel");
        cancel.addActionListener(e -> d.dispose());
        Theme.Btn save = new Theme.Btn("Add Item");
        save.addActionListener(e -> {
            String n = name.getText().trim();
            if (n.isEmpty()) { Theme.info(d, "Missing name", "Please enter the item name."); return; }
            if (DataStore.get().findByName(n) != null) { Theme.info(d, "Already on the menu", "An item with that name already exists."); return; }
            double v;
            try { v = Double.parseDouble(price.getText().trim()); if (v <= 0) throw new NumberFormatException(); }
            catch (NumberFormatException ex) { Theme.info(d, "Invalid price", "Please enter a price greater than zero."); return; }
            String image = img.getText().trim();
            admin.manageMenu(n, (String) cat.getSelectedItem(), v, image.isEmpty() || !new File(image).exists() ? null : image);
            d.dispose();
            refreshMenu();
        });
        JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        b.setOpaque(false);
        b.add(cancel);
        b.add(save);
        c.gridx = 0; c.gridwidth = 2; c.insets = new Insets(16, 0, 0, 0);
        p.add(b, c);

        d.setUndecorated(true);
        d.setContentPane(p);
        d.pack();
        d.setLocationRelativeTo(this);
        d.setVisible(true);
    }

    // --------------------------------------------------------------- sales
    private JPanel salesPanel() {
        JPanel p = new JPanel(new BorderLayout(0, 14));
        p.setOpaque(false);

        JPanel stats = new JPanel(new GridLayout(1, 3, 16, 0));
        stats.setOpaque(false);
        stats.add(statCard("Date", dateLbl));
        stats.add(statCard("Total orders (paid)", ordersLbl));
        stats.add(statCard("Total sales", salesLbl));
        p.add(stats, BorderLayout.NORTH);

        Theme.styleTable(salesTable);
        salesTable.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        // click an order to open its receipt
        salesTable.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int r = salesTable.rowAtPoint(e.getPoint());
                if (r >= 0 && r < salesRows.size()) {
                    new ReceiptViewDialog(AdminFrame.this, salesRows.get(r)).setVisible(true);
                }
            }
        });
        p.add(Theme.scroll(salesTable), BorderLayout.CENTER);
        p.add(Theme.label("Only orders with confirmed payment are counted. Click an order to see its receipt.",
                Font.ITALIC, 14, Theme.MOCHA), BorderLayout.SOUTH);
        return p;
    }

    private JPanel statCard(String title, JLabel value) {
        JPanel c = new JPanel(new GridLayout(2, 1, 0, 4));
        c.setBackground(Theme.CREAM);
        c.setBorder(new CompoundBorder(new LineBorder(Theme.LATTE, 2, true), new EmptyBorder(14, 18, 14, 18)));
        c.add(Theme.label(title, Font.PLAIN, 15, Theme.MOCHA));
        c.add(value);
        return c;
    }

    private void refreshSales() {
        DailySalesSummary s = admin.viewDailySales();
        dateLbl.setText(s.getDate().format(DateTimeFormatter.ofPattern("MMM dd, yyyy")));
        ordersLbl.setText(String.valueOf(s.getTotalOrders()));
        salesLbl.setText(Theme.peso(s.getTotalSales()));
        salesRows = new ArrayList<>(s.getCountedOrders());
        salesModel.setRowCount(0);
        DateTimeFormatter tf = DateTimeFormatter.ofPattern("hh:mm a");
        for (Order o : salesRows) {
            salesModel.addRow(new Object[]{o.numberText(), o.getOrderDate().format(tf), o.itemsSummary(),
                    o.getPayment().getMethod(), Theme.peso(o.getTotalAmount())});
        }
    }
}