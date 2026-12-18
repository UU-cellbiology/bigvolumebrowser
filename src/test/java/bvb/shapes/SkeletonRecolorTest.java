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
package bvb.shapes;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.junit.Test;

import bvb.shapes.SkeletonMeshBuilder.Colors;
import bvb.shapes.SkeletonMeshBuilder.Geometry;
import bvb.shapes.SkeletonMeshBuilder.Params;

public class SkeletonRecolorTest
{
	/** tree with a forked child (parent node prepended), a duplicate node and a single-node soma **/
	static SkeletonData tree()
	{
		final SkeletonData d = new SkeletonData();
		d.addBranch( 1, new double[] {0, 0, 0}, new double[] {2}, null, SkeletonData.NO_PARENT, 0, SkeletonData.TYPE_SOMA );
		d.addBranch( 2, new double[] {0, 0, 0, 5, 0, 0, 5, 0, 0, 10, 0, 0}, null, new int[] {0xFFFF0000}, 1, 0, 3 );
		d.addBranch( 3, new double[] {6, 2, 0, 8, 6, 0, 9, 9, 0}, null, null, 2, 1, 3 );
		return d;
	}
	
	static byte[] bytes(final ByteBuffer b)
	{
		final ByteBuffer d = b.duplicate();
		d.rewind();
		final byte[] out = new byte[d.limit()];
		d.get( out );
		return out;
	}
	
	/** recoloring must give exactly the colors of a full rebuild **/
	@Test
	public void testSameAsRebuild()
	{
		final Params params = new Params();
		final SkeletonData d = tree();
		final Geometry g = SkeletonMeshBuilder.build( d, params );
		
		final Map<Integer, int[]> colors = new HashMap<>();
		colors.put( 1, new int[] {0xFF00FF00} );
		colors.put( 3, new int[] {0xFF0000FF, 0x800000FF, 0xFF00FFFF} );
		colors.put( 99, new int[] {0xFFFFFFFF} ); // unknown, ignored
		final SkeletonData d2 = d.withBranchColors( colors );
		
		final Colors fast = SkeletonMeshBuilder.fillColors( d2, g.layout, params.defaultARGB );
		final Geometry full = SkeletonMeshBuilder.build( d2, params );
		assertArrayEquals( bytes( full.colors ), bytes( fast.rgba ) );
		assertTrue( fast.bTransparent );
		assertEquals( full.bTransparentNodes, fast.bTransparent );
		
		//geometry is shared, original unchanged
		assertSame( d.getBranch( 2 ), d2.getBranch( 2 ) );
		assertFalse( d.getBranch( 1 ).hasColor() );
		assertEquals( d.numNodes(), d2.numNodes() );
	}
	
	@Test
	public void testRemoveColors()
	{
		final SkeletonData d = tree();
		final Map<Integer, int[]> colors = new HashMap<>();
		colors.put( 2, null );
		final SkeletonData d2 = d.withBranchColors( colors );
		assertFalse( d2.hasColors() );
		assertNull( SkeletonMeshBuilder.fillColors( d2, SkeletonMeshBuilder.build( d, new Params() ).layout, 0xFFFFFFFF ) );
	}
	
	@Test
	public void testWrongLength()
	{
		final Map<Integer, int[]> colors = new HashMap<>();
		colors.put( 2, new int[] {1, 2} );
		try
		{
			tree().withBranchColors( colors );
			fail( "expected IllegalArgumentException" );
		}
		catch ( IllegalArgumentException e )
		{
			//expected
		}
	}
	
	@Test
	public void testShape()
	{
		final SkeletonShape shape = new SkeletonShape( tree() );
		shape.setBranchColor( 3, 0xFF123456 );
		assertEquals( 0xFF123456, shape.getSkeletonData().getBranch( 3 ).argb( 0, 0 ) );
		//a rebuild keeps the new colors
		shape.setTubeSides( 12 );
		assertEquals( 0xFF123456, shape.getSkeletonData().getBranch( 3 ).argb( 2, 0 ) );
	}
	
	@Test
	public void testRecolorTime()
	{
		//10k branches of 20 nodes, as in SkeletonMeshBuilderTest
		final Random rnd = new Random( 1 );
		final SkeletonData data = new SkeletonData();
		for(int b = 0; b < 10000; b++)
		{
			final double[] xyz = new double[20 * 3];
			double x = rnd.nextDouble() * 1000, y = rnd.nextDouble() * 1000, z = rnd.nextDouble() * 1000;
			for(int i = 0; i < 20; i++)
			{
				x += rnd.nextGaussian();
				y += rnd.nextGaussian();
				z += rnd.nextGaussian();
				xyz[i * 3] = x;
				xyz[i * 3 + 1] = y;
				xyz[i * 3 + 2] = z;
			}
			data.addBranch( b, xyz, null, 0xFF808080, b > 0 ? b - 1 : -1, 19, 3 );
		}
		final Params params = new Params();
		final Geometry g = SkeletonMeshBuilder.build( data, params );
		final Map<Integer, int[]> colors = new HashMap<>();
		double ms = 0;
		for(int rep = 0; rep < 6; rep++)
		{
			colors.clear();
			for(int b = 0; b < 10000; b++)
				colors.put( b, new int[] {0xFF000000 | rnd.nextInt( 0xFFFFFF )} );
			final long t0 = System.nanoTime();
			final SkeletonData d2 = data.withBranchColors( colors );
			SkeletonMeshBuilder.fillColors( d2, g.layout, params.defaultARGB );
			if(rep > 0) // first is warm up
				ms += ( System.nanoTime() - t0 ) / 1e6;
		}
		System.out.printf( "Recolor of 10k branches (%d vertices): %.1f ms (no rebuild)%n", g.mesh.vertices().size(), ms / 5 );
	}
}
