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

import java.awt.Dimension;
import java.awt.Insets;

import bvb.animation.AnimationPanel;
import bvb.gui.ClickIn3DPanel;
import bvb.gui.SelectedObjects;
import bvb.gui.SourcesRenderPanel;
import bvb.gui.ViewPanel;
import bvb.gui.clip.ClipPanel;
import bvb.gui.data.PanelAddSources;
import bvb.gui.data.PanelData;
import bvb.gui.shapes.PanelAddShapes;
import bvb.gui.shapes.PanelShapes;
import bvb.gui.shapes.ShapesPropertiesPanel;
import bvb.gui.transform.TransformPanel;
import bvvpg.pgcards.BVVPGDefaultCards;

public class BVBCards
{
	
	final BigVolumeBrowser bvb;
	
	final public PanelAddSources panelAddSources;
	
	public ShapesPropertiesPanel panelShapesProperties;
	
	final public PanelData panelData;	
	
	final public PanelAddShapes panelAddShapes;
	
	final public PanelShapes panelShapes;	
	
	final public ViewPanel viewPanel;
	
	public SourcesRenderPanel sourcesRenderPanel;
	
	final public AnimationPanel animationPanel;
	
	public ClipPanel clipPanel;
	
	public TransformPanel transformPanel;
	
	final public ClickIn3DPanel clickIn3DPanel;
	
	/** card names, for {@link BigVolumeBrowser#removeCard(String)} and {@link BigVolumeBrowser#setCardExpanded(String, boolean)} **/
	public static final String CARD_SHAPES = "Shapes", CARD_ALL_OBJECTS = "All objects", 
			CARD_SOURCES_RENDER = "Sources render", CARD_SHAPES_RENDER = "Shapes render", 
			CARD_VIEW = "View", CARD_CLIPPING = "Clipping", CARD_TRANSFORM = "Transform", 
			CARD_ANIMATION = "Animation", CARD_ADD_VOLUMES = "Add volumes", CARD_ADD_SHAPES = "Add shapes",
			CARD_CLICK_IN_3D = "Click in 3D",
			CARD_SOURCES = BVVPGDefaultCards.DEFAULT_SOURCES_CARD;
	
	public BVBCards(final BigVolumeBrowser bvb_) 
	{
		bvb = bvb_;   
	    
		panelAddSources = new PanelAddSources(bvb);
		
		panelData = new PanelData(bvb);
		
		panelAddShapes = new PanelAddShapes(bvb);
		
		panelShapes = new PanelShapes(bvb);
		
		setupListeners();
		
		panelShapesProperties = new ShapesPropertiesPanel(bvb);
		
	    viewPanel = new ViewPanel(bvb);
	    
	    sourcesRenderPanel = new SourcesRenderPanel(bvb.bvv.getBvvHandle().getConverterSetups(), bvb.selectedObjects);
	    
	    clipPanel = new ClipPanel(bvb);		
	    
	    transformPanel = new TransformPanel(bvb);
	    
	    animationPanel =  new AnimationPanel(bvb);
	    
	    clickIn3DPanel = new ClickIn3DPanel(bvb);
	}
	
	public void setupListeners()
	{
		//setup global listeners (after a restart, instead of those of the closed viewer)
		if(bvb.selectedObjects != null)
			bvb.selectedObjects.dispose();
		bvb.selectedObjects = new SelectedObjects(bvb);
		
		panelData.addObjectSelectionListener();
		
	}
	public void installCards()
	{
		
		animationPanel.initTimeline();
		final Dimension tableViewPrefSize = new Dimension( 340, 285 );
		//bvvFrame.getSplitPanel().setCollapsed( false );
	    bvb.bvvFrame.getCardPanel().removeCard( BVVPGDefaultCards.DEFAULT_VIEWERMODES_CARD );
	    bvb.bvvFrame.getCardPanel().removeCard( BVVPGDefaultCards.DEFAULT_SOURCEGROUPS_CARD );
	    bvb.bvvFrame.getCardPanel().setCardExpanded( BVVPGDefaultCards.DEFAULT_SOURCES_CARD, false );

	    bvb.bvbCards.panelShapes.setPreferredSize( tableViewPrefSize );
	    bvb.bvbCards.panelData.setPreferredSize( tableViewPrefSize );
	    final Insets zeroInsets = new Insets( 0, 0, 0, 0 );
	    bvb.bvvFrame.getCardPanel().addCard(CARD_SHAPES, panelShapes, false, zeroInsets );
	    bvb.bvvFrame.getCardPanel().addCard(CARD_ALL_OBJECTS, panelData, true, zeroInsets );
	    bvb.bvvFrame.getCardPanel().addCard(CARD_SOURCES_RENDER, sourcesRenderPanel, false, zeroInsets );
	    bvb.bvvFrame.getCardPanel().addCard(CARD_SHAPES_RENDER, panelShapesProperties, false, zeroInsets );	     
	    bvb.bvvFrame.getCardPanel().addCard(CARD_VIEW, viewPanel, false, zeroInsets );
	    bvb.bvvFrame.getCardPanel().addCard(CARD_CLIPPING, clipPanel, false, zeroInsets );
	    bvb.bvvFrame.getCardPanel().addCard(CARD_TRANSFORM, transformPanel, false, zeroInsets );	
	    // "Click in 3D" is hidden for now: hosts show it with BigVolumeBrowser.showClickIn3DCard()
	    bvb.bvvFrame.getCardPanel().addCard(CARD_ANIMATION, animationPanel, false, zeroInsets );
	    bvb.bvvFrame.getCardPanel().addCard(CARD_ADD_VOLUMES, panelAddSources, true, zeroInsets );		   
	    bvb.bvvFrame.getCardPanel().addCard(CARD_ADD_SHAPES, panelAddShapes, true, zeroInsets );		   		    
	   
	    bvb.bvvFrame.getSplitPanel().setCollapsed( false );
	    bvb.bvvHandle.getConverterSetups().listeners().add( s -> bvb.clipBoxes.updateClipBoxes() );
	    
	}
	
	public void resetCardsPanels()
	{
		// probably it is possible just 
		// to reset clip/transform setups, but for now we redo everything.
		clipPanel = new ClipPanel(bvb);
		transformPanel = new TransformPanel(bvb);
	    sourcesRenderPanel = new SourcesRenderPanel(bvb.bvv.getBvvHandle().getConverterSetups(), bvb.selectedObjects);
	    panelShapesProperties = new ShapesPropertiesPanel(bvb);
	}
}
