"""Обучение линейного softmax-классификатора на замороженных эмбеддингах."""
from collections import defaultdict
from hashlib import sha256
import numpy as np


def train_centers(x, y, num_classes):
    centers = np.stack([x[y == i].mean(axis=0) for i in range(num_classes)])
    return centers / np.maximum(np.linalg.norm(centers, axis=1, keepdims=True), 1e-8)


def validation_mask(rows):
    by_class = defaultdict(lambda: defaultdict(list))
    for i, row in enumerate(rows):
        group = row.get("group") or row.get("author", "unknown")
        by_class[row["category"]][str(group).casefold()].append(i)
    mask = np.zeros(len(rows), dtype=bool)
    for category, groups in by_class.items():
        if len(groups) < 2:
            continue
        target = max(1, round(0.20 * sum(map(len, groups.values()))))
        order = sorted(groups, key=lambda a: (abs(len(groups[a]) - target),
                       sha256((category + a + "validation-6").encode()).digest()))
        mask[groups[order[0]]] = True
    return mask


def softmax(z):
    e = np.exp(z-z.max(axis=1, keepdims=True))
    return e/e.sum(axis=1, keepdims=True)


def fit(x, y, labels, epochs, validation=None):
    k, d = labels.shape
    centers = train_centers(x, y, k)
    initial = (35.0 * labels + 12.0 * centers).astype(np.float64)
    w = initial.copy()
    b = np.zeros(k)
    mw, vw = np.zeros_like(w), np.zeros_like(w)
    mb, vb = np.zeros_like(b), np.zeros_like(b)
    sample_weights = 1.0 / (k * np.bincount(y, minlength=k)[y])
    history = []
    for epoch in range(1, epochs + 1):
        probs = softmax(x @ w.T + b)
        grad = probs.copy()
        grad[np.arange(len(y)), y] -= 1
        grad *= sample_weights[:, None]
        gw = grad.T @ x + 0.0007 * (w - initial)
        gb = grad.sum(axis=0) + 0.0007 * b
        mw, vw = 0.9*mw + 0.1*gw, 0.999*vw + 0.001*gw**2
        mb, vb = 0.9*mb + 0.1*gb, 0.999*vb + 0.001*gb**2
        rate = 0.025 * np.sqrt(1-0.999**epoch) / (1-0.9**epoch)
        w -= rate * mw / (np.sqrt(vw) + 1e-8)
        b -= rate * mb / (np.sqrt(vb) + 1e-8)
        if validation is not None and epoch % 5 == 0:
            vx, vy = validation
            pv = softmax(vx @ w.T + b)
            nll = -np.log(np.maximum(pv[np.arange(len(vy)), vy], 1e-12))
            balanced = np.mean([nll[vy == i].mean() for i in np.unique(vy)])
            history.append(dict(epoch=epoch, loss=round(float(balanced), 6),
                                correct=int((pv.argmax(axis=1) == vy).sum())))
    return w.astype(np.float32), b.astype(np.float32), centers, history


def train_linear(rows, vectors, keys, labels):
    candidates = [r for r in rows if r["split"] in ("train", "train_extra")]
    x = np.stack([vectors[r["id"]] for r in candidates])
    y = np.array([keys.index(r["category"]) for r in candidates])
    mask = validation_mask(candidates)
    *_, history = fit(x[~mask], y[~mask], labels, 100, (x[mask], y[mask]))
    selected = min(history, key=lambda item: item["loss"])
    w, b, centers, _ = fit(x, y, labels, selected["epoch"])
    info = dict(epochs=selected["epoch"], optimization="Adam", loss="balanced cross-entropy + L2",
                validation=int(mask.sum()), validation_fit=int((~mask).sum()), training=len(x),
                validation_history=history, validation_choice=selected)
    return dict(linear_w=w, linear_b=b, linear_centers=centers), info
