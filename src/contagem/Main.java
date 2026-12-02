package contagem;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.stream.Stream;

public class Main {

    // ---- configuração do experimento ----
    private static final String[] ARQUIVOS = {
            "amostras/DonQuixote.txt",
            "amostras/Dracula.txt",
            "amostras/MobyDick.txt",
    };
    private static final String PALAVRA = "the";
    private static final int AMOSTRAS = 3;
    // THREADS e WORK_ITEMS são calculados a partir do hardware: ver threads() e ParallelGPU.workItems()

    private static final Path CSV_AMOSTRAS = Path.of("resultados", "amostras.csv");
    private static final Path CSV_MEDIAS = Path.of("resultados", "medias.csv");

    public static void main(String[] args) throws Exception {
        criarCsv(CSV_AMOSTRAS, "metodo,arquivo,palavra,paralelismo,dispositivo,amostra,ocorrencias,tempo_ms");
        criarCsv(CSV_MEDIAS, "metodo,arquivo,palavra,paralelismo,dispositivo,ocorrencias,tempo_medio_ms,desvio_padrao_ms");

        String cpu = nomeCpu();
        int[] threads = threads();
        int[] workItems = ParallelGPU.workItems();

        System.out.println("CPU: " + cpu + " | threads: " + Arrays.toString(threads));
        if (ParallelGPU.disponivel()) {
            System.out.println("GPU: " + ParallelGPU.nome() + " | work-items: " + Arrays.toString(workItems)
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
            // o arquivo é lido uma única vez; a leitura não entra na medição de tempo
            String nome = arquivo.getFileName().toString();
            String texto = Files.readString(arquivo, StandardCharsets.UTF_8);

            // aquecimento: uma execução de cada método fora da medição, para o JIT da JVM não pesar na 1ª amostra
            SerialCPU.contar(texto, PALAVRA);
            ParallelCPU.contar(texto, PALAVRA, threads[threads.length - 1]);
            if (ParallelGPU.disponivel()) {
                ParallelGPU.contar(texto, PALAVRA, ParallelGPU.SEM_LIMITE);
            }

            System.out.println("\n[" + nome + "]");
            medir("SerialCPU", "SerialCPU", nome, "1", cpu,
                    () -> SerialCPU.contar(texto, PALAVRA));
            for (int t : threads) {
                medir("ParallelCPU", "ParallelCPU (" + t + (t == 1 ? " thread)" : " threads)"), nome, String.valueOf(t), cpu,
                        () -> ParallelCPU.contar(texto, PALAVRA, t));
            }
            for (int w : workItems) {
                boolean ilimitado = w == ParallelGPU.SEM_LIMITE;
                int real = ilimitado ? texto.length() : w;
                String rotulo = "ParallelGPU (" + (ilimitado ? "ilimitado: " : "") + real + " work-items)";
                medir("ParallelGPU", rotulo, nome, ilimitado ? "ilimitado" : String.valueOf(w), ParallelGPU.nome(),
                        () -> ParallelGPU.contar(texto, PALAVRA, w));
            }
        }
    }

    /** Executa AMOSTRAS vezes, grava cada amostra e a média nos CSVs e imprime a média. */
    private static void medir(String metodo, String rotulo, String arquivo, String paralelismo, String dispositivo,
                              Callable<Resultado> execucao) throws Exception {
        double[] tempos = new double[AMOSTRAS];
        long ocorrencias = 0;
        List<String> linhas = new ArrayList<>();
        for (int i = 0; i < AMOSTRAS; i++) {
            Resultado r = execucao.call();
            tempos[i] = r.tempoMs();
            ocorrencias = r.ocorrencias();
            linhas.add(csv(metodo, arquivo, PALAVRA, paralelismo, dispositivo, i + 1, ocorrencias, r.tempoMs()));
        }
        double media = Arrays.stream(tempos).average().orElse(0);
        double desvio = Math.sqrt(Arrays.stream(tempos).map(t -> (t - media) * (t - media)).sum()
                / Math.max(1, AMOSTRAS - 1));

        Files.write(CSV_AMOSTRAS, linhas, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
        Files.write(CSV_MEDIAS, List.of(csv(metodo, arquivo, PALAVRA, paralelismo, dispositivo, ocorrencias, media, desvio)),
                StandardCharsets.UTF_8, StandardOpenOption.APPEND);
        System.out.printf(Locale.ROOT, "  %s: %d ocorrências em %.1f ms%n", rotulo, ocorrencias, media);
    }

    /** Potências de 2 até o total de núcleos lógicos, sempre terminando nele (ex.: 12 → 1, 2, 4, 8, 12). */
    static int[] threads() {
        int max = Runtime.getRuntime().availableProcessors();
        List<Integer> lista = new ArrayList<>();
        for (int t = 1; t < max; t *= 2) {
            lista.add(t);
        }
        lista.add(max);
        return lista.stream().mapToInt(Integer::intValue).toArray();
    }

    // ponytail: lê o nome no Linux (/proc/cpuinfo) e no Windows (variável de ambiente); no macOS cai na arquitetura
    static String nomeCpu() {
        try (Stream<String> linhas = Files.lines(Path.of("/proc/cpuinfo"))) {
            return linhas.filter(l -> l.startsWith("model name"))
                    .map(l -> l.substring(l.indexOf(':') + 1).trim())
                    .findFirst().orElseThrow();
        } catch (Exception e) {
            String id = System.getenv("PROCESSOR_IDENTIFIER");
            return id != null ? id : System.getProperty("os.arch");
        }
    }

    /** Cria o CSV só com o cabeçalho, apagando os resultados de execuções anteriores. */
    private static void criarCsv(Path csv, String cabecalho) throws Exception {
        Files.createDirectories(csv.getParent());
        Files.writeString(csv, cabecalho + System.lineSeparator(), StandardCharsets.UTF_8);
    }

    private static String csv(Object... valores) {
        List<String> campos = new ArrayList<>();
        for (Object v : valores) {
            String campo = v instanceof Double d ? String.format(Locale.ROOT, "%.3f", d) : String.valueOf(v);
            campos.add(campo.replace(',', ' ')); // nomes de CPU/GPU não podem quebrar as colunas
        }
        return String.join(",", campos);
    }
}
