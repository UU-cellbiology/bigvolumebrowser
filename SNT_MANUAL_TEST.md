# BVB in SNT: manual test checklist

For BVB `6ed2033` (branch `SNTintegration`) and SNT `2c319a2e` (branch `BVBintegration`).

Scripts already checked that clicks, keys and menu items give the right paths. This list covers what they could not: how it looks and feels, real mouse handling, and cases never run. Sections are in order of importance: 1–3 finish Phases 5b and 5c, the rest can wait.

Write problems under the item, with the image, the mode and the message in the SNT card's status bar (hover it for the full text).

## 0. Setup

- [x] In Eclipse: refresh both projects (F5), so it sees the latest classes.
- [x] Start SNT with the `SNTLoaderCmd` launch configuration (it has the `--add-opens` flags).
- [x] Keep the console visible. Exceptions from SNT's splash progress bar (`BasicProgressBarUI`) at startup are old and unrelated.

| Data | Where | Used for |
|---|---|---|
| `OP_1.tif` + `OP_1.traces` | `~/Desktop/projects/SNT/data/exOP` | existing paths (49) |
| `KO_01.xml_crop.tif` | `~/Desktop/people/Niels` | image mode, dense 16-bit volume |
| `Ko_4.xml` | `~/Desktop/people/Niels` | stream mode, multi-resolution |

## 1. Trace by hand, image mode (KO_01 crop)

Open the TIFF in SNT, then 3D tab > **Open BVB**.

- [x] The volume is visible straight away, without touching its brightness.
COMMENT: Yes, but a good addition would be to put gammas for opacity and LUT to 2.0, it improves the view.
- [x] **Interactive tracing** (route icon): trace one filament with 8–10 clicks, rotating and zooming between clicks. The path stays on the filament you meant, also where filaments cross.
- [x] Rotating by dragging never adds a point, and a normal click is never taken for a drag.
- [ ] **Double-click** finishes the path, with no extra segment. (The scripts finished with Enter, so this is little tested.)
COMMENT: no, it adds an extra segment at the location of double-click.
- [x] The view does not jump when the first path is finished.
- [x] The path in progress (thin cyan) and the finished path are both easy to see. Is the default radius (3 voxels) right?
- [x] **Alt+click** on the path starts a branch where you clicked, and Path Manager shows it as a child. Check that your window manager does not grab Alt+click.
- [x] **Z** undoes a segment, **Esc** discards the path, **Enter** finishes it.
- [ ] During a long search, the status bar moves and the cancel button stops it. You can trace on afterwards.
COMMENT: Cancel button stops it, but it gives this exception:
[ERROR] [SNT] Error during trace
java.util.concurrent.CancellationException
	at java.base/java.util.concurrent.FutureTask.report(FutureTask.java:121)
	at java.base/java.util.concurrent.FutureTask.get(FutureTask.java:191)
	at sc.fiji.snt.SNT.runHeadlessTrace(SNT.java:4255)
	at sc.fiji.snt.SNT.autoTraceHeadless(SNT.java:4171)
	at sc.fiji.snt.SNT.autoTrace(SNT.java:3866)
	at sc.fiji.snt.viewer.BvbTracer$6.doInBackground(BvbTracer.java:683)
	at sc.fiji.snt.viewer.BvbTracer$6.doInBackground(BvbTracer.java:1)
	at java.desktop/javax.swing.SwingWorker$1.call(SwingWorker.java:305)
	at java.base/java.util.concurrent.FutureTask.run(FutureTask.java:317)
	at java.desktop/javax.swing.SwingWorker.run(SwingWorker.java:342)
	at java.base/java.util.concurrent.ThreadPoolExecutor.runWorker(ThreadPoolExecutor.java:1144)
	at java.base/java.util.concurrent.ThreadPoolExecutor$Worker.run(ThreadPoolExecutor.java:642)
	at java.base/java.lang.Thread.run(Thread.java:1583)
- [x] **Manual tracing** (pen icon) gives straight segments.
- [x] The tape button extends a selected path from its end.

