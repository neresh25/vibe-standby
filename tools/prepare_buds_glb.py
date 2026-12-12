"""
Turns a downloaded Buds4 Pro .glb (white, Blender export) into the app's assets/buds/buds.glb:
  - splits the two buds (one merged mesh in the download) into "budL" and "budR",
  - recolours everything to the black version (graphite shell and case, silver stems, smoky see-through lid),
  - swaps the lid's glass "transmission" for plain see-through blending (works over our transparent 3D view),
  - drops the printed logo, bakes every transform and rescales so the case is 2.6 units wide, like our own model.

Node names the app animates: "budL", "budR", "case" (with child "caseLid").
Each bud's pivot is its own centre, so it turns in place.

Usage:  python -I tools/prepare_buds_glb.py <download.glb> app/src/main/assets/buds/buds.glb
"""
import json
import struct
import sys

import numpy as np

sys.path.insert(0, __file__.rsplit("\\", 1)[0].rsplit("/", 1)[0])
from buds_model import Glb  # noqa: E402  (same folder)

CASE_WIDTH = 2.6
BUD_TRIANGLES = 12_000

# New materials: (name, RGBA, metallic, roughness, blend, emissive)
NEW_MATS = [
    ("shell", (0.040, 0.042, 0.048, 1.0), 0.0, 0.30, False, None),
    ("silicone", (0.030, 0.031, 0.034, 1.0), 0.0, 0.70, False, None),
    # Brushed gunmetal grey, like the product photo Neresh shared (not bright silver).
    ("stem", (0.24, 0.25, 0.27, 1.0), 1.0, 0.42, False, None),
    ("grille", (0.20, 0.21, 0.23, 1.0), 1.0, 0.55, False, None),
    ("caseBody", (0.055, 0.057, 0.064, 1.0), 0.0, 0.50, False, None),
    ("lid", (0.16, 0.17, 0.20, 0.55), 0.0, 0.05, True, None),
    ("led", (0.14, 0.80, 0.02, 1.0), 0.0, 0.5, False, (0.08, 1.0, 0.02)),
    ("port", (0.30, 0.30, 0.32, 1.0), 0.8, 0.3, False, None),
]
NEW = {m[0]: i for i, m in enumerate(NEW_MATS)}


def load(path):
    b = open(path, "rb").read()
    n = struct.unpack("<I", b[12:16])[0]
    doc = json.loads(b[20:20 + n])
    off = 20 + n
    blen = struct.unpack("<I", b[off:off + 4])[0]
    binc = b[off + 8: off + 8 + blen]
    return doc, binc


def accessor(doc, binc, i):
    a = doc["accessors"][i]
    bv = doc["bufferViews"][a["bufferView"]]
    comps = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4}[a["type"]]
    dt = {5126: np.float32, 5125: np.uint32, 5123: np.uint16, 5121: np.uint8}[a["componentType"]]
    start = bv.get("byteOffset", 0) + a.get("byteOffset", 0)
    stride = bv.get("byteStride", 0)
    item = np.dtype(dt).itemsize * comps
    if stride and stride != item:
        raw = np.frombuffer(binc, dtype=np.uint8, count=stride * a["count"], offset=start).reshape(a["count"], stride)
        arr = raw[:, :item].copy().view(dt).reshape(a["count"], comps)
    else:
        arr = np.frombuffer(binc, dtype=dt, count=a["count"] * comps, offset=start).reshape(a["count"], comps)
    return arr.astype(np.float64 if dt == np.float32 else np.int64)


