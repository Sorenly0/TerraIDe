"""Image-only fine-tuning for the MobileCLIP-S2 bakery classifier."""
from collections import Counter
import json
from pathlib import Path
import sys

import numpy as np
from PIL import Image, ImageEnhance, ImageOps

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
sys.path.insert(0, str(Path(__file__).resolve().parent))

from bread_pairs import load_pair_heads
from photo_archive import check_archive
from classifier import CHECKPOINTS, Encoder, KEYS, MODELS, decode_image, load_bread_references, load_outside_references, normalized
from linear_head import softmax, validation_mask
from train import evaluate


def make_augmentations(image):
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


def encode_images(rows, encoder):
    vectors = {}
    for index, row in enumerate(rows, start=1):
        image, _ = decode_image((ROOT / row["image"]).read_bytes())
        vectors[row["id"]] = encoder.encode(image)
        if index % 20 == 0 or index == len(rows):
            print(f"Изображения: {index}/{len(rows)}")
    return vectors


def encode_augmentations(rows, encoder):
    result = {}
    for index, row in enumerate(rows, start=1):
        image, _ = decode_image((ROOT / row["image"]).read_bytes())
        result[row["id"]] = [encoder.encode(view) for view in make_augmentations(image)]
        if index % 10 == 0 or index == len(rows):
            print(f"Аугментации: {index}/{len(rows)}")
    return result


def expand_rows(rows, vectors, augmented):
    def group_key(row):
        value = row.get("group") or row.get("author")
        normalized_value = str(value or "").strip().casefold()
        if normalized_value in ("", "unknown", "unknown author", "unknown author unknown author"):
            return str(row["id"])
        return normalized_value

    group_counts = Counter(
        (row["category"], group_key(row))
        for row in rows
    )
    unique_groups = {
        (row["category"], group_key(row))
        for row in rows
    }
    groups_per_class = Counter(category for category, _ in unique_groups)
    features, targets, weights = [], [], []
    for row in rows:
        category = row["category"]
        group = group_key(row)
        label = KEYS.index(category)
        views = [vectors[row["id"]], *augmented.get(row["id"], [])]
        # Equal total weight per class, then per source group, then per photo.
        # This prevents one prolific photographer/brand from dominating a class.
        per_view_weight = 1.0 / (
            len(KEYS)
            * groups_per_class[category]
            * group_counts[(category, group)]
            * len(views)
        )
        for vector in views:
            features.append(vector)
            targets.append(label)
            weights.append(per_view_weight)
    return (
        np.asarray(features, dtype=np.float32),
        np.asarray(targets, dtype=np.int64),
        np.asarray(weights, dtype=np.float64),
    )


def fit_weighted(x, y, sample_weights, labels, epochs, validation=None):
    class_count, _ = labels.shape
    centers = []
    for label in range(class_count):
        selected = y == label
        if not np.any(selected):
            raise ValueError(f"В обучающей выборке нет фотографий класса {KEYS[label]}.")
        centers.append(np.average(x[selected], axis=0, weights=sample_weights[selected]))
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
            balanced_loss = np.mean([
                nll[vy == label].mean() for label in np.unique(vy)
            ])
            predicted = pv.argmax(axis=1)
            per_class_accuracy = {
                KEYS[label]: round(float(np.mean(predicted[vy == label] == label)), 6)
                for label in np.unique(vy)
            }
            macro_accuracy = float(np.mean(list(per_class_accuracy.values())))
            history.append({
                "epoch": epoch,
                "loss": round(float(balanced_loss), 6),
                "correct": int((predicted == vy).sum()),
                "macro_accuracy": round(macro_accuracy, 6),
                "per_class_accuracy": per_class_accuracy,
                "validation": int(len(vy)),
            })

    return w.astype(np.float32), b.astype(np.float32), centers, history


def load_bank(path):
    with np.load(path, allow_pickle=False) as archive:
        return {
            key: archive[key]
            for key in ("labels", "centers", "other", "linear_w", "linear_b", "linear_centers")
        }


