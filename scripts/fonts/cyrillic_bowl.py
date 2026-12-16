# SPDX-License-Identifier: OFL-1.1
"""Curved, bowl, oval, Serbian, and historical Cyrillic glyphs for KittyTune Flex.

Exposes ``draw_bowl_letters(d)`` (invoked after ``draw_arch_letters`` and
``draw_diag_letters``) drawing directly in final master coordinates across all
six variable axes (wght, wdth, opsz, ROND, GRAD, slnt) with strict gvar
topology invariance.
"""

from __future__ import annotations

from math import hypot

from fontTools.varLib.models import piecewiseLinearMap

from cyrillic_diag import _diag_cap_pts
from cyrillic_outlines import ARC_K, Outline, Pen, _pill_cap, shear_slnt


_YERU_COUNTER_FRACTIONS = {
    True: {
        1: 0.960, 100: 0.930, 250: 0.880, 400: 0.820,
        550: 0.730, 700: 0.620, 900: 0.415, 1000: 0.375,
    },
    False: {
        1: 0.959, 100: 0.926, 250: 0.870, 400: 0.795,
        550: 0.665, 700: 0.500, 900: 0.400, 1000: 0.420,
    },
}


def _make_letter(d, cap, adv, lsb, rsb, ref="H"):
    """Construct a final-space Letter with exact target advance and bearings."""
    m = d.metrics
    width = max(m.stem(cap) * 1.15, adv - lsb - rsb)
    return d.letter(cap, width=width, left=lsb, right=rsb, ref=ref)


def _mirror(outline):
    """Mirror an outline horizontally within its advance box."""
    return outline.transform(sx=-1.0, dx=outline.advance)


def _add_shape(p, shape, x=0.0, y=0.0, sx=1.0, sy=1.0):
    """Composite a transformed copy of ``shape`` onto ``p.outline``."""
    p.outline.add(shape.transform(sx=sx, sy=sy, dx=x, dy=y))


def _oval_counter(outline):
    """Return bounds of the single interior contour of native O/o."""
    return Outline(0, [outline.contours[1]]).bounds()


def _signed_area(contour):
    return sum(
        contour[i][0] * contour[(i + 1) % len(contour)][1]
        - contour[(i + 1) % len(contour)][0] * contour[i][1]
        for i in range(len(contour))
    )


def _append_cw(p, contour):
    """Append an outer contour ensuring clockwise winding."""
    pts = list(contour)
    if _signed_area(pts) > 0:
        pts.reverse()
    p.outline.contours.append(pts)


def _pill_end_quads(p0, p1, scale):
    """Emit a 2-off-curve semicircular cap from p0 to p1 without sharp corners."""
    return _pill_cap(p0, p1, scale)


def _draw_be_cap(d):
    """Draw uppercase Б with a B-style bowl and balanced full-weight top arm."""
    m = d.metrics
    adv = m.B_adv * 1.02
    lsb = m.B_lsb
    rsb = d.sb(78.0, True)
    p = _make_letter(d, True, adv, lsb, rsb, ref="B")

    sw = m.H_stem
    top_h = m.B_top
    bot_h = m.B_bot
    wall = m.B_rwall_bot
    spine_r = sw * 0.55 * m.roundness
    bar_r = top_h * 0.50 * m.roundness
    bowl_top = m.cap_h * 0.615
    arm_r = max(p.left + sw * 1.5, p.left + p.width * 0.89)

    p.stem(
        p.left,
        bottom=0.0,
        top=m.cap_h,
        weight=sw / p.v,
        corner_radii=(spine_r, spine_r, 0.0, 0.0),
        sharp_corners=(2, 3),
    )
    p.bar(
        p.left + sw * 0.48,
        m.cap_h - top_h * 0.5,
        arm_r,
        thickness=top_h,
        overhang_right=True,
        corner_radii=(0.0, 0.0, bar_r, bar_r),
        sharp_corners=(0, 1),
    )
    p.curved_bowl(
        p.left,
        0.0,
        p.right,
        bowl_top,
        stem_w=sw,
        wall=wall,
        top_bar=m.P_bar,
        bot_bar=bot_h,
        flat_base=True,
        top_ov=0.0,
        draw_spine=False,
    )
    d.set_anchor_x("Б", p.left + (arm_r - p.left) * 0.48)
    d.put("Б", p)


def _draw_be_lower(d):
    """Draw lowercase б with an o-matched bowl and constant-contrast sweeping spine/tail (eth/six DNA)."""
    m = d.metrics
    p = _make_letter(d, False, m.o_adv * 0.99, m.o_lsb, m.o_lsb, ref="o")
    left, right, width = p.left, p.right, p.width
    heavy = max(0.0, (m.wght - 400.0) / 600.0)

    # Like native eth (ð), sit the bowl crest slightly below x_h at heavy weights so the
    # ascending top arm keeps full o_top stroke weight and generous open headroom.
    bowl_top = m.x_h * (0.978 - 0.045 * heavy) + m.low_ov
    p.squircle(
        left,
        -m.low_ov,
        right,
        bowl_top,
        wall_side=m.o_side,
        wall_top=m.o_top,
        wall_bot=m.o_top,
        cap=False,
    )
    exterior = p.outline.contours[0]
    _, side_y, _ = exterior[4]
    cx = p.mid

    # Like native six (6) and eth (ð), rise gently above cap_h at bold/black so headroom stays open.
    tip_top_y = m.cap_h + m.low_ov * 0.65 + 52.0 * heavy
    raw_arm_h = m.o_top * (0.96 - 0.05 * heavy)
    rise = min(m.cap_h * 0.056, max(24.0, (tip_top_y - bowl_top) * 0.21))
    sh_top_y = tip_top_y - rise
    min_aperture = max(52.0, (tip_top_y - bowl_top) * 0.28)
    arm_h = min(raw_arm_h, max(12.0, sh_top_y - bowl_top - min_aperture * 0.62))
    half_arm = arm_h * 0.5

    # Horizontal shoulder and gently rising upper arm.
    wall_neck = min(m.o_side * 0.96, width * 0.38)
    sh_x = min(cx, left + max(wall_neck * 1.40, width * 0.44))
    tip_x_raw = right - width * 0.040
    slope = (tip_top_y - sh_top_y) / max(24.0, tip_x_raw - sh_x)
    normal_y = 1.0 / hypot(1.0, slope)
    tip_center_x = tip_x_raw - half_arm * normal_y * m.roundness
    tip_dx = half_arm * normal_y * slope
    upper_tip = (tip_center_x - tip_dx, tip_top_y)
    lower_tip = (tip_center_x + tip_dx, tip_top_y - arm_h * normal_y)

    # Inner spine joins the bowl's upper-left rim at x = left + wall_neck (constant neck weight, zero crease).
    join_x = min(cx - 8.0, left + wall_neck)
    t_join = max(0.05, min(0.95, (join_x - left) / max(1.0, cx - left)))
    # Height of the bowl's upper-left arch at x = join_x (smoothly rising into exterior[7] = (cx, bowl_top)).
    bowl_ry = max(8.0, bowl_top - side_y)
    join_y = side_y + bowl_ry * (1.0 - (1.0 - t_join) ** 1.85)
    # Place inner top-arm shoulder slightly right of sh_x so the inner bend stays concentric with the outer bend.
    in_sh_x = max(join_x + 6.0, min(lower_tip[0] - 8.0, sh_x + width * 0.045))
    in_sh_y = lower_tip[1] - slope * (lower_tip[0] - in_sh_x)
    in_sh_y = max(join_y + 12.0, in_sh_y)

    # Outer bend: vertical tangent from (left, side_y) curving smoothly into (sh_x, sh_top_y).
    out_c1 = (left, side_y + (sh_top_y - side_y) * 0.56)
    out_c2_dx = (sh_x - left) * 0.58
    out_c2 = (sh_x - out_c2_dx, sh_top_y - slope * out_c2_dx)

    # Inner bend: smooth parallel curve from (in_sh_x, in_sh_y) down-left to (join_x, join_y),
    # then the bowl rim sweeps cleanly up-right from (join_x, join_y) into (cx, bowl_top).
    in_c1_dx = (in_sh_x - join_x) * 0.54
    in_c1 = (in_sh_x - in_c1_dx, in_sh_y - slope * in_c1_dx)
    in_c2 = (join_x, join_y + (in_sh_y - join_y) * 0.50)

    rim_c1 = (join_x + (cx - join_x) * 0.28, min(bowl_top, join_y + (bowl_top - join_y) * 0.72))
    rim_c2 = (cx - (cx - join_x) * 0.42, bowl_top)

    p.outline.contours[0] = [
        *exterior[:5],
        (*out_c1, False),
        (*out_c2, False),
        (sh_x, sh_top_y, True),
        (*upper_tip, True),
        *_pill_end_quads(upper_tip, lower_tip, m.roundness),
        (*lower_tip, True),
        (in_sh_x, in_sh_y, True),
        (*in_c1, False),
        (*in_c2, False),
        (join_x, join_y, True),
        (*rim_c1, False),
        (*rim_c2, False),
        *exterior[7:],
    ]
    d.set_anchor_x("б", p.mid)
    d.put("б", p)


def _draw_ve_lower(d):
    """Draw lowercase в: true x-height miniature of native B with balanced bar contrast."""
    m = d.metrics
    adv = m.B_adv * 0.90
    lsb = m.n_lsb
    rsb = d.sb(70.0, False)
    p = _make_letter(d, False, adv, lsb, rsb, ref="B")

    sw = m.n_stem * 0.97
    o_top_safe = max(m.O_top, 1.0)
    o_side_safe = max(m.O_side, 1.0)
    b_top_safe = max(m.B_top, 1.0)

    # Track native B's exact bar-to-O_top contrast ratios at x-height (never collapse mid_bar to e_bar).
    top_bar = m.o_top * (m.B_top / o_top_safe) * 0.97
    bot_bar = m.o_top * (m.B_bot / o_top_safe) * 0.97
    mid_bar = m.o_top * (m.B_mid / b_top_safe) * 0.94
    wall_top = m.o_side * (m.B_rwall_top / o_side_safe) * 0.96
    wall_bot = m.o_side * (m.B_rwall_bot / o_side_safe) * 0.98

    right_bot = p.right
    right_top = p.right - max(10.0, p.width * 0.044)
    p.double_bowl(
        p.left,
        0.0,
        right_top,
        right_bot,
        m.x_h,
        mid_y=m.x_h * 0.517,
        stem_w=sw,
        wall_top=wall_top,
        wall_bot=wall_bot,
        top_bar=top_bar,
        mid_bar=mid_bar,
        bot_bar=bot_bar,
    )
    # A round right edge needs a smaller bearing than the flat left stem.
    text_scale = max(0.0, min(1.0, (144.0 - m.opsz) / 126.0))
    p.outline.advance -= d.sb(27.0, False) * text_scale
    d.put("в", p)


