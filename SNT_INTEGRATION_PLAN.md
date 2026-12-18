# SNT ↔ BVB integration: plan and status

Updated 18 Dec 2026 (SWC import added). Based on the 24 Nov 2026 draft, with Tiago's answers and the work on branch `SNTintegration` (local, commit `29cc524`).

Legend: ✅ done · 🟡 partly done · ⬜ not started

## Decisions since the draft (agreed with Tiago)

- **API shape** mirrors how SNT feeds sciview: add a tree under a label, replace everything on sync, remove by handle. No SNT types in BVB.
- **Coordinates** are doubles, in world (calibrated) units. SNT resolves offsets before calling BVB. A skeleton is like any other shape.
- **Soma** is a single-node branch tagged as soma, drawn as a sphere with the node radius.
- **Threads:** SNT calls from background workers, so the API must say which calls are thread-safe.
- **Undo** stays in SNT.
- **Time-lapse:** one skeleton per timepoint.
- **Releases:** SNT pins a released BVB version as an optional runtime dependency.

Changes from the draft that follow from these decisions:

- The data model takes `double[]` coordinates and radii (the draft said `float[]`).
- The timepoint belongs to the skeleton shape (`setTimePoint`), not to each branch.
- Tubes came before centre lines. Building tubes on `VisMesh` gave shading, clipping, transforms and transparency (OIT) at once.

## Current API (on `SNTintegration`)

```java
SkeletonData d = new SkeletonData()
    .addBranch(id, xyz, radius, argb, parentId, parentNode, type); // one call per unbranched run
SkeletonShape h = bvb.addSkeleton(name, d);      // or addSkeleton(name, d, focus)
bvb.replaceSkeleton(h, d2);
bvb.removeSkeleton(h);                           // also removeShape(s) for any shape
bvb.addBVBListener(l);                           // Listener.bvbClosed() (default method), bvb.isClosed()
```

- All of these calls can be made from any thread.
  - The mesh is built on the calling thread.
  - UI changes run on the Swing thread, in call order.
  - The GPU upload runs on the render thread.
- `radius` and `argb` can be `null`. `argb` can hold one value per branch or one per node. Radii of 0 or less get an automatic default radius.
- The handle is a `MeshShape`, so mesh settings apply to it: colour, surface render mode, wire, timepoint and transform.

---

## Phase 0: groundwork

| Item | Status | Notes |
|---|---|---|
| Repo split: BVB owns shape, rendering, import and picking; SNT owns a `Bvb` viewer | ✅ | Agreed |
| Versions (pom-scijava 45.x; SNT's new viewer uses `bvvpg`) | ✅ | No change needed |
| Test datasets (small tree with radii, long-range axon, ~100 trees, time-lapse) | ⬜ | Only random synthetic neurons so far (`Example005Skeleton`) |
| Phase 0 OME-Zarr comparison (SNT stack vs BVB stack) | ⬜ | Feeds into Phase 3b |

## Phase 1: skeleton data model and import (standalone BVB)

| Item | Status | Notes |
|---|---|---|
| `SkeletonData` (branches: xyz, radius, ARGB, parent, type) | ✅ | No GL code. Validates input and copies arrays. |
| Per-node *value* for LUT colouring | ⬜ | Only ARGB for now |
| Extra integer tags per branch (channel, path ID…) | 🟡 | `id` and `type` only |
| `SWCImport` in `bvb/io/shapes` (split at forks, keep type) | ✅ | Also splits where the type changes (as SNT does). Handles unsorted lines, several roots and bad lines (logged). Non-recursive traversal. Colours by type by default. A 291k-node file loads and renders. |
| BigTrace ROI CSV import | ✅ | `BigTraceImport` reads both BigTrace formats, recognised by the first line. **ROIs file** (`_btrois.csv`): voxel coordinates × voxel size from the header, per-ROI line/point colour, radius = thickness/2 × smallest voxel. LineTraces are smoothed like BigTrace when the file's shape interpolation is smooth or spline (running average, ends fixed; no spline step). Polylines stay straight, points become spheres, Plane and Box ROIs are skipped. **Interpolated traces CSV**: calibrated coordinates and radii as they are; coloured by group when there is more than one group. One skeleton per time point. Opens from the Import traces button and by drag-and-drop (a `.csv` is checked for a BigTrace header, otherwise it goes to spots as before). Checked on a real export pair: same start points, raw-vs-interpolated mean distance 0.03 µm, same radii. When a file holds more than one trace, a dialog (like glTF import) asks: group into one object, or each trace separately (one object per connected tree: per BigTrace ROI, per SNT/SWC neuron, named after the ROI or path; checked on a BigTrace time-lapse file). |
| SNT `.traces` import | ✅ | Added to Phase 1 (not in the draft). `TracesImport`: plain or gzipped XML, no SNT code. Path id = branch id. Uses calibrated `xd/yd/zd` (or pixel × spacing), path colour (`#rrggbb(aa)` or legacy names, else type colour), radii, branch points (`startx` or `startsx`, else `startsindex`), legacy end joins (reversed), fitted paths when `usefitted`. One skeleton per frame, shown at its timepoint. A single frame shows at all timepoints. Fills and node values are ignored. Opens from the Import traces button and by drag-and-drop. Tested on a real SNT file (49 paths). |
| "Skeleton" entry in Add Shapes panel and data tree icon | 🟡 | `.swc` opens from the "Import meshes" button and by drag-and-drop. No dedicated button or icon yet. |
| Scene save/load through DTO / `PropertyRegistry` | ✅ | Works like other shapes. BVB's scene-state and animation files save object settings, not data (no shape's geometry is saved), so the skeleton is matched by its id when the same file is opened again or SNT re-adds it under the same name. Skeleton settings (radius scale, use radii, default radius, tube sides, node colours) are registered, so they are saved and can be keyframed in animations. Ids now reuse the lowest free number, so remove and re-add keeps the id. |

