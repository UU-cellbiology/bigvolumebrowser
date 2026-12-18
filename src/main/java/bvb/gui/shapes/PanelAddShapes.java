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
package bvb.gui.shapes;

import java.awt.Color;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.net.URL;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.TreeMap;

import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker.StateValue;
import javax.swing.filechooser.FileNameExtensionFilter;

import net.imglib2.mesh.Mesh;

import bvb.core.BVBSettings;
import bvb.core.BigVolumeBrowser;
import bvb.gui.ColorTextOverlayAnimator;
import bvb.gui.ColorTextOverlayAnimator.TextPosition;
import bvb.gui.GBCHelper;
import bvb.gui.NumberField;
import bvb.io.shapes.GltfImporter;
import bvb.io.shapes.LASImport;
import bvb.io.shapes.PLYImport;
import bvb.io.shapes.BigTraceImport;
import bvb.io.shapes.SWCImport;
import bvb.io.shapes.TracesImport;
import bvb.io.shapes.SpotsParser;
import bvb.io.shapes.WRLParser;
import bvb.shapes.BasicShape;
import bvb.shapes.MeshShape;
import bvb.shapes.MultiMeshShape;
import bvb.shapes.MultiSpots;
import bvb.shapes.SkeletonData;
import bvb.shapes.SkeletonShape;
import bvb.shapes.Spots;
import bvb.utils.Misc;
import ij.IJ;
import ij.Prefs;

public class PanelAddShapes extends JPanel
{
	final JButton butSpots;
	
	final JButton butMesh;
	
	final JButton butTraces;
	
	final BigVolumeBrowser bvb;
	
	public PanelAddShapes(final BigVolumeBrowser bvb_)
	{
		super(new GridBagLayout());	
		
		bvb = bvb_;

	    GridBagConstraints gbc = new GridBagConstraints();
		URL icon_path = this.getClass().getResource(BVBSettings.sIconPath + BVBSettings.sUITheme + "spots.png");
	    ImageIcon tabIcon = new ImageIcon(icon_path);
	    butSpots = new JButton(tabIcon);
	    butSpots.setToolTipText("Import spots/point cloud\n from text file");
	    butSpots.addActionListener( (e)->loadSpotsDialog());				
	    
		icon_path = this.getClass().getResource(BVBSettings.sIconPath + BVBSettings.sUITheme + "mesh.png");
	    tabIcon = new ImageIcon(icon_path);
	    butMesh = new JButton(tabIcon);
	    butMesh.setToolTipText("Import meshes");
	    butMesh.addActionListener( (e)->loadMeshDialog());				
	    
		icon_path = this.getClass().getResource(BVBSettings.sIconPath + BVBSettings.sUITheme + "traces.png");
	    tabIcon = new ImageIcon(icon_path);
	    butTraces = new JButton(tabIcon);
	    butTraces.setToolTipText("Import traces (neurons, filaments)");
	    butTraces.addActionListener( (e)->loadTracesDialog());				
	    
	    gbc.insets = new Insets(4,3,4,3);

	    gbc.gridx = 0;
	    gbc.gridy = 0;

	    this.add( butSpots,gbc);

	    gbc.gridx++;
	    this.add( butMesh,gbc);

	    gbc.gridx++;
	    this.add( butTraces,gbc);

	}
	
	void loadSpotsDialog()
	{
		loadSpotsDialog(null);
	}
	
	/** shows spots loading dialog, with the file preselected 
	 * (if preselected is not null) **/
	public void loadSpotsDialog(final File preselected)
	{
		SpotsLoadDialog dialSpots = new SpotsLoadDialog(bvb);
		if(preselected != null)
			dialSpots.setFile( preselected );
		dialSpots.show();
		
		//get the values
		if(dialSpots.bAllSuccess)
		{
			if(dialSpots.bLAZfile)
			{
				importLAS(dialSpots.fileSpots);
			}
			else if(dialSpots.bPLYfile)
			{
				importPLY(dialSpots.fileSpots);
			}
			else
			{
				parseSpots(dialSpots);				
			}
		}
	}
	
