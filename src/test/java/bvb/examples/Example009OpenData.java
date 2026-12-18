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

import java.util.List;

import ij.ImageJ;
import mpicbg.spim.data.generic.AbstractSpimData;
import net.imglib2.FinalInterval;
import net.imglib2.Interval;
import net.imglib2.RandomAccessibleInterval;
import net.imglib2.img.Img;
import net.imglib2.loops.LoopBuilder;
import net.imglib2.realtransform.AffineTransform3D;
import net.imglib2.type.NativeType;
import net.imglib2.type.numeric.RealType;
import net.imglib2.util.Intervals;
import net.imglib2.util.Util;
import net.imglib2.util.ValuePair;
import net.imglib2.view.Views;
import net.imglib2.img.array.ArrayImgFactory;

import bvb.core.BigVolumeBrowser;
import bvvpg.vistools.BvvStackSource;

/**
 * How a host (for example SNT) opens an image in BVB and reads its pixels for tracing:
 * {@link BigVolumeBrowser#openData(String)} opens it without dialogs, then a region around a point
 * is copied from {@link BigVolumeBrowser#getSourceRAI} (same data and cache as the viewer).
 * Argument: a path or URI (BDV XML, OME-Zarr, N5, TIF...), default is the BDV example in the test resources.
 */
public class Example009OpenData
{
	public static void main(final String[] args) throws Exception
	{
		final String location = args.length > 0 ? args[0] : "src/test/resources/images/t1-head.xml";
		new ImageJ();
		final BigVolumeBrowser bvb = new BigVolumeBrowser();
		bvb.startBVB( "Open data example" );
		
		//opening reads metadata (maybe over the network): not on the Swing thread
		new Thread( () ->
		{
			try
			{
				final ValuePair< AbstractSpimData< ? >, List< BvvStackSource< ? > > > data = bvb.openData( location );
				final BvvStackSource< ? > channel = data.getB().get( 0 );
				final int level = 0;
				final AffineTransform3D voxelToWorld = bvb.getSourceTransform( channel, 0, level );
				System.out.println( "Levels: " + bvb.getNumLevels( channel ) 
					+ ", voxel size at level " + level + ": " + Util.printCoordinates( bvb.getVoxelSize( channel, 0, level ) ) 
					+ " " + bvb.getSpimSource( channel ).getVoxelDimensions().unit() );
				
				//a "seed" in world coordinates: the image centre
				final RandomAccessibleInterval< ? > full = bvb.getSourceRAI( channel, 0, level );
				final double [] seedVoxel = new double[3];
				for(int d = 0; d < 3; d++)
					seedVoxel[d] = 0.5 * (full.min( d ) + full.max( d ));
				final double [] seedWorld = new double[3];
				voxelToWorld.apply( seedVoxel, seedWorld );
				System.out.println( "Seed (world): " + Util.printCoordinates( seedWorld ) );
				
				copyRegion( bvb, channel, level, seedWorld, 32 );
			}
			catch ( final Exception e )
			{
				e.printStackTrace();
			}
		}).start();
	}
	
	/** copies a box of (2*halfSize+1) voxels around a world point into memory, as a tracer would **/
	static < T extends RealType< T > & NativeType< T > > void copyRegion(final BigVolumeBrowser bvb, final BvvStackSource< ? > channel, 
			final int level, final double [] seedWorld, final int halfSize)
	{
		final RandomAccessibleInterval< T > img = bvb.getSourceRAI( channel, 0, level );
		final double [] seedVoxel = new double[3];
		bvb.getSourceTransform( channel, 0, level ).applyInverse( seedVoxel, seedWorld );
		final long [] min = new long[3], max = new long[3];
		for(int d = 0; d < 3; d++)
		{
			min[d] = Math.round( seedVoxel[d] ) - halfSize;
			max[d] = Math.round( seedVoxel[d] ) + halfSize;
		}
		final Interval box = Intervals.intersect( new FinalInterval( min, max ), img );
		final long t0 = System.currentTimeMillis();
		final Img< T > copy = new ArrayImgFactory<>( img.getType() ).create( box );
		LoopBuilder.setImages( Views.interval( img, box ), copy ).forEachPixel( (s, t) -> t.set( s ) );
		double minV = Double.MAX_VALUE, maxV = -Double.MAX_VALUE;
		for(final T v : copy)
		{
			minV = Math.min( minV, v.getRealDouble() );
			maxV = Math.max( maxV, v.getRealDouble() );
		}
		System.out.println( "Copied region " + Intervals.toString( box ) + " in " + (System.currentTimeMillis() - t0) 
			+ " ms, values " + minV + " to " + maxV );
	}
}
