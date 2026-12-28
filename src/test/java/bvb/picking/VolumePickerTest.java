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
package bvb.picking;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Before;
import org.junit.Test;

import net.imglib2.FinalRealInterval;
import net.imglib2.RandomAccess;
import net.imglib2.img.Img;
import net.imglib2.img.array.ArrayImgs;
import net.imglib2.realtransform.AffineTransform3D;
import net.imglib2.type.numeric.integer.UnsignedByteType;


/** Picking without a viewer: rays given in world coordinates. **/
public class VolumePickerTest
{
	Img< UnsignedByteType > img;
	
	final AffineTransform3D identity = new AffineTransform3D();
	
	final VolumePicker picker = new VolumePicker();
	
	/** 40 x 40 x 20 volume: a dimmer voxel (200) at (10, 12, 5) in front of a brighter one (255) at (10, 12, 15) **/
	@Before
	public void setUp()
	{
		img = ArrayImgs.unsignedBytes( 40, 40, 20 );
		set( 10, 12, 5, 200 );
		set( 10, 12, 15, 255 );
	}
	
	void set(final int x, final int y, final int z, final int v)
	{
		final RandomAccess< UnsignedByteType > ra = img.randomAccess();
		ra.setPosition( new long[] { x, y, z } );
		ra.get().set( v );
	}
	
	/** a ray along z through world (x, y), the viewer at -z (or at +z if fromBack) **/
	static double[][] rayZ(final double x, final double y, final boolean fromBack)
	{
		final double[][] r = new double[][] { { x, y, -100 }, { x, y, 100 } };
		if(fromBack)
			return new double[][] { r[1], r[0] };
		return r;
	}
	
	static List< double[][] > rays(final double[][]... r)
	{
		return new ArrayList<>( Arrays.asList( r ) );
	}
	
	VolumePick pick(final List< double[][] > rays, final RenderSettings render)
	{
		return pick( rays, render, ClipRegion.NO_CLIPPING );
	}
	
	VolumePick pick(final List< double[][] > rays, final RenderSettings render, final ClipRegion clip)
	{
		return picker.pick( rays, img, identity, img, identity, render, clip );
	}
	
	@Test
	public void maxIntensityFindsBrightest()
	{
		final VolumePick p = pick( rays( rayZ( 10, 12, false ) ), RenderSettings.maxIntensity() );
		assertNotNull( p );
		assertArrayEquals( new long[] { 10, 12, 15 }, p.voxel );
		assertEquals( 255, p.value, 0 );
		assertArrayEquals( new double[] { 10, 12, 15 }, p.world, 1e-9 );
		assertEquals( 115, p.depth, 1e-9 );
	}
	
	@Test
	public void volumetricStopsAtFirstOpaque()
	{
		final RenderSettings r = RenderSettings.volumetric( 0, 100, 1 );
		assertArrayEquals( new long[] { 10, 12, 5 }, pick( rays( rayZ( 10, 12, false ) ), r ).voxel );
		// seen from the other side, the bright voxel is in front
		assertArrayEquals( new long[] { 10, 12, 15 }, pick( rays( rayZ( 10, 12, true ) ), r ).voxel );
		// fully transparent: nothing to pick
		assertNull( pick( rays( rayZ( 10, 12, false ) ), RenderSettings.volumetric( 300, 400, 1 ) ) );
	}
	
	@Test
	public void volumetricRefinesToLocalMax()
	{
		// a dim halo in front of the bright voxel stops the ray, refining moves the pick to the bright voxel
		for(int z = 10; z < 15; z++)
			set( 10, 12, z, 120 );
		final RenderSettings r = RenderSettings.volumetric( 0, 100, 1 );
		final List< double[][] > ray = rays( rayZ( 10, 12, true ) );
		assertArrayEquals( new long[] { 10, 12, 15 }, pick( ray, r ).voxel );
		final List< double[][] > front = rays( rayZ( 10, 12, false ) );
		assertArrayEquals( new long[] { 10, 12, 5 }, pick( front, r ).voxel );
		picker.setRefineRadius( 0 );
		assertArrayEquals( new long[] { 10, 12, 5 }, pick( front, r ).voxel );
		picker.setRefineRadius( 3 );
		// from the front, the halo at z 10 is 5 voxels from the bright one: out of the refine radius
		set( 10, 12, 5, 0 );
		assertArrayEquals( new long[] { 10, 12, 10 }, pick( front, r ).voxel );
	}
	
	@Test
	public void surfaceAtThreshold()
	{
		assertArrayEquals( new long[] { 10, 12, 5 }, pick( rays( rayZ( 10, 12, false ) ), RenderSettings.surface( 150 ) ).voxel );
		// the front voxel is below the threshold: the surface is the back one
		assertArrayEquals( new long[] { 10, 12, 15 }, pick( rays( rayZ( 10, 12, false ) ), RenderSettings.surface( 220 ) ).voxel );
		assertNull( pick( rays( rayZ( 10, 12, false ) ), RenderSettings.surface( 256 ) ) );
	}
	
