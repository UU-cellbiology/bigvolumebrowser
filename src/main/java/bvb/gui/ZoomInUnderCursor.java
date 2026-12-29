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
package bvb.gui;

import java.awt.Point;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;

import javax.swing.SwingWorker;

import net.imglib2.FinalRealInterval;
import net.imglib2.RealInterval;
import net.imglib2.realtransform.AffineTransform3D;
import net.imglib2.util.Intervals;

import bdv.util.Affine3DHelpers;
import bdv.viewer.SourceAndConverter;
import bvb.core.BVBSettings;
import bvb.core.BigVolumeBrowser;
import bvb.gui.ColorTextOverlayAnimator.TextPosition;
import bvb.picking.ClipRegion;
import bvb.picking.VolumePick;
import bvb.utils.Misc;
import bvb.utils.clip.ClipSetups;
import bvvpg.source.converters.Clippable3D;
import bvvpg.source.converters.GammaConverterSetup;

/**
 * Zooms in on the voxel of a volume that a click lands on ({@link BigVolumeBrowser#pickVolume}), until a cube around it
 * ({@link BVBSettings#nZoomInSize}) fills the canvas. If {@link BVBSettings#bZoomInClip} is on, the visible volumes are 
 * clipped to that cube too, until {@link #unclip()}, which called again turns all clipping off. Shapes are ignored. To be used on the Swing thread.
 */
public class ZoomInUnderCursor
{
	private final BigVolumeBrowser bvb;
	
	/** the volumes clipped here, with their clipping from before **/
	private final Map< GammaConverterSetup, Clipping > clipped = new LinkedHashMap<>();
	
	public ZoomInUnderCursor(final BigVolumeBrowser bvb)
	{
		this.bvb = bvb;
	}
	
	/** @param canvasPoint position in the viewer canvas, pixels **/
	public void zoomInAt(final Point canvasPoint)
	{
		//picking reads pixels: off the Swing thread
		new SwingWorker< VolumePick, Void >()
		{
			@Override
			protected VolumePick doInBackground()
			{
				return bvb.pickVolume( canvasPoint, null );
			}
			
			@Override
			protected void done()
			{
				try
				{
					zoomInOn( get() );
				}
				catch ( final InterruptedException | ExecutionException exc )
				{
					bvb.showOverlayText( "could not zoom in", 800, TextPosition.BOTTOM_RIGHT );
					exc.printStackTrace();
				}
			}
		}.execute();
	}
	
	private void zoomInOn(final VolumePick pick)
	{
		if(pick == null)
		{
			bvb.showOverlayText( "no volume here", 800, TextPosition.BOTTOM_RIGHT );
			return;
		}
		final RealInterval cube = cubeAround( pick, BVBSettings.nZoomInSize );
		if(BVBSettings.bZoomInClip)
			clipVisibleVolumes( cube );
		bvb.zoomInOn( pick.world, cube, BVBSettings.dFocusScreenFraction );
	}
	
	/** a cube around a picked voxel. Its side is in voxels, along the axis where they are smallest **/
	private static RealInterval cubeAround(final VolumePick pick, final int nVoxels)
	{
		final AffineTransform3D voxelToWorld = new AffineTransform3D();
		pick.source.getSources().get( 0 ).getSpimSource().getSourceTransform( pick.timePoint, 0, voxelToWorld );
		double voxelSize = Double.MAX_VALUE;
		for(int d = 0; d < 3; d++)
			voxelSize = Math.min( voxelSize, Affine3DHelpers.extractScale( voxelToWorld, d ) );
		final double [] min = new double[3], max = new double[3];
		for(int d = 0; d < 3; d++)
		{
			min[d] = pick.world[d] - 0.5 * nVoxels * voxelSize;
			max[d] = pick.world[d] + 0.5 * nVoxels * voxelSize;
		}
		return new FinalRealInterval( min, max );
	}
	
	// ---- clipping ----
	
	private void clipVisibleVolumes(final RealInterval cube)
	{
		for(final SourceAndConverter< ? > sac : bvb.bvvViewer.state().getVisibleSources())
		{
			final GammaConverterSetup setup = ( GammaConverterSetup ) bvb.bvvHandle.getConverterSetups().getConverterSetup( sac );
			final RealInterval volume = Misc.getSourceBoundingBoxAllTP( sac.getSpimSource() );
			//not beyond the volume, or the ranges of the Clipping card would grow
			final RealInterval inVolume = Intervals.intersect( cube, volume );
			if(Intervals.isEmpty( inVolume ))
				continue; //another volume, elsewhere
			clipped.computeIfAbsent( setup, s -> new Clipping( s, volume ) );
			new Clipping( ClipRegion.SHOW_INSIDE, inVolume, new AffineTransform3D() ).applyTo( setup, clipSetups() );
		}
	}
	
	/** 
	 * Takes the clipping to the zoomed region away: the clipping from before the first zoom comes back. 
	 * If there is none to take away (called again), turns all clipping off. 
	 **/
	public void unclip()
	{
		if(clipped.isEmpty())
		{
			turnOffClipping();
			return;
		}
		clipped.forEach( (setup, before) -> before.applyTo( setup, clipSetups() ) );
		clipped.clear();
	}
	
	/** of all volumes and shapes, also hidden ones. Their clip boxes stay, to be turned on again in the Clipping card **/
	private void turnOffClipping()
	{
		final List< Clippable3D > objects = new ArrayList<>();
		for(final SourceAndConverter< ? > sac : bvb.bvvViewer.state().getSources())
			objects.add( ( GammaConverterSetup ) bvb.bvvHandle.getConverterSetups().getConverterSetup( sac ) );
		synchronized(bvb.shapes)
		{
			objects.addAll( bvb.shapes );
		}
		boolean bWasOn = false;
		for(final Clippable3D object : objects)
		{
			if(object.getClipState() == ClipRegion.NONE)
				continue;
			object.setClipState( ClipRegion.NONE );
			bWasOn = true;
		}
		if(!bWasOn)
			return;
		bvb.bvbCards.clipPanel.updateGUI();
		bvb.updateSceneRender();
		bvb.showOverlayText( "clipping off", 800, TextPosition.BOTTOM_RIGHT );
	}
	
	private ClipSetups clipSetups()
	{
		return bvb.bvbCards.clipPanel.clipSetups;
	}
	
	/** the clipping of a volume **/
	private static class Clipping
	{
		private final int state;
		private final RealInterval box;
		private final AffineTransform3D transform;
		
		Clipping(final int state, final RealInterval box, final AffineTransform3D transform)
		{
			this.state = state;
			this.box = new FinalRealInterval( box );
			this.transform = transform;
		}
		
		/** the current one; the whole volume if it was never clipped **/
		Clipping(final GammaConverterSetup setup, final RealInterval volume)
		{
			this( setup.getClipState(), setup.getClipInterval() == null ? volume : setup.getClipInterval(), new AffineTransform3D() );
			setup.getClipTransform( transform );
		}
		
		void applyTo(final GammaConverterSetup setup, final ClipSetups clipSetups)
		{
			setup.setClipInterval( box );
			setup.setClipTransform( transform );
			setup.setClipState( state );
			//the Clipping card keeps the rotation and center of each volume
			clipSetups.clipRotation.setAngles( setup, clipSetups.clipRotation.getCurrentEulerAngles( setup ) );
			clipSetups.clipCenters.updateCenters( setup );
		}
	}
}
