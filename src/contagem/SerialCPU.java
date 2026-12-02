package contagem;

import java.util.Locale;

public class SerialCPU {

    public static long contar(String texto, String palavra) {
        String alvo = palavra.toLowerCase(Locale.ROOT);
        long ocorrencias = 0;
        // palavra = sequência de letras, números ou apóstrofo
        for (String token : texto.split("[^\\p{L}\\p{N}']+")) {
            if (token.toLowerCase(Locale.ROOT).equals(alvo)) {
                ocorrencias++;
            }
        }
        return ocorrencias;
    }
}
