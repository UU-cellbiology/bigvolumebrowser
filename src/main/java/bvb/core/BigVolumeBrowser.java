/*-
 * #%L
 * browsing large volumetric data
 * %%
 * Copyright (C) 2025 - 2026 Cell Biology, Neurobiology and Biophysics Department of Utrecht University.
 * %%
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 * 
 * 1. Redistributions of source code must retain the above copyright notice,
 *    this list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 * 
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDERS OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 * #L%
 */
package bvb.core;

import com.formdev.flatlaf.FlatIntelliJLaf;
import com.formdev.flatlaf.FlatLaf;
import com.jogamp.opengl.GL3;

import java.awt.Color;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;

import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import net.imglib2.RandomAccessibleInterval;
import net.imglib2.realtransform.AffineTransform3D;
import net.imglib2.type.numeric.RealType;
import net.imglib2.RealInterval;
import net.imglib2.type.numeric.ARGBType;
import net.imglib2.util.ValuePair;

import org.janelia.saalfeldlab.control.mcu.XTouchMiniMCUControlPanel;

import bdv.util.Prefs;
import bdv.viewer.Source;
import bdv.viewer.SourceAndConverter;
import bdv.viewer.TimePointListener;
import mpicbg.spim.data.generic.AbstractSpimData;
import mpicbg.spim.data.generic.base.Entity;
import mpicbg.spim.data.generic.sequence.BasicViewSetup;
import spimdata.util.Displaysettings;

import ij.IJ;

import org.scijava.ui.behaviour.util.InputActionBindings;
import org.scijava.ui.behaviour.util.TriggerBehaviourBindings;
import ij.ImageJ;
import ij.ImagePlus;
import ij.plugin.PlugIn;

import bvvpg.core.VolumeViewerFrame;
import bvvpg.core.VolumeViewerPanel;
import bvvpg.core.offscreen.OffScreenFrameBufferWithDepth;
import bvvpg.core.render.RenderData;
import bvvpg.vistools.Bvv;
import bvvpg.vistools.BvvFunctions;
import bvvpg.vistools.BvvHandleFrame;
import bvvpg.vistools.BvvStackSource;
import bvb.picking.SkeletonPick;
import bvb.picking.SkeletonPicker;
import bvb.picking.VolumePick;
import bvb.picking.VolumePicker;
import bvb.gui.CenterZoomBVV;
import bvb.gui.ColorTextOverlayAnimator;
import bvb.gui.ColorTextOverlayAnimator.TextPosition;
import bvb.gui.SelectLoadedSource;
import bvb.gui.SelectedObjects;
import bvb.gui.BVBFileDropHandler;
import bvb.gui.BVVWindowState;
import bvb.gui.ShapeSelectionState;
import bvb.gui.VolumeBBoxes;
import bvb.io.DataOpener;
import bvb.gui.data.BVBShapeCollectionInfo;
import bvb.gui.data.BVBSpimDataInfo;
import bvb.gui.data.DataTreeModel;
import bvb.gui.data.DataTreeNode;
import bvb.gui.overlays.AxesOverlayRenderer;
import bvb.gui.overlays.MultiBoxOverlayRendererBVB;
import bvb.io.LUTNameFIJI;
import bvb.io.LiveN5ImgLoader;
import bvb.io.LiveTiffStack;
import bvb.io.RAIToSpimDataBvv;
import bvb.io.SourcesToSpimDataBvv;
import bvb.io.SpimDataWrapper;
import bvb.io.dto.StoryDTO;
import bvb.registry.ObjectHashStorage;
import bvb.registry.PropertyRegistry;
import bvb.registry.ValueCodecRegistry;
import bvb.scene.VisPolyLineAA;
import bvb.scene.VisQuadBG;
import bvb.shapes.BasicShape;
import bvb.shapes.SkeletonData;
import bvb.shapes.SkeletonShape;
import bvb.shapes.VolumeBox;
import bvb.utils.MCUBVVControls;
import bvb.utils.Misc;


public class BigVolumeBrowser implements PlugIn, TimePointListener
{
	/** Bvv instance **/
	public Bvv bvv = null;
	
	/** Panel of BigVolumeViewer **/
	public VolumeViewerPanel bvvViewer;

	/** Frame of BigVolumeViewer **/
	public VolumeViewerFrame bvvFrame;
	
	/** Handle of BigVolumeViewer **/
	public BvvHandleFrame bvvHandle;
	
	/** object holding all cards panels **/
	public BVBCards bvbCards = null;
	
	/** actions and behaviors **/
	public BVBActions bvbActions;
	
	/** geometry objects sorter and renderer **/
	RenderSorter renderSorter;
	
	/** boxes around volume **/	
	final public VolumeBBoxes volumeBoxes;
	
	/** clipping boxes **/	
	public final VolumeBBoxes clipBoxes;

	/** flag to lock BVB while it is busy **/
	boolean bInputLock;
	
	/** status of curretly selected groups + listener **/
	public ShapeSelectionState shapeSelection;
	
	/** currently selected sources and shapes + listener for update **/
	public SelectedObjects selectedObjects;
	
	/** maps bvv sources to the input data **/
	private final ConcurrentHashMap < BvvStackSource<?>, AbstractSpimData<?> > bvvSourceToSpimData;
	
	private final AutoDisplayRange autoDisplayRange = new AutoDisplayRange( this );
	
	/** maps input data to bvv sources **/
	private final ConcurrentHashMap < AbstractSpimData<?>, List<BvvStackSource<?> >> spimDataToBVVSourceList;
	
	private final SkeletonPicker skeletonPicker = new SkeletonPicker();
	
	private final VolumePicker volumePicker = new VolumePicker()
			.setHalfWindow( BVBSettings.nClickHalfArea )
			.setRefineRadius( BVBSettings.nClickSnapRadius )
			.setSelectedOnly( BVBSettings.bClickSelectedOnly )
			.setLevel( BVBSettings.bClickFast ? VolumePicker.LEVEL_FAST : 0 );

	/** info about input data (icon, description) **/
	private final ConcurrentHashMap < AbstractSpimData<?>, BVBSpimDataInfo> spimDataToInfo;
	
	public SpimDataWrapper spimDataWrapper;

	/** data sources panel tree model **/
	public DataTreeModel dataTreeModel;
	
	/** hash map of loaded objects **/
	final public ObjectHashStorage objectHashStorage;
	
	/** storage of object properties **/
	final public PropertyRegistry propertyRegistry;
	
	/** registry of codecs for DTO (storage) **/
	final public static ValueCodecRegistry registry = new ValueCodecRegistry();
	
	/** XYZ axis rotation gizmo **/
	final public AxesOverlayRenderer axisOverlay = new AxesOverlayRenderer();
	
	/** multibox that includes shapes instead of default**/
	public MultiBoxOverlayRendererBVB multiBoxOverlayBVB;
	
	String BVVFrameTitle = "BigVolumeBrowser";
	
	final private List< Listener > listeners = new CopyOnWriteArrayList<>();
	
	/** programs embedding BVB, see {@link BVBHost} **/
	final private List< BVBHost > hosts = new CopyOnWriteArrayList<>();
	
	/** true after the BVB window was closed (by the user or by {@link #shutDownAll()}) **/
	private volatile boolean bClosed = false;
	
	/** true while BVV is restarting, its old window closing is not a BVB close **/
	private volatile boolean bRestarting = false;
	
