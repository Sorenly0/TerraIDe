"""Заново вычисляет текстовые признаки. Требует tokenizers и скачанных text_model_int8.onnx и tokenizer.json."""
from pathlib import Path
import argparse
import sys
import json

import numpy as np
import onnxruntime as ort
from tokenizers import Tokenizer

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from classifier import CLASSES, KEYS, MODELS, normalized


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("encoder", type=Path)
    parser.add_argument("tokenizer", type=Path)
    args = parser.parse_args()
    tokenizer = Tokenizer.from_file(str(args.tokenizer))
    tokenizer.enable_truncation(max_length=77)
    tokenizer.enable_padding(length=77, pad_id=0)
    options = ort.SessionOptions()
    options.intra_op_num_threads = 2
    session = ort.InferenceSession(str(args.encoder), options, providers=["CPUExecutionProvider"])

    def encode(texts):
        ids = np.asarray([item.ids for item in tokenizer.encode_batch(texts)], dtype=np.int64)
        return normalized(session.run(["text_embeds"], {"input_ids": ids})[0])

    labels = [normalized(encode(["a photo of " + p for p in row["prompts"]]).mean(axis=0)) for row in CLASSES]
    negatives = json.loads((MODELS / "shared/outside_prompts.json").read_text(encoding="utf-8"))
    other = np.vstack([encode(["a photo of " + t for t in negatives[i:i+8]]) for i in range(0, len(negatives), 8)])
    np.savez_compressed(MODELS / "shared/text.npz", ids=np.array(KEYS), labels=labels, other=other)
    lookalikes = json.loads((MODELS / "shared/outside_lookalikes.json").read_text(encoding="utf-8"))
    np.save(MODELS / "shared/outside_lookalikes.npy", encode(lookalikes))
    shapes = json.loads((MODELS / "03_trained/bread_shape_prompts.json").read_text(encoding="utf-8"))
    np.savez_compressed(MODELS / "03_trained/bread_shape_text.npz", **{key: encode(texts) for key, texts in shapes.items()})


if __name__ == "__main__":
    main()
