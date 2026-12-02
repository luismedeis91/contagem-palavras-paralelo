package contagem;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class ParallelCPU {

    public static long contar(String texto, String palavra, int threads)
            throws InterruptedException, ExecutionException {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            // uma parte do texto por thread
            List<Future<Long>> partes = new ArrayList<>();
            int tamanho = texto.length();
            int comeco = 0;
            for (int t = 1; t <= threads; t++) {
                int fimParte = Math.max(comeco, (int) ((long) tamanho * t / threads));
                // corta num espaço para não partir palavras
                while (fimParte < tamanho && !Character.isWhitespace(texto.charAt(fimParte))) {
                    fimParte++;
                }
                String parte = texto.substring(comeco, fimParte);
                partes.add(pool.submit(() -> SerialCPU.contar(parte, palavra)));
                comeco = fimParte;
            }

            long ocorrencias = 0;
            for (Future<Long> parte : partes) {
                ocorrencias += parte.get();
            }
            return ocorrencias;
        } finally {
            pool.shutdown();
        }
    }
}
