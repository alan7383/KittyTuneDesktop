# SPDX-License-Identifier: OFL-1.1
"""Losslessly compact GDEF VarStore and GPOS Lookup 11 (PairPosFormat2) tables."""

from pathlib import Path
import argparse

from fontTools.otlLib import builder as layout
from fontTools.ttLib import TTFont
from fontTools.ttLib.tables import otTables
from fontTools.varLib.builder import buildVarDevTable


def _iter_gpos_var_devices(gpos):
    for lookup in gpos.LookupList.Lookup:
        for subtable in lookup.SubTable:
            ltype = lookup.LookupType
            if ltype == 9:
                subtable = subtable.ExtSubTable
                ltype = subtable.LookupType
            if ltype == 2:
                if subtable.Format == 1:
                    for pair_set in subtable.PairSet:
                        for pvr in pair_set.PairValueRecord:
                            for val in (pvr.Value1, pvr.Value2):
                                if val is not None:
                                    for attr in ("XAdvDevice", "YAdvDevice", "XPlaDevice", "YPlaDevice"):
                                        dev = getattr(val, attr, None)
                                        if dev is not None and dev.DeltaFormat == 0x8000:
                                            yield dev
                elif subtable.Format == 2:
                    for c1 in subtable.Class1Record:
                        for c2 in c1.Class2Record:
                            for val in (c2.Value1, c2.Value2):
                                if val is not None:
                                    for attr in ("XAdvDevice", "YAdvDevice", "XPlaDevice", "YPlaDevice"):
                                        dev = getattr(val, attr, None)
                                        if dev is not None and dev.DeltaFormat == 0x8000:
                                            yield dev
            elif ltype in (4, 6):
                groups = (
                    [(subtable.MarkArray, subtable.BaseArray.BaseRecord, "BaseAnchor")]
                    if ltype == 4
                    else [(subtable.Mark1Array, subtable.Mark2Array.Mark2Record, "Mark2Anchor")]
                )
                for mark_array, base_records, anchor_attr in groups:
                    for mr in mark_array.MarkRecord:
                        for attr in ("XDeviceTable", "YDeviceTable"):
                            dev = getattr(mr.MarkAnchor, attr, None)
                            if dev is not None and dev.DeltaFormat == 0x8000:
                                yield dev
                    for rec in base_records:
                        for anchor in getattr(rec, anchor_attr):
                            if anchor is not None:
                                for attr in ("XDeviceTable", "YDeviceTable"):
                                    dev = getattr(anchor, attr, None)
                                    if dev is not None and dev.DeltaFormat == 0x8000:
                                        yield dev


