# Análise comparativa de algoritmos com uso de paralelismo

**Autores:** Luis Eduardo Medeiros Figueiredo e Gustavo Chaves Macedo\
**Disciplina:** Computação Paralela e Concorrente, prof. Izequiel Norões, Unifor, 2026.2\
**Repositório:** [github.com/luismedeis91/contagem-palavras-paralelo](https://github.com/luismedeis91/contagem-palavras-paralelo)\
**Palavras-chave:** computação paralela, GPU, OpenCL, pool de threads, Lei de Amdahl

## Resumo

Este trabalho conta as ocorrências da palavra "the" em três livros do Project Gutenberg com três versões em Java. A SerialCPU percorre o texto num único laço. A ParallelCPU divide o texto entre as threads de um pool. A ParallelGPU distribui as posições do texto entre work-items de OpenCL. Medimos 39 configurações, com 3 amostras cada, num Ryzen 7 5700X com uma RTX 3060. A GPU foi a mais rápida nos três livros, com 28.672 work-items. No Dom Quixote, ela foi 3,22 vezes mais rápida que a SerialCPU. A ParallelCPU chegou a 1,81 vez com 8 threads no Dom Quixote e perdeu para a SerialCPU no Dracula. Nos dois métodos paralelos, a vantagem cresce com o tamanho do texto, porque o custo fixo de cada chamada pesa menos.

## Introdução

A atividade pede três implementações do mesmo problema, uma serial na CPU, uma paralela na CPU e uma paralela na GPU. Cada uma deve rodar com pelo menos 3 amostras e com variação do número de núcleos. Os tempos vão para um CSV e viram gráficos. Queríamos responder duas perguntas. Qual método conta mais rápido? A partir de quanto trabalho o paralelismo compensa o próprio custo?

A SerialCPU é a base de comparação. A ParallelCPU mede o ganho de dividir o texto entre os núcleos da CPU. A ParallelGPU mede o ganho de espalhar as posições do texto por milhares de work-items. As três rodam sobre os mesmos livros, com a mesma regra de contagem, e comparamos os tempos de cada configuração com o da SerialCPU no mesmo livro.

## Metodologia

### Regra de contagem

A contagem ignora a diferença entre maiúsculas e minúsculas. Uma palavra é qualquer sequência de letras, números ou apóstrofos. Os três métodos usam a mesma tabela de 65.536 posições, uma para cada `char` do Java. Para cada caractere, a tabela guarda a versão minúscula, ou 0 se o caractere separa palavras. Assim "The", "the" e "THE" contam igual, e "there" não conta.

### Os três métodos

- **SerialCPU.** Um laço lê o texto uma vez, consulta a tabela a cada caractere e soma 1 quando uma palavra termina exatamente igual a "the".
- **ParallelCPU.** Um `ExecutorService` de tamanho fixo recebe N tarefas. A thread principal corta o texto em N fatias de tamanho parecido e avança cada corte até o próximo espaço, para não partir uma palavra entre duas fatias. Cada thread roda a SerialCPU na sua fatia, e a thread principal soma os resultados dos `Future`.
- **ParallelGPU.** O kernel OpenCL recebe o texto como `ushort`. Com W work-items, o work-item de número `id` testa as posições `id`, `id + W`, `id + 2W` e assim por diante. Em cada posição, ele confere se ali começa uma palavra, se os 3 caracteres batem com "the" e se a palavra acaba logo depois. Quando as três condições valem, ele soma 1 no total com `atomic_inc`. A tabela vai para a GPU uma única vez, na inicialização. O texto vai a cada chamada.

### Medição

O programa lê cada livro antes de medir, então a leitura do disco fica fora do tempo. Antes das medições de cada livro, ele roda os três métodos uma vez para aquecer a JVM. Cada configuração roda 3 vezes, e `System.nanoTime` mede a chamada inteira de `contar`. Na GPU, essa chamada inclui a conversão do texto para `char[]`, a criação dos buffers, a cópia pela PCIe, o kernel e a leitura do resultado.

O programa detecta no hardware o paralelismo que vai testar:

- **ParallelCPU:** potências de 2 até o número de núcleos lógicos. Nesta máquina, 1, 2, 4, 8 e 16 threads.
- **ParallelGPU:** de 1 work-item por unidade de computação até a GPU cheia, multiplicando por 4 a cada passo, e por fim 1 work-item por caractere. Nesta máquina, 28, 112, 448, 1.792, 7.168 e 28.672 work-items, mais o caso de 1 por caractere.

### Análise estatística

Para cada configuração, calculamos a média e o desvio padrão amostral das 3 execuções. O speedup de uma configuração é o tempo médio da SerialCPU no mesmo livro dividido pelo tempo médio da configuração. Para a ParallelCPU, a métrica de Karp-Flatt estima a fração serial do programa a partir do speedup medido.

### Ambiente

| Item | Valor |
| --- | --- |
| CPU | AMD Ryzen 7 5700X, 8 núcleos e 16 threads |
| GPU | NVIDIA GeForce RTX 3060, 28 unidades de computação, via OpenCL e JOCL 2.0.4 |
| Palavra buscada | `the` |
| Amostras | 3 por configuração, depois de 1 execução de aquecimento |

### Amostras

Os textos fornecidos pelo professor estão em `amostras/`.

| Livro | Tamanho | Caracteres | Ocorrências de "the" |
| --- | ---: | ---: | ---: |
| Dracula | 0,87 MB | 865.207 | 8.104 |
| Moby Dick | 1,25 MB | 1.238.312 | 14.727 |
| Dom Quixote | 2,35 MB | 2.318.585 | 22.481 |

As três versões encontraram o mesmo número de ocorrências nas 39 configurações. A divisão do trabalho não perdeu nem duplicou palavras.

## Resultados e discussão

Os dados brutos estão em [`resultados/amostras.csv`](resultados/amostras.csv), e as médias com desvio padrão estão em [`resultados/medias.csv`](resultados/medias.csv). O script `docs/gerar_graficos.py` gera os gráficos abaixo a partir desse CSV.

### Melhor configuração de cada método

![Melhor configuração de cada método](docs/melhor-por-metodo.png)

| Livro | SerialCPU | ParallelCPU, melhor | ParallelGPU, melhor |
| --- | ---: | ---: | ---: |
| Dracula | 2,50 ms | 2,83 ms com 4 threads | **1,13 ms** com 28.672 work-items |
| Moby Dick | 3,88 ms | 3,09 ms com 2 threads | **1,71 ms** com 28.672 work-items |
| Dom Quixote | 9,61 ms | 5,30 ms com 8 threads | **2,99 ms** com 28.672 work-items |

### Todas as configurações

Tempo médio em milissegundos, com o desvio padrão das 3 amostras.

| Configuração | Dracula | Moby Dick | Dom Quixote |
| --- | ---: | ---: | ---: |
| SerialCPU | 2,50 ± 0,08 | 3,88 ± 0,31 | 9,61 ± 0,20 |
| ParallelCPU, 1 thread | 2,84 ± 0,04 | 4,14 ± 0,77 | 10,33 ± 0,58 |
| ParallelCPU, 2 threads | 3,38 ± 0,16 | 3,09 ± 0,50 | 9,70 ± 4,13 |
| ParallelCPU, 4 threads | 2,83 ± 0,16 | 3,53 ± 0,76 | 5,54 ± 1,02 |
| ParallelCPU, 8 threads | 2,90 ± 0,28 | 3,14 ± 0,31 | 5,30 ± 0,76 |
| ParallelCPU, 16 threads | 2,92 ± 0,63 | 3,16 ± 0,65 | 5,80 ± 0,66 |
| ParallelGPU, 28 work-items | 21,35 ± 3,19 | 31,85 ± 2,23 | 94,06 ± 20,83 |
| ParallelGPU, 112 | 8,75 ± 3,35 | 10,17 ± 0,25 | 16,80 ± 0,61 |
| ParallelGPU, 448 | 2,65 ± 0,18 | 4,14 ± 0,70 | 6,74 ± 0,25 |
| ParallelGPU, 1.792 | 1,72 ± 0,28 | 2,46 ± 0,31 | 3,84 ± 0,19 |
| ParallelGPU, 7.168 | 1,29 ± 0,11 | 2,93 ± 1,25 | 4,01 ± 1,08 |
| ParallelGPU, 28.672 | 1,13 ± 0,31 | 1,71 ± 0,40 | 2,99 ± 0,10 |
| ParallelGPU, 1 por caractere | 1,48 ± 0,22 | 2,98 ± 1,17 | 5,28 ± 0,26 |

### ParallelCPU com variação de threads

![ParallelCPU por número de threads](docs/cpu-threads.png)

### ParallelGPU com variação de work-items

![ParallelGPU por número de work-items](docs/gpu-workitems.png)

### Discussão

**A GPU vence nos três livros, desde que tenha work-items suficientes.** Com 28 work-items, um por unidade de computação, a RTX 3060 fica de 8 a 10 vezes mais lenta que a SerialCPU. Cada work-item percorre dezenas de milhares de caracteres sozinho, e um núcleo de GPU é bem mais lento que um núcleo de CPU. O tempo cai a cada multiplicação por 4 até 28.672 work-items, a melhor configuração nos três livros. Nesse ponto, cada work-item testa de 30 a 81 posições, conforme o livro. Com 1 work-item por caractere, são mais de 2 milhões de work-items no Dom Quixote, e o tempo volta a subir. Cada um faz uma única comparação, e escalonar tantos itens custa mais que o trabalho útil.

**A cópia pela PCIe dá um piso ao tempo da GPU.** A cada chamada, `contar` converte o texto em `char[]`, cria os buffers, copia o texto inteiro da RAM para a memória da placa e lê o resultado de volta. São 2 bytes por caractere, cerca de 4,6 MB no Dom Quixote. Esse custo cresce com o arquivo e não diminui com mais work-items. O melhor tempo da GPU cresce quase na mesma proporção que o texto. Ele vai de 1,13 ms no Dracula a 2,99 ms no Dom Quixote, 2,6 vezes mais tempo para 2,7 vezes mais texto. A vantagem sobre a SerialCPU sobe de 2,21 para 3,22 vezes, porque a parte fixa da chamada se dilui no texto maior. Num texto pequeno, ou numa busca com menos conta por byte, a cópia pode anular o ganho. Não separamos o tempo da cópia do tempo do kernel. Medir os dois com `clGetEventProfilingInfo` seria o próximo passo.

**A ParallelCPU só compensa no livro maior.** No Dracula, nenhuma quantidade de threads ganhou da SerialCPU, e o melhor speedup foi 0,88. São só 2,5 ms de trabalho, e criar o pool, copiar cada fatia com `substring` e juntar os `Future` custa quase o mesmo que contar. No Dom Quixote, o speedup chega a 1,81 com 8 threads.

**A Lei de Amdahl explica o teto da ParallelCPU.** Pela Lei de Amdahl, se uma fração f do trabalho é serial, o speedup com p processadores é 1 / (f + (1 − f) / p) e nunca passa de 1 / f. A métrica de Karp-Flatt estima f a partir do speedup medido. Com speedup de 1,81 e 8 threads no Dom Quixote, f fica em torno de 0,49. Com f = 0,49, o teto é 2,05, mesmo com infinitos núcleos. A curva teórica acompanha os pontos de 4 e 8 threads, com speedups medidos de 1,74 e 1,81. Com 2 threads, a medição oscilou demais para comparar, com desvio de 4,13 ms. A parte serial é tudo que a thread principal faz sozinha: criar o pool, copiar o texto nas fatias com `substring` e somar os resultados. Para passar de 2 vezes, seria preciso encolher essa parte, por exemplo passando a cada thread o início e o fim da fatia em vez de uma cópia.

**Passar de 8 para 16 threads não ajudou.** Os 16 threads lógicos do 5700X são 8 núcleos com SMT, que dividem as mesmas unidades de execução e o mesmo cache. Numa tarefa que só lê memória e compara caracteres, o segundo thread de cada núcleo acrescenta pouco. No Dom Quixote, o tempo subiu de 5,30 para 5,80 ms.

**Limitações.** Medimos 3 amostras por configuração, e alguns desvios são grandes. A ParallelCPU com 2 threads no Dom Quixote levou 9,70 ± 4,13 ms. Por isso, diferenças menores que meio milissegundo entre configurações vizinhas não indicam tendência. Todos os tempos vêm de uma única máquina.

## Conclusão

![Speedup de todas as configurações sobre a SerialCPU](docs/speedup-mapa.png)

Cada célula do mapa é o speedup de uma configuração sobre a SerialCPU no mesmo livro. A faixa vermelha no topo da GPU mostra que ela perde com poucos work-items. A faixa verde embaixo mostra que ela ganha quando o paralelismo cobre a lentidão de cada núcleo e o custo de levar o texto pela PCIe. A ParallelCPU fica perto de 1 nos livros menores e só se destaca no Dom Quixote, limitada pela parte serial. Para contar palavras em arquivos de alguns megabytes, a melhor escolha foi a GPU com 28.672 work-items, de 2,2 a 3,2 vezes mais rápida que a SerialCPU. Nos nossos dados, a vantagem cresce com o tamanho do texto.

## Referências

- AMDAHL, G. M. Validity of the single processor approach to achieving large scale computing capabilities. *AFIPS Spring Joint Computer Conference*, 1967.
- KARP, A. H.; FLATT, H. P. Measuring parallel processor performance. *Communications of the ACM*, v. 33, n. 5, 1990.
- KHRONOS GROUP. *The OpenCL Specification*. https://www.khronos.org/opencl/
- JOCL: Java bindings for OpenCL, versão 2.0.4. http://www.jocl.org/
- ORACLE. *Java SE API: java.util.concurrent.ExecutorService*. https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/concurrent/ExecutorService.html
- PROJECT GUTENBERG. *Dracula* (#345), *Moby Dick* (#2701) e *Dom Quixote* (#996). https://www.gutenberg.org/

## Anexos

### Código das implementações

- [`SerialCPU.java`](https://github.com/luismedeis91/contagem-palavras-paralelo/blob/main/src/contagem/SerialCPU.java): laço serial e tabela de caracteres.
- [`ParallelCPU.java`](https://github.com/luismedeis91/contagem-palavras-paralelo/blob/main/src/contagem/ParallelCPU.java): divisão do texto e pool de threads.
- [`ParallelGPU.java`](https://github.com/luismedeis91/contagem-palavras-paralelo/blob/main/src/contagem/ParallelGPU.java): kernel OpenCL e chamada pela JOCL.
- [`Main.java`](https://github.com/luismedeis91/contagem-palavras-paralelo/blob/main/src/contagem/Main.java): execução das configurações, medição e gravação dos CSVs.
- [`Graficos.java`](https://github.com/luismedeis91/contagem-palavras-paralelo/blob/main/src/contagem/Graficos.java): gráfico de barras em Java Swing.
- [`docs/gerar_graficos.py`](https://github.com/luismedeis91/contagem-palavras-paralelo/blob/main/docs/gerar_graficos.py): gráficos deste relatório.

### Apresentação

A apresentação da aula está em [`docs/apresentacao.html`](docs/apresentacao.html). É um arquivo único que abre direto no navegador. A seta para a direita avança, a seta para a esquerda volta, F liga a tela cheia e M liga ou desliga o som.

### Como executar

É preciso ter o JDK 17 ou superior. A versão GPU precisa de um driver com OpenCL. Sem ele, o programa pula a ParallelGPU.

```bash
javac -cp lib/jocl-2.0.4.jar -d out src/contagem/*.java
java --enable-native-access=ALL-UNNAMED -cp out:lib/jocl-2.0.4.jar contagem.Main        # no Windows, use ; no lugar de :
```

O topo de `Main.java` define o experimento em `ARQUIVOS`, `PALAVRA` e `AMOSTRAS`. Cada execução apaga os resultados anteriores e grava dois arquivos:

- `resultados/amostras.csv`: `metodo,arquivo,palavra,paralelismo,dispositivo,amostra,ocorrencias,tempo_ms`
- `resultados/medias.csv`: `metodo,arquivo,palavra,paralelismo,dispositivo,ocorrencias,tempo_medio_ms,desvio_padrao_ms`

Ao terminar, o `Main` abre os gráficos em Java Swing. Para abrir de novo sem medir:

```bash
java -cp out contagem.Graficos
```

A janela mostra o tempo médio de cada método por livro, lido de `resultados/medias.csv`. Os menus escolhem a quantidade de threads da ParallelCPU e de work-items da ParallelGPU.

Para regerar os PNGs deste relatório:

```bash
uv run --with matplotlib docs/gerar_graficos.py
```

### Link do projeto

[https://github.com/luismedeis91/contagem-palavras-paralelo](https://github.com/luismedeis91/contagem-palavras-paralelo)
