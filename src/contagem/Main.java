package contagem;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

public class Main {

    private static final String CABECALHO_CSV = "metodo,arquivo,palavra,amostra,ocorrencias,tempo_ms,nucleos";

    public static void main(String[] args) throws IOException {
        if (args.length < 2) {
            System.out.println("Uso: java -cp out contagem.Main <arquivo.txt> <palavra> [amostras=3]");
            System.exit(1);
        }
        Path arquivo = Path.of(args[0]);
        String palavra = args[1];
        int amostras = args.length > 2 ? Integer.parseInt(args[2]) : 3;

        Path csv = Path.of("resultados", "resultados.csv");
        Files.createDirectories(csv.getParent());
        if (Files.notExists(csv)) {
            Files.writeString(csv, CABECALHO_CSV + System.lineSeparator(), StandardCharsets.UTF_8);
        }

        for (int i = 1; i <= amostras; i++) {
            Resultado r = SerialCPU.contar(arquivo, palavra);
            System.out.println("[" + arquivo.getFileName() + " #" + i + "] " + r);
            Files.write(csv, List.of(r.paraCsv(i)), StandardCharsets.UTF_8, StandardOpenOption.APPEND);
        }
    }
}