Judge: is it comfortable enough to trace a whole cell? What slows you down?

 does it makes sense for dense 3D volumes to add "TraceBox mode" in the tracing mode, similar to BigTrace, i.e. just show a clipped volume of specified size (like 100x100x100) around the last added node.  Usually it helps to focus on what is around the tracing heading. Also, BVV mode zooms to the click, add it as an option. (see summary below). 

## 2. Trace by hand, stream mode, BVB as the viewer (Ko_4)

Open the SNT Stream dialog, main volume `Ko_4.xml`, viewer type **BigVolumeBrowser (BVB): 3D rendering**, tracing enabled.

- [x] One BVB window opens, titled "SNT Stream (BVB)", with a sensible brightness.
- [x] Trace a path and a branch as in section 1. Note whether the wait per segment is acceptable (scripts: about 1 s).
- [x] Zoom in closely: finer levels load, and the path still lies on the filament.
- [x] 3D tab > **Open BVB** brings the same window to the front, not a second one.
- [x] Close the BVB window and **cancel** the quit question. The window must stay open and keep rendering, rotating and tracing.
- [x] Close it again and confirm. SNT quits cleanly.
- [x] Repeat a few segments with `KO_01.xml_crop.tif` as the main volume, once with viewer type BVB and once with BVV. Scripts measured 2.2 s per segment in BVB; if BVV is as slow, the viewer is not the cause.
COMMENT: it seems that the BVV is as slow or as fast as BVV, so the viewer is not the cause.
One possible improvement for BVB. When starting tracing in BVV, you click first time and the spot appears (same in BVB). Maybe in BVB we can make it a little bit larger, like 5-6 pixels instead of 3? That is ok. So then you click the second time and in BVV a new spot appears and tracing starts. That is nice. In BVB it just activates a tracing,but you do not see where you clicked. Can we add this to BVB?
Also, I think similar to BVV we need to add a settings button/icon (same) on the SNT panel next to sync button. Where user can specify default radius and maybe node size for tracing? (see summary below)

Also found that stopping BVV tracing gives:
[ERROR] [SNT] Error during trace
java.util.concurrent.CancellationException
	at java.base/java.util.concurrent.FutureTask.report(FutureTask.java:121)
	at java.base/java.util.concurrent.FutureTask.get(FutureTask.java:191)
	at sc.fiji.snt.SNT.runHeadlessTrace(SNT.java:4255)
	at sc.fiji.snt.SNT.autoTraceHeadless(SNT.java:4171)
	at sc.fiji.snt.SNT.autoTrace(SNT.java:3866)
	at sc.fiji.snt.viewer.AbstractBigViewer$AbstractTracer$6.doInBackground(AbstractBigViewer.java:5438)
	at sc.fiji.snt.viewer.AbstractBigViewer$AbstractTracer$6.doInBackground(AbstractBigViewer.java:1)
	at java.desktop/javax.swing.SwingWorker$1.call(SwingWorker.java:305)
	at java.base/java.util.concurrent.FutureTask.run(FutureTask.java:317)
	at java.desktop/javax.swing.SwingWorker.run(SwingWorker.java:342)
	at java.base/java.util.concurrent.ThreadPoolExecutor.runWorker(ThreadPoolExecutor.java:1144)
	at java.base/java.util.concurrent.ThreadPoolExecutor$Worker.run(ThreadPoolExecutor.java:642)
	at java.base/java.lang.Thread.run(Thread.java:1583)

## 3. Save and reload

- [x] Save the traces from section 1 or 2 as `.traces` and reopen them in SNT with the image: same paths, branches still on their parents, and they look the same in BVB.
- [x] Open the Ko_4 traces through the SNT Stream dialog's **Reconstruction(s)** field with viewer type BVB.

## 4. Selection, keys and menu (OP_1 with its traces)