	/** removed shapes waiting to free their GPU memory (on the rendering thread) **/
	private final ConcurrentLinkedQueue< BasicShape > shapesToRelease = new ConcurrentLinkedQueue<>();
	
	boolean bShowBGShader = BVBSettings.bShowRandomShader;

	final VisQuadBG bgQuad = new VisQuadBG();
	
	public boolean bManualTransformMode;

	public static interface Listener 
	{
		/** BVV was restarted (new viewer panel and frame). Called on the thread that restarted it. **/
		public void bvbRestarted();
		
		/** The BVB window was closed (by the user or by {@link BigVolumeBrowser#shutDownAll()}). 
		 *  Called on the Swing event dispatch thread. **/
		default void bvbClosed() {}
	}
	
	//SHAPES FOR NOW	
	//final public Queue<BasicShape> shapes = new ConcurrentLinkedQueue<>();
	public List<BasicShape> shapes = Collections.synchronizedList(new ArrayList<>());
	
	/** transient skeletons: drawn on top of everything, not listed in the UI, not saved **/
	final List<SkeletonShape> transientShapes = new CopyOnWriteArrayList<>();
	
	//DEBUG VISUALIZATION
	ArrayList<VisPolyLineAA> helpLines = new ArrayList<>();
	ArrayList<VolumeBox> helpBoxes = new ArrayList<>();
	
	public BigVolumeBrowser()
	{
		bvvSourceToSpimData = new ConcurrentHashMap<>();
		spimDataToBVVSourceList = new ConcurrentHashMap<>();
		spimDataToInfo = new ConcurrentHashMap<>();
		volumeBoxes = new VolumeBBoxes(this, false);
		volumeBoxes.setVisible( BVBSettings.bShowVolumeBoxes );
		clipBoxes = new VolumeBBoxes(this, true);
		objectHashStorage = new ObjectHashStorage();
		propertyRegistry = new PropertyRegistry();
		
	}
	
	/** starting as plugin from ImageJ/FIJI **/
	@Override
	public void run( String arg )
	{
		
		startBVB("");
		
	}
	
	/** 
	 * Starts BVB with a host (a program embedding it, see {@link BVBHost}): 
	 * the host's {@link BVBHost#install(BigVolumeBrowser)} runs once BVB's UI is in place.
	 */
	public void startBVB(final String BVVFrameTitle_, final BVBHost host)
	{
		if(host != null)
		{
			hosts.add( host );
			listeners.add( host );
		}
		startBVB( BVVFrameTitle_ );
	}
	
	public void startBVB(String BVVFrameTitle_)
	{
		//switch to FlatLaf theme		
		try {
			String sUIName = UIManager.getLookAndFeel().getDescription();
			//already a flatlaf, let's see if it is dark or not
			if(sUIName.toLowerCase().contains( "flatlaf" ))
			{
				//dark theme, let's change the colors
				if(sUIName.toLowerCase().contains( "dark" ) || sUIName.toLowerCase().contains( "darcula")) 
				{
					BVBSettings.sUITheme = "dark/";
				}
			}
			else
			{
				UIManager.setLookAndFeel( new FlatIntelliJLaf() );
			    FlatLaf.registerCustomDefaultsSource( "flatlaf" );
			    FlatIntelliJLaf.setup();
			}
			//System.out.println(sUIName);

		} catch( Exception ex ) {
		    System.err.println( "Failed to initialize LaF" );
		}
		if(!BVVFrameTitle_.equals( "" ))
		{
			this.BVVFrameTitle = BVVFrameTitle_;
		}
		
		dataTreeModel = new DataTreeModel();
		
		spimDataWrapper = new SpimDataWrapper(this);
		
		if(bvv == null)
		{
			setInputLock( true );
			
			initBVV();		
			
			//setup control panel
			bvbCards = new BVBCards(this);
			
			bvbCards.installCards();
			
			setInputLock( false );

			showOverlayText( "Drop files here...", 5000, TextPosition.CENTER );

			if(bShowBGShader)
			{
				showNoise();
			}
			bvvFrame.getSplitPanel().setDividerLocation( 400 );
			bvvViewer.timePointListeners().add( this );
			for(final BVBHost host : hosts)
				installHost( host );
		}
		propertyRegistry.bindBVB( this );
		if(BVBSettings.bFirstStart)
		{
			String message  = "<html>Looks like it is the first time that BVB runs on this PC.<br />"
					+ "Please set up 3D rendering parameters (at least GPU cache size).<br />"
					+ "We are going to invoke the settings dialog.</html>";
			String[] options = {"OK"};
			JOptionPane.showOptionDialog(null, message, "Let's set up BVB", 
					JOptionPane.PLAIN_MESSAGE, JOptionPane.INFORMATION_MESSAGE, null, options, options[0]);
			bvbActions.runSettingsCommand();
			BVBSettings.bFirstStart = false;
			ij.Prefs.set( "BVB.bFirstStart", BVBSettings.bFirstStart );
				
		}
	}
	
	void initBVV()
	{
	
		//start empty bvv
		bvv = BvvFunctions.show( Bvv.options().
				dCam(BVVSettings.dCam).
				dClipNear(BVVSettings.dClipNear).
				dClipFar(BVVSettings.dClipFar).				
				renderWidth( BVVSettings.renderWidth).
				renderHeight( BVVSettings.renderHeight).
				numDitherSamples( BVVSettings.numDitherSamples ).
				cacheBlockSize( BVVSettings.cacheBlockSize ).
				maxCacheSizeInMB( BVVSettings.maxCacheSizeInMB ).
				ditherWidth(BVVSettings.ditherWidth).
				frameTitle(BVVFrameTitle)				
				);
		
		bvvHandle = ( BvvHandleFrame ) bvv.getBvvHandle();
		
		bvvViewer = bvvHandle.getViewerPanel();
		bvvViewer.transformListeners().add( t -> 
		{
			for(final BVBHost host : hosts)
				host.viewChanged( t.copy() );
		});

		bgQuad.bindBVV( bvvViewer );
		renderSorter = new RenderSorter(this);
		renderSorter.initBuffer();

		//get renderScene
		bvvViewer.setRenderScene(this::renderOpaque);
		bvvViewer.setRenderSceneTransparent(this::renderTransparent);

		bvvFrame = bvvHandle.getBigVolumeViewer().getViewerFrame();
		final VolumeViewerFrame thisFrame = bvvFrame;
		bvvFrame.addWindowListener( new WindowAdapter()
		{
			@Override
			public void windowClosed( final WindowEvent e )
			{
				//a restart closes the old frame, that is not a close of BVB
				if(bRestarting || thisFrame != bvvFrame)
					return;
				bClosed = true;
				for(final Listener l : listeners)
					l.bvbClosed();
			}
		});
		
		//add midi panel controls
		
		try 
		{
			final XTouchMiniMCUControlPanel controlPanel = XTouchMiniMCUControlPanel.build();
			new MCUBVVControls(
				bvvHandle.getViewerPanel(),
				controlPanel);
		} 
		catch (final Exception e) {}	 
		
		bvbActions = new BVBActions(this);
		setCanvasBGColor(BVBSettings.canvasBGColor);
		Prefs.showScaleBar( BVBSettings.bShowScaleBar);
		
		axisOverlay.bindViewer( bvvViewer );
		bvvViewer.getDisplay().overlays().add( axisOverlay );
		axisOverlay.setEnabled( BVBSettings.bShowAxisOverlay );
		
		Prefs.showMultibox( false );
		multiBoxOverlayBVB = new MultiBoxOverlayRendererBVB(this);
		bvvViewer.getDisplay().overlays().add( multiBoxOverlayBVB );
		multiBoxOverlayBVB.setEnabled( BVBSettings.bShowMultiBox );
		objectHashStorage.clear();
		
		//load files dragged from the OS onto the window (canvas and side panel)
		final BVBFileDropHandler dropHandler = new BVBFileDropHandler(this);
		bvvFrame.getRootPane().setTransferHandler( dropHandler );
		if(bvvViewer.getDisplayComponent() instanceof JComponent)
		{
			((JComponent) bvvViewer.getDisplayComponent()).setTransferHandler( dropHandler );
		}
	}
	