def _draw_ze(p, m, cap, mirror=False):
    """Build 2-handle Google Sans 3-aligned spline with native contrast & open left terminals."""
    l, r, h, w = p.left, p.right, p.top, p.width
    ov = m.cap_ov if cap else m.low_ov
    b_out = -ov
    t_out = h + ov
    rnd = m.roundness
    heavy = max(0.0, (m.wght - 400.0) / 600.0)

    mp = m.squircle_params(cap=cap)
    kx, ky = mp["kx"], mp["ky"]
    ikx, iky = mp["ikx"], mp["iky"]

    o_top_safe = max(m.O_top, 1.0)
    raw_wall_bot = min((m.O_side if cap else m.o_side) * 0.97, w * 0.37)
    raw_wall_top = raw_wall_bot * 0.95
    # Match native Google Sans `three` (3): ~0.97*O_top at w400 -> ~0.85*O_top at w900; mid_bar ~0.98*B_mid.
    if cap:
        raw_bar = min(m.O_top * (0.97 - 0.12 * heavy), h * 0.255)
        raw_mid = min(m.B_mid * 0.98, raw_bar * 0.90)
    else:
        raw_bar = min(m.o_top * (0.97 - 0.12 * heavy), h * 0.26)
        raw_mid = min(m.o_top * (m.B_mid / o_top_safe) * 0.98, raw_bar * 0.90)

    mid_y = h * 0.515
    min_ch = max(12.0, h * 0.115)
    avail_u = max(16.0, (t_out - mid_y) - min_ch)
    avail_l = max(16.0, (mid_y - b_out) - min_ch)
    if raw_bar + raw_mid * 0.5 > avail_u or raw_bar + raw_mid * 0.5 > avail_l:
        lim = min(avail_u, avail_l)
        s = lim / max(1e-6, raw_bar + raw_mid * 0.5)
        raw_bar *= s
        raw_mid *= s

    top_r = r - max(6.0, w * 0.048)
    bot_r = r
    in_t = t_out - raw_bar
    in_b = b_out + raw_bar
    bar_t = mid_y + raw_mid * 0.5
    bar_b = mid_y - raw_mid * 0.5

    min_cw = max(16.0, w * 0.14)
    in_top_r = max(l + w * 0.36 + min_cw * 0.5, top_r - raw_wall_top)
    in_bot_r = max(l + w * 0.36 + min_cw * 0.5, bot_r - raw_wall_bot)
    bar_l = max(l + w * 0.34, min(in_top_r - raw_wall_top * 0.42, l + w * 0.40))
    bar_l = min(bar_l, in_top_r - min_cw * 0.65, in_bot_r - min_cw * 0.65)
    waist_in_x = min(in_top_r - 4.0, bar_l + (in_top_r - bar_l) * 0.42)

    waist_x = max(bar_l + raw_wall_bot * 0.55, r - min(w * 0.26, max(20.0, w * 0.23)))
    waist_x = min(waist_x, top_r - 8.0)

    top_cx = l + w * 0.49
    bot_cx = l + w * 0.51

    # Keep left mouth generously open across wght=400..1000 matching native Google Sans `3`.
    cut_dx = min(w * 0.19, raw_wall_bot * 0.90)
    cut_dy = min(raw_bar * 0.24, h * 0.055)

    bo_x = l + w * (0.025 + 0.030 * heavy)
    bo_y = max(b_out + raw_bar * 0.66, h * (0.212 - 0.022 * heavy))
    bi_x = min(bot_cx - 10.0, bo_x + cut_dx)
    bi_y = min(in_b + (bar_b - in_b) * 0.34, bo_y + cut_dy)
    b_pill_pull = hypot(bi_x - bo_x, bi_y - bo_y) * 0.32 * rnd
    bo_xp = bo_x + b_pill_pull * 0.35
    bo_yp = bo_y - b_pill_pull * 0.10
    bi_xp = bi_x + b_pill_pull * 0.35
    bi_yp = bi_y - b_pill_pull * 0.10

    to_x = l + w * (0.052 + 0.030 * heavy)
    to_y = min(t_out - raw_bar * 0.66, h * (0.790 + 0.022 * heavy))
    ti_x = min(top_cx - 10.0, to_x + cut_dx)
    ti_y = max(in_t - (in_t - bar_t) * 0.34, to_y - cut_dy)
    t_pill_pull = hypot(ti_x - to_x, ti_y - to_y) * 0.32 * rnd
    to_xp = to_x + t_pill_pull * 0.35
    to_yp = to_y + t_pill_pull * 0.10
    ti_xp = ti_x + t_pill_pull * 0.35
    ti_yp = ti_y + t_pill_pull * 0.10

    y_tr = (mid_y + 3.0 + t_out) * 0.51
    y_br = (b_out + mid_y - 3.0) * 0.49
    y_itr = (bar_t + in_t) * 0.50
    y_ibr = (in_b + bar_b) * 0.50

    bar_tip_x = bar_l + raw_mid * 0.45 * rnd
    pts = [
        (bot_cx, b_out, True),
        (bot_cx - (bot_cx - bo_xp) * (kx * 1.15), b_out, False),
        (bo_xp + (bot_cx - bo_xp) * 0.18, bo_yp - (bo_yp - b_out) * 0.52, False),
        (bo_xp, bo_yp, True),
    ]
    pts.extend(_pill_end_quads((bo_xp, bo_yp), (bi_xp, bi_yp), rnd))
    pts.extend([
        (bi_xp, bi_yp, True),
        (bi_xp + (bot_cx - bi_xp) * 0.25, in_b + (bi_yp - in_b) * 0.18, False),
        (bot_cx - (bot_cx - bi_xp) * (ikx * 0.92), in_b, False),
        (bot_cx, in_b, True),
        (bot_cx + (in_bot_r - bot_cx) * ikx, in_b, False),
        (in_bot_r, y_ibr - max(2.0, y_ibr - in_b) * iky, False),
        (in_bot_r, y_ibr, True),
        (in_bot_r, y_ibr + max(2.0, bar_b - y_ibr) * iky, False),
        (waist_in_x + (in_bot_r - waist_in_x) * ikx, bar_b, False),
        (waist_in_x, bar_b, True),
        (bar_tip_x, bar_b, True),
    ])
    pts.extend(_pill_end_quads((bar_tip_x, bar_b), (bar_tip_x, bar_t), rnd))
    pts.extend([
        (bar_tip_x, bar_t, True),
        (waist_in_x, bar_t, True),
        (waist_in_x + (in_top_r - waist_in_x) * ikx, bar_t, False),
        (in_top_r, y_itr - max(2.0, y_itr - bar_t) * iky, False),
        (in_top_r, y_itr, True),
        (in_top_r, y_itr + max(2.0, in_t - y_itr) * iky, False),
        (top_cx + (in_top_r - top_cx) * ikx, in_t, False),
        (top_cx, in_t, True),
        (top_cx - (top_cx - ti_xp) * (ikx * 0.92), in_t, False),
        (ti_xp + (top_cx - ti_xp) * 0.25, in_t - (in_t - ti_yp) * 0.18, False),
        (ti_xp, ti_yp, True),
    ])
    pts.extend(_pill_end_quads((ti_xp, ti_yp), (to_xp, to_yp), rnd))
    pts.extend([
        (to_xp, to_yp, True),
        (to_xp + (top_cx - to_xp) * 0.18, to_yp + (t_out - to_yp) * 0.52, False),
        (top_cx - (top_cx - to_xp) * (kx * 1.15), t_out, False),
        (top_cx, t_out, True),
        (top_cx + (top_r - top_cx) * kx, t_out, False),
        (top_r, y_tr + (t_out - y_tr) * ky, False),
        (top_r, y_tr, True),
        (top_r, mid_y + 3.0 + (y_tr - mid_y - 3.0) * ky * 0.78, False),
        (waist_x + (top_r - waist_x) * 0.44, mid_y + 3.0 + (y_tr - mid_y - 3.0) * 0.22, False),
        (waist_x, mid_y + 3.0, True),
        (waist_x, mid_y - 3.0, True),
        (waist_x + (bot_r - waist_x) * 0.48, mid_y - 3.0 - (mid_y - 3.0 - y_br) * 0.22, False),
        (bot_r, y_br + (mid_y - 3.0 - y_br) * ky * 0.78, False),
        (bot_r, y_br, True),
        (bot_r, b_out + (y_br - b_out) * ky, False),
        (bot_cx + (bot_r - bot_cx) * kx, b_out, False),
    ])
    _append_cw(p, pts)
    if mirror:
        p.outline = _mirror(p.outline)


def _draw_ze_pair(d):
    """Draw uppercase З directly from un-stretched native 3 and lowercase з with true x-height contrast."""
    m = d.metrics
    # Keep native 3 completely un-distorted (sx=1.0, sy=1.0) so contrast matches Google Sans Flex 100%.
    nat3 = d.native("3", upright=True)
    dl = d.sb(10.0, True)
    dr = d.sb(10.0, True)
    z_cap = nat3.transform(dx=dl)
    z_cap.advance = nat3.advance + dl + dr
    d.put("З", z_cap)

    # Lowercase з drawn natively at x-height (eliminates 0.725 vertical squash contrast collapse!).
    adv = m.o_adv * 0.82
    lsb = d.sb(54.0, False)
    rsb = d.sb(60.0, False)
    p = _make_letter(d, False, adv, lsb, rsb, ref="o")
    _draw_ze(p, m, cap=False, mirror=False)
    d.put("з", p)


def _text_counter_minimum(metrics, minimum):
    """Fade the clearance needed at UI sizes into the display drawing."""
    return minimum * min(1.0, max(0.0, (36.0 - metrics.opsz) / 18.0))


def _draw_ef(d, cap):
    """Draw Ф / ф with true Google Sans O/o contrast, balanced stem extension, and stable optical width."""
    m = d.metrics
    heavy = max(0.0, (m.wght - 400.0) / 600.0)
    condensed = max(0.0, (100.0 - m.wdth) / 75.0)
    display = max(0.0, (m.opsz - 36.0) / 108.0)

    # Preserve native O/o vertical-to-horizontal contrast cleanly across all weights (gentle modulation only).
    stem = m.stem(cap) * ((0.96 if cap else 0.94) - 0.04 * heavy)
    native_wall = m.O_side if cap else m.o_side
    side = native_wall * ((0.95 if cap else 0.94) - (0.04 + 0.06 * condensed) * heavy)
    top = (m.O_top if cap else m.o_top) * (0.94 - 0.05 * heavy)

    if cap:
        native_o = d.native("O", upright=True)
        left, bottom, right, upper = native_o.bounds()
        native_width = right - left
        # Balanced ~1.06x O width and 0.77x bowl height so the stem extends clearly above & below the ring.
        natural_width = native_width * (1.06 - 0.015 * heavy)
        bowl_h = (upper - bottom) * 0.77
        bearing = (native_o.advance - native_width) * 0.48
        bearing += display * (16.0 + 10.0 * condensed)
        top = min(top, bowl_h * 0.34)
    else:
        native_width = m.o_adv - 2.0 * m.o_lsb
        natural_width = native_width * (1.14 - 0.02 * heavy)
        bearing = m.o_lsb * 1.04

    # Smooth counter guard without inflating lowercase ф into a wide pancake at opsz=18.
    counter = max(
        104.0 - 32.0 * display,
        0.26 * (native_width - 2.0 * native_wall),
        _text_counter_minimum(m, 132.0 if cap else 220.0),
    )
    bowl_w = max(natural_width, stem + 2.0 * (side + counter))
    ref = "O" if cap else "o"
    p = d.letter(cap, width=bowl_w, left=bearing, right=bearing, ref=ref)

    if cap:
        for contour, width, height in (
            (native_o.contours[0], bowl_w, bowl_h),
            (native_o.contours[1], bowl_w - 2.0 * side, bowl_h - 2.0 * top),
        ):
            oval = Outline(0, [contour])
            l, b, r, t = oval.bounds()
            sx, sy = width / (r - l), height / (t - b)
            p.outline.add(oval.transform(
                sx=sx, sy=sy, dx=p.mid - (l + r) * 0.50 * sx,
                dy=m.cap_h * 0.50 - (b + t) * 0.50 * sy,
            ))
        tip_radius = stem * 0.50 * m.roundness
        p.stem(
            p.mid - stem * 0.5,
            bottom=-m.rond_ov_cap,
            top=m.cap_h + m.rond_ov_cap,
            weight=stem / p.v,
            top_r=tip_radius,
            bottom_r=tip_radius,
        )
        d.put("Ф", p)
    else:
        mp = m.squircle_params(cap=False)
        p.squircle(
            p.left,
            -m.low_ov,
            p.right,
            m.x_h + m.low_ov,
            wall_side=side,
            wall_top=top,
            wall_bot=top,
            kx=mp["kx"] * 0.96,
            ky=mp["ky"] * 0.98,
            ikx=mp["ikx"] * 0.96,
            iky=mp["iky"] * 0.98,
            cap=False,
        )
        p.stem(
            p.mid - stem * 0.5,
            bottom=m.desc_y - m.rond_ov_low,
            top=m.cap_h + m.rond_ov_cap,
            weight=stem / p.v,
        )
        d.put("ф", p)


def _draw_yer_bowl(
    p, m, stem_x, right, top, *, cap, stem_w=None, draw_spine=False, stroke_scale=1.0,
    min_counter_width=None, min_counter_height=0.0,
):
    """Attach a flat-base P/b-matched curved bowl preserving true Google Sans Flex contrast."""
    sw = m.stem(cap) if stem_w is None else stem_w
    wall = m.B_rwall_bot if cap else m.o_side * 0.96
    o_top_safe = max(m.O_top, 1.0)
    # Single-bowl letters (Ь/ь, Ъ/ъ, Ы/ы, Љ/љ, Њ/њ) follow single-bowl P/b contrast, not B_mid!
    if cap:
        top_bar = m.B_top * 0.98
        bot_bar = m.B_bot * 0.98
    else:
        top_bar = m.o_top * (m.B_top / o_top_safe) * 0.98
        bot_bar = m.o_top * (m.B_bot / o_top_safe) * 0.98
    bar_scale = stroke_scale
    if min_counter_height:
        # Guard counter height gently without collapsing horizontal bars below 78% of natural weight.
        guard_scale = (top - min_counter_height) / max(1.0, top_bar + bot_bar)
        bar_scale = min(bar_scale, max(stroke_scale * 0.78, guard_scale))
    p.curved_bowl(
        stem_x,
        0.0,
        right,
        top,
        stem_w=sw,
        wall=wall * stroke_scale,
        top_bar=top_bar * bar_scale,
        bot_bar=bot_bar * bar_scale,
        flat_base=True,
        top_ov=0.0,
        spine_top_r=0.0,
        spine_bot_r=0.0,
        draw_spine=draw_spine,
        min_counter_width=min_counter_width,
    )


def _reserve_yer_counter(p, stem_x, right, stem, wall, opening):
    """Increase the advance only when the bowl cannot fit a text-size counter."""
    if not opening:
        return right
    widened = max(right, stem_x + stem + wall + opening)
    p.outline.advance += widened - right
    return widened


