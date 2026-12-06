import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;

/** Small popup for items that come in flavors (French Fries): pick one flavor, then add it to the cart. */
public final class FlavorDialog {
    private FlavorDialog() {}

    /** Shows the flavor chooser. Returns the chosen flavor, or null if the customer cancelled. */
    public static String choose(Component parent, MenuItem item) {
        JDialog d = Theme.baseDialog(parent, "Choose a flavor");
        String[] picked = {null};
        boolean[] added = {false};

        Theme.Btn add = new Theme.Btn("Add to Cart");
        add.setEnabled(false);          // can't add until a flavor is chosen
        Theme.Btn cancel = Theme.Btn.outline("Cancel");
        cancel.addActionListener(e -> d.dispose());
        add.addActionListener(e -> { added[0] = true; d.dispose(); });

        JPanel chips = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        chips.setOpaque(false);
        ButtonGroup g = new ButtonGroup();
        for (String f : Customization.FLAVORS) {
            Theme.Chip chip = new Theme.Chip(f);
            chip.setFont(Theme.font(Font.BOLD, 17));
            chip.addActionListener(e -> { picked[0] = f; add.setEnabled(true); });
            g.add(chip);
            chips.add(chip);
        }

        JPanel head = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 0));
        head.setOpaque(false);
        head.add(new JLabel(Theme.icon(item.getImageFile(), 80)));
        JPanel t = new JPanel(new GridLayout(2, 1));
        t.setOpaque(false);
        t.add(Theme.label(item.getName(), Font.BOLD, 24, Theme.PRIMARY));
        t.add(Theme.label(Theme.peso(item.getPrice()), Font.PLAIN, 16, Theme.MOCHA));
        head.add(t);

        JPanel mid = new JPanel(new BorderLayout(0, 6));
        mid.setOpaque(false);
        mid.add(Theme.label("Choose a flavor", Font.BOLD, 16, Theme.ESPRESSO), BorderLayout.NORTH);
        mid.add(chips, BorderLayout.CENTER);

        JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        b.setOpaque(false);
        b.add(cancel);
        b.add(add);

        JPanel p = new JPanel(new BorderLayout(0, 16));
        p.setBackground(Theme.CREAM);
        p.setBorder(new CompoundBorder(new LineBorder(Theme.PRIMARY, 3), new EmptyBorder(22, 28, 20, 28)));
        p.add(head, BorderLayout.NORTH);
        p.add(mid, BorderLayout.CENTER);
        p.add(b, BorderLayout.SOUTH);

        d.setUndecorated(true);
        d.setContentPane(p);
        d.pack();
        d.setLocationRelativeTo(parent);
        d.setVisible(true);
        return added[0] ? picked[0] : null;
    }
}