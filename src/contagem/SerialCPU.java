package contagem;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public class SerialCPU {

    public static Resultado contar(Path arquivo, String palavra) throws IOException {
        String texto = Files.readString(arquivo, StandardCharsets.UTF_8);
        String alvo = palavra.toLowerCase(Locale.ROOT);

        long inicio = System.nanoTime();
        long ocorrencias = 0;
        // separa por qualquer caractere que não seja letra, número ou apóstrofo
        for (String token : texto.split("[^\\p{L}\\p{N}']+")) {
            if (token.toLowerCase(Locale.ROOT).equals(alvo)) {
                ocorrencias++;
            }
        }
        long fim = System.nanoTime();

        return new Resultado("SerialCPU", arquivo.getFileName().toString(), palavra,
                ocorrencias, (fim - inicio) / 1_000_000.0, 1);
    }
}
