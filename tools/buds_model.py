"""
Builds our own simple 3D Galaxy Buds4 Pro style model (two buds + case) and writes it as a .glb file.

Only numpy is needed. The shapes are made from rounded boxes and ellipsoids, so they are our own drawing,
not Samsung's models.

Usage:  python -I tools/buds_model.py app/src/main/assets/buds/buds.glb

Node names the app animates: "budL", "budR", "case", "caseLid".
"""
import json
import struct
import sys

import numpy as np


# ---------------------------------------------------------------------------------------------------------------
# Mesh helpers. Each returns (positions Nx3, normals Nx3, indices Mx3).

def _sphere_grid(seg_u=48, seg_v=32):
    u = np.linspace(0, 2 * np.pi, seg_u + 1)
    v = np.linspace(0, np.pi, seg_v + 1)
    uu, vv = np.meshgrid(u, v)
    n = np.stack([np.sin(vv) * np.cos(uu), np.cos(vv), np.sin(vv) * np.sin(uu)], axis=-1).reshape(-1, 3)
    idx = []
    w = seg_u + 1
    for j in range(seg_v):
        for i in range(seg_u):
            a, b, c, d = j * w + i, j * w + i + 1, (j + 1) * w + i, (j + 1) * w + i + 1
            idx += [(a, b, c), (b, d, c)]
    return n, np.array(idx, dtype=np.uint32)


def rounded_box(half, radius, center=(0, 0, 0)):
    """A box with half sizes `half` and rounded edges of `radius`. Normals stay smooth."""
    n, idx = _sphere_grid()
    inner = np.maximum(np.array(half, dtype=np.float64) - radius, 0)
    # Push sphere points out to the inner box corner they belong to; avoid sign(0) on the poles.
    s = np.where(n >= 0, 1.0, -1.0)
    p = s * inner + radius * n + np.array(center)
    return p, n.copy(), idx


def ellipsoid(radii, center=(0, 0, 0)):
    n, idx = _sphere_grid()
    r = np.array(radii, dtype=np.float64)
    p = n * r + np.array(center)
    nn = n / (r * r)
    nn /= np.linalg.norm(nn, axis=1, keepdims=True) + 1e-12
    return p, nn, idx


def rotate_x(mesh, deg, pivot=(0, 0, 0)):
    p, n, idx = mesh
    a = np.radians(deg)
    m = np.array([[1, 0, 0], [0, np.cos(a), -np.sin(a)], [0, np.sin(a), np.cos(a)]])
    pv = np.array(pivot)
    return (p - pv) @ m.T + pv, n @ m.T, idx


def rotate_z(mesh, deg, pivot=(0, 0, 0)):
    p, n, idx = mesh
    a = np.radians(deg)
    m = np.array([[np.cos(a), -np.sin(a), 0], [np.sin(a), np.cos(a), 0], [0, 0, 1]])
    pv = np.array(pivot)
    return (p - pv) @ m.T + pv, n @ m.T, idx


def mirror_x(mesh):
    p, n, idx = mesh
    p = p * np.array([-1, 1, 1])
    n = n * np.array([-1, 1, 1])
    return p, n, idx[:, ::-1].copy()  # mirroring flips the winding


# ---------------------------------------------------------------------------------------------------------------
# Materials: (name, base colour RGBA, metallic, roughness, blend)

MATERIALS = [
    ("shell", (0.055, 0.058, 0.065, 1.0), 0.0, 0.32, False),   # dark glossy bud body
    ("silicone", (0.035, 0.037, 0.040, 1.0), 0.0, 0.75, False),  # ear tip
    ("stem", (0.70, 0.71, 0.73, 1.0), 1.0, 0.28, False),       # brushed silver blade
    ("caseBody", (0.075, 0.078, 0.088, 1.0), 0.0, 0.55, False),  # matte case
    ("lid", (0.22, 0.24, 0.28, 0.55), 0.0, 0.06, True),        # see-through smoky lid
    ("dot", (0.85, 0.86, 0.88, 1.0), 0.0, 0.4, False),          # small dots on the stem
]
MAT = {m[0]: i for i, m in enumerate(MATERIALS)}


def bud_parts():
    """
    A right bud seen from the front: stem pointing down with its silver face toward +z (the viewer), the rounded
    shell on top, and the ear tip sticking out to the outside (+x) and back (-z), like Samsung's final pose.
    Units are about 1 cm.
    """
    tip_c = (0.40, 0.40, -0.30)
    parts = [
        # Shell: a slightly flattened, egg-shaped body.
        ("shell", ellipsoid((0.46, 0.40, 0.38), center=(0.05, 0.36, -0.05))),
        # Nozzle and silicone ear tip, angled outward and back.
        ("shell", rotate_z(ellipsoid((0.20, 0.17, 0.17), center=(0.30, 0.40, -0.20)), 20, pivot=(0.30, 0.40, -0.20))),
        ("silicone", rotate_z(ellipsoid((0.20, 0.27, 0.27), center=tip_c), 20, pivot=tip_c)),
        # Stem: a dark rounded blade, slightly tilted, with a brushed-silver plate on its front.
        ("shell", rotate_z(rounded_box((0.13, 0.50, 0.12), 0.11, center=(-0.04, -0.30, 0.04)), -5, pivot=(-0.04, 0.2, 0.0))),
        ("stem", rotate_z(rounded_box((0.115, 0.47, 0.03), 0.028, center=(-0.04, -0.30, 0.15)), -5, pivot=(-0.04, 0.2, 0.0))),
        ("dot", ellipsoid((0.028, 0.028, 0.015), center=(-0.035, 0.02, 0.17))),
        ("dot", ellipsoid((0.028, 0.028, 0.015), center=(-0.05, -0.12, 0.17))),
    ]
    return parts


