import javax.sound.sampled.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.plaf.FontUIResource;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicComboPopup;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicSpinnerUI;
import javax.swing.plaf.basic.ComboPopup;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DateFormatter;
import javax.swing.text.DefaultFormatterFactory;
import javax.swing.text.DocumentFilter;
import javax.swing.text.JTextComponent;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;

public class AplikasiPengingat extends JFrame {

    static final String FILE_DATA = "pengingat.txt";
    static final String FILE_PENGATURAN = "pengaturan.properties";
    static final String FOLDER_NADA = "nada";
    static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    static final DateTimeFormatter FMT_TGL = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final Locale ID = new Locale("id", "ID");

    // Pilihan ulangi (sesuai contoh di HP)
    static final String[] ULANG = { "Jangan ulangi", "Setiap menit", "Setiap jam",
            "Setiap hari", "Setiap minggu", "Setiap bulan", "Setiap tahun" };
    static final String[] URUT = { "Berdasarkan deadline", "Terbaru ditambahkan", "Abjad (A-Z)" };
    static final String[] OPSI_PERINGATAN = { "Nonaktif", "10 detik", "30 detik", "1 menit", "5 menit" };
    static final int[] DETIK_PERINGATAN = { 0, 10, 30, 60, 300 };
    static final String[] OPSI_SNOOZE = { "5 menit", "10 menit", "15 menit", "30 menit" };
    static final int[] MENIT_SNOOZE = { 5, 10, 15, 30 };
    static final String[] OPSI_FORMAT_JAM = { "24 jam", "12 jam" };
    static final String[] OPSI_TEMA = { "Terang (Light)", "Gelap (Dark)" };

    // ================== PALET ala Apple (Terang / Gelap) ==================
    static boolean modeGelap = false; // bawaan: Light Mode
    static Color BIRU = new Color(0x007AFF);
    static Color HIJAU = new Color(0x34C759);
    static Color MERAH = new Color(0xFF3B30);
    static Color ORANYE = new Color(0xFF9500);
    static Color TEKS = new Color(0x1D1D1F); // label utama
    static Color TEKS2 = new Color(0x6E6E73); // label sekunder
    static Color TEKS3 = new Color(0x8E8E93); // label tersier / placeholder
    static Color GARIS = new Color(60, 60, 67, 38);
    static Color CHIP = new Color(118, 118, 128, 34);

    static void terapkanPalet(boolean gelap) {
        modeGelap = gelap;
        if (gelap) {
            BIRU = new Color(0x0A84FF);
            HIJAU = new Color(0x30D158);
            MERAH = new Color(0xFF453A);
            ORANYE = new Color(0xFF9F0A);
            TEKS = new Color(0xF5F5F7);
            TEKS2 = new Color(0xAEAEB2);
            TEKS3 = new Color(0x8E8E93);
            GARIS = new Color(255, 255, 255, 28);
            CHIP = new Color(118, 118, 128, 72);
        } else {
            BIRU = new Color(0x007AFF);
            HIJAU = new Color(0x34C759);
            MERAH = new Color(0xFF3B30);
            ORANYE = new Color(0xFF9500);
            TEKS = new Color(0x1D1D1F);
            TEKS2 = new Color(0x6E6E73);
            TEKS3 = new Color(0x8E8E93);
            GARIS = new Color(60, 60, 67, 38);
            CHIP = new Color(118, 118, 128, 34);
        }
    }

    // Warna cepat untuk pengelompokan kegiatan (versi pastel warna sistem Apple)
    static final Color[] PRESET = {
            new Color(0xFF6B6B), new Color(0xFFB340), new Color(0xFFD65A),
            new Color(0x5FD38D), new Color(0x4DA3FF), new Color(0xB58CF2) };

    // ===== PENGATURAN NADA =====
    // Nada dering pilihan user (null = pakai melodi bawaan di bawah).
    static String fileDering = null;
    static double trimAwal = 0.0; // fraksi mulai potongan audio [0..1]
    static double trimAkhir = 1.0; // fraksi akhir potongan audio [0..1]
    static volatile double posisiPutar = -1.0; // posisi playhead saat Tes Nada (<0 = diam)
    static volatile boolean sedangTesNada = false;
    // Melodi bawaan saat waktu habis. 0 = jeda.
    static final int[] MELODI_HZ = { 523, 587, 659, 698, 784, 0, 784, 659, 523 };
    static final int[] MELODI_MS = { 250, 250, 250, 250, 500, 150, 250, 250, 500 };
    // ===========================

    // ================== DATA KEGIATAN ==================
    static class Pengingat {
        boolean event; // false = Tugas, true = Event
        String kegiatan = "";
        String deskripsi = "";
        String tempat = ""; // hanya untuk Event
        LocalDateTime mulai;
        LocalDateTime selesai; // null = tidak berlangsung lama
        int ulangi; // indeks ULANG (0 = tidak diulang)
        LocalDate batasUlang; // null = diulang terus
        Color warna = PRESET[4];
        boolean notif = true; // false = "Jangan berikan notifikasi"
        boolean sudahBunyi;
        boolean warn10, warn5, dimatikan; // tidak disimpan ke file
        long urutanTambah; // urutan saat ditambahkan (untuk penyortiran)

        LocalDateTime akhir() {
            return selesai != null ? selesai : mulai;
        }

        static LocalDateTime geser(LocalDateTime t, int idx) {
            switch (idx) {
                case 1:
                    return t.plusMinutes(1);
                case 2:
                    return t.plusHours(1);
                case 3:
                    return t.plusDays(1);
                case 4:
                    return t.plusWeeks(1);
                case 5:
                    return t.plusMonths(1);
                case 6:
                    return t.plusYears(1);
                default:
                    return t;
            }
        }

        // Pindah ke kemunculan berikutnya. false jika tidak berulang / sudah melewati
        // batas.
        boolean majukan() {
            if (ulangi == 0)
                return false;
            LocalDateTime berikut = geser(mulai, ulangi);
            if (batasUlang != null && berikut.toLocalDate().isAfter(batasUlang))
                return false;
            Duration d = selesai != null ? Duration.between(mulai, selesai) : null;
            mulai = berikut;
            selesai = d != null ? berikut.plus(d) : null;
            sudahBunyi = false;
            warn10 = false;
            warn5 = false;
            dimatikan = false;
            return true;
        }

        // Lompat ke kemunculan yang belum berakhir, tanpa membunyikan alarm
        void kejarWaktu() {
            LocalDateTime now = LocalDateTime.now();
            while (!akhir().isAfter(now)) {
                if (!majukan())
                    return;
            }
            if (!mulai.isAfter(now))
                sudahBunyi = true; // sedang berlangsung
        }

        // 0 = akan datang, 1 = segera (<1 jam), 2 = berlangsung, 3 = waktunya tiba, 4 =
        // selesai
        int kodeStatus() {
            LocalDateTime now = LocalDateTime.now();
            if (now.isBefore(mulai))
                return Duration.between(now, mulai).toMinutes() < 60 ? 1 : 0;
            if (selesai != null)
                return now.isBefore(selesai) ? 2 : 4;
            return 3;
        }

        String labelStatus() {
            switch (kodeStatus()) {
                case 0:
                    return "Akan datang";
                case 1:
                    return "Segera";
                case 2:
                    return "Berlangsung";
                case 3:
                    return "Waktunya tiba";
                default:
                    return "Selesai";
            }
        }

        // Teks besar di kanan baris: hitung mundur / sisa waktu
        String waktuStatus() {
            LocalDateTime now = LocalDateTime.now();
            switch (kodeStatus()) {
                case 0:
                case 1:
                    return formatHitungMundur(Duration.between(now, mulai));
                case 2:
                    return "sisa " + formatHitungMundur(Duration.between(now, selesai));
                case 3:
                    return "Sekarang";
                default:
                    return "—";
            }
        }

        static String formatHitungMundur(Duration d) {
            if (d.isNegative() || d.isZero())
                return "00:00:00";
            long hari = d.toDays();
            long jam = d.toHours() % 24;
            long menit = d.toMinutes() % 60;
            long detik = d.getSeconds() % 60;
            String hms = String.format("%02d:%02d:%02d", jam, menit, detik);
            return hari > 0 ? hari + " hari " + hms : hms;
        }

        static String formatDurasi(Duration d) {
            long hari = d.toDays();
            long jam = d.toHours() % 24;
            long menit = d.toMinutes() % 60;
            StringBuilder sb = new StringBuilder();
            if (hari > 0)
                sb.append(hari).append(" hari ");
            if (jam > 0)
                sb.append(jam).append(" jam ");
            if (menit > 0)
                sb.append(menit).append(" menit");
            String s = sb.toString().trim();
            return s.isEmpty() ? "0 menit" : s;
        }

        static String h(String s) {
            return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }

        // Baris info kecil di bawah judul pada daftar
        String metaBaris() {
            StringBuilder info = new StringBuilder(event ? "Event" : "Tugas");
            if (event && !tempat.isEmpty())
                info.append(" · ").append(tempat);
            if (ulangi > 0)
                info.append(" · ").append(ULANG[ulangi]);
            if (!notif)
                info.append(" · senyap");
            return info.toString();
        }

        String waktuBaris() {
            return mulai.format(FMT) + (selesai != null ? "  →  " + selesai.format(FMT) : "");
        }
    }

    // ================== ALAT GAMBAR / GAYA ==================
    static final String FAMILY = pilihFont();