	@Test
	public void clipInsideAndOutside()
	{
		// clip box z in [10, 20): SHOW_INSIDE shows only inside it, SHOW_OUTSIDE only outside
		final FinalRealInterval box = new FinalRealInterval( new double[] { -10, -10, 10 }, new double[] { 50, 50, 20 } );
		final ClipRegion inside = new ClipRegion( ClipRegion.SHOW_INSIDE, box, identity );
		final ClipRegion outside = new ClipRegion( ClipRegion.SHOW_OUTSIDE, box, identity );
		final List< double[][] > ray = rays( rayZ( 10, 12, false ) );
		assertArrayEquals( new long[] { 10, 12, 15 }, pick( ray, RenderSettings.maxIntensity(), inside ).voxel );
		assertArrayEquals( new long[] { 10, 12, 5 }, pick( ray, RenderSettings.maxIntensity(), outside ).voxel );
		
		// volumetric: the front voxel clipped away, the ray goes on to the back one
		final RenderSettings vol = RenderSettings.volumetric( 0, 100, 1 );
		assertArrayEquals( new long[] { 10, 12, 15 }, pick( ray, vol, inside ).voxel );
		// refining does not move the pick into the clipped part
		set( 10, 12, 7, 250 );
		set( 10, 12, 10, 254 ); // within the refine radius of z 7, but clipped
		assertArrayEquals( new long[] { 10, 12, 7 }, pick( ray, vol, outside ).voxel );
		// everything clipped
		final ClipRegion away = new ClipRegion( ClipRegion.SHOW_INSIDE, new FinalRealInterval( new double[] { 100, 100, 100 }, new double[] { 101, 101, 101 } ), identity );
		assertNull( pick( ray, RenderSettings.maxIntensity(), away ) );
		
		// the clip box in its own space: world z in [10, 20) is box z in [0, 10)
		final AffineTransform3D clipTransform = new AffineTransform3D();
		clipTransform.translate( 0, 0, 10 );
		final ClipRegion moved = new ClipRegion( ClipRegion.SHOW_OUTSIDE, 
				new FinalRealInterval( new double[] { -10, -10, 0 }, new double[] { 50, 50, 10 } ), clipTransform );
		assertArrayEquals( new long[] { 10, 12, 7 }, pick( ray, RenderSettings.maxIntensity(), moved ).voxel );
		assertEquals( true, moved.hidesWorld( new double[] { 10, 12, 15 } ) );
		assertEquals( false, moved.hidesWorld( new double[] { 10, 12, 5 } ) );
	}
	
	VolumePick pickNear(final List< double[][] > rays, final RenderSettings render, final double [] near)
	{
		return picker.pick( rays, img, identity, img, identity, render, ClipRegion.NO_CLIPPING, near );
	}
	
	@Test
	public void maxIntensityNearAPoint()
	{
		final List< double[][] > ray = rays( rayZ( 10, 12, false ) );
		final RenderSettings mip = RenderSettings.maxIntensity();
		// near the dimmer voxel's depth: the dimmer one, though the other is brighter
		assertArrayEquals( new long[] { 10, 12, 5 }, pickNear( ray, mip, new double[] { 30, 30, 4 } ).voxel );
		assertArrayEquals( new long[] { 10, 12, 15 }, pickNear( ray, mip, new double[] { 0, 0, 13 } ).voxel );
		// no point: the brightest
		assertArrayEquals( new long[] { 10, 12, 15 }, pickNear( ray, mip, null ).voxel );
		// a maximum below half the brightest does not count, however near
		set( 10, 12, 5, 100 );
		assertArrayEquals( new long[] { 10, 12, 15 }, pickNear( ray, mip, new double[] { 10, 12, 5 } ).voxel );
		// measured from the darkest sample: on a background of 90, 100 is not half way to 255
		for(int z = 0; z < 20; z++)
			if(z != 5 && z != 15)
				set( 10, 12, z, 90 );
		set( 10, 12, 5, 180 );
		assertArrayEquals( new long[] { 10, 12, 5 }, pickNear( ray, mip, new double[] { 10, 12, 5 } ).voxel );
		set( 10, 12, 5, 150 );
		assertArrayEquals( new long[] { 10, 12, 15 }, pickNear( ray, mip, new double[] { 10, 12, 5 } ).voxel );
	}
	
	@Test
	public void nearAPointAcrossRays()
	{
		// the bright voxel is under the click, a dimmer one at the point's depth is under a neighbouring ray
		set( 10, 12, 5, 0 );
		set( 11, 12, 6, 180 );
		final List< double[][] > r = rays( rayZ( 10, 12, false ), rayZ( 11, 12, false ) );
		assertArrayEquals( new long[] { 10, 12, 15 }, pick( r, RenderSettings.maxIntensity() ).voxel );
		assertArrayEquals( new long[] { 11, 12, 6 }, pickNear( r, RenderSettings.maxIntensity(), new double[] { 10, 12, 6 } ).voxel );
	}
	
