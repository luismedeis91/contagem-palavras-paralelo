package contagem;

import java.util.Locale;

public class SerialCPU {

    public static Resultado contar(String nomeArquivo, String texto, String palavra) {
        String alvo = palavra.toLowerCase(Locale.ROOT);

        long inicio = System.nanoTime();
        long ocorrencias = contarNoTexto(texto, alvo);
        long fim = System.nanoTime();

        return new Resultado("SerialCPU", nomeArquivo, palavra,
                ocorrencias, (fim - inicio) / 1_000_000.0, 1);
    }

    /** Loop simples: conta quantas palavras do texto são iguais ao alvo (já em minúsculas). */
    static long contarNoTexto(String texto, String alvo) {
        long ocorrencias = 0;
        // separa por qualquer caractere que não seja letra, número ou apóstrofo
        for (String token : texto.split("[^\\p{L}\\p{N}']+")) {
            if (token.toLowerCase(Locale.ROOT).equals(alvo)) {
                ocorrencias++;
            }
        }
        return ocorrencias;
    }
}