	public void shutDownAll()
	{
		closeBVV();
	}
	
	void closeBVV()
	{
		bvvViewer.stop();
		bvvFrame.dispose();		
	}
	
	public synchronized void setInputLock(boolean bLockMode)
	{
		bInputLock = bLockMode;
	}
	
	public boolean getInputLock()
	{
		return bInputLock;
	}
	
	public void repaintBVV()
	{
		bvvViewer.requestRepaint();
	}
	
	/** 
	 * Shows a text over the viewer for some time (default overlay color). Can be called from any thread:
	 * the viewer's overlay list is not thread-safe, so the text is added on the Swing event thread.
	 */
	public void showOverlayText(final String text, final long durationMs, final TextPosition position)
	{
		final ColorTextOverlayAnimator overlay = new ColorTextOverlayAnimator( text, durationMs, position, BVBSettings.canvasOverlayColor );
		if(SwingUtilities.isEventDispatchThread())
		{
			bvvViewer.addOverlayAnimator( overlay );
		}
		else
		{
			SwingUtilities.invokeLater( () -> 
			{
				if(bvvViewer != null)
					bvvViewer.addOverlayAnimator( overlay );
			});
		}
	}
	
	public ValuePair<AbstractSpimData<?>,List< BvvStackSource< ? > >> loadBDVHDF5(String xmlFileName)
	{
		return loadFromDiskBDVorBF(xmlFileName, 0);	
	}
	

	public ValuePair<AbstractSpimData<?>,List< BvvStackSource< ? > >> loadBioFormats(String imageFileName)
	{
		return loadFromDiskBDVorBF(imageFileName, 1);
	}
	
	public ValuePair<AbstractSpimData<?>, List< BvvStackSource< ? > >> addSource(final Source<?> src)
	{		
		return addSource(src, src.getName(), dataTreeModel.getIconDataDefault());
	}

	public ValuePair<AbstractSpimData<?>,List< BvvStackSource< ? > >> addSource(final Source<?> src, final ImageIcon icon)
	{		
		return addSource(src, src.getName(), icon);
	}
	
	public ValuePair<AbstractSpimData<?>,List< BvvStackSource< ? > >> addSource(final Source<?> src, String sourceName, final ImageIcon icon)
	{
		final AbstractSpimData<?> spimData = SourcesToSpimDataBvv.spimDataSourcesListWrap( Collections.singletonList(src), Collections.singletonList( src.getName() ) );
		final BVBSpimDataInfo info = new BVBSpimDataInfo(sourceName, icon);
		return addSpimData(spimData, info);
	}
	
	public ValuePair<AbstractSpimData<?>, List< BvvStackSource< ? > >> addSourcesList(final List< Source< ? > > srcs, String groupName, List<String> sourceNames, final ImageIcon icon)
	{
		final AbstractSpimData<?> spimData = SourcesToSpimDataBvv.spimDataSourcesListWrap( srcs, sourceNames );
		final BVBSpimDataInfo info = new BVBSpimDataInfo(groupName, icon);
		return addSpimData(spimData, info);
	}
	
	
	public ValuePair<AbstractSpimData<?>,List< BvvStackSource< ? > >> addRAI(final RandomAccessibleInterval<?> rai, String raiName, final ImageIcon icon)
	{
		final AbstractSpimData<?> spimData = RAIToSpimDataBvv.getSpimData( rai );
		final BVBSpimDataInfo info = new BVBSpimDataInfo(raiName, icon);
		return addSpimData(spimData, info);
	}
	
	public ValuePair<AbstractSpimData<?>, List< BvvStackSource< ? > >> addRAI(final RandomAccessibleInterval<?> rai)
	{
		String raiName = "RAI_"+Integer.toString(BVBSettings.nAddedRAINumber);
		BVBSettings.nAddedRAINumber++;
		return addRAI(rai, raiName, dataTreeModel.getIconDataDefault());
	}
	
	public ValuePair<AbstractSpimData<?>,List< BvvStackSource< ? > >> addImagePlus(final ImagePlus imp)
	{
		final ValuePair< AbstractSpimData< ? >, BVBSpimDataInfo > spimDataInfo = spimDataWrapper.createSpimDataImagePlus(imp);
		return addSpimData(spimDataInfo.getA(), spimDataInfo.getB());
	}
	
	/** Adds a z-stack that is still being written as a series of TIFF files.
	 * Parts of the stack appear as their files are completed. Starts the folder watcher
	 * (polling every pollMillis) if it was not started yet. **/
	public ValuePair<AbstractSpimData<?>, List< BvvStackSource< ? > >> addLiveTiffStack(final LiveTiffStack live, final String name, final long pollMillis)
	{
		live.addFileReadyListener( k -> repaintBVV() );
		final BVBSpimDataInfo info = new BVBSpimDataInfo(name, dataTreeModel.getIconDataDefault());
		//most of the data is not there yet
		info.bAutoRange = false;
		final ValuePair<AbstractSpimData<?>, List< BvvStackSource< ? > >> out = addSpimData(live.getSpimData( name ), info);
		live.start( pollMillis );
		return out;
	}

	/** live N5/Zarr datasets opened in this BVB **/
	public final List< LiveN5ImgLoader > liveN5Loaders = new CopyOnWriteArrayList<>();
	
	/** ends live mode of all live N5/Zarr datasets: missing blocks are shown as empty from now on **/
	public void stopLiveUpdates()
	{
		for(final LiveN5ImgLoader live : liveN5Loaders)
			live.finish();
		liveN5Loaders.clear();
	}
	
	/** Adds an N5/Zarr/OME-NGFF dataset that is still being written (see LiveN5ImgLoader).
	 * Starts retrying missing blocks every pollMillis. **/
	public ValuePair<AbstractSpimData<?>, List< BvvStackSource< ? > >> addLiveN5(final LiveN5ImgLoader live, final String name, final List<String> channelNames, final long pollMillis)
	{
		live.addArrivalListener( this::repaintBVV );
		liveN5Loaders.add( live );
		final BVBSpimDataInfo info = new BVBSpimDataInfo(name, dataTreeModel.getIconZarr());
		//most of the data is not there yet
		info.bAutoRange = false;
		final ValuePair<AbstractSpimData<?>, List< BvvStackSource< ? > >> out = addSpimData(live.getSpimData( channelNames ), info);
		live.start( pollMillis );
		return out;
	}
	
