# SPDX-License-Identifier: OFL-1.1
"""Fit Cyrillic text pairs to the space around the native n and o outlines."""

from math import ceil, floor, inf

from fontTools.misc.bezierTools import solveQuadratic
from fontTools.misc.fixedTools import otRound
from fontTools.pens.basePen import BasePen
from fontTools.pens.pointPen import PointToSegmentPen


_LOWERCASE = "абвгдеёжзийклмнопрстуфхцчшщъыьэюя"
_FIRST_ROW, _LAST_ROW = -20, 64
_TEXT_ROWS = slice(1 - _FIRST_ROW, 32 - _FIRST_ROW)
_LOWERCASE_ROWS = slice(4 - _FIRST_ROW, 29 - _FIRST_ROW)
_ASC_ROWS = slice(1 - _FIRST_ROW, 46 - _FIRST_ROW)
_ASCENDING_RIGHT = frozenset("бёйф")
_CAP_OVERHANGS = frozenset("ГТУРАЛД")


class _EdgePen(BasePen):
    """Record the outer ink edges at evenly spaced heights through a glyph."""

    def __init__(self, step, first_row=_FIRST_ROW, last_row=_LAST_ROW):
        super().__init__(None)
        self.step = step
        self.first_row = first_row
        self.last_row = last_row
        count = last_row - first_row + 1
        self.left = [inf] * count
        self.right = [-inf] * count

    def _moveTo(self, point):
        self.start = point

    def _rows(self, *heights):
        low = max(self.first_row, ceil(min(heights) / self.step))
        high = min(self.last_row, floor(max(heights) / self.step))
        return range(low, high + 1)

    def _edge(self, row, x):
        index = row - self.first_row
        self.left[index] = min(self.left[index], x)
        self.right[index] = max(self.right[index], x)

    def _lineTo(self, point):
        x0, y0 = self._getCurrentPoint()
        x1, y1 = point
        if y0 == y1:
            return
        slope = (x1 - x0) / (y1 - y0)
        for row in self._rows(y0, y1):
            self._edge(row, x0 + (row * self.step - y0) * slope)

    def _qCurveToOne(self, control, end):
        x0, y0 = self._getCurrentPoint()
        x1, y1 = control
        x2, y2 = end
        if y0 == y1 == y2:
            return
        a = y0 - 2.0 * y1 + y2
        b = 2.0 * (y1 - y0)
        for row in self._rows(y0, y1, y2):
            for t in solveQuadratic(a, b, y0 - row * self.step):
                if 0.0 <= t <= 1.0:
                    u = 1.0 - t
                    self._edge(row, u * u * x0 + 2.0 * u * t * x1 + t * t * x2)

    def _closePath(self):
        self._lineTo(self.start)


def _profile(outline, step):
    edges = _EdgePen(step)
    pen = PointToSegmentPen(edges)
    for contour in outline.contours:
        pen.beginPath()
        for x, y, on_curve in contour:
            pen.addPoint((x, y), segmentType="qcurve" if on_curve else None)
        pen.endPath()
    # Store bearing distances so the space between glyphs is the sum of their edges.
    return edges.left, [outline.advance - x for x in edges.right]


def _measure_gap(left, right, rows=_TEXT_ROWS):
    gaps = [after + before for after, before in zip(left[1], right[0])]
    # Give closer contours more weight than open corners in the visible band.
    text = sorted(gap for gap in gaps[rows] if gap < inf)
    if not text:
        return min(gaps), inf
    last = len(text) - 1
    average = 0.45 * text[round(0.20 * last)] + 0.40 * text[round(0.45 * last)] + 0.15 * text[round(0.70 * last)]
    return min(gaps), average


def fit_cyrillic_text(designs, glyphs, drawn, inherited):
    """Return per-master adjustments to the inherited Russian text spacing."""
    characters = _LOWERCASE + _LOWERCASE.upper()
    names = {character: glyphs[ord(character)] for character in characters}
    # Pairs of shared Latin outlines retain their native metrics and kerning.
    pairs = {}
    for left in characters:
        for right in _LOWERCASE:
            names_pair = names[left], names[right]
            if names_pair[0] in drawn or names_pair[1] in drawn:
                pairs[(left, right)] = (names_pair, inherited(*names_pair), [])

    for index, design in enumerate(designs):
        m = design.metrics
        step = m.x_h / 32.0
        profiles = {character: _profile(design.final(character), step) for character in characters}
        n = _profile(design.native("n"), step)
        o = _profile(design.native("o"), step)
        native_pairs = ((n, n), (n, o), (o, n), (o, o))
        reference = [_measure_gap(left, right)[1] for left, right in native_pairs]
        lowercase_reference = [_measure_gap(left, right, _LOWERCASE_ROWS)[1] for left, right in native_pairs]
        display = max(0.0, (m.opsz - 18.0) / 126.0)
        # Lowercase overhangs can close up to the native stem bearing. Capitals need
        # more room around their flags and ascenders.
        lowercase_fit = (min(lowercase_reference) * 0.99, max(lowercase_reference) * 1.14,
                         max(75.0, m.n_lsb * 0.95), 0.72 * (1.0 - 0.52 * display), m.n_adv * 0.115)
        capital_fit = (min(reference) * 0.99, max(reference) * 1.16,
                       max(112.0, m.n_lsb * (1.28 - 0.16 * display)),
                       0.45 * (1.0 - 0.55 * display), m.n_adv * 0.065)
        for (left, right), (_, baseline, values) in pairs.items():
            original = baseline[index]
            if left.isupper():
                rows = _ASC_ROWS if right in _ASCENDING_RIGHT else _TEXT_ROWS
                low, high, clearance, strength, tighten_limit = capital_fit
            else:
                rows = _LOWERCASE_ROWS
                low, high, clearance, strength, tighten_limit = lowercase_fit
            nearest, optical = _measure_gap(profiles[left], profiles[right], rows=rows)
            nearest += original
            optical += original
            adjustment = 0.0
            allow_tighten = not (
                (left.isupper() and right == "б")
                or (left.isupper() and left not in _CAP_OVERHANGS)
            )
            if nearest < clearance:
                adjustment = clearance - nearest
            elif allow_tighten and optical > high and nearest < inf:
                adjustment = -min((optical - high) * strength, nearest - clearance, tighten_limit)
            elif optical < low:
                adjustment = min((low - optical) * strength, m.n_adv * 0.023)
            values.append(otRound(adjustment))

    return {
        names_pair: values
        for names_pair, _, values in pairs.values()
        if any(abs(value) >= 10 for value in values)
    }
