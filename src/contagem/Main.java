package contagem;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

public class Main {

    private static final String CABECALHO_CSV = "metodo,arquivo,palavra,amostra,ocorrencias,tempo_ms,nucleos";

    public static void main(String[] args) throws Exception {
        if (args.length < 2 || args[1].isBlank()) {
            System.out.println("Uso: java -cp out:lib/jocl-2.0.4.jar contagem.Main <arquivo.txt> <palavra> [amostras=3] [threads=nº de núcleos]");
            System.exit(1);
        }
        Path arquivo = Path.of(args[0]);
        String palavra = args[1];
        int amostras = args.length > 2 ? Integer.parseInt(args[2]) : 3;
        int threads = args.length > 3 ? Integer.parseInt(args[3]) : Runtime.getRuntime().availableProcessors();

        Path csv = Path.of("resultados", "resultados.csv");
        Files.createDirectories(csv.getParent());
        if (Files.notExists(csv)) {
            Files.writeString(csv, CABECALHO_CSV + System.lineSeparator(), StandardCharsets.UTF_8);
        }

        // o arquivo é lido uma única vez; a leitura não entra na medição de tempo
        String nomeArquivo = arquivo.getFileName().toString();
        String texto = Files.readString(arquivo, StandardCharsets.UTF_8);

        for (int i = 1; i <= amostras; i++) {
            System.out.println("[" + nomeArquivo + " #" + i + "]");
            List<Resultado> resultados = List.of(
                    SerialCPU.contar(nomeArquivo, texto, palavra),
                    ParallelCPU.contar(nomeArquivo, texto, palavra, threads),
                    ParallelGPU.contar(nomeArquivo, texto, palavra));
            for (Resultado r : resultados) {
                System.out.println("  " + r);
                Files.write(csv, List.of(r.paraCsv(i)), StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            }
        }
    }
}
