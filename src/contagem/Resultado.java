package contagem;

import java.util.Locale;

public record Resultado(String metodo, String arquivo, String palavra,
                        long ocorrencias, double tempoMs, int nucleos) {

    public String paraCsv(int amostra) {
        return String.format(Locale.ROOT, "%s,%s,%s,%d,%d,%.3f,%d",
                metodo, arquivo, palavra, amostra, ocorrencias, tempoMs, nucleos);
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "%s: %d ocorrências em %.0f ms", metodo, ocorrencias, tempoMs);
    }
}
