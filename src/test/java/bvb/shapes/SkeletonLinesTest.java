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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.junit.Test;

import bvb.shapes.SkeletonMeshBuilder.Colors;
import bvb.shapes.SkeletonMeshBuilder.Geometry;
import bvb.shapes.SkeletonMeshBuilder.Params;

public class SkeletonLinesTest
{
	static Params lines()
	{
		final Params p = new Params();
		p.bLines = true;
		return p;
	}
	
	static float[] seg(final double... v)
	{
		final float[] out = new float[v.length];
		for(int i = 0; i < v.length; i++)
			out[i] = (float) v[i];
		return out;
	}
	
	static float[] part(final float[] a, final int seg)
	{
		final float[] out = new float[6];
		System.arraycopy( a, seg * 6, out, 0, 6 );
		return out;
	}
	
	@Test
	public void testSegments()
	{
		//soma (1 node), branch 2 from the soma (duplicate node merged), 
		//branch 3 from node 1 of branch 2 (parent node prepended)
		final Geometry g = SkeletonMeshBuilder.build( SkeletonRecolorTest.tree(), lines() );
		assertNull( g.mesh );
		assertEquals( 6 * 6, g.lines.length );
		assertArrayEquals( seg( 0, 0, 0, 0, 0, 0 ), part( g.lines, 0 ), 0f );
		assertArrayEquals( seg( 0, 0, 0, 5, 0, 0 ), part( g.lines, 1 ), 0f );
		assertArrayEquals( seg( 5, 0, 0, 10, 0, 0 ), part( g.lines, 2 ), 0f );
		assertArrayEquals( seg( 5, 0, 0, 6, 2, 0 ), part( g.lines, 3 ), 0f );
		assertArrayEquals( seg( 8, 6, 0, 9, 9, 0 ), part( g.lines, 5 ), 0f );
		
		//colors: 4 bytes per segment end, branch 2 is red, the others use the default (white)
		final byte[] c = SkeletonRecolorTest.bytes( g.colors );
		assertEquals( 6 * 8, c.length );
		for(int s = 0; s < 6; s++)
		{
			final int red = ( s == 1 || s == 2 ) ? 0 : 255;
			for(int e = 0; e < 2; e++)
			{
				final int j = s * 8 + e * 4;
				assertEquals( 255, c[j] & 0xFF );
				assertEquals( red, c[j + 1] & 0xFF );
				assertEquals( red, c[j + 2] & 0xFF );
				assertEquals( 255, c[j + 3] & 0xFF );
			}
		}
		
		//bounds of the nodes, no radius
		assertEquals( 0.0, g.bounds.realMin( 0 ), 0 );
		assertEquals( 10.0, g.bounds.realMax( 0 ), 0 );
		assertEquals( 9.0, g.bounds.realMax( 1 ), 0 );
	}
	
	/** segments drawn at a spacing leave no longer gaps, and wide spacings use a part of the segments of the finer ones **/
	@Test
	public void testLineSteps()
	{
		final int n = 3000;
		final Random rnd = new Random( 3 );
		final double[] xyz = new double[n * 3];
		for(int i = 1; i < n; i++)
			xyz[i * 3] = xyz[i * 3 - 3] + ( i % 50 == 0 ? 20.0 : 0.6 * rnd.nextDouble() );
		final SkeletonData data = new SkeletonData();
		data.addBranch( 1, xyz, null, 0xFF808080, -1, -1, 3 );
		final Geometry g = SkeletonMeshBuilder.build( data, lines() );
		final int nSeg = g.lines.length / 6;
		assertEquals( nSeg, g.lineSteps.length );
		assertEquals( SkeletonMeshBuilder.ALWAYS_DRAWN, g.lineSteps[0], 0f );
		int nBefore = nSeg + 1;
		for(double spacing = 1.0 / 64; spacing < 1000; spacing *= 2)
		{
			int nDrawn = 0;
			float end = 0;
			for(int s = 0; s < nSeg; s++)
			{
				if(g.lineSteps[s] < spacing)
					continue;
				assertTrue( g.lines[s * 6] - end <= spacing );
				end = g.lines[s * 6 + 3];
				nDrawn++;
			}
			assertTrue( g.lines[nSeg * 6 - 3] - end <= spacing );
			assertTrue( nDrawn <= nBefore );
			nBefore = nDrawn;
		}
		//zoomed out: few are left
		assertTrue( nBefore < 10 );
		
		//no length: never needed
		assertEquals( 0f, SkeletonMeshBuilder.lineStep( 5, 5 ), 0f );
		assertEquals( 4f, SkeletonMeshBuilder.lineStep( 3, 5 ), 0f );
		assertEquals( 0.5f, SkeletonMeshBuilder.lineStep( 4.25, 4.75 ), 0f );
		//single node: always drawn
		assertEquals( SkeletonMeshBuilder.ALWAYS_DRAWN, SkeletonMeshBuilder.build( SkeletonRecolorTest.tree(), lines() ).lineSteps[0], 0f );
	}
	
	@Test
	public void testPerNodeColors()
	{
		final Map<Integer, int[]> colors = new HashMap<>();
		colors.put( 3, new int[] {0xFF0000FF, 0xFF00FF00, 0xFFFF0000} );
		final Geometry g = SkeletonMeshBuilder.build( SkeletonRecolorTest.tree().withBranchColors( colors ), lines() );
		final byte[] c = SkeletonRecolorTest.bytes( g.colors );
		//branch 3: parent node takes the color of node 0, then node 0 → 1, node 1 → 2
		final int[][] expect = { {0, 0, 255}, {0, 0, 255}, {0, 0, 255}, {0, 255, 0}, {0, 255, 0}, {255, 0, 0} };
		for(int k = 0; k < 6; k++)
		{
			final int j = 3 * 8 + k * 4;
			assertEquals( expect[k][0], c[j] & 0xFF );
			assertEquals( expect[k][1], c[j + 1] & 0xFF );
			assertEquals( expect[k][2], c[j + 2] & 0xFF );
		}
	}
	
