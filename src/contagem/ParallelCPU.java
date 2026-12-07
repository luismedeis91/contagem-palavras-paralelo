package contagem;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public class ParallelCPU {

    public static long contar(String texto, String palavra, int threads) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        AtomicLong ocorrencias = new AtomicLong();
        int tamanho = texto.length();
        int comeco = 0;
        for (int t = 1; t <= threads; t++) {
            int fimParte = Math.max(comeco, (int) ((long) tamanho * t / threads));
            while (fimParte < tamanho && !Character.isWhitespace(texto.charAt(fimParte))) {
                fimParte++;
            }
            String parte = texto.substring(comeco, fimParte);
            pool.execute(new Runnable() {
                @Override
                public void run() {
                    ocorrencias.addAndGet(SerialCPU.contar(parte, palavra));
                }
            });
            comeco = fimParte;
        }
        pool.shutdown();
        pool.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS);
        return ocorrencias.get();
    }
}