**Done when:** an SWC file, an SNT `.traces` file and a BigTrace ROI file open, show in the shapes table, and survive scene save/load. **Done: all three import, from the Import traces (neurons, filaments) button or by drag-and-drop.**

## Phase 2: skeleton rendering (standalone BVB)

| Item | Status | Notes |
|---|---|---|
| 1. Centre lines (one buffer and one draw call per skeleton) | ⬜ | |
| 2. Tubes with per-node radius (rotation-minimising frames), spheres at junctions and tips, VisMesh shading modes | ✅ | `SkeletonMeshBuilder`. One mesh per skeleton. Tube sides, radius scale, use radii and default radius are settable. |
| 3. Nodes as `VisSpots` | ⬜ | |
| 4. Colour by value (LUT, min/max, gamma) and a palette by SWC type | 🟡 | Per-vertex ARGB is supported in `VisMesh`. The type palette (`SkeletonData.typeColor`) is applied at SWC import. No LUT, and no switching colour mode after loading. |
| 5. Skeleton properties panel | ⬜ | The mesh panel works. With node colours, its colour picker only sets opacity. |
| Clipping, shape transform, OIT, timepoints | ✅ | Come from `MeshShape` / `VisMesh` |
| Large coordinates (about 20,000–40,000 µm) | ✅ | Tested. Positions are computed in double precision and uploaded as floats. |

**Performance so far:** a 10k-branch, 200k-node skeleton builds in about 180 ms on the CPU, giving 2.5M vertices. About a third of those vertices are spheres, so cheaper end caps would help. Not yet measured with a real MouseLight axon or a scene of about 100 real trees.

**Done when:** the large-axon and 100-tree scenes stay interactive in tube mode and look right against the volume. **Not yet measured.**

## Phase 3: hosted-mode API

| Item | Status | Notes |
|---|---|---|
| Add, replace and remove skeleton; thread-safe | ✅ | Beyond the draft. Covers SNT's sciview-style sync. |
| Close notification | ✅ | `Listener.bvbClosed()` and `isClosed()`. The restart's old window is ignored. |
| Shape removal in general (`removeShape(s)`, frees GPU memory) | ✅ | BVB had no removal before |
| Launch hook `BVBHost` (cards, behaviours, key bindings, hiding panels, events) | ⬜ | Only the existing `Listener` (restart and close) |
| Events: timepoint and view changes, shape removed by the user | ⬜ | |
| Per-branch edits (`setBranch`, `removeBranch`, `setBranchColors`, visibility, highlight) | ⬜ | `replaceSkeleton` rebuilds the whole mesh (0.4 ms for a 300-node path) |
| Colour-only fast path (no geometry rebuild) | ⬜ | |
| Transient skeleton (drawn on top, not in the table, not saved) | ⬜ | For now a normal skeleton can be used and removed |
| Stable host-supplied branch IDs | 🟡 | IDs are kept in `SkeletonData` but not yet used for edits or picking |

**Done when:** a test harness edits one branch 30 times a second and recolours 10k branches without stalls. **Partly:** a 30 Hz whole-path replace works (`Example005Skeleton`). The 10k-branch recolour is untested in the viewer.

## Phase 3b: shared data loading

⬜ Not started: `getSourceRAI(source, t, level)`, SNT passing a path or URI or a `SpimData` to BVB loaders, one cache.

## Phase 4: picking

⬜ Not started: click ray, ray to volume (maximum-intensity and volumetric modes), ray to skeleton (`shape, branchId, nodeIndex`), `pickVolume` and `pickSkeleton`.

## Phase 5: SNT `Bvb` viewer (SNT side)

⬜ Not started on the SNT side. Tiago can already prototype the sync path (`syncOverlays` / `recolor` → add, replace, remove) against a locally installed snapshot (`mvn install` of this branch).

## Phase 6: integration and polish

⬜ Not started: keyframe animation of skeleton properties, atlas meshes, deciding the fate of the old `bvv.core` viewer, docs and example scripts.

---

## Suggested next steps

1. ~~SWC import~~, ~~skeletons in scenes and animations~~, ~~`.traces` import~~ and ~~BigTrace import~~ (done). Phase 1 is complete.
2. **Real test datasets** (Phase 0), then measure tube performance on them (Phase 2 done-when). Make end caps cheaper if spheres dominate.
3. **Transient skeleton and colour-only fast path** (Phase 3). These are what interactive tracing needs next.
4. **Skeleton properties panel and colour by type or value** (Phase 2.4–2.5).
5. **Centre-line mode** (Phase 2.1) for very large scenes.
6. Then picking (Phase 4) and `BVBHost` (Phase 3), which SNT's interactive tracing depends on.

## Open points to raise with Tiago

- SNT writes branch points as `startx/starty/startz`, but its reader (and DTD) expect `startsx/startsy/startsz`, so SNT falls back to `startsindex` on load. BVB reads both.
- Is a whole-skeleton replace on every sync fast enough for SNT, or do we need per-branch edits soon?
- Should SNT add each tree as its own data-panel entry, or many trees as one group (`addSkeletons(list, groupName)`)?
- Do SNT paths with radius 0 need a fixed default radius (world units) rather than the automatic one?
