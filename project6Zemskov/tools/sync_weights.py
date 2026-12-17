from pathlib import Path
import numpy as np

ROOT = Path(__file__).resolve().parents[1]
MODELS = ROOT / "models"

def sync_weights(all_models=False):
    source = MODELS / "03_trained/heads.npz"

    with np.load(source, allow_pickle=False) as archive:
        bank = {k: archive[k] for k in archive.files}

    groups = {
        "01_text": [
            "ids", "labels", "other"
        ],
        "02_adapted": [
            "ids", "labels", "other", "centers"
        ],
        "03_trained": [
            "ids", "labels", "other",
            "linear_w", "linear_b",
            "linear_centers", "centers",
            "refinement_flags"
        ]
    }

    for folder, keys in groups.items():
        if not all_models and folder != "03_trained":
            continue

        required = [
            k for k in keys
            if k != "refinement_flags"
        ]

        missing = set(required) - set(bank)
        if missing:
            raise ValueError(f"Missing weights: {missing}")

        destination = MODELS / folder / "weights.npz"
        temporary = destination.with_suffix(".tmp.npz")

        np.savez_compressed(
            temporary,
            **{k: bank[k] for k in keys if k in bank}
        )

        temporary.replace(destination)
        print("Updated:", destination)

if __name__ == "__main__":
    sync_weights()