- [x] **No tracing** (hand icon): click selects a path, Shift+click adds or removes one. Path Manager follows, and selecting in Path Manager recolours BVB.
- [] **G / Shift+G / Alt+G / Shift+Alt+G**: nearest path, add, deselect last, deselect all. Repeat Alt+G with 3–4 selected paths: it should drop the one selected last. A script once saw it drop the wrong one.
COMMENT: The order of deselection with Alt+G is wrong. If I select path 1, 2, 3, 4, consequitive Alt+G deselects 4,1,2,3
for some reason. Sometimes it is 1,2,3 and then 1,2,3 for deselect last (also in the right click mouse menu).
- [ ] Tap **Space**: tracing off and on. Hold it: paused until released. Do this with a path in progress; it must survive.
COMMENT: tracing off and on works. While holding spacebar, i cannot rotate the view in BVB. is it intended? The same behaviour is in BVV. What is the purpose of this holding? Not sure if it is needed.
- [x] Keys work after clicking in the side panel, and typing in a text field there does not trigger them.
- [x] **Right-click** opens the menu, right-drag pans. Try **Bookmark Cursor Position**, **Fork at Nearest Node**, **Continue Extending** and **Pause SNT**.
- [x] In Path Manager: delete, rename and recolour paths, colour by a metric, use "Hide others". BVB follows each time.

## 5. Rendering modes

- [x] In BVB's **Sources render** card, switch to **Volumetric**, then **Surface**. Clicks land on what you see.
- [x] Clip the volume. Clicks ignore the hidden part.
- [x] In the Skeleton tab, switch between tubes and lines, and show the nodes. The choice survives the next traced path.
- [ ] Press **F10** (BVV settings) while tracing: refused with a message. With no path in progress, change the dither width. BVB restarts with image, paths and SNT card back, and tracing works. Do this in image mode and in stream mode with BVB as the viewer.

