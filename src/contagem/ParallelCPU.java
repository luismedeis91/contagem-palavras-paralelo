package contagem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class ParallelCPU {

    public static Resultado contar(String nomeArquivo, String texto, String palavra, int threads)
            throws InterruptedException, ExecutionException {
        String alvo = palavra.toLowerCase(Locale.ROOT);

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            long inicio = System.nanoTime();

            // divide o texto em uma parte por thread; cada parte é contada com o mesmo loop da versão serial
            List<Future<Long>> partes = new ArrayList<>();
            int tamanho = texto.length();
            int comeco = 0;
            for (int t = 1; t <= threads; t++) {
                int fimParte = Math.max(comeco, (int) ((long) tamanho * t / threads));
                // avança o corte até um espaço em branco para não partir uma palavra ao meio
                while (fimParte < tamanho && !Character.isWhitespace(texto.charAt(fimParte))) {
                    fimParte++;
                }
                String parte = texto.substring(comeco, fimParte);
                partes.add(pool.submit(() -> SerialCPU.contarNoTexto(parte, alvo)));
                comeco = fimParte;
            }

            long ocorrencias = 0;
            for (Future<Long> parte : partes) {
                ocorrencias += parte.get();
            }

            long fim = System.nanoTime();
            return new Resultado("ParallelCPU", nomeArquivo, palavra,
                    ocorrencias, (fim - inicio) / 1_000_000.0, threads);
        } finally {
            pool.shutdown();
        }
    }
}
