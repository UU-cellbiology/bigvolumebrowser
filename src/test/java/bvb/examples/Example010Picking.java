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
package bvb.examples;

import java.awt.Color;
import java.awt.Point;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.swing.SwingUtilities;

import org.scijava.ui.behaviour.io.InputTriggerConfig;
import org.scijava.ui.behaviour.util.Actions;

import ij.ImageJ;
import net.imglib2.FinalRealInterval;
import net.imglib2.RandomAccessibleInterval;
import net.imglib2.RealPoint;
import net.imglib2.realtransform.AffineTransform3D;

import bvb.core.BigVolumeBrowser;
import bvb.picking.SkeletonPick;
import bvb.picking.VolumePick;
import bvb.scene.VisSpots;
import bvb.shapes.BasicShape;
import bvb.shapes.Spots;
import bvvpg.source.converters.GammaConverterSetup;
import bvvpg.vistools.BvvStackSource;

/**
 * Picking a volume: press P with the mouse over the viewer to put a yellow spot where the click lands
 * (in the visible volume closest to the viewer, as it is rendered: maximum intensity, volumetric or surface,
 * respecting clipping). Change the render type and clipping in the BVB cards and try again.
 * Picking a skeleton: add one (Add shapes card, or an SWC), press K over it: the branch hit turns red.
 * <p>
 * With {@code -Dauto=true} it also picks at the canvas centre in each render type and clip mode and prints the results.
 */
public class Example010Picking
{
	public static void main(final String[] args) throws Exception
	{
		final String location = args.length > 0 ? args[0] : "src/test/resources/images/t1-head.xml";
		new ImageJ();
		final BigVolumeBrowser bvb = new BigVolumeBrowser();
		bvb.startBVB( "Picking example" );
		
		final Actions actions = new Actions( new InputTriggerConfig() );
		actions.runnableAction( () -> 
		{
			final Point p = bvb.bvvViewer.getDisplay().getComponent().getMousePosition();
			// picking reads pixels: not on the Swing thread
			new Thread( () -> mark( bvb, bvb.pickVolume( p, null ), Color.YELLOW ) ).start();
		}, "pick volume", "P" );
		actions.runnableAction( () -> 
		{
			final SkeletonPick p = bvb.pickSkeleton( bvb.bvvViewer.getDisplay().getComponent().getMousePosition() );
			System.out.println( "Skeleton pick: " + p );
			// the branch hit turns red
			if(p != null)
				bvb.recolorSkeleton( p.shape, Collections.singletonMap( p.branchId, new int[] { 0xFFFF0000 } ) );
		}, "pick skeleton", "K" );
		actions.install( bvb.getKeybindings(), "picking example" );
		
		new Thread( () ->
		{
			try
			{
				final BvvStackSource< ? > src = bvb.openData( location ).getB().get( 0 );
				if(Boolean.getBoolean( "auto" ))
					auto( bvb, src );
			}
			catch ( final Exception e )
			{
				e.printStackTrace();
			}
		}).start();
	}
	
	static void mark(final BigVolumeBrowser bvb, final VolumePick p, final Color color)
	{
		System.out.println( "Pick: " + p );
		if(p == null)
			return;
		final Spots spot = new Spots( 6.0f, color, VisSpots.SHAPE_ROUND, VisSpots.RENDER_FILLED );
		spot.setPoints( Collections.singletonList( new RealPoint( p.world ) ), null, null );
		final List< BasicShape > list = new ArrayList<>();
		list.add( spot );
		SwingUtilities.invokeLater( () -> bvb.addShapes( list, "picks", false ) );
	}
	
	/** picks at the canvas centre in each render type and clip mode **/
	static void auto(final BigVolumeBrowser bvb, final BvvStackSource< ? > src) throws Exception
	{
		Thread.sleep( 3000 );
		final GammaConverterSetup gc = ( GammaConverterSetup ) src.getConverterSetups().get( 0 );
		final Point centre = new Point( bvb.bvvViewer.getDisplay().getComponent().getWidth() / 2, bvb.bvvViewer.getDisplay().getComponent().getHeight() / 2 );
		System.out.println( "CHECK range " + gc.getDisplayRangeMin() + " - " + gc.getDisplayRangeMax() + ", alpha " + gc.getAlphaRangeMin() + " - " + gc.getAlphaRangeMax() );
		
		final String [] names = { "max intensity", "volumetric", "surface" };
		final Color [] colors = { Color.YELLOW, Color.CYAN, Color.MAGENTA };
		for(int type = 0; type < 3; type++)
		{
			gc.setRenderType( type );
			Thread.sleep( 500 );
			final VolumePick p = bvb.pickVolume( centre, src );
			System.out.println( "CHECK " + names[type] + ": " + p );
			mark( bvb, p, colors[type] );
		}
		
		// clipping: keep only the half of the volume farther from the viewer, then only the nearer half
		gc.setRenderType( 1 );
		final RandomAccessibleInterval< ? > img = bvb.getSourceRAI( src, 0, 0 );
		final AffineTransform3D t = bvb.getSourceTransform( src, 0, 0 );
		final double [] lo = new double[3], hi = new double[3];
		t.apply( new double[] { img.min( 0 ), img.min( 1 ), img.min( 2 ) }, lo );
		t.apply( new double[] { img.max( 0 ), img.max( 1 ), img.max( 2 ) }, hi );
		final VolumePick front = bvb.pickVolume( centre, src );
		// split along the axis the view looks down most, through the front pick
		final double [][] ray = bvb.getVolumePicker().rays( bvb, centre ).get( 0 );
		int axis = 0;
		for(int d = 1; d < 3; d++)
			if(Math.abs( ray[1][d] - ray[0][d] ) > Math.abs( ray[1][axis] - ray[0][axis] ))
				axis = d;
		final double [] min = new double[3], max = new double[3];
		for(int d = 0; d < 3; d++)
		{
			min[d] = Math.min( lo[d], hi[d] ) - 1000;
			max[d] = Math.max( lo[d], hi[d] ) + 1000;
		}
		final boolean towardsPlus = ray[1][axis] > ray[0][axis];
		final double cut = front.world[axis] + ( towardsPlus ? 5 : -5 );
		if(towardsPlus) min[axis] = cut; else max[axis] = cut;
		gc.setClipTransform( new AffineTransform3D() );
		gc.setClipInterval( new FinalRealInterval( min, max ) );
		for(int state = 1; state <= 2; state++)
		{
			gc.setClipState( state );
			Thread.sleep( 500 );
			final VolumePick p = bvb.pickVolume( centre, src );
			System.out.println( "CHECK volumetric, clip " + (state == 1 ? "show inside" : "show outside") + " (cut at " + cut + " along axis " + axis + "): " + p );
			mark( bvb, p, state == 1 ? Color.GREEN : Color.ORANGE );
			System.out.println( "SHOT " + state );
			Thread.sleep( 3000 );
		}
		final long t0 = System.nanoTime();
		bvb.pickVolume( centre, null );
		System.out.println( "CHECK all sources pick took " + (System.nanoTime() - t0) / 1000000 + " ms" );
		System.out.println( "DONE" );
	}
}