	public void importLAS (final File filein)
	{
		//show spots size dialog
		JPanel pSpotsParams = new JPanel(new GridBagLayout());
		
		DecimalFormatSymbols symbols = new DecimalFormatSymbols();
		symbols.setDecimalSeparator('.');
		DecimalFormat df3 = new DecimalFormat ("#.##", symbols);
		
		NumberField nfSpotSize = new NumberField(5);
		nfSpotSize.setText(df3.format( Prefs.get( "BVB.spotSizeLAS", 30.0 ) ));
		GridBagConstraints gbc = new GridBagConstraints();
		gbc.gridx = 0;
		gbc.gridy = 0;	
		GBCHelper.alighLoose(gbc);
		pSpotsParams.add(new JLabel("Spots size: "), gbc);
		gbc.gridx++;
		pSpotsParams.add(nfSpotSize, gbc);
		
		int reply = JOptionPane.showConfirmDialog(null, pSpotsParams, "Import spots from LAS/LAZ", 
		        JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
		if (reply == JOptionPane.OK_OPTION) 
		{
			float fSpotSize = Float.parseFloat( nfSpotSize.getText() );
			Prefs.set("BVB.spotSizeLAS", fSpotSize);
			bvb.bvvViewer.addOverlayAnimator( new ColorTextOverlayAnimator( "Loading " + filein.getName() + ",\nplease wait...", 3000, TextPosition.CENTER, BVBSettings.canvasOverlayColor )  );
			LASImport importLAS = new LASImport();
			importLAS.fPointSize = fSpotSize;
			importLAS.filein = filein;

			importLAS.addPropertyChangeListener( (e)->
			{			
				if(importLAS.getState() == StateValue.DONE)
				{
					if(!importLAS.bSpotsRead )
					{
						importLAS.bSpotsRead = true; 
						final Spots importedSpots = importLAS.spotsLAS;
						importedSpots.setName( Misc.getSourceStyleName( filein ) );
						bvb.addShape( importedSpots );
					}
				}
			});
			
			importLAS.execute();
			
		}
	}
	
	public void importPLY (final File filein)
	{

		bvb.bvvViewer.addOverlayAnimator( new ColorTextOverlayAnimator( "Loading " + filein.getName() + ",\nplease wait...", 3000, TextPosition.CENTER, BVBSettings.canvasOverlayColor )  );
		
		PLYImport importPLY = new PLYImport();
		
		//TODO: ADD DIALOG FOR RADIUS MAPPING
		
		importPLY.filein = filein;
		importPLY.addPropertyChangeListener( (e)->
		{			
			if(importPLY.getState() == StateValue.DONE)
			{
				if(!importPLY.bSpotsRead )
				{
					importPLY.bSpotsRead = true; 
					final Spots importedSpots = importPLY.spotsPLY;
					importedSpots.setName( Misc.getSourceStyleName( filein ) );
					bvb.addShape( importedSpots );
				}
			}
		});
		importPLY.execute();
	}
	
	void parseSpots(final SpotsLoadDialog dialSpots)
	{
		SpotsParser sptParser = new SpotsParser();
		sptParser.fileSpots = dialSpots.fileSpots;
		sptParser.bHeader = dialSpots.cbHasHeader.isSelected();
		Prefs.set( "BVB.bSpotsImportHasHeader", sptParser.bHeader);
		String[] sSeparators = { ",", ";", " ", "\t" };
		sptParser.sSeparator = sSeparators[dialSpots.cbSeparator.getSelectedIndex()];
		Prefs.set( "BVB.nSpotsSeparator", dialSpots.cbSeparator.getSelectedIndex());
		//column indices
		final int [] nColInd = new int[8];
		//whether size was provided
		int nSizeCols = 0;
		sptParser.parseTime = false;
		sptParser.parseProperty = false;

		for(int d = 0; d < 8; d++)
		{
			if(dialSpots.cbColumnsAssign.get( d ).getSelectedIndex() > 0)
			{
				nColInd[d] = dialSpots.cbColumnsAssign.get( d ).getSelectedIndex()-1;
				if(d > 3 && d < 7)
				{
					nSizeCols++;
				}
				if(d == 3)
				{
					sptParser.parseTime = true;
				}
				if(d == 7)
				{
					sptParser.parseProperty = true;
				}
				
			}
			else
			{
				nColInd[d] = -1;
			}
		}
		
		sptParser.nColIndices = nColInd;
		
		//scale factor, convert to micrometers
		switch (dialSpots.cbUnits.getSelectedIndex())
		{
			//milli
			case 0:
				sptParser.fScale = 1000.0f;
				break;
			//nano
			case 2:
				sptParser.fScale = 0.001f;
				break;
			//micro
			default:
				sptParser.fScale = 1.0f;
		}
		
		Prefs.set( "BVB.nSpotsUnits", dialSpots.cbUnits.getSelectedIndex());
		
		SpotsShapeDialog sptShape = new SpotsShapeDialog();
		sptShape.fileSpots = dialSpots.fileSpots;
		
		//parse sizes
		if(nSizeCols > 0)
		{
			sptParser.parseSize = true;
			switch(dialSpots.cbSize.getSelectedIndex())
			{
				//radius
				case 1:
					sptParser.fSizeScale = 2.0f;
					break;
				//SD
				case 2:
					sptParser.fSizeScale = 6.0f;
					break;
				
			}	
			Prefs.set( "BVB.nSpotsSize", dialSpots.cbSize.getSelectedIndex());

		}
		if(!sptShape.showSelectionDialog( sptParser.parseSize, sptParser.parseProperty ))
		{
			return;
		}
		
		if(sptShape.bSpotDataCleanUp)
		{
			sptParser.bDataCleanup = true;
			sptParser.dPercMin = sptShape.dSpotsPercMin;
			sptParser.dPercMax = sptShape.dSpotsPercMax;
			sptParser.bCleanupCols = sptShape.bCleanupCols;
		}
		if(sptShape.bExportCleanData)
		{
			sptParser.bExportCleanData = true;
			sptParser.sExportFilename = sptShape.sExportFilename;
		}

	
		sptParser.addPropertyChangeListener( (e)->
		{
			if(sptParser.getState() == StateValue.DONE)
			{
				if(!sptParser.bSpotsAdded )
				{
					sptParser.bSpotsAdded = true; 
					IJ.showStatus( "Uploading " + Long.toString( sptParser.nTotSpots )+" to GPU...");
					BasicShape spots = null;
					if(!sptParser.parseTime)
					{
						Spots importedSpots = new Spots(sptShape.fSpotSize, sptShape.spotColor, sptShape.nShape, sptShape.nFill);
						importedSpots.setPoints( sptParser.vertices, sptParser.sizes, sptParser.property);
						spots = importedSpots;
					}
					else
					{
						MultiSpots importedSpots = new MultiSpots();
						int nMaxTP = importedSpots.initFromSpotParser( sptParser, sptShape );
						spots = importedSpots;
						
						//update time points
						if(nMaxTP > 0)
						{
							bvb.bvvViewer.setNumTimepoints( Math.max( nMaxTP,  bvb.bvvViewer.state().getNumTimepoints()));			
						}
					}	
					spots.setName( Misc.getSourceStyleName( sptParser.fileSpots ) );
					
					bvb.addShape( spots );						
					
					IJ.showStatus( "Uploading " + Long.toString( sptParser.nTotSpots ) + " to GPU...done.");
				}
			}
		
		}
		);
		bvb.bvvViewer.addOverlayAnimator( new ColorTextOverlayAnimator( "Loading spots, please wait...", 5000, TextPosition.CENTER, BVBSettings.canvasOverlayColor )  );
		
		sptParser.execute();
	}
	
	void loadMeshDialog()
	{
        JFileChooser chooser = new JFileChooser(BVBSettings.lastDir);
        chooser.setDialogTitle( "Open Mesh Data" );
        FileNameExtensionFilter filter = new FileNameExtensionFilter(
                "Mesh files", "stl", "ply", "wrl", "glb", "gltf");
        chooser.setFileFilter(filter);
        
        int returnVal = chooser.showOpenDialog(null);
        
        if(returnVal == JFileChooser.APPROVE_OPTION) 
        {
            BVBSettings.lastDir = chooser.getSelectedFile().getParent();
            Prefs.set( "BVB.lastDir",  BVBSettings.lastDir );
            loadMeshFile( chooser.getSelectedFile() );
        }
	}
	
	void loadTracesDialog()
	{
        JFileChooser chooser = new JFileChooser(BVBSettings.lastDir);
        chooser.setDialogTitle( "Open Traces (Neurons, Filaments)" );
        FileNameExtensionFilter filter = new FileNameExtensionFilter(
                "Traces (SWC, SNT .traces, BigTrace .csv)", "swc", "traces", "csv");
        chooser.setFileFilter(filter);
        
        int returnVal = chooser.showOpenDialog(null);
        
        if(returnVal == JFileChooser.APPROVE_OPTION) 
        {
            BVBSettings.lastDir = chooser.getSelectedFile().getParent();
            Prefs.set( "BVB.lastDir",  BVBSettings.lastDir );
            loadSkeletonFile( chooser.getSelectedFile() );
        }
	}
	
	/** loads skeletons (neuron tracings, filaments) from an SWC, SNT .traces 
	 * or BigTrace (ROIs or interpolated traces) csv file, in a background thread **/
	public void loadSkeletonFile(final File file)
	{
		bvb.bvvViewer.addOverlayAnimator( new ColorTextOverlayAnimator( "Loading " + file.getName() + ",\nplease wait...", 3000, TextPosition.CENTER, BVBSettings.canvasOverlayColor )  );
		new Thread(() -> {
			final String sName = file.getName().toLowerCase();
			final boolean bTraces = sName.endsWith( ".traces" );
			final boolean bSWC = sName.endsWith( ".swc" );
			final String sFormat = bTraces ? "SNT traces" : (bSWC ? "SWC" : "BigTrace");
			//skeletons by BVB time point (starting at 0), SWC has one
			final TreeMap<Integer, SkeletonData> frames = new TreeMap<>();
			//names of branches (SNT paths, BigTrace ROIs) by id
			final Map<Integer, String> branchNames = new HashMap<>();
			List<String> warnings;
			try
			{
				if(bTraces)
				{
					final TracesImport traces = new TracesImport();
					//SNT frames start at 1
					traces.read( file.getPath() ).forEach( (frame, data) -> frames.put( Math.max( 0, frame - 1 ), data ) );
					warnings = traces.getWarnings();
					branchNames.putAll( traces.getBranchNames() );
				}
				else if(bSWC)
				{
					final SWCImport swc = new SWCImport();
					frames.put( 0, swc.read( file.getPath() ) );
					warnings = swc.getWarnings();
				}
				else
				{
					final BigTraceImport bigTrace = new BigTraceImport();
					frames.putAll( bigTrace.read( file.getPath() ) );
					warnings = bigTrace.getWarnings();
					branchNames.putAll( bigTrace.getBranchNames() );
				}
			}
			catch ( Exception exc )
			{
				IJ.log( "Cannot load " + sFormat + " file " + file.getPath() + ": " + exc.getMessage() );
				return;
			}
			for(final String warning : warnings)
			{
				IJ.log( sFormat + " " + file.getName() + ": " + warning );
			}
			frames.values().removeIf( SkeletonData::isEmpty );
			if(frames.isEmpty())
			{
				IJ.log( sFormat + " file " + file.getPath() + " has no nodes, nothing to show." );
				return;
			}
			int nNodes = 0;
			int nBranches = 0;
			//connected trees (neurons, BigTrace ROIs) of each time point
			final TreeMap<Integer, List<SkeletonData>> trees = new TreeMap<>();
			int nTrees = 0;
			for(final Entry<Integer, SkeletonData> frame : frames.entrySet())
			{
				nNodes += frame.getValue().numNodes();
				nBranches += frame.getValue().numBranches();
				final List<SkeletonData> split = frame.getValue().splitTrees();
				trees.put( frame.getKey(), split );
				nTrees += split.size();
			}
			IJ.log( "Loaded " + file.getName() + ": " + nNodes + " nodes, " + nBranches + " branches, " + nTrees + " trace" + (nTrees > 1 ? "s" : "")
					+ (frames.size() > 1 ? ", " + frames.size() + " time points (" + frames.firstKey() + "-" + frames.lastKey() + ")." : ".") );
			
			//more than one trace at some time point: one object or each separately?
			boolean bGroup = true;
			if(nTrees > frames.size())
			{
				final boolean [] answer = new boolean [] {true, false};
				try
				{
					SwingUtilities.invokeAndWait( () ->
					{
						answer[1] = askGroupTraces( answer );
					});
				}
				catch ( Exception e )
				{
					return;
				}
				if(!answer[1])
					return;
				bGroup = answer[0];
			}
			
			final boolean bTimeLapse = frames.size() > 1;
			if(bGroup && !bTimeLapse)
			{
				//one object at all time points
				bvb.addSkeleton( file.getName(), frames.firstEntry().getValue(), BVBSettings.bFocusOnSourcesOnLoad );
				return;
			}
			final List<BasicShape> skeletons = new ArrayList<>();
			if(bGroup)
			{
				//one skeleton per time point
				for(final Entry<Integer, SkeletonData> frame : frames.entrySet())
				{
					final SkeletonShape skeleton = new SkeletonShape( frame.getValue(), file.getName() + " t" + frame.getKey() );
					skeleton.setTimePoint( frame.getKey() );
					skeletons.add( skeleton );
				}
			}
			else
			{
				//each trace separately, named after its root branch
				for(final Entry<Integer, List<SkeletonData>> frame : trees.entrySet())
				{
					for(final SkeletonData tree : frame.getValue())
					{
						final int rootId = rootBranchId( tree );
						String sTraceName = branchNames.get( rootId );
						if(sTraceName == null || sTraceName.trim().isEmpty())
							sTraceName = "trace " + rootId;
						if(bTimeLapse)
							sTraceName += " t" + frame.getKey();
						final SkeletonShape skeleton = new SkeletonShape( tree, sTraceName );
						if(bTimeLapse)
							skeleton.setTimePoint( frame.getKey() );
						skeletons.add( skeleton );
					}
				}
			}
			final int nMaxTP = frames.lastKey() + 1;
			SwingUtilities.invokeLater( () -> 
			{
				if(bTimeLapse)
					bvb.bvvViewer.setNumTimepoints( Math.max( nMaxTP, bvb.bvvViewer.state().getNumTimepoints() ) );
				bvb.addShapes( skeletons, file.getName(), BVBSettings.bFocusOnSourcesOnLoad );
			});
		}, "BVB skeleton import").start();
	}
	
	/** asks whether traces of a file are loaded as one object (answer[0] true) or separately; returns false on cancel **/
	static boolean askGroupTraces(final boolean [] answer)
	{
		final JPanel pSettings = new JPanel(new GridBagLayout());
		final GridBagConstraints gbc = new GridBagConstraints();
		final String[] sOptions = { "Group traces into single object", "Each trace separately" };
		final JComboBox<String> cbGroup = new JComboBox<>(sOptions);
		cbGroup.setSelectedIndex( Prefs.get( "BVB.bGroupTraces", true ) ? 0 : 1 );
		gbc.gridx = 0;
		gbc.gridy = 0;	
		GBCHelper.alighLoose(gbc);
		pSettings.add( new JLabel("Multiple traces:"), gbc );
		gbc.gridx++;
		pSettings.add( cbGroup, gbc );
		final int reply = JOptionPane.showConfirmDialog( null, pSettings, "Loading traces options", 
				JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE );
		if(reply != JOptionPane.OK_OPTION)
			return false;
		answer[0] = cbGroup.getSelectedIndex() == 0;
		Prefs.set( "BVB.bGroupTraces", answer[0] );
		return true;
	}
	
	/** id of the first branch without a parent in this tree (its root) **/
	static int rootBranchId(final SkeletonData tree)
	{
		for(final SkeletonData.Branch br : tree.branches())
		{
			if(br.getParentId() == SkeletonData.NO_PARENT || tree.getBranch( br.getParentId() ) == null)
				return br.getId();
		}
		return tree.branches().get( 0 ).getId();
	}
	
	/** loads mesh file, format is determined by extension (stl, ply, wrl, gltf, glb) **/
	public void loadMeshFile(final File file)
	{
		String sFilename = file.getPath();
		String extension = "";
		int i = sFilename.lastIndexOf('.');
		if (i > 0) {
			extension = sFilename.substring(i+1).toLowerCase();
		}
		switch (extension)
		{
		//if it is stl or ply
		case "stl":
		case "ply":
			bvb.bvvViewer.addOverlayAnimator( new ColorTextOverlayAnimator( "Loading " + file.getName() + ",\nplease wait...", 3000, TextPosition.CENTER, BVBSettings.canvasOverlayColor )  );
			new Thread(() -> {
				final MeshShape loadedMesh = new MeshShape(sFilename);
				//weird way to check if loading went well, but let's keep it for now. 
				if(loadedMesh.boundingBoxNotTransformed() != null)
				{
					SwingUtilities.invokeLater( () -> bvb.addShape( loadedMesh ) );
				}
			}).start();
			break;
		//Imaris wrl files
		case "wrl":
			new Thread(() -> {
				loadWRLfile( sFilename );
			}).start();
			break;
		//skeletons (neuron tracings)
		case "swc":
		case "traces":
			loadSkeletonFile( file );
			break;
		//Gltf files
		case "gltf":
		case "glb":
			new Thread(() -> {
				loadGLTfile( sFilename );
			}).start();
			break;

		default:
			IJ.log( "Unsupported mesh file format for ."+ extension + " files, aborted.");
		}
	}
	
	public void loadGLTfile(String sFilename)
	{
		bvb.bvvViewer.addOverlayAnimator( new ColorTextOverlayAnimator( "Loading meshes from glTF, please wait...", 3000, TextPosition.CENTER, BVBSettings.canvasOverlayColor )  );
		GltfImporter gltfImporter = new GltfImporter();
		final List< BasicShape > meshes = gltfImporter.loadGLTF( sFilename );
		
		if (meshes != null)
		{
			if(meshes.size() > 0)
			{
				if(meshes.size() == 1)
				{
					bvb.addShapes( meshes, Misc.getSourceStyleName( sFilename ) );
				}
				else
				{
					JPanel pGLTSettings = new JPanel(new GridBagLayout());
					
					GridBagConstraints gbc = new GridBagConstraints();
					String[] sOptions = { "Group meshes into single object", "Each mesh separately" };
					JComboBox<String> cbMultiMesh = new JComboBox<>(sOptions);
					cbMultiMesh.setSelectedIndex(Prefs.get( "BVB.bGroupMesGLT", true) ? 0 : 1);
					gbc.gridx = 0;
					gbc.gridy = 0;	
					GBCHelper.alighLoose(gbc);
					pGLTSettings .add(new JLabel("Multiple meshes:"), gbc);
					gbc.gridx++;
					pGLTSettings .add( cbMultiMesh, gbc );
					boolean bGroupMesh = true;
					
					int reply = JOptionPane.showConfirmDialog(null, pGLTSettings, "Loading glTG mesh file options", 
					        JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
					if (reply == JOptionPane.OK_OPTION) 
					{
						bGroupMesh = cbMultiMesh.getSelectedIndex() == 0;
						Prefs.set( "BVB.BVB.bGroupMesGLT", bGroupMesh);
						
					}
					else
					{
						return;
					}
					if(bGroupMesh)
					{
						MultiMeshShape mmGLT = new MultiMeshShape();
						for(BasicShape sh : meshes)
						{
							mmGLT.addMeshShape( (MeshShape)sh );
						}
						mmGLT.setName( Misc.getSourceStyleName( sFilename )  );
						bvb.addShape(mmGLT);
					}
					else
					{
						bvb.addShapes( meshes, Misc.getSourceStyleName( sFilename ) );
					}
				}
			}
		}
	}
	
	public void loadWRLfile(String sFilename)
	{
		//loading dialog
		
		JPanel pWRLSettings = new JPanel(new GridBagLayout());
		
		GridBagConstraints gbc = new GridBagConstraints();
		String[] sOptions = { "Group meshes by color", "Each mesh separately" };
		JComboBox<String> cbMultiMesh = new JComboBox<>(sOptions);
		cbMultiMesh.setSelectedIndex(Prefs.get( "BVB.bGroupMeshColorWRL", true) ? 0 : 1);
		gbc.gridx = 0;
		gbc.gridy = 0;	
		GBCHelper.alighLoose(gbc);
		pWRLSettings.add(new JLabel("Multiple meshes:"), gbc);
		gbc.gridx++;
		pWRLSettings.add( cbMultiMesh, gbc );
		boolean bGroupMesh = true;
		
		int reply = JOptionPane.showConfirmDialog(null, pWRLSettings, "Loading WRL file options", 
		        JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

		if (reply == JOptionPane.OK_OPTION) 
		{
			bGroupMesh = cbMultiMesh.getSelectedIndex() == 0;
			Prefs.set( "BVB.BVB.bGroupMeshColorWRL", bGroupMesh);
			
		}
		else
		{
			return;
		}

		bvb.bvvViewer.addOverlayAnimator( new ColorTextOverlayAnimator( "Loading meshes, please wait...", 5000, TextPosition.CENTER, BVBSettings.canvasOverlayColor )  );
		
		final WRLParser loaderWRT = new WRLParser();
		//loaderWRT.nMaxMeshes = 4;
		//loaderWRT.nMaxTimePoints = 1;
		final ArrayList< Mesh > loadedMeshes = loaderWRT.readWRL(sFilename);
		int nMaxTP = -1;
		if(bGroupMesh)
		{
			IJ.showStatus( "Uploading " + Integer.toString( loadedMeshes.size() ) + " meshes." );
			if(loaderWRT.containsColorInfo())
			{
				Set<Color> uniqueColors = new HashSet<>(loaderWRT.meshColors);
				HashMap<Color,MultiMeshShape> meshGroups = new HashMap<>();
				for (final Color color:uniqueColors)
				{
					meshGroups.put( color,  new MultiMeshShape() );
				}
				for(int i = 0; i < loadedMeshes.size(); i++)
				{
					int nTP = -1;

					if(loaderWRT.isTimeData())
					{
						nTP = loaderWRT.timePoints.get( i );
						nMaxTP = Math.max( nMaxTP, nTP );
					}
					Color meshColor = loaderWRT.meshColors.get( i );
					meshGroups.get( meshColor ).addMesh( loadedMeshes.get( i ), null, nTP, meshColor );
				}
				int nC = 0;
				for (Entry< Color, MultiMeshShape > pair : meshGroups.entrySet()) 
				{
					pair.getValue().setName( "c" +Integer.toString( nC )+"_"+Misc.getSourceStyleName( sFilename )  ); 
					bvb.addShape( pair.getValue() ); 
					nC++;
				}
					
			}
			else
			{
				MultiMeshShape mmColor = new MultiMeshShape();
				Color meshColor = null;
				for(int i = 0; i < loadedMeshes.size(); i++)
				{
					int nTP = -1;

					if(loaderWRT.isTimeData())
					{
						nTP = loaderWRT.timePoints.get( i );
						nMaxTP = Math.max( nMaxTP, nTP );
					}
					mmColor.addMesh( loadedMeshes.get( i ), null, nTP, meshColor );					
				}
				mmColor.setName( Misc.getSourceStyleName( sFilename )  );
				bvb.addShape(mmColor);
			}
		}
		///load all meshes separately
		else
		{
			IJ.showStatus( "Uploading " + Integer.toString( loadedMeshes.size() ) + " meshes." );
			final ArrayList<BasicShape> finMeshesShapes = new ArrayList<>();
			for(int i = 0; i < loadedMeshes.size(); i++)
			{		
				final MeshShape meshBVB = new MeshShape(loadedMeshes.get( i ));
				int nTP = -1;
				if(loaderWRT.isTimeData())
				{
					nTP = loaderWRT.timePoints.get( i );
					meshBVB.setTimePoint( nTP );
					nMaxTP = Math.max( nMaxTP, nTP );
				}
				if(loaderWRT.containsColorInfo())
				{
					meshBVB.setColor( loaderWRT.meshColors.get( i ) );
				}	
				
				finMeshesShapes.add( meshBVB );
			}
			bvb.addShapes( finMeshesShapes, Misc.getSourceStyleName( sFilename ) );
		}
		//update time points
		if(nMaxTP > 0)
		{
			bvb.bvvViewer.setNumTimepoints( Math.max( nMaxTP,  bvb.bvvViewer.state().getNumTimepoints()));			
		}
	}
}
