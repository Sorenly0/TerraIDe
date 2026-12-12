"""Дообучение классификационной головы MobileCLIP-S2 с аугментацией фото.

Визуальный энкодер остаётся замороженным. Аугментации применяются только
к исходным фотографиям обучающей выборки; контрольные изображения не меняются.
"""
from collections import Counter
import json
from pathlib import Path
import sys

import numpy as np
from PIL import Image, ImageEnhance, ImageOps

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
sys.path.insert(0, str(Path(__file__).resolve().parent))

from classifier import CHECKPOINTS, Encoder, KEYS, MODELS, decode_image, normalized, score
from linear_head import softmax, validation_mask
from train import evaluate


def make_augmentations(image):
    """Небольшие реалистичные изменения без изменения класса изделия."""
    image = image.convert("RGB")
    white = (255, 255, 255)
    contrast = ImageEnhance.Contrast(image).enhance(1.08)
    bright = ImageEnhance.Brightness(image).enhance(1.10)
    return [
        ImageOps.mirror(image),
        image.rotate(6, resample=Image.Resampling.BICUBIC, expand=False, fillcolor=white),
        image.rotate(-6, resample=Image.Resampling.BICUBIC, expand=False, fillcolor=white),
        ImageEnhance.Brightness(contrast).enhance(0.90),
        ImageEnhance.Color(bright).enhance(0.92),
    ]


def encode_augmentations(rows, vectors, encoder):
    result = {}
    image_rows = [row for row in rows if row.get("image")]
    for index, row in enumerate(image_rows, start=1):
        image, _ = decode_image((ROOT / row["image"]).read_bytes())
        result[row["id"]] = [encoder.encode(view) for view in make_augmentations(image)]
        if index % 20 == 0 or index == len(image_rows):
            print(f"Аугментация: {index}/{len(image_rows)} фото")
    return result


def expand_rows(rows, vectors, augmented):
    """Каждый исходный пример имеет одинаковый суммарный вес."""
    counts = Counter(row["category"] for row in rows)
    features, targets, weights = [], [], []
    for row in rows:
        label = KEYS.index(row["category"])
        views = [vectors[row["id"]], *augmented.get(row["id"], [])]
        per_view_weight = 1.0 / (len(KEYS) * counts[row["category"]] * len(views))
        for vector in views:
            features.append(vector)
            targets.append(label)
            weights.append(per_view_weight)
    return (np.asarray(features, dtype=np.float32),
            np.asarray(targets, dtype=np.int64),
            np.asarray(weights, dtype=np.float64))


def fit_weighted(x, y, sample_weights, labels, epochs, validation=None):
    """Adam для линейной softmax-головы с балансировкой классов и L2."""
    class_count, dimensions = labels.shape
    centers = []
    for label in range(class_count):
        selected = y == label
        if not np.any(selected):
            raise ValueError(f"В обучении отсутствует класс {KEYS[label]}")
        center = np.average(x[selected], axis=0, weights=sample_weights[selected])
        centers.append(center)
    centers = normalized(np.asarray(centers, dtype=np.float32))

    initial = (35.0 * labels + 12.0 * centers).astype(np.float64)
    w = initial.copy()
    b = np.zeros(class_count, dtype=np.float64)
    mw, vw = np.zeros_like(w), np.zeros_like(w)
    mb, vb = np.zeros_like(b), np.zeros_like(b)
    sample_weights = sample_weights / sample_weights.sum()
    history = []

    for epoch in range(1, epochs + 1):
        probabilities = softmax(x @ w.T + b)
        gradient = probabilities.copy()
        gradient[np.arange(len(y)), y] -= 1
        gradient *= sample_weights[:, None]
        grad_w = gradient.T @ x + 0.0007 * (w - initial)
        grad_b = gradient.sum(axis=0) + 0.0007 * b

        mw = 0.9 * mw + 0.1 * grad_w
        vw = 0.999 * vw + 0.001 * grad_w ** 2
        mb = 0.9 * mb + 0.1 * grad_b
        vb = 0.999 * vb + 0.001 * grad_b ** 2
        rate = 0.025 * np.sqrt(1 - 0.999 ** epoch) / (1 - 0.9 ** epoch)
        w -= rate * mw / (np.sqrt(vw) + 1e-8)
        b -= rate * mb / (np.sqrt(vb) + 1e-8)

        if validation is not None and epoch % 5 == 0:
            vx, vy = validation
            pv = softmax(vx @ w.T + b)
            nll = -np.log(np.maximum(pv[np.arange(len(vy)), vy], 1e-12))
            balanced_loss = np.mean([nll[vy == label].mean()
                                     for label in np.unique(vy)])
            history.append({
                "epoch": epoch,
                "loss": round(float(balanced_loss), 6),
                "correct": int((pv.argmax(axis=1) == vy).sum()),
                "validation": int(len(vy)),
            })

    return w.astype(np.float32), b.astype(np.float32), centers, history


