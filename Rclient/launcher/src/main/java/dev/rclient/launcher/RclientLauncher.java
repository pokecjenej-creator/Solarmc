package dev.rclient.launcher;

import dev.rclient.launcher.Installer.Kind;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicComboBoxUI;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Rclient desktop app: launch Rclient, clean Fabric or clean Vanilla. Yellow to black. */
public class RclientLauncher extends JFrame {
    static final Color YELLOW = new Color(0xFFC400);
    static final Color YELLOW_LIGHT = new Color(0xFFE066);
    static final Color BG = new Color(0x0B0B0B);
    static final Color SIDEBAR = new Color(0x111111);
    static final Color CARD = new Color(0x161616);
    static final Color CARD_HOVER = new Color(0x1F1F1F);
    static final Color LINE = new Color(0x262626);
    static final Color TEXT = new Color(0xF2F2F2);
    static final Color DIM = new Color(0x8C8C8C);
    static final Color FABRIC = new Color(0xDBB98A);
    static final Color VANILLA = new Color(0x6FBF4A);
    static final String OWNER = "LilReaper6";
    static final String VERSION = "1.1.0";
    static final int W = 1080, H = 660;

    private final LauncherSettings settings = new LauncherSettings();
    private final Installer installer = new Installer(settings);
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private final JLabel status = label("Ready", 12, DIM);
    private final JProgressBar bar = new JProgressBar(0, 100);
    private final List<JButton> launchButtons = new ArrayList<>();
    private final List<NavButton> nav = new ArrayList<>();
    private final JComboBox<String> fabricVer = versionBox();
    private final JComboBox<String> vanillaVer = versionBox();
    private BufferedImage skin, logo;
    private Point drag;

    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        SwingUtilities.invokeLater(() -> new RclientLauncher().setVisible(true));
    }

    public RclientLauncher() {
        super("Rclient");
        skin = img("/skin.png");
        logo = img("/logo.png");
        if (logo != null) setIconImage(logo);
        setUndecorated(true);
        setSize(W, H);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setShape(new RoundRectangle2D.Double(0, 0, W, H, 20, 20));

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);
        root.add(sidebar(), BorderLayout.WEST);

        JPanel main = new JPanel(new BorderLayout());
        main.setOpaque(false);
        main.add(titleBar(), BorderLayout.NORTH);
        content.setOpaque(false);
        content.add(home(), "home");
        content.add(mods(), "mods");
        content.add(settingsPage(), "settings");
        main.add(content, BorderLayout.CENTER);
        main.add(statusBar(), BorderLayout.SOUTH);
        root.add(main, BorderLayout.CENTER);
        setContentPane(root);
        select("home");
        loadVersions();
    }

    // ================= chrome =================

    private JComponent sidebar() {
        JPanel s = new JPanel();
        s.setLayout(new BoxLayout(s, BoxLayout.Y_AXIS));
        s.setBackground(SIDEBAR);
        s.setBorder(new EmptyBorder(14, 12, 14, 12));
        s.setPreferredSize(new Dimension(72, 0));

        JLabel lg = new JLabel(logo == null ? null : new ImageIcon(logo.getScaledInstance(44, 44, Image.SCALE_SMOOTH)));
        lg.setAlignmentX(CENTER_ALIGNMENT);
        s.add(lg);
        s.add(Box.createVerticalStrut(26));
        for (String[] n : new String[][]{{"home", "⌂", "Home"}, {"mods", "▦", "Rclient mods"}, {"settings", "⚙", "Settings"}}) {
            NavButton b = new NavButton(n[0], n[1], n[2]);
            nav.add(b);
            s.add(b);
            s.add(Box.createVerticalStrut(8));
        }
        s.add(Box.createVerticalGlue());
        JLabel head = new JLabel(new ImageIcon(head(36)));
        head.setToolTipText(OWNER);
        head.setAlignmentX(CENTER_ALIGNMENT);
        s.add(head);
        return s;
    }

    private void select(String card) {
        cards.show(content, card);
        for (NavButton b : nav) { b.active = b.card.equals(card); b.repaint(); }
    }

    private JComponent titleBar() {
        JPanel t = new JPanel(new BorderLayout());
        t.setOpaque(false);
        t.setBorder(new EmptyBorder(10, 26, 4, 10));
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.setOpaque(false);
        JLabel name = label("Rclient", 15, TEXT);
        name.setFont(name.getFont().deriveFont(Font.BOLD));
        left.add(name);
        left.add(label("   v" + VERSION, 12, DIM));
        t.add(left, BorderLayout.WEST);
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        btns.setOpaque(false);
        btns.add(chromeButton("–", () -> setState(ICONIFIED), false));
        btns.add(chromeButton("×", () -> System.exit(0), true));
        t.add(btns, BorderLayout.EAST);
        MouseAdapter ma = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { drag = e.getPoint(); }
            @Override public void mouseDragged(MouseEvent e) {
                Point p = getLocation();
                setLocation(p.x + e.getX() - drag.x, p.y + e.getY() - drag.y);
            }
        };
        t.addMouseListener(ma);
        t.addMouseMotionListener(ma);
        return t;
    }

    private JComponent statusBar() {
        JPanel st = new JPanel(new BorderLayout(0, 6));
        st.setOpaque(false);
        st.setBorder(new EmptyBorder(6, 26, 14, 26));
        bar.setForeground(YELLOW);
        bar.setBackground(LINE);
        bar.setBorderPainted(false);
        bar.setPreferredSize(new Dimension(0, 4));
        st.add(status, BorderLayout.NORTH);
        st.add(bar, BorderLayout.SOUTH);
        return st;
    }

    // ================= pages =================

    private JComponent home() {
        JPanel p = new JPanel(new BorderLayout(0, 18));
        p.setOpaque(false);
        p.setBorder(new EmptyBorder(10, 26, 6, 26));
        p.add(new Hero(), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(0, 10));
        bottom.setOpaque(false);
        JLabel h = label("Launch", 16, TEXT);
        h.setFont(h.getFont().deriveFont(Font.BOLD));
        bottom.add(h, BorderLayout.NORTH);
        JPanel row = new JPanel(new GridLayout(1, 3, 14, 0));
        row.setOpaque(false);
        row.add(launchCard(Kind.RCLIENT, "Rclient", "Fabric " + Installer.RCLIENT_MC + " + Rclient", YELLOW, null));
        row.add(launchCard(Kind.FABRIC, "Fabric", "Clean Fabric, no mods", FABRIC, fabricVer));
        row.add(launchCard(Kind.VANILLA, "Vanilla", "Plain Minecraft", VANILLA, vanillaVer));
        bottom.add(row, BorderLayout.CENTER);
        p.add(bottom, BorderLayout.SOUTH);
        return p;
    }

    /** Big banner with the skin and the main Launch Rclient button. */
    private class Hero extends JPanel {
        Hero() {
            super(new BorderLayout());
            setOpaque(false);
            setBorder(new EmptyBorder(26, 30, 26, 30));
            JPanel left = new JPanel();
            left.setOpaque(false);
            left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
            left.add(pill("FEATURED"));
            left.add(Box.createVerticalStrut(10));
            JLabel t = label("Rclient", 50, YELLOW);
            t.setFont(t.getFont().deriveFont(Font.BOLD));
            left.add(t);
            left.add(label("PvP utils  •  Donut SMP utils  •  Light / block / sound base finder", 14, TEXT));
            left.add(Box.createVerticalStrut(6));
            left.add(label("Right Shift in game opens the menu", 12, DIM));
            left.add(Box.createVerticalGlue());
            left.add(Box.createVerticalStrut(18));
            JButton play = button("Launch Rclient", YELLOW, BG, 16);
            play.setPreferredSize(new Dimension(230, 50));
            play.setMaximumSize(new Dimension(230, 50));
            play.addActionListener(e -> launch(Kind.RCLIENT, Installer.RCLIENT_MC));
            launchButtons.add(play);
            left.add(play);
            add(left, BorderLayout.CENTER);
            add(new SkinView(), BorderLayout.EAST);
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Shape r = new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 22, 22);
            g2.setPaint(new GradientPaint(0, 0, new Color(0x3A2B00), getWidth(), getHeight(), new Color(0x0E0E0E)));
            g2.fill(r);
            g2.setPaint(new RadialGradientPaint(new Point(getWidth() - 160, getHeight() / 2), 260,
                    new float[]{0f, 1f}, new Color[]{new Color(255, 196, 0, 70), new Color(0, 0, 0, 0)}));
            g2.fill(r);
            g2.setColor(new Color(255, 196, 0, 60));
            g2.draw(new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() - 1, 22, 22));
            g2.dispose();
        }
    }

    private JComponent launchCard(Kind kind, String title, String sub, Color accent, JComboBox<String> ver) {
        JPanel c = new JPanel(new BorderLayout(12, 10)) {
            boolean hover;
            {
                addMouseListener(new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                    @Override public void mouseExited(MouseEvent e) { hover = contains(e.getPoint()); repaint(); }
                });
            }
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(hover ? CARD_HOVER : CARD);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 18, 18);
                g2.setColor(hover ? accent : LINE);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
                g2.dispose();
            }
        };
        c.setOpaque(false);
        c.setBorder(new EmptyBorder(14, 14, 14, 14));

        JComponent badge = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (kind == Kind.RCLIENT && logo != null) {
                    g2.drawImage(logo, 0, 0, 44, 44, null);
                } else {
                    g2.setColor(accent);
                    g2.fillRoundRect(0, 0, 44, 44, 12, 12);
                    g2.setColor(BG);
                    g2.setFont(new Font("Segoe UI", Font.BOLD, 22));
                    String l = title.substring(0, 1);
                    FontMetrics fm = g2.getFontMetrics();
                    g2.drawString(l, 22 - fm.stringWidth(l) / 2, 22 + fm.getAscent() / 2 - 3);
                }
                g2.dispose();
            }
        };
        badge.setPreferredSize(new Dimension(44, 44));
        c.add(badge, BorderLayout.WEST);

        JPanel txt = new JPanel(new GridLayout(2, 1));
        txt.setOpaque(false);
        JLabel t = label(title, 15, TEXT);
        t.setFont(t.getFont().deriveFont(Font.BOLD));
        txt.add(t);
        txt.add(label(sub, 12, DIM));
        c.add(txt, BorderLayout.CENTER);

        JPanel south = new JPanel(new BorderLayout(8, 0));
        south.setOpaque(false);
        if (ver != null) south.add(ver, BorderLayout.CENTER);
        else south.add(label("Version " + Installer.RCLIENT_MC, 12, DIM), BorderLayout.CENTER);
        JButton go = button("Launch", kind == Kind.RCLIENT ? YELLOW : LINE, kind == Kind.RCLIENT ? BG : TEXT, 13);
        go.setPreferredSize(new Dimension(96, 32));
        go.addActionListener(e -> launch(kind, ver == null ? Installer.RCLIENT_MC : (String) ver.getSelectedItem()));
        launchButtons.add(go);
        south.add(go, BorderLayout.EAST);
        c.add(south, BorderLayout.SOUTH);
        return c;
    }

    private JComponent mods() {
        JPanel p = page("Rclient mods", "Mods loaded with the Rclient profile: " + installer.rclientMods());
        DefaultListModel<String> model = new DefaultListModel<>();
        JList<String> list = new JList<>(model);
        list.setBackground(CARD);
        list.setForeground(TEXT);
        list.setSelectionBackground(YELLOW);
        list.setSelectionForeground(BG);
        list.setFixedCellHeight(32);
        list.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        list.setBorder(new EmptyBorder(6, 10, 6, 10));
        Runnable refresh = () -> {
            model.clear();
            try (Stream<Path> s = Files.list(installer.rclientMods())) {
                s.map(x -> x.getFileName().toString()).filter(n -> n.endsWith(".jar") || n.endsWith(".disabled")).sorted().forEach(model::addElement);
            } catch (Exception e) {
                model.addElement("Launch Rclient once to create the mods folder");
            }
        };
        refresh.run();
        JScrollPane sp = new JScrollPane(list);
        sp.setBorder(BorderFactory.createLineBorder(LINE));
        p.add(sp, BorderLayout.CENTER);

        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        row.setOpaque(false);
        JButton toggle = button("Enable / Disable", LINE, TEXT, 13);
        toggle.addActionListener(e -> {
            String n = list.getSelectedValue();
            if (n == null || n.startsWith("rclient")) return;
            String nn = n.endsWith(".disabled") ? n.substring(0, n.length() - 9) : n + ".disabled";
            try { Files.move(installer.rclientMods().resolve(n), installer.rclientMods().resolve(nn)); } catch (Exception ex) { error(ex); }
            refresh.run();
        });
        JButton open = button("Open folder", LINE, TEXT, 13);
        open.addActionListener(e -> {
            try { Files.createDirectories(installer.rclientMods()); Desktop.getDesktop().open(installer.rclientMods().toFile()); } catch (Exception ex) { error(ex); }
        });
        JButton re = button("Refresh", LINE, TEXT, 13);
        re.addActionListener(e -> refresh.run());
        row.add(toggle); row.add(open); row.add(re);
        p.add(row, BorderLayout.SOUTH);
        return p;
    }

    private JComponent settingsPage() {
        JPanel p = page("Settings", "Applies to all three profiles");
        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

        JLabel ramL = label("Memory: " + settings.ramGb() + " GB", 14, TEXT);
        JSlider ram = new JSlider(2, 16, settings.ramGb());
        ram.setOpaque(false);
        ram.setAlignmentX(LEFT_ALIGNMENT);
        ram.setMaximumSize(new Dimension(420, 40));
        ram.addChangeListener(e -> { settings.ramGb(ram.getValue()); ramL.setText("Memory: " + ram.getValue() + " GB"); });
        form.add(ramL); form.add(ram);
        form.add(Box.createVerticalStrut(18));

        JLabel dirL = label("Minecraft folder: " + settings.minecraftDir(), 14, TEXT);
        JButton dir = button("Change...", LINE, TEXT, 13);
        dir.addActionListener(e -> {
            JFileChooser fc = new JFileChooser(settings.minecraftDir().toFile());
            fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                File f = fc.getSelectedFile();
                settings.minecraftDir(f.toPath());
                dirL.setText("Minecraft folder: " + f);
            }
        });
        form.add(dirL); form.add(Box.createVerticalStrut(8)); form.add(dir);
        form.add(Box.createVerticalStrut(22));
        form.add(label("Rclient   →  " + installer.rclientDir(), 12, DIM));
        form.add(label("Fabric    →  " + settings.minecraftDir() + File.separator + "rclient-fabric-<version>  (empty mods folder)", 12, DIM));
        form.add(label("Vanilla   →  your normal .minecraft folder (worlds and settings stay)", 12, DIM));
        form.add(Box.createVerticalStrut(10));
        form.add(label("Sign-in is done by the official Minecraft Launcher (Microsoft account).", 12, DIM));
        p.add(form, BorderLayout.CENTER);
        return p;
    }

    // ================= actions =================

    private void loadVersions() {
        new SwingWorker<List<String>, Void>() {
            @Override protected List<String> doInBackground() throws Exception { return installer.releases(); }
            @Override protected void done() {
                try {
                    List<String> v = get();
                    for (JComboBox<String> box : List.of(fabricVer, vanillaVer)) {
                        box.removeAllItems();
                        v.forEach(box::addItem);
                        box.setSelectedItem(Installer.RCLIENT_MC);
                    }
                } catch (Exception e) {
                    status.setText("Offline - version list unavailable, using " + Installer.RCLIENT_MC);
                }
            }
        }.execute();
    }

    private void launch(Kind kind, String mc) {
        if (mc == null) mc = Installer.RCLIENT_MC;
        String name = switch (kind) { case RCLIENT -> "Rclient"; case FABRIC -> "Fabric " + mc + " (clean)"; case VANILLA -> "Vanilla " + mc; };
        String version = mc;
        launchButtons.forEach(b -> b.setEnabled(false));
        new SwingWorker<Boolean, Object[]>() {
            @Override protected Boolean doInBackground() throws Exception {
                installer.prepare(kind, version, (f, msg) -> publish(new Object[]{f, msg}));
                publish(new Object[]{1.0, "Opening Minecraft Launcher with \"" + name + "\" selected - press Play there"});
                return installer.openOfficialLauncher();
            }
            @Override protected void process(List<Object[]> chunks) {
                Object[] last = chunks.get(chunks.size() - 1);
                bar.setValue((int) ((Double) last[0] * 100));
                status.setText((String) last[1]);
            }
            @Override protected void done() {
                launchButtons.forEach(b -> b.setEnabled(true));
                try {
                    if (!get()) status.setText("Profile \"" + name + "\" is ready - open the Minecraft Launcher and press Play.");
                } catch (Exception ex) {
                    status.setText("Failed to prepare " + name);
                    error(ex.getCause() == null ? ex : ex.getCause());
                }
            }
        }.execute();
    }

    private void error(Throwable t) {
        JOptionPane.showMessageDialog(this, t.getMessage(), "Rclient", JOptionPane.ERROR_MESSAGE);
    }

    // ================= widgets =================

    private JPanel page(String title, String sub) {
        JPanel p = new JPanel(new BorderLayout(0, 16));
        p.setOpaque(false);
        p.setBorder(new EmptyBorder(14, 26, 6, 26));
        JPanel h = new JPanel(new GridLayout(2, 1));
        h.setOpaque(false);
        JLabel t = label(title, 26, YELLOW);
        t.setFont(t.getFont().deriveFont(Font.BOLD));
        h.add(t);
        h.add(label(sub, 12, DIM));
        p.add(h, BorderLayout.NORTH);
        return p;
    }

    private class NavButton extends JComponent {
        final String card, glyph;
        boolean active, hover;

        NavButton(String card, String glyph, String tip) {
            this.card = card; this.glyph = glyph;
            setToolTipText(tip);
            Dimension d = new Dimension(48, 44);
            setPreferredSize(d); setMaximumSize(d); setMinimumSize(d);
            setAlignmentX(CENTER_ALIGNMENT);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) { select(card); }
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
            });
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (active || hover) {
                g2.setColor(active ? new Color(255, 196, 0, 40) : CARD_HOVER);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            }
            if (active) { g2.setColor(YELLOW); g2.fillRoundRect(0, 10, 3, getHeight() - 20, 3, 3); }
            g2.setFont(new Font("Segoe UI Symbol", Font.PLAIN, 20));
            g2.setColor(active ? YELLOW : hover ? TEXT : DIM);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(glyph, (getWidth() - fm.stringWidth(glyph)) / 2, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
            g2.dispose();
        }
    }

    private static JComponent pill(String text) {
        JLabel l = new JLabel(text) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(255, 196, 0, 45));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
                g2.dispose();
                super.paintComponent(g);
            }
        };
        l.setFont(new Font("Segoe UI", Font.BOLD, 11));
        l.setForeground(YELLOW);
        l.setBorder(new EmptyBorder(3, 10, 3, 10));
        l.setAlignmentX(LEFT_ALIGNMENT);
        return l;
    }

    private static JComboBox<String> versionBox() {
        JComboBox<String> b = new JComboBox<>(new String[]{Installer.RCLIENT_MC});
        b.setMaximumRowCount(14);
        b.setBackground(LINE);
        b.setForeground(TEXT);
        b.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        b.setBorder(BorderFactory.createEmptyBorder());
        b.setUI(new BasicComboBoxUI() {
            @Override protected JButton createArrowButton() {
                JButton a = new JButton("▾");
                a.setBorder(new EmptyBorder(0, 6, 0, 6));
                a.setBackground(LINE);
                a.setForeground(DIM);
                a.setFocusPainted(false);
                return a;
            }
        });
        return b;
    }

    private static JButton button(String text, Color bg, Color fg, int size) {
        JButton b = new JButton(text) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color c = bg;
                if (getModel().isRollover()) c = bg == YELLOW ? YELLOW_LIGHT : bg.brighter();
                if (!isEnabled()) c = c.darker().darker();
                g2.setColor(c);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        b.setForeground(fg);
        b.setFont(new Font("Segoe UI", Font.BOLD, size));
        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setOpaque(false);
        b.setBorder(new EmptyBorder(7, 16, 7, 16));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setAlignmentX(LEFT_ALIGNMENT);
        return b;
    }

    private JButton chromeButton(String text, Runnable r, boolean danger) {
        JButton b = button(text, BG, DIM, 13);
        if (danger) b.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) { b.setForeground(new Color(0xFF5252)); }
            @Override public void mouseExited(MouseEvent e) { b.setForeground(DIM); }
        });
        b.setBorder(new EmptyBorder(0, 0, 0, 0));
        b.setFont(new Font("Segoe UI", Font.PLAIN, 18));
        b.setPreferredSize(new Dimension(40, 28));
        b.addActionListener(e -> r.run());
        return b;
    }

    private static JLabel label(String text, int size, Color c) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("Segoe UI", Font.PLAIN, size));
        l.setForeground(c);
        l.setAlignmentX(LEFT_ALIGNMENT);
        return l;
    }

    private static BufferedImage img(String path) {
        try (InputStream in = RclientLauncher.class.getResourceAsStream(path)) {
            return in == null ? null : ImageIO.read(in);
        } catch (Exception e) { return null; }
    }

    private Image head(int size) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        if (skin == null) return out;
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(skin, 0, 0, size, size, 8, 8, 16, 16, null);
        g.drawImage(skin, 0, 0, size, size, 40, 8, 48, 16, null);
        g.dispose();
        return out;
    }

    /** Flat front render of the LilReaper6 skin. */
    private class SkinView extends JComponent {
        SkinView() { setPreferredSize(new Dimension(200, 260)); }

        @Override protected void paintComponent(Graphics g) {
            if (skin == null) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            int s = Math.max(4, Math.min(getWidth() / 16, getHeight() / 32));
            int w = 16 * s, h = 32 * s;
            int ox = (getWidth() - w) / 2, oy = (getHeight() - h) / 2;
            part(g2, 8, 8, 8, 8, ox + 4 * s, oy, s);
            part(g2, 20, 20, 8, 12, ox + 4 * s, oy + 8 * s, s);
            part(g2, 44, 20, 4, 12, ox, oy + 8 * s, s);
            part(g2, 36, 52, 4, 12, ox + 12 * s, oy + 8 * s, s);
            part(g2, 4, 20, 4, 12, ox + 4 * s, oy + 20 * s, s);
            part(g2, 20, 52, 4, 12, ox + 8 * s, oy + 20 * s, s);
            part(g2, 40, 8, 8, 8, ox + 4 * s, oy, s);
            part(g2, 20, 36, 8, 12, ox + 4 * s, oy + 8 * s, s);
            part(g2, 44, 36, 4, 12, ox, oy + 8 * s, s);
            part(g2, 52, 52, 4, 12, ox + 12 * s, oy + 8 * s, s);
            part(g2, 4, 36, 4, 12, ox + 4 * s, oy + 20 * s, s);
            part(g2, 4, 52, 4, 12, ox + 8 * s, oy + 20 * s, s);
            g2.dispose();
        }

        private void part(Graphics2D g, int u, int v, int pw, int ph, int x, int y, int s) {
            g.drawImage(skin, x, y, x + pw * s, y + ph * s, u, v, u + pw, v + ph, null);
        }
    }
}