def _draw_yers(d, cap):
    """Draw Ь/ь, Ъ/ъ, Ы/ы with balanced wall/bar contrast and open counter windows."""
    m = d.metrics
    ch = m.cap_h if cap else m.x_h
    sw = m.stem(cap)
    spine_r = sw * 0.55 * m.roundness
    rond_ov = m.rond_ov(cap)
    rond_r = sw * 0.50 * m.roundness
    bowl_top = ch * (0.640 if cap else 0.695)
    opening = _text_counter_minimum(m, 165.0 if cap else 185.0)
    opening_height = _text_counter_minimum(m, 200.0 if cap else 205.0)
    wall = m.B_rwall_bot if cap else m.o_side * 0.96

    # Ь / ь
    adv = m.B_adv * 1.00 if cap else m.o_adv * 0.91
    lsb = m.B_lsb if cap else m.n_lsb
    rsb = d.sb(78.0 if cap else 72.0, cap)
    p = _make_letter(d, cap, adv, lsb, rsb, ref="B" if cap else "o")
    p.stem(
        p.left,
        bottom=0.0,
        top=ch + rond_ov,
        weight=sw / p.v,
        corner_radii=(spine_r, rond_r, rond_r, 0.0),
        sharp_corners=(3,),
    )
    soft_top = bowl_top + ch * 0.020 if cap else bowl_top
    right = _reserve_yer_counter(p, p.left, p.right, sw, wall, opening)
    _draw_yer_bowl(
        p, m, p.left, right, soft_top, cap=cap, stem_w=sw,
        stroke_scale=0.98 if cap else 1.0,
        min_counter_width=opening, min_counter_height=opening_height,
    )
    d.set_anchor_x("Ь" if cap else "ь", p.left + sw * 1.15)
    d.put("Ь" if cap else "ь", p)

    # Ъ / ъ
    adv_hard = m.B_adv * 1.09 if cap else m.o_adv * 0.99
    lsb_hard = d.sb(46.0 if cap else 42.0, cap)
    p = _make_letter(d, cap, adv_hard, lsb_hard, rsb, ref="B" if cap else "o")
    top_h = m.B_top if cap else m.o_top * 0.98
    bar_r = top_h * 0.50 * m.roundness
    flag_w = max(sw * 1.20, p.width * 0.24)
    stem_x = min(p.right - sw * 2.0, p.left + flag_w)
    flag_trim = 0.58 * max(0.0, stem_x - p.left) if cap else 0.0
    p.stem(
        stem_x,
        bottom=0.0,
        top=ch,
        weight=sw / p.v,
        corner_radii=(spine_r, 0.0, spine_r, 0.0),
        sharp_corners=(1, 3),
    )
    p.bar(
        p.left + flag_trim,
        ch - top_h * 0.5,
        stem_x + sw * 0.52,
        thickness=top_h,
        overhang_left=True,
        corner_radii=(bar_r, bar_r, 0.0, 0.0),
        sharp_corners=(2, 3),
    )
    right = _reserve_yer_counter(p, stem_x, p.right, sw, wall, opening)
    _draw_yer_bowl(
        p, m, stem_x, right, bowl_top, cap=cap, stem_w=sw,
        min_counter_width=opening, min_counter_height=opening_height,
    )
    # Bring the whole glyph left after trimming so the shorter flag keeps its optical bearing.
    shift = flag_trim * 0.48
    p.outline = p.outline.transform(dx=-shift)
    p.outline.advance -= shift
    d.set_anchor_x("Ъ" if cap else "ъ", stem_x + sw * 0.54 - shift)
    d.put("Ъ" if cap else "ъ", p)

    # Ы / ы
    adv_y = m.M_adv * 1.03 if cap else m.o_adv * 1.28
    lsb_y = m.H_lsb if cap else m.n_lsb
    p = _make_letter(d, cap, adv_y, lsb_y, lsb_y, ref="M" if cap else "o")
    sw_y = min(sw * 0.97, p.width * 0.26)
    rnd_y = sw_y * 0.50 * m.roundness
    sp_y = sw_y * 0.55 * m.roundness
    w_scale = m.wdth_ratios["H" if cap else "n"]
    reference_gap = max(sw_y * 0.34, min(sw_y * 0.88, sw_y * 0.78 * w_scale))
    bowl_r = max(p.left + sw_y * 2.2, p.right - sw_y - reference_gap)
    open_gap = p.right - sw_y - bowl_r
    gap = max(open_gap * 0.58, min(open_gap * 0.84, 48.0))
    bowl_r = _reserve_yer_counter(p, p.left, bowl_r, sw_y, wall * 0.94, opening)
    stem_left = bowl_r + gap
    p.stem(
        p.left,
        bottom=0.0,
        top=ch + rond_ov,
        weight=sw_y / p.v,
        corner_radii=(sp_y, rnd_y, rnd_y, 0.0),
        sharp_corners=(3,),
    )
    # Keep bowl right wall strong while protecting open counter on condensed/heavy masters.
    _draw_yer_bowl(
        p, m, p.left, bowl_r, bowl_top, cap=cap, stem_w=sw_y,
        stroke_scale=0.95, min_counter_width=opening,
        min_counter_height=opening_height,
    )
    p.stem(stem_left, bottom=-rond_ov, top=ch + rond_ov, weight=sw_y / p.v)
    p.outline.advance -= open_gap - gap
    d.put("Ы" if cap else "ы", p)


def _draw_open_e(d, cap, upright=True, *, bar_extension=0.0):
    """Build Є/є (or upright base for Э/э) from native C/c with balanced center bar contrast."""
    m = d.metrics
    ch = m.cap_h if cap else m.x_h
    c_up = d.native("C" if cap else "c", upright=True)
    c_target = c_up if upright else d.native("C" if cap else "c", upright=False)

    in_l = c_up.contours[0][23 if cap else 25][0]
    top_in = c_up.contours[0][20 if cap else 22][0]
    lip_gap_y = c_up.contours[0][14 if cap else 15][1] - c_up.contours[0][33][1]

    # Centered open bar in є/э has generous top & bottom space (track E_mid/O_top, never closed-eye e_bar!).
    o_top_safe = max(m.O_top, 1.0)
    raw_bar_h = m.E_mid if cap else (m.o_top * (m.E_mid / o_top_safe))
    bar_h = min(raw_bar_h, max(16.0, lip_gap_y * 0.74))
    bar_r = bar_h * 0.50 * m.roundness
    x0 = in_l - m.stem(cap) * 0.38
    x1 = top_in + (top_in - in_l) * ((0.14 if cap else 0.16) + bar_extension)

    bar_pen = d.letter(cap, 1)
    bar_pen.outline = Outline(c_target.advance)
    bar_pen.bar(
        x0,
        ch * 0.505,
        x1,
        thickness=bar_h,
        overhang_right=False,
        corner_radii=(0.0, 0.0, bar_r, bar_r),
        sharp_corners=(0, 1),
    )
    bar_out = bar_pen.outline
    if not upright and m.slant:
        bar_out = shear_slnt(bar_out, m.slant, m.slant_pivot)

    out = c_target.copy()
    out.add(bar_out)
    return out


def _draw_round_e_pair(d, cap):
    """Draw Є/є, Э/э, Ө/ө from native C/c and O/o with matched center bar contrast."""
    je_out = _draw_open_e(d, cap, upright=True)
    d.put("Є" if cap else "є", je_out)
    e = _draw_open_e(d, cap, bar_extension=0.04) if cap else je_out
    d.put("Э" if cap else "э", _mirror(e))

    m = d.metrics
    o_up = d.native("O" if cap else "o", upright=True)
    l_o, _, r_o, _ = o_up.bounds()
    il, low_c, ir, high_c = _oval_counter(o_up)
    o_top_safe = max(m.O_top, 1.0)
    raw_bar = (m.E_mid * 0.96) if cap else (m.o_top * (m.E_mid / o_top_safe) * 0.96)
    bar_h = min(raw_bar, max(14.0, (high_c - low_c) * 0.42))
    p = d.letter(cap, 1)
    p.outline = o_up.copy()
    x0 = max(l_o + 4.0, il - m.stem(cap) * 0.45)
    x1 = min(r_o - 4.0, ir + m.stem(cap) * 0.45)
    p.bar(x0, (low_c + high_c) * 0.5, x1, thickness=bar_h, sharp_corners=(0, 1, 2, 3))
    d.put("Ө" if cap else "ө", p)


def _draw_yu(d, cap):
    """Draw Ю / ю: full stem + native-contrast bridge + true squircle oval (zero sx distortion!)."""
    m = d.metrics
    ch = m.cap_h if cap else m.x_h
    sw = m.stem(cap)
    lsb = m.ref_lsb(cap)
    rsb = m.O_lsb if cap else m.o_lsb
    ov = m.cap_ov if cap else m.low_ov
    heavy = max(0.0, (m.wght - 400.0) / 600.0)
    w_scale = m.wdth_ratios["O" if cap else "o"]

    # True un-distorted Google Sans wall thicknesses (matching O/o contrast ratio 1:1).
    wall_side = (m.O_side if cap else m.o_side) * (0.97 - 0.03 * heavy)
    wall_top = (m.O_top if cap else m.o_top) * (0.97 - 0.03 * heavy)

    # Compact, balanced oval width (~0.84*O / ~0.85*o) with guaranteed open counter at heavy/condensed.
    native_o_w = (m.O_adv - 2.0 * m.O_lsb) if cap else (m.o_adv - 2.0 * m.o_lsb)
    min_counter = max(36.0, native_o_w * 0.16)
    oval_w = max(native_o_w * (0.84 if cap else 0.85), 2.0 * wall_side + min_counter)

    # Harmonious gap between vertical stem and oval (~0.82*stem at w400, gently compacting at heavy weights).
    if m.wght <= 400.0:
        base_gap = 78.0 + 48.0 * max(0.0, m.wght / 400.0)
    else:
        base_gap = 126.0 - 22.0 * min(heavy, 1.0)
    gap = max(28.0, base_gap * (1.0 if cap else 0.84) * w_scale)

    oval_l = lsb + sw + gap
    oval_r = oval_l + oval_w

    p = d.letter(cap, 1)
    p.stem(lsb, bottom=-m.rond_ov(cap), top=ch + m.rond_ov(cap), weight=sw / p.v)
    p.squircle(
        oval_l,
        -ov,
        oval_r,
        ch + ov,
        wall_side=wall_side,
        wall_top=wall_top,
        wall_bot=wall_top,
        cap=cap,
    )

    # Strong bridge matching H_bar/o_top contrast (never crushed e_bar!).
    bridge_h = (m.H_bar * 0.94) if cap else (m.o_top * (0.92 - 0.06 * heavy))
    bridge_r = oval_l + wall_side * 0.58
    p.bar(lsb + sw * 0.48, ch * 0.505, bridge_r, thickness=bridge_h, sharp_corners=(0, 1, 2, 3))
    p.outline.advance = oval_r + rsb
    d.put("Ю" if cap else "ю", p)


def _draw_ya(d, cap):
    """Draw Я (un-distorted mirrored native R) & я (true R-matched x-height mirror with constant-weight leg)."""
    m = d.metrics
    if cap:
        # Cleanly mirror native Google Sans Flex R without distorting leg shear or stroke weight.
        r_up = d.native("R", upright=True)
        mir = _mirror(r_up)
        l_m, _, r_m, _ = mir.bounds()
        target_lsb = max(14.0, d.sb(26.0, True))
        dl = target_lsb - l_m
        out = mir.transform(dx=dl)
        out.advance = max(r_m + dl + m.H_lsb, mir.advance + dl)
        d.put("Я", out)
        return

    adv = m.n_adv * 1.02
    lsb = d.sb(28.0, False)
    rsb = m.n_lsb
    p = _make_letter(d, False, adv, lsb, rsb, ref="n")

    l, r, w, xh = p.left, p.right, p.width, m.x_h
    sw = m.n_stem
    wt = max(0.0, min(1.0, (sw - 170.0) / 260.0))
    rond_ov = m.rond_ov_low
    rond_r = sw * 0.50 * m.roundness
    spine_r = sw * 0.55 * m.roundness

    # Track native R's exact bowl proportions and bar contrast ratios (never collapse bot_bar to e_bar!).
    o_top_safe = max(m.O_top, 1.0)
    top_bar = m.o_top * (m.B_top / o_top_safe)
    bot_bar = m.o_top * (m.R_bar / o_top_safe)
    wall = m.o_side * 0.96
    bowl_bot = xh * (0.400 - 0.064 * wt)
    # Match native R's generous bowl width (leg foot kicks out ~6.5% past bowl edge).
    bowl_l = l + min(w * 0.075, max(sw * 0.14, w * 0.062))

    p.stem(
        r - sw,
        bottom=-rond_ov,
        top=xh,
        weight=sw / p.v,
        corner_radii=(rond_r, 0.0, spine_r, rond_r),
        sharp_corners=(1,),
    )

    bowl_w = max(sw + 24.0, r - bowl_l)
    bowl_p = d.letter(False, 1)
    bowl_p.curved_bowl(
        0.0,
        bowl_bot,
        bowl_w,
        xh,
        stem_w=sw,
        wall=wall,
        top_bar=top_bar,
        bot_bar=bot_bar,
        flat_base=True,
        top_ov=0.0,
        spine_top_r=0.0,
        spine_bot_r=0.0,
        draw_spine=False,
    )
    p.outline.add(bowl_p.outline.transform(sx=-1.0, dx=r))

    # True constant-perpendicular-thickness diagonal leg mirrored from native R geometry + _diag_cap_pts!
    foot_l = l
    join_y_l = bowl_bot + bot_bar * 0.45
    join_y_r = bowl_bot + bot_bar * 0.60
    # Mirror native R's leg join under the lower-middle of the bowl (~38-44% of bowl width from right stem).
    leg_top_l = bowl_l + bowl_w * (0.31 + 0.055 * wt)
    leg_top_l = max(foot_l + 10.0, min(r - sw * 1.15, leg_top_l))

    dx_l = foot_l - leg_top_l
    dy_l = -join_y_l
    sin_theta = abs(dy_l) / max(1e-6, hypot(dx_l, dy_l))
    diag_w = min(sw * (0.94 - 0.11 * wt), w * 0.34)
    # Exact horizontal foot span for constant perpendicular stroke thickness across wdth=25..151!
    max_foot = max(sw * 0.65, (r - sw - foot_l) * 0.72)
    foot_w = min(diag_w / max(0.42, sin_theta), max_foot)
    foot_r = foot_l + foot_w
    # Parallel right edge anchored to foot_r with the same slope (dx_l / dy_l), safely tucked inside right stem.
    leg_top_r = foot_r + (leg_top_l - foot_l) * (join_y_r / max(1e-6, join_y_l))
    leg_top_r = max(leg_top_l + 6.0, min(r - sw * 0.22, leg_top_r))

    foot_cap = _diag_cap_pts(
        (foot_r, 0.0), (leg_top_r, join_y_r),
        (foot_l, 0.0), (leg_top_l, join_y_l),
        0.0, m.rond_ov_low_max, m.roundness, -1.0,
    )
    _append_cw(p, [(leg_top_l, join_y_l, True), (leg_top_r, join_y_r, True)] + foot_cap)
    d.put("я", p)