def subset_metrics(result, rows, split, image_only=None):
    by_id = {row["id"]: row for row in rows}
    predictions = [
        item for item in result["predictions"]
        if item["id"] in by_id
        and by_id[item["id"]]["split"] == split
        and (image_only is None or bool(by_id[item["id"]].get("image")) == image_only)
    ]
    if not predictions:
        return {"count": 0}
    known = [item for item in predictions if item["target"] != "outside"]
    outside = [item for item in predictions if item["target"] == "outside"]
    return {
        "count": len(predictions),
        "top1": sum(item["first"] == item["target"] for item in known),
        "top3": sum(item["target"] in item.get("top3", []) for item in known)
                if known and "top3" in known[0] else None,
        "accepted_correct": sum(item["first"] == item["target"] and not item["rejected"]
                                 for item in known),
        "rejected": sum(item["rejected"] for item in outside),
    }


def compact_metrics(result, rows):
    by_id = {row["id"]: row for row in rows}
    predictions = result["predictions"]

    def measure(split, image):
        chosen = [p for p in predictions
                  if by_id[p["id"]]["split"] == split
                  and bool(by_id[p["id"]].get("image")) is image]
        known = [p for p in chosen if p["target"] != "outside"]
        outside = [p for p in chosen if p["target"] == "outside"]
        return {
            "count": len(known),
            "top1": sum(p["first"] == p["target"] for p in known),
            "accepted_correct": sum(p["first"] == p["target"] and not p["rejected"] for p in known),
            "outside_count": len(outside),
            "outside_rejected": sum(p["rejected"] for p in outside),
        }

    return {
        "test_photos": measure("test", True),
        "test_recipe_features": measure("test", False),
        "new_test_recipe_features": measure("new_test", False),
        "outside_photos": measure("outside_test", True),
    }


def load_bank(path):
    with np.load(path, allow_pickle=False) as archive:
        return {key: archive[key] for key in (
            "labels", "centers", "other", "linear_w", "linear_b", "linear_centers"
        )}


