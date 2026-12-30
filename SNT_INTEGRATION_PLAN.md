# SNT ↔ BVB integration: plan and status

Updated 30 Dec 2026. Based on the 24 Nov 2026 draft, with Tiago's answers.

| Phase | Status |
|---|---|
| 1. Skeleton data and import | ✅ |
| 2. Skeleton rendering | ✅, measured with 96 real MouseLight neurons (661k nodes): 25–27 frames/s; colour by value is for later |
| 3. Hosted-mode API | ✅ for now: per-branch edits are not needed (rebuilding a 54,193-node neuron takes 25 ms) |
| 3b. Shared data loading | ✅ |
| 4. Picking | ✅, except "SNT data locked in BVB" |
| 5a. BVB viewer in SNT | ✅ |
| 5b. Tracing in BVB | ✅, tested by hand (29 Dec 2026) |
| 5c. BVB as SNT's stream viewer | ✅ built; the design is to be agreed with Tiago |
| 6. Integration and polish | 🟡 keyframe animation of skeletons done; atlas meshes, docs and examples not started |

**Where the code is:** BVB branch `SNTintegration`, SNT fork branch `BVBintegration` (`ekatrukha/SNT`). Pushed (30 Dec 2026): BVB up to `ed1bd8d`, SNT up to `f6fa58fd`. Local: SNT's `5eeb59a6` (faster A* search) and BVB's last plan updates.

**Next:** push both and share with Tiago (see "Suggested next steps").

Commits on the branch so far:

