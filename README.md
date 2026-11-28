# Análise comparativa de algoritmos com uso de paralelismo

Atividade extra de Computação Paralela e Concorrente (Unifor, 2026.2): contagem de ocorrências de uma palavra em arquivos de texto, comparando três versões em Java.

| Método | Status |
| --- | --- |
| SerialCPU (loop simples) | feito |
| ParallelCPU (pool de threads) | a fazer |
| ParallelGPU (OpenCL com JOCL 2.0.4) | a fazer |

## Como executar

Requer JDK 17 ou superior.

```bash
javac -d out src/contagem/*.java
java -cp out contagem.Main amostras/MobyDick-217452.txt whale 3
```

Argumentos: arquivo de texto, palavra procurada e número de amostras (padrão 3). Cada execução imprime a contagem e o tempo, e acrescenta uma linha em `resultados/resultados.csv`:

```
metodo,arquivo,palavra,amostra,ocorrencias,tempo_ms,nucleos
```

A contagem ignora maiúsculas/minúsculas e considera palavra qualquer sequência de letras, números ou apóstrofo. O tempo medido é só o da contagem, sem a leitura do arquivo.

## Amostras

Coloque em `amostras/` os textos fornecidos pelo professor (DonQuixote-388208.txt, Dracula-165307.txt, MobyDick-217452.txt).