def _draw_serbian_dje_tshe(d, cap, hook):
    """Draw Ђ/ђ and Ћ/ћ using native hbar for ћ and full-weight hooks across wght=1..1000."""
    # Native Google Sans Flex hbar is exact lowercase Serbian ћ across all 6 axes!
    if not cap and not hook:
        d.put("ћ", d.native("hbar", upright=False), slanted=True)
        return

    m = d.metrics
    ch = m.cap_h
    xh = m.x_h
    sw = m.stem(cap)
    rond_ov = m.rond_ov(cap)

    if cap:
        adv = m.H_adv * 0.87
        lsb = d.sb(58.0, True)
        rsb = m.H_lsb * 0.65
        if not hook:
            inset = max((adv - lsb - rsb) * 0.19, sw * 0.85)
            adv = max(adv, lsb + rsb + inset + sw * 1.96 + max(72.0, sw * 0.30))
        p = _make_letter(d, True, adv, lsb, rsb, ref="H")
        stem_x = p.left + max(p.width * 0.19, sw * 0.85)
        top_h = m.H_bar
        bar_r = top_h * 0.50 * m.roundness
        bar_end = min(p.right, stem_x + sw + max(p.width * 0.34, sw * 1.25))
        p.stem(stem_x, bottom=-rond_ov, top=ch - top_h * 0.4, weight=sw / p.v)
        p.bar(
            p.left,
            ch - top_h * 0.5,
            bar_end,
            thickness=top_h,
            overhang_left=True,
            overhang_right=True,
            radius=bar_r,
        )
        arch_top = ch * 0.68
        if not hook:
            p.curved_arch(
                stem_x + sw * 0.94,
                0.0,
                p.right,
                arch_top,
                leg_w=sw * 0.96,
                top_bar=m.H_bar * 0.95,
                arch_ov=m.cap_ov * 0.60,
                bottom_y=-rond_ov,
                inktrap=True,
            )
        else:
            right_leg = max(stem_x + sw * 1.6, p.right)
            leg_w = min(sw * 0.94, (right_leg - (stem_x + sw)) * 0.44)
            p.curved_arch(
                stem_x + sw,
                arch_top * 0.36,
                right_leg,
                arch_top,
                leg_w=leg_w,
                top_bar=m.H_bar * 0.95,
                arch_ov=m.cap_ov * 0.60,
                bottom_y=arch_top * 0.28,
                pill_r=0.0,
                inktrap=True,
            )
            hook_end_x = max(stem_x + sw + leg_w * 0.45, p.mid + sw * 0.08)
            hook_bar = min(m.H_bar * 0.94, arch_top * 0.42)
            hook_y = -m.cap_ov * 0.35 + hook_bar * 0.50
            x_ctr = right_leg - leg_w * 0.5
            # Full leg_w and hook_bar (no 290/240 cap!) so Ђ stays solid through wght=700..1000.
            hook_pen = Pen(p.outline, leg_w, hook_bar, m.roundness, metrics=m)
            hook_pen.stroke(
                (x_ctr, arch_top * 0.46),
                ((x_ctr, hook_y + 36.0), (hook_end_x + (x_ctr - hook_end_x) * 0.55, hook_y), (hook_end_x, hook_y)),
                weight=1.0,
                cap_start=0.0,
                cap_end=m.roundness,
            )
    else:
        # Lowercase ђ matched to native Google Sans Flex hbar's crossbar & arch proportions.
        hb = d.native("hbar", upright=True)
        hb_bar_c = hb.contours[1]
        hb_bar_b = min(y for _, y, _ in hb_bar_c)
        hb_bar_t = max(y for _, y, _ in hb_bar_c)
        hb_bar_h = max(20.0, hb_bar_t - hb_bar_b)
        hb_bar_cy = (hb_bar_b + hb_bar_t) * 0.5

        adv = hb.advance * 1.02
        lsb = d.sb(54.0, False)
        rsb = m.n_lsb * 0.82
        p = _make_letter(d, False, adv, lsb, rsb, ref="n")
        stem_x = p.left + max(p.width * 0.14, sw * 0.55)
        p.stem(stem_x, bottom=-rond_ov, top=ch + m.rond_ov_cap, weight=sw / p.v)

        bar_end = min(p.right, stem_x + sw + max(p.width * 0.28, sw * 1.15))
        p.bar(
            p.left,
            hb_bar_cy,
            bar_end,
            thickness=hb_bar_h,
            overhang_left=True,
            overhang_right=True,
            radius=hb_bar_h * 0.50 * m.roundness,
        )

        right_leg = max(stem_x + sw * 1.6, p.right)
        leg_w = min(sw * 0.96, (right_leg - (stem_x + sw)) * 0.44)
        p.curved_arch(
            stem_x + sw,
            0.0,
            right_leg,
            xh,
            leg_w=leg_w,
            top_bar=m.o_top,
            arch_ov=m.low_ov,
            bottom_y=xh * 0.08,
            pill_r=0.0,
            inktrap=True,
        )
        x_ctr = right_leg - leg_w * 0.5
        hook_bot = max(-420.0 + m.o_top * 0.5, m.desc_y * 0.88 + m.o_top * 0.5)
        hook_end_x = max(stem_x + sw * 0.65, p.mid - sw * 0.05)
        hook_pen = Pen(p.outline, leg_w, m.o_top * 0.94, m.roundness, metrics=m)
        hook_pen.stroke(
            (x_ctr, xh * 0.22),
            (x_ctr, -xh * 0.06),
            (
                (x_ctr, hook_bot),
                (hook_end_x + (x_ctr - hook_end_x) * 0.52, hook_bot - 12.0),
                (hook_end_x, hook_bot + xh * 0.08),
            ),
            weight=1.0,
            cap_start=0.0,
            cap_end=m.roundness,
        )

    d.set_anchor_x(("Ђ" if hook else "Ћ") if cap else "ђ", stem_x + sw * 0.72)
    d.put(("Ђ" if hook else "Ћ") if cap else "ђ", p)


def _draw_lj_nj(d, cap, chars, base_char):
    """Build Љ/љ and Њ/њ by combining curved Л/л or Н/н with contrast-true flat-base bowl."""
    m = d.metrics
    ch = m.cap_h if cap else m.x_h
    sw = m.stem(cap)
    base = d.get(base_char).copy()
    _, _, r_base, _ = base.bounds()
    bowl_top = ch * (0.640 if cap else 0.695)
    opening = _text_counter_minimum(m, 155.0 if cap else 175.0)
    opening_height = _text_counter_minimum(m, 195.0 if cap else 200.0)
    wall = m.B_rwall_bot if cap else m.o_side * 0.96

    bowl_w = (m.B_adv - m.B_lsb - d.sb(78.0, True)) * 0.80 if cap else (m.o_adv - m.o_lsb * 2.0) * 0.74
    bowl_w = max(sw * 2.2, bowl_w, sw + wall + opening)
    stem_x = r_base - sw

    p = d.letter(cap, 1)
    p.outline = base
    _draw_yer_bowl(
        p, m, stem_x, stem_x + bowl_w, bowl_top, cap=cap, stem_w=sw, draw_spine=True,
        min_counter_width=opening, min_counter_height=opening_height,
    )
    p.outline.advance = stem_x + bowl_w + d.sb(72.0 if cap else 66.0, cap)
    d.put(chars[0 if cap else 1], p)


def _draw_schwa(d, cap):
    """Ә/ә map directly to native Google Sans Flex uni018F/uni0259 via HOMOGLYPHS."""
    return


def _draw_cedilla(d, cap, chars, base_char, is_c=False):
    """Draw Ҫ/ҫ (native Ccedilla/ccedilla with slant) and Ҙ/ҙ (with native uni0327)."""
    if is_c:
        d.put(chars[0 if cap else 1], d.native("Ccedilla" if cap else "ccedilla", upright=False), slanted=True)
        return

    base = d.get(base_char).copy()
    bl, _, br, _ = base.bounds()
    ced = d.native("uni0327", upright=True)
    cx = bl + (br - bl) * 0.50
    p = d.letter(cap, 1)
    p.outline = base
    _add_shape(p, ced, x=cx - 10.0, y=14.0 if cap else 10.0)
    d.put(chars[0 if cap else 1], p)


def _safe_tail_depth(m, cap, raw_depth):
    """Keep extended descenders well inside sTypoDescender (-572) across wght=1000."""
    limit = 450.0 if cap else 440.0
    return min(raw_depth, limit)


def _draw_descender_peg(p, m, x, cap, depth=290.0, direction=0, width_scale=0.84):
    """Draw a Google Sans tapered descender peg with sharp top join & pill tip."""
    sw = m.stem(cap) * width_scale
    half = sw * 0.50
    foot_r = min(half * 0.96, sw * 0.46) * m.roundness
    bar_h = m.H_bar if cap else m.o_top
    safe_d = _safe_tail_depth(m, cap, depth)
    dx = direction * sw * 0.24
    p.polygon(
        [
            (x - half, 0.52 * bar_h),
            (x + half, 0.52 * bar_h),
            (x + half * 0.92 + dx, -safe_d),
            (x - half * 0.92 + dx, -safe_d),
        ],
        corner_radii=(None, None, foot_r, foot_r),
        sharp_corners=(0, 1),
    )


def _draw_curved_tail_hook(p, m, x, b_y, cap, side=1, depth=300.0):
    """Draw a smooth curvature-safe curved hook (for Ԅ/ԅ, etc.) with zero inner kinks."""
    w_scale = max(0.50, m.wdth_ratios["H" if cap else "n"])
    reach_dx = max(160.0, m.stem(cap) * 1.18) * w_scale
    sw = min(m.stem(cap) * 0.80, reach_dx * 0.78)
    bar_h = min((m.H_bar if cap else m.o_top) * 0.88, reach_dx * 0.76)
    half_stroke = bar_h * 0.42
    max_y_center = -min(depth, 420.0 - half_stroke)
    start_y = b_y + bar_h * 0.35
    drop_y = max(max_y_center + 55.0, min(start_y - 75.0, b_y - (130.0 if cap else 105.0)))
    reach_x = x + side * reach_dx
    ctrl_y = max(max_y_center, drop_y - (95.0 if cap else 75.0))

    pen = Pen(p.outline, sw, bar_h * 0.88, m.roundness, metrics=m)
    pen.stroke(
        (x, start_y),
        ((x, ctrl_y), (x + side * reach_dx * 0.58, ctrl_y - 14.0), (reach_x, drop_y)),
        weight=1.0,
        cap_start=0.0,
        cap_end=m.roundness,
    )
    return reach_x


def _draw_terminal_hook(p, m, x, y, width, cap, direction=1):
    """Curvature-safe terminal hook for Ԃ/ԃ, Ԉ/ԉ, Ԋ/ԋ bounded >= -465."""
    w_scale = max(0.55, min(1.30, m.wdth_ratios["H" if cap else "n"]))
    w = max(width * w_scale, m.stem(cap) * 1.35)
    sw = min(m.stem(cap) * 0.86, w * 0.46)
    bh = min((m.H_bar if cap else m.o_top) * 0.90, w * 0.44)
    edge = x + direction * w
    min_ctrl_y = max(-310.0, y - w * 0.62)
    end_y = min(y + w * 0.58, (m.cap_h if cap else m.x_h) * 0.58)
    pen = Pen(p.outline, sw, bh, m.roundness, metrics=m)
    pen.stroke(
        (x, y + w * 0.40),
        (x, max(-80.0, y)),
        ((x, min_ctrl_y), (edge, min_ctrl_y - 18.0), (edge, max(-50.0, y + w * 0.04))),
        (edge, end_y),
        weight=1.0,
        cap_start=0.0,
        cap_end=m.roundness,
    )
    return edge


def _draw_komi_and_yer_ext(d, cap):
    """Draw Ԁ, Ԃ/ԃ, Ԉ/ԉ, Ԋ/ԋ, Ᲊ/ᲊ, Ѣ/ѣ, Ҍ/ҍ, Ꙏ/ꙏ, Ꙑ/ꙑ, ᲆ/ᲇ."""
    m = d.metrics
    ch = m.cap_h if cap else m.x_h
    sw = m.stem(cap)
    rond_ov = m.rond_ov(cap)
    rond_r = sw * 0.50 * m.roundness
    spine_r = sw * 0.55 * m.roundness
    bowl_top = ch * (0.640 if cap else 0.695)
    i = 0 if cap else 1

    if cap:
        adv = m.B_adv * 0.98
        p = _make_letter(d, True, adv, d.sb(78.0, True), m.B_lsb, ref="B")
        p.stem(
            p.right - sw,
            bottom=0.0,
            top=ch + rond_ov,
            weight=sw / p.v,
            corner_radii=(0.0, rond_r, rond_r, spine_r),
            sharp_corners=(0,),
        )
        bp = d.letter(True, 1)
        _draw_yer_bowl(bp, m, 0.0, p.width, bowl_top, cap=True, stem_w=sw)
        p.outline.add(bp.outline.transform(sx=-1.0, dx=p.right))
        d.put("Ԁ", p)

    for chars, base_ch in (("Ԃԃ", "Ԁԁ"), ("Ԉԉ", "Лл"), ("Ԋԋ", "Нн")):
        base = d.get(base_ch[i]).copy()
        _, _, r_b, _ = base.bounds()
        p = d.letter(cap, 1)
        p.outline = base
        size = 440.0 if cap else 350.0
        edge = _draw_terminal_hook(p, m, r_b - sw * 0.5, (m.H_bar if cap else m.o_top) * 0.30, size, cap)
        p.outline.advance = max(p.outline.advance, edge + sw * 0.5 + d.sb(68.0, cap))
        d.put(chars[i], p)

    adv_tje = (m.B_adv * 1.00 if cap else m.o_adv * 0.89)
    p = _make_letter(d, cap, adv_tje, d.sb(52.0, cap), d.sb(72.0, cap), ref="B" if cap else "o")
    top_h = m.B_top if cap else m.o_top * 0.98
    bar_r = top_h * 0.50 * m.roundness
    sw_tje = min(sw, p.width * 0.36)
    rnd_tje = sw_tje * 0.55 * m.roundness
    stem_x = min(p.right - sw_tje * 2.0, p.left + max(p.width * 0.25, sw_tje * 1.10))
    p.stem(stem_x, bottom=0.0, top=ch, weight=sw_tje / p.v, corner_radii=(rnd_tje, 0.0, 0.0, 0.0), sharp_corners=(1, 2, 3))
    p.bar(
        p.left,
        ch - top_h * 0.5,
        max(stem_x + sw_tje * 1.2, p.right - p.width * 0.16),
        thickness=top_h,
        overhang_left=True,
        overhang_right=True,
        radius=bar_r,
    )
    _draw_yer_bowl(p, m, stem_x, p.right, bowl_top, cap=cap, stem_w=sw_tje)
    d.put("Ᲊᲊ"[i], p)

    for chars, shelf, is_yat in (("Ѣѣ", 0.43, True), ("Ҍҍ", 0.23, False)):
        adv_y = (m.B_adv * 0.98 if cap else m.o_adv * 0.88)
        p = _make_letter(d, cap, adv_y, d.sb(52.0, cap), d.sb(72.0, cap), ref="B" if cap else "o")
        stem_x = min(p.right - sw * 2.0, p.left + max(p.width * 0.18, sw * 0.85))
        stem_top = (ch + 62.0 + rond_ov) if (cap and is_yat) else (m.cap_h * 0.94 + m.rond_ov_cap if (not cap and is_yat) else ch + rond_ov)
        p.stem(
            stem_x,
            bottom=0.0,
            top=stem_top,
            weight=sw / p.v,
            corner_radii=(spine_r, rond_r, rond_r, 0.0),
            sharp_corners=(3,),
        )
        _draw_yer_bowl(p, m, stem_x, p.right, bowl_top, cap=cap, stem_w=sw)
        bar_h = m.H_bar if cap else m.o_top * 0.96
        if not cap and is_yat:
            bar_y = m.x_h + (stem_top - m.rond_ov_cap - m.x_h) * 0.46
        else:
            bar_y = ch - bar_h * 0.57
        bar_r = bar_h * 0.50 * m.roundness
        p.bar(
            p.left,
            bar_y,
            min(p.right, stem_x + p.width * shelf),
            thickness=bar_h,
            overhang_left=True,
            overhang_right=True,
            radius=bar_r,
        )
        d.put(chars[i], p)

    p = _make_letter(d, cap, m.B_adv * 1.00 if cap else m.o_adv * 0.88, d.sb(52.0, cap), d.sb(76.0, cap), ref="B" if cap else "o")
    stem_x = min(p.right - sw * 2.0, p.left + max(p.width * 0.22, sw * 0.95))
    p.stem(stem_x, bottom=0.0, top=ch, weight=sw / p.v, corner_radii=(spine_r, 0.0, spine_r, 0.0), sharp_corners=(1, 3))
    _draw_yer_bowl(p, m, stem_x, p.right, bowl_top, cap=cap, stem_w=sw)
    hx = stem_x + sw * 0.50
    top_h = m.B_top if cap else m.o_top
    hook_sw = min(sw * 0.82, max(20.0, (hx - p.left) * 0.70))
    hook_bh = min(top_h * 0.86, max(20.0, (hx - p.left) * 0.72))
    hpen = Pen(p.outline, hook_sw, hook_bh, m.roundness, metrics=m)
    hook_top = ch + max(150.0, hook_bh * 0.85)
    hpen.stroke(
        (hx, ch - top_h * 0.5),
        ((hx, hook_top), (p.left + hook_sw * 0.4, hook_top + 10.0), (p.left + hook_sw * 0.2, ch + hook_bh * 0.65)),
        weight=1.0,
        cap_start=0.0,
        cap_end=m.roundness,
    )
    d.put("Ꙏꙏ"[i], p)

    base = d.get("Ъ" if cap else "ъ").copy()
    _, _, r_b, _ = base.bounds()
    p = d.letter(cap, 1)
    p.outline = base
    sw_y = min(sw * 0.97, ch * 0.45)
    gap = max(sw_y * 0.34, min(sw_y * 0.92, sw_y * 0.85 * m.wdth_ratios["H" if cap else "n"]))
    sx = r_b + gap
    p.stem(sx, bottom=-rond_ov, top=ch + rond_ov, weight=sw_y / p.v)
    p.outline.advance = sx + sw_y + m.ref_lsb(cap)
    d.put("Ꙑꙑ"[i], p)

    if not cap:
        for ch_name, is_yat in (("ᲆ", False), ("ᲇ", True)):
            p = _make_letter(d, False, m.o_adv * 0.90, d.sb(60.0, False), d.sb(74.0, False), ref="o")
            stem_x = min(p.right - sw * 2.0, p.left + max(p.width * 0.26, sw * 1.15))
            top_y = m.cap_h * 1.04 if is_yat else m.cap_h
            p.stem(stem_x, bottom=0.0, top=top_y + m.rond_ov_cap, weight=sw / p.v, corner_radii=(spine_r, rond_r, rond_r, 0.0), sharp_corners=(3,))
            _draw_yer_bowl(p, m, stem_x, p.right, ch * 0.70, cap=False, stem_w=sw)
            bar_h = m.o_top * 0.96
            bar_y = (m.cap_h * 0.87) if is_yat else (m.cap_h - bar_h * 0.5)
            p.bar(
                p.left,
                bar_y,
                p.right if is_yat else min(p.right, stem_x + sw * 1.15),
                thickness=bar_h,
                overhang_left=True,
                overhang_right=is_yat,
                radius=bar_h * 0.50 * m.roundness,
            )
            d.put(ch_name, p)


