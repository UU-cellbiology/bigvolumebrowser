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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.junit.Test;

import net.imglib2.FinalRealInterval;
import net.imglib2.realtransform.AffineTransform3D;

import bvb.shapes.SkeletonData;
import bvb.shapes.SkeletonShape;

/** Picking skeletons on the screen, with a simple orthographic projection: one world unit per pixel, depth along z. **/
public class SkeletonPickerTest
{
	/** screen x, y = world x, y; depth from z -100 (near) to 100 (far) **/
	static final ScreenProjection ORTHO = new ScreenProjection()
	{
		@Override
		public boolean project(final double [] world, final double [] screen)
		{
			screen[0] = world[0];
			screen[1] = world[1];
			screen[2] = ( world[2] + 100 ) / 200;
			return screen[2] >= 0 && screen[2] <= 1;
		}

		@Override
		public double pixelsPerUnit(final double [] world)
		{
			return 1;
		}
	};
	
	final SkeletonPicker picker = new SkeletonPicker();
	
	/** a trunk along x from (0, 0) to (100, 0), radius 4, and a branch from its node 2 (x 50) up to (50, 60), radius 2 **/
	static SkeletonShape tree(final double z)
	{
		final SkeletonData d = new SkeletonData();
		d.addBranch( 1, new double[] { 0, 0, z, 25, 0, z, 50, 0, z, 75, 0, z, 100, 0, z }, new double[] { 4, 4, 4, 4, 4 }, null, SkeletonData.NO_PARENT, -1, SkeletonData.TYPE_AXON );
		d.addBranch( 2, new double[] { 50, 20, z, 50, 40, z, 50, 60, z }, new double[] { 2, 2, 2 }, null, 1, 2, SkeletonData.TYPE_BASAL_DENDRITE );
		return new SkeletonShape( d, "tree z " + z );
	}
	
	SkeletonPick pick(final double x, final double y, final SkeletonShape... shapes)
	{
		return picker.pick( Arrays.asList( shapes ), x, y, ORTHO, 0 );
	}
	
	@Test
	public void tubeHitAndNearHit()
	{
		final SkeletonShape t = tree( 0 );
		final SkeletonPick p = pick( 30, 3, t );
		assertSame( t, p.shape );
		assertEquals( 1, p.branchId );
		assertEquals( 1, p.node ); // x 30 is nearer node 1 (x 25) than node 2 (x 50)
		assertTrue( p.onShape );
		assertArrayEquals( new double[] { 30, 0, 0 }, p.world, 1e-9 );
		assertEquals( 3, p.distance, 1e-9 );
		// outside the radius (4) but within the tolerance (5)
		final SkeletonPick near = pick( 30, 4.5, t );
		assertFalse( near.onShape );
		assertNull( pick( 30, 6, t ) );
	}
	
	@Test
	public void segmentAndFraction()
	{
		final SkeletonShape t = tree( 0 );
		// trunk nodes every 25: x 60 is on the segment from node 2 (x 50) to node 3 (x 75), 0.4 along it
		final SkeletonPick p = pick( 60, 1, t );
		assertEquals( 2, p.segment );
		assertEquals( 0.4, p.fraction, 1e-9 );
		assertEquals( 2, p.node );
		// at a node: fraction 0 or 1 of a segment next to it
		final SkeletonPick atNode = pick( 75, 1, t );
		assertEquals( 75, atNode.world[0], 1e-9 );
		assertTrue( ( atNode.segment == 2 && Math.abs( atNode.fraction - 1 ) < 1e-9 ) 
				|| ( atNode.segment == 3 && Math.abs( atNode.fraction ) < 1e-9 ) );
		// the join to the parent is not a segment of the branch
		assertEquals( -1, pick( 51, 12, t ).segment );
		// a node sphere neither
		t.setShowNodes( true );
		t.setNodeScale( 2 );
		final SkeletonPick sphere = pick( 75, 6, t );
		assertEquals( -1, sphere.segment );
		assertEquals( 3, sphere.node );
	}
	
	@Test
	public void branchAndJoin()
	{
		final SkeletonShape t = tree( 0 );
		final SkeletonPick p = pick( 51, 45, t );
		assertEquals( 2, p.branchId );
		assertEquals( 1, p.node );
		// the join from the trunk (50, 0) to the branch's first node (50, 20) belongs to the branch, node 0
		final SkeletonPick join = pick( 51, 12, t );
		assertEquals( 2, join.branchId );
		assertEquals( 0, join.node );
	}
	