| Commit | What |
|---|---|
| `29cc524` | Skeleton shape and hosted API |
| `cd9b981` | SWC import |
| `4c7e402` | Skeleton settings in scene states and animations |
| `15ca38b` | SNT `.traces` import |
| `7e02f85` | Import traces button |
| `b9d2c78` | BigTrace import, group-or-separate option |
| `0834a9e` | Fix remembered glTF/WRL grouping choice (unrelated bug found on the way) |
| `6197bbe` | This plan |
| `fee3a77` | Plan: Phase 1 complete |
| `03bec6e` | Transient skeleton and colour-only recolour |
| `176c825` | Plan: no restart support for transient skeletons |
| `a7d2101` | Centre-line render mode |
| `26d1638` | Node spheres (and two `VisSpots` fixes) |
| `3548f5a` | Overlay texts added on the Swing event thread (startup race, unrelated bug found on the way) |
| `20b4e9e` | Plan: rendering modes, fixes, next steps |
| `c57051e` | Skeleton icon in the data tree |
| `446010f` | Skeleton properties panel |
| `7029efa` | Plan: BVB → SNT events and ownership, colour mode later |
| `482fca9` | `BVBHost` hook for programs embedding BVB |
| `e4e4580` | Open data without dialogs and read source pixels (Phase 3b) |
| `67d9c3c` | Save the OME-Zarr reader choice from the dialog (unrelated bug found on the way) |
| `6a8dfe7` | Plan: SNT updatable viewer before picking |
| `d8bd23d` | Plan: Phase 5a written in SNT |
| `df3398e` | Plan: Phase 5a viewer in SNT works |
| `9563aa0` | bvv-playground 0.6.6 (range slider works with SNT's FlatLaf 3.8) |
| `3b0a205`, `50f9690`, `75a45eb`, `fb4440d`, `aaf0f12`, `ec39413`, `38627ef` | Plan updates (Phase 5a steps, SNT-side API, MouseLight test) |
| `f65bf94` | Volume picking and the "Click in 3D" card |
| `27febc7` | Skeleton picking; "Click in 3D" card hidden for now |
| `164cecd`, `3b359ad`, `69e268e`, `dc5c593` | Plan updates (Phase 4 done, Phase 5b, SNT card and 3D tab row) |
| `955861c` | Clean up (Eugene) |
| `4c1b061` | Skeleton tab: "Tube sides" label and tooltip (Eugene) |
| `91d929e` | Skeleton properties panel narrows like the Mesh panel |
| `16590bd` | Skeleton pick reports the segment hit and how far along it (for branching between nodes) |
| `a813c17` | Pick the skeleton nearest to a point on the screen (for SNT's G key) |
| `f2cd01d` | Pick the structure nearest in depth to a point (for clicks that continue a path) |
| `a34b2d2` | Count one timepoint for sources present at every timepoint (TIFF in SNT's stream mode hung BVB) |
| `804a5c8`, `967f0f3`, `f2710ef`, `993492f`, `0af57e0`, `d76da5a`, `28706ba`, `aaa5059`, `74a4f3b`, `9ab8bec`, `b5b1f95`, `fff9b17`, `4e92087`, `afd3038`, `6ed2033` | Plan updates (Phase 5b: extending, selecting, keys, right-click menu, the scripted session; BVB's click options left to Tiago; Phase 5c and its note for Tiago) |
| `5d5bdfa` | Manual test checklist (`SNT_MANUAL_TEST.md`, removed after the test) |
| `3f7b9a1` | Feedback from the manual test (Eugene) |
| `15fda7f` | Restart and bounding box fixes from the manual test |
| `c095cf5` | Plan: fixes from the manual test |
| `f010027` | Fix freeze when BVB restarts with spots loaded |
| `29ae6a4` | Zoom in under the cursor (D, X); a restart keeps the volumes' gammas, opacity range, clipping, transform and order; `centerViewOn`, `zoomInOn`, `getView`, `moveToView`; simpler ordering of skeleton picks |
| `9fdf6ef` | Plan: settings, trace box, zoom and restart fixes |
| `bda49b3` | Descriptions of D and X (Eugene), plan update |
| `a1248ec` | Plan: status table, tracing defaults and a question for Tiago |
| `3f996fc` | Points for Tiago revised and numbered (Eugene) |
| `3a80ab0` | Plan: corrected points for Tiago, manual test checklist removed |
| `5f172e1` | Skeleton lines draw about twice as fast |
| `7372302` | Display range of new images chosen from their values; ranges and slider ends survive a restart |
| `9457a09`, `3a44d46`, `22199ae`, `dfee594`, `ef6afb6`, `5ef0caa`, `01d29df` | Plan updates (MouseLight test, status, clearer points for Tiago, tracing speed) |
| `368a8da` | Ask to swap Z and T for images with a single Z plane and many time points (Bio-Formats files and Fiji images) |
| `c530461` | "Do not show this message again" is remembered (three messages) |
| `ed1bd8d` | Spot cleanup choices and transparency blending are remembered |

Commits in the local SNT fork (`/home/eugene/workspace/SNT`, branch `BVBintegration`, pushed up to `f6fa58fd`):

| Commit | What |
|---|---|
| `573281aa` | `sc.fiji.snt.viewer.Bvb`: BVB viewer, 3D tab row with BVB's logo, sync from `updateNonTracingViewers()`, BVB as an optional dependency |
| `32a40b4a` | Make SNT compile with Eclipse's compiler (two lines in `SNTUI` and `Bvv`; also worth sending upstream on its own) |
| `b7a4d19d` | Bookmarks and annotations as spots (`BookmarkManager` accessor and change listeners) |
| `8ac644dd` | Two-way timepoint link with SNT's image window (taken out again in `fd4299df`) |
| `a3ae3782` | SNT Stream data in BVB (shared sources, timepoint linked with SNT's stream viewer) |
| `eb35b120` | Path display options (isolation, only selected, only active C/T) and selection sync |
| `a417ea92` | Tracing by clicking in BVB (Phase 5b, first version) |
| `70940763` | SNT card laid out like the BVV viewer's (flat toolbar, sync icon, status row) |
| `6c251434` | BVB logo aligned in the 3D tab; SNT card icons 20% larger |
| `07a3ade6` | BVB row in the 3D tab: three-line description, logo moved right |
| `66a9566a` | Branch from the clicked point of a path (node inserted between two nodes) |
| `fb4c85fe` | Continue extending a selected path; thin path-in-progress tube |
| `67a6238c` | Select paths by clicking with tracing off |
| `e99d41a4` | Space and Z for tracing |
| `de8c3412` | Ctrl+Z undoes a segment (over BVB's rotation) |
| `ab5c2f67` | Enter, Esc and G keys (needs BVB `a813c17`) |
| `314fcb8e` | Right-click menu in BVB |
| `6512dab0` | Fixes from a scripted session on bigger images (needs BVB `f2cd01d`) |
| `75f4b993` | BVB as a viewer type of the Big Data loader (`BvbStreamViewer`, `BvbAnnotations`); no zoom onto the first finished path (needs BVB `a34b2d2`) |
| `2c319a2e` | `Bvb` class comment covers tracing and the stream viewer |
| `6f2bb8b4` | Shared code: `ImgUtils` swapped Z and T in single-channel time-lapses (with `ImgUtilsTest`); worth sending upstream on its own |
| `92b5ffd0` | Shared code: Path Manager keeps the selection order (Alt+G); same |
| `a625067e` | Shared code: a cancelled search is not reported as an error; same |
| `fd4299df` | BVB tracing: fixes from the manual test (time-lapse frames, independent time sliders, double-click, after a cancel) |
| `6d1538cc` | Settings button in the SNT card, the trace box, zoom when a path starts; small improvements from the manual test: cards, gamma, tracing spots, sources current after a BVB restart |
| `f03aef4b` | Tracing defaults: center When Needed, clip to the trace region, zoom to it when a path starts |
| `f6fa58fd` | Double-click adds a segment and finishes, Space starts with interactive tracing, paths as tubes or lines |
| `5eeb59a6` | Shared code: A* search 16–19% faster, same paths; worth sending upstream on its own |

Related release: bvv-playground 0.6.6 (its range slider called a FlatLaf method whose signature changed in 3.8).

Legend: ✅ done · 🟡 partly done · ⬜ not started

## Decisions since the draft (agreed with Tiago)

- **API shape** mirrors how SNT feeds sciview: add a tree under a label, replace everything on sync, remove by handle. No SNT types in BVB.
- **Coordinates** are doubles, in world (calibrated) units. SNT resolves offsets before calling BVB. A skeleton is like any other shape.
- **Soma** is a single-node branch tagged as soma, drawn as a sphere with the node radius.
- **Threads:** SNT calls from background workers, so the API must say which calls are thread-safe.
- **Undo** stays in SNT.
- **Time-lapse:** one skeleton per timepoint. As built in Phase 5a: one skeleton per tree and frame when SNT shows only the active C/T position, otherwise each tree at all timepoints (as SNT's BVV viewer does).
- **Releases:** SNT pins a released BVB version as an optional runtime dependency.
- **Order** (18 Dec 2026, BVB side, to tell Tiago): first a BVB viewer in SNT that shows SNT's image and paths and follows SNT's changes (Phase 5a), then picking (Phase 4), then interactive tracing in that viewer (Phase 5b). The phase numbers are kept from the draft; the sections below are in the new order.
- **Restart while tracing** (18 Dec 2026, BVB side): transient skeletons do not survive a BVB restart. Restarts come from the BVV properties panel and are blocked while tracing instead (`BVBHost.getRestartBlockReason()`).

Changes from the draft that follow from these decisions:

- The data model takes `double[]` coordinates and radii (the draft said `float[]`).
- The timepoint belongs to the skeleton shape (`setTimePoint`), not to each branch.
- Tubes came before centre lines. Building tubes on `VisMesh` gave shading, clipping, transforms and transparency (OIT) at once.

## Current API (on `SNTintegration`)

```java
SkeletonData d = new SkeletonData()
    .addBranch(id, xyz, radius, argb, parentId, parentNode, type); // one call per unbranched run
SkeletonShape h = bvb.addSkeleton(name, d);      // or addSkeleton(name, d, focus)
List<SkeletonData> trees = d.splitTrees();       // one SkeletonData per connected tree
bvb.replaceSkeleton(h, d2);
bvb.recolorSkeleton(h, Map<Integer,int[]> colors); // branch id -> ARGB (one or per node, null = shape colour); no mesh rebuild
SkeletonShape t = bvb.addTransientSkeleton(d3);  // on top, not listed, not saved; replace/recolor/remove as above
h.setSkeletonRenderMode(SkeletonShape.RENDER_LINES); // centre lines (or RENDER_TUBES, default)
h.setLineWidth(2f);                              // pixels, lines mode
h.setShowNodes(true); h.setNodeScale(1.5);       // sphere at each node, 2 x radius x scale
bvb.removeSkeleton(h);                           // also removeShape(s) for any shape
bvb.addBVBListener(l);                           // Listener.bvbClosed() (default method), bvb.isClosed()
bvb.startBVB(title, host);                       // BVBHost: install(bvb) for cards and keys, timepoint/view events, restart block
ValuePair<AbstractSpimData<?>, List<BvvStackSource<?>>> img = bvb.openData(pathOrUri); // no dialogs
RandomAccessibleInterval<T> px = bvb.getSourceRAI(img.getB().get(0), t, level);         // + getSourceTransform, getVoxelSize
VolumePick vp = bvb.pickVolume(canvasPoint, sourceOrNull);  // world/voxel point under a click, as the volume is rendered
VolumePick vn = bvb.pickVolume(canvasPoint, sourceOrNull, nearWorld); // where the click crosses several structures, the one nearest in depth to a point
SkeletonPick sp = bvb.pickSkeleton(canvasPoint);           // skeleton, branch id, node under a click
SkeletonPick sn = bvb.pickNearestSkeleton(canvasPoint);    // the skeleton nearest on the screen, however far (SNT's G key)
bvb.centerViewOn(world);                                   // animated; zoom and rotation stay
bvb.zoomInOn(world, region, canvasFraction);               // the same, and zooms in until the region fills that part of the canvas
AffineTransform3D view = bvb.getView(); bvb.moveToView(view); // keep a view and go back to it
bvb.showClickIn3DCard(expanded);                           // the hidden "Click in 3D" options card, for hosts
```

- All of these calls can be made from any thread. Picking reads pixels, so call `pickVolume` off the Swing thread.
  - The mesh is built on the calling thread.
  - UI changes run on the Swing thread, in call order.
  - The GPU upload runs on the render thread.
- `radius` and `argb` can be `null`. `argb` can hold one value per branch or one per node. Radii of 0 or less get an automatic default radius.
- The handle is a `MeshShape`, so mesh settings apply to it: colour, surface render mode, wire, timepoint and transform.

## SNT-side API (`sc.fiji.snt.viewer.Bvb`, in the SNT fork)

```java
Bvb v = new Bvb(snt);              // tethered; new Bvb() for scripts without SNT
v.show();                          // starts BVB with SNT's "SNT" card (tracing controls, Sync with SNT)
v.showSNTImage();                  // ImagePlus (addImagePlus), or in stream mode SNT's viewer sources (shared)
v.showImage(pathOrUri);            // any location through bvb.openData
v.sync();                          // paths and bookmarks; syncPathManagerList(), syncBookmarks() separately
v.requestSync();                   // coalesced background sync, called by SNT on every viewer update
v.addTree(tree); v.removeTree(tree);                       // trees not in the Path Manager
v.setAnnotations(name, points, radius, color);              // named spot layers; also per-point radii, colours, frames
v.removeAnnotations(name); v.getAnnotations(); v.getSkeletons(); v.getImageSources();
v.showSpimData(spimData, name); v.showSources(sacs, name); v.showSourceList(sources, name); // stream data, shared

// SNT's stream viewer on BVB (Phase 5c): an AbstractBigViewer that wraps a Bvb
BvbStreamViewer sv = new BvbStreamViewer(snt);   // or BigDataLoaderCmd.openInBvb(image, tracings, withTracer)
sv.show(spimData, path); sv.show(img); sv.open(location); sv.getBvb();
Bvb.toSkeletonData(paths);         // Path list -> SkeletonData (ids, joins, radii, SWC type, SNT colours)
```

SNT changes outside `Bvb`: the 3D tab row and `bvbSNT` field (`SNTUI`), the sync calls in `updateTracingViewers` / `updateNonTracingViewers` (`SNT`), `BookmarkManager.Marker`, `getMarkers()` and change listeners, the BVB logo (`gui/bvb-logo.svg`) and the optional dependency (`pom.xml`).

---

## Phase 0: groundwork

| Item | Status | Notes |
|---|---|---|
| Repo split: BVB owns shape, rendering, import and picking; SNT owns a `Bvb` viewer | ✅ | Agreed |
| Versions (pom-scijava 45.x; SNT's new viewer uses `bvvpg`) | ✅ | No change needed |
| Test datasets (small tree with radii, long-range axon, ~100 trees, time-lapse) | ✅ | Used so far: synthetic neurons (`Example005Skeleton`, a 291k-node SWC), `OP.swc` and `OP_1.traces` (49 paths), a BigTrace export pair (`gaps_example001`, ROIs and interpolated), a BigTrace time-lapse (`time_tracefile`). The long-range axons and the ~100-tree scene are the MouseLight neurons below. |
| Phase 0 OME-Zarr comparison (SNT stack vs BVB stack) | ⬜ | See Phase 3b and "Small checks" in the next steps |
| MouseLight reconstructions test | ✅ (29 Dec 2026) | The missing long-range axon and ~100-tree scene, from Janelia's MouseLight Neuron Browser: whole-brain axons with thousands of nodes each, in Allen CCF µm. Load them two ways: SWC files with BVB's own import (standalone), and through SNT (`io.MouseLightLoader` → `Tree`s → `Bvb`, so the sync path is measured too). Measure: 1, 10, 100 (and, if it holds, ~1,000) neurons; tubes vs lines, node spheres on and off; frame rate while rotating; mesh build and GPU upload time; time of a full sync, of a colour-only sync (selection) and of a one-path edit in a large tree (the whole-skeleton rebuild); memory. Answers the open points on per-branch edits and on the default look (tubes or lines), and whether end caps need to be cheaper. **Done** with 96 real neurons and with copies of the four that SNT ships; results below, with a first try of remote volumes. |

**MouseLight test, results** (29 Dec 2026). The real neurons are AA0005–AA0100 from Janelia's server: 250–54,193 nodes each, median 3,830. The other scenes are copies of AA0001–AA0004, spread over a brain-sized volume. These four are small (330–2,685 nodes), so a second set has five times the nodes (interpolated). Laptop with Intel Iris Xe graphics, canvas 1100 × 913, rotating the whole scene, no volume loaded. Frame rates varied between runs (an empty scene gave 35–109 frames/s), so only large differences count.

| Scene | Nodes | Tubes | Lines | GPU memory, tubes / lines | Add all to BVB |
|---|---|---|---|---|---|
| 10 neurons | 13k | 83 frames/s | 58 frames/s | 10 / under 1 MB | 0.2 s |
| 100 neurons | 112k | 38 | 35 | 96 / 4 MB | 0.8 s |
| 100 neurons, 5× nodes | 513k | 28 | 13 | 262 / 16 MB | 0.9 s |
| 1,000 neurons | 1.1M | 10 | 6 | 958 / 36 MB | 5.2 s |
| **96 real neurons** (AA0005–AA0100) | 661k | 27 | 11 | 475 / 21 MB | 1.3 s |

| Sync from SNT | 100 copies, 112k nodes | 100 copies, 562k nodes | 96 real neurons, 661k nodes |
|---|---|---|---|
| First sync | 0.56 s | 1.1 s | 1.1 s |
| Nothing changed | 10 ms | 29 ms | 43 ms |
| One node moved in the largest neuron (2,685 / 13,421 / 54,193 nodes) | 16 ms | 33 ms | 59 ms |
| One path selected | 9 ms | 29 ms | 34 ms |
| All paths selected or deselected | 16 ms | 52 ms | 43 ms |

- **Whole-skeleton rebuilds are fast enough:** rebuilding the edited neuron takes 3–14 ms, and 25 ms for the largest real one (54,193 nodes). Per-branch edits are not needed for scenes of this size.
- **Tubes are almost invisible at whole-brain zoom:** the axons have radii of 0.5–1 µm, far below a pixel there. Lines show them well, so lines suit large reconstructions better.
- **Lines were slower to draw than tubes, now they take half the time and are about as fast** (29 Dec 2026, `5f172e1`). The time went into filling pixels: each segment was drawn at least 4 × 4 pixels large, however short it is on the screen, and with multisampling. The table above is from before the change. The 96 real neurons at whole-brain zoom, time per frame: 83 ms before; 60 ms without multisampling (lines smooth their own edges, so they are drawn without it now, after the other shapes); 50 ms with quads that fit the line; 40 ms (25 frames/s) with skipped segments. Of that, about 16 ms are spent even with the neurons out of view.
  - Skipping: each segment stores the widest power-of-two spacing at which it is still needed (`SkeletonMeshBuilder.lineStep`), and the vertex shader drops it when the spacing on the screen is below half the line width. Gaps stay covered by the round line ends; pictures with and without skipping differ by 0.2% on average.
  - Look: lines have their full width now (they looked thinner, with darker edges, with multisampling). Thick lines with dense nodes no longer break up, transparent ones keep their colour, and edges over tubes have no dark rim.
  - Lines with node spheres still use multisampling (for the spheres), with the shorter quads and skipping.
- **Remote volumes** (29 Dec 2026), read over https without changes to BVB:
  - The Allen CCFv3 mouse brain template (OME-Zarr 0.6, 32-bit float, 10 and 25 µm levels) opens with `openData(url)` in about 6 s, and its blocks finish loading in about 20 s: `https://allen-atlas-assets.s3.amazonaws.com/templates/allen-adult-mouse-stpt-template/2020/template.ome.zarr`. The real neurons fit in it (99.6% of the checked nodes are inside the brain) after converting mm to µm and swapping x and z.
  - It opened **black**: BVB set the display range to 0–65535, the values in its middle slice go up to 285. **Fixed** (29 Dec 2026, `7372302`): images without a chosen display range (8-bit, 16-bit and float) get it from the data (`AutoDisplayRange`, `DisplayRangeEstimator`: the coarsest level, for large images only the central part of the middle slice, without the darkest and brightest 0.1%). It is read in the background, for the template the range (0–273) is there about 10 s after opening. "Not chosen" means the full range, 0–255 or 0–65535; Bio-Formats writes 0–255 for every file, so 16-bit files opened far too bright before. Ranges from ImageJ windows, OME-Zarr channel settings, a host or the user stay; a host that wants the full range calls `keepDisplayRange(source)`. Tiles of one channel share a range. Live data (still being written) is left as it is. Opacity and slider ends follow, and a BVB restart keeps them (ranges below 0 or above 65535 were cut before).
  - MouseLight's own images at full resolution are KTX files (textures for Janelia's Horta viewer), which BVB cannot read. Each brain also has a small overview TIFF per channel (for 2018-08-01: 528 × 400 × 208 voxels, 88 MB), an ordinary TIFF that has to be downloaded first (not tested). The exception with full-resolution data BVB can read is brain 2018-08-01, which has an N5 with the fluorescence around its traced neurons (33792 × 25600 × 13312 voxels, 2 channels, one resolution level, no voxel size inside): `https://janelia-mouselight-imagery.s3.amazonaws.com/carveouts/2018-08-01/fluorescence-near-consensus.n5`. A test program read 768 × 768 × 256 voxels around the soma of G-002 in 59 s and showed them in BVB with its trace. Not tested: opening the whole N5 with `openData`; with a single level it cannot show the whole brain.
- Node spheres cost little. Tubes take about 0.5 GB of Java memory for 100 neurons with 513k nodes, 1.5 GB for 1,000 neurons.

## Phase 1: skeleton data model and import (standalone BVB)

| Item | Status | Notes |
|---|---|---|
| `SkeletonData` (branches: xyz, radius, ARGB, parent, type) | ✅ | No GL code. Validates input and copies arrays. |
| Per-node *value* for LUT colouring | ⬜ | Only ARGB for now |
| Extra integer tags per branch (channel, path ID…) | 🟡 | `id` and `type` only |
| `SWCImport` in `bvb/io/shapes` (split at forks, keep type) | ✅ | Also splits where the type changes (as SNT does). Handles unsorted lines, several roots and bad lines (logged). Non-recursive traversal. Colours by type by default. A 291k-node file loads and renders. |
| BigTrace ROI import | ✅ | `BigTraceImport`, both formats, recognised by the first line. **ROIs file** (`_btrois.csv`): voxel coordinates × voxel size from the header, each ROI's line (or point) colour, radius = thickness/2 × smallest voxel. LineTraces are smoothed like BigTrace when the file's shape interpolation is smooth or spline (running average, ends fixed; no spline step). Polylines stay straight, points become spheres, Plane and Box ROIs are skipped. **Interpolated traces CSV**: calibrated coordinates and radii as they are; coloured by group when there is more than one group. One skeleton per time point (BigTrace's 0-based TimePoint = BVB timepoint). Checked on a real export pair (same start points, raw-vs-interpolated mean distance 0.03 µm, same radii) and on a time-lapse file (ROIs on t0, t1, t2 and t4). |
| Load as one object or each trace separately | ✅ | When a file holds more than one trace, a dialog (as for glTF) asks. A trace is a connected tree: a BigTrace ROI, or a whole SNT/SWC neuron, so branch joins are kept. Separate objects are named after the ROI or root path. The choice is remembered. |
| SNT `.traces` import | ✅ | Added to Phase 1 (not in the draft). `TracesImport`: plain or gzipped XML, no SNT code. Path id = branch id. Uses calibrated `xd/yd/zd` (or pixel × spacing), path colour (`#rrggbb(aa)` or legacy names, else type colour), radii, branch points (`startx` or `startsx`, else `startsindex`), legacy end joins (reversed), fitted paths when `usefitted`. One skeleton per frame (SNT frame 1 = BVB timepoint 0). A single frame shows at all timepoints. Fills and node values are ignored. Tested on a real SNT file (49 paths). |
| "Import traces (neurons, filaments)" button in Add Shapes | ✅ | Own tree icon (light and dark). Opens SWC, SNT `.traces` and BigTrace `.csv`. The Mesh button is back to meshes only. Drag-and-drop works for all three; a dropped `.csv` goes to traces only if it has a BigTrace header, otherwise to spots as before. |
| Skeleton icon in the data tree | ✅ | Small tree icon (light and dark), a simpler version of the Import traces icon. The group row keeps the generic shapes icon, as for meshes and spots. |
| Scene save/load through DTO / `PropertyRegistry` | ✅ | Works like other shapes. BVB's scene-state and animation files save object settings, not data (no shape's geometry is saved), so the skeleton is matched by its id when the same file is opened again or SNT re-adds it under the same name. Skeleton settings (radius scale, use radii, default radius, tube sides, node colours, render mode, line width, show nodes, node scale) are registered, so they are saved and can be keyframed in animations. Ids now reuse the lowest free number, so remove and re-add keeps the id. |

**Done when:** an SWC file, an SNT `.traces` file and a BigTrace ROI file open, show in the shapes table, and survive scene save/load. **Done.** All three open and show in the table. Scene save/load was checked with an SWC skeleton; the other formats make the same `SkeletonShape`, but were not checked separately.

## Phase 2: skeleton rendering (standalone BVB)

| Item | Status | Notes |
|---|---|---|
| 1. Centre lines (one buffer and one draw call per skeleton) | ✅ | `setSkeletonRenderMode(RENDER_LINES)`, `setLineWidth(px)` (`VisSkeletonLines`). One instance per segment, expanded on the GPU into a screen-facing quad with round antialiased ends and joins; one draw call per skeleton, and no tube mesh is built. Node colours, the colour-only recolour, transparency, the shape transform and timepoints were checked in the viewer; clipping and OIT use the same settings as the mesh, but were not checked on screen. Both settings are saved in scenes and can be keyframed. 10k branches / 200k nodes: about 30–40 ms to build and 6.4 MB, against about 140–230 ms and 143 MB for tubes. Switched in the Skeleton tab of Shapes render. |
| 2. Tubes with per-node radius (rotation-minimising frames), spheres at junctions and tips, VisMesh shading modes | ✅ | `SkeletonMeshBuilder`. One mesh per skeleton. Tube sides, radius scale, use radii and default radius are settable. |
| 3. Nodes as `VisSpots` | ✅ | `setShowNodes(true)`, `setNodeScale(k)`: a shaded sphere (with sphere depth) at every node, diameter = 2 × node radius × k (default 1.5, so they show outside the tubes). In tubes and lines mode. Node colours or the shape colour; follows `recolorSkeleton`, opacity, clipping, transform and timepoints. Changing node settings does not rebuild the tubes. Both settings are saved in scenes and can be keyframed. No colour-by-value yet (comes with item 4). Fixed in `VisSpots` along the way: GPU buffers were never freed (`releaseGPU` added, also for spots shapes), and changing colours after the first upload wrote them to the wrong attribute. |
| 4. Colour by value (LUT, min/max, gamma) and a palette by SWC type (later, optional) | 🟡 | Per-vertex ARGB is supported in `VisMesh`. The type palette (`SkeletonData.typeColor`) is applied at import (SWC, and SNT paths without their own colour). No LUT, and no switching colour mode after loading. |
| 5. Skeleton properties panel | ✅ | "Skeleton" tab in Shapes render (`SkeletonPropertiesPanel`): render (tubes or lines), node colours, radius scale, use radii, default radius (0 = auto), tube sides, line width, nodes and node scale. Works on all selected skeletons, highlights settings that differ, greys out what does not apply (sides for lines, line width for tubes, scale without nodes). Changes run on a background thread in order, so a mesh rebuild does not block the UI. Colour and surface stay in the Mesh tab; with node colours, its colour picker only sets opacity. No colour mode (by type or value) yet. When the card is narrowed, the number fields keep their width and the labels shorten, as in the Mesh tab (before, every field collapsed to a few pixels as soon as the panel was narrower than it wanted; `91d929e`). |
| Clipping, shape transform, OIT, timepoints | ✅ | Come from `MeshShape` / `VisMesh`; the line and node renderers copy the mesh's clip and transform settings every frame |
| Large coordinates (about 20,000–40,000 µm) | ✅ | Tested. Positions are computed in double precision and uploaded as floats. |

**Performance so far** (synthetic 10k branches, 200k nodes): tubes build in about 140–230 ms and take 2.5M vertices (143 MB); about a third of those vertices are spheres, so cheaper end caps would help. Lines build in about 30–40 ms and take 6.4 MB, so they are the fallback for very large scenes. Real neurons: see the MouseLight test in Phase 0.

**Done when:** the large-axon and 100-tree scenes stay interactive in tube mode and look right against the volume. **Done** (29 Dec 2026): 96 real neurons at 27 frames/s as tubes and 25 as lines, and shown in the Allen brain template. At whole-brain zoom only lines are visible, tubes are thinner than a pixel. Lines mode and node spheres can be switched in the Skeleton tab.

## Phase 3: hosted-mode API

| Item | Status | Notes |
|---|---|---|
| Add, replace and remove skeleton; thread-safe | ✅ | Beyond the draft. Covers SNT's sciview-style sync. |
| Close notification | ✅ | `Listener.bvbClosed()` and `isClosed()`. The restart's old window is ignored. |
| Shape removal in general (`removeShape(s)`, frees GPU memory) | ✅ | BVB had no removal before |
| Launch hook `BVBHost` (cards, behaviours, key bindings, hiding panels, events) | ✅ | `bvb.startBVB(title, host)` or `bvb.addBVBHost(host)`. `BVBHost.install(bvb)` runs on the Swing thread when BVB starts and again after every restart (a restart builds a new window, so the host's UI must be re-added). Helpers: `addCard`, `removeCard`, `setCardExpanded` (BVB card names in `BVBCards.CARD_*`), `getKeybindings`, `getTriggerbindings`. A host is also a `Listener`. Example: `Example008Host` (own card, ctrl T binding, hides Add volumes). |
| Events: timepoint and view changes, shape removed by the user | 🟡 | `BVBHost.timePointChanged(t)`, `viewChanged(transform copy)`. Shape removed by the user: skipped for now (18 Dec 2026), the user cannot remove shapes in BVB yet. See "BVB → SNT: events and who owns what" below. |
| Block BVB restart while tracing | ✅ | `BVBHost.getRestartBlockReason()`: non-null blocks it. `restartBVV()` then does nothing and returns false, and the BVV settings dialog (F10) shows the reason instead of opening. Decided 18 Dec 2026: no restart support for transient skeletons, so the host blocks restarts while tracing. |
| Per-branch edits (`setBranch`, `removeBranch`, `setBranchColors`, visibility, highlight) | ⬜ | Not needed for now: `replaceSkeleton` rebuilds the whole mesh, 0.4 ms for a 300-node path, 25 ms for a 54,193-node neuron (29 Dec 2026) |
| Colour-only fast path (no geometry rebuild) | ✅ | `recolorSkeleton(h, Map<branchId, argb[]>)` (also `SkeletonShape.setBranchColors`, `setBranchColor`, `SkeletonData.withBranchColors`). The mesh builder records which vertices belong to which branch node, so a recolour only refills the colour buffer and uploads it with `glBufferSubData`. Gives the same colours as a full rebuild (tested). 10k branches / 2.5M vertices: 14 ms on the CPU, versus 100 ms for a rebuild. Recolour of 8,160 branches twice a second in `Example007Tracing`: 10–14 ms per call. |
| Transient skeleton (drawn on top, not in the table, not saved) | ✅ | `addTransientSkeleton(data)`. Kept outside the shapes list, so it is not in the table, data panel or scene files. Drawn in a last pass after the transparent shapes, with the depth buffer cleared, so it shows over volumes and shapes (and is depth tested only against itself and other transient skeletons). `replaceSkeleton`, `recolorSkeleton` and `removeSkeleton` work on it. BVB restart with a transient skeleton is not supported and not tested: restarts come from the BVV properties panel, and will be blocked while tracing is in progress (see below). Growing path at 30 Hz: 0.3–0.6 ms per replace. |
| Stable host-supplied branch IDs | 🟡 | Kept in `SkeletonData` and returned by `pickSkeleton` (SNT: branch id = path id, used to branch from a clicked path). Not used for edits yet. |

**Done when:** a test harness edits one branch 30 times a second and recolours 10k branches without stalls. **Mostly:** `Example007Tracing` grows a transient path 30 times a second while recolouring an 8,160-branch forest (157k nodes) twice a second, and it runs smoothly to the eye. Frame times were not measured. Per-branch edits inside a large skeleton still rebuild the whole mesh.

## BVB → SNT: events and who owns what (proposal, to agree with Tiago)

SNT depends on BVB, never the other way round. Calls back from BVB to SNT go through listener interfaces defined in BVB, which SNT implements and registers (as `addBVBListener` already does for restart and close). BVB never knows SNT is on the other end, so the same events serve Fiji scripts or any other host.

**Proposed ownership**

- **SNT owns the data:** paths, branch structure and per-path colours, sent with `addSkeleton`, `replaceSkeleton` and `recolorSkeleton`. Colours changed by the user in BVB are temporary: the next sync from SNT overwrites them.
- **BVB owns the display style:** tubes or lines, radius scale, use radii, tube sides, line width, nodes, shading. SNT can set a starting style through the same setters (for example from SNT's preferences); after that the user changes it in BVB's Skeleton tab.

**Events SNT needs, roughly in order of importance**

| Event | Why | Status |
|---|---|---|
| BVB closed, BVB restarted | SNT drops or re-adds its handles | ✅ `Listener.bvbClosed()`, `bvbRestarted()` |
| Shape removed by the user | Otherwise SNT keeps a dead handle and re-adds the skeleton on the next sync. All removals go through `bvb.removeShapes`, so it is a one-place hook. | ⏸ Skipped for now: BVB has no way for the user to remove shapes yet |
| Pick: skeleton, branch id, node (and volume point) | Click a branch in BVB, select the path in SNT (Phase 4) | ✅ as calls rather than events: `pickSkeleton`, `pickVolume`; SNT listens to the canvas itself (`BvbTracer`): it selects a path by clicking it (SNT `67a6238c`) and the nearest one with G (`pickNearestSkeleton`, BVB `a813c17`, SNT `ab5c2f67`). |
| Timepoint changed | SNT's stream viewer follows BVB's slider (in image mode the sliders are independent) | ✅ `BVBHost.timePointChanged` |
| View changed | Only if SNT needs it | ✅ `BVBHost.viewChanged` (every frame while dragging) |
| Display setting changed (shape, property name, new value) | Only if SNT shows or saves the style. One generic event covers every setting, using the names already in `PropertyRegistry` (`skel_renderMode`, `skel_lineWidth`, …). Needs a central place where panels change settings; today they call the setters directly. | ⬜ |

**Rules**

- Fire only when a value really changes, so a value SNT sets in response does not bounce back and forth.
- Each callback documents its thread: the Swing thread for user actions (as `bvbClosed` does).
- Events about transient skeletons are not needed (they are SNT's own, not in BVB's UI).

## Phase 3b: shared data loading

BVB opens and displays the image; SNT reads the same pixels for tracing.

| Item | Status | Notes |
|---|---|---|
| Open a path or URI without dialogs | ✅ | `bvb.openData(location)` (`DataOpener`) returns the SpimData and the BVV sources (one per channel). BDV XML (or the `.h5` next to it), OME-Zarr (local folder, `file:`, http(s), s3), N5, anything else through Bio-Formats. OME-Zarr goes through the OME-Zarr plugin (zarr-java) when it is installed and the BVB setting does not ask for N5Reader, otherwise through the N5 libraries. An N5/Zarr container with several images gives an error listing their paths; add one to the location (`brain.n5/setup0`). Reads metadata on the calling thread (call it from a background thread), adds the sources on the Swing thread and waits. |
| Pixel accessor | ✅ | `getSourceRAI(src, t, level)` (non-volatile: reading waits for the data), `getSourceTransform(src, t, level)` (voxel to world, includes calibration and BVB's Transform card), `getVoxelSize`, `getNumLevels`, `getSpimSource`. Example: `Example009OpenData` copies a 65³ region around a world point (BDV example: 200 ms). |
| One cache | ✅ (chunked formats) | For OME-Zarr, N5 and BDV HDF5 the accessor reads through the same memory cache the viewer streams from (second read of a 128×128×64 region: 168 → 43 ms). Images that are not chunked (TIF through Bio-Formats, or sources SNT passes in that are not cell images) get a second cache of their own in BVB. |
| SNT passing a `SpimData` or sources | ✅ (existing) | `addSpimData`, `addSourcesList`. Same cache only if they are cell images of a type BVV shows. Used by Phase 5a: SNT's own image goes through `addImagePlus`, stream-mode sources through `addSourcesList` (shared, so one cache). |
| Tests | ✅ | `DataOpenerTest` writes small OME-Zarr and N5 files and checks the image is found, pixels and transforms (all levels exist, coarser levels have bigger voxels), the several-images error and bad locations. Checked in the app: OME-Zarr (zarr-java), N5, TIF, `file:` URI and the BDV example all open and give the right pixels and world coordinates. Remote: an OME-Zarr over https opens (see the MouseLight test in Phase 0); `s3://` addresses not tested. |
| Phase 0 comparison (same OME-Zarr in SNT's and BVB's stacks) | ⬜ | Needs SNT |

Fixed on the way: OME-Zarr without a name in its metadata showed an empty name in the data tree; it now gets its folder name.

**Open point:** the transform from BVB's pixel accessor includes BVB's manual transform (Transform card), so a host that traces on those pixels lines up with what is shown. SNT does not: it searches its own image, which is not moved, so tracing goes wrong on a volume moved in BVB (tested 29 Dec 2026, see point 5 for Tiago). Skeletons are not moved with a volume either. SNT should probably block the Transform card, at least while tracing (or BVB could apply the volume's transform to attached skeletons later).

## Phase 5a: SNT `Bvb` viewer, display and sync (SNT side, before picking) ✅

A BVB viewer in SNT that shows SNT's image and paths and stays up to date as they change in SNT. No clicking in BVB yet: tracing still happens in SNT's own viewers.

Started 18 Dec 2026 in a local SNT fork (`/home/eugene/workspace/SNT`, branch `BVBintegration`, from `ekatrukha/SNT`). Builds with Maven (JDK 21). **Tested** 18 Dec 2026 with `OP_1.tif` and `OP_1.traces` (49 paths, one tree): "Open BVB" in the 3D tab opens BVB in about 8 s with the image and the arbor; the tubes lie exactly on the neuron in the volume; selecting paths recolours them, deleting a path and changing a path colour update BVB through `updateAllViewers()`, and BVB's "Sync with SNT" button works.

Notes from testing:

- SNT has to run with `--add-opens=java.base/java.lang=ALL-UNNAMED` outside Fiji (ImageJ patcher on Java 21).
- Eclipse's compiler (ECJ 3.43) rejected two lines of SNT that javac accepts: `case (A), (B) ->` in `SNTUI`, and `showImgPlus(Collections.singletonList((ImgPlus) img))` in `Bvv`. Eclipse then wrote classes with "Unresolved compilation problems" into `target/classes`. Fixed in the fork (`32a40b4a`); all of SNT now compiles with ECJ and with Maven.
- SNT pins FlatLaf 3.8 (pom-scijava has 3.5.1). FlatLaf 3.8 changed `FlatSliderUI.paintThumb(...)`, so bvv-playground 0.6.5's range slider threw `NoSuchMethodError` when BVB's source brightness slider was painted inside SNT. Fixed in bvv-playground 0.6.6 (thumbs painted through FlatLaf's own `paintThumb(Graphics)`, which works with 3.5 and 3.8); BVB uses 0.6.6 (`9563aa0`). Every other FlatLaf call in bvv-playground and BVB was checked against 3.8.
- Rechecked 22 Dec 2026 with bvv-playground 0.6.6: BVB's Sources and Sources render panels paint under SNT's FlatLaf Light, sync still works.

| Item | Status | Notes |
|---|---|---|
| `sc.fiji.snt.viewer.Bvb` (SNT) | ✅ | A light class of its own, modelled on `SciViewSNT`, not an `AbstractBigViewer` (that class is ~6,000 lines tied to `bvv.core` types). Launches BVB as a host (`startBVB(title, host)`); the host adds an "SNT" card with a "Sync with SNT" button. Standalone use for scripts: `new Bvb()`, `addTree`, `removeTree`. |
| Image | ✅ | `showSNTImage()` adds SNT's `ImagePlus` (`addImagePlus`, all channels and frames); `showImage(path or URI)` uses `openData`; `getImageSources()` gives the BVB sources (for `getSourceRAI`). Stream mode: see its row below. |
| Paths → skeletons | ✅ | `toSkeletonData(paths)`: one branch per path (id = `Path.getID()`), joined to its parent at the branch point (the fitted or unfitted parent, whichever is in use), node radii, SWC type. One BVB skeleton per tree (`PathAndFillManager.getTrees()`, which picks fitted versions), one per tree and frame for time-lapse images (`setTimePoint`). `syncPathManagerList()` adds new trees, rebuilds changed ones, removes deleted ones. |
| Colours | ✅ | As SNT's BVV overlay: custom path colour, otherwise the selected/deselected path colour; node colours win. A tree whose geometry did not change (hash of nodes, radii, joins) is only recoloured (`recolorSkeleton`). |
| Sync trigger | ✅ | `SNT.updateNonTracingViewers()` (called by `updateAllViewers()`) and `updateTracingViewers()` (selection and display options) ask BVB to sync when its window is open (`requestSync()`, coalesced). |
| 3D tab row | ✅ | "BigVolumeBrowser:" section under Big Volume Viewer, with BVB's logo (`gui/bvb-logo.svg`, redrawn from BVB's PNG; its box has the BDV logo's proportions, so the text lines up with the BDV and BVV rows; the description is kept to three lines like theirs, since SNT draws the logo three lines high), "Open BVB" (asks to enable the BVB integration if missing; opens BVB, adds the image and the paths) and "Sync Changes". |
| Bookmarks and annotations → spots | ✅ (SNT `b7a4d19d`) | SNT's Bookmarks tab (the BVV viewer calls them "markers") is shown as a `Spots` layer, "SNT bookmarks": colour (yellow if unset), radius (default five times the smallest voxel size), one shape per frame for time-lapse images. It follows the tab through a change listener (coalesced, about 0.1 s). Needed a small public accessor in SNT's `BookmarkManager` (`Marker` record, `getMarkers()`, `add/removeChangeListener`), since its `Bookmark` class is package-private. Scripts get named layers like the BVV annotation overlay: `setAnnotations(name, points, radius, color)` (or per-point radii, colours and frames), `removeAnnotations(name)`, `getAnnotations()`. `sync()` syncs paths and bookmarks; both sync buttons use it. Tested 22 Dec 2026 with `OP_1`: bookmarks added before and after opening BVB, a custom colour and size, clearing the tab, a 49-point script layer. Not shown yet: detector seeds and tracing highlights (Phase 5b). |
| Timepoints | ✅ (SNT `8ac644dd`, changed 29 Dec 2026) | **Now:** in image mode the time sliders of BVB and SNT's image window are independent, as with SNT's BVV viewer (the link twitched when dragging fast, and SNT's own frame did not follow it). BVB opens at the image window's frame, and a path is traced on the frame BVB shows (see "Fixes from the manual test" in Phase 5b). The stream mode link is kept. **First version, removed:** two-way link for time-lapse images, through the T slider of SNT's image window: moving it moves BVB's time slider (ImageJ `ImageListener`), and moving BVB's slider moves it (`BVBHost.timePointChanged` → `ImagePlus.setT`), as if the user did it. SNT's frame for tracing still changes the SNT way (starting a path at that frame, or "Change C,T"). Both sides check the current value first, so they do not loop. BVB opens at the image window's frame. Paths and bookmarks show only at their own frame when SNT's "Only active C/T position" is on, otherwise at all timepoints (see the display options row). Tested 22 Dec 2026 with a 3-frame image made from `OP_1`: image T 3 → BVB t 2, BVB t 1 → image T 2, image T 1 → BVB t 0. In stream mode the link is with SNT's stream viewer (see its row below). |
| Close and restart | ✅ BVB side | Host clears its skeleton list when BVB closes; "Open BVB" reopens it |
| BVB on SNT's classpath | ✅ local | `bigvolumebrowser` 0.2.5-SNAPSHOT as an `<optional>` dependency in SNT's `pom.xml`, installed locally with `mvn install` from this branch (it brings bvv-playground 0.6.6). At runtime it is used only if `Integration.BVB` is available (SNT already had that entry). Before SNT can merge this, BVB needs a release that SNT can pin. |
| Stream mode | ✅ (SNT `a3ae3782`) | `showSNTImage()` → `showStreamedData()`: the sources of SNT's stream viewer (BVV or BDV, `getActiveBigViewer()`) are added to BVB with `addSourcesList` (one call per pixel type), with their colours and display ranges. The `Source` objects are shared: same transforms (paths line up as in SNT's viewer), all resolution levels, and N5/Zarr cell caches reused, so nothing is loaded twice. Timepoints are linked both ways with that viewer (its `ViewerState` listener ↔ `BVBHost.timePointChanged`); SNT's frame follows the viewer as usual. Paths are split per frame when the viewer has several timepoints. No SNT change outside `Bvb` (same package as the viewer). Tested 22 Dec 2026: a 3-frame OME-Zarr made from `OP_1`, opened with SNT's big data loader (BVV, tracing on): one source with 4 levels and 3 timepoints in BVB, arbor on the neuron; SNT viewer t 2 → BVB t 2 (SNT frame 3), BVB t 1 → SNT viewer t 1 (SNT frame 2). Not tested: BDV as the stream viewer, several channels, remote data. |
| Path Manager display options | ✅ (SNT `eb35b120`) | As in SNT's BVV viewer: a tree isolated in the Path Manager ("Hide others") hides the other trees; "Only active C/T position" shows paths and bookmarks only at their own frame (otherwise at all timepoints). Also "Only selected paths", which BVV ignores (SNT's canvas and legacy 3D viewer respect it). Selection and option changes reach SNT's viewers only through `updateTracingViewers`, so real Path Manager selections did not recolour BVB until now: BVB now syncs from there too, through `Bvb.requestSync()`, one sync for a burst of requests. Tested 22 Dec 2026 with a 3-frame image: selecting 5 paths recolours without a rebuild, only selected shows 5 of 49 branches, isolating another tree hides the arbor, the C/T option moves the arbor and a bookmark between per-frame and all timepoints. |

**Done when:** SNT opens an image and its traces in BVB, and adding, deleting, editing and recolouring paths in SNT, and changing the timepoint, show up in BVB. **Done** (22 Dec 2026), for images and stream mode, tested with `OP_1` (single frame, 3 frames, and a 3-frame OME-Zarr). Not tested: BDV as the stream viewer, several channels, remote data, large reconstructions.

**Who writes it:** the SNT code (`Bvb` viewer, `Tree`/`Path` → `SkeletonData`) lives in SNT, which is GPL. Written in Eugene's SNT fork (`BVBintegration`) for Tiago to review or take over. BVB's side needed only bvv-playground 0.6.6 (FlatLaf 3.8 slider).

## Phase 4: picking (after Phase 5a)

✅ Done on the BVB side (24 Dec 2026), except locking SNT's data.

| Item | Status | Notes |
|---|---|---|
| Click ray | ✅ (BVB `f65bf94`) | `CanvasSelection.findClickRayEnds(bvb, point, withViewerTransform)`: near and far ends of the ray at a canvas point (event coordinates, not only the live mouse). Fixed on the way: the ray was sized by the whole viewer panel, which also holds the time slider, so clicks landed off in y when the slider shows; it now uses the canvas. Other code still uses the panel size (`BVBActions` centring, `CenterZoomBVV`, `VisQuadBG`); to check. |
| Ray to volume | ✅ (BVB `f65bf94`) | Package `bvb.picking`, ported from BigTrace's `findPointLocationFromClick` and generalised to several volumes: each source in its own voxel space (calibration, mipmap transform, Transform card), with its own render type, alpha range and clipping. `RenderSettings` (opacity as in the shader), `ClipRegion` (both clip modes: show inside / show outside), `RaySegment` (ray–box intersection: the visible parts of a ray are the ray inside the volume box, intersected with the clip box or minus it), `RayCaster` (one method per render type: brightest voxel, volumetric compositing until opaque, first voxel at the surface threshold), `LocalMaximum` (snap to the brightest voxel within a radius), `VolumePicker` (rays through a window around the click, cast, choose, refine). Options: window (default 5 px half size, as in BigTrace), resolution level searched (refined at full resolution), refine radius (3 voxels). Changes from BigTrace: rays that miss are skipped instead of failing the click; a volumetric ray that never becomes opaque takes the voxel adding most opacity, and a nearly transparent one hits nothing; surface mode added. `VolumePickerTest` (9 tests: three render types, both clip modes, a moved clip box, anisotropic and moved volume, the click window, coarse level). `Example010Picking`: P puts a spot where the mouse points. Tried on `t1-head` in BVB: picks in all three modes and with both clip modes are where expected, 11 ms per click. |
| `pickVolume` API | ✅ (BVB `f65bf94`) | `bvb.pickVolume(canvasPoint, source)` → `VolumePick` (source, timepoint, world and voxel position, value, depth); source null picks every visible volume and returns the one closest to the viewer. `getVolumePicker()` for the options, `getAllSources()`. |
| "Click in 3D" card | ✅ (BVB `f65bf94`), hidden | Hidden by default since 24 Dec 2026 (a host can show it: `bvb.showClickIn3DCard(expanded)`). A card, like SNT's BVV viewer puts its toolbars in cards ("SNT Controls"): one options button (new `click3d.png` icon, light and dark) with a menu in four sections, and a two-line summary of the choice. Land on: closest visible volume, or the volume selected in BVB (closest if none is). Click area: 1, 11 or 21 px. Snap to brightest voxel: off, 3 or 6 voxels. Speed: precise (full resolution) or fast (per source, the finest level at most 512 voxels along any axis, then refined at full resolution). Saved in ImageJ's preferences (`BVB.nClickHalfArea`, `nClickSnapRadius`, `bClickSelectedOnly`, `bClickFast`). Named "Click in 3D" rather than "Picking", which is a developer's word; the code keeps `bvb.picking` and `pickVolume`. Tried in BVB: the menu changes the picker and the saved settings. |
| Ray to skeleton | ✅ | `bvb.pickSkeleton(canvasPoint)` → `SkeletonPick` (shape, branch id, node, the segment hit and how far along it, world point on the centre line, distance in pixels, on the drawn shape or only near it, depth). Done on the screen rather than in 3D: nodes are projected to the canvas (`ScreenProjection`, `ViewerProjection` for BVB's viewer) and the click is compared with each segment, the join to the parent branch and the node spheres, in pixels. A click on the drawn tube (its radius as drawn: `SkeletonShape.getDrawnRadii()`), line (half its width) or node sphere is a hit; within the tolerance (5 px) of the centre line a near hit, so thin lines are easy to click. Hits beat near hits, then the closest to the viewer wins. Only listed skeletons (not transient), visible, at the current timepoint, outside their clipping. `SkeletonPickerTest` (9 tests; the segment and fraction since `16590bd`). `bvb.pickNearestSkeleton(canvasPoint)` (28 Dec 2026, BVB `a813c17`): the skeleton nearest to a point on the screen, however far (`SkeletonPicker.pickNearest`: a drawn shape under the point first, then the smallest gap to the drawn outline, then the closest to the viewer), for SNT's G key. In BVB: a click at a node's projected position returns that node, and the click ray passes within 0.1–0.15 units of it (pixel rounding). `Example010Picking`: K over a skeleton turns the branch red. |
| SNT data locked in BVB | ⬜ | "Host-owned" flag on SNT's sources and shapes: Transform and Remove disabled with the host's reason (like the restart block); display settings stay free. With it, SNT's own icon on its data-tree entries, passed in by SNT (`addImagePlus` and shape groups need an icon argument). |

Compared with SNT's BVV viewer, which uses maximum intensity only: it picks the active source if visible (else all visible ones), searches near the focal plane first and widens, runs coarse to fine within a time budget (100 ms), and needs a minimum normalised intensity (0.2) to accept a peak. Worth considering for big data: a time budget and coarse-to-fine by default.

## Phase 5b: interactive tracing in the BVB viewer (SNT side, after picking)

✅ Built in the SNT fork (first version `a417ea92`, 24 Dec 2026, to `6d1538cc`, 29 Dec 2026): `sc.fiji.snt.viewer.BvbTracer` (about 960 lines) with small helper classes for the menu, settings, preview, trace box, centering and zoom, shown in SNT's "SNT" card in BVB. Tested by hand on bigger images (29 Dec 2026); the bugs are fixed and the suggested improvements are in. The zoom when a path starts is tested by hand too.

| Item | Status | Notes |
|---|---|---|
| Tracing controls in the SNT card | ✅ | Laid out like SNT's BVV "SNT Controls" card (27 Dec 2026, SNT `70940763`): a flat toolbar with the three mode buttons (No tracing: hand, Manual: pen, Interactive: route; icons 20% larger than in SNT's BVV toolbar, to match BVB's own icons) and the sync button (SNT's two-arrows icon, replaces the "Sync with SNT" text button) on the right; below, a row with Undo, Finish, Discard, a status bar (moves while A* searches; the full message in its tooltip) and Cancel search. |
| Click to trace | ✅ | Left click on BVB's canvas (not a drag: under 4 px of movement), picked off the Swing thread with `bvb.pickVolume` on SNT's tracing channel (its BVB source, else any visible volume). First click starts a path; next clicks trace a segment with `snt.autoTrace` (A*, with progress and cancel) or `snt.manualTrace`; double-click finishes and adds the path to the Path Manager (one click only: a single-point soma). Ignored while SNT is paused, tracing is paused, or SNT is loading or saving. |
| Branching | ✅ | Alt+click on a path starts the new path from it: `bvb.pickSkeleton` gives the branch id (= path id), the segment and how far along it the click is; the parent path gets selected. Between two nodes, a node is inserted into the parent there and becomes the fork point (as SNT's BVV viewer does), so branches start where you click even on paths with sparse nodes; within 5% of a node, that node is used. `Path.insertNode` keeps the parent's other branches on their nodes. Tested (27 Dec 2026, SNT `66a9566a`) on a three-node straight path with a branch at its middle node: Alt+click 40% along the first segment inserted a node 0.4 µm from the aimed point, the new branch's parent is that path at the new node, the existing branch stayed on its node; an Alt+click at a node inserted nothing. |
| Selecting paths | ✅ | With "No tracing" on: a click on a path selects it (`bvb.pickSkeleton`, branch id = path id), Shift+click adds it to the selection or removes it if selected; a click beside the paths leaves the selection (it may end a rotation), a drag never selects. The Path Manager and BVB's colours follow, as for any selection in SNT. SNT's BVV viewer has no click selection; it uses G / Shift+G / Alt+G / Shift+Alt+G (select, add, deselect last, deselect all the path nearest the cursor). Tested (27 Dec 2026, SNT `67a6238c`): click, Shift+click a second path, Shift+click the first again, click beside, click a third, drag, and a click in manual tracing (traces, does not select). |
| Continue extending | ✅ | Tape button in the card's second row (SNT's icon for "Continue Extending"), with one path selected in SNT and a tracing mode on: the next clicks trace on from the path's last node, as in SNT's image canvas (SNT's BVV viewer instead needs the first click near the path's end). The traced segments are kept apart until the path is finished, then appended to the selected path (`Path.add`, which skips the repeated end node), so Undo and Discard leave the path as it was; undoing every segment goes back to its end. Tested (27 Dec 2026, SNT `fb4c85fe`): Path 4 extended by a manual segment (16 → 17 nodes, no new path, still selected); undo back to its end; extend then discard left it unchanged; messages without a tracing mode or a selected path. |
| Path in progress | ✅ | A thin cyan transient skeleton (radius one voxel: traced segments have no radii, and BVB's automatic radius made a long manual segment a fat tube; fixed 27 Dec 2026, SNT `fb4c85fe`), updated after each segment, undo and discard. BVB restarts are blocked while it exists (`getRestartBlockReason`). |
| Tested | ✅ | OP_1 in SNT, clicks sent to BVB's canvas: two clicks on path 3's ends gave a 7-node A* path (new tree, "Arbor 2" in BVB's data tree); Alt+click on path 11 then a click gave a branch whose parent is path 11; discard cleared the path in progress. |
| Keys | ✅ | As SNT's image canvas and BVV viewer: **Z** and **Ctrl+Z** (Cmd+Z on macOS) undo the last segment. With BVB opened from SNT, Ctrl+Z no longer rotates the view about its Z axis (BVB's own key; the Transform card still rotates, and Ctrl+X/Ctrl+Y are unchanged); plain Z still also picks the axis of the arrow keys. Decided with the user 28 Dec 2026. **Enter** finishes the path and **Esc** discards it; with no path in progress they go on to BVB's own keys (Esc ends BVB's manual transform mode). **G** selects the path nearest the mouse on the screen, however far (`bvb.pickNearestSkeleton`, as SNT's BVV viewer finds the nearest path without a limit), **Shift+G** adds it, **Alt+G** deselects the path selected last, **Shift+Alt+G** deselects all; in every mode. **Space** tapped toggles between "No tracing" and the last tracing mode (interactive at first, as in SNT's BDV and BVV viewers; before 29 Dec 2026: manual), held (over 200 ms, as BVV) pauses tracing until released; neither discards the path in progress, so clicks select paths meanwhile and tracing goes on after. The hand button still discards it. Installed in BVB's key bindings (`bvb.getKeybindings()`, id "snt"), removed on detach; ignored while a text field has the focus (or the key event comes from one). Tested (27 Dec 2026, SNT `e99d41a4`): tap on/off, Z, Ctrl+Z (rotates, no undo), select while off and while held, key repeat during a hold, the last mode (interactive) coming back. Ctrl+Z tested 28 Dec 2026 (SNT `de8c3412`): undoes, never rotates (also with no path in progress), Ctrl+X still rotates. Enter, Esc and G tested 28 Dec 2026 (SNT `ab5c2f67`): Enter added the path (49 → 50), Esc discarded one; T then Esc while tracing discarded the path and left BVB's manual transform on, the next Esc turned it off; G from the top-left corner and Shift+G from the bottom selected the paths nearest by centre line (Path 14, 255 px; Path 1, 229 px), Shift+G on Path 11 added it, Alt+G removed it, Shift+Alt+G cleared all; in a focused text field, typing G types a "g", and Esc and Shift+Alt+G change nothing. In one run of two, Alt+G removed Path 1 instead of Path 11 (fixed in `92b5ffd0`). |
| Right-click menu | ✅ | New class `BvbMenu` (SNT fork): a right click without moving opens it (a right drag still pans BVB's view). The items of SNT's BVV viewer menu (`BigViewerMenu`) that BVB can do, with SNT's shared labels, icons and keys (`ContextMenuCommand`), acting at the point the menu was opened at: Grab Nearest Path, Add Nearest Path to Selection, Deselect Last Path, Select None; Bookmark Cursor Position (on the volume, into SNT's Bookmarks tab; not for streamed data, where SNT's BVV viewer uses its own markers); Sholl Analysis at Nearest Node (of the selected paths, else of the path nearest on the screen); Continue Extending <path>; Fork at Nearest Node (as Alt+click there); Undo Last Segment, Finish Path, Discard Path (BVV's menu has no Discard); Pause Tracing, Pause SNT (everything else disabled while SNT is paused, as BVV). Left out, as they have no BVB equivalent: the crop-only items, Hide Paths (H), Path Orientation (O), Edit Mode. SNT `314fcb8e`. Tested (28 Dec 2026): a right drag opens no menu; items enabled by state (no tracing, a selected path, a path in progress, SNT paused); Grab selected Path 11; a bookmark added (0 → 1); Continue Extending Path 11 (52 → 53 nodes, no new path); Fork on Path 4, Undo, Finish (Path 50, parent Path 4); Discard; Select None; Pause and resume SNT; Sholl started at node 25 of Path 11. |
| Scripted session on bigger images | ✅ (28 Dec 2026) | Driven by a harness (clicks, keys and the menu sent to BVB's canvas, the view rotated between clicks, as a user would), in two modes. **Image mode:** Niels' `KO_01.xml_crop.tif` (794 × 550 × 200, 16-bit, microtubules), targets from bright maxima of the image. **Stream mode:** Niels' `Ko_4.xml` (BDV HDF5, 2869 × 2869 × 185, 5 levels), targets from its BigTrace traces 1 and 163. Each run: a main path of 8–10 clicks with a Z undo, Enter; an Alt+click branch of 3–5 clicks, Enter; Continue Extending from the menu, Finish; a path discarded with Esc; recoloured by path length (path colours) and by Z (node colours). All steps worked. Segment times: image mode median 186 ms (110 ms – 4.3 s); stream mode median 0.7–1.3 s, first click 1–2.7 s (loading). Traced paths lie on the filaments: mean intensity 400–475 along them against 17–25 for random voxels nearby; in stream mode half of the main path's nodes are within 0.4 µm of the BigTrace trace. |
| Found in the session | ✅ fixed (28 Dec 2026, SNT `6512dab0`, BVB `f2cd01d`) | 1. **Finished paths can't be seen on a bright volume.** A*-traced paths have no radii, so BVB's automatic radius (half the node spacing, 0.06 µm here) makes tubes thinner than the filament they follow, and the volume hides them. A default radius of 3 voxels, or lines mode, shows them well (checked). SNT's `Bvb` could set a default radius for paths without radii (as it already does for the path in progress). 2. **A branch can start far from its parent.** As in SNT's BVV viewer, the branch's first node is the volume picked under the Alt+click, joined to the fork point on the parent. In dense data the pick can land on another filament deeper along the ray (36.5 µm away in one run): a long straight join, then slow segments (22–88 s) and a branch off its trace (median 13 µm). Starting the branch at the fork point itself would avoid it. 3. **A click can land on another filament in depth** (2 of 15 clicks 13–23 µm off the target, after a rotation): the segment then detours (10–88 s, the main path 200 µm long where its trace is 128 µm). This is the open point on the click position (SNT's BVV viewer searches near the focal plane first). For a path in progress, preferring the hit nearest the previous node may help. 4. **Image mode, 16-bit:** BVB uses the ImagePlus display range, 0–65535 for this TIFF, so the volume looks black; SNT's BVV viewer sets its tracing source's range from SNT's image statistics. 5. An Alt+click right after Enter (0.7 s, on a slow run) found no path: BVB gets the finished path only with the next sync. |
| Fixes | ✅ (SNT `6512dab0`, BVB `f2cd01d`) | 1. SNT's `Bvb` gives trees with paths without radii a default tube radius of three voxels (`get/setDefaultPathRadius`; BVB's Skeleton tab still changes it). 2. An Alt+click branch starts at its fork point on the parent; the volume behind the click is not used. 3. **BVB:** `bvb.pickVolume(point, source, near)` lands, where a click crosses several bright structures, on the one nearest in depth to a point: for maximum intensity among the local maxima along the click rays at least half as bright as the brightest (from the darkest sample), for surface among the entries into it (`VolumePicker.PEAK_FRACTION`, `RayCaster.candidates`; 3 new tests in `VolumePickerTest`, 12 pass). SNT's clicks that continue a path pass its last node. 4. A 16-bit image whose display range is the whole 0–65535 shows its data's min–max (0–1454 for KO_01). 5. Picking a path (fork, select, G) first waits for a requested sync (`Bvb.awaitPathSync`, at most 3 s). **Rerun:** both sessions pass every step; the Alt+click now comes right after Enter, with no wait, and finds the path. Stream mode before → after: main path 200.7 → 155.9 µm for 128 µm between its targets, 69 % → 94 % of its nodes within 1 µm of the BigTrace trace (max 11.9 → 3.7 µm), the branch starts on its parent (36.5 → 0.2 µm), branch median distance to its trace 13 → 1.3 µm, slowest segment 88 s → 0.97 s, median 0.52 s. Paths visible on the bright volume in both modes; the KO_01 volume visible without adjusting. OP_1 menu and key tests unchanged. |
| Manual test | ✅ (29 Dec 2026) | Done by Eugene with the checklist `SNT_MANUAL_TEST.md`. The file is removed now; it is in the git history with the feedback (`git show 3f7b9a1:SNT_MANUAL_TEST.md`). All its points are done, see the rows below. Holding Space to pause tracing stays, as in SNT's BVV viewer. |
| Fixes from the manual test | ✅ (29 Dec 2026, SNT `6f2bb8b4`, `92b5ffd0`, `a625067e`, `fd4299df`, BVB `15fda7f`) | 1. **Time-lapse:** a path is traced on the frame BVB shows and carries that frame (`BvbFrameLoader`, image and stream mode). Extending a path goes to its frame; a click while BVB shows another frame than the path's is refused with a message. 2. **Wrong pixels in a time-lapse TIFF:** SNT's `ImgUtils.impToRealRai5d` swapped Z and T for single-channel time-lapses, so SNT searched an XYT block instead of a volume. Not specific to BVB; new test `ImgUtilsTest`. 3. **Double-click** adds a last segment and finishes the path, as in SNT's other viewers; Enter finishes without adding one. (Between `fd4299df` and `f6fa58fd` it did not add the segment; taken back 29 Dec 2026.) 4. **Alt+G** deselects in the order of selection (`PathManagerUI.setSelectedPaths` applies a selection as one change). 5. **Cancelling a search** logs no exception, and tracing goes on from the last good node. 6. **BVB restart:** no error, and bounding boxes stay off. Tested with clicks sent to BVB's canvas on `timelapse16bit` as a TIFF, as a stream (BVB as viewer) and as a single frame: all checks pass; the SNT code from before the fixes fails 21 of them on the TIFF. Then tested by hand by Eugene: works. |
| Small improvements from the manual test | ✅ (29 Dec 2026, BVB `29ae6a4`, SNT `6d1538cc`) | 1. BVB's "Add volumes" and "Add shapes" cards are collapsed when SNT opens BVB (and after a restart), so the SNT card is in view. 2. Volumes start with both gammas (colours and opacity) at 2.0. 3. New class `BvbTracingPreview` draws the path in progress: a thin tube (radius one voxel) and a spot (radius three voxels, was one) at the point the path goes on from; the click being traced gets its own spot at once, which goes when the search is cancelled or fails. 4. Found on the way: BVB lost the gammas and the opacity range on a restart (`BVVSourceSettings`); `Bvb.getImageSources()` returned the sources from before a restart, so clicks ignored later changes of clipping or render mode; after undoing the only segment, click + double-click made a single point. All fixed. Tested by scripted clicks on `timelapse16bit`, image and stream mode. Then tried by hand by Eugene: works. |
| Settings button | ✅ (29 Dec 2026, BVB `29ae6a4`, SNT `6d1538cc`, `f6fa58fd`) | SNT's sliders icon, left of sync, opens a small dialog (`BvbSettingsDialog`) that stays open while tracing; changes show at once and are remembered between sessions (`BvbSettings`, in SNT's preferences). **Draw paths as** tubes (default) or lines (29 Dec 2026): for all trees shown and new ones; a tree changed in BVB's Skeleton tab keeps its own choice until this setting changes; the path in progress is drawn the same way, on top of the image; finished paths are part of the 3D scene, so a bright, thick structure hides a line inside it; **Path radius** in voxels (3) for paths without radii, with lines the same number is the **Line width** in pixels ("Use the radii" is then greyed out), on all trees shown and new ones; **Use the radii of paths that have them** (on); **Click spot radius** in voxels (3); **Center view on click**: Never, When Needed (default since 29 Dec 2026, SNT `f03aef4b`; before: Never), Every Click, the choices of SNT's BVV viewer (`RecenterStrategy`). Zoom and rotation stay. "When Needed" differs from BVV's: outside the middle half of the canvas, or more than 15 voxels from the focal plane (BVB's picking does not need the focal plane, but the view rotates about it). Clicks while the view moves are ignored (`BvbCentering`). Tested by scripted clicks on `timelapse16bit`, image and stream mode, also after a BVB restart. |
| Trace box | ✅ (29 Dec 2026, SNT `6d1538cc`) | In the settings dialog, on by default (29 Dec 2026, SNT `f03aef4b`; before: off), 100 voxels along each axis. While a path is in progress, all channels of SNT's image are clipped to a box around its last node, cut at the borders of the volume (`BvbTraceBox`); it follows each segment, and undo. Clicks land only inside it, as picking respects clipping; paths are not clipped. Uses BVB's own clipping, so the Clipping card shows it and its "Box" checkbox draws the outline. When the path is finished or discarded, the clipping from before comes back, unless it was changed in the Clipping card meanwhile. Tested by scripted clicks on `timelapse16bit` (image and stream mode), `2ch` and a crop of KO_01. |
| Zoom when a path starts | ✅ (29 Dec 2026, BVB `29ae6a4`, SNT `6d1538cc`) | "Zoom to it when a path starts" in the settings dialog, on by default (29 Dec 2026, SNT `f03aef4b`; before: off). The first click of a path (also a fork, or "Continue extending") zooms in until the trace region fills about 60% of the canvas, never out; finish and discard go back to the view from before (`BvbTracingZoom`), as BigTrace does. In between the zoom is the user's: clicks only move the view, with "Never" centring acting as "When Needed". The region size is shared with the trace box ("Trace region"), now two separate options. Tested by scripted clicks and by hand (29 Dec 2026). |
| Zoom in under the cursor (BVB) | ✅ (29 Dec 2026, BVB `29ae6a4`) | BVB's own, as in BigTrace: **D** zooms in on the voxel under the cursor (`ZoomInUnderCursor`, with BVB's picking) until a cube of 150 voxels fills the "Screen fraction on zoom/focus". Optionally clips all visible volumes to the cube; **X** brings back the clipping from before, X again turns off all clipping (volumes and shapes; their boxes are kept). Settings in F9. Volumes only, shapes are ignored for now (decided with Eugene). Tested by script on `2ch` and a crop of KO_01, and by hand (29 Dec 2026). |
| Clipping after a restart | ✅ (29 Dec 2026, BVB `29ae6a4`) | BVB lost the clipping of volumes, and their position from the Transform card, when it restarted. Both are now saved and restored with the other source settings (`BVVSourceSettings`); shapes kept theirs already. Tested in BVB alone (two restarts, shown inside and outside, rotated box, moved volume) and in SNT. |
| Restart with spots | ✅ (29 Dec 2026, BVB `f010027`) | BVB froze when it restarted with spots loaded (an older bug): `VisSpots.reload()` kept the buffers of the closed window. They are now made anew, as in the other shapes. Tested with spots of one size, individual sizes and individual colors, three restarts, with and without multisampling. |
| Order of volumes after a restart | ✅ (29 Dec 2026, BVB `29ae6a4`) | BVB reloads the volumes in the order of its list (`DataTreeModel.getAllSpimData()`), not of an unordered map. The last volume is selected after a restart, as before when loading; shapes come after the volumes. |

Remaining from the original outline:

- ⏸ Not done, replaced by a new class (`BvbTracer`); whether to refactor instead is an open point for Tiago. One small refactor in SNT first: `AbstractTracer.ensurePathOverlay()` / `ensureTracingOverlay()` return the concrete `Bvv.PathOverlay` / `Bvv.AnnotationOverlay` types; replace them with interfaces so a BVB version can be plugged in.
- ✅ `resolveClickWorldPosition` → `pickVolume`; node and path selection → `pickSkeleton` (Phase 4).
- ✅ The in-progress temporary path → the transient skeleton (done on the BVB side), with BVB restarts blocked while tracing (`BVBHost.getRestartBlockReason`, done).
- ⬜ Snapshots and viewer settings save/load through BVB (not started on the SNT side).
- ✅ A* search and path fitting stay in SNT, which only sends the results to BVB.

**Done when:** a full interactive-tracing session (start a path, follow a neurite, fork, finish, recolour by a metric) works in BVB as it does in SNT's current BVV viewer. **Done** (29 Dec 2026): start, follow, fork and finish are tested on `OP_1` (49 paths) by clicks sent to BVB's canvas; recolouring by a metric goes through the same colour sync as path colours (Phase 5a); sessions by hand on bigger images are done (29 Dec 2026), including colouring by a metric.

## Phase 5c: BVB as SNT's stream viewer (SNT side)

✅ Works in the SNT fork (28 Dec 2026, SNT `75f4b993`, BVB `a34b2d2`), tested by scripts and by hand (29 Dec 2026: tracing on Ko_4 and the KO_01 crop, OME-Zarr local and remote, markers and seeds, closing the window, tracing disabled). Asked by the user: SNT's Big Data loader (the "SNT Stream" dialog) offered only BDV and BVV as viewer types. Until now BVB in stream mode only mirrored the BVV or BDV viewer's sources (Open BVB in the 3D tab), so a second 3D window was needed.

| Item | Status | Notes |
|---|---|---|
| `BvbStreamViewer` (SNT) | ✅ | New class in `sc.fiji.snt.viewer`, `extends AbstractBigViewer` like `Bvv` and `Bdv`, so every part of SNT that asks for the stream viewer (`getActiveBigViewer()`: Bookmark Manager, seeds, notes, the 3D tab, ...) gets BVB. It wraps a `Bvb`, which does the work as when BVB is opened from the 3D tab: data, paths (skeletons), bookmarks and seeds (spots), tracing (`BvbTracer`). Shows a dataset (`AbstractSpimData`, BVB's own loader, cached once), N5/OME-Zarr sources (shared), or a plain `ImgPlus` (one source per channel with its calibration, wrapped, not copied); also `open(path)` with BVB's reader. The abstract methods are mapped to BVB's window, panel, state, converter setups and key bindings. |
| `BvbAnnotations` (SNT) | ✅ | `AbstractBigViewer.AnnotationOverlay` on BVB spots: one spot layer per owner (Bookmark Manager → "SNT bookmarks", seed overlay → "SNT SeedOverlayBigViewerHandler", ...). Radii in world units. No `hitTest` (returns -1). |
| SNTUI | ✅ | `setBvbStream(viewer)` tethers it as `setBvv`/`setBdv` do: active viewer, seed overlay bridge, Bookmarks tab, title "SNT Stream (BVB)", closing the window asks to quit SNT (stream mode), dialogs arranged once. Its `Bvb` becomes the 3D tab's (`bvbSNT`), so Open BVB brings the same window to the front and Sync works. Called again after a BVB restart (new window; `Bvb.setRestartListener`). Also in `getActiveBigViewer`, `getOpenBigViewers`, the pause lock, `closeBigViewers` and disposal. |
| Big Data loader | ✅ | Third viewer type "BigVolumeBrowser (BVB): 3D rendering", with or without tracing; asks to enable the BVB integration if it is off. Sources resolved as for BVV (same GPU limits); N5/Zarr made cell-backed with a synthetic pyramid as for BVV. Scripts: `BigDataLoaderCmd.openInBvb(image, tracings, withTracer)`. |
| Window closing | ✅ | bvv-playground's frame stops rendering as soon as it is asked to close, even if SNT then cancels; `handOverWindowClosing()` removes only that listener (BVB's own stay) and sets do-nothing-on-close, as SNTUI does for BVV. |
| Display range | ✅ | Each volume starts at its 1st to 99.9th percentile, sampled at the finest level of at most 8 M voxels. SNT's auto-brightness (the plane through the view, or the 99th percentile) is mostly background in 3D: the data looked saturated and hid the paths. On Ko_4 the 99.9th percentile is 209 at level 4, 297 at level 3 (used), about 400 at levels 0–2 (too slow to sample on opening, 11–250 s). Ranges are set through `BvvStackSource.setDisplayRange`, as BVB does: only then does bvv-playground move the opacity (alpha) range with it. Set on the converter setup alone, the alpha range stayed 0–65535 and the volume was invisible. SNT's auto-brightness buttons do the same after their own computation. Clicks are not affected: in maximum intensity mode BVB's picking uses only the sampled intensities (the alpha range matters only for surface and volumetric picking), and the volume clicks landed on the same points whatever the range. |
| Tested | ✅ (28 Dec 2026) | The scripted session of Phase 5b through the loader with BVB as the viewer. **Ko_4** (BDV HDF5 → SpimData): tethered, title, close handling, one BVB window after Open BVB, two bookmarks as spots, main path 155.9 µm and 94% within 1 µm of its BigTrace trace (as with BVV), branch on its parent, extend, Esc, colours by length and Z; segments median 1.0 s. **KO_01 crop** (TIFF → `ImgPlus`): calibration 0.108 × 0.108 × 0.26 µm, the same steps work; segments median 2.2 s (long steps between filaments; stream mode itself is not slower, see "Fixes found on the way"). The earlier route (BVV streams, Open BVB mirrors it) rechecked after the `Bvb` refactor. |
| Found in testing | ✅ fixed (SNT `75f4b993`) | The branch of the scripted session came out different between identical runs (555 or 525 nodes). Cause: `Bvb` added the first tree with BVB's "focus on it", so finishing the first path started a zoom animation, and the Alt+click right after it landed wherever the animation was (the main path moved 29 px on the screen within 0.4 s). A user would see the view jump when finishing their first path, in the 3D tab's BVB too. Now `Bvb` zooms onto paths only when BVB shows no volume. Three runs after the fix (two with BVB as the stream viewer, one with BVV): the same branch each time (531 nodes, 83.2 µm), and a skeleton pick at the fork point stays on the same node from Enter on. |
| Not available yet | ⬜ | SNT's secondary layer (BVB cannot remove an image it shows, so it could not be replaced); saving and loading viewer settings (BVB saves its own scene); the path offset; SNT's own context menu and Edit Mode (BVB has `BvbMenu`); markers picked by their screen position; a snapshot read back from the GL canvas (it paints the component); the pause lock (`setTracingLockedByPause` needs an `AbstractTracer`). |
| Still to do | ⬜ | Tiago's view on the design (see the open points). The session by hand is done (29 Dec 2026). |

## Phase 6: integration and polish

🟡 Keyframe animation of skeleton properties is done (Phase 1 scene work: the `skel_` properties are registered and interpolated, including render mode, line width and node settings).

⬜ Not started: atlas meshes, deciding the fate of the old `bvv.core` viewer, docs and example scripts.

---

## Fixes found on the way (not part of the plan)

- BVB restart (29 Dec 2026): panels of the closed viewer stayed registered as listeners and asked about sources that were gone (`NullPointerException`); bounding boxes came back on; "show clip boxes" was never saved (`Prefs.get` instead of `Prefs.set`). The bounding box and data panel locks are now always released, also after an error.
- Counting the timepoints of a source looped forever when the source is present at any timepoint (`RandomAccessibleIntervalSource` of a 3D image): `SourcesToSpimDataBvv` hung BVB's Swing thread when a TIFF was shown in stream mode, and the bounding-box helpers in `Misc` would too. Now `Misc.getNumTimePoints` counts such a source as one timepoint, with a test (`MiscTest`) (`a34b2d2`).
- glTF and WRL import: the "group meshes" choice was saved under a doubled key and never remembered (`0834a9e`).
- `VisSpots`: GPU buffers were never freed (also for spots shapes), and changing spot colours after the first upload wrote them to the wrong attribute (`26d1638`).
- Overlay texts ("Drop files here...", "Loading…") were added to the viewer from non-Swing threads (startup, glTF and WRL loading), which could throw `ConcurrentModificationException` while painting. Now `bvb.showOverlayText` adds them on the Swing thread (`3548f5a`). A sturdier fix would be a `CopyOnWriteArrayList` for the overlay list in bvv-playground.
- OME-Zarr reader dialog: "Do not show this dialog again" was never saved (`Prefs.get` instead of `Prefs.set`) (`67d9c3c`).
- OME-Zarr without a name in its metadata showed an empty row in the data tree; now named after its folder (`e4e4580`).
- bvv-playground range slider: `NoSuchMethodError` with FlatLaf 3.8 (SNT's version). Fixed in bvv-playground 0.6.6, used from `9563aa0`.
- SNT (in the fork, `32a40b4a`): two lines Eclipse's compiler rejects.
- Slow tracing on a TIFF in stream mode (30 Dec 2026): not caused by stream mode. The first comparison (2.2 s against 0.3 s per segment) used different clicks: the same 12 segments take 0.7 s in both modes, with the same paths, and 0.8 s with BVB or BVV open (10 of them). The 0–0 image statistics don't matter either: by default SNT computes them around each segment. SNT's A* search looked up the node storage of a z-plane for every neighbour of every voxel; now once per plane, which makes it 16–19% faster with the same paths (SNT, `5eeb59a6`).
- 16-bit and float files opened with Bio-Formats were far too bright, it writes the display range 0–255 for every file; and a BVB restart cut display ranges to 0–65535 (`7372302`).
- Z stacks without metadata open as time series (e.g. MouseLight's overview TIFFs). When a Bio-Formats file or the current Fiji image has one Z plane and several time points, BVB now asks whether to swap Z and T. Only in BVB's window: opening images from code (SNT too) never asks (`368a8da`).
- Settings that BVB forgot after a restart: "Do not show this message again" (large files, OME-Zarr library, animation) (`c530461`), the spot cleanup choices and the transparency blending (`ed1bd8d`).
- Not fixed: the WRL options dialog is opened from a background thread.
- Not fixed: a BVB restart right after adding an image prints a `NullPointerException` (`PanelData.selectObjects`, the entry it wants to select is gone). The image is fine.

## Suggested next steps

What is done is in the table at the top and in the phase sections.

1. **Share with Tiago** (push both branches first, BVB before SNT): Tiago tests the current versions, and we go through the open points below (especially `BvbTracer` vs refactoring `AbstractTracer`). Then a BVB release and update site, which SNT needs to pin; the docs; a pull request to SNT; an SNT release and update site. The Eclipse fix (`32a40b4a`) and the four changes in SNT's shared code (`6f2bb8b4`, `92b5ffd0`, `a625067e`, `5eeb59a6`) can go as small pull requests of their own before that.
2. **SNT data locked in BVB** (Phase 4 row): host-owned flag, Transform and Remove disabled, SNT's icon in the data tree. The Transform part waits for Tiago's answer (point 5).
3. **Small checks**:
   - other code that sizes by the viewer panel instead of the canvas (the rotation centre in `BVBActions`, `CenterZoomBVV.getCenteredViewTransform`, `VisQuadBG`; the new zoom and centering use the canvas);
   - the display range of an OME-Zarr with its own channel settings (they should be kept, not tested), and `s3://` addresses in BVB alone;
   - the same OME-Zarr in SNT's and BVB's image stacks (Phase 0 and 3b).

Done since the last version of this list: the slow tracing on a TIFF (not caused by stream mode; the search is a bit faster now), the question to swap Z and T, and settings that were forgotten (30 Dec 2026). Before that: the MouseLight test, with faster lines and a display range that fits the image; the last tests by hand (Eugene, 29 Dec 2026): the zoom when a path starts, D and X, a restart, the lines and the brightness of new images. Per-branch edits, `setBranchVisible` and `setHighlighted` (rest of Phase 3) wait until sync speed asks for them.

**Later, optional:** colour by type or value (Phase 2.4, and the per-node value in Phase 1): LUT, min/max and gamma, for tubes, lines and nodes. Decided 18 Dec 2026 to leave it for much later; SNT can already colour paths itself and send ARGB. "Shape removed by the user" event: waits until BVB lets the user remove shapes. Phase 6 (atlas meshes, the old `bvv.core` viewer, docs and example scripts).

## Open points to raise with Tiago

1) **BVB as a stream viewer** (Phase 5c, `BvbStreamViewer`): it extends `AbstractBigViewer` and wraps a `Bvb`, so BVB can be chosen in the Big Data loader. Questions:    
    A) Is extending `AbstractBigViewer` the way Tiago wants, given that much of that class assumes a 2D-overlay viewer (path overlay, `AbstractTracer`, Edit Mode, context menu), which BVB does in its own way? There are two ways to do it:  
        - **As it is now: BVB's viewer is a subclass.** In stream mode SNT gets its viewer from `SNTUI.getActiveBigViewer()`, which returns an `AbstractBigViewer`, the parent class of `Bvv` and `Bdv`. `BvbStreamViewer` extends that class too, so the rest of SNT works with BVB almost unchanged. The price: `BvbStreamViewer` has to implement all of its about 40 abstract methods, also those BVB has no use for (e.g. the secondary layer, where it only shows a message), and it inherits about 6000 lines written mainly for BVV and BDV.  
        - **Alternative: a small interface**, e.g. `StreamViewer`, with only what SNT uses from the viewer it gets there: about 25 methods, such as `getSourceData`, `getSourceLevels`, `getPrimarySourcePath`, `getMarkerManager`, `flyTo`, `getViewerFrame`. `AbstractBigViewer` (so `Bvv` and `Bdv`) and `BvbStreamViewer` would both implement it, and BVB would no longer carry the BVV/BDV code. The price: `getActiveBigViewer()` is called in about 40 places in 15 files of SNT (`SNT`, `SNTUI`, `SomaDetectorCmd`, `TipPalette`, …). Most of them would only need the type of a variable changed from `AbstractBigViewer` to `StreamViewer`, but it is a change across SNT's shared code, so it is for Tiago to decide.  
    B) SNTUI has one field per viewer type (`bvvSNT`, `bdvSNT`, now `bvbStreamSNT`); a list of tethered viewers might be simpler.  
    C) The secondary layer, viewer settings, the path offset, Edit Mode and the pause lock are not done in BVB (see Phase 5c). Which matter most?  
    D) SNT's auto-brightness samples the plane through the view (BDV's way) or the 99th percentile: in 3D both look saturated, and BVV's own range was 10–90 on some test data. BVB starts at the 99.9th percentile instead. Should SNT's BVV do the same?   
2) **SNT's `.traces` files** (its XML format for saved paths): the point where a branch starts is written under one name and read under another. `PathAndFillManager` writes the position as `startx`, `starty`, `startz`, but when it reads a file it looks for `startsx`, `startsy`, `startsz` (with an extra "s"), which are also the names in the file's own format description (the DTD at the top of the file). So SNT never finds the position it saved, and uses the number of the nearest node on the parent path instead (`startsindex`, marked "deprecated" in the DTD). Writing `startsx`, `startsy`, `startsz` would fix it. BVB's import reads both names, so it is not affected.  
3) **Updating a neuron in BVB after an edit in SNT**: is the current way fast enough? Each tree in SNT is one skeleton in BVB. When SNT reports a change, BVB compares all trees with what it shows (a "sync"):  
    - nothing changed in a tree: its skeleton is left as it is;  
    - only colours changed (e.g. a path was selected): the skeleton is recoloured, not rebuilt;  
    - the geometry changed: **the skeleton of that tree is rebuilt as a whole**, even if only one node moved. This happens when a path is finished, extended, deleted or fitted, a node is moved or its radius changes, or a branch gets another parent. The other trees are not touched. A path being traced is a separate skeleton, so clicks while tracing do not rebuild the tree.  

    The alternative is to rebuild only the path that changed (per-branch edits), which would need new code in BVB. Measured with 96 real MouseLight neurons shown at once (661k nodes, 25,560 paths): 43 ms when nothing changed (the comparison alone), 59 ms after moving one node in the largest neuron (54,193 nodes), 1.1 s to show all of them the first time. So we think per-branch edits are not needed now. Does Tiago expect larger trees, or edits that change them many times a second (e.g. dragging a node)?  
4) Data loading: as built in Phase 5a, SNT keeps its own loading (`BigDataUtils`) and passes its image or sources to BVB; `bvb.openData` is only used by `Bvb.showImage(path)`. Does that suit Tiago?
5) BVB allows move/rotate volumes, i.e. apply transforms. Should SNT mode block BVB's Transform card while tracing (a moved volume does not move its skeletons, and SNT searches its own image, which is not moved: with a test volume moved by 12 voxels, a click on its brightest spot landed on an empty pixel for SNT, and the path missed the structure that was clicked)? Or even outside of tracing? In some cases (skewed lightsheet data), transform can be helpful. Or do we leave it as it is, at the user's own risk?
6) **Trees in BVB's object list** (the "All objects" card): should SNT add each tree (arbor) as its own separate item, or many trees within one single group?  
    - **Separate items** (current implementation, Phase 5a): one item in the list per tree, and per frame with "Only active C/T position". With many trees the list gets long.  
    - **One group** (BVB's `addShapes(list, groupName)`): one item in the list, e.g. "SNT paths", which opens to show the trees. Each tree can still be selected and changed on its own. SNT adds and removes trees while the user works, and BVB cannot yet add a tree to an existing group, so this needs a small addition to BVB.  

    Each tree is its own mesh either way; only the list looks different. For comparison, BVB's own import of SWC and `.traces` files asks what to do with several trees in a file: "Each trace separately" makes such a group, named after the file; "Group traces into single object" merges them into one object, which SNT cannot use, because it updates trees one by one.  
7) The ownership split in "BVB → SNT: events and who owns what": SNT owns data and per-path colours, BVB owns the display style. Does SNT want to mirror or save the display style (then it needs the generic "setting changed" event)?
8) SNT pins FlatLaf 3.8 while pom-scijava has 3.5.1; libraries built against 3.5 can break inside SNT (bvv-playground's slider did). Worth knowing when SNT bumps FlatLaf again.
9) **Fix for Eclipse** (`32a40b4a`): Eugene uses Eclipse for development, and it turns out that Eclipse's own compiler rejects two lines of SNT that Maven's compiler (javac) accepts: a `case` with two constants in brackets in `SNTUI`, and a cast in a call of `showImgPlus` in `Bvv`. Both are rewritten in the fork without changing what they do, and SNT still compiles with Maven. This can be a small pull request of its own. Could Tiago check that it also works in the IDE Tiago uses?  
10) **Default settings for SNT in BVB**: what a new user gets at the first start. All of them, except the node spheres (B) and the bookmark size (G), are in the settings of SNT's card (the sliders button), and what the user changes there is remembered. Does Tiago agree with these defaults?  
    A) **Tubes or lines?** Default: tubes, with a radius of 3 voxels for paths without radii. Both draw about equally fast (25–27 frames/s with 96 MouseLight neurons), but lines take 20 times less graphics memory, and at whole-brain zoom only lines are visible (axons are thinner than a pixel). On the other hand, finished lines run through the middle of a structure, so bright, thick ones hide them (while tracing, the path is on top).  
    B) **Node spheres on or off?** Default: off. They can be switched on in BVB's Skeleton tab.  
    C) **Centering the view on a click.** Default: "When Needed", as in SNT's BVV viewer.  
    D) **Clipping the image while tracing.** Default: on, to a box of 100 voxels around the last node. Clicks land only inside the box, so a step is at most about 50 voxels along each axis: fine in dense data, but slow for long, straight neurites in sparse data. Should the box be larger, or off at first?  
    E) **Zooming in when a path starts.** Default: on. The view zooms in on the box at the first click, and goes back to the overview when the path is finished or discarded. Does that suit tracing many short branches?  
    F) **D and E together:** are they good for a new user, or is it surprising that the image is clipped and the view moves at the first click?  
    G) **Size of bookmark spheres.** Default for bookmarks without a size of their own: a radius of five times the smallest voxel size. Should it follow SNT's marker size setting instead?  