def main():
    rows = json.loads((ROOT / "dataset/manifest.json").read_text(encoding="utf-8"))
    candidates = [row for row in rows if row["split"] in ("train", "train_extra")]
    if len(KEYS) != 24:
        raise ValueError(f"Ожидалось 24 класса, найдено {len(KEYS)}")

    encoder = Encoder()
    with np.load(ROOT / "dataset/recipe_features.npz", allow_pickle=False) as saved:
        vectors = dict(zip(saved["ids"].tolist(), saved["vectors"]))

    for index, row in enumerate(rows, start=1):
        if row.get("image"):
            image, _ = decode_image((ROOT / row["image"]).read_bytes())
            vectors[row["id"]] = encoder.encode(image)
        if index % 30 == 0 or index == len(rows):
            print(f"Исходные признаки: {index}/{len(rows)} примеров")

    mask = validation_mask(candidates)
    validation_rows = [row for row, is_validation in zip(candidates, mask) if is_validation]
    training_rows = [row for row, is_validation in zip(candidates, mask) if not is_validation]
    if not validation_rows:
        raise ValueError("Не удалось сформировать независимую валидационную выборку.")

    print(f"Train originals: {len(training_rows)}, validation originals: {len(validation_rows)}")
    print("Вычисление пяти аугментированных представлений для обучающих фото...")
    augmented_train = encode_augmentations(training_rows, vectors, encoder)

    x_train, y_train, weights_train = expand_rows(training_rows, vectors, augmented_train)
    x_val = np.stack([vectors[row["id"]] for row in validation_rows]).astype(np.float32)
    y_val = np.asarray([KEYS.index(row["category"]) for row in validation_rows], dtype=np.int64)

    with np.load(MODELS / "text.npz", allow_pickle=False) as saved:
        if list(saved["ids"]) != KEYS:
            raise ValueError("Порядок классов текстового чекпоинта изменился.")
        labels = saved["labels"]
        other = saved["other"]

    # Подбор числа эпох только по авторо-разделённой валидационной выборке.
    w_tmp, b_tmp, centers_tmp, history = fit_weighted(
        x_train, y_train, weights_train, labels, 100, (x_val, y_val)
    )
    if not history:
        raise ValueError("Не удалось получить историю валидации.")
    selected = min(history, key=lambda item: item["loss"])
    print(f"Выбрано эпох: {selected['epoch']}; validation loss: {selected['loss']}")

    # После выбора эпох обучаем финальную голову на всех train/train_extra.
    print("Подготовка финального набора аугментаций...")
    augmented_all = dict(augmented_train)
    remaining = [row for row in candidates if row.get("image") and row["id"] not in augmented_all]
    augmented_all.update(encode_augmentations(remaining, vectors, encoder))
    x_all, y_all, weights_all = expand_rows(candidates, vectors, augmented_all)
    w, b, centers, _ = fit_weighted(
        x_all, y_all, weights_all, labels, selected["epoch"]
    )

    candidate_bank = {
        "labels": labels,
        "centers": centers,
        "other": other,
        "linear_w": w,
        "linear_b": b,
        "linear_centers": centers,
    }
    baseline_bank = load_bank(MODELS / "heads.npz")

    baseline_results = {
        key: evaluate(rows, vectors, baseline_bank, key)
        for key in CHECKPOINTS
    }
    candidate_results = {
        key: evaluate(rows, vectors, candidate_bank, key)
        for key in CHECKPOINTS
    }

    baseline_trained = compact_metrics(baseline_results["trained"], rows)
    candidate_trained = compact_metrics(candidate_results["trained"], rows)
    report = {
        "method": "MobileCLIP-S2 frozen visual encoder + augmented linear softmax head",
        "augmentation": [
            "horizontal flip",
            "rotation -6 degrees",
            "rotation +6 degrees",
            "brightness 0.90 and contrast 1.08",
            "brightness 1.10 and color 0.92",
        ],
        "encoder": "MobileCLIP-S2",
        "image_size": 256,
        "features": 512,
        "classes": len(KEYS),
        "train_originals": len(candidates),
        "training_rows_after_augmentation": int(len(x_all)),
        "validation_originals": len(validation_rows),
        "fit": {
            "optimization": "Adam",
            "loss": "class-balanced cross-entropy + L2",
            "selected_epochs": selected["epoch"],
            "validation_choice": selected,
            "validation_history": history,
        },
        "baseline": baseline_trained,
        "candidate": candidate_trained,
        "all_baseline_checkpoints": {
            key: compact_metrics(value, rows) for key, value in baseline_results.items()
        },
        "all_candidate_checkpoints": {
            key: compact_metrics(value, rows) for key, value in candidate_results.items()
        },
        "promotion": "Candidate is saved separately; active heads.npz is not overwritten.",
        "notes": [
            "Validation authors are separated before augmentation.",
            "Only train/train_extra examples are used for fitting.",
            "Test and outside_test images are never augmented or used for fitting.",
            "new_test contains recipe feature vectors, not raw photographs.",
        ],
    }

    temp_model = MODELS / "heads_augmented.tmp.npz"
    np.savez_compressed(temp_model, ids=np.array(KEYS), **candidate_bank)
    temp_model.replace(MODELS / "heads_augmented.npz")

    temp_report = MODELS / "evaluation_augmented.tmp.json"
    temp_report.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n",
                           encoding="utf-8")
    temp_report.replace(MODELS / "evaluation_augmented.json")

    print("BASELINE:", json.dumps(baseline_trained, ensure_ascii=False))
    print("CANDIDATE:", json.dumps(candidate_trained, ensure_ascii=False))
    print("CANDIDATE CHECKPOINT:", MODELS / "heads_augmented.npz")


if __name__ == "__main__":
    main()