	public ValuePair<AbstractSpimData<?>, List< BvvStackSource< ? > >> addSpimData(final AbstractSpimData<?> spimData, final BVBSpimDataInfo info)
	{
		final ValuePair<AbstractSpimData<?>, List< BvvStackSource< ? > >> out = addSpimData(spimData);
		if(out != null)
		{
			spimDataToInfo.put( spimData, info );
			final DataTreeNode dataNode = dataTreeModel.addData( spimData, out.getB(), info);
			if(info.sourceSettings.size() != 0)
			{
				info.applySourceSettings( out.getB() );
			}
			if(info.bAutoRange)
			{
				autoDisplayRange.start( spimData, out.getB(), info );
			}
			objectHashStorage.addBVVSources( out.getB(), info );
			SelectLoadedSource selector = new SelectLoadedSource(this, dataNode, out.getB());
			selector.start();
			//this.bvbCards.panelData.selectDataNode( dataNode );
		}
		return out;
	}
	
	/** main method adding spimdata to BVV **/	
	ValuePair<AbstractSpimData<?>, List< BvvStackSource< ? > >> addSpimData(final AbstractSpimData<?> spimData)
	{
	
		if(spimData == null)
			return null;

		if(bvv == null)
		{
			startBVB(BVVFrameTitle);
		}
		//let's check it we have some timepoints already (if only shapes are loaded)
		final int nPrevTPN = bvvViewer.state().getNumTimepoints();
		//add data to BVV
		List< BvvStackSource< ? > > bvvSources = BvvFunctions.show(spimData, Bvv.options().addTo( bvv ));
		
		//see if we reset timepoint number
		if(bvvViewer.state().getNumTimepoints() < nPrevTPN)
		{
			bvvViewer.state().setNumTimepoints( nPrevTPN );
		}
		//check for display settings stored in spimdata,
		//a problem there should not leave the sources half-added
		try
		{
			applyStoredDisplaySettings( spimData, bvvSources );
		}
		catch ( Exception e )
		{
			IJ.log( "BVB: could not apply display settings stored in the dataset (" + e.toString() + ")." );
			e.printStackTrace();
		}
		
		spimDataToBVVSourceList.put( spimData, bvvSources );
		
		for (BvvStackSource< ? > bvvSource : bvvSources) 
		{
			bvvSourceToSpimData.put( bvvSource, spimData );
		}
		bShowBGShader = false;
		updateSceneRender();
		
		if( BVBSettings.bFocusOnSourcesOnLoad )
		{
			this.focusOnSources( bvvSources );			
		}

		return new ValuePair< >( spimData, bvvSources);
	}

	/** 
	 * New images without a chosen display range (it is the full one, 0-255 or 0-65535) get one from their values, 
	 * shortly after they are added. Call this right after adding if the source should keep the full range. 
	 */
	public void keepDisplayRange(final BvvStackSource< ? > bvvSource)
	{
		autoDisplayRange.keep( bvvSource );
	}
	
	/** false if it was removed (or replaced by a new one after a restart) **/
	boolean isSourceAdded(final BvvStackSource< ? > bvvSource)
	{
		return bvvSourceToSpimData.containsKey( bvvSource );
	}

	/** applies display range, color and LUT stored as view setup attributes **/
	void applyStoredDisplaySettings(final AbstractSpimData<?> spimData, final List< BvvStackSource< ? > > bvvSources)
	{
		@SuppressWarnings( "unchecked" )
		List<BasicViewSetup> views = ( List< BasicViewSetup > ) (spimData.getSequenceDescription().getViewSetupsOrdered());
		int nSetup = 0;
		for(BasicViewSetup view : views)
		{	
			boolean bLutSet = false;
			
			Map< String, Entity > attr = view.getAttributes();
			if(attr == null)
			{
				nSetup ++;
				continue;
			}
			
			for (Map.Entry<String, Entity> entry : attr.entrySet()) 				
			{			
				if(entry.getKey().equals( "displaysettings"))
				{
					Displaysettings sett = ( Displaysettings ) entry.getValue();
					bvvSources.get( nSetup ).setDisplayRange( sett.min, sett.max );
					if(!bLutSet && views.size() > 1)
						bvvSources.get( nSetup ).setColor(new ARGBType(ARGBType.rgba( sett.color[0], sett.color[1], sett.color[2], 255 ) ));
				}
				//check if there is a FIJI lut name stored
				if(entry.getKey().equals( "lutnamefiji"))
				{
					LUTNameFIJI lutName = ( LUTNameFIJI ) entry.getValue();
					if(!lutName.sLUTName.equals( "" ))
					{
						bvvSources.get( nSetup ).setLUT( lutName.sLUTName );
						bLutSet = true;
					}
				}
			}
			nSetup ++;
		}
	}
	
	/**
	 * Opens an image from a path or URI without dialogs and adds it to BVB: 
	 * BDV XML/HDF5, OME-Zarr (local or http/s3), N5 or anything Bio-Formats reads.
	 * Call it from a background thread (it reads metadata and maybe the network); it waits until the sources are added.
	 * See {@link DataOpener#open(BigVolumeBrowser, String)}. 
	 * Read the pixels with {@link #getSourceRAI(BvvStackSource, int, int)}.
	 * @return the SpimData and its BVV sources, one per channel
	 */
	public ValuePair<AbstractSpimData<?>, List< BvvStackSource< ? > >> openData(final String location) throws IOException
	{
		return DataOpener.open( this, location );
	}
	
	/**
	 * The BDV source (image data and transforms) behind a BVV source.
	 * It is the non-volatile one: reading pixels from it waits until they are loaded,
	 * and for chunked formats (OME-Zarr, N5, BDV HDF5) it shares the memory cache with the viewer.
	 */
	public Source< ? > getSpimSource(final BvvStackSource< ? > bvvSource)
	{
		return bvvSource.getSources().get( 0 ).getSpimSource();
	}
	
	/** all volume sources in BVB (one per channel of each data entry), in no particular order **/
	public List< BvvStackSource< ? > > getAllSources()
	{
		final List< BvvStackSource< ? > > all = new ArrayList<>();
		for(final List< BvvStackSource< ? > > list : spimDataToBVVSourceList.values())
			all.addAll( list );
		return all;
	}
	
	/** settings of {@link #pickVolume} (click area, snap radius, selected volumes only, resolution level); the "Click in 3D" card sets them **/
	public VolumePicker getVolumePicker()
	{
		return volumePicker;
	}
	
	/**
	 * The point a click at a canvas position lands on in a volume, as it is rendered (maximum intensity, volumetric 
	 * or surface, with its alpha range and clipping), at the current timepoint. See {@link VolumePicker}.
	 * Reads pixels and waits for them: call it from a background thread.
	 * @param canvasPoint position in the viewer canvas, pixels (as in a mouse event on {@code bvvViewer.getDisplay().getComponent()})
	 * @param bvvSource the volume to pick in, or null for the visible volume hit closest to the viewer
	 * @return null if the click misses
	 */
	public VolumePick pickVolume(final java.awt.Point canvasPoint, final BvvStackSource< ? > bvvSource)
	{
		return bvvSource == null ? volumePicker.pick( this, canvasPoint ) : volumePicker.pick( this, canvasPoint, bvvSource );
	}
	
	/**
	 * As {@link #pickVolume(java.awt.Point, BvvStackSource)}, but where the click crosses several bright structures 
	 * it lands on the one nearest in depth to a point, for example the last node of a path being traced 
	 * (see {@link VolumePicker}). Reads pixels: call it from a background thread.
	 * @param near a point in world coordinates, or null for {@link #pickVolume(java.awt.Point, BvvStackSource)}
	 */
	public VolumePick pickVolume(final java.awt.Point canvasPoint, final BvvStackSource< ? > bvvSource, final double [] near)
	{
		return volumePicker.pick( this, canvasPoint, bvvSource, near );
	}
	
