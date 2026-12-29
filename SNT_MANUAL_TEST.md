# BVB in SNT: manual test checklist

For BVB `6ed2033` (branch `SNTintegration`) and SNT `2c319a2e` (branch `BVBintegration`).

Scripts already checked that clicks, keys and menu items give the right paths. This list covers what they could not: how it looks and feels, real mouse handling, and cases never run. Sections are in order of importance: 1–3 finish Phases 5b and 5c, the rest can wait.

Write problems under the item, with the image, the mode and the message in the SNT card's status bar (hover it for the full text).

## 0. Setup

- [ ] In Eclipse: refresh both projects (F5), so it sees the latest classes.
- [ ] Start SNT with the `SNTLoaderCmd` launch configuration (it has the `--add-opens` flags).
- [ ] Keep the console visible. Exceptions from SNT's splash progress bar (`BasicProgressBarUI`) at startup are old and unrelated.

| Data | Where | Used for |
|---|---|---|
| `OP_1.tif` + `OP_1.traces` | `~/Desktop/projects/SNT/data/exOP` | existing paths (49) |
| `KO_01.xml_crop.tif` | `~/Desktop/people/Niels` | image mode, dense 16-bit volume |
| `Ko_4.xml` | `~/Desktop/people/Niels` | stream mode, multi-resolution |

## 1. Trace by hand, image mode (KO_01 crop)

Open the TIFF in SNT, then 3D tab > **Open BVB**.

- [ ] The volume is visible straight away, without touching its brightness.
- [ ] **Interactive tracing** (route icon): trace one filament with 8–10 clicks, rotating and zooming between clicks. The path stays on the filament you meant, also where filaments cross.
- [ ] Rotating by dragging never adds a point, and a normal click is never taken for a drag.
- [ ] **Double-click** finishes the path, with no extra segment. (The scripts finished with Enter, so this is little tested.)
- [ ] The view does not jump when the first path is finished.
- [ ] The path in progress (thin cyan) and the finished path are both easy to see. Is the default radius (3 voxels) right?
- [ ] **Alt+click** on the path starts a branch where you clicked, and Path Manager shows it as a child. Check that your window manager does not grab Alt+click.
- [ ] **Z** undoes a segment, **Esc** discards the path, **Enter** finishes it.
- [ ] During a long search, the status bar moves and the cancel button stops it. You can trace on afterwards.
- [ ] **Manual tracing** (pen icon) gives straight segments.
- [ ] The tape button extends a selected path from its end.

Judge: is it comfortable enough to trace a whole cell? What slows you down?

## 2. Trace by hand, stream mode, BVB as the viewer (Ko_4)

Open the SNT Stream dialog, main volume `Ko_4.xml`, viewer type **BigVolumeBrowser (BVB): 3D rendering**, tracing enabled.

- [ ] One BVB window opens, titled "SNT Stream (BVB)", with a sensible brightness.
- [ ] Trace a path and a branch as in section 1. Note whether the wait per segment is acceptable (scripts: about 1 s).
- [ ] Zoom in closely: finer levels load, and the path still lies on the filament.
- [ ] 3D tab > **Open BVB** brings the same window to the front, not a second one.
- [ ] Close the BVB window and **cancel** the quit question. The window must stay open and keep rendering, rotating and tracing.
- [ ] Close it again and confirm. SNT quits cleanly.
- [ ] Repeat a few segments with `KO_01.xml_crop.tif` as the main volume, once with viewer type BVB and once with BVV. Scripts measured 2.2 s per segment in BVB; if BVV is as slow, the viewer is not the cause.

## 3. Save and reload

- [ ] Save the traces from section 1 or 2 as `.traces` and reopen them in SNT with the image: same paths, branches still on their parents, and they look the same in BVB.
- [ ] Open the Ko_4 traces through the SNT Stream dialog's **Reconstruction(s)** field with viewer type BVB.

## 4. Selection, keys and menu (OP_1 with its traces)

- [ ] **No tracing** (hand icon): click selects a path, Shift+click adds or removes one. Path Manager follows, and selecting in Path Manager recolours BVB.
- [ ] **G / Shift+G / Alt+G / Shift+Alt+G**: nearest path, add, deselect last, deselect all. Repeat Alt+G with 3–4 selected paths: it should drop the one selected last. A script once saw it drop the wrong one.
- [ ] Tap **Space**: tracing off and on. Hold it: paused until released. Do this with a path in progress; it must survive.
- [ ] Keys work after clicking in the side panel, and typing in a text field there does not trigger them.
- [ ] **Right-click** opens the menu, right-drag pans. Try **Bookmark Cursor Position**, **Fork at Nearest Node**, **Continue Extending** and **Pause SNT**.
- [ ] In Path Manager: delete, rename and recolour paths, colour by a metric, use "Hide others". BVB follows each time.

## 5. Rendering modes

- [ ] In BVB's **Sources render** card, switch to **Volumetric**, then **Surface**. Clicks land on what you see.
- [ ] Clip the volume. Clicks ignore the hidden part.
- [ ] In the Skeleton tab, switch between tubes and lines, and show the nodes. The choice survives the next traced path.
- [ ] Press **F10** (BVV settings) while tracing: refused with a message. With no path in progress, change the dither width. BVB restarts with image, paths and SNT card back, and tracing works. Do this in image mode and in stream mode with BVB as the viewer.

## 6. Never tested so far

- [ ] **Several channels**, with SNT tracing on channel 2: clicks follow channel 2, not channel 1.
- [ ] **Time-lapse**, traced by hand: BVB's time slider and SNT's frame stay linked in image mode, and a path lands in the frame you see. In stream mode with BVB as the viewer this link is probably missing; note what happens.
- [ ] **BDV as the stream viewer**, then Open BVB: image and paths appear.
- [ ] **OME-Zarr** as the main volume with viewer type BVB, local first, then remote.
- [ ] **Markers** and **Seeds** files in the SNT Stream dialog with viewer type BVB: shown at the right place.
- [ ] Viewer type BVB with tracing **disabled**: a plain viewer opens, and closing it leaves Fiji running.

## Known gaps, no need to report

With BVB as the stream viewer: secondary volume, saving and loading viewer settings, path offset, Edit Mode, and bookmarking from the right-click menu (disabled for streamed data).