def _draw_extended_curved(d, cap):
    """Draw Ҙ/ҙ, Ҫ/ҫ, Ҏ/ҏ, Ҩ/ҩ, Ӡ/ӡ, Һ, Ԧ/ԧ, Ҽ/ҽ, Ҿ/ҿ, Ԅ/ԅ, Ԇ/ԇ, ԍ, Ԑ/ԑ, Ԗ/ԗ, Ԙ/ԙ."""
    m = d.metrics
    ch = m.cap_h if cap else m.x_h
    sw = m.stem(cap)
    rond_ov = m.rond_ov(cap)
    i = 0 if cap else 1
    w_scale = max(0.45, m.wdth_ratios["H" if cap else "n"])

    _draw_cedilla(d, cap, "Ҫҫ", "С", is_c=True)
    _draw_cedilla(d, cap, "Ҙҙ", "З" if cap else "з", is_c=False)

    base_p = d.get("Р" if cap else "р").copy()
    bl, _, br, bh = base_p.bounds()
    p = d.letter(cap, 1)
    p.outline = base_p
    tx = bl + (br - bl) * 0.82
    p.diagonal(
        tx - sw * 0.25 - 30.0 * w_scale,
        bh * (0.44 if cap else 0.22),
        tx + 125.0 * w_scale,
        bh * (0.12 if cap else -0.09),
        weight=0.68,
    )
    d.put("Ҏҏ"[i], p)

    # Ҩ / ҩ (Abkhaz Ha) — width-clamped stroke weights avoid condensed wdth=25 self-intersections
    adv_ha = m.O_adv * 0.88 if cap else m.o_adv * 0.99
    p = _make_letter(d, cap, adv_ha, d.sb(78.0, cap), d.sb(56.0, cap), ref="O" if cap else "o")
    l, r = p.left, p.right
    ov = (m.cap_ov if cap else m.low_ov) * 0.85
    bar_h = min(m.O_top if cap else m.o_top, ch * 0.21, p.width * 0.24)
    ha_sw = min(sw * 0.88, p.width * 0.19)
    x0, x1 = l + ha_sw * 0.50, r - ha_sw * 0.50
    high = ch + ov - bar_h * 0.48
    low = -ov + bar_h * 0.48
    pen = Pen(p.outline, ha_sw, bar_h * 0.92, m.roundness, metrics=m)
    pen.stroke(
        (l + p.width * 0.56, high),
        ((l + p.width * 0.28, high + 26.0), (x0, ch * 0.76), (x0, ch * 0.50)),
        ((x0, ch * 0.20), (l + p.width * 0.22, low), (p.mid, low)),
        ((r - p.width * 0.22, low), (x1, ch * 0.24), (x1, ch * 0.56)),
        ((x1, ch * 0.96), (l + p.width * 0.58, ch * 0.98), (l + p.width * 0.58, ch * 0.54)),
        ((l + p.width * 0.58, ch * 0.26), (r - p.width * 0.16, low), (r, low)),
        weight=1.0,
        cap=m.roundness,
    )
    d.put("Ҩҩ"[i], p)

    # Ӡ / ӡ (Abkhaz Dze)
    p = _make_letter(d, cap, m.B_adv * 0.85 if cap else m.o_adv * 0.78, d.sb(52.0, cap), d.sb(52.0, cap), ref="3")
    bar_h = min(m.E_mid if cap else m.o_top, ch * 0.24)
    p.bar(p.left + p.width * 0.08, ch - bar_h * 0.5, p.right - sw * 0.30, thickness=bar_h, overhang_left=True, radius=bar_h * 0.50 * m.roundness)
    d_pen = Pen(p.outline, min(sw * 0.88, p.width * 0.28), bar_h * 0.92, m.roundness, metrics=m)
    d_pen.stroke(
        (p.right - sw * 0.35, ch - bar_h * 0.50),
        (p.mid - sw * 0.28, ch * 0.53),
        ((p.right, ch * 0.53), (p.right + sw * 0.05, -145.0), (p.left + p.width * 0.10, bar_h * 0.90)),
        weight=1.0,
        cap_start=0.0,
        cap_end=m.roundness * 0.85,
    )
    d.put("Ӡӡ"[i], p)

    if cap:
        p = _make_letter(d, True, m.H_adv * 0.90, m.H_lsb, m.H_lsb * 0.75, ref="H")
        p.stem(p.left, bottom=-rond_ov, top=ch + rond_ov, weight=sw / p.v)
        p.curved_arch(
            p.left + sw,
            0.0,
            p.right,
            ch * 0.68,
            leg_w=sw * 0.96,
            top_bar=m.H_bar * 0.95,
            arch_ov=m.cap_ov * 0.60,
            bottom_y=-rond_ov,
            inktrap=True,
        )
        d.put("Һ", p)

    base_sh = d.get("Һ" if cap else "һ").copy()
    _, _, r_sh, _ = base_sh.bounds()
    p = d.letter(cap, 1)
    p.outline = base_sh
    _draw_descender_peg(p, m, r_sh - sw * 0.42, cap, depth=310.0 if cap else 255.0)
    p.outline.advance += sw * 0.12
    d.put("Ԧԧ"[i], p)

    if cap:
        # Rotate native cap-height uni018F (Ə) by 180° for a true capital Google Sans Flex e-form.
        e_raw = d.native("uni018F", upright=True)
        el0, eb0, er0, et0 = e_raw.bounds()
        e_scaled = e_raw.transform(sx=-1.0, sy=-1.0, dx=el0 + er0, dy=eb0 + et0)
        e_scaled.advance = e_raw.advance
    else:
        e_scaled = d.native("e", upright=True)
    el, _, er, _ = e_scaled.bounds()
    w_e = m.wdth_ratios["O" if cap else "o"]
    hook_reach = max(sw * 0.88, 195.0 * w_e)
    shift_x = max(120.0 * w_e, hook_reach + d.sb(46.0, cap) - el)
    p = d.letter(cap, 1)
    p.outline = e_scaled.transform(dx=shift_x)
    p.outline.advance = e_scaled.advance + shift_x
    l_new = el + shift_x
    y_h = ch * 0.48
    o_top_safe = max(m.O_top, 1.0)
    hook_bh = m.E_mid if cap else (m.o_top * (m.E_mid / o_top_safe))
    h_pen = Pen(p.outline, min(sw * 0.80, hook_reach * 0.85), min(hook_bh, ch * 0.21), m.roundness, metrics=m)
    h_pen.stroke(
        (l_new + sw * 0.55, y_h),
        (l_new - 24.0 * w_e, y_h),
        ((l_new - hook_reach * 0.92, y_h), (l_new - hook_reach * 0.98, y_h + ch * 0.12), (l_new - hook_reach * 0.62, y_h + ch * 0.21)),
        weight=1.0,
        cap_start=0.0,
        cap_end=m.roundness,
    )
    cur_l = p.outline.bounds()[0]
    min_lsb = max(36.0, d.sb(42.0, cap))
    if cur_l < min_lsb:
        extra = min_lsb - cur_l
        p.outline = p.outline.transform(dx=extra)
        p.outline.advance += extra
    d.put("Ҽҽ"[i], p)

    p_desc = d.letter(cap, 1)
    p_desc.outline = p.outline.copy()
    dl, _, dr, _ = p_desc.outline.bounds()
    _draw_descender_peg(p_desc, m, dl + (dr - dl) * 0.58 - sw * 0.20, cap, depth=300.0 if cap else 250.0)
    d.put("Ҿҿ"[i], p_desc)

    z_base = d.get("З" if cap else "з").copy()
    _, _, zr, _ = z_base.bounds()
    p_zh = d.letter(cap, 1)
    p_zh.outline = z_base.copy()
    end_x = _draw_curved_tail_hook(p_zh, m, zr - sw * 0.44, (m.H_bar if cap else m.o_top) * 0.35, cap, side=1)
    p_zh.outline.advance = max(p_zh.outline.advance, end_x + sw * 0.45 + d.sb(52.0, cap))
    d.put("Ԅԅ"[i], p_zh)

    p_zd = d.letter(cap, 1)
    p_zd.outline = z_base.copy()
    _draw_descender_peg(p_zd, m, zr - sw * 0.40, cap, depth=310.0 if cap else 250.0)
    p_zd.outline.advance += sw * 0.12
    d.put("Ԇԇ"[i], p_zd)

    p_rev = _make_letter(d, cap, (m.O_adv * 0.72 if cap else m.o_adv * 0.79), d.sb(68.0 if cap else 58.0, cap), d.sb(72.0 if cap else 62.0, cap), ref="3")
    _draw_ze(p_rev, m, cap=cap, mirror=True)
    d.put("Ԑԑ"[i], p_rev)

    if not cap:
        # Komi Sje ԍ: derive true x-height G from native uni0259 (zero sy/sx contrast distortion).
        sch = d.native("uni0259", upright=True)
        pts = list(sch.contours[0])
        inner_x = pts[10][0]
        bar_top_y = pts[7][1]
        bot_in_y = pts[14][1]
        pts[8] = (inner_x, pts[8][1], pts[8][2])
        pts[9] = (inner_x, pts[9][1], pts[9][2])
        g_out = _mirror(Outline(sch.advance, [pts]))
        gl, _, gr, _ = g_out.bounds()
        right_in_x = g_out.advance - inner_x
        bar_right = max(right_in_x + 4.0, g_out.advance - pts[7][0])
        mid_x = (gl + gr) * 0.49
        o_top_safe = max(m.O_top, 1.0)
        raw_bar = m.o_top * (m.E_mid / o_top_safe)
        bar_h = min(raw_bar, max(16.0, (bar_top_y - bot_in_y) * 0.64))
        bar_r = bar_h * 0.50 * m.roundness
        p_g = d.letter(False, 1)
        p_g.outline = g_out
        p_g.bar(
            mid_x,
            bar_top_y - bar_h * 0.5,
            bar_right,
            thickness=bar_h,
            overhang_left=False,
            overhang_right=False,
            corner_radii=(bar_r, bar_r, 0.0, 0.0),
            sharp_corners=(2, 3),
        )
        d.put("ԍ", p_g)

    base_r = d.get("Р" if cap else "р").copy()
    _, _, br_r, _ = base_r.bounds()
    k_base = d.get("К" if cap else "к").copy()
    kl, _, _, _ = k_base.bounds()
    p_rk = d.letter(cap, 1)
    p_rk.outline = base_r
    sx_rk = 0.90
    kx_off = br_r - kl * sx_rk - sw * 0.92
    _add_shape(p_rk, k_base, x=kx_off, sx=sx_rk)
    p_rk.outline.advance = kx_off + k_base.advance * sx_rk
    d.put("Ԗԗ"[i], p_rk)

    base_ya = d.get("Я" if cap else "я").copy()
    _, _, yr_r, _ = base_ya.bounds()
    e_comp = d.get("Е" if cap else "е").copy()
    ecl, _, _, _ = e_comp.bounds()
    p_yae = d.letter(cap, 1)
    p_yae.outline = base_ya
    sx_yae = 0.88
    ex_off = yr_r - ecl * sx_yae - sw * 0.42
    _add_shape(p_yae, e_comp, x=ex_off, sx=sx_yae)
    p_yae.outline.advance = ex_off + e_comp.advance * sx_yae
    d.put("Ԙԙ"[i], p_yae)