def compact_gdef_varstore(font):
    """Deduplicate identical VarData items and merge compatible VarData masks losslessly."""
    if "GDEF" not in font or "GPOS" not in font:
        return
    gdef_table = font["GDEF"].table
    vs = getattr(gdef_table, "VarStore", None)
    if vs is None:
        return
    gpos = font["GPOS"].table
    used = {(d.StartSize, d.EndSize) for d in _iter_gpos_var_devices(gpos)}
    if not used:
        return

    canon_to_id, old_to_canon, canon_info = {}, {}, {}
    for outer, vd in enumerate(vs.VarData):
        regs = vd.VarRegionIndex
        for inner, row in enumerate(vd.Item):
            if (outer, inner) not in used:
                continue
            vec = tuple(sorted((r, v) for r, v in zip(regs, row) if v != 0))
            cid = canon_to_id.get(vec)
            if cid is None:
                cid = len(canon_info)
                canon_to_id[vec] = cid
                mask = 0
                for r, _ in vec:
                    mask |= 1 << r
                canon_info[cid] = (mask, dict(vec))
            old_to_canon[(outer, inner)] = cid

    by_mask = {}
    for cid, (mask, vec_d) in canon_info.items():
        by_mask.setdefault(mask, []).append((cid, vec_d))

    clusters = []
    for mask, items in sorted(by_mask.items(), key=lambda kv: (-kv[0].bit_count(), -len(kv[1]))):
        short_mask = 0
        for _, vec_d in items:
            for r, v in vec_d.items():
                if abs(v) > 127:
                    short_mask |= 1 << r
        standalone = 10 + 2 * mask.bit_count() + len(items) * (mask.bit_count() + short_mask.bit_count())
        best_idx, best_saving = -1, 0
        for ci, cl in enumerate(clusters):
            um = cl[0] | mask
            if (um.bit_count() - cl[0].bit_count()) * len(cl[1]) > 250:
                continue
            usm = cl[2] | short_mask
            cur_cost = 10 + 2 * cl[0].bit_count() + len(cl[1]) * (cl[0].bit_count() + cl[2].bit_count())
            merged_cost = 10 + 2 * um.bit_count() + (len(cl[1]) + len(items)) * (um.bit_count() + usm.bit_count())
            saving = cur_cost + standalone - merged_cost
            if saving > best_saving:
                best_saving, best_idx = saving, ci
        if best_idx >= 0:
            cl = clusters[best_idx]
            cl[0] |= mask
            cl[1].extend(items)
            cl[2] |= short_mask
        else:
            clusters.append([mask, list(items), short_mask])

    clusters.sort(key=lambda c: len(c[1]))
    alive = [True] * len(clusters)
    for i in range(len(clusters)):
        if not alive[i] or len(clusters[i][1]) > 80:
            continue
        ci = clusters[i]
        ci_cost = 10 + 2 * ci[0].bit_count() + len(ci[1]) * (ci[0].bit_count() + ci[2].bit_count())
        best_j, best_saving = -1, 0
        for j in range(len(clusters) - 1, i, -1):
            if not alive[j]:
                continue
            cj = clusters[j]
            um = ci[0] | cj[0]
            if (um.bit_count() - cj[0].bit_count()) * len(cj[1]) > 300:
                continue
            usm = ci[2] | cj[2]
            cj_cost = 10 + 2 * cj[0].bit_count() + len(cj[1]) * (cj[0].bit_count() + cj[2].bit_count())
            merged_cost = 10 + 2 * um.bit_count() + (len(ci[1]) + len(cj[1])) * (um.bit_count() + usm.bit_count())
            saving = ci_cost + cj_cost - merged_cost
            if saving > best_saving:
                best_saving, best_j = saving, j
        if best_j >= 0:
            cj = clusters[best_j]
            cj[0] |= ci[0]
            cj[1].extend(ci[1])
            cj[2] |= ci[2]
            alive[i] = False
    clusters = [c for c, keep in zip(clusters, alive) if keep]

    reg_count = vs.VarRegionList.RegionCount
    new_vds = []
    canon_to_new = {}
    for outer, (mask, items, short_mask) in enumerate(clusters):
        short_cols = [r for r in range(reg_count) if (short_mask >> r) & 1]
        byte_cols = [r for r in range(reg_count) if ((mask & ~short_mask) >> r) & 1]
        cols = short_cols + byte_cols
        vd = otTables.VarData()
        vd.VarRegionIndex = cols
        vd.VarRegionCount = len(cols)
        vd.NumShorts = len(short_cols)
        vd.ItemCount = len(items)
        vd.Item = [[vec_d.get(r, 0) for r in cols] for _, vec_d in items]
        new_vds.append(vd)
        for inner, (cid, _) in enumerate(items):
            canon_to_new[cid] = (outer, inner)

    vs.VarData = new_vds
    vs.VarDataCount = len(new_vds)
    for dev in _iter_gpos_var_devices(gpos):
        no, ni = canon_to_new[old_to_canon[(dev.StartSize, dev.EndSize)]]
        dev.StartSize, dev.EndSize = no, ni