def case_parts():
    base = ("caseBody", rounded_box((1.30, 0.50, 0.90), 0.34, center=(0.0, -0.20, 0.0)))
    # The lid's mesh is built relative to its hinge at the back top edge, so turning the "caseLid" node opens it.
    lid = ("lid", rounded_box((1.30, 0.28, 0.90), 0.30, center=(0.0, 0.20, 0.90)))
    return [base], [lid]


# ---------------------------------------------------------------------------------------------------------------
# GLB writer.

class Glb:
    def __init__(self):
        self.bin = bytearray()
        self.views, self.accessors, self.meshes, self.nodes = [], [], [], []

    def _add(self, arr, target, comp, typ, minmax=False):
        while len(self.bin) % 4:
            self.bin.append(0)
        data = arr.tobytes()
        self.views.append({"buffer": 0, "byteOffset": len(self.bin), "byteLength": len(data), "target": target})
        self.bin += data
        acc = {"bufferView": len(self.views) - 1, "componentType": comp, "count": int(arr.shape[0]), "type": typ}
        if minmax:
            acc["min"] = arr.min(axis=0).tolist()
            acc["max"] = arr.max(axis=0).tolist()
        self.accessors.append(acc)
        return len(self.accessors) - 1

    def mesh(self, name, parts):
        prims = []
        for mat, (p, n, idx) in parts:
            pa = self._add(p.astype(np.float32), 34962, 5126, "VEC3", minmax=True)
            na = self._add(n.astype(np.float32), 34962, 5126, "VEC3")
            ia = self._add(idx.astype(np.uint32).reshape(-1), 34963, 5125, "SCALAR")
            prims.append({"attributes": {"POSITION": pa, "NORMAL": na}, "indices": ia, "material": MAT[mat]})
        self.meshes.append({"name": name, "primitives": prims})
        return len(self.meshes) - 1

    def node(self, name, mesh=None, children=None, translation=None):
        nd = {"name": name}
        if mesh is not None:
            nd["mesh"] = mesh
        if children:
            nd["children"] = children
        if translation is not None:
            nd["translation"] = list(translation)
        self.nodes.append(nd)
        return len(self.nodes) - 1

    def write(self, path, roots):
        mats = []
        for name, rgba, metal, rough, blend in MATERIALS:
            m = {"name": name, "pbrMetallicRoughness": {
                "baseColorFactor": list(rgba), "metallicFactor": metal, "roughnessFactor": rough}}
            if blend:
                m["alphaMode"] = "BLEND"
            mats.append(m)
        while len(self.bin) % 4:
            self.bin.append(0)
        doc = {
            "asset": {"version": "2.0", "generator": "HomeView buds_model.py"},
            "scene": 0,
            "scenes": [{"nodes": roots}],
            "nodes": self.nodes,
            "meshes": self.meshes,
            "materials": mats,
            "accessors": self.accessors,
            "bufferViews": self.views,
            "buffers": [{"byteLength": len(self.bin)}],
        }
        js = json.dumps(doc, separators=(",", ":")).encode()
        js += b" " * ((4 - len(js) % 4) % 4)
        total = 12 + 8 + len(js) + 8 + len(self.bin)
        with open(path, "wb") as f:
            f.write(struct.pack("<III", 0x46546C67, 2, total))
            f.write(struct.pack("<II", len(js), 0x4E4F534A))
            f.write(js)
            f.write(struct.pack("<II", len(self.bin), 0x004E4942))
            f.write(self.bin)


def main(out):
    g = Glb()
    right = bud_parts()
    left = [(m, mirror_x(mesh)) for m, mesh in right]
    bud_r = g.node("budR", g.mesh("budR", right), translation=(0.85, 0, 0))
    bud_l = g.node("budL", g.mesh("budL", left), translation=(-0.85, 0, 0))
    base, lid = case_parts()
    lid_node = g.node("caseLid", g.mesh("caseLid", lid), translation=(0.0, 0.30, -0.90))
    case_node = g.node("case", g.mesh("caseBase", base), children=[lid_node], translation=(0, 0, 0))
    g.write(out, [bud_l, bud_r, case_node])
    print("wrote", out, len(g.bin), "bytes")


if __name__ == "__main__":
    main(sys.argv[1])