	@Test
	public void linesUseLineWidth()
	{
		final SkeletonShape t = tree( 0 );
		t.setSkeletonRenderMode( SkeletonShape.RENDER_LINES );
		t.setLineWidth( 2f );
		// 3 px off the trunk: outside the line (1 px half width), a near hit
		assertFalse( pick( 30, 3, t ).onShape );
		assertTrue( pick( 30, 0.5, t ).onShape );
		picker.setTolerance( 2 );
		assertNull( pick( 30, 3, t ) );
	}
	
	@Test
	public void nearestToViewerWins()
	{
		final SkeletonShape front = tree( -10 ), back = tree( 10 );
		assertSame( front, pick( 30, 1, back, front ).shape );
		// a hit beats a near hit, even behind
		front.setSkeletonRenderMode( SkeletonShape.RENDER_LINES );
		assertSame( back, pick( 30, 3, front, back ).shape );
	}
	
	@Test
	public void nearestOnScreen()
	{
		final SkeletonShape t = tree( 0 );
		// far from everything: the trunk (radius 4) is 26 px below, the branch (radius 2) 28 px to the left
		final SkeletonPick far = picker.pickNearest( Arrays.asList( t ), 80, 30, ORTHO, 0 );
		assertEquals( 1, far.branchId );
		assertFalse( far.onShape );
		assertEquals( 30, far.distance, 1e-9 );
		final SkeletonPick left = picker.pickNearest( Arrays.asList( t ), 75, 50, ORTHO, 0 );
		assertEquals( 2, left.branchId );
		// the nearest on screen, not the one closest to the viewer: a tree in front, 20 px further away
		final SkeletonShape front = tree( -10 );
		final AffineTransform3D up = new AffineTransform3D();
		up.translate( 0, -20, 0 );
		front.setTransform( up );
		assertSame( t, picker.pickNearest( Arrays.asList( front, t ), 30, 10, ORTHO, 0 ).shape );
		// on drawn shapes, the one closest to the viewer, as for a click
		final SkeletonShape over = tree( -10 );
		assertSame( over, picker.pickNearest( Arrays.asList( t, over ), 30, 1, ORTHO, 0 ).shape );
		// nothing shown
		t.setVisible( false );
		assertNull( picker.pickNearest( Arrays.asList( t ), 80, 30, ORTHO, 0 ) );
	}
	
	@Test
	public void hiddenClippedAndOtherTimepoint()
	{
		final SkeletonShape t = tree( 0 );
		t.setVisible( false );
		assertNull( pick( 30, 1, t ) );
		t.setVisible( true );
		t.setTimePoint( 3 );
		assertNull( pick( 30, 1, t ) );
		t.setTimePoint( 0 );
		assertEquals( 1, pick( 30, 1, t ).branchId );
		// clip box over x 0..40: shown only outside it
		t.setClipInterval( new FinalRealInterval( new double[] { -10, -10, -10 }, new double[] { 40, 100, 10 } ) );
		t.setClipState( ClipRegion.SHOW_OUTSIDE );
		assertNull( pick( 30, 1, t ) );
		assertEquals( 1, pick( 60, 1, t ).branchId );
	}
	
	@Test
	public void transformedShape()
	{
		// the shape moved by (0, 100, 0) and scaled 2x: radius 4 becomes 8
		final SkeletonShape t = tree( 0 );
		final AffineTransform3D tr = new AffineTransform3D();
		tr.scale( 2 );
		tr.translate( 0, 100, 0 );
		t.setTransform( tr );
		final SkeletonPick p = pick( 60, 107, t );
		assertTrue( p.onShape );
		assertArrayEquals( new double[] { 60, 100, 0 }, p.world, 1e-9 );
		assertNull( pick( 60, 1, t ) );
	}
	
	@Test
	public void nodeSpheres()
	{
		final SkeletonShape t = tree( 0 );
		t.setShowNodes( true );
		t.setNodeScale( 2 );
		// 6 px from node 3 (75, 0): outside the tube (4) and the tolerance (5), on the sphere (8)
		final SkeletonPick p = pick( 75, 6, t );
		assertTrue( p.onShape );
		assertEquals( 3, p.node );
	}
}
