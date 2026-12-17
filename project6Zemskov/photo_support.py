"""Cross-check close decisions against source-grouped training photographs."""
import numpy as np


class PhotoSupport:
    def __init__(self, vectors, groups, keys, excluded_sources=()):
        if groups.shape != (len(vectors), 2):
            raise ValueError("Группы источников не соответствуют векторам фотографий.")
        if len(set(map(tuple, groups))) != len(groups):
            raise ValueError("Повторная группа фотографий одного класса.")
        self.vectors = vectors
        self.groups = groups
        self.keys = keys
        self.indices = []
        allowed = np.array([source not in excluded_sources for source in groups[:, 1]])
        for key in keys:
            self.indices.append(np.flatnonzero(allowed & (groups[:, 0] == key)))

    def excluding(self, sources):
        return PhotoSupport(self.vectors, self.groups, self.keys, sources)

    def refine(self, vector, probabilities, known_mass, ambiguous):
        """Return adjusted conditional scores and whether to withhold the class."""
        if any(len(indices) < 2 for indices in self.indices):
            return probabilities, False
        scores = self.vectors @ vector
        # Each row of the archive already averages one source for one class.
        pairs = np.array([np.partition(scores[indices], -2)[-2:] for indices in self.indices])
        first, second = np.argsort(-probabilities)[:2]
        closest = int(pairs[:, 1].argmax())
        if not ambiguous:
            # A different-looking neighbor by itself is insufficient to veto
            # the result. Require support for the runner-up or weak similarity
            # to the whole catalog (the same 0.60 boundary as open_set).
            conflict = closest == second or pairs[closest, 1] < 0.60
            dispute = conflict and closest != first and known_mass * probabilities[first] < 0.5
            return probabilities, bool(dispute)

        # Only resolve a narrow gap. Preserve the classifier's confidence floor.
        if probabilities[first] < 0.35:
            return probabilities, False
        support = pairs.mean(axis=1)
        winner, runner_up = np.argsort(-support)[:2]
        if (winner not in (first, second) or pairs[winner, 0] < 0.70
                or pairs[winner, 0] <= np.delete(pairs[:, 1], winner).max()
                or support[winner] - support[runner_up] < 0.01):
            return probabilities, False

        # Give two agreeing sources one vote against two for the model.
        adjusted = probabilities * (2 / 3)
        adjusted[winner] += 1 / 3
        return adjusted, False