11) SNT API changes in the fork, to approve: `BookmarkManager.Marker`, `getMarkers()` and `add/removeChangeListener` (its `Bookmark` class is package-private); BVB synced from `updateTracingViewers` as well as `updateNonTracingViewers` (selections and display options only come through the first).
12) "Only selected paths": BVB respects it, like SNT's canvas and the legacy 3D viewer, but SNT's BVV viewer does not. Intended?
13) Tracing in BVB is a new class, `BvbTracer` (about 960 lines, plus helper classes), rather than a reuse of `AbstractTracer` (which needs `Bvv` overlay types; the outline proposed interfaces for them). It repeats the click → segment → finish logic, and now also forks at a point on a segment, "continue extending", Enter/Esc, the G keys, the Space tap and hold and a right-click menu (`BvbMenu`), but not live plausibility checks or Edit Mode. Does Tiago prefer the refactor, so both viewers share one tracer?
14) Changes in SNT's shared code, found through BVB and worth sending upstream, each its own commit (`6f2bb8b4`, `92b5ffd0`, `a625067e`, `5eeb59a6`):  
    A) `ImgUtils.impToRealRai5d` swapped Z and T for single-channel time-lapses (`Views.permute` where the axis has to be moved), which affects tracing on such images without BVB too;  
    B) `PathManagerUI.setSelectedPaths` cleared the selection first, which erased the order Alt+G needs;  
    C) `SNT.runHeadlessTrace` reported a cancelled search as an error.  
    D) `SearchThread` (A*, `5eeb59a6`): one lookup of the node storage per z-plane instead of one or more per neighbour, 16–19% faster with the same paths. Also: with SNT's own option Algorithm settings > Data Structure > "Array (Fast)" the same paths take about 25% less time again, for more memory. Should it be the default for images that are not too large?  
15) After a cancelled search, SNT's BVV viewer keeps the clicked point as the start of the next segment (seen in the code, not tested), so the path would jump there. BVB had the same gap, now fixed.
16) Click position: SNT's BVV viewer searches maximum intensity only, near the focal plane first, coarse to fine within 100 ms, with a minimum peak significance. BVB picks as the volume is rendered (maximum intensity, volumetric or surface, with clipping), the volume closest to the viewer, and snaps to the brightest voxel within 3 voxels. Which should SNT use in BVB, and should the BVB options (area, snap, speed) sit in SNT's card? For now SNT's clicks use BVB's defaults (11 px area, snap within 3 voxels, precise), and BVB's "Click in 3D" card stays BVB's own, hidden (decided with Eugene 28 Dec 2026). Since 28 Dec, a click that continues a path lands on the bright structure nearest in depth to the path's last node (`pickVolume(point, source, near)`), which fixed the jumps to other filaments in dense data.
17) Suggested further steps: Tiago tests current versions. Several code iterations/agreements on open questions. When converged, first new BVB release/upload to update site. Update docs. Pull request to SNT. New SNT release/upload to update site.