    static String pilihFont() {
        Set<String> ada = new HashSet<>(Arrays.asList(GraphicsEnvironment
                .getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        String[] kandidat = { "SF Pro Text", "SF Pro Display", ".AppleSystemUIFont", "Helvetica Neue",
                "Segoe UI Variable Text", "Segoe UI", "Inter", "Roboto", "Noto Sans", "Fira Sans",
                "DejaVu Sans" };
        for (String f : kandidat)
            if (ada.contains(f))
                return f;
        return Font.SANS_SERIF;
    }

    static Font f(int style, float size) {
        return new Font(FAMILY, style, Math.round(size)).deriveFont(style, size);
    }

    static Graphics2D hq(Graphics g) {
        Graphics2D d = (Graphics2D) g.create();
        d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        d.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return d;
    }

    static Color alfa(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, a)));
    }

    static RoundRectangle2D.Float rr(float x, float y, float w, float h, float r) {
        return new RoundRectangle2D.Float(x, y, w, h, Math.max(0, r) * 2, Math.max(0, r) * 2);
    }

    static JLabel lbl(String teks, int style, float size, Color warna) {
        JLabel l = new JLabel(teks);
        l.setFont(f(style, size));
        l.setForeground(warna);
        if (warna.equals(TEKS))
            l.putClientProperty("peranTeks", 1);
        else if (warna.equals(TEKS2))
            l.putClientProperty("peranTeks", 2);
        else if (warna.equals(TEKS3))
            l.putClientProperty("peranTeks", 3);
        return l;
    }

    static void perbaruiWarnaPohon(Component c) {
        if (c instanceof JLabel) {
            JLabel l = (JLabel) c;
            Object peran = l.getClientProperty("peranTeks");
            if (Integer.valueOf(1).equals(peran))
                l.setForeground(TEKS);
            else if (Integer.valueOf(2).equals(peran))
                l.setForeground(TEKS2);
            else if (Integer.valueOf(3).equals(peran))
                l.setForeground(TEKS3);
        } else if (c instanceof JTextComponent) {
            JTextComponent tc = (JTextComponent) c;
            Object peran = tc.getClientProperty("peranTeks");
            tc.setForeground(Integer.valueOf(3).equals(peran) ? TEKS3 : TEKS);
            tc.setCaretColor(BIRU);
            tc.setSelectionColor(alfa(BIRU, modeGelap ? 95 : 70));
            tc.setSelectedTextColor(TEKS);
            tc.setDisabledTextColor(TEKS3);
        } else if (c instanceof Pilihan) {
            c.setForeground(BIRU);
        }
        if (c instanceof Container) {
            for (Component anak : ((Container) c).getComponents()) {
                perbaruiWarnaPohon(anak);
            }
        }
        c.repaint();
    }

    static String potong(FontMetrics fm, String s, int maks) {
        if (fm.stringWidth(s) <= maks)
            return s;
        String e = "…";
        while (s.length() > 1 && fm.stringWidth(s + e) > maks)
            s = s.substring(0, s.length() - 1);
        return s + e;
    }

    // Angka dengan lebar tetap supaya hitung mundur tidak "bergetar"
    static void gambarTabular(Graphics2D g, String s, int kananX, int y) {
        FontMetrics fm = g.getFontMetrics();
        int dg = fm.charWidth('0');
        int total = 0;
        for (char c : s.toCharArray())
            total += Character.isDigit(c) ? dg : fm.charWidth(c);
        int x = kananX - total;
        for (char c : s.toCharArray()) {
            boolean angka = Character.isDigit(c);
            g.drawString(String.valueOf(c), angka ? x + (dg - fm.charWidth(c)) / 2 : x, y);
            x += angka ? dg : fm.charWidth(c);
        }
    }

    // Ikon aplikasi: jam bulat simpel translucent dengan jarum jam, menit, dan
    // detik
    static BufferedImage buatIkonJam(int ukuran) {
        BufferedImage im = new BufferedImage(ukuran, ukuran, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        float s = ukuran;
        float pad = Math.max(1f, s * 0.04f);
        float d = s - 2 * pad;
        float c = s / 2f;
        float r = d / 2f;

        // Latar bulat kaca translucent
        Ellipse2D.Float lingkaran = new Ellipse2D.Float(pad, pad, d, d);
        g.setPaint(new RadialGradientPaint(
                new Point2D.Float(c - r * 0.25f, c - r * 0.30f), r * 1.25f,
                new float[] { 0f, 0.72f, 1f },
                new Color[] {
                        new Color(255, 255, 255, 212),
                        new Color(224, 238, 255, 168),
                        new Color(185, 214, 255, 142)
                }));
        g.fill(lingkaran);

        // Kilau lembut di bagian atas (efek kaca)
        Shape klipLama = g.getClip();
        g.setClip(lingkaran);
        g.setPaint(new GradientPaint(c, pad, new Color(255, 255, 255, 120),
                c, c, new Color(255, 255, 255, 0)));
        g.fill(new Ellipse2D.Float(pad + d * 0.10f, pad - d * 0.14f, d * 0.80f, d * 0.62f));
        g.setClip(klipLama);

        // Cincin tepi tipis agar tetap terlihat jelas di taskbar terang maupun gelap
        float tepi = Math.max(1f, s * 0.045f);
        g.setStroke(new BasicStroke(tepi));
        g.setColor(new Color(0, 122, 255, 115));
        g.draw(new Ellipse2D.Float(pad + tepi * 0.5f, pad + tepi * 0.5f, d - tepi, d - tepi));
        g.setStroke(new BasicStroke(Math.max(0.8f, s * 0.025f)));
        g.setColor(new Color(255, 255, 255, 225));
        g.draw(new Ellipse2D.Float(pad + tepi * 1.1f, pad + tepi * 1.1f, d - tepi * 2.2f, d - tepi * 2.2f));

        // Posisi klasik 10:10:35 agar jarum jam, menit, dan detik terpisah jelas
        double sudJam = Math.toRadians(305.0 - 90.0);
        double sudMenit = Math.toRadians(60.0 - 90.0);
        double sudDetik = Math.toRadians(210.0 - 90.0);

        // Jarum jam (pendek & tegas)
        g.setColor(new Color(29, 29, 31, 235));
        g.setStroke(new BasicStroke(Math.max(1.5f, s * 0.078f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Float(c, c,
                (float) (c + Math.cos(sudJam) * r * 0.46),
                (float) (c + Math.sin(sudJam) * r * 0.46)));

        // Jarum menit (lebih panjang & sedang)
        g.setColor(new Color(29, 29, 31, 220));
        g.setStroke(new BasicStroke(Math.max(1.2f, s * 0.056f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Float(c, c,
                (float) (c + Math.cos(sudMenit) * r * 0.68),
                (float) (c + Math.sin(sudMenit) * r * 0.68)));

        // Jarum detik (ramping, aksen merah Apple + ekor pendek)
        g.setColor(MERAH);
        g.setStroke(new BasicStroke(Math.max(0.9f, s * 0.032f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Float(
                (float) (c - Math.cos(sudDetik) * r * 0.16),
                (float) (c - Math.sin(sudDetik) * r * 0.16),
                (float) (c + Math.cos(sudDetik) * r * 0.74),
                (float) (c + Math.sin(sudDetik) * r * 0.74)));

        // Titik poros tengah
        float pd = Math.max(2f, s * 0.11f);
        g.setColor(MERAH);
        g.fill(new Ellipse2D.Float(c - pd / 2f, c - pd / 2f, pd, pd));
        if (s >= 24) {
            float id = pd * 0.42f;
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Float(c - id / 2f, c - id / 2f, id, id));
        }
        g.dispose();
        return im;
    }

    static List<Image> daftarIkonAplikasi() {
        int[] ukuran = { 16, 20, 24, 32, 48, 64, 128, 256 };
        List<Image> list = new ArrayList<>(ukuran.length);
        for (int u : ukuran)
            list.add(buatIkonJam(u));
        return list;
    }

    static void bening(JScrollPane sp) {
        sp.setBorder(null);
        sp.setViewportBorder(null);
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
        sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        JScrollBar sb = sp.getVerticalScrollBar();
        sb.setUI(new BatangGulir());
        sb.setOpaque(false);
        sb.setPreferredSize(new Dimension(12, 0));
        sb.setUnitIncrement(18);
    }

    // ================== KOMPONEN GAYA APPLE ==================

    // Latar belakang: gradasi lembut + "blob" warna pastel (Terang / Gelap)
    static class Latar extends JPanel {
        private BufferedImage cache;
        private boolean cacheGelap;

        Latar(LayoutManager lm) {
            super(lm);
            setOpaque(true);
        }

        @Override
        protected void paintComponent(Graphics g) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0)
                return;
            if (cache == null || cacheGelap != modeGelap || cache.getWidth() != w || cache.getHeight() != h) {
                cache = bangun(w, h, modeGelap);
                cacheGelap = modeGelap;
            }
            g.drawImage(cache, 0, 0, null);
        }

        static BufferedImage bangun(int w, int h, boolean gelap) {
            BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = im.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            float r = Math.max(w, h);
            if (gelap) {
                g.setPaint(new GradientPaint(0, 0, new Color(0x0B1020), w, h, new Color(0x161224)));
                g.fillRect(0, 0, w, h);
                blob(g, w * 0.08f, h * 0.10f, r * 0.50f, new Color(0x1D4ED8), 85);
                blob(g, w * 0.93f, h * 0.06f, r * 0.42f, new Color(0x9D174D), 68);
                blob(g, w * 0.80f, h * 0.96f, r * 0.48f, new Color(0x0F766E), 65);
                blob(g, w * 0.20f, h * 1.00f, r * 0.42f, new Color(0x5B21B6), 72);
                blob(g, w * 0.58f, h * 0.42f, r * 0.30f, new Color(0xB45309), 34);
            } else {
                g.setPaint(new GradientPaint(0, 0, new Color(0xEAF1FF), w, h, new Color(0xFFF2F6)));
                g.fillRect(0, 0, w, h);
                blob(g, w * 0.08f, h * 0.10f, r * 0.50f, new Color(0xA9CCFF), 200);
                blob(g, w * 0.93f, h * 0.06f, r * 0.42f, new Color(0xFFC6DA), 175);
                blob(g, w * 0.80f, h * 0.96f, r * 0.48f, new Color(0xBFEAD3), 175);
                blob(g, w * 0.20f, h * 1.00f, r * 0.42f, new Color(0xD8C8FF), 170);
                blob(g, w * 0.58f, h * 0.42f, r * 0.30f, new Color(0xFFE2B8), 90);
            }
            g.dispose();
            return im;
        }

        static void blob(Graphics2D g, float cx, float cy, float rad, Color c, int a) {
            g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), rad,
                    new float[] { 0f, 1f }, new Color[] { alfa(c, a), alfa(c, 0) }));
            g.fill(new Rectangle2D.Float(cx - rad, cy - rad, rad * 2, rad * 2));
        }
    }

    // Panel kaca (glassmorphism): translusen + sorotan tepi + bayangan lembut
    static class Kaca extends JPanel {
        private final int radius, margin, terang;
        Color tint;
        Color tintGelap;
        boolean solid; // true = latar penuh (dialog tanpa transparansi)

        Kaca(LayoutManager lm, int radius, int margin, int pad, int terang) {
            super(lm);
            this.radius = radius;
            this.margin = margin;
            this.terang = terang;
            setOpaque(false);
            int m = margin + pad;
            setBorder(new EmptyBorder(m, m, m, m));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            int w = getWidth(), h = getHeight();
            float m = margin;
            Shape badan = rr(m, m, w - 2 * m, h - 2 * m, radius);
            if (margin > 0) {
                Graphics2D s = hq(g0);
                Area luar = new Area(new Rectangle(0, 0, w, h));
                luar.subtract(new Area(badan));
                s.clip(luar);
                for (int k = margin; k >= 1; k--) {
                    s.setColor(modeGelap ? new Color(0, 0, 0, 12) : new Color(30, 50, 100, 3));
                    s.fill(rr(m - k, m - k + 4, w - 2 * m + 2 * k, h - 2 * m + 2 * k, radius + k));
                }
                s.dispose();
            }
            Graphics2D g = hq(g0);
            if (solid) {
                g.setColor(modeGelap ? new Color(0x1C1C1E) : Color.WHITE);
                g.fill(badan);
            }
            if (modeGelap) {
                int aAtas = Math.max(0, Math.min(255, terang + 62));
                int aBawah = Math.max(0, Math.min(255, terang + 22));
                g.setPaint(new GradientPaint(0, m, new Color(34, 36, 46, aAtas),
                        0, h - m, new Color(24, 26, 34, aBawah)));
            } else {
                g.setPaint(new GradientPaint(0, m, new Color(255, 255, 255, Math.max(0, Math.min(255, terang + 30))),
                        0, h - m, new Color(255, 255, 255, Math.max(0, Math.min(255, terang - 35)))));
            }
            g.fill(badan);
            Color tAktif = modeGelap ? tintGelap : tint;
            if (tAktif != null) {
                g.setColor(tAktif);
                g.fill(badan);
            }
            g.setStroke(new BasicStroke(1f));
            g.setColor(modeGelap ? new Color(255, 255, 255, 34) : new Color(255, 255, 255, 210));
            g.draw(rr(m + .5f, m + .5f, w - 2 * m - 1, h - 2 * m - 1, radius - .5f));
            g.setColor(modeGelap ? new Color(0, 0, 0, 95) : new Color(60, 60, 67, 22));
            g.draw(rr(m - .5f, m - .5f, w - 2 * m + 1, h - 2 * m + 1, radius + .5f));
            g.dispose();
        }
    }

    // Kartu "grouped" ala iOS Settings: baris-baris dipisah garis tipis
    static class Kartu extends JPanel {
        Kartu() {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setOpaque(false);
            setAlignmentX(LEFT_ALIGNMENT);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = hq(g0);
            int w = getWidth(), h = getHeight();
            g.setColor(modeGelap ? new Color(44, 46, 56, 206) : new Color(255, 255, 255, 178));
            g.fill(rr(0, 0, w, h, 16));
            g.setColor(modeGelap ? new Color(255, 255, 255, 26) : new Color(255, 255, 255, 220));
            g.draw(rr(.5f, .5f, w - 1, h - 1, 15.5f));
            g.setColor(modeGelap ? new Color(0, 0, 0, 60) : new Color(60, 60, 67, 16));
            g.draw(rr(-.5f, -.5f, w + 1, h + 1, 16.5f));
            g.dispose();
        }

        @Override
        protected void paintChildren(Graphics g0) {
            super.paintChildren(g0);
            Graphics2D g = hq(g0);
            g.setColor(GARIS);
            Component[] cs = getComponents();
            int terakhir = -1;
            for (int i = 0; i < cs.length; i++)
                if (cs[i].isVisible())
                    terakhir = i;
            for (int i = 0; i < terakhir; i++) {
                if (!cs[i].isVisible())
                    continue;
                int y = cs[i].getY() + cs[i].getHeight() - 1;
                g.drawLine(14, y, getWidth() - 14, y);
            }
            g.dispose();
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }
    }

    // Satu baris di dalam Kartu
    static class Baris extends JPanel {
        Baris() {
            super(new BorderLayout(12, 0));
            setOpaque(false);
            setAlignmentX(LEFT_ALIGNMENT);
            setBorder(new EmptyBorder(6, 14, 6, 14));
        }

        static Baris label(String teks, JComponent kontrol) {
            return label(lbl(teks, Font.PLAIN, 15, TEKS), kontrol);
        }

        static Baris label(JLabel label, JComponent kontrol) {
            Baris b = new Baris();
            b.add(label, BorderLayout.WEST);
            JPanel bungkus = new JPanel(new GridBagLayout());
            bungkus.setOpaque(false);
            bungkus.add(kontrol);
            b.add(bungkus, BorderLayout.EAST);
            return b;
        }

        static Baris penuh(JComponent kontrol) {
            Baris b = new Baris();
            b.add(kontrol, BorderLayout.CENTER);
            return b;
        }

        @Override
        public Dimension getPreferredSize() {
            Dimension d = super.getPreferredSize();
            d.height = Math.max(d.height, 46);
            return d;
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }
    }

    // Tombol: UTAMA (terisi) atau TINT (latar warna tipis)
    static class Tombol extends JButton {
        enum Gaya {
            UTAMA, TINT
        }

        private final Gaya gaya;
        private Color warna;
        private final int radius, tinggi, padX;

        Tombol(String teks, Gaya gaya, Color warna, int tinggi, int radius, float ukuranFont) {
            this(teks, gaya, warna, tinggi, radius, ukuranFont, Math.round(tinggi * 0.45f));
        }

        Tombol(String teks, Gaya gaya, Color warna, int tinggi, int radius, float ukuranFont, int padX) {
            super(teks);
            this.gaya = gaya;
            this.warna = warna;
            this.tinggi = tinggi;
            this.radius = radius;
            this.padX = padX;
            setFont(f(Font.BOLD, ukuranFont));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setMargin(new Insets(0, 0, 0, 0));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        void setWarna(Color warna) {
            this.warna = warna;
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(getFontMetrics(getFont()).stringWidth(getText()) + 2 * padX, tinggi);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = hq(g0);
            ButtonModel m = getModel();
            boolean tekan = m.isArmed() && m.isPressed();
            boolean sorot = m.isRollover();
            int w = getWidth(), h = getHeight();
            if (!isEnabled())
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.4f));
            Color isi, fg;
            if (gaya == Gaya.UTAMA) {
                isi = tekan ? gelap(warna, 0.86f) : sorot ? terang(warna, 0.12f) : warna;
                fg = Color.WHITE;
            } else if (modeGelap) {
                isi = alfa(warna, tekan ? 96 : sorot ? 72 : 52);
                fg = terang(warna, 0.34f);
            } else {
                isi = alfa(warna, tekan ? 70 : sorot ? 50 : 32);
                fg = gelap(warna, 0.88f);
            }
            g.setColor(isi);
            g.fill(rr(0, 0, w, h, radius));
            g.setFont(getFont());
            g.setColor(fg);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(getText(), (w - fm.stringWidth(getText())) / 2,
                    (h - fm.getHeight()) / 2 + fm.getAscent());
            g.dispose();
        }

        static Color gelap(Color c, float k) {
            return new Color((int) (c.getRed() * k), (int) (c.getGreen() * k), (int) (c.getBlue() * k));
        }

        static Color terang(Color c, float t) {
            return new Color((int) (c.getRed() + (255 - c.getRed()) * t),
                    (int) (c.getGreen() + (255 - c.getGreen()) * t),
                    (int) (c.getBlue() + (255 - c.getBlue()) * t));
        }
    }

    // Saklar on/off ala iOS (tetap JCheckBox supaya logika lama tidak berubah)
    static class Saklar extends JCheckBox {
        private float pos = 0f;
        private final Timer anim;

        Saklar() {
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(52, 30));
            anim = new Timer(14, null);
            anim.addActionListener(e -> {
                float t = isSelected() ? 1f : 0f;
                pos += (t - pos) * 0.38f;
                if (Math.abs(t - pos) < 0.02f) {
                    pos = t;
                    anim.stop();
                }
                repaint();
            });
            addItemListener(e -> anim.start());
        }

        void setAwal(boolean aktif) {
            setSelected(aktif);
            anim.stop();
            pos = aktif ? 1f : 0f;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = hq(g0);
            if (!isEnabled())
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.45f));
            int tw = 46, th = 28;
            int x = (getWidth() - tw) / 2, y = (getHeight() - th) / 2;
            Color off = modeGelap ? new Color(0x3A3A3E) : new Color(0xE3E3E8);
            Color c = new Color(
                    (int) (off.getRed() + (HIJAU.getRed() - off.getRed()) * pos),
                    (int) (off.getGreen() + (HIJAU.getGreen() - off.getGreen()) * pos),
                    (int) (off.getBlue() + (HIJAU.getBlue() - off.getBlue()) * pos));
            g.setColor(c);
            g.fill(new RoundRectangle2D.Float(x, y, tw, th, th, th));
            float d = th - 4;
            float kx = x + 2 + pos * (tw - d - 4);
            g.setColor(new Color(0, 0, 0, 38));
            g.fill(new Ellipse2D.Float(kx, y + 3, d, d));
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Float(kx, y + 2, d, d));
            g.dispose();
        }
    }

    // Kontrol segmen "Tugas | Event"
    static class Segmen extends JRadioButton {
        Segmen(String teks, boolean pilih) {
            super(teks, pilih);
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = hq(g0);
            int w = getWidth(), h = getHeight();
            if (isSelected()) {
                g.setColor(new Color(0, 0, 0, modeGelap ? 60 : 26));
                g.fill(rr(0, 1.5f, w, h, 9));
                g.setColor(modeGelap ? new Color(0x48484E) : Color.WHITE);
                g.fill(rr(0, 0, w, h, 9));
            }
            g.setFont(f(isSelected() ? Font.BOLD : Font.PLAIN, 14));
            g.setColor(isSelected() ? TEKS : TEKS2);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(getText(), (w - fm.stringWidth(getText())) / 2,
                    (h - fm.getHeight()) / 2 + fm.getAscent());
            g.dispose();
        }
    }

    static class Kapsul extends JPanel {
        Kapsul() {
            super(new GridLayout(1, 2, 2, 0));
            setOpaque(false);
            setBorder(new EmptyBorder(2, 2, 2, 2));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = hq(g0);
            g.setColor(CHIP);
            g.fill(rr(0, 0, getWidth(), getHeight(), 11));
            g.dispose();
        }
    }

    // Kolom teks dengan placeholder
    static class Medan extends JTextField {
        private final String hint;

        Medan(String hint) {
            this.hint = hint;
            setOpaque(false);
            setBorder(new EmptyBorder(0, 0, 0, 0));
            setFont(f(Font.PLAIN, 15));
            setForeground(TEKS);
            setCaretColor(BIRU);
            setSelectionColor(alfa(BIRU, 70));
            setSelectedTextColor(TEKS);
            setDisabledTextColor(TEKS3);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = hq(g0);
            super.paintComponent(g);
            if (getText().isEmpty()) {
                g.setFont(getFont());
                g.setColor(TEKS3);
                FontMetrics fm = g.getFontMetrics();
                Insets in = getInsets();
                g.drawString(hint, in.left, (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
            }
            g.dispose();
        }
    }

    static class Catatan extends JTextArea {
        private final String hint;

        Catatan(String hint) {
            this.hint = hint;
            setOpaque(false);
            setLineWrap(true);
            setWrapStyleWord(true);
            setBorder(new EmptyBorder(2, 0, 2, 0));
            setFont(f(Font.PLAIN, 15));
            setForeground(TEKS);
            setCaretColor(BIRU);
            setSelectionColor(alfa(BIRU, 70));
            setSelectedTextColor(TEKS);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = hq(g0);
            super.paintComponent(g);
            if (getText().isEmpty()) {
                g.setFont(getFont());
                g.setColor(TEKS3);
                Insets in = getInsets();
                g.drawString(hint, in.left, in.top + g.getFontMetrics().getAscent());
            }
            g.dispose();
        }
    }

    // Tombol panah kecil untuk spinner & combo
    static class Chevron extends JButton {
        private final int arah; // -1 atas, 1 bawah, 0 keduanya

        Chevron(int arah, Dimension ukuran) {
            this.arah = arah;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setFocusable(false);
            setOpaque(false);
            setPreferredSize(ukuran);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = hq(g0);
            g.setColor(isEnabled() ? (arah == 0 ? BIRU : TEKS3) : alfa(TEKS3, 90));
            g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            if (arah == 0) {
                chev(g, cx, cy - 4f, -1);
                chev(g, cx, cy + 4f, 1);
            } else {
                chev(g, cx, cy, arah);
            }
            g.dispose();
        }

        private static void chev(Graphics2D g, float cx, float cy, int a) {
            Path2D.Float p = new Path2D.Float();
            p.moveTo(cx - 3.2f, cy + a * -1.4f);
            p.lineTo(cx, cy + a * 1.4f);
            p.lineTo(cx + 3.2f, cy + a * -1.4f);
            g.draw(p);
        }
    }

    // Filter fiksasi format tanggal/jam (menghapus semua menyisakan 00/00/0000 00:00)
    static class FilterMaskTanggal extends DocumentFilter {
        private final JFormattedTextField tf;
        private final String nol;

        FilterMaskTanggal(JFormattedTextField tf, String pola) {
            this.tf = tf;
            this.nol = pola.replaceAll("[dMyHms]", "0");
        }

        private boolean cocokMask(String s) {
            if (s == null || s.length() != nol.length())
                return false;
            for (int i = 0; i < nol.length(); i++) {
                char m = nol.charAt(i), c = s.charAt(i);
                if (m == '0') {
                    if (!Character.isDigit(c))
                        return false;
                } else if (c != m) {
                    return false;
                }
            }
            return true;
        }

        private char[] bacaBuf(FilterBypass fb) throws BadLocationException {
            String cur = fb.getDocument().getText(0, fb.getDocument().getLength());
            return cocokMask(cur) ? cur.toCharArray() : nol.toCharArray();
        }

        private int slotBerikut(int p) {
            while (p < nol.length() && nol.charAt(p) != '0')
                p++;
            return p;
        }

        private int slotSebelum(int p) {
            while (p >= 0 && nol.charAt(p) != '0')
                p--;
            return p;
        }

        private void aturKursor(FilterBypass fb, int pos) {
            int maks = fb.getDocument().getLength();
            int target = Math.max(0, Math.min(maks, pos));
            try {
                tf.setCaretPosition(target);
            } catch (Exception ignore) {
            }
        }

        @Override
        public void remove(FilterBypass fb, int offset, int length) throws BadLocationException {
            if (length <= 0)
                return;
            char[] buf = bacaBuf(fb);
            int kursorBaru;
            if (length == 1 && offset >= 0 && offset < nol.length() && nol.charAt(offset) != '0') {
                boolean mundur = tf.getCaretPosition() == offset + 1;
                if (mundur) {
                    int s = slotSebelum(offset - 1);
                    if (s >= 0) {
                        buf[s] = '0';
                        kursorBaru = s;
                    } else {
                        kursorBaru = 0;
                    }
                } else {
                    int s = slotBerikut(offset + 1);
                    if (s < nol.length()) {
                        buf[s] = '0';
                        kursorBaru = s;
                    } else {
                        kursorBaru = nol.length();
                    }
                }
            } else {
                int mulai = Math.max(0, offset);
                int akhir = Math.min(nol.length(), offset + length);
                for (int i = mulai; i < akhir; i++) {
                    if (nol.charAt(i) == '0')
                        buf[i] = '0';
                }
                kursorBaru = Math.min(nol.length(), slotBerikut(mulai));
            }
            fb.replace(0, fb.getDocument().getLength(), new String(buf), null);
            aturKursor(fb, kursorBaru);
        }

        @Override
        public void insertString(FilterBypass fb, int offset, String text, AttributeSet attrs)
                throws BadLocationException {
            replace(fb, offset, 0, text, attrs);
        }

        @Override
        public void replace(FilterBypass fb, int offset, int length, String text, AttributeSet attrs)
                throws BadLocationException {
            if (text == null) {
                remove(fb, offset, length);
                return;
            }
            if (offset == 0 && cocokMask(text)) {
                fb.replace(0, fb.getDocument().getLength(), text, attrs);
                return;
            }
            char[] buf = bacaBuf(fb);
            int mulai = Math.max(0, offset);
            int akhir = Math.min(nol.length(), offset + length);
            if (length > 1) {
                for (int i = mulai; i < akhir; i++) {
                    if (nol.charAt(i) == '0')
                        buf[i] = '0';
                }
            }
            if (text.length() == 1 && !Character.isDigit(text.charAt(0))) {
                if (mulai < nol.length() && nol.charAt(mulai) == text.charAt(0)) {
                    aturKursor(fb, slotBerikut(mulai + 1));
                }
                return;
            }
            StringBuilder dig = new StringBuilder();
            for (int i = 0; i < text.length(); i++) {
                if (Character.isDigit(text.charAt(i)))
                    dig.append(text.charAt(i));
            }
            if (dig.length() == 0) {
                if (length > 0) {
                    fb.replace(0, fb.getDocument().getLength(), new String(buf), attrs);
                    aturKursor(fb, slotBerikut(mulai));
                }
                return;
            }
            int p = slotBerikut(mulai);
            for (int k = 0; k < dig.length() && p < nol.length(); k++) {
                buf[p] = dig.charAt(k);
                p = slotBerikut(p + 1);
            }
            fb.replace(0, fb.getDocument().getLength(), new String(buf), attrs);
            aturKursor(fb, p);
        }
    }

    // Spinner tanggal/jam: chip abu lembut dengan format terfiksasi
    static JSpinner buatSpinner(String pola) {
        JSpinner sp = new JSpinner(new SpinnerDateModel()) {
            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = hq(g0);
                g.setColor(isEnabled() ? CHIP : new Color(118, 118, 128, modeGelap ? 32 : 18));
                g.fill(rr(0, 0, getWidth(), getHeight(), 9));
                g.dispose();
                super.paintComponent(g0);
            }
        };
        sp.setEditor(new JSpinner.DateEditor(sp, pola));
        sp.setUI(new BasicSpinnerUI() {
            @Override
            protected Component createNextButton() {
                Chevron c = new Chevron(-1, new Dimension(20, 14));
                c.setName("Spinner.nextButton");
                installNextButtonListeners(c);
                return c;
            }

            @Override
            protected Component createPreviousButton() {
                Chevron c = new Chevron(1, new Dimension(20, 14));
                c.setName("Spinner.previousButton");
                installPreviousButtonListeners(c);
                return c;
            }
        });
        sp.setOpaque(false);
        sp.setBorder(null);
        JSpinner.DefaultEditor ed = (JSpinner.DefaultEditor) sp.getEditor();
        ed.setOpaque(false);
        ed.setBorder(null);
        JFormattedTextField tf = ed.getTextField();
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(pola);
        sdf.setLenient(false);
        DateFormatter df = new DateFormatter(sdf) {
            @Override
            protected DocumentFilter getDocumentFilter() {
                return new FilterMaskTanggal(tf, pola);
            }
        };
        tf.setFormatterFactory(new DefaultFormatterFactory(df));
        tf.setFocusLostBehavior(JFormattedTextField.PERSIST);
        tf.setValue(sp.getValue());
        tf.setOpaque(false);
        tf.setBorder(new EmptyBorder(5, 10, 5, 2));
        tf.setFont(f(Font.PLAIN, 13.5f));
        tf.setForeground(TEKS);
        tf.setDisabledTextColor(TEKS3);
        tf.setCaretColor(BIRU);
        tf.setSelectionColor(alfa(BIRU, 70));
        tf.setSelectedTextColor(TEKS);
        tf.setHorizontalAlignment(SwingConstants.CENTER);
        sp.setPreferredSize(new Dimension(pola.length() > 16 ? 202 : pola.length() > 10 ? 178 : 132, 32));
        return sp;
    }

    // Combo ala menu iOS: teks biru + chevron
    static class Pilihan extends JComboBox<String> {
        Pilihan(String[] isi) {
            this(isi, 15, 160);
        }

        Pilihan(String[] isi, float ukuranFont, int lebar) {
            super(isi);
            setUI(new BasicComboBoxUI() {
                @Override
                protected JButton createArrowButton() {
                    Chevron c = new Chevron(0, new Dimension(22, 28));
                    c.setName("ComboBox.arrowButton");
                    return c;
                }

                @Override
                public void paintCurrentValueBackground(Graphics g, Rectangle r, boolean fokus) {
                }

                @Override
                protected ComboPopup createPopup() {
                    return new BasicComboPopup(comboBox) {
                        @Override
                        protected void configurePopup() {
                            super.configurePopup();
                            setBorder(BorderFactory.createLineBorder(
                                    modeGelap ? new Color(255, 255, 255, 38) : new Color(60, 60, 67, 50)));
                        }

                        @Override
                        public void show() {
                            setBorder(BorderFactory.createLineBorder(
                                    modeGelap ? new Color(255, 255, 255, 38) : new Color(60, 60, 67, 50)));
                            list.setBackground(modeGelap ? new Color(0x2C2C2E) : Color.WHITE);
                            super.show();
                        }
                    };
                }
            });
            setOpaque(false);
            setBorder(null);
            setFont(f(Font.PLAIN, ukuranFont));
            setForeground(BIRU);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(lebar, 30));
            setRenderer(new DefaultListCellRenderer() {
                @Override
                public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                        boolean sel, boolean fokus) {
                    JLabel l = (JLabel) super.getListCellRendererComponent(list, value, index, sel, false);
                    l.setFont(f(Font.PLAIN, ukuranFont));
                    if (index < 0) { // tampilan tertutup
                        l.setOpaque(false);
                        l.setHorizontalAlignment(SwingConstants.RIGHT);
                        l.setBorder(new EmptyBorder(0, 0, 0, 0));
                        l.setForeground(BIRU);
                    } else { // daftar pilihan
                        l.setOpaque(true);
                        l.setHorizontalAlignment(SwingConstants.LEFT);
                        l.setBorder(new EmptyBorder(7, 14, 7, 14));
                        l.setBackground(sel ? BIRU : (modeGelap ? new Color(0x2C2C2E) : Color.WHITE));
                        l.setForeground(sel ? Color.WHITE : TEKS);
                    }
                    return l;
                }
            });
        }
    }

    // Tombol ikon arah filter (naik / turun) ala iOS
    static class TombolArah extends JButton {
        private boolean naik = true;

        TombolArah() {
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(34, 32));
            perbaruiTip();
        }

        boolean isNaik() {
            return naik;
        }

        void balik() {
            naik = !naik;
            perbaruiTip();
            repaint();
        }

        private void perbaruiTip() {
            setToolTipText(naik ? "Urutan naik (klik untuk balik ke turun)"
                    : "Urutan turun (klik untuk balik ke naik)");
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = hq(g0);
            ButtonModel m = getModel();
            boolean tekan = m.isArmed() && m.isPressed();
            boolean sorot = m.isRollover();
            int w = getWidth(), h = getHeight();
            g.setColor(modeGelap
                    ? (tekan ? new Color(68, 70, 84, 240)
                            : sorot ? new Color(56, 58, 70, 225) : new Color(42, 44, 54, 195))
                    : (tekan ? new Color(255, 255, 255, 235)
                            : sorot ? new Color(255, 255, 255, 215) : new Color(255, 255, 255, 175)));
            g.fill(rr(0, 0, w, h, 10));
            g.setStroke(new BasicStroke(1f));
            g.setColor(modeGelap ? new Color(255, 255, 255, 36) : new Color(255, 255, 255, 225));
            g.draw(rr(.5f, .5f, w - 1, h - 1, 9.5f));
            g.setColor(modeGelap ? new Color(0, 0, 0, 75) : new Color(60, 60, 67, 22));
            g.draw(rr(-.5f, -.5f, w + 1, h + 1, 10.5f));

            // Ikon filter simpel (3 garis) + panah naik/turun
            g.setColor(BIRU);
            g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            float x0 = 7.5f;
            float[] pjg = naik ? new float[] { 4.5f, 7.2f, 10f } : new float[] { 10f, 7.2f, 4.5f };
            g.draw(new Line2D.Float(x0, 11.5f, x0 + pjg[0], 11.5f));
            g.draw(new Line2D.Float(x0, 16f, x0 + pjg[1], 16f));
            g.draw(new Line2D.Float(x0, 20.5f, x0 + pjg[2], 20.5f));

            float ax = 23.5f;
            g.draw(new Line2D.Float(ax, 10.5f, ax, 21.5f));
            Path2D.Float panah = new Path2D.Float();
            if (naik) {
                panah.moveTo(ax - 3.2f, 13.8f);
                panah.lineTo(ax, 10.3f);
                panah.lineTo(ax + 3.2f, 13.8f);
            } else {
                panah.moveTo(ax - 3.2f, 18.2f);
                panah.lineTo(ax, 21.7f);
                panah.lineTo(ax + 3.2f, 18.2f);
            }
            g.draw(panah);
            g.dispose();
        }
    }

    // Tombol ikon pengaturan (gir simpel) ala iOS
    static class TombolPengaturan extends JButton {
        TombolPengaturan() {
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(34, 32));
            setToolTipText("Pengaturan");
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = hq(g0);
            ButtonModel m = getModel();
            boolean tekan = m.isArmed() && m.isPressed();
            boolean sorot = m.isRollover();
            int w = getWidth(), h = getHeight();
            g.setColor(modeGelap
                    ? (tekan ? new Color(68, 70, 84, 240)
                            : sorot ? new Color(56, 58, 70, 225) : new Color(42, 44, 54, 195))
                    : (tekan ? new Color(255, 255, 255, 235)
                            : sorot ? new Color(255, 255, 255, 215) : new Color(255, 255, 255, 175)));
            g.fill(rr(0, 0, w, h, 10));
            g.setStroke(new BasicStroke(1f));
            g.setColor(modeGelap ? new Color(255, 255, 255, 36) : new Color(255, 255, 255, 225));
            g.draw(rr(.5f, .5f, w - 1, h - 1, 9.5f));
            g.setColor(modeGelap ? new Color(0, 0, 0, 75) : new Color(60, 60, 67, 22));
            g.draw(rr(-.5f, -.5f, w + 1, h + 1, 10.5f));

            // Ikon gir simpel (8 gerigi + cincin luar + lubang tengah)
            float cx = w / 2f, cy = h / 2f;
            float rLuar = 5.4f, rGigi = 7.7f, rDalam = 2.4f;
            g.setColor(BIRU);
            g.setStroke(new BasicStroke(2.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4.0;
                g.draw(new Line2D.Float(
                        (float) (cx + Math.cos(a) * rLuar), (float) (cy + Math.sin(a) * rLuar),
                        (float) (cx + Math.cos(a) * rGigi), (float) (cy + Math.sin(a) * rGigi)));
            }
            g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Ellipse2D.Float(cx - rLuar, cy - rLuar, rLuar * 2, rLuar * 2));
            g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Ellipse2D.Float(cx - rDalam, cy - rDalam, rDalam * 2, rDalam * 2));
            g.dispose();
        }
    }

    // Scrollbar tipis tanpa tombol
    static class BatangGulir extends BasicScrollBarUI {
        @Override
        protected void configureScrollBarColors() {
        }

        private static JButton nol() {
            JButton b = new JButton();
            b.setPreferredSize(new Dimension(0, 0));
            return b;
        }

        @Override
        protected JButton createDecreaseButton(int o) {
            return nol();
        }

        @Override
        protected JButton createIncreaseButton(int o) {
            return nol();
        }

        @Override
        protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
        }

        @Override
        protected void paintThumb(Graphics g0, JComponent c, Rectangle r) {
            if (r.isEmpty() || !scrollbar.isEnabled())
                return;
            Graphics2D g = hq(g0);
            g.setColor(modeGelap
                    ? new Color(255, 255, 255, isThumbRollover() || isDragging ? 115 : 70)
                    : new Color(60, 60, 67, isThumbRollover() || isDragging ? 120 : 80));
            g.fill(rr(r.x + 3, r.y + 2, r.width - 6, r.height - 4, (r.width - 6) / 2f));
            g.dispose();
        }
    }

    // Ikon bulat (jam / info / galat / gir) yang digambar sendiri
    static class Ikon extends JComponent {
        private final int tipe; // 0 info, 1 jam, 2 galat, 3 gir
        private final Color warna;

        Ikon(int tipe, Color warna, int ukuran) {
            this.tipe = tipe;
            this.warna = warna;
            setOpaque(false);
            setPreferredSize(new Dimension(ukuran, ukuran));
            setMaximumSize(new Dimension(ukuran, ukuran));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = hq(g0);
            float s = Math.min(getWidth(), getHeight());
            g.translate((getWidth() - s) / 2f, (getHeight() - s) / 2f);
            g.setPaint(new GradientPaint(0, 0, Tombol.terang(warna, 0.28f), 0, s, warna));
            g.fill(new Ellipse2D.Float(0, 0, s, s));
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(s * 0.075f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            float c = s / 2f;
            if (tipe == 1) {
                g.draw(new Ellipse2D.Float(c - s * 0.25f, c - s * 0.25f, s * 0.5f, s * 0.5f));
                g.draw(new Line2D.Float(c, c, c, c - s * 0.15f));
                g.draw(new Line2D.Float(c, c, c + s * 0.11f, c));
            } else if (tipe == 2) {
                float d = s * 0.17f;
                g.draw(new Line2D.Float(c - d, c - d, c + d, c + d));
                g.draw(new Line2D.Float(c + d, c - d, c - d, c + d));
            } else if (tipe == 3) {
                float rLuar = s * 0.18f, rGigi = s * 0.27f, rDalam = s * 0.08f;
                g.setStroke(new BasicStroke(s * 0.072f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4.0;
                    g.draw(new Line2D.Float(
                            (float) (c + Math.cos(a) * rLuar), (float) (c + Math.sin(a) * rLuar),
                            (float) (c + Math.cos(a) * rGigi), (float) (c + Math.sin(a) * rGigi)));
                }
                g.draw(new Ellipse2D.Float(c - rLuar, c - rLuar, rLuar * 2, rLuar * 2));
                g.setStroke(new BasicStroke(s * 0.055f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Ellipse2D.Float(c - rDalam, c - rDalam, rDalam * 2, rDalam * 2));
            } else {
                g.draw(new Line2D.Float(c, s * 0.27f, c, s * 0.55f));
                g.fill(new Ellipse2D.Float(c - s * 0.05f, s * 0.67f, s * 0.10f, s * 0.10f));
            }
            g.dispose();
        }
    }

    // Dialog pesan gaya Apple (menggantikan JOptionPane)
    static class DialogApple {
        static boolean dukungKaca() {
            String os = System.getProperty("os.name", "").toLowerCase();
            try {
                if (os.contains("win") || os.contains("mac")) {
                    return GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice()
                            .isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT);
                }
            } catch (Exception ignore) {
            }
            return false;
        }

        static void tampil(Component induk, String judul, String isi, int tipe) {
            tampilAlarm(induk, judul, isi, tipe, false, 0, null);
        }

        static void tampilAlarm(Component induk, String judul, String isi, int tipe,
                boolean selaluDiAtas, int snoozeMenit, Runnable saatTunda) {
            Window pemilik = induk == null ? null : SwingUtilities.getWindowAncestor(induk);
            JDialog d = new JDialog(pemilik, judul, Dialog.ModalityType.APPLICATION_MODAL);
            d.setIconImages(daftarIkonAplikasi());
            boolean kaca = dukungKaca();
            if (kaca) {
                d.setUndecorated(true);
                d.setBackground(new Color(0, 0, 0, 0));
            }
            if (selaluDiAtas)
                d.setAlwaysOnTop(true);
            Color aksen = tipe == 1 ? ORANYE : tipe == 2 ? MERAH : BIRU;

            Kaca kartu = new Kaca(new BorderLayout(), kaca ? 26 : 0, kaca ? 20 : 0, 24, 255);
            kartu.solid = !kaca;

            JPanel kolom = new JPanel();
            kolom.setOpaque(false);
            kolom.setLayout(new BoxLayout(kolom, BoxLayout.Y_AXIS));

            Ikon ikon = new Ikon(tipe, aksen, 60);
            ikon.setAlignmentX(Component.CENTER_ALIGNMENT);
            JLabel tJudul = lbl(judul, Font.BOLD, 19, TEKS);
            tJudul.setAlignmentX(Component.CENTER_ALIGNMENT);
            JLabel tIsi = new JLabel("<html><div style='text-align:center;width:250px'>"
                    + Pengingat.h(isi).replace("\n", "<br>") + "</div></html>");
            tIsi.setFont(f(Font.PLAIN, 14));
            tIsi.setForeground(TEKS2);
            tIsi.setAlignmentX(Component.CENTER_ALIGNMENT);
            Tombol ok = new Tombol("OK", Tombol.Gaya.UTAMA, aksen, 44, 14, 15f);
            ok.setAlignmentX(Component.CENTER_ALIGNMENT);
            ok.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
            ok.setPreferredSize(new Dimension(280, 44));
            ok.addActionListener(e -> d.dispose());

            kolom.add(ikon);
            kolom.add(Box.createVerticalStrut(14));
            kolom.add(tJudul);
            kolom.add(Box.createVerticalStrut(8));
            kolom.add(tIsi);
            kolom.add(Box.createVerticalStrut(20));
            kolom.add(ok);
            if (saatTunda != null && snoozeMenit > 0) {
                Tombol tunda = new Tombol("Tunda " + snoozeMenit + " menit", Tombol.Gaya.TINT, BIRU, 40, 14, 14f);
                tunda.setAlignmentX(Component.CENTER_ALIGNMENT);
                tunda.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
                tunda.setPreferredSize(new Dimension(280, 40));
                tunda.addActionListener(e -> {
                    saatTunda.run();
                    d.dispose();
                });
                kolom.add(Box.createVerticalStrut(8));
                kolom.add(tunda);
            }
            kartu.add(kolom, BorderLayout.CENTER);

            d.setContentPane(kartu);
            d.getRootPane().setDefaultButton(ok);
            d.getRootPane().registerKeyboardAction(e -> d.dispose(),
                    KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
            d.setResizable(false);
            d.pack();
            d.setLocationRelativeTo(pemilik);
            d.setVisible(true);
        }

        static boolean konfirmasi(Component induk, String judul, String isi, String teksYa, Color warnaYa) {
            Window pemilik = induk == null ? null : SwingUtilities.getWindowAncestor(induk);
            JDialog d = new JDialog(pemilik, judul, Dialog.ModalityType.APPLICATION_MODAL);
            d.setIconImages(daftarIkonAplikasi());
            boolean kaca = dukungKaca();
            if (kaca) {
                d.setUndecorated(true);
                d.setBackground(new Color(0, 0, 0, 0));
            }
            Kaca kartu = new Kaca(new BorderLayout(), kaca ? 26 : 0, kaca ? 20 : 0, 24, 255);
            kartu.solid = !kaca;

            final boolean[] jawab = { false };
            JPanel kolom = new JPanel();
            kolom.setOpaque(false);
            kolom.setLayout(new BoxLayout(kolom, BoxLayout.Y_AXIS));

            Ikon ikon = new Ikon(2, warnaYa, 56);
            ikon.setAlignmentX(Component.CENTER_ALIGNMENT);
            JLabel tJudul = lbl(judul, Font.BOLD, 19, TEKS);
            tJudul.setAlignmentX(Component.CENTER_ALIGNMENT);
            JLabel tIsi = new JLabel("<html><div style='text-align:center;width:250px'>"
                    + Pengingat.h(isi).replace("\n", "<br>") + "</div></html>");
            tIsi.setFont(f(Font.PLAIN, 14));
            tIsi.setForeground(TEKS2);
            tIsi.setAlignmentX(Component.CENTER_ALIGNMENT);

            JPanel barisTombol = new JPanel(new GridLayout(1, 2, 10, 0));
            barisTombol.setOpaque(false);
            barisTombol.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
            barisTombol.setPreferredSize(new Dimension(280, 42));
            Tombol batal = new Tombol("Batal", Tombol.Gaya.TINT, TEKS2, 42, 14, 14f);
            batal.addActionListener(e -> d.dispose());
            Tombol ya = new Tombol(teksYa, Tombol.Gaya.UTAMA, warnaYa, 42, 14, 14f);
            ya.addActionListener(e -> {
                jawab[0] = true;
                d.dispose();
            });
            barisTombol.add(batal);
            barisTombol.add(ya);

            kolom.add(ikon);
            kolom.add(Box.createVerticalStrut(12));
            kolom.add(tJudul);
            kolom.add(Box.createVerticalStrut(8));
            kolom.add(tIsi);
            kolom.add(Box.createVerticalStrut(20));
            kolom.add(barisTombol);
            kartu.add(kolom, BorderLayout.CENTER);

            d.setContentPane(kartu);
            d.getRootPane().setDefaultButton(batal);
            d.getRootPane().registerKeyboardAction(e -> d.dispose(),
                    KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
            d.setResizable(false);
            d.pack();
            d.setLocationRelativeTo(pemilik);
            d.setVisible(true);
            return jawab[0];
        }
    }

    // Panel yang lebarnya mengikuti viewport (untuk area yang bisa di-scroll)
    static class PanelGulir extends JPanel implements Scrollable {
        PanelGulir(LayoutManager lm) {
            super(lm);
            setOpaque(false);
        }

        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        public int getScrollableUnitIncrement(Rectangle r, int o, int d) {
            return 18;
        }

        public int getScrollableBlockIncrement(Rectangle r, int o, int d) {
            return Math.max(40, r.height - 40);
        }

        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    // Data puncak gelombang suara untuk preview & trimming WAV
    static class DataGelombang {
        final float[] puncak;
        final double durasiDetik;

        DataGelombang(float[] puncak, double durasiDetik) {
            this.puncak = puncak;
            this.durasiDetik = durasiDetik;
        }
    }

    static class PotonganAudio {
        final AudioFormat format;
        final byte[] data;

        PotonganAudio(AudioFormat format, byte[] data) {
            this.format = format;
            this.data = data;
        }
    }

    // Preview gelombang suara WAV + pemotong (trimmer) interaktif gaya iOS
    static class PanelGelombang extends JPanel {
        private static final int HANDLE_W = 10;
        private static final int TRACK_Y = 22;
        private static final int TRACK_H = 54;

        private float[] puncak = new float[0];
        private double durasiDetik = 0.0;
        private int modeSeret = 0; // 0 diam, 1 kiri, 2 kanan, 3 geser blok, 4 blok baru
        private double jangkar, awalSemula, akhirSemula;
        private final Runnable saatMulaiSeret;
        private final Runnable saatSelesaiSeret;

        PanelGelombang(Runnable saatMulaiSeret, Runnable saatSelesaiSeret) {
            this.saatMulaiSeret = saatMulaiSeret;
            this.saatSelesaiSeret = saatSelesaiSeret;
            setOpaque(false);
            setPreferredSize(new Dimension(100, 92));
            setToolTipText("Geser tepi biru untuk memilih bagian audio, atau klik ganda untuk reset");

            MouseAdapter ma = new MouseAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    int h = deteksiArea(e.getX(), e.getY());
                    if (h == 1)
                        setCursor(Cursor.getPredefinedCursor(Cursor.W_RESIZE_CURSOR));
                    else if (h == 2)
                        setCursor(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR));
                    else if (h == 3)
                        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                    else if (e.getY() >= TRACK_Y && e.getY() <= TRACK_Y + TRACK_H)
                        setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
                    else
                        setCursor(Cursor.getDefaultCursor());
                }

                @Override
                public void mousePressed(MouseEvent e) {
                    if (!SwingUtilities.isLeftMouseButton(e) || puncak.length == 0)
                        return;
                    if (e.getClickCount() == 2) {
                        if (saatMulaiSeret != null)
                            saatMulaiSeret.run();
                        trimAwal = 0.0;
                        trimAkhir = 1.0;
                        modeSeret = 0;
                        repaint();
                        if (saatSelesaiSeret != null)
                            saatSelesaiSeret.run();
                        return;
                    }
                    int area = deteksiArea(e.getX(), e.getY());
                    if (area == 0 && (e.getY() < TRACK_Y - 4 || e.getY() > TRACK_Y + TRACK_H + 4))
                        return;
                    if (saatMulaiSeret != null)
                        saatMulaiSeret.run();
                    double f = xKeFraksi(e.getX());
                    awalSemula = trimAwal;
                    akhirSemula = trimAkhir;
                    jangkar = f;
                    if (area > 0) {
                        modeSeret = area;
                    } else {
                        modeSeret = 4;
                        double min = minRentang();
                        trimAwal = Math.max(0.0, Math.min(1.0 - min, f));
                        trimAkhir = Math.min(1.0, trimAwal + min);
                        repaint();
                    }
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (modeSeret == 0 || puncak.length == 0)
                        return;
                    double f = xKeFraksi(e.getX());
                    double min = minRentang();
                    if (modeSeret == 1) {
                        trimAwal = Math.max(0.0, Math.min(trimAkhir - min, f));
                    } else if (modeSeret == 2) {
                        trimAkhir = Math.min(1.0, Math.max(trimAwal + min, f));
                    } else if (modeSeret == 3) {
                        double lebar = akhirSemula - awalSemula;
                        double baru = Math.max(0.0, Math.min(1.0 - lebar, awalSemula + (f - jangkar)));
                        trimAwal = baru;
                        trimAkhir = baru + lebar;
                    } else if (modeSeret == 4) {
                        double a = Math.min(jangkar, f);
                        double b = Math.max(jangkar, f);
                        if (b - a < min) {
                            if (f >= jangkar)
                                b = Math.min(1.0, a + min);
                            else
                                a = Math.max(0.0, b - min);
                        }
                        trimAwal = a;
                        trimAkhir = b;
                    }
                    repaint();
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    if (modeSeret != 0) {
                        modeSeret = 0;
                        if (saatSelesaiSeret != null)
                            saatSelesaiSeret.run();
                    }
                }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);
        }

        void setData(DataGelombang data) {
            if (data == null) {
                this.puncak = new float[0];
                this.durasiDetik = 0.0;
            } else {
                this.puncak = data.puncak;
                this.durasiDetik = data.durasiDetik;
            }
            repaint();
        }

        private double minRentang() {
            if (durasiDetik <= 0.0)
                return 0.05;
            return Math.max(0.02, Math.min(0.25, 0.25 / durasiDetik));
        }

        private int trackX() {
            return HANDLE_W;
        }

        private int trackW() {
            return Math.max(20, getWidth() - 2 * HANDLE_W);
        }

        private double xKeFraksi(int x) {
            double f = (x - trackX()) / (double) trackW();
            return Math.max(0.0, Math.min(1.0, f));
        }

        private int fraksiKeX(double f) {
            return trackX() + (int) Math.round(f * trackW());
        }

        private int deteksiArea(int mx, int my) {
            if (my < TRACK_Y - 4 || my > TRACK_Y + TRACK_H + 4)
                return 0;
            int x1 = fraksiKeX(trimAwal);
            int x2 = fraksiKeX(trimAkhir);
            if (mx >= x1 - HANDLE_W - 4 && mx <= x1 + 5)
                return 1;
            if (mx >= x2 - 5 && mx <= x2 + HANDLE_W + 4)
                return 2;
            if (mx > x1 + 5 && mx < x2 - 5)
                return 3;
            return 0;
        }

        private static String fmtDetik(double d) {
            if (d < 0)
                d = 0;
            int menit = (int) (d / 60);
            double sisa = d - menit * 60;
            return String.format(Locale.US, "%02d:%04.1f", menit, sisa);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = hq(g0);
            int w = getWidth();
            int tx = trackX(), tw = trackW();
            double tMulai = durasiDetik * trimAwal;
            double tAkhir = durasiDetik * trimAkhir;
            double tPilih = Math.max(0.0, tAkhir - tMulai);

            // Baris atas: rentang waktu dipilih + durasi
            g.setFont(f(Font.BOLD, 11.5f));
            g.setColor(BIRU);
            g.drawString(fmtDetik(tMulai) + "  →  " + fmtDetik(tAkhir), 2, 14);
            g.setFont(f(Font.PLAIN, 11.5f));
            g.setColor(TEKS2);
            String kanan = String.format(Locale.US, "%.1f dtk / %.1f dtk", tPilih, durasiDetik);
            g.drawString(kanan, w - g.getFontMetrics().stringWidth(kanan) - 2, 14);

            // Latar lintasan gelombang
            g.setColor(modeGelap ? new Color(255, 255, 255, 20) : new Color(118, 118, 128, 26));
            g.fill(rr(tx, TRACK_Y, tw, TRACK_H, 9));

            int x1 = fraksiKeX(trimAwal);
            int x2 = fraksiKeX(trimAkhir);
            if (x2 < x1 + 2)
                x2 = x1 + 2;

            // Sorotan blok yang dipilih
            g.setColor(alfa(BIRU, modeGelap ? 42 : 26));
            g.fillRect(x1, TRACK_Y, x2 - x1, TRACK_H);

            // Batang gelombang suara
            if (puncak.length > 0) {
                float langkah = tw / (float) puncak.length;
                float lebarBatang = Math.max(1.6f, Math.min(3.2f, langkah * 0.56f));
                float tengahY = TRACK_Y + TRACK_H / 2f;
                float maksSetengah = (TRACK_H - 12) / 2f;
                for (int i = 0; i < puncak.length; i++) {
                    float cx = tx + (i + 0.5f) * langkah;
                    double frac = (i + 0.5) / puncak.length;
                    boolean dalam = frac >= trimAwal && frac <= trimAkhir;
                    float bh = Math.max(3f, puncak[i] * maksSetengah * 2f);
                    g.setColor(dalam ? BIRU : (modeGelap ? new Color(174, 174, 178, 96) : new Color(142, 142, 147, 88)));
                    g.fill(rr(cx - lebarBatang / 2f, tengahY - bh / 2f, lebarBatang, bh, lebarBatang / 2f));
                }
            }

            // Garis playhead berjalan saat Tes Nada
            double pos = posisiPutar;
            if (pos >= 0.0 && pos <= 1.0) {
                float px = tx + (float) (pos * tw);
                g.setColor(MERAH);
                g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Float(px, TRACK_Y + 2, px, TRACK_Y + TRACK_H - 2));
                g.fill(new Ellipse2D.Float(px - 3f, TRACK_Y - 1f, 6f, 6f));
            }

            // Bingkai atas & bawah area trim
            g.setColor(BIRU);
            g.fillRect(x1, TRACK_Y, x2 - x1, 2);
            g.fillRect(x1, TRACK_Y + TRACK_H - 2, x2 - x1, 2);

            // Pegangan kiri & kanan (trim handles)
            gambarPegangan(g, x1 - HANDLE_W, TRACK_Y, HANDLE_W, TRACK_H, true);
            gambarPegangan(g, x2, TRACK_Y, HANDLE_W, TRACK_H, false);

            // Petunjuk kecil di bawah
            g.setFont(f(Font.PLAIN, 10.5f));
            g.setColor(TEKS3);
            String tip = "Geser tepi biru untuk potong · klik ganda untuk reset";
            g.drawString(tip, (w - g.getFontMetrics().stringWidth(tip)) / 2, TRACK_Y + TRACK_H + 13);
            g.dispose();
        }

        private static void gambarPegangan(Graphics2D g, int x, int y, int w, int h, boolean kiri) {
            Shape pil = rr(x, y, w, h, 5);
            g.setColor(BIRU);
            g.fill(pil);
            // ratakan sisi dalam agar menyambung mulus dengan bingkai seleksi
            g.fillRect(kiri ? x + w / 2 : x, y, w - w / 2, h);
            g.setColor(new Color(255, 255, 255, 225));
            g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            float gx = x + w / 2f;
            g.draw(new Line2D.Float(gx, y + h * 0.30f, gx, y + h * 0.70f));
        }
    }

    // Satu baris kegiatan pada daftar
    static class RenderBaris extends JPanel implements ListCellRenderer<Pengingat> {
        private Pengingat p;
        private boolean pilih;

        RenderBaris() {
            setOpaque(false);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Pengingat> list, Pengingat value,
                int index, boolean isSelected, boolean cellHasFocus) {
            p = value;
            pilih = isSelected;
            return this;
        }

        static Color warnaStatus(int kode) {
            switch (kode) {
                case 0:
                    return BIRU;
                case 1:
                    return ORANYE;
                case 2:
                    return HIJAU;
                case 3:
                    return MERAH;
                default:
                    return TEKS3;
            }
        }

        @Override
        protected void paintComponent(Graphics g0) {
            if (p == null)
                return;
            Graphics2D g = hq(g0);
            int W = getWidth(), H = getHeight();
            int x = 3, y = 5, w = W - 6, h = H - 10;

            // bayangan tipis + badan kartu
            g.setColor(modeGelap ? new Color(0, 0, 0, 52) : new Color(30, 50, 100, 14));
            g.fill(rr(x, y + 2, w, h, 17));
            g.setColor(modeGelap ? new Color(38, 40, 50, pilih ? 245 : 204) : new Color(255, 255, 255, pilih ? 244 : 186));
            g.fill(rr(x, y, w, h, 16));
            if (pilih) {
                g.setStroke(new BasicStroke(2f));
                g.setColor(alfa(p.warna, 215));
                g.draw(rr(x + 1, y + 1, w - 2, h - 2, 15));
            } else {
                g.setStroke(new BasicStroke(1f));
                g.setColor(modeGelap ? new Color(255, 255, 255, 28) : new Color(255, 255, 255, 230));
                g.draw(rr(x + .5f, y + .5f, w - 1, h - 1, 15.5f));
            }

            // penanda warna kegiatan
            g.setColor(p.warna);
            g.fill(rr(x + 14, y + 16, 5, h - 32, 2.5f));

            int kode = p.kodeStatus();
            Color ws = warnaStatus(kode);

            // blok kanan: pil status + hitung mundur
            g.setFont(f(Font.BOLD, 11));
            FontMetrics fmP = g.getFontMetrics();
            String lab = p.labelStatus();
            int pw = fmP.stringWidth(lab) + 18, ph = 20;
            g.setFont(f(Font.BOLD, 16));
            FontMetrics fmH = g.getFontMetrics();
            String hit = p.waktuStatus();
            int hw = 0, dg = fmH.charWidth('0');
            for (char c : hit.toCharArray())
                hw += Character.isDigit(c) ? dg : fmH.charWidth(c);
            int blok = Math.max(pw, hw);
            int kanan = x + w - 18;

            int py = y + 16;
            g.setColor(alfa(ws, modeGelap ? 52 : 36));
            g.fill(rr(kanan - pw, py, pw, ph, ph / 2f));
            g.setFont(f(Font.BOLD, 11));
            g.setColor(modeGelap ? Tombol.terang(ws, 0.30f) : Tombol.gelap(ws, 0.85f));
            g.drawString(lab, kanan - pw + 9, py + (ph - fmP.getHeight()) / 2 + fmP.getAscent());

            g.setFont(f(Font.BOLD, 16));
            g.setColor(kode == 4 ? TEKS3 : TEKS);
            gambarTabular(g, hit, kanan, y + 58);

            // teks kiri
            int tx = x + 32;
            int maks = kanan - blok - 16 - tx;
            g.setFont(f(Font.BOLD, 16));
            g.setColor(TEKS);
            g.drawString(potong(g.getFontMetrics(), p.kegiatan, maks), tx, y + 30);
            g.setFont(f(Font.PLAIN, 13));
            g.setColor(TEKS2);
            g.drawString(potong(g.getFontMetrics(), p.metaBaris(), maks), tx, y + 50);
            g.setFont(f(Font.PLAIN, 12));
            g.setColor(TEKS3);
            g.drawString(potong(g.getFontMetrics(), p.waktuBaris(), maks), tx, y + 68);
            g.dispose();
        }
    }

    // ================== KOMPONEN ==================
    private final DefaultListModel<Pengingat> model = new DefaultListModel<>();
    private final JList<Pengingat> daftar = new JList<Pengingat>(model) {
        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            if (model.isEmpty()) {
                Graphics2D g = hq(g0);
                int cx = getWidth() / 2, cy = Math.max(80, getHeight() / 2 - 20);
                g.setColor(alfa(BIRU, 30));
                g.fill(new Ellipse2D.Float(cx - 34, cy - 70, 68, 68));
                g.setColor(alfa(BIRU, 200));
                g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Ellipse2D.Float(cx - 18, cy - 54, 36, 36));
                g.draw(new Line2D.Float(cx, cy - 36, cx, cy - 46));
                g.draw(new Line2D.Float(cx, cy - 36, cx + 8, cy - 36));
                g.setFont(f(Font.BOLD, 18));
                g.setColor(TEKS);
                String a = "Belum ada kegiatan";
                g.drawString(a, cx - g.getFontMetrics().stringWidth(a) / 2, cy + 22);
                g.setFont(f(Font.PLAIN, 14));
                g.setColor(TEKS3);
                String b = "Tambahkan pengingat pertama Anda di panel kiri.";
                g.drawString(b, cx - g.getFontMetrics().stringWidth(b) / 2, cy + 46);
                g.dispose();
            }
        }
    };

    private final Segmen rbTugas = new Segmen("Tugas", true);
    private final Segmen rbEvent = new Segmen("Event", false);
    private final Medan tfKegiatan = new Medan("Judul kegiatan");
    private final Catatan taDeskripsi = new Catatan("Catatan / deskripsi");
    private final Medan tfTempat = new Medan("Tempat");
    private final JSpinner spMulai = buatSpinner("dd/MM/yyyy HH:mm");
    private final Saklar cbLama = new Saklar();
    private final JSpinner spSelesai = buatSpinner("dd/MM/yyyy HH:mm");
    private final Pilihan cbUlang = new Pilihan(ULANG);
    private final Saklar cbBatas = new Saklar();
    private final JSpinner spBatas = buatSpinner("dd/MM/yyyy");
    private final Saklar cbSenyap = new Saklar();
    private Color warnaDipilih = PRESET[4];
    private final JPanel panelWarna = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));

    private final JLabel lblLama = lbl("Deadline", Font.PLAIN, 15, TEKS);
    private Baris rowTempat, rowSelesai, rowUlang, rowBatasToggle, rowBatas, rowGelombang;
    private PanelGulir kolomForm;
    private JScrollPane scForm;
    private PanelGelombang panelGelombang;
    private final Tombol btnTesNada = new Tombol("Tes Nada", Tombol.Gaya.TINT, BIRU, 34, 12, 13f, 10);

    private final JLabel lblNada = lbl("Melodi bawaan", Font.PLAIN, 14, TEKS3);
    private final JLabel lblJudul = lbl("Pengingat", Font.BOLD, 32, TEKS);
    private final JLabel lblSub = lbl(" ", Font.PLAIN, 15, TEKS2);
    private final JLabel lblJam = lbl(" ", Font.PLAIN, 22, TEKS2);
    private final Pilihan cbUrut = new Pilihan(URUT, 13.5f, 186);
    private final TombolArah btnArahUrut = new TombolArah();
    private final TombolPengaturan btnPengaturan = new TombolPengaturan();
    private long penghitungTambah = 0;

    // Pengaturan aplikasi (disimpan di pengaturan.properties)
    private boolean jalanDiLatar = true;
    private boolean otomatisMulai = false;
    private int idxPeringatanAwal = 1; // default: 10 detik
    private boolean suaraPeringatanAwal = true;
    private int idxSnooze = 0; // default: 5 menit
    private boolean alarmSelaluDiAtas = true;
    private boolean format12Jam = false; // default: 24 jam
    private boolean tampilDetik = true;
    private boolean konfirmasiHapus = false;
    private TrayIcon trayIcon;
    private boolean sudahInfoLatar = false;
    private final PanelGulir isiDetail = new PanelGulir(new GridBagLayout());
    private final JScrollPane scDetail = new JScrollPane(isiDetail);
    private final Tombol btnHapus = new Tombol("Hapus", Tombol.Gaya.TINT, MERAH, 32, 16, 13f);
    private final Tombol btnNotif = new Tombol("Matikan Notifikasi", Tombol.Gaya.UTAMA, MERAH, 32, 16, 13f);

    private final JLabel lblPeringatan = lbl(" ", Font.BOLD, 16, TEKS);
    private final Tombol btnMatikan = new Tombol("Matikan Alarm", Tombol.Gaya.UTAMA, MERAH, 38, 19, 14f);
    private Kaca panelPeringatan;
    private List<Pengingat> menjelang = new ArrayList<>(); // kegiatan yang <= 10 detik lagi

    static LocalDateTime ke(Date d) {
        return LocalDateTime.ofInstant(d.toInstant(), ZoneId.systemDefault())
                .withSecond(0).withNano(0);
    }

    private void info(String judul, String isi) {
        DialogApple.tampil(this, judul, isi, 0);
    }

    private void galat(String judul, String isi) {
        DialogApple.tampil(this, judul, isi, 2);
    }

    // Swatch warna bulat
    private class Titik extends JComponent {
        private final Color warna;
        private final boolean lainnya;

        Titik(Color warna, boolean lainnya) {
            this.warna = warna;
            this.lainnya = lainnya;
            setPreferredSize(new Dimension(28, 28));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent me) {
                    if (Titik.this.lainnya) {
                        Color pilih = JColorChooser.showDialog(AplikasiPengingat.this,
                                "Pilih warna kegiatan", warnaDipilih);
                        if (pilih != null)
                            setWarna(pilih);
                    } else {
                        setWarna(Titik.this.warna);
                    }
                }
            });
        }

        private boolean khusus() {
            for (Color c : PRESET)
                if (c.equals(warnaDipilih))
                    return false;
            return true;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = hq(g0);
            int w = getWidth(), h = getHeight();
            boolean pilihIni = lainnya ? khusus() : warnaDipilih.equals(warna);
            Color isi = lainnya ? (khusus() ? warnaDipilih : null) : warna;
            float d = pilihIni ? w - 10 : w - 6;
            float ox = (w - d) / 2f, oy = (h - d) / 2f;
            if (isi != null) {
                g.setColor(isi);
                g.fill(new Ellipse2D.Float(ox, oy, d, d));
                g.setColor(new Color(0, 0, 0, 22));
                g.setStroke(new BasicStroke(1f));
                g.draw(new Ellipse2D.Float(ox, oy, d, d));
            } else { // roda warna untuk "lainnya"
                for (int i = 0; i < 12; i++) {
                    g.setColor(Color.getHSBColor(i / 12f, 0.42f, 1f));
                    g.fill(new Arc2D.Float(ox, oy, d, d, i * 30, 30, Arc2D.PIE));
                }
                g.setColor(Color.WHITE);
                g.fill(new Ellipse2D.Float(w / 2f - 4, h / 2f - 4, 8, 8));
            }
            if (pilihIni) {
                g.setColor(isi != null ? isi : TEKS3);
                g.setStroke(new BasicStroke(2f));
                g.draw(new Ellipse2D.Float(1, 1, w - 2, h - 2));
            }
            g.dispose();
        }
    }

    public AplikasiPengingat() {
        super("Aplikasi Pengingat");
        setIconImages(daftarIkonAplikasi());
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                tutupJendela();
            }
        });
        setSize(1140, 780);
        setMinimumSize(new Dimension(960, 660));
        setLocationRelativeTo(null);

        Latar latar = new Latar(new BorderLayout(10, 0));
        latar.setBorder(new EmptyBorder(14, 14, 14, 14));
        setContentPane(latar);

        // ----- FORM (kiri, kaca) -----
        ButtonGroup bgJenis = new ButtonGroup();
        bgJenis.add(rbTugas);
        bgJenis.add(rbEvent);
        Kapsul kapsul = new Kapsul();
        kapsul.add(rbTugas);
        kapsul.add(rbEvent);
        kapsul.setAlignmentX(Component.LEFT_ALIGNMENT);
        kapsul.setPreferredSize(new Dimension(100, 36));
        kapsul.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));

        spBatas.setValue(new Date(System.currentTimeMillis() + 30L * 24 * 3600 * 1000));

        panelWarna.setOpaque(false);
        for (Color warna : PRESET)
            panelWarna.add(new Titik(warna, false));
        panelWarna.add(new Titik(null, true));

        JButton btnTambah = new Tombol("Tambah Kegiatan", Tombol.Gaya.UTAMA, BIRU, 48, 15, 16f);
        btnTambah.setPreferredSize(new Dimension(100, 48));
        Tombol btnPilihNada = new Tombol("Pilih Nada Dering", Tombol.Gaya.TINT, BIRU, 34, 12, 13f, 10);
        Tombol btnResetNada = new Tombol("Nada Bawaan", Tombol.Gaya.TINT, BIRU, 34, 12, 13f, 10);

        // Kartu 1: judul, catatan, tempat
        JScrollPane scCatatan = new JScrollPane(taDeskripsi);
        bening(scCatatan);
        scCatatan.setPreferredSize(new Dimension(100, 66));
        rowTempat = Baris.penuh(tfTempat);
        Kartu kartuIsi = new Kartu();
        kartuIsi.add(Baris.penuh(tfKegiatan));
        kartuIsi.add(Baris.penuh(scCatatan));
        kartuIsi.add(rowTempat);

        // Kartu 2: waktu & pengulangan
        rowSelesai = Baris.label("Selesai", spSelesai);
        rowUlang = Baris.label("Ulangi", cbUlang);
        rowBatasToggle = Baris.label("Hentikan pada tanggal", cbBatas);
        rowBatas = Baris.label("Sampai", spBatas);
        Kartu kartuWaktu = new Kartu();
        kartuWaktu.add(Baris.label("Mulai", spMulai));
        kartuWaktu.add(Baris.label(lblLama, cbLama));
        kartuWaktu.add(rowSelesai);
        kartuWaktu.add(rowUlang);
        kartuWaktu.add(rowBatasToggle);
        kartuWaktu.add(rowBatas);

        // Kartu 3: warna & notifikasi
        Kartu kartuTampil = new Kartu();
        kartuTampil.add(Baris.label("Warna", panelWarna));
        kartuTampil.add(Baris.label("Jangan beri notifikasi", cbSenyap));

        // Kartu 4: nada dering
        Baris rowNada = new Baris();
        rowNada.add(lbl("Nada dering", Font.PLAIN, 15, TEKS), BorderLayout.WEST);
        lblNada.setHorizontalAlignment(SwingConstants.RIGHT);
        rowNada.add(lblNada, BorderLayout.CENTER);
        JPanel tombolNada = new JPanel(new GridBagLayout());
        tombolNada.setOpaque(false);
        GridBagConstraints gn = new GridBagConstraints();
        gn.gridy = 0;
        gn.fill = GridBagConstraints.HORIZONTAL;
        gn.gridx = 0;
        gn.weightx = 1.45;
        gn.insets = new Insets(0, 0, 0, 6);
        tombolNada.add(btnPilihNada, gn);
        gn.gridx = 1;
        gn.weightx = 0.85;
        gn.insets = new Insets(0, 0, 0, 6);
        tombolNada.add(btnTesNada, gn);
        gn.gridx = 2;
        gn.weightx = 1.05;
        gn.insets = new Insets(0, 0, 0, 0);
        tombolNada.add(btnResetNada, gn);
        panelGelombang = new PanelGelombang(
                () -> {
                    if (sedangTesNada)
                        hentikanTesNada();
                },
                this::simpanPengaturan);
        rowGelombang = Baris.penuh(panelGelombang);
        rowGelombang.setVisible(false);

        Kartu kartuNada = new Kartu();
        kartuNada.add(rowNada);
        kartuNada.add(Baris.penuh(tombolNada));
        kartuNada.add(rowGelombang);

        kolomForm = new PanelGulir(null);
        kolomForm.setLayout(new BoxLayout(kolomForm, BoxLayout.Y_AXIS));
        kolomForm.setBorder(new EmptyBorder(0, 0, 0, 4));
        kolomForm.add(kartuIsi);
        kolomForm.add(Box.createVerticalStrut(12));
        kolomForm.add(kartuWaktu);
        kolomForm.add(Box.createVerticalStrut(12));
        kolomForm.add(kartuTampil);
        kolomForm.add(Box.createVerticalStrut(12));
        kolomForm.add(kartuNada);
        kolomForm.add(Box.createVerticalStrut(4));

        scForm = new JScrollPane(kolomForm);
        bening(scForm);

        JLabel tForm = lbl("Kegiatan Baru", Font.BOLD, 26, TEKS);
        tForm.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel sForm = lbl("Atur tugas atau event beserta alarmnya", Font.PLAIN, 14, TEKS2);
        sForm.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel atas = new JPanel();
        atas.setOpaque(false);
        atas.setLayout(new BoxLayout(atas, BoxLayout.Y_AXIS));
        atas.add(tForm);
        atas.add(Box.createVerticalStrut(2));
        atas.add(sForm);
        atas.add(Box.createVerticalStrut(14));
        atas.add(kapsul);
        atas.add(Box.createVerticalStrut(2));

        Kaca kiri = new Kaca(new BorderLayout(0, 12), 28, 12, 18, 140);
        kiri.add(atas, BorderLayout.NORTH);
        kiri.add(scForm, BorderLayout.CENTER);
        kiri.add(btnTambah, BorderLayout.SOUTH);
        kiri.setPreferredSize(new Dimension(468, 100));
        add(kiri, BorderLayout.WEST);

        // ----- DAFTAR + DETAIL (kanan) -----
        daftar.setCellRenderer(new RenderBaris());
        daftar.setOpaque(false);
        daftar.setFixedCellHeight(94);
        daftar.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        daftar.setBorder(new EmptyBorder(2, 0, 2, 2));
        daftar.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting())
                tampilDetail();
        });
        JScrollPane scDaftar = new JScrollPane(daftar);
        bening(scDaftar);

        // kepala: judul + tanggal (kiri), penyortiran + jam (kanan)
        JPanel teksKepala = new JPanel();
        teksKepala.setOpaque(false);
        teksKepala.setLayout(new BoxLayout(teksKepala, BoxLayout.Y_AXIS));
        lblJudul.setAlignmentX(Component.LEFT_ALIGNMENT);
        lblSub.setAlignmentX(Component.LEFT_ALIGNMENT);
        teksKepala.add(lblJudul);
        teksKepala.add(lblSub);

        JPanel pilUrut = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = hq(g0);
                int w = getWidth(), h = getHeight();
                g.setColor(modeGelap ? new Color(42, 44, 54, 195) : new Color(255, 255, 255, 175));
                g.fill(rr(0, 0, w, h, 10));
                g.setStroke(new BasicStroke(1f));
                g.setColor(modeGelap ? new Color(255, 255, 255, 36) : new Color(255, 255, 255, 225));
                g.draw(rr(.5f, .5f, w - 1, h - 1, 9.5f));
                g.setColor(modeGelap ? new Color(0, 0, 0, 75) : new Color(60, 60, 67, 22));
                g.draw(rr(-.5f, -.5f, w + 1, h + 1, 10.5f));
                g.dispose();
            }
        };
        pilUrut.setOpaque(false);
        pilUrut.setBorder(new EmptyBorder(1, 6, 1, 2));
        pilUrut.add(cbUrut, BorderLayout.CENTER);

        JPanel barisUrut = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        barisUrut.setOpaque(false);
        barisUrut.setAlignmentX(Component.RIGHT_ALIGNMENT);
        barisUrut.add(pilUrut);
        barisUrut.add(btnArahUrut);
        barisUrut.add(btnPengaturan);

        lblJam.setAlignmentX(Component.RIGHT_ALIGNMENT);
        lblJam.setBorder(new EmptyBorder(0, 0, 0, 6));

        JPanel kananKepala = new JPanel();
        kananKepala.setOpaque(false);
        kananKepala.setLayout(new BoxLayout(kananKepala, BoxLayout.Y_AXIS));
        kananKepala.add(Box.createVerticalStrut(4));
        kananKepala.add(barisUrut);
        kananKepala.add(Box.createVerticalStrut(4));
        kananKepala.add(lblJam);

        JPanel kepala = new JPanel(new BorderLayout(8, 0));
        kepala.setOpaque(false);
        kepala.setBorder(new EmptyBorder(6, 8, 4, 4));
        kepala.add(teksKepala, BorderLayout.WEST);
        kepala.add(kananKepala, BorderLayout.EAST);

        // banner peringatan awal (kaca berwarna)
        panelPeringatan = new Kaca(new BorderLayout(12, 0), 22, 8, 8, 190);
        panelPeringatan.tint = new Color(255, 149, 0, 40);
        panelPeringatan.tintGelap = new Color(255, 159, 10, 52);
        panelPeringatan.add(new Ikon(1, ORANYE, 34), BorderLayout.WEST);
        panelPeringatan.add(lblPeringatan, BorderLayout.CENTER);
        panelPeringatan.add(btnMatikan, BorderLayout.EAST);
        panelPeringatan.setAlignmentX(Component.LEFT_ALIGNMENT);
        panelPeringatan.setMaximumSize(new Dimension(Integer.MAX_VALUE, 84));
        panelPeringatan.setPreferredSize(new Dimension(100, 84));
        panelPeringatan.setVisible(false);

        // kartu detail (kaca)
        JPanel kepalaDetail = new JPanel(new BorderLayout(8, 0));
        kepalaDetail.setOpaque(false);
        kepalaDetail.add(lbl("Detail kegiatan", Font.BOLD, 18, TEKS), BorderLayout.WEST);
        JPanel tombolDetail = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        tombolDetail.setOpaque(false);
        tombolDetail.add(btnNotif);
        tombolDetail.add(btnHapus);
        kepalaDetail.add(tombolDetail, BorderLayout.EAST);

        isiDetail.setBorder(new EmptyBorder(2, 0, 2, 6));
        bening(scDetail);
        Kaca kartuDetail = new Kaca(new BorderLayout(0, 8), 24, 10, 14, 150);
        kartuDetail.add(kepalaDetail, BorderLayout.NORTH);
        kartuDetail.add(scDetail, BorderLayout.CENTER);
        kartuDetail.setAlignmentX(Component.LEFT_ALIGNMENT);
        kartuDetail.setPreferredSize(new Dimension(100, 290));
        kartuDetail.setMaximumSize(new Dimension(Integer.MAX_VALUE, 290));

        JPanel bawahKanan = new JPanel();
        bawahKanan.setOpaque(false);
        bawahKanan.setLayout(new BoxLayout(bawahKanan, BoxLayout.Y_AXIS));
        bawahKanan.add(panelPeringatan);
        bawahKanan.add(kartuDetail);

        JPanel kanan = new JPanel(new BorderLayout(0, 6));
        kanan.setOpaque(false);
        kanan.add(kepala, BorderLayout.NORTH);
        kanan.add(scDaftar, BorderLayout.CENTER);
        kanan.add(bawahKanan, BorderLayout.SOUTH);
        add(kanan, BorderLayout.CENTER);

        // ----- AKSI -----
        rbTugas.addActionListener(e -> perbaruiForm());
        rbEvent.addActionListener(e -> perbaruiForm());
        cbUlang.addActionListener(e -> perbaruiForm());
        cbBatas.addActionListener(e -> perbaruiForm());
        cbLama.addActionListener(e -> {
            if (cbLama.isSelected()) {
                try {
                    spMulai.commitEdit();
                } catch (Exception ignore) {
                }
                Date mulai = (Date) spMulai.getValue();
                spSelesai.setValue(new Date(mulai.getTime() + 24L * 3600 * 1000));
            }
            perbaruiForm();
        });

        btnTambah.addActionListener(e -> simpan());
        tfKegiatan.addActionListener(e -> simpan());
        ((JSpinner.DefaultEditor) spMulai.getEditor()).getTextField()
                .addActionListener(e -> simpan());

        btnHapus.addActionListener(e -> {
            int i = daftar.getSelectedIndex();
            if (i >= 0) {
                Pengingat p = model.get(i);
                if (konfirmasiHapus && !DialogApple.konfirmasi(this, "Hapus kegiatan?",
                        "Kegiatan \"" + p.kegiatan + "\" akan dihapus dari daftar.", "Hapus", MERAH)) {
                    return;
                }
                model.remove(i);
                simpanKeFile();
                tampilDetail();
            }
        });

        btnNotif.addActionListener(e -> {
            Pengingat p = daftar.getSelectedValue();
            if (p == null)
                return;
            p.notif = !p.notif;
            simpanKeFile();
            tampilDetail();
            daftar.repaint();
        });

        btnMatikan.addActionListener(e -> {
            for (Pengingat p : menjelang)
                p.dimatikan = true;
            menjelang = new ArrayList<>();
            stopSemua();
            sembunyiPeringatan();
        });

        btnPilihNada.addActionListener(e -> pilihNada());
        btnTesNada.addActionListener(e -> {
            if (sedangTesNada) {
                hentikanTesNada();
            } else {
                mulaiTesNada();
            }
        });
        btnResetNada.addActionListener(e -> {
            hentikanTesNada();
            fileDering = null;
            trimAwal = 0.0;
            trimAkhir = 1.0;
            perbaruiPreviewGelombang(null);
            simpanPengaturan();
            perbaruiLabelNada();
        });

        cbUrut.addActionListener(e -> urutkanDaftar());
        btnArahUrut.addActionListener(e -> {
            btnArahUrut.balik();
            urutkanDaftar();
        });
        btnPengaturan.addActionListener(e -> bukaPengaturan());

        muatPengaturan();
        terapkanTema(null);
        if (jalanDiLatar)
            pasangTray();
        muatDariFile();
        urutkanDaftar();
        perbaruiForm();
        tampilDetail();
        perbaruiKepala();

        new Timer(250, e -> {
            if (isVisible())
                daftar.repaint();
            if (!sedangTesNada && !"Tes Nada".equals(btnTesNada.getText())) {
                btnTesNada.setText("Tes Nada");
                if (panelGelombang != null)
                    panelGelombang.repaint();
            }
            cekWaktu();
            perbaruiKepala();
        }).start();
    }

    // ================== LATAR BELAKANG, TRAY & STARTUP ==================
    boolean trayAktif() {
        return trayIcon != null;
    }

    private boolean pasangTray() {
        if (trayIcon != null)
            return true;
        if (!SystemTray.isSupported())
            return false;
        try {
            SystemTray st = SystemTray.getSystemTray();
            Dimension uk = st.getTrayIconSize();
            int sisi = Math.max(32, Math.max(uk.width, uk.height) * 2);
            PopupMenu menu = new PopupMenu();
            MenuItem miBuka = new MenuItem("Buka Pengingat");
            miBuka.addActionListener(e -> SwingUtilities.invokeLater(this::tampilkanJendela));
            MenuItem miAtur = new MenuItem("Pengaturan...");
            miAtur.addActionListener(e -> SwingUtilities.invokeLater(() -> {
                tampilkanJendela();
                bukaPengaturan();
            }));
            MenuItem miKeluar = new MenuItem("Keluar");
            miKeluar.addActionListener(e -> SwingUtilities.invokeLater(this::keluarAplikasi));
            menu.add(miBuka);
            menu.add(miAtur);
            menu.addSeparator();
            menu.add(miKeluar);

            TrayIcon ti = new TrayIcon(buatIkonJam(sisi), "Aplikasi Pengingat", menu);
            ti.setImageAutoSize(true);
            ti.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (SwingUtilities.isLeftMouseButton(e)) {
                        SwingUtilities.invokeLater(AplikasiPengingat.this::tampilkanJendela);
                    }
                }
            });
            st.add(ti);
            trayIcon = ti;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void lepasTray() {
        if (trayIcon != null) {
            try {
                SystemTray.getSystemTray().remove(trayIcon);
            } catch (Exception ignore) {
            }
            trayIcon = null;
        }
    }

    private void tampilkanJendela() {
        if (!isVisible())
            setVisible(true);
        if ((getExtendedState() & Frame.ICONIFIED) != 0) {
            setExtendedState(getExtendedState() & ~Frame.ICONIFIED);
        }
        toFront();
        requestFocus();
    }

    private void tutupJendela() {
        if (jalanDiLatar && pasangTray()) {
            setVisible(false);
            if (!sudahInfoLatar) {
                sudahInfoLatar = true;
                trayIcon.displayMessage("Aplikasi Pengingat",
                        "Tetap berjalan di latar belakang. Klik ikon jam di tray untuk membuka kembali.",
                        TrayIcon.MessageType.INFO);
            }
        } else {
            keluarAplikasi();
        }
    }

    private void keluarAplikasi() {
        stopSemua();
        lepasTray();
        dispose();
        System.exit(0);
    }

    private static Path fileStartup() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            if (appData == null || appData.isEmpty()) {
                appData = Paths.get(System.getProperty("user.home"), "AppData", "Roaming").toString();
            }
            return Paths.get(appData, "Microsoft", "Windows", "Start Menu", "Programs", "Startup",
                    "AplikasiPengingat.vbs");
        } else if (os.contains("mac")) {
            return Paths.get(System.getProperty("user.home"), "Library", "LaunchAgents",
                    "com.aplikasipengingat.plist");
        }
        return Paths.get(System.getProperty("user.home"), ".config", "autostart",
                "aplikasi-pengingat.desktop");
    }

    private static String perintahStartup(Path cwd, boolean windows) {
        String home = System.getProperty("java.home", "");
        Path javaBin = Paths.get(home, "bin", windows ? "javaw.exe" : "java");
        String exe = Files.exists(javaBin) ? javaBin.toString() : (windows ? "javaw" : "java");

        Path sumberKode = null;
        try {
            java.security.CodeSource cs = AplikasiPengingat.class.getProtectionDomain().getCodeSource();
            if (cs != null && cs.getLocation() != null) {
                sumberKode = Paths.get(cs.getLocation().toURI()).toAbsolutePath().normalize();
            }
        } catch (Exception ignore) {
        }

        if (sumberKode != null && Files.isRegularFile(sumberKode)
                && sumberKode.toString().toLowerCase().endsWith(".jar")) {
            return "\"" + exe + "\" -jar \"" + sumberKode + "\" --startup";
        }
        Path fileJava = cwd.resolve("AplikasiPengingat.java");
        if (Files.exists(fileJava)) {
            return "\"" + exe + "\" \"" + fileJava + "\" --startup";
        }
        if (sumberKode != null && Files.isDirectory(sumberKode)) {
            return "\"" + exe + "\" -cp \"" + sumberKode + "\" AplikasiPengingat --startup";
        }
        return "\"" + exe + "\" -cp \"" + cwd + "\" AplikasiPengingat --startup";
    }

    private boolean terapkanOtomatisMulai(boolean aktif, boolean tampilGalat) {
        Path target = fileStartup();
        try {
            if (!aktif) {
                Files.deleteIfExists(target);
                return true;
            }
            Files.createDirectories(target.getParent());
            Path cwd = Paths.get("").toAbsolutePath().normalize();
            String os = System.getProperty("os.name", "").toLowerCase();
            if (os.contains("win")) {
                String cmd = perintahStartup(cwd, true).replace("\"", "\"\"");
                String dir = cwd.toString().replace("\"", "\"\"");
                String vbs = "Set sh = CreateObject(\"WScript.Shell\")\r\n"
                        + "sh.CurrentDirectory = \"" + dir + "\"\r\n"
                        + "sh.Run \"" + cmd + "\", 0, False\r\n";
                Files.write(target, vbs.getBytes(StandardCharsets.UTF_8));
            } else if (os.contains("mac")) {
                String cmd = perintahStartup(cwd, false);
                String plist = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                        + "<!DOCTYPE plist PUBLIC \"-//Apple//DTD PLIST 1.0//EN\" \"http://www.apple.com/DTDs/PropertyList-1.0.dtd\">\n"
                        + "<plist version=\"1.0\"><dict>\n"
                        + "  <key>Label</key><string>com.aplikasipengingat</string>\n"
                        + "  <key>WorkingDirectory</key><string>" + Pengingat.h(cwd.toString()) + "</string>\n"
                        + "  <key>ProgramArguments</key><array><string>/bin/sh</string><string>-c</string>"
                        + "<string>" + Pengingat.h(cmd) + "</string></array>\n"
                        + "  <key>RunAtLoad</key><true/>\n"
                        + "</dict></plist>\n";
                Files.write(target, plist.getBytes(StandardCharsets.UTF_8));
            } else {
                String cmd = perintahStartup(cwd, false);
                String desktop = "[Desktop Entry]\nType=Application\nName=Aplikasi Pengingat\n"
                        + "Path=" + cwd + "\nExec=" + cmd + "\nX-GNOME-Autostart-enabled=true\n";
                Files.write(target, desktop.getBytes(StandardCharsets.UTF_8));
            }
            return true;
        } catch (Exception e) {
            if (tampilGalat) {
                galat("Gagal mengatur startup",
                        "Tidak dapat mengatur jalankan otomatis saat PC dinyalakan:\n" + e.getMessage());
            }
            return false;
        }
    }

    // ================== DIALOG PENGATURAN ==================
    private static JLabel judulBagian(String teks) {
        JLabel l = lbl(teks, Font.BOLD, 11.5f, TEKS3);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        l.setBorder(new EmptyBorder(4, 14, 4, 4));
        return l;
    }

    private JDialog buatDialogPengaturan() {
        JDialog d = new JDialog(this, "Pengaturan", Dialog.ModalityType.APPLICATION_MODAL);
        d.setIconImages(daftarIkonAplikasi());
        boolean kaca = DialogApple.dukungKaca();
        if (kaca) {
            d.setUndecorated(true);
            d.setBackground(new Color(0, 0, 0, 0));
        }

        Kaca wadah = new Kaca(new BorderLayout(0, 12), kaca ? 26 : 0, kaca ? 18 : 0, 20, 242);
        wadah.solid = !kaca;
        wadah.tint = new Color(234, 240, 249, 115);
        wadah.tintGelap = new Color(16, 18, 26, 125);

        // Kepala pengaturan (bisa digeser dengan mouse saat undecorated)
        JPanel kepala = new JPanel(new BorderLayout(12, 0));
        kepala.setOpaque(false);
        Ikon ikonGir = new Ikon(3, BIRU, 42);
        JPanel teksAtas = new JPanel();
        teksAtas.setOpaque(false);
        teksAtas.setLayout(new BoxLayout(teksAtas, BoxLayout.Y_AXIS));
        JLabel tJudul = lbl("Pengaturan", Font.BOLD, 21, TEKS);
        tJudul.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel tSub = lbl("Sistem latar belakang, alarm, dan tampilan", Font.PLAIN, 13, TEKS2);
        tSub.setAlignmentX(Component.LEFT_ALIGNMENT);
        teksAtas.add(tJudul);
        teksAtas.add(tSub);
        kepala.add(ikonGir, BorderLayout.WEST);
        kepala.add(teksAtas, BorderLayout.CENTER);
        if (kaca) {
            final Point[] geser = { null };
            MouseAdapter drag = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    geser[0] = e.getPoint();
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (geser[0] != null) {
                        Point p = e.getLocationOnScreen();
                        d.setLocation(p.x - geser[0].x, p.y - geser[0].y);
                    }
                }
            };
            kepala.addMouseListener(drag);
            kepala.addMouseMotionListener(drag);
            kepala.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }

        // --- Bagian 1: SISTEM ---
        Saklar swLatar = new Saklar();
        swLatar.setAwal(jalanDiLatar);
        swLatar.setToolTipText("Tetap berjalan di system tray meskipun jendela aplikasi ditutup");
        swLatar.addActionListener(e -> {
            jalanDiLatar = swLatar.isSelected();
            if (jalanDiLatar) {
                if (!pasangTray()) {
                    jalanDiLatar = false;
                    swLatar.setAwal(false);
                    galat("Tidak didukung", "System tray tidak didukung pada perangkat ini.");
                }
            } else {
                lepasTray();
            }
            simpanPengaturan();
        });

        Saklar swStartup = new Saklar();
        swStartup.setAwal(otomatisMulai);
        swStartup.setToolTipText("Jalankan Aplikasi Pengingat secara otomatis saat PC baru dinyalakan");
        swStartup.addActionListener(e -> {
            boolean mau = swStartup.isSelected();
            if (terapkanOtomatisMulai(mau, true)) {
                otomatisMulai = mau;
                simpanPengaturan();
            } else {
                swStartup.setAwal(otomatisMulai);
            }
        });

        Kartu kartuSistem = new Kartu();
        kartuSistem.add(Baris.label("Berjalan di latar belakang", swLatar));
        kartuSistem.add(Baris.label("Mulai saat PC dinyalakan", swStartup));

        // --- Bagian 2: ALARM & NOTIFIKASI ---
        Pilihan cbPeringatan = new Pilihan(OPSI_PERINGATAN, 14f, 130);
        cbPeringatan.setSelectedIndex(idxPeringatanAwal);
        cbPeringatan.addActionListener(e -> {
            idxPeringatanAwal = cbPeringatan.getSelectedIndex();
            simpanPengaturan();
        });

        Saklar swSuaraAwal = new Saklar();
        swSuaraAwal.setAwal(suaraPeringatanAwal);
        swSuaraAwal.addActionListener(e -> {
            suaraPeringatanAwal = swSuaraAwal.isSelected();
            simpanPengaturan();
        });

        Pilihan cbSnooze = new Pilihan(OPSI_SNOOZE, 14f, 130);
        cbSnooze.setSelectedIndex(idxSnooze);
        cbSnooze.addActionListener(e -> {
            idxSnooze = cbSnooze.getSelectedIndex();
            simpanPengaturan();
        });

        Saklar swAtas = new Saklar();
        swAtas.setAwal(alarmSelaluDiAtas);
        swAtas.addActionListener(e -> {
            alarmSelaluDiAtas = swAtas.isSelected();
            simpanPengaturan();
        });

        Kartu kartuAlarm = new Kartu();
        kartuAlarm.add(Baris.label("Peringatan awal", cbPeringatan));
        kartuAlarm.add(Baris.label("Suara peringatan awal", swSuaraAwal));
        kartuAlarm.add(Baris.label("Durasi tunda (Snooze)", cbSnooze));
        kartuAlarm.add(Baris.label("Popup alarm selalu di atas", swAtas));

        // --- Bagian 3: TAMPILAN & UMUM ---
        Pilihan cbTema = new Pilihan(OPSI_TEMA, 14f, 148);
        cbTema.setSelectedIndex(modeGelap ? 1 : 0);
        cbTema.addActionListener(e -> {
            terapkanPalet(cbTema.getSelectedIndex() == 1);
            terapkanTema(d);
            simpanPengaturan();
        });

        Pilihan cbFormatJam = new Pilihan(OPSI_FORMAT_JAM, 14f, 130);
        cbFormatJam.setSelectedIndex(format12Jam ? 1 : 0);
        cbFormatJam.addActionListener(e -> {
            format12Jam = cbFormatJam.getSelectedIndex() == 1;
            perbaruiKepala();
            simpanPengaturan();
        });

        Saklar swDetik = new Saklar();
        swDetik.setAwal(tampilDetik);
        swDetik.addActionListener(e -> {
            tampilDetik = swDetik.isSelected();
            perbaruiKepala();
            simpanPengaturan();
        });

        Saklar swKonfHapus = new Saklar();
        swKonfHapus.setAwal(konfirmasiHapus);
        swKonfHapus.addActionListener(e -> {
            konfirmasiHapus = swKonfHapus.isSelected();
            simpanPengaturan();
        });

        Kartu kartuUmum = new Kartu();
        kartuUmum.add(Baris.label("Tema tampilan", cbTema));
        kartuUmum.add(Baris.label("Format jam", cbFormatJam));
        kartuUmum.add(Baris.label("Tampilkan detik pada jam", swDetik));
        kartuUmum.add(Baris.label("Konfirmasi sebelum menghapus", swKonfHapus));

        PanelGulir isi = new PanelGulir(null);
        isi.setLayout(new BoxLayout(isi, BoxLayout.Y_AXIS));
        isi.setBorder(new EmptyBorder(0, 0, 0, 4));
        isi.add(judulBagian("SISTEM"));
        isi.add(kartuSistem);
        isi.add(Box.createVerticalStrut(10));
        isi.add(judulBagian("ALARM & NOTIFIKASI"));
        isi.add(kartuAlarm);
        isi.add(Box.createVerticalStrut(10));
        isi.add(judulBagian("TAMPILAN & UMUM"));
        isi.add(kartuUmum);
        isi.add(Box.createVerticalStrut(4));

        JScrollPane sc = new JScrollPane(isi);
        bening(sc);
        sc.setPreferredSize(new Dimension(430, 560));

        // Footer: Keluar Aplikasi (kiri) + Selesai (kanan)
        Tombol btnKeluar = new Tombol("Keluar Aplikasi", Tombol.Gaya.TINT, MERAH, 40, 13, 13.5f, 16);
        btnKeluar.addActionListener(e -> {
            d.dispose();
            keluarAplikasi();
        });
        Tombol btnSelesai = new Tombol("Selesai", Tombol.Gaya.UTAMA, BIRU, 40, 13, 14f, 24);
        btnSelesai.addActionListener(e -> d.dispose());

        JPanel bawah = new JPanel(new BorderLayout(10, 0));
        bawah.setOpaque(false);
        bawah.add(btnKeluar, BorderLayout.WEST);
        bawah.add(btnSelesai, BorderLayout.EAST);

        wadah.add(kepala, BorderLayout.NORTH);
        wadah.add(sc, BorderLayout.CENTER);
        wadah.add(bawah, BorderLayout.SOUTH);

        d.setContentPane(wadah);
        d.getRootPane().setDefaultButton(btnSelesai);
        d.getRootPane().registerKeyboardAction(e -> d.dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        d.setResizable(false);
        d.pack();
        d.setLocationRelativeTo(this);
        return d;
    }

    private void terapkanTema(Window ekstra) {
        perbaruiWarnaPohon(this);
        if (ekstra != null)
            perbaruiWarnaPohon(ekstra);
        daftar.repaint();
        tampilDetail();
        repaint();
        if (ekstra != null)
            ekstra.repaint();
    }

    private void bukaPengaturan() {
        buatDialogPengaturan().setVisible(true);
    }

    // ================== KEPALA & PERINGATAN ==================
    private void perbaruiKepala() {
        String pola = format12Jam
                ? (tampilDetik ? "hh:mm:ss a" : "hh:mm a")
                : (tampilDetik ? "HH:mm:ss" : "HH:mm");
        String jam = LocalTime.now().format(DateTimeFormatter.ofPattern(pola, Locale.US));
        if (!jam.equals(lblJam.getText()))
            lblJam.setText(jam);
        String sub = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", ID))
                + "  ·  " + model.size() + " kegiatan";
        if (!sub.equals(lblSub.getText()))
            lblSub.setText(sub);
    }

    private void tampilPeringatan(String teks) {
        lblPeringatan.setText(teks);
        if (!panelPeringatan.isVisible()) {
            panelPeringatan.setVisible(true);
            panelPeringatan.getParent().revalidate();
        }
    }

    private void sembunyiPeringatan() {
        lblPeringatan.setText(" ");
        if (panelPeringatan.isVisible()) {
            panelPeringatan.setVisible(false);
            panelPeringatan.getParent().revalidate();
        }
    }

    // ================== PENYORTIRAN ==================
    private void urutkanDaftar() {
        int n = model.size();
        if (n <= 1)
            return;
        Pengingat dipilih = daftar.getSelectedValue();
        List<Pengingat> sementara = Collections.list(model.elements());
        int mode = cbUrut.getSelectedIndex();
        boolean naik = btnArahUrut.isNaik();
        sementara.sort((a, b) -> {
            int cmp;
            if (mode == 1) { // Terbaru ditambahkan
                cmp = Long.compare(b.urutanTambah, a.urutanTambah);
            } else if (mode == 2) { // Abjad (A-Z)
                cmp = a.kegiatan.compareToIgnoreCase(b.kegiatan);
                if (cmp == 0)
                    cmp = a.kegiatan.compareTo(b.kegiatan);
            } else { // Berdasarkan deadline (default)
                cmp = a.akhir().compareTo(b.akhir());
                if (cmp == 0)
                    cmp = a.mulai.compareTo(b.mulai);
            }
            if (!naik)
                cmp = -cmp;
            if (cmp == 0)
                cmp = Long.compare(a.urutanTambah, b.urutanTambah);
            return cmp;
        });
        model.clear();
        for (Pengingat p : sementara)
            model.addElement(p);
        if (dipilih != null) {
            int idx = model.indexOf(dipilih);
            if (idx >= 0) {
                daftar.setSelectedIndex(idx);
                daftar.ensureIndexIsVisible(idx);
            }
        }
    }

    // ================== FORM ==================
    private void perbaruiForm() {
        boolean ev = rbEvent.isSelected();
        lblLama.setText(ev ? "Berlangsung lama" : "Deadline");
        tfTempat.setEnabled(ev);
        cbUlang.setEnabled(ev);
        boolean ulang = ev && cbUlang.getSelectedIndex() > 0;
        cbBatas.setEnabled(ulang);
        spBatas.setEnabled(ulang && cbBatas.isSelected());
        spSelesai.setEnabled(cbLama.isSelected());

        // tampilkan hanya baris yang relevan
        rowTempat.setVisible(ev);
        rowUlang.setVisible(ev);
        rowSelesai.setVisible(cbLama.isSelected());
        rowBatasToggle.setVisible(ulang);
        rowBatas.setVisible(ulang && cbBatas.isSelected());
        if (kolomForm != null) {
            kolomForm.revalidate();
            kolomForm.repaint();
        }
    }

    private void setWarna(Color c) {
        warnaDipilih = c;
        panelWarna.repaint();
    }

    private void simpan() {
        String kegiatan = tfKegiatan.getText().trim();
        if (kegiatan.isEmpty()) {
            info("Judul masih kosong", "Isi nama kegiatan dulu.");
            tfKegiatan.requestFocus();
            return;
        }

        try {
            spMulai.commitEdit();
            if (cbLama.isSelected())
                spSelesai.commitEdit();
            if (spBatas.isEnabled())
                spBatas.commitEdit();
        } catch (java.text.ParseException ex) {
            info("Format tidak valid", "Format tanggal/jam tidak valid.");
            return;
        }

        LocalDateTime mulai = ke((Date) spMulai.getValue());
        if (!mulai.isAfter(LocalDateTime.now())) {
            info("Waktu sudah lewat", "Waktu mulai sudah lewat.");
            return;
        }

        LocalDateTime selesai = null;
        if (cbLama.isSelected()) {
            selesai = ke((Date) spSelesai.getValue());
            if (!selesai.isAfter(mulai)) {
                info("Waktu tidak sesuai", "Waktu selesai harus setelah waktu mulai.");
                return;
            }
        }

        boolean ev = rbEvent.isSelected();
        int ulang = ev ? cbUlang.getSelectedIndex() : 0;
        LocalDate batas = null;
        if (ulang > 0 && cbBatas.isSelected()) {
            batas = ke((Date) spBatas.getValue()).toLocalDate();
            if (batas.isBefore(mulai.toLocalDate())) {
                info("Batas tidak sesuai", "Batas ulangi harus setelah tanggal mulai.");
                return;
            }
        }

        Pengingat p = new Pengingat();
        p.event = ev;
        p.kegiatan = kegiatan;
        p.deskripsi = taDeskripsi.getText().trim();
        p.tempat = ev ? tfTempat.getText().trim() : "";
        p.mulai = mulai;
        p.selesai = selesai;
        p.ulangi = ulang;
        p.batasUlang = batas;
        p.warna = warnaDipilih;
        p.notif = !cbSenyap.isSelected();
        p.urutanTambah = ++penghitungTambah;

        model.addElement(p);
        urutkanDaftar();
        simpanKeFile();
        int idx = model.indexOf(p);
        if (idx >= 0) {
            daftar.setSelectedIndex(idx);
            daftar.ensureIndexIsVisible(idx);
        }

        tfKegiatan.setText("");
        taDeskripsi.setText("");
        tfTempat.setText("");
        tfKegiatan.requestFocus();
    }

    private static void barisDetail(JPanel p, int y, String kunci, String nilai) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = y;
        c.anchor = GridBagConstraints.NORTHWEST;
        c.insets = new Insets(3, 0, 3, 14);
        c.gridx = 0;
        JLabel k = lbl(kunci, Font.PLAIN, 13, TEKS3);
        k.setPreferredSize(new Dimension(84, k.getPreferredSize().height));
        p.add(k, c);
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(3, 0, 3, 0);
        p.add(lbl(nilai, Font.PLAIN, 14, TEKS), c);
    }

    private void tampilDetail() {
        Pengingat p = daftar.getSelectedValue();
        btnHapus.setEnabled(p != null);
        btnNotif.setEnabled(p != null);
        if (p == null || p.notif) {
            btnNotif.setText("Matikan Notifikasi");
            btnNotif.setWarna(MERAH);
        } else {
            btnNotif.setText("Nyalakan Notifikasi");
            btnNotif.setWarna(HIJAU);
        }
        btnNotif.revalidate();
        isiDetail.removeAll();
        GridBagConstraints c = new GridBagConstraints();

        if (p == null) {
            JLabel l = lbl("Pilih satu kegiatan di daftar untuk melihat detail dan deskripsinya.",
                    Font.PLAIN, 14, TEKS3);
            l.setHorizontalAlignment(SwingConstants.CENTER);
            c.gridx = 0;
            c.gridy = 0;
            c.weightx = 1;
            c.weighty = 1;
            c.fill = GridBagConstraints.BOTH;
            isiDetail.add(l, c);
        } else {
            int y = 0;
            // judul dengan titik warna
            JPanel judul = new JPanel(new BorderLayout(10, 0));
            judul.setOpaque(false);
            JComponent titik = new JComponent() {
                @Override
                protected void paintComponent(Graphics g0) {
                    Graphics2D g = hq(g0);
                    g.setColor(p.warna);
                    g.fill(new Ellipse2D.Float(0, 0, 14, 14));
                    g.dispose();
                }
            };
            titik.setPreferredSize(new Dimension(14, 20));
            JPanel titikWrap = new JPanel(new GridBagLayout());
            titikWrap.setOpaque(false);
            titikWrap.add(titik);
            judul.add(titikWrap, BorderLayout.WEST);
            judul.add(lbl(p.kegiatan, Font.BOLD, 19, TEKS), BorderLayout.CENTER);
            c.gridx = 0;
            c.gridy = y++;
            c.gridwidth = 2;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            c.insets = new Insets(2, 0, 8, 0);
            isiDetail.add(judul, c);
            c.gridwidth = 1;

            barisDetail(isiDetail, y++, "Jenis", p.event ? "Event" : "Tugas");
            if (p.event && !p.tempat.isEmpty())
                barisDetail(isiDetail, y++, "Tempat", p.tempat);
            barisDetail(isiDetail, y++, "Mulai", p.mulai.format(FMT));
            if (p.selesai != null) {
                barisDetail(isiDetail, y++, "Selesai", p.selesai.format(FMT) + "  ("
                        + Pengingat.formatDurasi(Duration.between(p.mulai, p.selesai)) + ")");
            }
            if (p.ulangi > 0) {
                String u = ULANG[p.ulangi];
                if (p.batasUlang != null)
                    u += ", sampai " + p.batasUlang.format(FMT_TGL);
                barisDetail(isiDetail, y++, "Ulangi", u);
            }
            barisDetail(isiDetail, y++, "Notifikasi", p.notif ? "Aktif" : "Dimatikan");

            JTextArea desk = new JTextArea(p.deskripsi.isEmpty() ? "(tidak ada deskripsi)" : p.deskripsi);
            desk.setEditable(false);
            desk.setOpaque(false);
            desk.setLineWrap(true);
            desk.setWrapStyleWord(true);
            desk.setBorder(null);
            desk.setFont(f(Font.PLAIN, 14));
            desk.setForeground(p.deskripsi.isEmpty() ? TEKS3 : TEKS);
            desk.putClientProperty("peranTeks", p.deskripsi.isEmpty() ? 3 : 1);
            GridBagConstraints d = new GridBagConstraints();
            d.gridx = 0;
            d.gridy = y++;
            d.gridwidth = 2;
            d.weightx = 1;
            d.fill = GridBagConstraints.HORIZONTAL;
            d.anchor = GridBagConstraints.NORTHWEST;
            d.insets = new Insets(8, 0, 0, 0);
            isiDetail.add(lbl("Deskripsi", Font.PLAIN, 13, TEKS3), new GridBagConstraints(0, y - 1, 2, 1, 1, 0,
                    GridBagConstraints.NORTHWEST, GridBagConstraints.NONE, new Insets(8, 0, 0, 0), 0, 0));
            d.gridy = y++;
            d.insets = new Insets(2, 0, 0, 0);
            isiDetail.add(desk, d);

            GridBagConstraints isi = new GridBagConstraints();
            isi.gridy = y;
            isi.weighty = 1;
            isiDetail.add(new JPanel() {
                {
                    setOpaque(false);
                }
            }, isi);
        }
        isiDetail.revalidate();
        isiDetail.repaint();
        SwingUtilities.invokeLater(() -> scDetail.getVerticalScrollBar().setValue(0));
    }

    // ================== PENGECEKAN WAKTU ==================
    private void cekWaktu() {
        boolean berubah = false;
        List<Pengingat> dekat = new ArrayList<>();
        List<Pengingat> berbunyi = new ArrayList<>();
        List<String> pesan = new ArrayList<>();
        long batasMs = DETIK_PERINGATAN[idxPeringatanAwal] * 1000L;

        for (Pengingat p : Collections.list(model.elements())) {
            LocalDateTime now = LocalDateTime.now();
            long ms = Duration.between(now, p.mulai).toMillis();
            boolean aktif = p.notif && !p.dimatikan;

            if (!p.sudahBunyi) {
                if (ms <= 0) {
                    // WAKTU TIBA
                    p.sudahBunyi = true;
                    berubah = true;
                    if (aktif) {
                        berbunyi.add(p);
                        pesan.add("Waktunya: " + p.kegiatan
                                + (p.tempat.isEmpty() ? "" : "\nTempat: " + p.tempat)
                                + "\n" + p.mulai.format(FMT));
                    }
                } else if (aktif && batasMs > 0 && ms <= batasMs) {
                    dekat.add(p);
                    if (suaraPeringatanAwal) {
                        if (ms <= 5000 && !p.warn5) {
                            p.warn5 = true;
                            p.warn10 = true;
                            mainkanNada(900, 200, 3, 100); // 5 detik: 3 nada cepat
                        } else if (ms > 5000 && !p.warn10) {
                            p.warn10 = true;
                            mainkanNada(700, 300, 1, 0); // peringatan awal: 1 nada
                        }
                    }
                }
            }

            // Setelah kegiatan berakhir: pindah ke jadwal berikutnya jika diulang
            if (p.sudahBunyi && !now.isBefore(p.akhir())) {
                LocalDateTime lama = p.mulai;
                p.kejarWaktu();
                if (!lama.equals(p.mulai))
                    berubah = true;
            }
        }

        // Banner + tombol "Matikan Alarm" selama periode peringatan awal
        menjelang = dekat;
        if (dekat.isEmpty()) {
            sembunyiPeringatan();
        } else {
            Pengingat t = dekat.get(0);
            for (Pengingat x : dekat) {
                if (x.mulai.isBefore(t.mulai))
                    t = x;
            }
            long detik = (long) Math.ceil(
                    Duration.between(LocalDateTime.now(), t.mulai).toMillis() / 1000.0);
            if (detik < 1)
                detik = 1;
            String sisaTeks = detik >= 60
                    ? (detik / 60) + " mnt " + (detik % 60) + " dtk lagi: "
                    : detik + " detik lagi: ";
            tampilPeringatan(sisaTeks + t.kegiatan);
        }

        if (berubah) {
            urutkanDaftar();
            simpanKeFile();
            tampilDetail();
        }

        if (!pesan.isEmpty()) {
            sembunyiPeringatan();
            bunyiWaktuHabis();
            final String teks = String.join("\n\n", pesan);
            final int menitTunda = MENIT_SNOOZE[idxSnooze];
            if (trayIcon != null && !isVisible()) {
                trayIcon.displayMessage("Pengingat", teks, TrayIcon.MessageType.INFO);
            }
            SwingUtilities.invokeLater(() -> {
                DialogApple.tampilAlarm(isVisible() ? this : null, "Pengingat", teks, 1,
                        alarmSelaluDiAtas, menitTunda, () -> {
                            LocalDateTime baru = LocalDateTime.now().plusMinutes(menitTunda).withNano(0);
                            for (Pengingat x : berbunyi) {
                                Duration dur = x.selesai != null ? Duration.between(x.mulai, x.selesai) : null;
                                x.mulai = baru;
                                x.selesai = dur != null ? baru.plus(dur) : null;
                                x.sudahBunyi = false;
                                x.warn10 = false;
                                x.warn5 = false;
                                x.dimatikan = false;
                            }
                            urutkanDaftar();
                            simpanKeFile();
                            tampilDetail();
                            daftar.repaint();
                        });
                stopSemua(); // menekan OK atau Tunda juga menghentikan suara
            });
        }
    }

    // ================== SUARA ==================
    static volatile int generasi = 0;
    static final List<DataLine> suaraAktif = Collections.synchronizedList(new ArrayList<>());

    // Hentikan semua suara yang sedang diputar
    static void stopSemua() {
        generasi++;
        posisiPutar = -1.0;
        sedangTesNada = false;
        final List<DataLine> salinan;
        synchronized (suaraAktif) {
            salinan = new ArrayList<>(suaraAktif);
            suaraAktif.clear();
        }
        new Thread(() -> {
            for (DataLine l : salinan) {
                try {
                    l.stop();
                    l.close();
                } catch (Exception ignore) {
                }
            }
        }).start();
    }

    private void hentikanTesNada() {
        stopSemua();
        btnTesNada.setText("Tes Nada");
        if (panelGelombang != null)
            panelGelombang.repaint();
    }

    private void mulaiTesNada() {
        stopSemua();
        sedangTesNada = true;
        btnTesNada.setText("Hentikan");
        Runnable saatSelesai = () -> SwingUtilities.invokeLater(() -> {
            if (!sedangTesNada)
                btnTesNada.setText("Tes Nada");
            if (panelGelombang != null)
                panelGelombang.repaint();
        });
        Runnable saatProgres = () -> SwingUtilities.invokeLater(() -> {
            if (panelGelombang != null)
                panelGelombang.repaint();
        });
        if (fileDering != null && Files.exists(Paths.get(fileDering))) {
            mainkanFile(fileDering, trimAwal, trimAkhir, saatProgres, saatSelesai);
        } else {
            mainkanMelodi(MELODI_HZ, MELODI_MS, saatSelesai);
        }
    }

    // Nada saat waktu habis: pakai potongan file pilihan user jika ada, kalau tidak
    // pakai melodi
    static void bunyiWaktuHabis() {
        if (fileDering != null && Files.exists(Paths.get(fileDering))) {
            mainkanFile(fileDering, trimAwal, trimAkhir, null, null);
        } else {
            mainkanMelodi(MELODI_HZ, MELODI_MS, null);
        }
    }

    // Nada tunggal berulang (frekuensi Hz, lama ms, jumlah ulang, jeda ms)
    static void mainkanNada(int hz, int lamaMs, int jumlah, int jedaMs) {
        int per = jedaMs > 0 ? 2 : 1;
        int[] h = new int[jumlah * per];
        int[] m = new int[jumlah * per];
        for (int k = 0; k < jumlah; k++) {
            h[k * per] = hz;
            m[k * per] = lamaMs;
            if (per == 2) {
                h[k * per + 1] = 0;
                m[k * per + 1] = jedaMs;
            }
        }
        mainkanMelodi(h, m, null);
    }

    // Melodi: hz = daftar frekuensi (0 = jeda), ms = lama tiap nada
    static void mainkanMelodi(int[] hz, int[] ms, Runnable saatSelesai) {
        final int g = generasi;
        new Thread(() -> {
            SourceDataLine line = null;
            try {
                float sr = 44100f;
                AudioFormat af = new AudioFormat(sr, 8, 1, true, false);
                line = AudioSystem.getSourceDataLine(af);
                line.open(af);
                line.start();
                suaraAktif.add(line);
                for (int k = 0; k < hz.length && g == generasi; k++) {
                    int n = (int) (sr * ms[k] / 1000);
                    byte[] buf = new byte[n];
                    if (hz[k] > 0) {
                        for (int i = 0; i < n; i++) {
                            buf[i] = (byte) (Math.sin(2.0 * Math.PI * i * hz[k] / sr) * 100);
                        }
                    }
                    line.write(buf, 0, n);
                }
                if (g == generasi)
                    line.drain();
                line.close();
            } catch (Exception e) {
                if (g == generasi)
                    Toolkit.getDefaultToolkit().beep();
            } finally {
                if (line != null)
                    suaraAktif.remove(line);
                if (g == generasi) {
                    sedangTesNada = false;
                    if (saatSelesai != null)
                        saatSelesai.run();
                }
            }
        }).start();
    }

    // Konversi stream audio ke PCM 16-bit signed bila perlu agar universal
    private static AudioInputStream kePcm16(AudioInputStream asal) {
        AudioFormat f = asal.getFormat();
        if (f.getEncoding() == AudioFormat.Encoding.PCM_SIGNED
                && f.getSampleSizeInBits() == 16 && !f.isBigEndian()) {
            return asal;
        }
        AudioFormat target = new AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                f.getSampleRate(),
                16,
                f.getChannels(),
                f.getChannels() * 2,
                f.getSampleRate(),
                false);
        return AudioSystem.getAudioInputStream(target, asal);
    }

    // Baca puncak gelombang suara & durasi dari file WAV untuk preview trimmer
    static DataGelombang bacaGelombang(String path) throws Exception {
        final int jumlahBatang = 84;
        try (AudioInputStream mentah = AudioSystem.getAudioInputStream(new java.io.File(path));
                AudioInputStream ais = kePcm16(mentah)) {
            AudioFormat fmt = ais.getFormat();
            int ch = Math.max(1, fmt.getChannels());
            int frameSize = Math.max(2 * ch, fmt.getFrameSize());
            float sampleRate = fmt.getSampleRate() > 0 ? fmt.getSampleRate() : 44100f;
            long frameLen = mentah.getFrameLength();
            float[] puncak = new float[jumlahBatang];
            long totalFrame = 0;

            if (frameLen > 0) {
                byte[] buf = new byte[frameSize * 2048];
                int dibaca;
                while ((dibaca = ais.read(buf)) > 0) {
                    int nFrame = dibaca / frameSize;
                    for (int fr = 0; fr < nFrame; fr++) {
                        int idx = (int) Math.min(jumlahBatang - 1, (totalFrame * jumlahBatang) / frameLen);
                        int off = fr * frameSize;
                        for (int c = 0; c < ch; c++) {
                            int lo = buf[off + c * 2] & 0xFF;
                            int hi = buf[off + c * 2 + 1];
                            int val = Math.abs((hi << 8) | lo);
                            float amp = val / 32768f;
                            if (amp > puncak[idx])
                                puncak[idx] = amp;
                        }
                        totalFrame++;
                    }
                }
            } else {
                java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int dibaca;
                while ((dibaca = ais.read(buf)) > 0)
                    baos.write(buf, 0, dibaca);
                byte[] semua = baos.toByteArray();
                totalFrame = semua.length / frameSize;
                if (totalFrame > 0) {
                    for (long fr = 0; fr < totalFrame; fr++) {
                        int idx = (int) Math.min(jumlahBatang - 1, (fr * jumlahBatang) / totalFrame);
                        int off = (int) (fr * frameSize);
                        for (int c = 0; c < ch; c++) {
                            int lo = semua[off + c * 2] & 0xFF;
                            int hi = semua[off + c * 2 + 1];
                            int val = Math.abs((hi << 8) | lo);
                            float amp = val / 32768f;
                            if (amp > puncak[idx])
                                puncak[idx] = amp;
                        }
                    }
                }
            }

            float maks = 0.001f;
            for (float v : puncak)
                if (v > maks)
                    maks = v;
            for (int i = 0; i < puncak.length; i++) {
                float norm = puncak[i] / maks;
                puncak[i] = Math.max(0.08f, (float) Math.pow(norm, 0.72));
            }
            double durasi = totalFrame / (double) sampleRate;
            return new DataGelombang(puncak, durasi);
        }
    }

    // Potong byte audio WAV persis pada rentang [mulaiFraksi, akhirFraksi]
    static PotonganAudio potongAudioWav(String path, double mulaiFraksi, double akhirFraksi) throws Exception {
        double a = Math.max(0.0, Math.min(1.0, mulaiFraksi));
        double b = Math.max(a, Math.min(1.0, akhirFraksi));
        if (b <= a) {
            a = 0.0;
            b = 1.0;
        }
        try (AudioInputStream mentah = AudioSystem.getAudioInputStream(new java.io.File(path));
                AudioInputStream ais = kePcm16(mentah)) {
            AudioFormat fmt = ais.getFormat();
            int frameSize = Math.max(2, fmt.getFrameSize());
            long frameLen = mentah.getFrameLength();

            if (frameLen > 0) {
                long fMulai = Math.max(0, Math.min(frameLen - 1, Math.round(frameLen * a)));
                long fAkhir = Math.max(fMulai + 1, Math.min(frameLen, Math.round(frameLen * b)));
                long skipBytes = fMulai * frameSize;
                while (skipBytes > 0) {
                    long s = ais.skip(skipBytes);
                    if (s <= 0)
                        break;
                    skipBytes -= s;
                }
                long targetBytes = (fAkhir - fMulai) * frameSize;
                java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream(
                        (int) Math.min(targetBytes, 4 * 1024 * 1024));
                byte[] buf = new byte[16384];
                long sisa = targetBytes;
                while (sisa > 0) {
                    int n = ais.read(buf, 0, (int) Math.min(buf.length, sisa));
                    if (n <= 0)
                        break;
                    baos.write(buf, 0, n);
                    sisa -= n;
                }
                byte[] hasil = baos.toByteArray();
                int valid = (hasil.length / frameSize) * frameSize;
                if (valid < hasil.length)
                    hasil = Arrays.copyOf(hasil, valid);
                return new PotonganAudio(fmt, hasil);
            } else {
                java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = ais.read(buf)) > 0)
                    baos.write(buf, 0, n);
                byte[] semua = baos.toByteArray();
                long totalFrame = semua.length / frameSize;
                long fMulai = Math.max(0, Math.min(Math.max(0, totalFrame - 1), Math.round(totalFrame * a)));
                long fAkhir = Math.max(fMulai + 1, Math.min(totalFrame, Math.round(totalFrame * b)));
                int bMulai = (int) (fMulai * frameSize);
                int bAkhir = (int) Math.min(semua.length, fAkhir * frameSize);
                int len = ((bAkhir - bMulai) / frameSize) * frameSize;
                return new PotonganAudio(fmt, Arrays.copyOfRange(semua, bMulai, bMulai + Math.max(0, len)));
            }
        }
    }

    // Putar potongan file suara WAV pilihan user sesuai rentang trim
    static void mainkanFile(String path, double mulaiFraksi, double akhirFraksi,
            Runnable saatProgres, Runnable saatSelesai) {
        final int g = generasi;
        final double a = Math.max(0.0, Math.min(1.0, mulaiFraksi));
        final double b = Math.max(a, Math.min(1.0, akhirFraksi));
        new Thread(() -> {
            Clip clip = null;
            try {
                PotonganAudio pot = potongAudioWav(path, a, b);
                if (pot.data.length == 0)
                    throw new IllegalStateException("Potongan audio kosong");
                clip = AudioSystem.getClip();
                clip.open(pot.format, pot.data, 0, pot.data.length);
                if (g != generasi) {
                    clip.close();
                    return;
                }
                suaraAktif.add(clip);
                clip.start();
                long totalUs = Math.max(1L, clip.getMicrosecondLength());
                long batas = System.currentTimeMillis() + totalUs / 1000 + 80;
                while (g == generasi && System.currentTimeMillis() < batas) {
                    long posUs = clip.getMicrosecondPosition();
                    double prog = Math.max(0.0, Math.min(1.0, posUs / (double) totalUs));
                    if (saatProgres != null) {
                        posisiPutar = a + prog * (b - a);
                        saatProgres.run();
                    }
                    if (!clip.isRunning() && posUs >= totalUs - 15000)
                        break;
                    Thread.sleep(25);
                }
                clip.close();
            } catch (Exception e) {
                if (g == generasi)
                    mainkanMelodi(MELODI_HZ, MELODI_MS, saatSelesai); // cadangan
                return;
            } finally {
                if (clip != null)
                    suaraAktif.remove(clip);
                if (g == generasi) {
                    posisiPutar = -1.0;
                    sedangTesNada = false;
                    if (saatSelesai != null)
                        saatSelesai.run();
                }
            }
        }).start();
    }

    private void perbaruiPreviewGelombang(DataGelombang data) {
        if (panelGelombang == null || rowGelombang == null)
            return;
        panelGelombang.setData(data);
        boolean ada = data != null && data.puncak.length > 0;
        rowGelombang.setVisible(ada);
        if (kolomForm != null) {
            kolomForm.revalidate();
            kolomForm.repaint();
        }
    }

    // Pilih file WAV lewat dialog; otomatis disalin ke folder "nada" tanpa memutar
    // otomatis
    private void pilihNada() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Pilih file nada dering (WAV)");
        fc.setFileFilter(new FileNameExtensionFilter("File suara WAV (*.wav)", "wav"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION)
            return;

        java.io.File sumber = fc.getSelectedFile();
        DataGelombang dataGel;
        try {
            dataGel = bacaGelombang(sumber.getAbsolutePath());
        } catch (Exception e) {
            galat("Format tidak didukung",
                    "File tidak bisa dibaca.\nPakai format WAV (PCM). MP3 harus diubah ke WAV dulu.");
            return;
        }

        try {
            Path folder = Paths.get(FOLDER_NADA);
            Files.createDirectories(folder);
            Path tujuan = folder.resolve(sumber.getName());
            if (!sumber.toPath().toAbsolutePath().normalize()
                    .equals(tujuan.toAbsolutePath().normalize())) {
                Files.copy(sumber.toPath(), tujuan, StandardCopyOption.REPLACE_EXISTING);
            }
            hentikanTesNada();
            fileDering = tujuan.toString();
            trimAwal = 0.0;
            trimAkhir = 1.0;
            perbaruiPreviewGelombang(dataGel);
            simpanPengaturan();
            perbaruiLabelNada();
            // Gulir lembut ke bawah agar preview gelombang suara langsung terlihat
            SwingUtilities.invokeLater(() -> {
                if (scForm != null) {
                    JScrollBar sb = scForm.getVerticalScrollBar();
                    sb.setValue(sb.getMaximum());
                }
            });
        } catch (java.io.IOException e) {
            galat("Gagal menyalin", "Gagal menyalin file: " + e.getMessage());
        }
    }

    private void perbaruiLabelNada() {
        lblNada.setText(fileDering == null
                ? "Melodi bawaan"
                : Paths.get(fileDering).getFileName().toString());
    }

    // ================== PENYIMPANAN ==================
    private void simpanPengaturan() {
        Properties pr = new Properties();
        if (fileDering != null)
            pr.setProperty("nada", fileDering);
        pr.setProperty("trimAwal", String.format(Locale.US, "%.6f", trimAwal));
        pr.setProperty("trimAkhir", String.format(Locale.US, "%.6f", trimAkhir));
        pr.setProperty("latar", String.valueOf(jalanDiLatar));
        pr.setProperty("otomatisMulai", String.valueOf(otomatisMulai));
        pr.setProperty("peringatanAwal", String.valueOf(idxPeringatanAwal));
        pr.setProperty("suaraPeringatanAwal", String.valueOf(suaraPeringatanAwal));
        pr.setProperty("snooze", String.valueOf(idxSnooze));
        pr.setProperty("alarmSelaluDiAtas", String.valueOf(alarmSelaluDiAtas));
        pr.setProperty("modeGelap", String.valueOf(modeGelap));
        pr.setProperty("format12Jam", String.valueOf(format12Jam));
        pr.setProperty("tampilDetik", String.valueOf(tampilDetik));
        pr.setProperty("konfirmasiHapus", String.valueOf(konfirmasiHapus));
        try (java.io.OutputStream out = Files.newOutputStream(Paths.get(FILE_PENGATURAN))) {
            pr.store(out, "Pengaturan Aplikasi Pengingat");
        } catch (java.io.IOException e) {
            galat("Gagal menyimpan", "Gagal menyimpan pengaturan: " + e.getMessage());
        }
    }

    private static int angkaAman(String s, int bawaan, int maksEksklusif) {
        if (s == null)
            return bawaan;
        try {
            int v = Integer.parseInt(s.trim());
            return (v >= 0 && v < maksEksklusif) ? v : bawaan;
        } catch (Exception e) {
            return bawaan;
        }
    }

    private static double desimalAman(String s, double bawaan) {
        if (s == null)
            return bawaan;
        try {
            double v = Double.parseDouble(s.trim());
            return (v >= 0.0 && v <= 1.0) ? v : bawaan;
        } catch (Exception e) {
            return bawaan;
        }
    }

    private void muatPengaturan() {
        Path path = Paths.get(FILE_PENGATURAN);
        if (Files.exists(path)) {
            Properties pr = new Properties();
            try (java.io.InputStream in = Files.newInputStream(path)) {
                pr.load(in);
                String n = pr.getProperty("nada");
                if (n != null && Files.exists(Paths.get(n)))
                    fileDering = n;
                trimAwal = desimalAman(pr.getProperty("trimAwal"), 0.0);
                trimAkhir = desimalAman(pr.getProperty("trimAkhir"), 1.0);
                if (trimAkhir <= trimAwal) {
                    trimAwal = 0.0;
                    trimAkhir = 1.0;
                }
                jalanDiLatar = Boolean.parseBoolean(pr.getProperty("latar", "true"));
                otomatisMulai = Boolean.parseBoolean(pr.getProperty("otomatisMulai", "false"));
                idxPeringatanAwal = angkaAman(pr.getProperty("peringatanAwal"), 1, OPSI_PERINGATAN.length);
                suaraPeringatanAwal = Boolean.parseBoolean(pr.getProperty("suaraPeringatanAwal", "true"));
                idxSnooze = angkaAman(pr.getProperty("snooze"), 0, OPSI_SNOOZE.length);
                alarmSelaluDiAtas = Boolean.parseBoolean(pr.getProperty("alarmSelaluDiAtas", "true"));
                terapkanPalet(Boolean.parseBoolean(pr.getProperty("modeGelap", "false")));
                format12Jam = Boolean.parseBoolean(pr.getProperty("format12Jam", "false"));
                tampilDetik = Boolean.parseBoolean(pr.getProperty("tampilDetik", "true"));
                konfirmasiHapus = Boolean.parseBoolean(pr.getProperty("konfirmasiHapus", "false"));
            } catch (java.io.IOException ignore) {
            }
        }
        if (fileDering != null && Files.exists(Paths.get(fileDering))) {
            try {
                perbaruiPreviewGelombang(bacaGelombang(fileDering));
            } catch (Exception ignore) {
                perbaruiPreviewGelombang(null);
            }
        } else {
            perbaruiPreviewGelombang(null);
        }
        if (otomatisMulai && !Files.exists(fileStartup())) {
            terapkanOtomatisMulai(true, false);
        }
        perbaruiLabelNada();
    }

    // Teks bebas (kegiatan, deskripsi, tempat) disimpan dalam Base64 supaya aman
    // dari "|" dan baris baru
    private static String enkode(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    private static String dekode(String s) {
        return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
    }

    private void simpanKeFile() {
        List<Pengingat> urutAsli = Collections.list(model.elements());
        urutAsli.sort((a, b) -> Long.compare(a.urutanTambah, b.urutanTambah));
        List<String> baris = new ArrayList<>();
        for (Pengingat p : urutAsli) {
            baris.add(String.join("|",
                    p.event ? "EVENT" : "TUGAS",
                    enkode(p.kegiatan),
                    enkode(p.deskripsi),
                    enkode(p.tempat),
                    p.mulai.toString(),
                    p.selesai == null ? "-" : p.selesai.toString(),
                    String.valueOf(p.ulangi),
                    p.batasUlang == null ? "-" : p.batasUlang.toString(),
                    String.format("%06X", p.warna.getRGB() & 0xFFFFFF),
                    String.valueOf(p.notif),
                    String.valueOf(p.sudahBunyi)));
        }
        try {
            Files.write(Paths.get(FILE_DATA), baris);
        } catch (java.io.IOException e) {
            galat("Gagal menyimpan", "Gagal menyimpan: " + e.getMessage());
        }
    }

    private void muatDariFile() {
        Path path = Paths.get(FILE_DATA);
        if (!Files.exists(path))
            return;
        try {
            for (String b : Files.readAllLines(path)) {
                String[] x = b.split("\\|", -1);
                try {
                    Pengingat p = new Pengingat();
                    if (x.length == 11) {
                        p.event = x[0].equals("EVENT");
                        p.kegiatan = dekode(x[1]);
                        p.deskripsi = dekode(x[2]);
                        p.tempat = dekode(x[3]);
                        p.mulai = LocalDateTime.parse(x[4]);
                        p.selesai = x[5].equals("-") ? null : LocalDateTime.parse(x[5]);
                        p.ulangi = Integer.parseInt(x[6]);
                        if (p.ulangi < 0 || p.ulangi >= ULANG.length)
                            p.ulangi = 0;
                        p.batasUlang = x[7].equals("-") ? null : LocalDate.parse(x[7]);
                        p.warna = new Color(Integer.parseInt(x[8], 16));
                        p.notif = Boolean.parseBoolean(x[9]);
                        p.sudahBunyi = Boolean.parseBoolean(x[10]);
                    } else if (x.length == 3) {
                        // format versi lama: kegiatan|waktu|sudahBunyi
                        p.kegiatan = x[0];
                        p.mulai = LocalDateTime.parse(x[1]);
                        p.sudahBunyi = Boolean.parseBoolean(x[2]);
                    } else {
                        continue;
                    }
                    p.kejarWaktu(); // kegiatan berulang yang terlewat saat aplikasi mati dilompati
                    p.urutanTambah = ++penghitungTambah;
                    model.addElement(p);
                } catch (Exception ignore) {
                }
            }
        } catch (java.io.IOException e) {
            galat("Gagal membaca", "Gagal membaca data: " + e.getMessage());
        }
    }

    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignore) {
        }
        UIManager.put("ComboBox.squareButton", Boolean.FALSE);
        // seragamkan font dialog bawaan (pemilih file/warna) dengan font aplikasi
        for (Object k : Collections.list(UIManager.getDefaults().keys())) {
            Object v = UIManager.get(k);
            if (v instanceof FontUIResource) {
                FontUIResource fr = (FontUIResource) v;
                UIManager.put(k, new FontUIResource(FAMILY, fr.getStyle(), fr.getSize()));
            }
        }
        final boolean modeStartup = Arrays.asList(args).contains("--startup")
                || Arrays.asList(args).contains("--latar");
        SwingUtilities.invokeLater(() -> {
            AplikasiPengingat app = new AplikasiPengingat();
            if (modeStartup && app.jalanDiLatar && app.trayAktif()) {
                app.trayIcon.displayMessage("Aplikasi Pengingat",
                        "Aktif otomatis di latar belakang. Klik ikon jam di tray untuk membuka.",
                        TrayIcon.MessageType.INFO);
            } else {
                app.setVisible(true);
            }
        });
    }
}