	/** settings of {@link #pickSkeleton} (click tolerance) **/
	public SkeletonPicker getSkeletonPicker()
	{
		return skeletonPicker;
	}
	
	/**
	 * The skeleton branch and node a click at a canvas position lands on, as the skeletons are drawn now 
	 * (tubes or lines, node spheres, clipping, timepoint). See {@link SkeletonPicker}. Any thread.
	 * @param canvasPoint position in the viewer canvas, pixels (as in a mouse event on {@code bvvViewer.getDisplay().getComponent()})
	 * @return null if no skeleton is hit
	 */
	public SkeletonPick pickSkeleton(final java.awt.Point canvasPoint)
	{
		return skeletonPicker.pick( this, canvasPoint );
	}
	
	/** the skeleton nearest to a canvas point on the screen, however far (see {@link SkeletonPicker#pickNearest}); null if none is shown **/
	public SkeletonPick pickNearestSkeleton(final java.awt.Point canvasPoint)
	{
		return skeletonPicker.pickNearest( this, canvasPoint );
	}
	
		/** number of resolution levels of a source (level 0 is full resolution) **/
	public int getNumLevels(final BvvStackSource< ? > bvvSource)
	{
		return getSpimSource( bvvSource ).getNumMipmapLevels();
	}
	
	/**
	 * Pixels of one timepoint and resolution level of a source, as a 3D image (x, y, z) in voxel coordinates.
	 * Reading waits until the data is loaded (no blank blocks), and uses the same cache as the viewer 
	 * for chunked formats, so wrap a region of it (for example with {@code Views.interval}) and copy it 
	 * for tracing rather than reading the whole of a big level. 
	 * Use {@link #getSourceTransform(BvvStackSource, int, int)} to go from voxels to world (calibrated) coordinates.
	 * Any thread.
	 * @param timePoint timepoint index (as in the BVB time slider)
	 * @param level resolution level, 0 is full resolution, see {@link #getNumLevels(BvvStackSource)}
	 * @throws IllegalArgumentException if the source has no data at this timepoint or level
	 */
	@SuppressWarnings( "unchecked" )
	public < T extends RealType< T > > RandomAccessibleInterval< T > getSourceRAI(final BvvStackSource< ? > bvvSource, final int timePoint, final int level)
	{
		final Source< ? > src = getSpimSource( bvvSource );
		if(level < 0 || level >= src.getNumMipmapLevels())
			throw new IllegalArgumentException( "Level " + level + " does not exist, source " + src.getName() + " has " + src.getNumMipmapLevels() + " levels." );
		if(!src.isPresent( timePoint ))
			throw new IllegalArgumentException( "Source " + src.getName() + " has no data at timepoint " + timePoint + "." );
		return ( RandomAccessibleInterval< T > ) src.getSource( timePoint, level );
	}
	
	/**
	 * Voxel to world (calibrated) transform of a timepoint and level of a source, as displayed: 
	 * it includes the file's calibration and any transform applied in BVB (Transform card). 
	 * Skeleton and shape coordinates are in this world space.
	 */
	public AffineTransform3D getSourceTransform(final BvvStackSource< ? > bvvSource, final int timePoint, final int level)
	{
		final AffineTransform3D transform = new AffineTransform3D();
		getSpimSource( bvvSource ).getSourceTransform( timePoint, level, transform );
		return transform;
	}
	
	/** 
	 * Size of a voxel of this level in world units along the voxel x, y and z axes
	 * (lengths of the transform's columns, so it holds for rotated data too). Unit: {@code getSpimSource(src).getVoxelDimensions().unit()}.
	 */
	public double[] getVoxelSize(final BvvStackSource< ? > bvvSource, final int timePoint, final int level)
	{
		final AffineTransform3D t = getSourceTransform( bvvSource, timePoint, level );
		final double [] size = new double[3];
		for(int d = 0; d < 3; d++)
			size[d] = Math.sqrt( t.get( 0, d ) * t.get( 0, d ) + t.get( 1, d ) * t.get( 1, d ) + t.get( 2, d ) * t.get( 2, d ) );
		return size;
	}
	
	/** nType 0 - BDV, nType 1 - BioFormats/TIF **/
	ValuePair<AbstractSpimData<?>, List< BvvStackSource< ? > >> loadFromDiskBDVorBF(String sFilename, final int nType)
	{		
		final ValuePair< AbstractSpimData< ? >, BVBSpimDataInfo > spimDataInfo = 
				spimDataWrapper.createSpimDataBDVorBF(sFilename, nType);
		return addSpimData(spimDataInfo.getA(), spimDataInfo.getB());

	}

//	public ValuePair<AbstractSpimData<?>, List< BvvStackSource< ? > >> loadZarr(String sLocation)
//	{		
//		final ValuePair< AbstractSpimData< ? >, BVBSpimDataInfo > spimDataInfo = spimDataWrapper.createSpimDataZarr( sLocation );
//		return null;
//
//	}
	
	public synchronized void addShape(final BasicShape shape)
	{
		final ArrayList<BasicShape> shapesadd = new ArrayList<>();
		shapesadd.add( shape );
		addShapes(shapesadd, shape.toString());
		
	}
	
	public synchronized void addShapes(final List<BasicShape> shapes_in, String shapeGroupName)
	{
		addShapes(shapes_in, shapeGroupName, BVBSettings.bFocusOnSourcesOnLoad);
	}
	
	/** adds shapes as one group, bFocus: zoom the view on them and select them in the data panel **/
	public synchronized void addShapes(final List<BasicShape> shapes_in, String shapeGroupName, boolean bFocus)
	{
		for(final BasicShape sh:shapes_in)
		{
			shapes.add( sh );
		}
		bvbCards.panelShapes.updateShapesTableUI();
		DataTreeNode shapeNode = dataTreeModel.addData( shapes_in, shapeGroupName, dataTreeModel.getIconGroupShape() );
		objectHashStorage.addShapes( shapes_in, shapeGroupName );
		updateSceneRender();
		
		bShowBGShader = false;
		
		if( bFocus )
		{						
			this.focusOnRealInterval( CenterZoomBVV.getIntervalFromObjectsList( this, shapes_in ) );
			this.bvbCards.panelData.selectDataNode( shapeNode );
		}
		
	}
	
	public void removeShape(final BasicShape shape)
	{
		removeShapes( Collections.singletonList( shape ) );
	}
	
	/** Removes shapes from BVB (scene, shapes table and data panel). 
	 * Can be called from any thread, the UI is updated on the Swing event dispatch thread. **/
	public void removeShapes(final Collection<? extends BasicShape> shapesToRemove)
	{
		final ArrayList<BasicShape> toRemove = new ArrayList<>(shapesToRemove);
		//transient skeletons are not in the UI
		for(final BasicShape sh : shapesToRemove)
		{
			if(sh instanceof SkeletonShape && transientShapes.remove( sh ))
			{
				toRemove.remove( sh );
				shapesToRelease.add( sh );
				if(bvvViewer != null)
				{
					repaintBVV();
				}
			}
		}
		if(toRemove.isEmpty())
			return;
		//on the EDT, so it is ordered with addSkeleton/addShapes calls queued before
		runOnEDT(() -> 
		{
			shapes.removeAll( toRemove );
			shapesToRelease.addAll( toRemove );
			if(bvbCards != null)
			{
				//selection is by table rows, which have moved
				bvbCards.panelShapes.tableShapes.clearSelection();
				bvbCards.panelShapes.updateShapesTableUI();
			}
			if(dataTreeModel != null)
			{
				dataTreeModel.removeShapes( toRemove );
			}
			objectHashStorage.removeObjects( toRemove );
			if(bvvViewer != null)
			{
				updateSceneRender();
			}
		});
	}
	