So in tracing mode the refuse message shows ok.
Meanwhile, restart is a bit complicated, there are some issues with BVB itself, i guess.
1) After restart the bounding boxes state is not saved, i.e. if i switch them off, after restart they are on. Let's fx that.
2) Sometimes restart works ok. Sometimes it gives an error
Exception in thread "AWT-EventQueue-0" java.lang.NullPointerException: Cannot invoke "bdv.viewer.SourceAndConverter.getSpimSource()" because the return value of "bdv.viewer.ConverterSetups.getSource(bdv.tools.brightness.ConverterSetup)" is null
	at bvb.gui.transform.TransformScalePanel.getVoxelSize(TransformScalePanel.java:283)
	at bvb.gui.transform.TransformScalePanel.updateGUI(TransformScalePanel.java:174)
	at bvb.gui.transform.TransformPanel.updateGUI(TransformPanel.java:231)
	at bvb.gui.transform.TransformPanel.lambda$4(TransformPanel.java:247)
	at bvb.gui.SelectedObjects.selectionShapesChanged(SelectedObjects.java:111)
	at bvb.gui.ShapeSelectionState.updateSelection(ShapeSelectionState.java:69)
	at bvb.gui.ShapeSelectionState.lambda$1(ShapeSelectionState.java:57)
	at java.desktop/javax.swing.DefaultListSelectionModel.fireValueChanged(DefaultListSelectionModel.java:231)
	at java.desktop/javax.swing.DefaultListSelectionModel.fireValueChanged(DefaultListSelectionModel.java:206)
	at java.desktop/javax.swing.DefaultListSelectionModel.fireValueChanged(DefaultListSelectionModel.java:258)
	at java.desktop/javax.swing.DefaultListSelectionModel.changeSelection(DefaultListSelectionModel.java:459)
	at java.desktop/javax.swing.DefaultListSelectionModel.changeSelection(DefaultListSelectionModel.java:469)
	at java.desktop/javax.swing.DefaultListSelectionModel.setSelectionInterval(DefaultListSelectionModel.java:513)
	at java.desktop/javax.swing.JTable.setRowSelectionInterval(JTable.java:2236)
	at bvb.gui.shapes.ShapesTable.setSelectedShapes(ShapesTable.java:199)
	at bvb.gui.data.PanelData.selectObjects(PanelData.java:204)
	at bvb.gui.data.PanelData.lambda$0(PanelData.java:85)
	at java.desktop/javax.swing.JTree.fireValueChanged(JTree.java:3019)
	at java.desktop/javax.swing.JTree$TreeSelectionRedirector.valueChanged(JTree.java:3520)
	at java.desktop/javax.swing.tree.DefaultTreeSelectionModel.fireValueChanged(DefaultTreeSelectionModel.java:650)
	at java.desktop/javax.swing.tree.DefaultTreeSelectionModel.notifyPathChange(DefaultTreeSelectionModel.java:1120)
	at java.desktop/javax.swing.tree.DefaultTreeSelectionModel.setSelectionPaths(DefaultTreeSelectionModel.java:306)
	at java.desktop/javax.swing.tree.DefaultTreeSelectionModel.setSelectionPath(DefaultTreeSelectionModel.java:200)
	at java.desktop/javax.swing.JTree.setSelectionPath(JTree.java:1709)
	at bvb.gui.data.PanelData.selectDataNode(PanelData.java:143)
	at bvb.core.BigVolumeBrowser.addShapes(BigVolumeBrowser.java:886)
	at bvb.core.BigVolumeBrowser.addShapes(BigVolumeBrowser.java:866)
	at bvb.core.BigVolumeBrowser.restartBVV(BigVolumeBrowser.java:1288)
	at bvb.core.BVBActions.runSettingsCommand(BVBActions.java:424)
	at bvb.core.BVBActions.lambda$22(BVBActions.java:163)
	at org.scijava.ui.behaviour.util.RunnableAction.actionPerformed(RunnableAction.java:47)
	at java.desktop/javax.swing.SwingUtilities.notifyAction(SwingUtilities.java:1810)
	at java.desktop/javax.swing.JComponent.processKeyBinding(JComponent.java:2956)
	at java.desktop/javax.swing.JComponent.processKeyBindings(JComponent.java:3018)
	at java.desktop/javax.swing.JComponent.processKeyEvent(JComponent.java:2918)
	at java.desktop/java.awt.Component.processEvent(Component.java:6398)
	at java.desktop/java.awt.Container.processEvent(Container.java:2266)
	at java.desktop/java.awt.Component.dispatchEventImpl(Component.java:4996)
	at java.desktop/java.awt.Container.dispatchEventImpl(Container.java:2324)
	at java.desktop/java.awt.Component.dispatchEvent(Component.java:4828)
	at java.desktop/java.awt.KeyboardFocusManager.redispatchEvent(KeyboardFocusManager.java:1952)
	at java.desktop/java.awt.DefaultKeyboardFocusManager.dispatchKeyEvent(DefaultKeyboardFocusManager.java:883)
	at java.desktop/java.awt.DefaultKeyboardFocusManager.preDispatchKeyEvent(DefaultKeyboardFocusManager.java:1146)
	at java.desktop/java.awt.DefaultKeyboardFocusManager.typeAheadAssertions(DefaultKeyboardFocusManager.java:1020)
	at java.desktop/java.awt.DefaultKeyboardFocusManager.dispatchEvent(DefaultKeyboardFocusManager.java:848)
	at java.desktop/java.awt.Component.dispatchEventImpl(Component.java:4877)
	at java.desktop/java.awt.Container.dispatchEventImpl(Container.java:2324)
	at java.desktop/java.awt.Window.dispatchEventImpl(Window.java:2780)
	at java.desktop/java.awt.Component.dispatchEvent(Component.java:4828)
	at java.desktop/java.awt.EventQueue.dispatchEventImpl(EventQueue.java:775)
	at java.desktop/java.awt.EventQueue$4.run(EventQueue.java:720)
	at java.desktop/java.awt.EventQueue$4.run(EventQueue.java:714)
	at java.base/java.security.AccessController.doPrivileged(AccessController.java:400)
	at java.base/java.security.ProtectionDomain$JavaSecurityAccessImpl.doIntersectionPrivilege(ProtectionDomain.java:87)
	at java.base/java.security.ProtectionDomain$JavaSecurityAccessImpl.doIntersectionPrivilege(ProtectionDomain.java:98)
	at java.desktop/java.awt.EventQueue$5.run(EventQueue.java:747)
	at java.desktop/java.awt.EventQueue$5.run(EventQueue.java:745)
	at java.base/java.security.AccessController.doPrivileged(AccessController.java:400)
	at java.base/java.security.ProtectionDomain$JavaSecurityAccessImpl.doIntersectionPrivilege(ProtectionDomain.java:87)
	at java.desktop/java.awt.EventQueue.dispatchEvent(EventQueue.java:744)
	at java.desktop/java.awt.EventDispatchThread.pumpOneEventForFilters(EventDispatchThread.java:203)
	at java.desktop/java.awt.EventDispatchThread.pumpEventsForFilter(EventDispatchThread.java:124)
	at java.desktop/java.awt.EventDispatchThread.pumpEventsForHierarchy(EventDispatchThread.java:113)
	at java.desktop/java.awt.EventDispatchThread.pumpEvents(EventDispatchThread.java:109)
	at java.desktop/java.awt.EventDispatchThread.pumpEvents(EventDispatchThread.java:101)
	at java.desktop/java.awt.EventDispatchThread.run(EventDispatchThread.java:90)
