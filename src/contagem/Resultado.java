package contagem;

/** Resultado de uma execução: quantas ocorrências foram encontradas e quanto tempo a contagem levou. */
public record Resultado(long ocorrencias, double tempoMs) {
}