	/**
	 * Adds a skeleton (for example, a traced neuron) to BVB as its own entry in the data panel.
	 * Does not change the view.
	 * <p>
	 * Can be called from any thread. The tube mesh is built on the calling thread, 
	 * so for large skeletons call it from a background thread. 
	 * The UI is updated on the Swing event dispatch thread.
	 * 
	 * @param name name shown in the shapes table and the data panel
	 * @param data skeleton branches in world coordinates; do not change it after this call
	 * @return the skeleton shape, the handle for {@link #replaceSkeleton} and {@link #removeSkeleton}.
	 * It can also be used to change how the skeleton is drawn (color, surface render, time point...).
	 */
	public SkeletonShape addSkeleton(final String name, final SkeletonData data)
	{
		return addSkeleton( name, data, false );
	}
	
	/** as {@link #addSkeleton(String, SkeletonData)}, bFocus: zoom the view on the skeleton **/
	public SkeletonShape addSkeleton(final String name, final SkeletonData data, final boolean bFocus)
	{
		final SkeletonShape skeleton = new SkeletonShape( data, name );
		final ArrayList<BasicShape> list = new ArrayList<>();
		list.add( skeleton );
		runOnEDT( () ->
		{
			if(bvv == null)
			{
				startBVB( BVVFrameTitle );
			}
			addShapes( list, name, bFocus );
		});
		return skeleton;
	}
	
	/** 
	 * Replaces all branches of a skeleton added with {@link #addSkeleton}.
	 * Display settings (color, render mode, time point, transform...) are kept.
	 * <p>
	 * Can be called from any thread. The mesh is built on the calling thread
	 * and shown at the next repaint.
	 */
	public void replaceSkeleton(final SkeletonShape skeleton, final SkeletonData data)
	{
		skeleton.setSkeletonData( data );
		if(bvvViewer != null)
		{
			repaintBVV();
		}
	}
	
	/** removes a skeleton added with {@link #addSkeleton} or {@link #addTransientSkeleton}. 
	 * Can be called from any thread. **/
	public void removeSkeleton(final SkeletonShape skeleton)
	{
		removeShape( skeleton );
	}
	
	/**
	 * Changes the colors of some branches of a skeleton, without rebuilding its mesh.
	 * Use it to recolor many branches at once (for example, color by a measurement).
	 * <p>
	 * Can be called from any thread. Shown at the next repaint.
	 * 
	 * @param colors branch id → ARGB: one value for the whole branch, one per node, 
	 * or null to use the shape color for that branch. Ids not in the skeleton are ignored.
	 */
	public void recolorSkeleton(final SkeletonShape skeleton, final Map<Integer, int[]> colors)
	{
		skeleton.setBranchColors( colors );
		if(bvvViewer != null)
		{
			repaintBVV();
		}
	}
	
	/**
	 * Adds a transient skeleton, for example the path being traced right now.
	 * It is drawn on top of volumes and other shapes, is not listed in the shapes table 
	 * or the data panel, and is not saved in scenes.
	 * Update it with {@link #replaceSkeleton} and {@link #recolorSkeleton}, 
	 * remove it with {@link #removeSkeleton}.
	 * <p>
	 * Can be called from any thread. The mesh is built on the calling thread.
	 */
	public SkeletonShape addTransientSkeleton(final SkeletonData data)
	{
		final SkeletonShape skeleton = new SkeletonShape( data, "transient" );
		transientShapes.add( skeleton );
		if(bvvViewer != null)
		{
			repaintBVV();
		}
		return skeleton;
	}
	
	/** true after the BVB window was closed **/
	public boolean isClosed()
	{
		return bClosed;
	}
	
	/** runs now if on the Swing event dispatch thread, otherwise queues it there (in call order) **/
	static void runOnEDT(final Runnable r)
	{
		if(SwingUtilities.isEventDispatchThread())
		{
			r.run();
		}
		else
		{
			SwingUtilities.invokeLater( r );
		}
	}
	
	public void renderOpaque(final GL3 gl, final RenderData data)
	{
		//free GPU memory of removed shapes (needs the GL context)
		BasicShape removed;
		while((removed = shapesToRelease.poll()) != null)
		{
			if(!shapes.contains( removed ) && !transientShapes.contains( removed ))
			{
				removed.releaseGPU( gl );
			}
		}

		//set canvas background color
		if(!bShowBGShader)
		{
			gl.glClearColor(BVBSettings.canvasBGColor.getRed()/255.0f, BVBSettings.canvasBGColor.getGreen()/255.0f, BVBSettings.canvasBGColor.getBlue()/255.0f, 1.0f);
		}
		else
		{
			gl.glClearColor(0.0f, 0.0f, 0.0f, 1.0f);			
		}
		renderSorter.drawOpaque( gl, data );

		//BG
		if(bShowBGShader)
		{
			bgQuad.drawQuad( gl );
		}
		//DEBUG
//		for(VisPolyLineAA line:helpLines)
//		{
//			line.draw( gl, pvm );
//		}
//		
//		for(VolumeBox box:helpBoxes)
//		{
//			box.draw( gl, pvm, vm, screen_size, nTimePoint );
//		}
		
//		System.out.println(gl.glGetString( GL.GL_VENDOR ));
//		System.out.println(gl.glGetString( GL.GL_RENDERER ));
	}
	
	@SuppressWarnings( "unused" )
	public void renderTransparent(final GL3 gl, final RenderData data, final OffScreenFrameBufferWithDepth sceneVolBuffer)
	{
		renderSorter.drawTransparent(gl, sceneVolBuffer);
		renderSorter.drawOnTop( gl, transientShapes );
//		//get viewport size and transform matrices 
//		int [] screen_size = new int [] {(int)data.getScreenWidth(), (int) data.getScreenHeight()};
//		final Matrix4f pvm = new Matrix4f( data.getPv() );
//		final Matrix4f view = MatrixMath.affine( data.getRenderTransformWorldToScreen(), new Matrix4f() );
//		final Matrix4f vm = MatrixMath.screen( data.getDCam(), screen_size[0], screen_size[1], new Matrix4f() ).mul( view );
//
//		final int nTimePoint = bvvViewer.state().getCurrentTimepoint();
//
//		if( BVBSettings.bWeightedOIT )
//		{
//			fboTransparent.bind( gl );
//			gl.glDepthMask(true);
//			sceneVolBuffer.drawQuadOnlyDepth( gl, true );
//			gl.glBlendFunc( GL.GL_ONE, GL.GL_ONE ); // Additive RGB + alpha
//			gl.glBlendEquation( GL.GL_FUNC_ADD );
//		}
//		int shapeN = shapes.size();
//		//disable depth writing
//		gl.glDepthMask(false);
//		for(int i = 0; i < shapeN; i++)
//		{
//			final BasicShape sh = shapes.get( i );			
//			if( sh.isTransparent() )
//				sh.draw( gl, pvm, vm, screen_size, nTimePoint, BVBSettings.bWeightedOIT  );
//		}
//		//draw boxes around volume
//		volumeBoxes.draw( gl, pvm, vm, screen_size, nTimePoint, BVBSettings.bWeightedOIT );
//		//draw clip boxes
//		clipBoxes.draw( gl, pvm, vm, screen_size, nTimePoint, BVBSettings.bWeightedOIT );
//		
//		gl.glDepthMask(true);
//		if(BVBSettings.bWeightedOIT)
//		{
//			fboTransparent.unbind( gl, false );
//			gl.glBlendFunc( GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA );
//			gl.glDisable( GL_DEPTH_TEST );	
//			fboTransparent.drawQuadAlpha( gl );
//		}
	}
	