def _draw_o_and_omega_historical(d, cap):
    """Draw Ѥ/ѥ, Ꙗ/ꙗ, Ꙓ/ꙓ, Ѯ/ѯ, Ѱ/ѱ, Ѳ/ѳ, Ꙋ/ꙋ, Ѹ/ѹ, Ѻ/ѻ, Ѡ/ѡ, Ꙍ/ꙍ, Ѽ/ѽ, Ѿ/ѿ, Ҁ/ҁ, Ꙁ..ꙇ, Ꙉ/ꙉ, Ꙕ..ꙥ, Ꙩ..ꚛ, Ꚁ..ꚗ."""
    m = d.metrics
    ch = m.cap_h if cap else m.x_h
    sw = m.stem(cap)
    rond_ov = m.rond_ov(cap)
    i = 0 if cap else 1
    w_scale = max(0.45, m.wdth_ratios["H" if cap else "n"])
    o_up = d.native("O" if cap else "o", upright=True)
    l_o, _, r_o, _ = o_up.bounds()
    il, low_c, ir, high_c = _oval_counter(o_up)
    o_top_safe = max(m.O_top, 1.0)
    low_mid = m.o_top * (m.E_mid / o_top_safe)

    for chars, base_ch, sx in (("Ѥѥ", "Єє", 0.91), ("Ꙗꙗ", "Аа", 0.94), ("Ꙓꙓ", "Ѣѣ", 0.90)):
        p = d.letter(cap, 1)
        lsb = m.ref_lsb(cap)
        p.stem(lsb, bottom=-rond_ov, top=ch + rond_ov, weight=sw / p.v)
        body = d.get(base_ch[i]).copy()
        bl, _, br, _ = body.bounds()
        gap = max(sw * 0.45, min(250.0 if cap else 185.0, (240.0 if cap else 180.0) * w_scale))
        x_pos = lsb + sw + gap - bl * sx
        _add_shape(p, body, x=x_pos, sx=sx)
        if chars == "Ꙓꙓ":
            top_h = m.H_bar if cap else m.o_top * 0.96
            p.bar(lsb + sw * 0.45, ch - top_h * 0.52, x_pos + (bl + sw * 0.65) * sx, thickness=top_h, sharp_corners=(0, 1, 2, 3))
        else:
            mid_h = m.E_mid if cap else low_mid
            end_x = x_pos + (bl + (br - bl) * 0.34) * sx if (chars == "Ꙗꙗ" and cap) else x_pos + (bl + sw * 0.55) * sx
            p.bar(lsb + sw * 0.45, ch * 0.51, end_x, thickness=mid_h, sharp_corners=(0, 1, 2, 3))
        p.outline.advance = x_pos + body.advance * sx
        d.put(chars[i], p)

    p = _make_letter(d, cap, m.O_adv * 0.72 if cap else m.o_adv * 0.78, d.sb(72.0, cap), d.sb(72.0, cap), ref="3")
    _draw_ze(p, m, cap=cap, mirror=False)
    l, c, r = p.left, p.mid, p.right
    top_rise = min(210.0 if cap else 175.0, ch * 0.16)
    d_pen = Pen(p.outline, min(sw * 0.74, p.width * 0.30), min((m.H_bar if cap else m.o_top) * 0.76, ch * 0.19), m.roundness, metrics=m)
    d_pen.stroke((c - p.width * 0.18, ch + top_rise), (c + 30.0 * w_scale, ch - (m.H_bar if cap else m.o_top) * 0.10), weight=1.0)
    d_pen.stroke((c + p.width * 0.15, ch + top_rise), (c - 40.0 * w_scale, ch - (m.H_bar if cap else m.o_top) * 0.14), weight=1.0)
    tail_low = max(-420.0, -340.0 if cap else -290.0)
    d_pen.stroke(
        (c, 20.0),
        ((l - 120.0 * w_scale, 40.0), (l - 45.0 * w_scale, tail_low), (r - 110.0 * w_scale, tail_low * 0.82)),
        weight=1.0,
        cap_start=0.0,
        cap_end=m.roundness,
    )
    cur_l = p.outline.bounds()[0]
    if cur_l < 36.0:
        shift = 36.0 - cur_l
        p.outline = p.outline.transform(dx=shift)
        p.outline.advance += shift
    d.put("Ѯѯ"[i], p)

    p = _make_letter(d, cap, m.O_adv * 0.96 if cap else m.o_adv * 1.05, d.sb(56.0, cap), d.sb(52.0, cap), ref="O" if cap else "o")
    p.stem(p.mid - sw * 0.5, bottom=-rond_ov if cap else max(-420.0, m.desc_y * 0.94) - rond_ov, top=ch + rond_ov, weight=sw / p.v)
    cup_y = ch * (0.20 if cap else 0.16) + (m.H_bar if cap else m.o_top) * 0.42
    x0, x1 = p.left + sw * 0.48, p.right - sw * 0.48
    up_tip = ch + rond_ov * 0.6
    cpen = Pen(p.outline, min(sw * 0.88, p.width * 0.28), min((m.H_bar if cap else m.o_top) * 0.90, ch * 0.22), m.roundness, metrics=m)
    cpen.stroke(
        (x0, up_tip),
        (x0, ch * 0.52),
        ((x0, cup_y), (p.mid - p.width * 0.10, cup_y), (p.mid, cup_y)),
        ((p.mid + p.width * 0.10, cup_y), (x1, cup_y), (x1, ch * 0.52)),
        (x1, up_tip),
        weight=1.0,
        cap=m.roundness,
    )
    d.put("Ѱѱ"[i], p)

    # Ѳ / ѳ (Fita) — contrast-true gentle wave without arbitrary weight cap
    mid_c = (low_c + high_c) * 0.5
    p = d.letter(cap, 1)
    p.outline = o_up.copy()
    span = r_o - l_o
    base_wave = m.E_mid * 0.88 if cap else (low_mid * 0.92)
    wave_h = min(base_wave, max(14.0, (high_c - low_c) * 0.34))
    wave_amp = min(wave_h * 0.50, (high_c - low_c) * 0.15)
    wpen = Pen(p.outline, min(sw * 0.78, span * 0.28), wave_h, m.roundness, metrics=m)
    wpen.stroke(
        (max(l_o + 6.0, il - sw * 0.35), mid_c - wave_amp * 0.15),
        ((l_o + span * 0.38, mid_c + wave_amp * 0.85), (l_o + span * 0.62, mid_c - wave_amp * 0.85), (min(r_o - 6.0, ir + sw * 0.35), mid_c + wave_amp * 0.15)),
        weight=1.0,
        cap=0.0,
    )
    d.put("Ѳѳ"[i], p)

    # Ꙋ / ꙋ & ᲈ
    for target in ("Ꙋ", "ꙋ", "ᲈ"):
        if (target == "Ꙋ" and not cap) or (target in ("ꙋ", "ᲈ") and cap):
            continue
        is_cap_target = (target == "Ꙋ")
        adv_u = m.Y_adv * 0.95 if is_cap_target else m.o_adv * 0.76
        p = _make_letter(d, is_cap_target, adv_u, d.sb(42.0, is_cap_target), d.sb(42.0, is_cap_target), ref="Y")
        l, r, c, h = p.left, p.right, p.mid, p.top
        sw_u = min(sw * 0.84, p.width * 0.25)
        bar_u = min(m.O_top if is_cap_target else m.o_top, h * 0.16)
        if is_cap_target:
            p.squircle(l, -m.cap_ov * 0.75, r, h * 0.56, wall_side=sw_u, wall_top=bar_u, wall_bot=bar_u, cap=True)
            arm_r = sw_u * 0.46 * m.roundness
            p.polygon(
                [(l + p.width * 0.08, h + rond_ov), (l + p.width * 0.08 + sw_u, h + rond_ov), (c + sw_u * 0.25, h * 0.44), (c - sw_u * 0.25, h * 0.44)],
                corner_radii=(arm_r, arm_r, None, None),
                sharp_corners=(2, 3),
            )
            p.polygon(
                [(r - p.width * 0.08 - sw_u, h + rond_ov), (r - p.width * 0.08, h + rond_ov), (c + sw_u * 0.25, h * 0.44), (c - sw_u * 0.25, h * 0.44)],
                corner_radii=(arm_r, arm_r, None, None),
                sharp_corners=(2, 3),
            )
        else:
            loop_bot = max(-432.0, m.desc_y * 0.96)
            p.squircle(
                c - p.width * 0.29,
                loop_bot,
                c + p.width * 0.29,
                h * 0.40,
                wall_side=min(sw_u * 0.76, p.width * 0.17),
                wall_top=min(bar_u * 0.80, h * 0.13),
                wall_bot=min(bar_u * 0.80, h * 0.13),
                cap=False,
            )
            arm_r = sw_u * 0.44 * m.roundness
            p.polygon(
                [(l, h + rond_ov), (l + sw_u * 1.05, h + rond_ov), (c + sw_u * 0.25, h * 0.22), (c - sw_u * 0.45, 0.0), (c - sw_u * 0.65, 0.0)],
                corner_radii=(arm_r, arm_r, None, None, None),
                sharp_corners=(2, 3, 4),
            )
            p.polygon(
                [(r - sw_u * 1.02, h + rond_ov), (r, h + rond_ov), (c + sw_u * 0.45, 0.0), (c - sw_u * 0.18, 0.0), (c - sw_u * 0.20, h * 0.22)],
                corner_radii=(arm_r, arm_r, None, None, None),
                sharp_corners=(2, 3, 4),
            )
        d.put(target, p)

    # Ѹ / ѹ (Uk digraph) — true-contrast squircle O + cap У (or lower у), zero sy distortion
    ov_uk = m.cap_ov if cap else m.low_ov
    wall_s_uk = m.O_side if cap else m.o_side
    wall_t_uk = m.O_top if cap else m.o_top
    native_ow = r_o - l_o
    uk_ow = max(native_ow * 0.86, 2.0 * wall_s_uk + max(36.0, native_ow * 0.16))
    lsb_uk = m.O_lsb if cap else m.o_lsb
    p = d.letter(cap, 1)
    p.squircle(lsb_uk, -ov_uk, lsb_uk + uk_ow, ch + ov_uk, wall_side=wall_s_uk, wall_top=wall_t_uk, wall_bot=wall_t_uk, cap=cap)
    u_uk = d.get("У" if cap else "у").copy()
    sx_uk = 0.94
    x_uk = lsb_uk + uk_ow + (m.O_lsb if cap else m.o_lsb) * 0.35 - (42.0 if cap else 28.0) * w_scale
    _add_shape(p, u_uk, x=x_uk, y=0.0, sx=sx_uk, sy=1.0)
    p.outline.advance = x_uk + u_uk.advance * sx_uk
    d.put("Ѹѹ"[i], p)

    p = _make_letter(d, cap, (m.O_adv * 0.88 if cap else m.o_adv * 0.92), d.sb(72.0, cap), d.sb(72.0, cap), ref="O" if cap else "o")
    ov = m.cap_ov if cap else m.low_ov
    p.squircle(p.left, -ov, p.right, ch + ov, cap=cap)
    dot_d = min(m.H_stem * 1.12, p.width * 0.28)
    p.dot(p.mid, ch + 8.0, diameter=dot_d)
    p.dot(p.mid, -8.0, diameter=dot_d)
    d.put("Ѻѻ"[i], p)

    # Ѡ/ѡ, Ꙍ/ꙍ, Ѽ/ѽ, Ѿ/ѿ (Omegas) — healthy stroke weight across all weights & widths
    for chars, broad in (("Ѡѡ", False), ("Ꙍꙍ", True), ("Ѽѽ", True), ("Ѿѿ", False)):
        adv_w = (m.M_adv * 1.12 if broad else m.M_adv * 1.06) if cap else (m.m_adv * 0.98 if broad else m.m_adv * 0.94)
        p = _make_letter(d, cap, adv_w, d.sb(48.0, cap), d.sb(48.0, cap), ref="M" if cap else "m")
        l, c, r, h = p.left, p.mid, p.right, p.top
        sw_w = min(sw * 0.86, p.width * 0.185)
        bh_w = min((m.O_top if cap else m.o_top) * 0.96, h * 0.21)
        x0 = l + sw_w * 0.5
        bot_y = -m.low_ov * 0.35 + bh_w * 0.52
        half_pen = Pen(Outline(0), sw_w, bh_w * 0.92, m.roundness, metrics=m)
        if broad:
            open_l = max(l + sw_w * 1.65, c - p.width * 0.22)
            half_pen.stroke(
                (open_l, h - bh_w * 0.55),
                ((open_l - (open_l - x0) * 0.48, h + 2.0), (x0, h * 0.72), (x0, h * 0.44)),
                ((x0, h * 0.14), (l + p.width * 0.24, bot_y - 4.0), (c, bot_y)),
                weight=1.0,
                cap_start=m.roundness,
                cap_end=0.0,
            )
        else:
            half_pen.stroke(
                (x0, h - m.roundness * bh_w * 0.45),
                ((x0, h * 0.62), (x0, h * 0.24), (l + p.width * 0.27, bot_y)),
                ((c - p.width * 0.11, h * 0.18), (c, h * 0.46), (c, h * 0.74)),
                weight=0.96,
                cap=m.roundness,
            )
        p.outline.add(half_pen.outline)
        p.outline.add(half_pen.outline.transform(sx=-1.0, dx=2.0 * c))
        if chars == "Ѽѽ":
            base_y = h + max(95.0, bh_w * 0.44)
            m_pen = Pen(p.outline, sw_w * 0.62, bh_w * 0.58, m.roundness, metrics=m)
            m_pen.stroke(
                (c - 260.0 * w_scale, base_y + 115.0),
                ((c - 110.0 * w_scale, base_y + 330.0), (c + 50.0 * w_scale, base_y + 110.0), (c + 270.0 * w_scale, base_y + 275.0)),
                weight=1.0,
            )
            m_pen.stroke(
                (c + 15.0 * w_scale, base_y + 185.0),
                ((c + 165.0 * w_scale, base_y + 100.0), (c + 160.0 * w_scale, base_y + 35.0), (c + 25.0 * w_scale, base_y)),
                weight=0.86,
            )
        elif chars == "Ѿѿ":
            hat_h = m.H_bar if cap else m.o_top * 0.94
            hat_y = h + max(116.0, hat_h * 0.50 + 55.0)
            p.bar(c - 380.0 * w_scale, hat_y, c + 380.0 * w_scale, thickness=hat_h, overhang_left=True, overhang_right=True, radius=hat_h * 0.50 * m.roundness)
            th = min(sw_w * 0.92, p.width * 0.18)
            p.box(c - th * 0.5, h * 0.58, c + th * 0.5, hat_y, sharp_corners=(0, 1, 2, 3))
        d.put(chars[i], p)

    p = _make_letter(d, cap, m.O_adv * 0.78 if cap else m.o_adv * 0.80, d.sb(74.0, cap), d.sb(68.0, cap), ref="C" if cap else "c")
    l, r, h = p.left, p.right, p.top
    bar_k = min(m.O_top if cap else m.o_top, h * 0.22)
    sw_k = min(sw * 0.88, p.width * 0.24, h * 0.24)
    x_k = l + sw_k * 0.50
    y_k = h * 0.09 + bar_k * 0.25
    kpen = Pen(p.outline, sw_k, bar_k * 0.92, m.roundness, metrics=m)
    kpen.stroke(
        (r - 36.0 * w_scale, h * 0.85),
        ((p.mid, h * 1.10), (x_k, h * 0.82), (x_k, h * 0.50)),
        ((x_k, h * 0.20), (l + p.width * 0.24, y_k), (r - p.width * 0.32, y_k)),
        weight=1.0,
        cap=m.roundness,
    )
    tail_bot = max(-380.0, -340.0 if cap else -280.0) - rond_ov
    p.stem(r - p.width * 0.34 - sw * 0.52, bottom=tail_bot, top=y_k + bar_k * 0.44, weight=0.96)
    d.put("Ҁҁ"[i], p)

    for chars, mid_bar in (("Ꙁꙁ", False), ("Ꙃꙃ", True)):
        p = _make_letter(d, cap, m.B_adv * 0.86 if cap else m.o_adv * 0.74, d.sb(50.0, cap), d.sb(52.0, cap), ref="Z" if cap else "z")
        l, r, h = p.left, p.right, p.top
        top_h = m.H_bar if cap else m.o_top
        p.bar(l + 18.0 * w_scale, h - top_h * 0.5, r, thickness=top_h, overhang_left=True, overhang_right=True, radius=top_h * 0.50 * m.roundness)
        diag_r = sw * 0.30 * m.roundness
        p.polygon([(l, 0.36 * top_h), (l + sw * 1.04, 0.40 * top_h), (r, h - 0.36 * top_h), (r - sw * 1.08, h - 0.40 * top_h)], radius=diag_r)
        zpen = Pen(p.outline, min(sw * 0.82, p.width * 0.34), min(top_h * 0.84, ch * 0.22), m.roundness, metrics=m)
        tail_low = max(-380.0, -350.0 if cap else -290.0)
        zpen.stroke(
            (l + sw * 0.50, top_h * 0.32),
            (r - p.width * 0.35, top_h * 0.32),
            ((r + 125.0 * w_scale, top_h * 0.32), (r + 55.0 * w_scale, tail_low), (r - p.width * 0.33, tail_low * 0.75)),
            ((r - p.width * 0.58, tail_low * 0.58), (l + p.width * 0.32, tail_low * 0.42), (l + 65.0 * w_scale, tail_low * 0.70)),
            weight=1.0,
            cap_start=0.0,
            cap_end=m.roundness,
        )
        if mid_bar:
            mid_h = m.E_mid if cap else low_mid
            p.bar(p.mid - p.width * 0.34, h * 0.54, p.mid + p.width * 0.34, thickness=mid_h, overhang_left=True, overhang_right=True, radius=mid_h * 0.50 * m.roundness)
        max_x = p.outline.bounds()[2]
        p.outline.advance = max(p.outline.advance, max_x + max(40.0, d.sb(50.0, cap)))
        d.put(chars[i], p)

    d.put("Ꙅꙅ"[i], _mirror(d.native("S" if cap else "s", upright=True)))

    # Ꙇ / ꙇ (Iota) — clean J-hook proportions so heavy weight never pinches inner curve
    p = _make_letter(d, cap, m.H_adv * 0.42 if cap else m.n_adv * 0.44, d.sb(68.0, cap), d.sb(68.0, cap), ref="J")
    sw_j = min(sw * 0.88, p.width * 0.44)
    bar_j = min(m.H_bar if cap else m.o_top, p.width * 0.40)
    xj = p.left + sw_j * 0.50
    ipen = Pen(p.outline, sw_j, bar_j, m.roundness, metrics=m)
    ipen.stroke(
        (xj, ch + rond_ov),
        (xj, bar_j * 0.95),
        ((xj, -bar_j * 0.25), (p.right - sw_j * 0.15, -bar_j * 0.25), (p.right - sw_j * 0.22, bar_j * 1.25)),
        weight=1.0,
        cap=m.roundness,
    )
    d.put("Ꙇꙇ"[i], p)

    p = _make_letter(d, cap, m.H_adv * 0.84 if cap else m.n_adv * 0.86, d.sb(72.0, cap), d.sb(72.0, cap), ref="H" if cap else "n")
    x0, x1 = p.left + sw * 0.50, p.right - sw * 0.50
    bar_dj = m.H_bar if cap else m.o_top
    dpen = Pen(p.outline, min(sw * 0.90, p.width * 0.30), bar_dj * 0.95, m.roundness, metrics=m)
    dpen.stroke((x0, -rond_ov), (x0, ch * 0.25), ((x0, ch * 0.68), (x1, ch * 0.68), (x1, ch * 0.25)), (x1, -rond_ov), weight=1.0, cap=m.roundness)
    p.stem(p.mid - sw * 0.45, bottom=ch * 0.52, top=ch + rond_ov, weight=0.90)
    top_dj = m.H_bar if cap else m.o_top * 0.96
    bar_cy = min(ch - top_dj * 0.52, ch * 0.785)
    p.bar(p.mid - p.width * 0.34, bar_cy, p.mid + p.width * 0.34, thickness=top_dj, overhang_left=True, overhang_right=True, radius=top_dj * 0.50 * m.roundness)
    d.put("Ꙉꙉ"[i], p)

    d.put("Ꙕꙕ"[i], _mirror(d.get("Юю"[i])))
    d.put("Ꙡꙡ"[i], _mirror(d.get("Цц"[i])))
    for chars, base_ch in (("Ꙣꙣ", "Дд"), ("Ꙥꙥ", "Лл")):
        base = d.get(base_ch[i]).copy()
        _, _, br_b, _ = base.bounds()
        p = d.letter(cap, 1)
        p.outline = base
        ext = (280.0 if cap else 225.0) * w_scale
        top_h = m.H_bar if cap else m.o_top
        p.bar(br_b - sw * 0.55, ch - top_h * 0.5, br_b + ext, thickness=top_h, overhang_right=True, radius=top_h * 0.50 * m.roundness)
        p.outline.advance += ext
        d.put(chars[i], p)

    for chars, eyes in (("Ꙩꙩ", 1), ("Ꙫꙫ", 2), ("Ꚛꚛ", 0)):
        p = d.letter(cap, 1)
        if eyes:
            p.outline = o_up.copy()
        else:
            p.outline = Outline(o_up.advance)
            p.squircle(
                l_o,
                -(m.cap_ov if cap else m.low_ov),
                r_o,
                ch + (m.cap_ov if cap else m.low_ov),
                wall_side=min(sw, (r_o - l_o) * 0.255),
                wall_top=min(m.O_top if cap else m.o_top, ch * 0.242),
                wall_bot=min(m.O_top if cap else m.o_top, ch * 0.242),
                cap=cap,
            )
        x0, y0, x1, y1 = _oval_counter(p.outline)
        cx, cy = (x0 + x1) * 0.5, (y0 + y1) * 0.5
        cw, ch_in = x1 - x0, y1 - y0
        if eyes:
            diam = min((m.H_stem if cap else m.n_stem) * 0.89 + 52.0, cw * (0.45 if eyes == 1 else 0.28), ch_in * 0.52)
            for eye in range(eyes):
                p.dot(cx + (eye - (eyes - 1) * 0.5) * 0.46 * cw, cy, diameter=diam)
        else:
            cross_w = min(sw * 0.90, cw * 0.34)
            cross_h = min(m.E_mid if cap else low_mid, ch_in * 0.36)
            p.bar(l_o + sw * 0.46, cy, r_o - sw * 0.46, thickness=cross_h, sharp_corners=(0, 1, 2, 3))
            p.box(cx - cross_w * 0.5, (-m.cap_ov + y0) * 0.5, cx + cross_w * 0.5, (ch + m.cap_ov + y1) * 0.5, sharp_corners=(0, 1, 2, 3))
        d.put(chars[i], p)

    for chars, eye in (("Ꙭꙭ", True), ("Ꚙꚙ", False)):
        # True-contrast squircle twin rings (eliminates sx=0.78 vertical thinning).
        ov_d = m.cap_ov if cap else m.low_ov
        lsb_d = m.O_lsb if cap else m.o_lsb
        ring_w = max((r_o - l_o) * 0.80, (m.O_side if cap else m.o_side) * 2.15 + 32.0)
        wall_s = min(m.O_side if cap else m.o_side, ring_w * 0.34)
        wall_t = min(m.O_top if cap else m.o_top, ch * 0.26)
        dx_join = ring_w - wall_s * 0.72
        p = d.letter(cap, 1)
        p.squircle(lsb_d, -ov_d, lsb_d + ring_w, ch + ov_d, wall_side=wall_s, wall_top=wall_t, wall_bot=wall_t, cap=cap)
        p.squircle(lsb_d + dx_join, -ov_d, lsb_d + dx_join + ring_w, ch + ov_d, wall_side=wall_s, wall_top=wall_t, wall_bot=wall_t, cap=cap)
        if eye:
            inner_w = max(20.0, ring_w - 2.0 * wall_s)
            inner_h = max(20.0, ch + 2.0 * ov_d - 2.0 * wall_t)
            dot_d = min((m.H_stem if cap else m.n_stem) * 0.72 + 32.0, inner_w * 0.42, inner_h * 0.38)
            for cx_eye in (lsb_d + ring_w * 0.5, lsb_d + dx_join + ring_w * 0.5):
                p.dot(cx_eye, ch * 0.5, diameter=dot_d)
        p.outline.advance = lsb_d + dx_join + ring_w + lsb_d
        d.put(chars[i], p)

    p = _make_letter(d, cap, m.H_adv * 0.90 if cap else m.n_adv * 0.92, d.sb(68.0, cap), d.sb(78.0, cap), ref="H" if cap else "n")
    slab = min(m.H_bar if cap else m.o_top, ch * 0.20)
    st_dwe = p.mid - p.width * 0.18
    dwe_pen = Pen(p.outline, min(sw * 0.84, p.width * 0.28), slab, m.roundness, metrics=m)
    dwe_pen.stroke(
        (p.left + sw * 0.62, slab * 0.48),
        ((st_dwe, 0.49 * ch), (st_dwe + sw * 0.52, 0.76 * ch), (st_dwe + sw * 0.52, ch + min(160.0, ch * 0.12) + rond_ov)),
        weight=1.0,
        cap_start=0.0,
        cap_end=m.roundness,
    )
    p.stem(p.right - sw, bottom=0.0, top=ch * 0.77, weight=sw / p.v, sharp_corners=(0, 3))
    p.bar(st_dwe + 0.40 * sw, ch * 0.77 - 0.50 * slab, p.right - 0.30 * sw, thickness=slab, sharp_corners=(0, 1, 2, 3))
    p.bar(p.left, slab * 0.5, p.right, thickness=slab, overhang_left=True, overhang_right=True, radius=slab * 0.48 * m.roundness)
    _draw_descender_peg(p, m, p.left + sw * 0.43, cap, depth=300.0 if cap else 235.0)
    _draw_descender_peg(p, m, p.right - sw * 0.41, cap, depth=300.0 if cap else 235.0)
    d.put("Ꚁꚁ"[i], p)

    s_up = d.native("S" if cap else "s", upright=True)
    out_dzwe = s_up.transform(sx=0.92, sy=1.06, dy=-175.0 if cap else -155.0)
    dl_dz = max(0.0, d.sb(42.0, cap) - out_dzwe.bounds()[0])
    out_dzwe = out_dzwe.transform(dx=dl_dz)
    out_dzwe.advance = max(out_dzwe.bounds()[2] + d.sb(42.0, cap), out_dzwe.advance + dl_dz)
    d.put("Ꚃꚃ"[i], out_dzwe)

    z_zh = d.get("З" if cap else "з").transform(sx=0.90)
    ka_zh = d.get("К" if cap else "к")
    kl, _, _, _ = ka_zh.bounds()
    p = d.letter(cap, 1)
    p.outline = z_zh
    x_ka = z_zh.bounds()[2] - kl * 0.92 - min(0.67 * sw, 118.0)
    _add_shape(p, ka_zh, x=x_ka, sx=0.92)
    p.bar(x_ka - 0.65 * sw, ch * 0.505, x_ka + sw * 1.20, thickness=min(m.E_mid if cap else low_mid, ch * 0.20), sharp_corners=(0, 1, 2, 3))
    p.outline.advance = x_ka + ka_zh.advance * 0.92
    d.put("Ꚅꚅ"[i], p)

    d_base = d.get("Д" if cap else "д").copy()
    dr_d = d_base.bounds()[2]
    p = d.letter(cap, 1)
    p.outline = d_base
    pz = _make_letter(d, cap, 742.0 * w_scale, 32.0 * w_scale, 54.0 * w_scale, ref="3")
    _draw_ze(pz, m, cap=cap, mirror=False)
    sy_z = 0.46 if cap else 0.44
    dy_z = -410.0 if cap else -340.0
    _add_shape(p, pz.outline, x=dr_d - min(0.69 * sw, 150.0), y=dy_z, sx=0.52, sy=sy_z)
    p.outline.advance += pz.outline.advance * 0.38
    d.put("Ꚉꚉ"[i], p)

    p = _make_letter(d, cap, m.T_adv * 0.95 if cap else m.n_adv * 0.92, d.sb(55.0, cap), d.sb(60.0, cap), ref="T")
    top_h = m.H_bar if cap else m.o_top * 0.96
    x_tm = p.left + p.width * 0.35
    p.bar(p.left, ch - top_h * 0.5, p.right - p.width * 0.11, thickness=top_h, overhang_left=True, overhang_right=True, radius=top_h * 0.50 * m.roundness)
    p.stem(x_tm, bottom=ch * 0.16, top=ch - top_h * 0.4, weight=sw / p.v)
    t_pen = Pen(p.outline, min(sw * 0.86, p.width * 0.34), min(top_h * 0.88, ch * 0.22), m.roundness, metrics=m)
    ctrl_lo = max(-310.0, -top_h * 0.70)
    t_pen.stroke(
        (x_tm + sw * 0.52, ch * 0.61),
        ((p.right - sw * 0.22, ch * 0.58), (p.right + sw * 0.12, ctrl_lo * 0.65), (p.right - p.width * 0.32, ctrl_lo * 0.82)),
        ((x_tm + 0.34 * sw, ctrl_lo), (x_tm - sw * 0.19, ctrl_lo * 0.66), (x_tm - sw * 0.25, -top_h * 0.25)),
        weight=1.0,
        cap_start=0.0,
        cap_end=m.roundness,
    )
    d.put("Ꚋꚋ"[i], p)

    for chars, split in (("Ꚍꚍ", False), ("Ꚑꚑ", True)):
        p = _make_letter(d, cap, m.T_adv * 0.90 if cap else m.n_adv * 0.88, d.sb(50.0, cap), d.sb(44.0, cap), ref="T")
        top_h = m.H_bar if cap else m.o_top * 0.96
        x_t = p.mid - p.width * 0.10
        p.bar(p.left, ch - top_h * 0.5, p.right, thickness=top_h, overhang_left=True, overhang_right=True, radius=top_h * 0.50 * m.roundness)
        tw_sw = min(sw * 0.86, p.width * 0.30)
        tw_bh = min(top_h * 0.86, tw_sw * 0.95, ch * 0.24)
        reach = min(p.right - x_t, max(p.width * 0.46, tw_sw * 1.95))
        y_bot = tw_bh * 0.50
        y_bend = min(ch * 0.50, max(tw_bh * 1.65, reach * 0.64))
        p.stem(x_t - tw_sw * 0.5, bottom=y_bend - 14.0, top=ch - top_h * 0.45, weight=tw_sw / p.v, bottom_r=0.0, top_r=0.0)
        tw_pen = Pen(p.outline, tw_sw, tw_bh, m.roundness, metrics=m)
        tw_pen.stroke(
            (x_t, y_bend),
            ((x_t, y_bot), (x_t + reach * 0.58, y_bot), (x_t + reach, y_bot + tw_bh * 0.26)),
            weight=1.0,
            cap_start=0.0,
            cap_end=m.roundness,
        )
        if split:
            sp_sw = min(sw * 0.78, p.width * 0.26)
            sp_bh = min(top_h * 0.78, sp_sw * 0.94, ch * 0.22)
            half_sp = sp_bh * 0.50
            loop_y = max(-430.0 + half_sp, -0.96 * top_h)
            sp_bend = loop_y + max(sp_bh * 1.55, reach * 0.48)
            sp_x = x_t - top_h * 0.08
            sp_top = max(sp_bend + 24.0, ch * 0.26, y_bot + tw_bh * 0.45)
            p.stem(sp_x - sp_sw * 0.5, bottom=sp_bend - 14.0, top=sp_top, weight=sp_sw / p.v, bottom_r=0.0, top_r=0.0)
            sp_pen = Pen(p.outline, sp_sw, sp_bh, m.roundness, metrics=m)
            sp_pen.stroke(
                (sp_x, sp_bend),
                ((sp_x, loop_y), (sp_x + reach * 0.58, loop_y), (sp_x + reach, loop_y + sp_bh * 0.26)),
                weight=1.0,
                cap_start=0.0,
                cap_end=m.roundness,
            )
        d.put(chars[i], p)

    for chars, stems in (("Ꚏꚏ", 2), ("Ꚗꚗ", 3)):
        adv_sh = (m.H_adv * 0.98 if cap else m.n_adv * 0.96) if stems == 2 else (m.M_adv * 1.00 if cap else m.m_adv * 0.92)
        p = _make_letter(d, cap, adv_sh, m.ref_lsb(cap), m.ref_lsb(cap), ref="H" if stems == 2 else "M")
        sw_s = min(sw * (0.97 if stems == 3 else 1.0), p.width / (stems * 1.35))
        bar_s = m.H_bar if cap else m.o_top
        corner_r = sw_s * 0.55 * m.roundness
        for idx in range(stems):
            sx = p.left + idx * (p.width - sw_s) / (stems - 1)
            p.stem(sx, bottom=0.0, top=ch + rond_ov, weight=sw_s / p.v, corner_radii=(corner_r, sw_s * 0.5 * m.roundness, sw_s * 0.5 * m.roundness, corner_r))
        p.bar(p.left + sw_s * 0.45, bar_s * 0.5, p.right - sw_s * 0.45, thickness=bar_s, sharp_corners=(0, 1, 2, 3))
        l, r = p.left, p.right
        x_lp = r - sw_s * 0.47
        lp_sw = min(sw * 0.70, p.width * 0.24)
        lp_bh = min(bar_s * 0.70, ch * 0.17)
        bot_lp = max(-450.0 + lp_bh * 0.5, -390.0 if cap else -350.0)
        mid_lp = max(bot_lp + lp_bh * 1.45, -165.0)
        lp_pen = Pen(p.outline, lp_sw, lp_bh, m.roundness, metrics=m)
        left_x = l + 90.0 * w_scale
        end_x = max(left_x + 40.0, x_lp - 0.22 * (r - l))
        lp_pen.stroke(
            (x_lp, bar_s * 0.48),
            ((x_lp + 210.0 * w_scale, -55.0), (x_lp + 280.0 * w_scale, bot_lp + 20.0), (x_lp + 65.0 * w_scale, bot_lp)),
            (left_x, bot_lp),
            ((left_x - 140.0 * w_scale, bot_lp), (left_x - 140.0 * w_scale, mid_lp), (left_x, mid_lp)),
            (end_x, mid_lp),
            weight=1.0,
            cap_start=0.0,
            cap_end=m.roundness,
        )
        p.outline.advance += 130.0 * w_scale
        d.put(chars[i], p)

    p = _make_letter(d, cap, m.H_adv * 0.92 if cap else m.n_adv * 0.94, d.sb(110.0, cap), d.sb(104.0, cap), ref="H" if cap else "n")
    x0 = p.left + sw * 0.5
    high = ch if cap else m.cap_h
    bar_hw = m.H_bar if cap else m.o_top
    hpen = Pen(p.outline, min(sw * 0.94, p.width * 0.28), min(bar_hw * 0.94, ch * 0.25), m.roundness, metrics=m)
    hpen.stroke(
        (x0, -rond_ov),
        (x0, high * 0.68),
        ((x0, high - 0.29 * bar_hw), (p.mid - 58.0 * w_scale, high + 0.12 * bar_hw), (p.mid + 165.0 * w_scale, high - 0.55 * bar_hw)),
        weight=1.0,
        cap=m.roundness,
    )
    p.curved_arch(p.left + sw, 0.0, p.right, ch, leg_w=sw * 0.96, top_bar=bar_hw, arch_ov=m.cap_ov if cap else m.low_ov, bottom_y=-rond_ov, inktrap=True)
    d.put("Ꚕꚕ"[i], p)


