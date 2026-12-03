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

Os textos fornecidos pelo professor já estão em `amostras/` (Project Gutenberg):

| Livro | Tamanho | Ocorrências de "the" |
| --- | ---: | ---: |
| Dracula.txt | 0,87 MB | 8.104 |
| MobyDick.txt | 1,25 MB | 14.727 |
| DonQuixote.txt | 2,35 MB | 22.481 |

As três versões encontraram exatamente o mesmo número de ocorrências em todas as configurações, o que confirma que a divisão do trabalho não perde nem duplica palavras.

## Apresentação

A apresentação da aula está em [`docs/apresentacao.html`](docs/apresentacao.html): é um arquivo único, é só abrir no navegador (→ avança, ← volta, F para tela cheia, M liga ou desliga o som).

## Resultados

### Ambiente

| | |
| --- | --- |
| CPU | AMD Ryzen 7 5700X (8 núcleos, 16 threads) |
| GPU | NVIDIA GeForce RTX 3060 (28 unidades de computação), via OpenCL/JOCL 2.0.4 |
| Palavra buscada | `the` |
| Amostras | 3 por configuração, após 1 execução de aquecimento da JVM |

Os dados brutos estão em [`resultados/amostras.csv`](resultados/amostras.csv) e as médias com desvio padrão em [`resultados/medias.csv`](resultados/medias.csv). Os gráficos abaixo são gerados a partir desse CSV com `uv run --with matplotlib docs/gerar_graficos.py`.

### Melhor configuração de cada método

![Melhor configuração de cada método](docs/melhor-por-metodo.png)

| Livro | SerialCPU | ParallelCPU (melhor) | ParallelGPU (melhor) |
| --- | ---: | ---: | ---: |
| Dracula | 2,50 ms | 2,83 ms (4 threads) | **1,13 ms** (28.672 work-items) |
| Moby Dick | 3,88 ms | 3,09 ms (2 threads) | **1,71 ms** (28.672 work-items) |
| Dom Quixote | 9,61 ms | 5,30 ms (8 threads) | **2,99 ms** (28.672 work-items) |

### ParallelCPU: variação de threads

![ParallelCPU por número de threads](docs/cpu-threads.png)

### ParallelGPU: variação de work-items

![ParallelGPU por número de work-items](docs/gpu-workitems.png)

## Análise

**A GPU vence nos três livros, mas só com paralelismo suficiente.** Com 28 work-items (um por unidade de computação), a RTX 3060 é 8 a 10 vezes mais lenta que a versão serial: cada work-item percorre dezenas de milhares de caracteres sozinho, e um núcleo de GPU é muito mais lento que um núcleo de CPU. O tempo cai a cada multiplicação por 4 até 28.672 work-items, que é a melhor configuração em todos os livros (de 30 a 80 caracteres por work-item, conforme o livro). Lançar um work-item por caractere (ilimitado, mais de 2 milhões no Dom Quixote) volta a piorar: cada um faz uma única comparação, e o custo de escalonar tantos itens e de disputar o `atomic_inc` passa a pesar mais que o trabalho útil.

**O atraso da PCIe põe um piso no tempo da GPU.** O tempo medido da ParallelGPU não é só o do kernel: a cada chamada, `contar` converte o texto em `char[]`, aloca os buffers, copia o texto inteiro da RAM para a memória da placa pelo barramento PCIe (2 bytes por caractere, cerca de 4,7 MB no Dom Quixote) e lê o resultado de volta. Esse custo é proporcional ao tamanho do arquivo e não diminui com mais work-items. Os dados mostram isso: o melhor tempo da GPU cresce quase na mesma proporção que o arquivo (1,13 ms no Dracula contra 2,99 ms no Dom Quixote, 2,6× para um arquivo 2,7× maior). Por isso a vantagem da GPU é maior no livro maior (3,2× contra 2,2×): quanto mais trabalho de comparação, mais a transferência se dilui. Para textos pequenos, ou para uma busca que fizesse ainda menos conta por byte, a transferência poderia anular o ganho. Não separamos o tempo de transferência do tempo de kernel; medir os dois com `clGetEventProfilingInfo` seria o próximo passo.

**A CPU paralela só compensa no arquivo maior.** No Dracula, nenhuma quantidade de threads ganhou da SerialCPU (o melhor foi 0,88×). Em cerca de 2,5 ms de trabalho, criar o pool de threads, copiar cada parte com `substring` e juntar os `Future` custa quase tanto quanto contar. No Dom Quixote o ganho chega a 1,81× com 8 threads. É a Lei de Amdahl na prática: a parte fixa e serial (criação do pool, divisão do texto, soma final) limita o speedup, e ela pesa menos quando o arquivo é maior.

**Passar de 8 para 16 threads não ajudou.** Os 16 threads lógicos do 5700X são 8 núcleos com SMT, que dividem as mesmas unidades de execução e o mesmo cache. Numa tarefa que só lê memória e compara caracteres, o segundo thread de cada núcleo tem pouco a acrescentar, e no Dom Quixote o tempo até subiu um pouco (5,30 ms → 5,80 ms).

**Limitações.** Foram 3 amostras por configuração e alguns desvios são grandes (ParallelCPU com 2 threads no Dom Quixote: 9,70 ± 4,13 ms), então diferenças menores que meio milissegundo entre configurações vizinhas não devem ser lidas como tendência. Todos os tempos são de uma única máquina.

## Conclusão

![Speedup de todas as configurações sobre a SerialCPU](docs/speedup-mapa.png)

O mapa reúne o experimento inteiro: cada célula é o speedup de uma configuração sobre a SerialCPU no mesmo livro. A faixa vermelha no topo da GPU mostra que ela perde quando há poucos work-items, e a faixa verde embaixo mostra que ela ganha quando o paralelismo é grande o bastante para esconder a latência de cada núcleo e o custo de levar o texto pela PCIe. A CPU paralela fica perto de 1× nos livros menores e só se destaca no Dom Quixote. Para contar palavras em arquivos de alguns megabytes, a melhor escolha foi a GPU com algumas dezenas de milhares de work-items (2,2× a 3,2× mais rápida que a versão serial), e a vantagem tende a crescer com o tamanho do texto.
