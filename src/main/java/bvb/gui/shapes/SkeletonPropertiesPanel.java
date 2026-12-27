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

import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import bvb.core.BigVolumeBrowser;
import bvb.gui.GBCHelper;
import bvb.gui.JPanelConsistent;
import bvb.gui.NumberField;
import bvb.shapes.BasicShape;
import bvb.shapes.SkeletonShape;

/** 
 * Settings of the selected skeletons (neuron tracings, filaments). 
 * Changes that rebuild the mesh run on a background thread (in order), not on the Swing thread.
 */
public class SkeletonPropertiesPanel extends JPanel
{
	final BigVolumeBrowser bvb;
	
	final JPanelConsistent pMode;
	final JPanelConsistent pNodeColors;
	final JPanelConsistent pRadiusScale;
	final JPanelConsistent pUseRadii;
	final JPanelConsistent pDefaultRadius;
	final JPanelConsistent pTubeSides;
	final JPanelConsistent pLineWidth;
	final JPanelConsistent pShowNodes;
	final JPanelConsistent pNodeScale;
	
	final JComboBox<String> cbMode;
	final JCheckBox cbNodeColors;
	final NumberField nfRadiusScale;
	final JCheckBox cbUseRadii;
	final NumberField nfDefaultRadius;
	final NumberField nfTubeSides;
	final NumberField nfLineWidth;
	final JCheckBox cbShowNodes;
	final NumberField nfNodeScale;
	
	final ArrayList<Component> allComp = new ArrayList<>();
	
	private boolean blockUpdates = false;
	
	/** applies changes off the Swing thread, one at a time and in order **/
	private final ExecutorService worker = Executors.newSingleThreadExecutor( r -> 
	{
		final Thread t = new Thread( r, "BVB skeleton settings" );
		t.setDaemon( true );
		return t;
	});
	
	public SkeletonPropertiesPanel(final BigVolumeBrowser bvb_)
	{
		super();
		bvb = bvb_;
		setLayout(new GridBagLayout());
		
		cbMode = new JComboBox<>( new String[] {"Tubes", "Lines"} );
		cbMode.setToolTipText( "Tubes with node radii, or centre lines of a fixed width in pixels (fast for large skeletons)" );
		cbMode.addActionListener( e -> apply( sk -> sk.setSkeletonRenderMode( cbMode.getSelectedIndex() == 0 ? SkeletonShape.RENDER_TUBES : SkeletonShape.RENDER_LINES ) ) );
		pMode = cell( "Render: ", cbMode );
		
		cbNodeColors = new JCheckBox();
		cbNodeColors.setToolTipText( "Use the colors stored with the nodes (if any) instead of the shape color" );
		cbNodeColors.addItemListener( e -> 
		{
			final boolean b = cbNodeColors.isSelected();
			apply( sk -> sk.setUseNodeColors( b ) );
		});
		pNodeColors = cell( "  Node colors", cbNodeColors );
		
		nfRadiusScale = new NumberField( 3 );
		nfRadiusScale.setToolTipText( "All radii are multiplied by this" );
		nfRadiusScale.addListener( v -> 
		{
			if(v > 0)
				apply( sk -> sk.setRadiusScale( v ) );
		});
		pRadiusScale = cell( "Radius scale: ", nfRadiusScale );
		
		cbUseRadii = new JCheckBox();
		cbUseRadii.setToolTipText( "If off, all tubes and nodes get the default radius" );
		cbUseRadii.addItemListener( e -> 
		{
			final boolean b = cbUseRadii.isSelected();
			apply( sk -> sk.setUseRadii( b ) );
		});
		pUseRadii = cell( "  Use radii", cbUseRadii );
		
		nfDefaultRadius = new NumberField( 4 );
		nfDefaultRadius.setToolTipText( "Radius of nodes without one (world units). 0 = automatic." );
		nfDefaultRadius.addListener( v -> apply( sk -> sk.setDefaultRadius( v > 0 ? v : Double.NaN ) ) );
		pDefaultRadius = cell( "Default radius (0 = auto): ", nfDefaultRadius );
		
		nfTubeSides = new NumberField( 3 );
		nfTubeSides.setIntegersOnly( true );
		//nfTubeSides.setToolTipText( "Number of sides of the tubes (3 or more)" );
		nfTubeSides.addListener( v -> apply( sk -> sk.setTubeSides( (int) Math.round( v ) ) ) );
		pTubeSides = cell( "Tube sides:", nfTubeSides );
		pTubeSides.setToolTipText( "Flat faces around each tube (3 or more):");
		nfLineWidth = new NumberField( 3 );
		nfLineWidth.setToolTipText( "Width of centre lines in pixels" );
		nfLineWidth.addListener( v -> 
		{
			if(v > 0)
				apply( sk -> sk.setLineWidth( (float) v ) );
		});
		pLineWidth = cell( "  Line width: ", nfLineWidth );
		
		cbShowNodes = new JCheckBox();
		cbShowNodes.setToolTipText( "Draw a sphere at each node" );
		cbShowNodes.addItemListener( e -> 
		{
			final boolean b = cbShowNodes.isSelected();
			apply( sk -> sk.setShowNodes( b ) );
		});
		pShowNodes = cell( "Nodes", cbShowNodes );
		
		nfNodeScale = new NumberField( 3 );
		nfNodeScale.setToolTipText( "Node sphere radius = node radius times this" );
		nfNodeScale.addListener( v -> 
		{
			if(v > 0)
				apply( sk -> sk.setNodeScale( v ) );
		});
		pNodeScale = cell( "  Scale: ", nfNodeScale );
		
		allComp.add( cbMode );
		allComp.add( cbNodeColors );
		allComp.add( nfRadiusScale );
		allComp.add( cbUseRadii );
		allComp.add( nfDefaultRadius );
		allComp.add( nfTubeSides );
		allComp.add( nfLineWidth );
		allComp.add( cbShowNodes );
		allComp.add( nfNodeScale );
		
		final GridBagConstraints gbc = new GridBagConstraints();
		GBCHelper.alighLoose( gbc );
		gbc.insets = new Insets( 0, 0, 0, 0 );
		gbc.fill = GridBagConstraints.HORIZONTAL;
		gbc.gridx = 0;
		gbc.gridy = 0;
		add( pMode, gbc );
		gbc.gridx++;
		add( pNodeColors, gbc );
		
		gbc.gridx = 0;
		gbc.gridy++;
		add( pRadiusScale, gbc );
		gbc.gridx++;
		add( pUseRadii, gbc );
		
		gbc.gridx = 0;
		gbc.gridy++;
		gbc.gridwidth = 2;
		add( pDefaultRadius, gbc );
		
		gbc.gridwidth = 1;
		gbc.gridy++;
		add( pTubeSides, gbc );
		gbc.gridx++;
		add( pLineWidth, gbc );
		
		gbc.gridx = 0;
		gbc.gridy++;
		add( pShowNodes, gbc );
		gbc.gridx++;
		add( pNodeScale, gbc );
	}
	