def _draw_lowercase_specials(d):
    """Draw multiocular ꙮ and lowercase-only Old Slavonic variants ᲀ, ᲁ, ᲂ, ᲃ, ᲄ."""
    m = d.metrics
    xh = m.x_h
    sw = m.n_stem

    p = _make_letter(d, False, m.m_adv * 1.25, d.sb(84.0, False), d.sb(84.0, False), ref="m")
    cell = p.width / 4.1
    wall_s = min(sw * 0.46, cell * 0.168)
    wall_t = min(m.o_top * 0.46, xh * 0.081)
    for row, number in enumerate((3, 4, 3)):
        cy = xh * (0.18 + row * 0.482)
        for col in range(number):
            cx = p.mid + (col - (number - 1) * 0.5) * cell
            p.squircle(cx - cell * 0.517, cy - 0.254 * xh, cx + cell * 0.517, cy + 0.254 * xh, wall_side=wall_s, wall_top=wall_t, wall_bot=wall_t, cap=False)
            p.dot(cx, cy, diameter=min(sw * 0.40 + 30.0, cell * 0.28, xh * 0.137))
    d.put("ꙮ", p)

    # ᲂ (Narrow O) — true-contrast squircle avoiding sx=0.71 vertical thinning
    p_no = _make_letter(d, False, m.o_adv * 0.74, m.o_lsb * 0.90, m.o_lsb * 0.90, ref="o")
    p_no.squircle(
        p_no.left,
        -m.low_ov,
        p_no.right,
        xh + m.low_ov,
        wall_side=min(m.o_side, p_no.width * 0.34),
        wall_top=min(m.o_top, xh * 0.28),
        wall_bot=min(m.o_top, xh * 0.28),
        cap=False,
    )
    d.put("ᲂ", p_no)

    # ᲃ (Wide Es) — widen native c counter by +22% without fattening vertical strokes
    c_up = d.native("c", upright=True)
    cl, _, cr, _ = c_up.bounds()
    extra_c = (cr - cl) * 0.22
    c_pts = []
    for idx, (x, y, on) in enumerate(c_up.contours[0]):
        if idx in (2, 3, 4, 5, 24, 25, 26, 27):
            dx = 0.0
        elif idx in (1, 6, 23, 28):
            dx = extra_c * 0.35
        elif idx in (0, 7, 22, 29):
            dx = extra_c * 0.60
        else:
            dx = extra_c
        c_pts.append((x + dx, y, on))
    d.put("ᲃ", Outline(c_up.advance + extra_c, [c_pts]))

    # ᲀ (Rounded Ve) — built cleanly from double_bowl so curves never self-intersect
    p = _make_letter(d, False, m.o_adv * 0.80, d.sb(68.0, False), d.sb(65.0, False), ref="o")
    sw_v = min(sw * 0.88, p.width * 0.25)
    bh_v = min(m.o_top * 0.88, xh * 0.20)
    p.double_bowl(
        p.left,
        0.0,
        p.right - max(8.0, p.width * 0.04),
        p.right,
        xh * 1.08,
        mid_y=xh * 0.56,
        stem_w=sw_v,
        wall_top=sw_v * 0.88,
        wall_bot=sw_v * 0.92,
        top_bar=bh_v,
        mid_bar=bh_v * 0.86,
        bot_bar=bh_v,
        spine_r=sw_v * 0.90 * m.roundness,
    )
    d.put("ᲀ", p)

    p = _make_letter(d, False, m.f_adv * 1.15, d.sb(58.0, False), d.sb(110.0, False), ref="f")
    x_t, h_t = p.right - sw * 0.50, m.cap_h
    top_t = m.o_top * 0.96
    p.stem(x_t - sw * 0.5, bottom=-m.rond_ov_low, top=h_t + m.rond_ov_cap, weight=sw / p.v)
    tpen = Pen(p.outline, min(sw * 0.80, p.width * 0.32), min(top_t * 0.84, xh * 0.24), m.roundness, metrics=m)
    amp = min(145.0, p.width * 0.34)
    tpen.stroke((p.left, h_t - top_t * 0.72), ((p.left + 0.36 * p.width, h_t + amp), (x_t - p.width * 0.30, h_t - amp * 1.15), (x_t, h_t - top_t * 0.5)), weight=1.0, cap_start=m.roundness, cap_end=0.0)
    d.put("ᲄ", p)

    d_low = d.get("д").copy()
    dl, _, dr, _ = d_low.bounds()
    p = d.letter(False, 1)
    p.outline = d_low
    p.stem(dl, bottom=-420.0 - m.rond_ov_low, top=m.o_top * 0.35, weight=0.88)
    p.stem(dr - sw * 0.88, bottom=-420.0 - m.rond_ov_low, top=m.o_top * 0.35, weight=0.88)
    d.put("ᲁ", p)


def draw_bowl_letters(d):
    """Draw all modern, Serbian, extended, and historical bowl/oval Cyrillic glyphs."""
    _draw_be_cap(d)
    _draw_be_lower(d)
    _draw_ve_lower(d)
    _draw_ze_pair(d)

    for cap in (True, False):
        _draw_ef(d, cap)
        _draw_yers(d, cap)
        _draw_round_e_pair(d, cap)
        _draw_yu(d, cap)
        _draw_ya(d, cap)
        _draw_serbian_dje_tshe(d, cap, hook=True)
        _draw_serbian_dje_tshe(d, cap, hook=False)
        _draw_lj_nj(d, cap, "Љљ", "Л" if cap else "л")
        _draw_lj_nj(d, cap, "Њњ", "Н" if cap else "н")
        _draw_schwa(d, cap)
        _draw_komi_and_yer_ext(d, cap)
        _draw_extended_curved(d, cap)
        _draw_o_and_omega_historical(d, cap)

    _draw_lowercase_specials(d)
