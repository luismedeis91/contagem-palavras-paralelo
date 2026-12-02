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
java --enable-native-access=ALL-UNNAMED -cp out:lib/jocl-2.0.4.jar contagem.Main        # no Windows, use ; no lugar de :
```

O experimento é configurado no topo de `Main.java`: `ARQUIVOS`, `PALAVRA` e `AMOSTRAS`. O paralelismo testado é detectado no hardware:

- **ParallelCPU**: potências de 2 até o número de núcleos lógicos (ex.: 16 → 1, 2, 4, 8, 16).
- **ParallelGPU**: work-items de 1 por unidade de computação até a GPU cheia, multiplicando por 4, e por fim ilimitado (1 por caractere).

Cada configuração roda `AMOSTRAS` vezes (após uma execução de aquecimento) e o terminal mostra a média. Cada execução apaga os resultados anteriores e grava:

- `resultados/amostras.csv`: `metodo,arquivo,palavra,paralelismo,dispositivo,amostra,ocorrencias,tempo_ms`
- `resultados/medias.csv`: `metodo,arquivo,palavra,paralelismo,dispositivo,ocorrencias,tempo_medio_ms,desvio_padrao_ms`

Para ver os gráficos (Java Swing), depois de rodar o `Main`:

```bash
java -cp out contagem.Graficos
```

A janela mostra um gráfico de barras verticais com o tempo médio de cada método por livro, calculado com todas as amostras da última execução. A quantidade de threads (ParallelCPU) e de work-items (ParallelGPU) é escolhida nos menus.

A contagem ignora maiúsculas/minúsculas e considera palavra qualquer sequência de letras, números ou apóstrofo. O tempo medido é só o da contagem, sem a leitura do arquivo.

## Amostras

Coloque em `amostras/` os textos fornecidos pelo professor (DonQuixote.txt, Dracula.txt, MobyDick.txt).