	private static JPanelConsistent cell(final String label, final Component comp)
	{
		// A text field can shrink to a few pixels, and GridBagLayout shrinks every part to its minimum as soon as
		// the panel is narrower than preferred: all fields would collapse at once. Keep their width, so a narrow
		// panel is cut at the right instead, as the Mesh panel is (its widest rows are combo boxes).
		if(comp instanceof NumberField)
			comp.setMinimumSize( comp.getPreferredSize() );
		final JPanelConsistent p = new JPanelConsistent( new GridBagLayout() );
		final GridBagConstraints gbc = new GridBagConstraints();
		GBCHelper.alighLeft( gbc );
		gbc.gridx = 0;
		gbc.gridy = 0;
		p.add( new JLabel( label ), gbc );
		gbc.gridx++;
		p.add( comp, gbc );
		return p;
	}
	
	List<SkeletonShape> selectedSkeletons()
	{
		final ArrayList<SkeletonShape> out = new ArrayList<>();
		if(!bvb.selectedObjects.areShapesSelected())
			return out;
		for(final BasicShape sh : bvb.selectedObjects.getSelectedShapes())
		{
			if(sh instanceof SkeletonShape)
				out.add( (SkeletonShape) sh );
		}
		return out;
	}
	
	/** applies a change to all selected skeletons on the worker thread, then repaints and refreshes the panel **/
	void apply(final Consumer<SkeletonShape> change)
	{
		if(blockUpdates)
			return;
		final List<SkeletonShape> skeletons = selectedSkeletons();
		if(skeletons.isEmpty())
			return;
		worker.submit( () -> 
		{
			try
			{
				for(final SkeletonShape sk : skeletons)
				{
					change.accept( sk );
				}
			}
			catch(final RuntimeException exc)
			{
				System.err.println( "BVB: cannot change skeleton settings: " + exc.getMessage() );
			}
			bvb.repaintBVV();
			updateGUI();
		});
	}
	
