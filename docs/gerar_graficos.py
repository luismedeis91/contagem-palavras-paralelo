# Gera os PNGs do relatório a partir de resultados/medias.csv.
# uv run --with matplotlib docs/gerar_graficos.py
import csv
from pathlib import Path

import matplotlib.pyplot as plt
from matplotlib.colors import TwoSlopeNorm

RAIZ = Path(__file__).resolve().parent.parent
LIVROS = ["Dracula.txt", "MobyDick.txt", "DonQuixote.txt"]
NOMES = {"Dracula.txt": "Dracula", "MobyDick.txt": "Moby Dick", "DonQuixote.txt": "Dom Quixote"}
COR = {"SerialCPU": "#6b7280", "ParallelCPU": "#2563eb", "ParallelGPU": "#16a34a"}

linhas = list(csv.DictReader(open(RAIZ / "resultados/medias.csv", encoding="utf-8")))
for l in linhas:
    l["t"] = float(l["tempo_medio_ms"])
    l["dp"] = float(l["desvio_padrao_ms"])

def de(metodo, livro):
    return [l for l in linhas if l["metodo"] == metodo and l["arquivo"] == livro]

serial = {lv: de("SerialCPU", lv)[0]["t"] for lv in LIVROS}

plt.rcParams.update({"font.family": "DejaVu Sans", "font.size": 10, "axes.spines.top": False,
                     "axes.spines.right": False, "figure.dpi": 150})

# 1. melhor configuração de cada método por livro
fig, ax = plt.subplots(figsize=(8, 4.2))
largura = 0.26
for k, metodo in enumerate(COR):
    ts, dps, rot = [], [], []
    for lv in LIVROS:
        melhor = min(de(metodo, lv), key=lambda l: l["t"])
        ts.append(melhor["t"]); dps.append(melhor["dp"]); rot.append(melhor["paralelismo"])
    xs = [i + (k - 1) * largura for i in range(len(LIVROS))]
    barras = ax.bar(xs, ts, largura, yerr=dps, capsize=3, color=COR[metodo], label=metodo)
    for b, r, t, d in zip(barras, rot, ts, dps):
        texto = f"{t:.2f} ms" if metodo == "SerialCPU" else f"{t:.2f} ms\n({r})"
        ax.text(b.get_x() + b.get_width() / 2, b.get_height() + d + 0.15, texto, ha="center", fontsize=7.5)
ax.set_xticks(range(len(LIVROS)), [NOMES[lv] for lv in LIVROS])
ax.set_ylabel("tempo médio (ms)")
ax.set_title("Melhor configuração de cada método (entre parênteses: threads ou work-items)")
ax.legend(frameon=False)
fig.tight_layout(); fig.savefig(RAIZ / "docs/melhor-por-metodo.png"); plt.close(fig)

# 2. ParallelCPU por número de threads
fig, ax = plt.subplots(figsize=(8, 4))
for lv, estilo in zip(LIVROS, ["o-", "s-", "^-"]):
    pts = de("ParallelCPU", lv)
    ax.errorbar([int(p["paralelismo"]) for p in pts], [p["t"] for p in pts], yerr=[p["dp"] for p in pts],
                fmt=estilo, capsize=3, label=NOMES[lv])
    ax.axhline(serial[lv], ls=":", lw=1, color=ax.lines[-1].get_color())
ax.set_xscale("log", base=2); ax.set_xticks([1, 2, 4, 8, 16], ["1", "2", "4", "8", "16"])
ax.set_xlabel("threads (pontilhado = SerialCPU do mesmo livro)"); ax.set_ylabel("tempo médio (ms)")
ax.set_title("ParallelCPU: Ryzen 7 5700X (8 núcleos, 16 threads)")
ax.legend(frameon=False)
fig.tight_layout(); fig.savefig(RAIZ / "docs/cpu-threads.png"); plt.close(fig)

# 3. ParallelGPU por work-items
fig, ax = plt.subplots(figsize=(8, 4))
for lv, estilo in zip(LIVROS, ["o-", "s-", "^-"]):
    pts = de("ParallelGPU", lv)
    fixos = [p for p in pts if p["paralelismo"] != "ilimitado"]
    ilim = [p for p in pts if p["paralelismo"] == "ilimitado"][0]
    ax.errorbar([int(p["paralelismo"]) for p in fixos], [p["t"] for p in fixos], yerr=[p["dp"] for p in fixos],
                fmt=estilo, capsize=3, label=NOMES[lv])
    cor = ax.lines[-1].get_color()
    ax.errorbar([200_000], [ilim["t"]], yerr=[ilim["dp"]], fmt=estilo[0], mfc="white", color=cor, capsize=3)
    ax.axhline(serial[lv], ls=":", lw=1, color=cor)
ax.set_xscale("log"); ax.set_yscale("log")
ax.set_xticks([28, 112, 448, 1792, 7168, 28672, 200_000],
              ["28", "112", "448", "1792", "7168", "28672", "1 por\ncaractere"])
ax.set_xlabel("work-items (pontilhado = SerialCPU do mesmo livro)"); ax.set_ylabel("tempo médio (ms, log)")
ax.set_title("ParallelGPU: RTX 3060 (28 unidades de computação)")
ax.legend(frameon=False)
fig.tight_layout(); fig.savefig(RAIZ / "docs/gpu-workitems.png"); plt.close(fig)

# 4. o fechamento: speedup de todas as configurações sobre a SerialCPU
configs = [("ParallelCPU", p) for p in ["1", "2", "4", "8", "16"]] + \
          [("ParallelGPU", p) for p in ["28", "112", "448", "1792", "7168", "28672", "ilimitado"]]
mat = [[serial[lv] / next(l["t"] for l in de(m, lv) if l["paralelismo"] == p) for lv in LIVROS] for m, p in configs]
fig, ax = plt.subplots(figsize=(6.6, 7.2))
img = ax.imshow(mat, cmap="RdYlGn", norm=TwoSlopeNorm(vmin=0.1, vcenter=1, vmax=3.3), aspect="auto")
for i, linha in enumerate(mat):
    for j, s in enumerate(linha):
        ax.text(j, i, f"{s:.2f}×", ha="center", va="center", fontsize=10,
                fontweight="bold" if s == max(c[j] for c in mat) else "normal")
ax.set_xticks(range(3), [NOMES[lv] for lv in LIVROS]); ax.xaxis.tick_top()
ax.set_yticks(range(len(configs)), [f"CPU · {p} thr" if m == "ParallelCPU" else
                                    f"GPU · {'1/caractere' if p == 'ilimitado' else p + ' wi'}" for m, p in configs])
ax.axhline(4.5, color="black", lw=1.5)
ax.spines[:].set_visible(False); ax.tick_params(length=0)
fig.colorbar(img, ax=ax, shrink=0.6, label="speedup sobre a SerialCPU (verde > 1 > vermelho)")
ax.set_title("Quem ganha da versão serial, e por quanto\n(negrito = melhor configuração do livro)\n", fontsize=12)
fig.tight_layout(); fig.savefig(RAIZ / "docs/speedup-mapa.png"); plt.close(fig)
print("ok")
