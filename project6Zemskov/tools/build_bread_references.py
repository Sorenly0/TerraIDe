"""Пересобрать признаки отобранных обучающих образцов хлеба."""
import json
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from classifier import Encoder, MODELS, ROOT, decode_image, normalized

# Сайка: простое тесто и характерная форма. У ржаных сортов видны
# корка или мякиш. Из одного авторского ряда берётся один образец.
REFERENCES = {
    "saika": (
        "152363396", "recipe124515", "recipe115397",
        "web_saika_golosilovskaya_main", "web_saika_milk_sesame_main",
        "web_saika_moscow_baked", "web_saika_novkolos", "web_saika_zelenodolsk",
    ),
    "darnitsky": (
        "86070018", "recipe94775", "recipe165372", "recipe120757",
        "web_darnitsky_svizhe", "web_darnitsky_iamcook", "web_darnitsky_magend",
        "web_darnitsky_natasha_sliced",
    ),
    "toast": (
        "13076831", "597238", "recipe52635", "recipe27518", "recipe84048",
        "commons_219d38290263503f", "commons_11023ff973dcb525",
    ),
    "borodinsky": (
        "85607286", "159931444", "134178122", "recipe86279", "recipe66291",
        "recipe46879", "recipe133283", "web_borodinsky_m2",
    ),
}


def main():
    records = json.loads((ROOT / "dataset/manifest.json").read_text(encoding="utf-8"))
    by_id = {row["id"]: row for row in records}
    with np.load(ROOT / "dataset/recipe_features.npz", allow_pickle=False) as archive:
        recipes = dict(zip(archive["ids"], archive["vectors"]))

    encoder = Encoder()
    features = {}
    for category, ids in REFERENCES.items():
        vectors = []
        for reference_id in ids:
            row = by_id[reference_id]
            if row["category"] != category or row["split"] not in ("train", "train_extra"):
                raise ValueError(f"Неподходящий обучающий образец: {reference_id}")
            if row.get("image"):
                image, _ = decode_image((ROOT / row["image"]).read_bytes())
                vectors.append(encoder.encode(image))
            else:
                vectors.append(recipes[reference_id])
        features[category] = normalized(np.stack(vectors).astype(np.float32))
    np.savez_compressed(MODELS / "03_trained/bread_references.npz", **features)


if __name__ == "__main__":
    main()
