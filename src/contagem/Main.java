package contagem;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class Main {

    // configuração do experimento
    private static final String[] ARQUIVOS = {
            "amostras/DonQuixote.txt",
            "amostras/Dracula.txt",
            "amostras/MobyDick.txt",
    };
    private static final String PALAVRA = "the";
    private static final int AMOSTRAS = 3;

    private static final Path CSV_AMOSTRAS = Path.of("resultados", "amostras.csv");
    private static final Path CSV_MEDIAS = Path.of("resultados", "medias.csv");

    public static void main(String[] args) throws Exception {
        criarCsv(CSV_AMOSTRAS, "metodo,arquivo,palavra,paralelismo,dispositivo,amostra,ocorrencias,tempo_ms");
        criarCsv(CSV_MEDIAS, "metodo,arquivo,palavra,paralelismo,dispositivo,ocorrencias,tempo_medio_ms,desvio_padrao_ms");

        String cpu = nomeCpu();
        List<Integer> threads = threads();
        List<Integer> workItems = ParallelGPU.workItems();

        System.out.println("CPU: " + cpu + " | threads: " + threads);
        if (ParallelGPU.disponivel()) {
            System.out.println("GPU: " + ParallelGPU.nome() + " | work-items: " + workItems
                    + " (0 = ilimitado)");
        } else {
            System.out.println("GPU: indisponível, ParallelGPU será pulado (" + ParallelGPU.erro() + ")");
        }
        System.out.println("Palavra: \"" + PALAVRA + "\" | amostras por execução: " + AMOSTRAS);

        for (String caminho : ARQUIVOS) {
            Path arquivo = Path.of(caminho);
            if (Files.notExists(arquivo)) {
                System.out.println("\nArquivo não encontrado, pulando: " + caminho);
                continue;
            }
            // a leitura não entra na medição
            String nome = arquivo.getFileName().toString();
            String texto = Files.readString(arquivo, StandardCharsets.UTF_8);

            // aquecimento da JVM, fora da medição
            SerialCPU.contar(texto, PALAVRA);
            ParallelCPU.contar(texto, PALAVRA, threads.get(threads.size() - 1));
            if (ParallelGPU.disponivel()) {
                ParallelGPU.contar(texto, PALAVRA, ParallelGPU.SEM_LIMITE);
            }

            System.out.println("\n[" + nome + "]");
            medir("SerialCPU", "SerialCPU", nome, "1", cpu, texto, 1);
            for (int t : threads) {
                medir("ParallelCPU", "ParallelCPU (" + t + (t == 1 ? " thread)" : " threads)"), nome, String.valueOf(t), cpu,
                        texto, t);
            }
            for (int w : workItems) {
                boolean ilimitado = w == ParallelGPU.SEM_LIMITE;
                int real = ilimitado ? texto.length() : w;
                String rotulo = "ParallelGPU (" + (ilimitado ? "ilimitado: " : "") + real + " work-items)";
                medir("ParallelGPU", rotulo, nome, ilimitado ? "ilimitado" : String.valueOf(w), ParallelGPU.nome(),
                        texto, w);
            }
        }

        Graficos.main(args);
    }

    /** Roda AMOSTRAS vezes, grava os CSVs e imprime a média. */
    private static void medir(String metodo, String rotulo, String arquivo, String paralelismo, String dispositivo,
                              String texto, int quantidade) throws Exception {
        double[] tempos = new double[AMOSTRAS];
        long ocorrencias = 0;
        List<String> linhas = new ArrayList<>();
        for (int i = 0; i < AMOSTRAS; i++) {
            long inicio = System.nanoTime();
            ocorrencias = contar(metodo, texto, quantidade);
            tempos[i] = (System.nanoTime() - inicio) / 1_000_000.0;
            linhas.add(csv(metodo, arquivo, PALAVRA, paralelismo, dispositivo, i + 1, ocorrencias, tempos[i]));
        }
        double media = Arrays.stream(tempos).average().orElse(0);
        double soma = 0;
        for (double t : tempos) {
            soma += (t - media) * (t - media);
        }
        double desvio = Math.sqrt(soma / Math.max(1, AMOSTRAS - 1));

        Files.write(CSV_AMOSTRAS, linhas, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
        Files.write(CSV_MEDIAS, List.of(csv(metodo, arquivo, PALAVRA, paralelismo, dispositivo, ocorrencias, media, desvio)),
                StandardCharsets.UTF_8, StandardOpenOption.APPEND);
        System.out.printf(Locale.ROOT, "  %s: %d ocorrências em %.1f ms%n", rotulo, ocorrencias, media);
    }

    /** quantidade = threads na ParallelCPU ou work-items na ParallelGPU. */
    private static long contar(String metodo, String texto, int quantidade) throws Exception {
        if (metodo.equals("SerialCPU")) {
            return SerialCPU.contar(texto, PALAVRA);
        }
        if (metodo.equals("ParallelCPU")) {
            return ParallelCPU.contar(texto, PALAVRA, quantidade);
        }
        return ParallelGPU.contar(texto, PALAVRA, quantidade);
    }

    /** Potências de 2 até o nº de núcleos lógicos (ex.: 12 → 1, 2, 4, 8, 12). */
    static List<Integer> threads() {
        int max = Runtime.getRuntime().availableProcessors();
        List<Integer> lista = new ArrayList<>();
        for (int t = 1; t < max; t *= 2) {
            lista.add(t);
        }
        lista.add(max);
        return lista;
    }

    // Linux e Windows; no macOS devolve só a arquitetura
    static String nomeCpu() {
        try {
            for (String linha : Files.readAllLines(Path.of("/proc/cpuinfo"))) {
                if (linha.startsWith("model name")) {
                    return linha.substring(linha.indexOf(':') + 1).trim();
                }
            }
        } catch (IOException e) {
            // não é Linux
        }
        String id = System.getenv("PROCESSOR_IDENTIFIER");
        return id != null ? id : System.getProperty("os.arch");
    }

    /** Recria o CSV, apagando os resultados anteriores. */
    private static void criarCsv(Path csv, String cabecalho) throws Exception {
        Files.createDirectories(csv.getParent());
        Files.writeString(csv, cabecalho + System.lineSeparator(), StandardCharsets.UTF_8);
    }

    private static String csv(Object... valores) {
        List<String> campos = new ArrayList<>();
        for (Object v : valores) {
            String campo = v instanceof Double d ? String.format(Locale.ROOT, "%.3f", d) : String.valueOf(v);
            campos.add(campo.replace(',', ' '));
        }
        return String.join(",", campos);
    }
}
