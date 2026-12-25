from pathlib import Path
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
out = Path("target/corpus")
out.mkdir(parents=True, exist_ok=True)
fig, ax = plt.subplots(figsize=(3, 2))
ax.plot([0, 1, 2, 3], [0, 2, 1, 3])
ax.set_xlabel("x")
ax.set_ylabel("y")
fig.savefig(out / "matplotlib-lines.eps", format="eps")
plt.close(fig)
