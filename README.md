# Análise comparativa de algoritmos com uso de paralelismo

Atividade extra de Computação Paralela e Concorrente (Unifor, 2026.2): contagem de ocorrências de uma palavra em arquivos de texto, comparando três versões em Java.

| Método | Status |
| --- | --- |
| SerialCPU (loop simples) | feito |
| ParallelCPU (pool de threads) | feito |
| ParallelGPU (OpenCL com JOCL 2.0.4) | feito |

## Como executar

Requer JDK 17 ou superior. Para a versão GPU, um driver com OpenCL (sem ele, ParallelGPU é pulado).

```bash
javac -cp lib/jocl-2.0.4.jar -d out src/contagem/*.java
java -cp out:lib/jocl-2.0.4.jar contagem.Main        # no Windows, use ; no lugar de :
```

O experimento é configurado no topo de `Main.java`: `ARQUIVOS`, `PALAVRA` e `AMOSTRAS`. O paralelismo testado é detectado no hardware:

- **ParallelCPU**: potências de 2 até o número de núcleos lógicos (ex.: 16 → 1, 2, 4, 8, 16).
- **ParallelGPU**: work-items de 1 por unidade de computação até a GPU cheia, multiplicando por 4, e por fim ilimitado (1 por caractere).

Cada configuração roda `AMOSTRAS` vezes (após uma execução de aquecimento) e o terminal mostra a média. Os resultados são acrescentados em:

- `resultados/amostras.csv`: `metodo,arquivo,palavra,paralelismo,dispositivo,amostra,ocorrencias,tempo_ms`
- `resultados/medias.csv`: `metodo,arquivo,palavra,paralelismo,dispositivo,ocorrencias,tempo_medio_ms,desvio_padrao_ms`

A contagem ignora maiúsculas/minúsculas e considera palavra qualquer sequência de letras, números ou apóstrofo. O tempo medido é só o da contagem, sem a leitura do arquivo.

## Amostras

Coloque em `amostras/` os textos fornecidos pelo professor (DonQuixote-388208.txt, Dracula-165307.txt, MobyDick-217452.txt).