	@Test
	public void surfaceNearAPoint()
	{
		// both voxels above the threshold: the front one, or the back one near its depth
		final RenderSettings s = RenderSettings.surface( 150 );
		final List< double[][] > ray = rays( rayZ( 10, 12, false ) );
		assertArrayEquals( new long[] { 10, 12, 5 }, pickNear( ray, s, null ).voxel );
		assertArrayEquals( new long[] { 10, 12, 15 }, pickNear( ray, s, new double[] { 10, 12, 14 } ).voxel );
	}
	
	@Test
	public void raySegments()
	{
		// a ray along x from 0 to 10 through the box x in [2, 4]
		final RaySegment s = RaySegment.throughBox( new double[] { 0, 0, 0 }, new double[] { 10, 0, 0 }, 
				new double[] { 2, -1, -1 }, new double[] { 4, 1, 1 } );
		assertEquals( 0.2, s.t0, 1e-12 );
		assertEquals( 0.4, s.t1, 1e-12 );
		assertNull( RaySegment.throughBox( new double[] { 0, 5, 0 }, new double[] { 10, 0, 0 }, 
				new double[] { 2, -1, -1 }, new double[] { 4, 1, 1 } ) );
		final RaySegment all = new RaySegment( 0, 1 );
		assertEquals( 2, all.subtract( s ).size() );
		assertEquals( 1, all.subtract( new RaySegment( -1, 0.5 ) ).size() );
		assertEquals( 0, s.subtract( all ).size() );
		assertEquals( 0.2, all.intersect( s ).t0, 1e-12 );
		assertNull( s.intersect( new RaySegment( 0.5, 1 ) ) );
	}
	
	@Test
	public void anisotropicAndMoved()
	{
		// voxels 0.5 x 0.5 x 2, volume moved by (100, 0, -3)
		final AffineTransform3D t = new AffineTransform3D();
		t.set( 0.5, 0, 0, 100, 0, 0.5, 0, 0, 0, 0, 2, -3 );
		final double [] w = new double[3];
		t.apply( new double[] { 10, 12, 15 }, w );
		final VolumePick p = picker.pick( rays( rayZ( w[0], w[1], false ) ), img, t, img, t, RenderSettings.maxIntensity(), ClipRegion.NO_CLIPPING );
		assertArrayEquals( new long[] { 10, 12, 15 }, p.voxel );
		assertArrayEquals( w, p.world, 1e-9 );
		// a ray beside the volume misses
		assertNull( picker.pick( rays( rayZ( 10, 12, false ) ), img, t, img, t, RenderSettings.maxIntensity(), ClipRegion.NO_CLIPPING ) );
	}
	
	@Test
	public void windowCatchesNearMiss()
	{
		// the central ray passes 2 voxels away, a ray of the window hits
		assertEquals( 0, pick( rays( rayZ( 12, 12, false ) ), RenderSettings.maxIntensity() ).value, 0 );
		final VolumePick p = pick( rays( rayZ( 12, 12, false ), rayZ( 11, 12, false ), rayZ( 10, 12, false ) ), RenderSettings.maxIntensity() );
		assertArrayEquals( new long[] { 10, 12, 15 }, p.voxel );
		// depth is still measured along the central ray
		assertEquals( 115, p.depth, 1e-9 );
		// rays missing the volume are skipped
		assertNotNull( pick( rays( rayZ( -50, 12, false ), rayZ( 10, 12, false ) ), RenderSettings.maxIntensity() ) );
	}
	
	@Test
	public void coarseLevelRefinedAtFullResolution()
	{
		// level 1: 2x downsampled by maximum, voxel centres as in a BDV pyramid
		final Img< UnsignedByteType > coarse = ArrayImgs.unsignedBytes( 20, 20, 10 );
		final RandomAccess< UnsignedByteType > rc = coarse.randomAccess(), rf = img.randomAccess();
		for(int z = 0; z < 20; z++)
			for(int y = 0; y < 40; y++)
				for(int x = 0; x < 40; x++)
				{
					rf.setPosition( new long[] { x, y, z } );
					rc.setPosition( new long[] { x / 2, y / 2, z / 2 } );
					rc.get().set( Math.max( rc.get().get(), rf.get().get() ) );
				}
		final AffineTransform3D t1 = new AffineTransform3D();
		t1.set( 2, 0, 0, 0.5, 0, 2, 0, 0.5, 0, 0, 2, 0.5 );
		final VolumePick p = picker.pick( rays( rayZ( 10.5, 12.5, false ) ), coarse, t1, img, identity, RenderSettings.maxIntensity(), ClipRegion.NO_CLIPPING );
		assertArrayEquals( new long[] { 10, 12, 15 }, p.voxel );
		assertEquals( 255, p.value, 0 );
	}
}
