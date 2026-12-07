package contagem;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/** Gráfico de barras com o tempo médio de cada método por livro. */
public class Graficos extends JPanel {

    private static final Path CSV = Path.of("resultados", "amostras.csv");
    private static final String[] METODOS = {"SerialCPU", "ParallelCPU", "ParallelGPU"};
    private static final Color[] CORES = {new Color(0x257de0), new Color(0xf47230), new Color(0x00b894)};
    private static final Color TEXTO = new Color(0x191919);
    private static final Color TEXTO_SECUNDARIO = new Color(0x666666);
    private static final Color GRADE = new Color(0xe6e6e6);

    // ordena numericamente, com "ilimitado" por último
    private static final Comparator<String> ORDEM_PARALELISMO = new Comparator<String>() {
        @Override
        public int compare(String a, String b) {
            return Double.compare(valor(a), valor(b));
        }

        private double valor(String p) {
            return p.equals("ilimitado") ? Double.MAX_VALUE : Double.parseDouble(p);
        }
    };

    private final Map<String, Double> medias = new HashMap<>();
    private final Set<String> arquivos = new LinkedHashSet<>();
    private final Map<String, Set<String>> opcoes = new HashMap<>();
    private final String[] selecionado = {"1", null, null};
    private final List<Rectangle2D> areas = new ArrayList<>();
    private final List<String> dicas = new ArrayList<>();

    Graficos(List<String> linhas) {
        Map<String, double[]> somas = new HashMap<>();
        for (String m : METODOS) {
            opcoes.put(m, new TreeSet<>(ORDEM_PARALELISMO));
        }
        for (String linha : linhas.subList(1, linhas.size())) {
            if (linha.isBlank()) {
                continue;
            }
            String[] c = linha.split(",");
            String chave = c[0] + "|" + c[3] + "|" + c[1];
            if (!somas.containsKey(chave)) {
                somas.put(chave, new double[2]);
            }
            double[] s = somas.get(chave);
            s[0] += Double.parseDouble(c[7]);
            s[1]++;
            arquivos.add(c[1]);
            opcoes.get(c[0]).add(c[3]);
        }
        for (String chave : somas.keySet()) {
            double[] s = somas.get(chave);
            medias.put(chave, s[0] / s[1]);
        }
        setPreferredSize(new Dimension(900, 560));
        setBackground(Color.WHITE);
        setToolTipText(""); // ativa as dicas do mouse
    }

    private String rotulo(int m) {
        return switch (m) {
            case 0 -> "SerialCPU";
            case 1 -> "ParallelCPU (" + selecionado[1] + (selecionado[1].equals("1") ? " thread)" : " threads)");
            default -> "ParallelGPU (" + (selecionado[2].equals("ilimitado") ? "work-items ilimitados)"
                    : selecionado[2] + " work-items)");
        };
    }