	void updateGUI()
	{
		if (!SwingUtilities.isEventDispatchThread())
		{
			SwingUtilities.invokeLater( this::updateGUI );
			return;
		}
		if(blockUpdates)
			return;
		
		final List<SkeletonShape> skeletons = selectedSkeletons();
		if(skeletons.isEmpty())
		{
			setEnabled( false );
			return;
		}
		final SkeletonShape first = skeletons.get( 0 );
		final int nMode = first.getSkeletonRenderMode();
		final boolean bNodeColors = first.isNodeColorsWanted();
		final double radiusScale = first.getRadiusScale();
		final boolean bUseRadii = first.isRadiiUsed();
		final double defaultRadius = autoAsZero( first.getDefaultRadius() );
		final int nSides = first.getTubeSides();
		final float lineWidth = first.getLineWidth();
		final boolean bNodes = first.isNodesShown();
		final double nodeScale = first.getNodeScale();
		
		boolean bModeSame = true, bNodeColorsSame = true, bRadiusScaleSame = true, bUseRadiiSame = true;
		boolean bDefaultSame = true, bSidesSame = true, bLineWidthSame = true, bNodesSame = true, bNodeScaleSame = true;
		boolean bAnyTubes = false, bAnyLines = false, bAnyNodes = false;
		for(final SkeletonShape sk : skeletons)
		{
			bModeSame &= sk.getSkeletonRenderMode() == nMode;
			bNodeColorsSame &= sk.isNodeColorsWanted() == bNodeColors;
			bRadiusScaleSame &= Math.abs( sk.getRadiusScale() - radiusScale ) < 1e-6;
			bUseRadiiSame &= sk.isRadiiUsed() == bUseRadii;
			bDefaultSame &= Math.abs( autoAsZero( sk.getDefaultRadius() ) - defaultRadius ) < 1e-6;
			bSidesSame &= sk.getTubeSides() == nSides;
			bLineWidthSame &= Math.abs( sk.getLineWidth() - lineWidth ) < 1e-4;
			bNodesSame &= sk.isNodesShown() == bNodes;
			bNodeScaleSame &= Math.abs( sk.getNodeScale() - nodeScale ) < 1e-6;
			bAnyTubes |= sk.getSkeletonRenderMode() == SkeletonShape.RENDER_TUBES;
			bAnyLines |= sk.getSkeletonRenderMode() == SkeletonShape.RENDER_LINES;
			bAnyNodes |= sk.isNodesShown();
		}
		
		blockUpdates = true;
		try
		{
			for(final Component c : allComp)
				c.setEnabled( true );
			
			pMode.setConsistent( bModeSame );
			if(bModeSame)
				cbMode.setSelectedIndex( nMode == SkeletonShape.RENDER_LINES ? 1 : 0 );
			pNodeColors.setConsistent( bNodeColorsSame );
			cbNodeColors.setSelected( bNodeColors );
			pRadiusScale.setConsistent( bRadiusScaleSame );
			if(bRadiusScaleSame)
				nfRadiusScale.setText( format( radiusScale ) );
			pUseRadii.setConsistent( bUseRadiiSame );
			cbUseRadii.setSelected( bUseRadii );
			pDefaultRadius.setConsistent( bDefaultSame );
			if(bDefaultSame)
				nfDefaultRadius.setText( format( defaultRadius ) );
			pShowNodes.setConsistent( bNodesSame );
			cbShowNodes.setSelected( bNodes );
			
			//settings that apply only in one mode
			pTubeSides.setConsistent( !bAnyTubes || bSidesSame );
			nfTubeSides.setEnabled( bAnyTubes );
			if(bSidesSame)
				nfTubeSides.setText( Integer.toString( nSides ) );
			pLineWidth.setConsistent( !bAnyLines || bLineWidthSame );
			nfLineWidth.setEnabled( bAnyLines );
			if(bLineWidthSame)
				nfLineWidth.setText( format( lineWidth ) );
			pNodeScale.setConsistent( !bAnyNodes || bNodeScaleSame );
			nfNodeScale.setEnabled( bAnyNodes );
			if(bNodeScaleSame)
				nfNodeScale.setText( format( nodeScale ) );
		}
		finally
		{
			blockUpdates = false;
		}
	}
	
	private static double autoAsZero(final double r)
	{
		return Double.isNaN( r ) || r <= 0 ? 0.0 : r;
	}
	
	private static String format(final double v)
	{
		return String.format( "%.2f", v );
	}
	
	@Override
	public void setEnabled(final boolean bEnabled)
	{
		if (!SwingUtilities.isEventDispatchThread())
		{
			SwingUtilities.invokeLater( () -> setEnabled( bEnabled ) );
			return;
		}
		if(blockUpdates)
			return;
		blockUpdates = true;
		try
		{
			for(final Component c : allComp)
				c.setEnabled( bEnabled );
		}
		finally
		{
			blockUpdates = false;
		}
	}
}