def summarize(result):
    by_class = result.get("by_class", {})
    return {
        "count": result["test"],
        "top1_correct": result["top1"],
        "top1_percent": round(100 * result["top1"] / max(result["test"], 1), 2),
        "top3_correct": result["top3"],
        "accepted_correct": result["accepted_correct"],
        "known_rejected": result["known_rejected"],
        "outside_count": result["outside_test"],
        "outside_rejected": result["outside_rejected"],
        "per_class": by_class,
        "misclassified": [
            prediction for prediction in result.get("predictions", [])
            if prediction["target"] != "outside"
            and (prediction["first"] != prediction["target"] or prediction["rejected"])
        ],
        "outside_false_accepts": [
            prediction for prediction in result.get("predictions", [])
            if prediction["target"] == "outside" and not prediction["rejected"]
        ],
    }


def main():
    manifest_path = ROOT / "dataset/manifest.json"
    rows = json.loads(manifest_path.read_text(encoding="utf-8"))
    check_archive(rows)
    rows = [r for r in rows if r["split"] in {"train", "train_extra", "test", "new_test", "outside_test"}
            and not r.get("audit_duplicate")]
    if len(KEYS) != 24:
        raise ValueError(f"Ожидалось 24 класса, найдено {len(KEYS)}.")

    image_rows = [row for row in rows if row.get("image")]
    train_rows = [
        row for row in image_rows
        if row["split"] in ("train", "train_extra")
        and row["category"] in KEYS
    ]
    counts = Counter(row["category"] for row in train_rows)
    missing = [key for key in KEYS if counts[key] == 0]
    if missing:
        raise ValueError("Нет обучающих фотографий для классов: " + ", ".join(missing))

    print("Фотографии в обучении:")
    for key in KEYS:
        print(f"  {key}: {counts[key]}")

    encoder = Encoder()
    print("Извлечение признаков из фотографий...")
    vectors = encode_images(image_rows, encoder)

    mask = validation_mask(train_rows)
    rare_class_validation_exemptions = []
    for class_id in KEYS:
        class_indices = [
            index for index, row in enumerate(train_rows)
            if row["category"] == class_id
        ]
        if len(class_indices) < 5:
            mask[class_indices] = False
            rare_class_validation_exemptions.append(class_id)
    fit_rows = [row for row, is_validation in zip(train_rows, mask) if not is_validation]
    validation_rows = [row for row, is_validation in zip(train_rows, mask) if is_validation]
    if not validation_rows:
        raise ValueError(
            "Не сформировалась независимая валидация. "
            "Добавьте фотографии из нескольких разных съёмок/групп для классов."
        )

    fit_counts = Counter(row["category"] for row in fit_rows)
    missing_after_split = [key for key in KEYS if fit_counts[key] == 0]
    if missing_after_split:
        raise ValueError(
            "После разделения нет обучающих фотографий для: "
            + ", ".join(missing_after_split)
        )

    print(
        f"Train: {len(fit_rows)} фото; validation: {len(validation_rows)} фото. "
        "Рецептурные векторы в обучение не включаются."
    )
    augmented_fit = encode_augmentations(fit_rows, encoder)
    x_fit, y_fit, weights_fit = expand_rows(fit_rows, vectors, augmented_fit)
    x_val = np.stack([vectors[row["id"]] for row in validation_rows]).astype(np.float32)
    y_val = np.asarray([KEYS.index(row["category"]) for row in validation_rows], dtype=np.int64)

    with np.load(MODELS / "shared/text.npz", allow_pickle=False) as saved:
        if list(saved["ids"]) != KEYS:
            raise ValueError("Порядок классов в text.npz не совпадает с classes.json.")
        labels = saved["labels"]
        other = saved["other"]

    _, _, _, history = fit_weighted(
        x_fit, y_fit, weights_fit, labels, 100, (x_val, y_val)
    )
    if not history:
        raise ValueError("Не удалось построить историю валидации.")
    selected = max(
        history,
        key=lambda item: (
            item["macro_accuracy"],
            item["correct"],
            -item["loss"],
        ),
    )
    print(
        f"Выбрано эпох: {selected['epoch']}; "
        f"validation loss: {selected['loss']}"
    )

    print("Финальное обучение на всех train/train_extra фотографиях...")
    augmented_all = dict(augmented_fit)
    remaining = [row for row in train_rows if row["id"] not in augmented_all]
    augmented_all.update(encode_augmentations(remaining, encoder))
    x_all, y_all, weights_all = expand_rows(train_rows, vectors, augmented_all)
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
    baseline_bank = load_bank(MODELS / "03_trained/heads.npz")
    references = load_bread_references()
    pair_heads = load_pair_heads(MODELS / "03_trained/bread_pairs.npz")
    outside_references = load_outside_references()

    baseline_results = {
        key: evaluate(image_rows, vectors, baseline_bank, key, references=references, pair_heads=pair_heads, outside_references=outside_references)
        for key in CHECKPOINTS
    }
    candidate_results = {
        key: evaluate(image_rows, vectors, candidate_bank, key, references=references, pair_heads=pair_heads, outside_references=outside_references)
        for key in CHECKPOINTS
    }
    baseline_train_results = {
        key: evaluate(image_rows, vectors, baseline_bank, key, ("train", "train_extra"), references, pair_heads, outside_references)
        for key in CHECKPOINTS
    }
    candidate_train_results = {
        key: evaluate(image_rows, vectors, candidate_bank, key, ("train", "train_extra"), references, pair_heads, outside_references)
        for key in CHECKPOINTS
    }
    baseline_new_test = {
        key: evaluate(image_rows, vectors, baseline_bank, key, "new_test", references, pair_heads, outside_references)
        for key in CHECKPOINTS
    }
    candidate_new_test = {
        key: evaluate(image_rows, vectors, candidate_bank, key, "new_test", references, pair_heads, outside_references)
        for key in CHECKPOINTS
    }

    report = {
        "method": "MobileCLIP-S2 frozen visual encoder + image-only augmented linear head",
        "encoder": "MobileCLIP-S2",
        "classes": len(KEYS),
        "training_data": "Images only; recipe/text feature vectors excluded.",
        "train_photos": len(train_rows),
        "fit_photos_before_augmentation": len(fit_rows),
        "validation_photos": len(validation_rows),
        "rare_class_validation_exemptions": rare_class_validation_exemptions,
        "fit_class_photo_counts": dict(Counter(row["category"] for row in fit_rows)),
        "validation_class_photo_counts": dict(Counter(row["category"] for row in validation_rows)),
        "augmented_training_views": int(len(x_all)),
        "recipe_features_excluded": sum(not row.get("image") for row in rows),
        "class_photo_counts": dict(counts),
        "low_data_classes_below_10_photos": {
            key: count for key, count in counts.items() if count < 10
        },
        "new_test_photo_count": sum(row["split"] == "new_test" for row in image_rows),
        "fit": {
            "optimization": "Adam",
            "loss": "class-balanced cross-entropy + L2",
            "selection_metric": "validation macro accuracy, then overall correct, then lower balanced loss",
            "group_balanced_samples": True,
            "selected_epochs": selected["epoch"],
            "validation_choice": selected,
            "validation_history": history,
        },
        "baseline": {
            key: summarize(value) for key, value in baseline_results.items()
        },
        "candidate": {
            key: summarize(value) for key, value in candidate_results.items()
        },
        "baseline_training_photos_diagnostic": {
            key: summarize(value) for key, value in baseline_train_results.items()
        },
        "candidate_training_photos_diagnostic": {
            key: summarize(value) for key, value in candidate_train_results.items()
        },
        "baseline_new_test_photos": {
            key: summarize(value) for key, value in baseline_new_test.items()
        },
        "candidate_new_test_photos": {
            key: summarize(value) for key, value in candidate_new_test.items()
        },
        "promotion": "Candidate saved separately; active heads.npz is unchanged.",
        "notes": [
            "Only image rows in train/train_extra are used for fitting.",
            "Validation images are not augmented.",
            "Test and outside_test images are never used for fitting.",
            "Validation grouping uses group when present, otherwise author.",
            "Recipe feature vectors are excluded from visual classifier training and evaluation.",
        ],
    }

    temp_model = MODELS / "03_trained/heads_augmented.tmp.npz"
    np.savez_compressed(temp_model, ids=np.array(KEYS), **candidate_bank)
    temp_model.replace(MODELS / "03_trained/heads_augmented.npz")

    temp_report = MODELS / "reports/evaluation_augmented.tmp.json"
    temp_report.write_text(
        json.dumps(report, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    temp_report.replace(MODELS / "reports/evaluation_augmented.json")

    print("BASELINE:", json.dumps(report["baseline"]["trained"], ensure_ascii=False))
    print("CANDIDATE:", json.dumps(report["candidate"]["trained"], ensure_ascii=False))
    print("CANDIDATE CHECKPOINT:", MODELS / "03_trained/heads_augmented.npz")


if __name__ == "__main__":
    main()