    private Double media(int m, String arquivo) {
        return selecionado[m] == null ? null : medias.get(METODOS[m] + "|" + selecionado[m] + "|" + arquivo);
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(getFont().deriveFont(Font.PLAIN, 13f));
        FontMetrics fm = g.getFontMetrics();
        areas.clear();
        dicas.clear();

        int esquerda = 80, direita = 20, topo = 70, baixo = 45;
        int largura = getWidth() - esquerda - direita;
        int altura = getHeight() - topo - baixo;

        // legenda
        int x = esquerda;
        for (int m = 0; m < METODOS.length; m++) {
            if (selecionado[m] == null) {
                continue;
            }
            g.setColor(CORES[m]);
            g.fillRoundRect(x, 22, 12, 12, 4, 4);
            g.setColor(TEXTO);
            g.drawString(rotulo(m), x + 18, 33);
            x += 18 + fm.stringWidth(rotulo(m)) + 28;
        }
        g.setColor(TEXTO_SECUNDARIO);
        g.drawString("Tempo médio (ms)", esquerda - 70, topo - 14);

        // eixo Y em passos de 1, 2 ou 5 × 10^n
        double maximo = 0;
        for (String a : arquivos) {
            for (int m = 0; m < METODOS.length; m++) {
                Double v = media(m, a);
                if (v != null) {
                    maximo = Math.max(maximo, v);
                }
            }
        }
        if (maximo == 0) {
            return;
        }
        double bruto = maximo / 5;
        double potencia = Math.pow(10, Math.floor(Math.log10(bruto)));
        double passo = bruto / potencia <= 1 ? potencia : bruto / potencia <= 2 ? 2 * potencia
                : bruto / potencia <= 5 ? 5 * potencia : 10 * potencia;
        double teto = Math.ceil(maximo / passo) * passo;

        g.setStroke(new BasicStroke(1f));
        for (double v = 0; v <= teto + passo / 2; v += passo) {
            int y = topo + altura - (int) Math.round(v / teto * altura);
            g.setColor(v == 0 ? TEXTO_SECUNDARIO : GRADE);
            g.drawLine(esquerda, y, esquerda + largura, y);
            String texto = String.format(Locale.ROOT, passo < 1 ? "%.1f" : "%.0f", v);
            g.setColor(TEXTO_SECUNDARIO);
            g.drawString(texto, esquerda - 8 - fm.stringWidth(texto), y + fm.getAscent() / 2 - 1);
        }

        // barras agrupadas por livro
        double grupo = (double) largura / arquivos.size();
        double barra = Math.min(70, grupo * 0.75 / METODOS.length);
        int i = 0;
        for (String arquivo : arquivos) {
            double inicioGrupo = esquerda + i * grupo + (grupo - barra * METODOS.length) / 2;
            for (int m = 0; m < METODOS.length; m++) {
                Double v = media(m, arquivo);
                if (v == null) {
                    continue;
                }
                double h = v / teto * altura;
                double bx = inicioGrupo + m * barra + 1;
                double by = topo + altura - h;
                double bw = barra - 2;
                g.setColor(CORES[m]);
                g.fill(new RoundRectangle2D.Double(bx, by, bw, h, 8, 8));
                g.fill(new Rectangle2D.Double(bx, by + Math.min(4, h), bw, h - Math.min(4, h)));
                String valor = String.format(Locale.ROOT, "%.1f", v);
                g.setColor(TEXTO);
                g.drawString(valor, (float) (bx + (bw - fm.stringWidth(valor)) / 2), (float) by - 5);
                areas.add(new Rectangle2D.Double(bx, topo, bw, altura));
                dicas.add(String.format(Locale.ROOT, "%s · %s: %.3f ms", arquivo, rotulo(m), v));
            }
            String nome = arquivo.replace(".txt", "");
            g.setColor(TEXTO);
            g.drawString(nome, (float) (esquerda + i * grupo + (grupo - fm.stringWidth(nome)) / 2), topo + altura + 25);
            i++;
        }
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        for (int i = 0; i < areas.size(); i++) {
            if (areas.get(i).contains(e.getPoint())) {
                return dicas.get(i);
            }
        }
        return null;
    }

    JComboBox<String> menu(int metodo) {
        JComboBox<String> menu = new JComboBox<>(opcoes.get(METODOS[metodo]).toArray(new String[0]));
        if (menu.getItemCount() == 0) {
            menu.setEnabled(false); // ex.: PC sem GPU
            return menu;
        }
        menu.setSelectedIndex(menu.getItemCount() - 1);
        selecionado[metodo] = (String) menu.getSelectedItem();
        menu.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                selecionado[metodo] = (String) menu.getSelectedItem();
                repaint();
            }
        });
        return menu;
    }

    public static void main(String[] args) throws Exception {
        if (Files.notExists(CSV)) {
            JOptionPane.showMessageDialog(null, CSV + " não existe. Rode contagem.Main primeiro.");
            return;
        }
        List<String> linhas = Files.readAllLines(CSV, StandardCharsets.UTF_8);
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                Graficos grafico = new Graficos(linhas);
                JPanel menus = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
                menus.add(new JLabel("Threads (ParallelCPU):"));
                menus.add(grafico.menu(1));
                menus.add(new JLabel("Work-items (ParallelGPU):"));
                menus.add(grafico.menu(2));

                JFrame janela = new JFrame("Contagem de palavras: tempo médio por livro");
                janela.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
                janela.add(menus, BorderLayout.NORTH);
                janela.add(grafico, BorderLayout.CENTER);
                janela.pack();
                janela.setLocationRelativeTo(null);
                janela.setVisible(true);
            }
        });
    }
}