	/** recoloring lines must give exactly the colors of a full rebuild **/
	@Test
	public void testRecolorSameAsRebuild()
	{
		final SkeletonData d = SkeletonRecolorTest.tree();
		final Geometry g = SkeletonMeshBuilder.build( d, lines() );
		final Map<Integer, int[]> colors = new HashMap<>();
		colors.put( 1, new int[] {0xFF00FF00} );
		colors.put( 3, new int[] {0xFF0000FF, 0x800000FF, 0xFF00FFFF} );
		final SkeletonData d2 = d.withBranchColors( colors );
		final Colors fast = SkeletonMeshBuilder.fillColors( d2, g.layout, 0xFFFFFFFF );
		final Geometry full = SkeletonMeshBuilder.build( d2, lines() );
		assertArrayEquals( SkeletonRecolorTest.bytes( full.colors ), SkeletonRecolorTest.bytes( fast.rgba ) );
		assertTrue( fast.bTransparent );
	}
	
	@Test
	public void testShapeModes()
	{
		final SkeletonShape shape = new SkeletonShape( SkeletonRecolorTest.tree() );
		assertEquals( SkeletonShape.RENDER_TUBES, shape.getSkeletonRenderMode() );
		//tubes: bounds include radii
		assertTrue( shape.boundingBoxNotTransformed().realMax( 0 ) > 10.0 );
		shape.setSkeletonRenderMode( SkeletonShape.RENDER_LINES );
		assertEquals( SkeletonShape.RENDER_LINES, shape.getSkeletonRenderMode() );
		assertEquals( 10.0, shape.boundingBoxNotTransformed().realMax( 0 ), 0 );
		shape.setLineWidth( 3.5f );
		assertEquals( 3.5f, shape.getLineWidth(), 0f );
		shape.setBranchColor( 3, 0xFF123456 );
		shape.setSkeletonRenderMode( SkeletonShape.RENDER_TUBES );
		assertEquals( 0xFF123456, shape.getSkeletonData().getBranch( 3 ).argb( 1, 0 ) );
		assertTrue( shape.isNodeColorsUsed() );
	}
	
	@Test
	public void testNodes()
	{
		final SkeletonData d = SkeletonRecolorTest.tree();
		final Params p = new Params();
		p.defaultRadius = 1.0;
		p.nodeScale = 2.0;
		final SkeletonMeshBuilder.Nodes nodes = SkeletonMeshBuilder.buildNodes( d, p, true );
		//every node of every branch, duplicates included
		assertEquals( d.numNodes(), nodes.size() );
		assertEquals( d.numNodes() * 3, nodes.xyz.length );
		//soma radius 2 -> diameter 2 * 2 * 2; branch 2 has no radii -> default 1
		assertEquals( 8f, nodes.diameters[0], 1e-6f );
		assertEquals( 4f, nodes.diameters[1], 1e-6f );
		//branch 2 is red, the soma has no color -> default white
		assertArrayEquals( new float[] {1f, 1f, 1f, 1f}, java.util.Arrays.copyOfRange( nodes.rgba, 0, 4 ), 0f );
		assertArrayEquals( new float[] {1f, 0f, 0f, 1f}, java.util.Arrays.copyOfRange( nodes.rgba, 4, 8 ), 0f );
		//no colors wanted
		assertNull( SkeletonMeshBuilder.buildNodes( d, p, false ).rgba );
		
		final SkeletonShape shape = new SkeletonShape( d );
		shape.setShowNodes( true );
		shape.setNodeScale( 3.0 );
		assertTrue( shape.isNodesShown() );
		assertEquals( 3.0, shape.getNodeScale(), 0.0 );
	}
	
	@Test
	public void testBuildTime()
	{
		//10k branches of 20 nodes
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
		double msLines = 0, msTubes = 0;
		Geometry gl = null;
		for(int rep = 0; rep < 4; rep++)
		{
			gl = null;
			final long t0 = System.nanoTime();
			gl = SkeletonMeshBuilder.build( data, lines() );
			if(rep > 0) // first is warm up
				msLines += ( System.nanoTime() - t0 ) / 1e6;
		}
		if(gl != null)
		{
			final long bytesLines = gl.lines.length * 4L + gl.colors.limit();
			long bytesTubes = 0;
			for(int rep = 0; rep < 2; rep++)
			{
				final long t0 = System.nanoTime();
				final Geometry gt = SkeletonMeshBuilder.build( data, new Params() );
				if(rep > 0)
					msTubes += ( System.nanoTime() - t0 ) / 1e6;
				//positions, normals, uv, triangles, colors
				bytesTubes = gt.mesh.vertices().size() * 4L * 8 + gt.mesh.triangles().size() * 12L + gt.colors.limit();
			}
			System.out.printf( "10k branches: lines %.1f ms, %.1f MB; tubes %.1f ms, %.1f MB%n", 
					msLines / 3, bytesLines / 1e6, msTubes, bytesTubes / 1e6 );
			//20 nodes: 19 segments, plus one from the parent's last node (elsewhere) for all but the first branch
			assertEquals( ( 9999 * 20 + 19 ) * 6, gl.lines.length );
		}
	}
}