Once the restart just made everything hang. Probably related to the error above.

## 6. Never tested so far

- [x] **Several channels**, with SNT tracing on channel 2: clicks follow channel 2, not channel 1.
- [ ] **Time-lapse**, traced by hand: BVB's time slider and SNT's frame stay linked in image mode, and a path lands in the frame you see. In stream mode with BVB as the viewer this link is probably missing; note what happens.

"Tiff mode" 3D
If I load timelapse data (/home/eugene/Desktop/projects/SNT/data/timelapse16bit.tif), and change timepoint in SNT (via Data Source), the timepoint in BVB changes automatically ok.
If I drag BVB time slider, the selected channel in SNT is not changed. If I drag time slider of BVB too fast is starts to twitch between timepoint in some kind of race.
So for BVV behaviour, the change in timepoint at Data Source in SNT does not change the timepoint in BVV. If I move to another timepoint and trace there, the path is automatically added with the corresponding time frame. 
I think it is a good behaviour, we should do the same.
So basically break timelapse selection between SNT and BVB.
Plus, in SNT there is an option "Path display filters" with an option ("Only paths from active channel/frame") which tweaks what is visible in BVV. If it is unselected, BVV shows all tracings. If it is selected, only the tracing at the specific timepoint, selected in BVV (not in SNT). It seems to work fine in BVB too.

For the tiff files the tracing/clicking is wrong. I thing it is related to this bug:
https://github.com/imglib/imglib2/pull/396
It just does not find clicks or clicks are wrong.

"Stream/BigData mode"
(used /home/eugene/Desktop/projects/SNT/data/timelapse16bit.xml).
BVB timepoint change is ok, there is no timeframe settings in DataSource, I guess.
But tracing is wrong. I think the click position is determined ok, from the selected timepoint,
but the tracing itself happens through frame 1, not selected (and it is specified in tracing names).
Can this be fixed?

- [x] **BDV as the stream viewer**, then Open BVB: image and paths appear.
Yes, this works. And time sliders and benaviour are in sync, nice.
- [x] **OME-Zarr** as the main volume with viewer type BVB, local first, then remote.
- [x] **Markers** and **Seeds** files in the SNT Stream dialog with viewer type BVB: shown at the right place.
- [x] Viewer type BVB with tracing **disabled**: a plain viewer opens, and closing it leaves Fiji running.

## Known gaps, no need to report

With BVB as the stream viewer: secondary volume, saving and loading viewer settings, path offset, Edit Mode, and bookmarking from the right-click menu (disabled for streamed data).


## Summary/overview

1) When SNT opens BVB, let's collapse "Add volumes" and "Add shapes" cards, so SNT card can be seen.
2) Fix restart (see above)
3) Gamma value
4) Correct tracing stop without error.
5) Deselection order.
6) Add settings panel/icon button next to sync in BVB. There one should specify:
    a) thickness/spot radius for traces (change it everywhere if changed? see how BVV does it).
    b) Whether to zoom-in on the first click (like BVV does).
    c) Add option to activate ClipBox tracing, where volume is clipped, provide a field for box size (in voxels or world dimensions).
7) Fix timelapse issues 