	public void showVolumeBoxes(boolean bShow)
	{
		if(bShow)
		{
			volumeBoxes.updateVolumeBoxes();
		}
		volumeBoxes.setVisible( bShow );
		BVBSettings.bShowVolumeBoxes = bShow;
		ij.Prefs.set("BVB.bShowVolumeBoxes", bShow);
		
		repaintBVV();
	}
	
	
	public void updateSceneRender()
	{
		volumeBoxes.updateVolumeBoxes();
		clipBoxes.updateClipBoxes();
		
		bvvViewer.requestRepaint();
	}
	
	@Override
	public void timePointChanged( int timePointIndex )
	{
		for(final BVBHost host : hosts)
			host.timePointChanged( timePointIndex );
		updateSceneRender();
		
		//in case the scale changed (for BDV XML)
		if(bvbCards != null)
		{
			if(bvbCards.transformPanel.transformSetups != null)
				bvbCards.transformPanel.updateGUI();
		}
	}
	
	public void settingsDialogBVV()
	{
		this.bvbActions.runSettingsCommand();
	}
	
	public void focusOnSources(final List< BvvStackSource< ? > > bvvSources)
	{
		final ArrayList<SourceAndConverter< ? >> sacList = Misc.bvvSourcesToSaCList(bvvSources);
		
		final RealInterval interval = CenterZoomBVV.getIntervalFromSourcesList(this,sacList);

		focusOnRealInterval(interval);
	}
	
	/** 
	 * moves the view (animated) so that a point is in the middle of the canvas, at the focal plane, which the view 
	 * rotates about; zoom and rotation stay. 
	 * @param world the point in world coordinates 
	 **/
	public void centerViewOn(final double [] world)
	{
		CenterZoomBVV.animateTo( this, CenterZoomBVV.getPointCenteredTransform( this, getView(), world ) );
	}
	
	/** 
	 * moves the view (animated) to a point as {@link #centerViewOn(double[])}, and zooms in until a region around it 
	 * fills a part of the canvas. Never zooms out: if the view is closer than that, it only centers. Rotation stays.
	 * @param world the point in world coordinates
	 * @param region the region in world coordinates, around the point
	 * @param canvasFraction the part of the canvas the region takes, 0 to 1
	 **/
	public void zoomInOn(final double [] world, final RealInterval region, final double canvasFraction)
	{
		CenterZoomBVV.animateTo( this, CenterZoomBVV.getZoomedInTransform( this, getView(), world, region, canvasFraction ) );
	}
	
	/** the current view (world to viewer coordinates), a copy **/
	public AffineTransform3D getView()
	{
		final AffineTransform3D view = new AffineTransform3D();
		bvvViewer.state().getViewerTransform( view );
		return view;
	}
	
	/** moves to a view (animated), for example one kept from {@link #getView()} **/
	public void moveToView(final AffineTransform3D view)
	{
		CenterZoomBVV.animateTo( this, view );
	}
	
	public void focusOnRealInterval(RealInterval interval)
	{
		if(interval != null)
		{
			if(Misc.checkInterval(interval))
			{
				CenterZoomBVV.focusAnimateOnInterval(this, interval, BVBSettings.dFocusScreenFraction);
			}
		}
	}
	
	/** 
	 * Restarts BVV. Main purpose is to update rendering parameters. 
	 * Does nothing (and returns false) if a host blocks restarts, see {@link BVBHost#getRestartBlockReason()}.
	 */
	public boolean restartBVV()
	{
		final String sBlocked = getRestartBlockReason();
		if(sBlocked != null)
		{
			IJ.log( "BVB restart blocked: " + sBlocked );
			return false;
		}
		
		//save Bvv window location and view
		final BVVWindowState bvvWindowState = new BVVWindowState(this);
		bvvWindowState.saveBvvWindowState();
		
		//gather all the spimdata
		final List<AbstractSpimData<?>> spimDataAll = dataTreeModel.getAllSpimData();

		//save settings
		updateSpimDataInfo();
		
		final ArrayList<BVBShapeCollectionInfo> shapesInfo = BVBShapeCollectionInfo.assembleCurrentShapes(this);
		shapes.clear();
		
		//store animation settings
		final StoryDTO story = new StoryDTO();
        story.keyFrameAnimation = bvbCards.animationPanel.kfAnim.toDTO();
        story.bvbObjects = objectHashStorage.toDTO();
        story.timeline = bvbCards.animationPanel.timeline.toDTO();
        
        //store number of timepoints
        final int nTPNumber = bvvViewer.state().getNumTimepoints();

		//now restart	
		bRestarting = true;
		closeBVV();
		clipBoxes.setVisible( false );
		volumeBoxes.setVisible( false );

	    dataTreeModel.clearAllSources();
	    bvvSourceToSpimData.clear();
	    spimDataToBVVSourceList.clear();

        initBVV();
        bRestarting = false;
        clipBoxes.reload();
        volumeBoxes.reload();
        bgQuad.reload();
		clipBoxes.setVisible( BVBSettings.bShowClipBoxes );
		volumeBoxes.setVisible( BVBSettings.bShowVolumeBoxes );
		
		//creates new SelectedObject inside
		bvbCards.setupListeners();

		bvbCards.resetCardsPanels();
	    bvbCards.installCards();
		
		restoreObjects( spimDataAll, shapesInfo );
		
		//restore window location
		bvvWindowState.restoreBvvWindowState();
		bvvViewer.timePointListeners().add( this );
		propertyRegistry.bindBVB( this );
		
		//restore animation settings
		this.bvbCards.animationPanel.restoreStory( story );
		
		bvvViewer.state().setNumTimepoints( nTPNumber );
		
		//hosts add their UI again (new window and cards)
		for(final BVBHost host : hosts)
			installHost( host );
		
		//notify listener that BVB finished restarting
		for(Listener l : listeners)
			l.bvbRestarted();
		return true;
	}
	
	/** puts back volumes and shapes after a restart, without selecting them or moving the view **/
	private void restoreObjects(final List<AbstractSpimData<?>> spimDataAll, final List<BVBShapeCollectionInfo> shapesInfo)
	{
		final boolean focusStore = BVBSettings.bFocusOnSourcesOnLoad;
		BVBSettings.bFocusOnSourcesOnLoad = false;
		try
		{
			for(final AbstractSpimData<?> spimData : spimDataAll)
			{
				addSpimData( spimData, spimDataToInfo.get( spimData ) );
			}
			
			//new GL context for transient skeletons too
			for(final SkeletonShape shape : transientShapes)
			{
				shape.reload();
			}
			
			for(final BVBShapeCollectionInfo shInf : shapesInfo)
			{
				for(final BasicShape shape : shInf.shapes)
				{
					shape.reload();
				}
				addShapes( shInf.shapes, shInf.collectionDescription );
			}
		}
		finally
		{
			BVBSettings.bFocusOnSourcesOnLoad = focusStore;
		}
	}
	