def compact_pairpos_lookup_to_format2(font, lookup_index, chunk_size=8):
    """Convert an extension PairPosFormat1 lookup into chunked PairPosFormat2 subtables losslessly."""
    if "GPOS" not in font:
        return
    lookups = font["GPOS"].table.LookupList.Lookup
    if lookup_index >= len(lookups):
        return
    lookup = lookups[lookup_index]
    if lookup.LookupType != 9 or not lookup.SubTable:
        return
    if any(st.ExtSubTable.LookupType != 2 or st.ExtSubTable.Format != 1 or st.ExtSubTable.ValueFormat2 != 0 for st in lookup.SubTable):
        return

    glyph_map = font.getReverseGlyphMap()
    left_rows = {}
    for st_ext in lookup.SubTable:
        st = st_ext.ExtSubTable
        for lg, pair_set in zip(st.Coverage.glyphs, st.PairSet):
            row = left_rows.setdefault(lg, {})
            for pvr in pair_set.PairValueRecord:
                val = pvr.Value1
                xa = getattr(val, "XAdvance", 0) if val is not None else 0
                dev = getattr(val, "XAdvDevice", None) if val is not None else None
                di = (dev.StartSize, dev.EndSize) if dev is not None else None
                row[pvr.SecondGlyph] = (xa, di)

    if not left_rows:
        return
    row_groups = {}
    for lg, row in left_rows.items():
        row_groups.setdefault(tuple(sorted(row.items())), []).append(lg)
    sorted_groups = sorted(row_groups.items(), key=lambda x: (-len(x[1]), x[1][0]))

    new_exts = []
    for start in range(0, len(sorted_groups), chunk_size):
        chunk = sorted_groups[start : start + chunk_size]
        c1_defs, c2_defs = {}, {}
        left_reps = []
        chunk_rights = set()
        for ci, (_, lgs) in enumerate(chunk):
            for lg in lgs:
                c1_defs[lg] = ci
            left_reps.append(lgs[0])
            chunk_rights.update(left_rows[lgs[0]].keys())

        col_sigs = {}
        for rg in sorted(chunk_rights):
            sig = tuple((i, left_rows[rep].get(rg)) for i, rep in enumerate(left_reps) if rg in left_rows[rep])
            col_sigs.setdefault(sig, []).append(rg)
        right_reps = [None]
        for ci, (_, rgs) in enumerate(sorted(col_sigs.items(), key=lambda x: x[1][0]), start=1):
            for rg in rgs:
                c2_defs[rg] = ci
            right_reps.append(rgs[0])

        st2 = otTables.PairPos()
        st2.Format = 2
        has_dev = any(
            left_rows[rep].get(rg, (0, None))[1] is not None
            for rep in left_reps
            for rg in right_reps[1:]
            if rg in left_rows[rep]
        )
        st2.ValueFormat1 = 0x0044 if has_dev else 0x0004
        st2.ValueFormat2 = 0
        st2.Coverage = layout.buildCoverage(c1_defs.keys(), glyph_map)
        cd1 = otTables.ClassDef()
        cd1.Format = 2
        cd1.classDefs = c1_defs
        cd2 = otTables.ClassDef()
        cd2.Format = 2
        cd2.classDefs = c2_defs
        st2.ClassDef1, st2.ClassDef2 = cd1, cd2
        st2.Class1Count, st2.Class2Count = len(left_reps), len(right_reps)
        st2.Class1Record = []
        for rep_l in left_reps:
            c1r = otTables.Class1Record()
            lrow = left_rows[rep_l]
            c1r.Class2Record = []
            for rep_r in right_reps:
                c2r = otTables.Class2Record()
                cell = lrow.get(rep_r) if rep_r is not None else None
                if cell is None:
                    c2r.Value1 = None
                else:
                    xa, di = cell
                    rec = {}
                    if xa != 0 or di is not None:
                        rec["XAdvance"] = xa
                    if di is not None:
                        rec["XAdvDevice"] = buildVarDevTable((di[0] << 16) | di[1])
                    c2r.Value1 = layout.buildValue(rec) if rec else None
                c2r.Value2 = None
                c1r.Class2Record.append(c2r)
            st2.Class1Record.append(c1r)

        ext = otTables.ExtensionPos()
        ext.Format = 1
        ext.ExtensionLookupType = 2
        ext.ExtSubTable = st2
        new_exts.append(ext)

    lookup.SubTable = new_exts
    lookup.SubTableCount = len(new_exts)


def optimize_font(input_path, output_path):
    font = TTFont(str(input_path), recalcTimestamp=False)
    compact_gdef_varstore(font)
    # Compact the largest extension PairPosFormat1 lookup (letter clearance kerning) cleanly.
    gpos = font["GPOS"].table
    best_idx = max(
        (
            i
            for i, lkp in enumerate(gpos.LookupList.Lookup)
            if lkp.LookupType == 9
            and lkp.SubTable
            and all(st.ExtSubTable.LookupType == 2 and st.ExtSubTable.Format == 1 for st in lkp.SubTable)
        ),
        key=lambda i: sum(len(ps.PairValueRecord) for st in gpos.LookupList.Lookup[i].SubTable for ps in st.ExtSubTable.PairSet),
        default=-1,
    )
    if best_idx >= 0:
        compact_pairpos_lookup_to_format2(font, best_idx, chunk_size=8)
    font.save(str(output_path))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    optimize_font(args.input, args.output)