def trs(nd):
    if "matrix" in nd:
        return np.array(nd["matrix"], dtype=np.float64).reshape(4, 4).T
    t = np.array(nd.get("translation", [0, 0, 0]), dtype=np.float64)
    x, y, z, w = nd.get("rotation", [0, 0, 0, 1])
    r = np.array([
        [1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
        [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
        [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)],
    ])
    s = np.array(nd.get("scale", [1, 1, 1]), dtype=np.float64)
    m = np.eye(4)
    m[:3, :3] = r * s
    m[:3, 3] = t
    return m


def world_matrices(doc):
    out = {}

    def walk(i, parent):
        m = parent @ trs(doc["nodes"][i])
        out[i] = m
        for c in doc["nodes"][i].get("children", []):
            walk(c, m)

    for r in doc["scenes"][doc.get("scene", 0)]["nodes"]:
        walk(r, np.eye(4))
    return out


def prims_of(doc, binc, node_index, m):
    """(material index in the download, positions, normals, triangles) for each primitive, transformed by m."""
    mesh = doc["meshes"][doc["nodes"][node_index]["mesh"]]
    nm = np.linalg.inv(m[:3, :3]).T
    out = []
    for p in mesh["primitives"]:
        pos = accessor(doc, binc, p["attributes"]["POSITION"])
        nor = accessor(doc, binc, p["attributes"]["NORMAL"])
        idx = accessor(doc, binc, p["indices"]).reshape(-1, 3)
        pos = pos @ m[:3, :3].T + m[:3, 3]
        nor = nor @ nm.T
        nor /= np.linalg.norm(nor, axis=1, keepdims=True) + 1e-12
        out.append((p.get("material"), pos, nor, idx))
    return out


def components(n_verts, tris):
    """Label each triangle with its connected island (triangles sharing a vertex index)."""
    parent = np.arange(n_verts)

    def find(a):
        while parent[a] != a:
            parent[a] = parent[parent[a]]
            a = parent[a]
        return a

    for t in tris:
        ra, rb, rc = find(t[0]), find(t[1]), find(t[2])
        parent[rb] = ra
        parent[find(rc)] = ra
    return np.array([find(t[0]) for t in tris])


def split_two(prims):
    """Splits primitives into two buds: islands grouped by which side of the widest axis their centre falls on."""
    islands = []  # (prim index, triangle mask, centre, size)
    for pi, (_, pos, _, idx) in enumerate(prims):
        labels = components(len(pos), idx)
        for lab in np.unique(labels):
            mask = labels == lab
            c = pos[idx[mask].reshape(-1)].mean(axis=0)
            islands.append((pi, mask, c, mask.sum()))
    cents = np.array([i[2] for i in islands])
    weights = np.array([i[3] for i in islands], dtype=np.float64)
    # Two-cluster k-means on island centres, weighted by triangle count.
    axis = np.argmax(cents.max(axis=0) - cents.min(axis=0))
    a, b = cents[np.argmin(cents[:, axis])], cents[np.argmax(cents[:, axis])]
    for _ in range(20):
        da = np.linalg.norm(cents - a, axis=1)
        db = np.linalg.norm(cents - b, axis=1)
        side = db < da
        a = np.average(cents[~side], axis=0, weights=weights[~side])
        b = np.average(cents[side], axis=0, weights=weights[side])
    groups = ([], [])
    for (pi, mask, _, _), s in zip(islands, side):
        groups[int(s)].append((pi, mask))
    first, second = (groups[0], groups[1]) if a[axis] < b[axis] else (groups[1], groups[0])
    print("split axis", "xyz"[axis], "triangles", sum(m.sum() for _, m in first), "/", sum(m.sum() for _, m in second))
    return first, second


def gather(prims, picks, mat_map):
    """Builds compact (material, (pos, nor, tris)) parts for the picked triangles."""
    by_prim = {}
    for pi, mask in picks:
        by_prim.setdefault(pi, np.zeros(len(prims[pi][3]), dtype=bool))
        by_prim[pi] |= mask
    parts = []
    for pi, mask in by_prim.items():
        mat, pos, nor, idx = prims[pi]
        t = idx[mask]
        used = np.unique(t)
        remap = -np.ones(len(pos), dtype=np.int64)
        remap[used] = np.arange(len(used))
        parts.append((mat_map[mat], (pos[used], nor[used], remap[t])))
    return parts


def simplify_part(pos, nor, tris, cell):
    """
    Vertex clustering: vertices in the same small grid cell with a similar normal merge into one. Grouping by normal
    as well keeps hard edges (like the stem blade's) sharp. Degenerate and repeated triangles are dropped.
    """
    q = np.floor(pos / cell).astype(np.int64)
    nb = np.rint(nor * 2.0).astype(np.int64) + 2  # 5 steps per axis
    key = ((q[:, 0] * 73856093) ^ (q[:, 1] * 19349663) ^ (q[:, 2] * 83492791)) * 125 + nb[:, 0] * 25 + nb[:, 1] * 5 + nb[:, 2]
    _, inverse = np.unique(key, return_inverse=True)
    inverse = inverse.reshape(-1)
    n = inverse.max() + 1
    counts = np.bincount(inverse, minlength=n).astype(np.float64)
    newp = np.stack([np.bincount(inverse, weights=pos[:, k], minlength=n) for k in range(3)], axis=1) / counts[:, None]
    newn = np.stack([np.bincount(inverse, weights=nor[:, k], minlength=n) for k in range(3)], axis=1)
    newn /= np.linalg.norm(newn, axis=1, keepdims=True) + 1e-12
    t = inverse[tris]
    keep = (t[:, 0] != t[:, 1]) & (t[:, 1] != t[:, 2]) & (t[:, 0] != t[:, 2])
    t = t[keep]
    t = np.unique(np.sort(t, axis=1), axis=0, return_index=True)[1]
    t = inverse[tris][keep][np.sort(t)]
    used = np.unique(t)
    remap = -np.ones(n, dtype=np.int64)
    remap[used] = np.arange(len(used))
    return newp[used], newn[used], remap[t]


def simplify(parts, target):
    """Shrinks the grid cell until the parts together have at most `target` triangles."""
    total = sum(len(p[1][2]) for p in parts)
    if total <= target:
        return parts
    allp = np.concatenate([p[1][0] for p in parts])
    span = float((allp.max(axis=0) - allp.min(axis=0)).max())
    cell = span / 400.0
    for _ in range(30):
        out = [(m, simplify_part(p, n, t, cell)) for m, (p, n, t) in parts]
        count = sum(len(p[1][2]) for p in out)
        if count <= target:
            print(f"  simplified {total} -> {count} triangles (cell {cell:.4f})")
            return out
        cell *= 1.15
    return out


def centre(parts):
    allp = np.concatenate([p[1][0] for p in parts])
    c = (allp.min(axis=0) + allp.max(axis=0)) / 2
    return c


def shift(parts, by, scale):
    return [(m, ((p - by) * scale, n, t)) for m, (p, n, t) in parts]


def main(src, out):
    doc, binc = load(src)
    names = {nd.get("name"): i for i, nd in enumerate(doc["nodes"])}
    wm = world_matrices(doc)

    case_mats = {0: "caseBody", 2: "led", 4: "port", 5: "caseBody", 6: "port", 7: "port", 1: "lid", 3: "port"}
    bud_mats = {0: "shell", 3: "stem", 4: "grille", 5: "silicone"}

    case_parts = []
    for nm in ["Case", "Case.002", "Cube.001", "USB type C"]:
        i = names[nm]
        prims = prims_of(doc, binc, i, wm[i])
        case_parts += gather(prims, [(k, np.ones(len(p[3]), bool)) for k, p in enumerate(prims)], case_mats)
    li = names["Case top.001"]
    lid_prims = prims_of(doc, binc, li, wm[li])
    lid_parts = gather(lid_prims, [(k, np.ones(len(p[3]), bool)) for k, p in enumerate(lid_prims)], case_mats)
    # The top's opaque rim stays with the lid; recolour it like the case.

    # Buds: use the mesh's own space (upright, stem down) with only the overall scale, not their pose in the case.
    bi = names["Cube.004"]
    sc = np.cbrt(abs(np.linalg.det(wm[bi][:3, :3])))
    bud_m = np.eye(4) * sc
    bud_m[3, 3] = 1
    bud_prims = prims_of(doc, binc, bi, bud_m)
    left_picks, right_picks = split_two(bud_prims)
    # Fewer triangles so the turn stays smooth (Neresh: no lag, no battery drain): about 12k per bud.
    left = simplify(gather(bud_prims, left_picks, bud_mats), BUD_TRIANGLES)
    right = simplify(gather(bud_prims, right_picks, bud_mats), BUD_TRIANGLES)

    allcase = np.concatenate([p[1][0] for p in case_parts])
    scale = CASE_WIDTH / (allcase[:, 0].max() - allcase[:, 0].min())
    case_c = centre(case_parts)

    g = Glb()
    import buds_model
    buds_model.MATERIALS[:] = [(n, c, me, r, bl) for n, c, me, r, bl, _ in NEW_MATS]
    buds_model.MAT.clear()
    buds_model.MAT.update(NEW)

    lc, rc = centre(left), centre(right)
    bud_l = g.node("budL", g.mesh("budL", shift(left, lc, scale)), translation=((lc - case_c) * scale).tolist())
    bud_r = g.node("budR", g.mesh("budR", shift(right, rc, scale)), translation=((rc - case_c) * scale).tolist())
    lid_node = g.node("caseLid", g.mesh("caseLid", shift(lid_parts, case_c, scale)))
    case_node = g.node("case", g.mesh("caseBase", shift(case_parts, case_c, scale)), children=[lid_node])
    g.write(out, [bud_l, bud_r, case_node])

    # Emissive for the LED (Glb.write does not know about it): patch the JSON chunk.
    patch_emissive(out)
    tris = sum(len(p[1][2]) for p in case_parts + lid_parts + left + right)
    print("wrote", out, "triangles", tris)


def patch_emissive(path):
    b = bytearray(open(path, "rb").read())
    n = struct.unpack("<I", b[12:16])[0]
    doc = json.loads(b[20:20 + n])
    for m, spec in zip(doc["materials"], NEW_MATS):
        if spec[5]:
            m["emissiveFactor"] = list(spec[5])
    js = json.dumps(doc, separators=(",", ":")).encode()
    js += b" " * ((4 - len(js) % 4) % 4)
    rest = b[20 + n:]
    out = struct.pack("<III", 0x46546C67, 2, 12 + 8 + len(js) + len(rest)) + struct.pack("<II", len(js), 0x4E4F534A) + js + rest
    open(path, "wb").write(out)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