	void updateSpimDataInfo()
	{		
		for (Map.Entry<AbstractSpimData<?>, BVBSpimDataInfo> spimdataE : spimDataToInfo.entrySet()) 
		{
			List< BvvStackSource< ? > > bvvSList = spimDataToBVVSourceList.get( spimdataE.getKey() );
			spimdataE.getValue().storeSourceSettings( bvvSList );
		}
	}
	
	public void setCanvasBGColor(final Color bgColor)
	{
		BVBSettings.canvasBGColor = new Color(bgColor.getRed(),bgColor.getGreen(),bgColor.getBlue(),bgColor.getAlpha());		
		ij.Prefs.set("BVB.canvasBGColor", bgColor.getRGB());
		final Color bbFrameColor = BVBSettings.getInvertedColor(bgColor);
		BVBSettings.canvasOverlayColor = new Color(bbFrameColor.getRed(),bbFrameColor.getGreen(),bbFrameColor.getBlue(),bbFrameColor.getAlpha());		
		ij.Prefs.set("BVB.canvasOverlayColor", bbFrameColor.getRGB());
		bvvViewer.setOverlayTextColor( BVBSettings.canvasOverlayColor  );
		volumeBoxes.setLineColor( bbFrameColor );
		clipBoxes.setLineColor( bbFrameColor );
	}
	
	public List<BvvStackSource<?> > getBVVSourcesList(final AbstractSpimData<?> spimData)
	{
		return spimDataToBVVSourceList.get( spimData );
	}
	
	/** 
	 * Adds a host (a program embedding BVB, see {@link BVBHost}). It also gets the {@link Listener} calls.
	 * If BVB is running, the host's UI is installed now. 
	 */
	public void addBVBHost(final BVBHost host)
	{
		if(host == null || hosts.contains( host ))
			return;
		hosts.add( host );
		listeners.add( host );
		if(bvbCards != null && !bClosed)
			installHost( host );
	}
	
	public void removeBVBHost(final BVBHost host)
	{
		hosts.remove( host );
		listeners.remove( host );
	}
	
	/** null if BVB may restart now, otherwise the first host's reason to block it **/
	public String getRestartBlockReason()
	{
		for(final BVBHost host : hosts)
		{
			final String reason = host.getRestartBlockReason();
			if(reason != null)
				return reason;
		}
		return null;
	}
	
	/** runs the host's install on the Swing thread; a failing host does not break BVB **/
	private void installHost(final BVBHost host)
	{
		final Runnable install = () ->
		{
			try
			{
				host.install( this );
			}
			catch(final Exception exc)
			{
				IJ.log( "BVB: host UI install failed: " + exc );
				exc.printStackTrace();
			}
		};
		if(SwingUtilities.isEventDispatchThread())
		{
			install.run();
		}
		else
		{
			try
			{
				SwingUtilities.invokeAndWait( install );
			}
			catch ( InterruptedException | InvocationTargetException exc )
			{
				IJ.log( "BVB: host UI install failed: " + exc );
			}
		}
	}
	
	/** adds a card (collapsible panel) at the end of the side panel. For hosts, see {@link BVBHost#install}. **/
	public void addCard(final String name, final JComponent panel, final boolean bExpanded)
	{
		bvvFrame.getCardPanel().addCard( name, panel, bExpanded, new Insets( 0, 0, 0, 0 ) );
	}
	
	/** shows the "Click in 3D" card (settings of {@link #pickVolume}), hidden by default; on the Swing thread **/
	public void showClickIn3DCard(final boolean bExpanded)
	{
		removeCard( BVBCards.CARD_CLICK_IN_3D );
		addCard( BVBCards.CARD_CLICK_IN_3D, bvbCards.clickIn3DPanel, bExpanded );
	}
	
	/** removes a card from the side panel, names of BVB's own cards are in {@link BVBCards} **/
	public void removeCard(final String name)
	{
		bvvFrame.getCardPanel().removeCard( name );
	}
	
	public void setCardExpanded(final String name, final boolean bExpanded)
	{
		bvvFrame.getCardPanel().setCardExpanded( name, bExpanded );
	}
	
	/** key bindings of the viewer: install host actions here (ui-behaviour {@code Actions.install}) **/
	public InputActionBindings getKeybindings()
	{
		return bvvHandle.getKeybindings();
	}
	
	/** mouse behaviours of the viewer: install host behaviours here (ui-behaviour {@code Behaviours.install}) **/
	public TriggerBehaviourBindings getTriggerbindings()
	{
		return bvvHandle.getTriggerbindings();
	}
	
	public void addBVBListener(Listener l) 
	{
        listeners.add(l);
    }
	
	public void removeBVBListener(Listener l) 
	{
        listeners.remove(l);
    }
	
	void showNoise()
	{
		new Thread(() -> {
		    while(bShowBGShader)
		    {
		    	try
				{
					Thread.sleep(25);
				}
				catch ( InterruptedException exc )
				{
					exc.printStackTrace();
				}
		    	repaintBVV();
		    }
		}).start();
	}
	
	public static void main(String... args) throws Exception
	{	
		
		new ImageJ();

		//ij.command().run(ConfigureBVVRenderWindow.class,true).get();
		BigVolumeBrowser testBVB = new BigVolumeBrowser(); 
		
		testBVB.startBVB("");
		//testBVB.loadZarr( "/home/eugene/Desktop/projects/BVB/Zarr/smallsetv04.ome.zarr" );
		//testBVB.loadZarr( "/home/eugene/Desktop/projects/BVB/Zarr/idr0079_images.zarr" );
		//testBVB.run("");
		
		
		//testBVB.loadBioFormats( "/home/eugene/Desktop/projects/BVB/HyperStack_cliptest.tif" );
		//testBVB.loadBioFormats( "/home/eugene/Desktop/projects/BigTrace/BT_time_Oane/tracefile.tif" );
		
		//transform test
//		ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > in = testBVB.loadBioFormats( "/home/eugene/Desktop/projects/BVB/HyperStack_test.tif" );
//		BvvStackSource< ? > sourceBVV = in.getB().get( 0 );
//		Source< ? > src = sourceBVV.getSources().get( 0 ).getSpimSource();
//		
//		AffineTransform3D testT = new AffineTransform3D();
//		testT.setTranslation( 50.,50.,0. );
//		testT.scale( 0.1, 0.2, 0.3 );
//		(( TransformedSource< ? > )src).setFixedTransform( testT );
		
		
		
		//testBVB.loadBDVHDF5( "/home/eugene/Desktop/projects/BVB/whitecube.xml" );
		//testBVB.loadBDVHDF5( "/home/eugene/Desktop/projects/BVB/whitecube_2ch.xml" );

		//testBVB.loadBDVHDF5( "/home/eugene/Desktop/projects/BigTrace/BigTrace_data/ExM_MT.xml" );
		//testBVB.loadBioFormats( "/home/eugene/Desktop/projects/BigTrace/BigTrace_data/ExM_MT.tif" );
		//testBVB.loadBDVHDF5( "/home/eugene/Desktop/projects/BigTrace/BigTrace_data/t1-head.xml" );

		//testBVB.loadBDVHDF5( "/home/eugene/Desktop/projects/BigTrace/BigTrace_data/2_channels.xml" );
		//testBVB.loadBDVHDF5( "/home/eugene/Desktop/projects/BVB/HyperStack.xml" );
		//testBVB.loadBDVHDF5( "/home/eugene/Desktop/projects/BVB/trace1514947168.xml" );
		//testBVB.loadBDVHDF5( "/home/eugene/Desktop/projects/BVB/cliptest.xml" );
	}

}
