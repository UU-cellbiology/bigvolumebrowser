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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.Random;

import net.imglib2.RealInterval;

import org.junit.Test;

import bvb.shapes.SkeletonMeshBuilder.Geometry;
import bvb.shapes.SkeletonMeshBuilder.Params;

public class SkeletonMeshBuilderTest
{
	static final int SIDES = 8;
	static final int SPHERE_VERTS = ( SIDES / 2 + 1 ) * SIDES;
	
	@Test
	public void testValidation()
	{
		final SkeletonData data = new SkeletonData();
		data.addBranch( 1, new double[] {0, 0, 0, 1, 0, 0}, null, (int[]) null, SkeletonData.NO_PARENT, 0, 0 );
		expectFail( () -> data.addBranch( 1, new double[] {0, 0, 0}, null, (int[]) null, -1, 0, 0 ) );
		expectFail( () -> data.addBranch( 2, new double[] {0, 0}, null, (int[]) null, -1, 0, 0 ) );
		expectFail( () -> data.addBranch( 3, new double[] {0, 0, 0, 1, 1, 1}, new double[] {1}, (int[]) null, -1, 0, 0 ) );
		expectFail( () -> data.addBranch( 4, new double[] {0, 0, 0, 1, 1, 1}, null, new int[] {1, 2, 3}, -1, 0, 0 ) );
		expectFail( () -> data.addBranch( 5, new double[] {0, Double.NaN, 0}, null, (int[]) null, -1, 0, 0 ) );
		assertEquals( 1, data.numBranches() );
		assertEquals( 2, data.numNodes() );
	}
	
	@Test
	public void testArraysAreCopied()
	{
		final double[] xyz = new double[] {0, 0, 0, 10, 0, 0};
		final SkeletonData data = new SkeletonData().addBranch( 7, xyz, null, (int[]) null, -1, 0, 0 );
		xyz[3] = 99;
		assertEquals( 10.0, data.getBranch( 7 ).x( 1 ), 0.0 );
	}
	
	@Test
	public void testSomaSphere()
	{
		final SkeletonData data = new SkeletonData()
				.addBranch( 0, new double[] {5, 6, 7}, new double[] {2}, (int[]) null, -1, 0, SkeletonData.TYPE_SOMA );
		final Geometry g = SkeletonMeshBuilder.build( data, params() );
		assertEquals( SPHERE_VERTS, g.mesh.vertices().size() );
		assertNull( g.colors );
		assertBounds( g.bounds, new double[] {3, 4, 5}, new double[] {7, 8, 9}, 1e-5 );
		checkMesh( g );
	}
	
	@Test
	public void testTubeWithChild()
	{
		final SkeletonData data = new SkeletonData();
		//parent along x, radius 1
		data.addBranch( 10, new double[] {0, 0, 0, 10, 0, 0, 20, 0, 0}, new double[] {1, 1, 1}, (int[]) null, -1, 0, 3 );
		//child starts away from parent node 1: the parent node is prepended
		data.addBranch( 11, new double[] {10, 5, 0, 10, 10, 0}, new double[] {0.5, 0.5}, (int[]) null, 10, 1, 3 );
		final Geometry g = SkeletonMeshBuilder.build( data, params() );
		final int expected = 3 * SIDES + 2 * SPHERE_VERTS + 3 * SIDES + 2 * SPHERE_VERTS;
		assertEquals( expected, g.mesh.vertices().size() );
		assertBounds( g.bounds, new double[] {-1, -1, -1}, new double[] {21, 10.5, 1}, 1e-5 );
		checkMesh( g );
		
		//straight tube: ring vertices are at radius 1 from the x axis
		for(int v = 0; v < 3 * SIDES; v++)
		{
			final double y = g.mesh.vertices().y( v );
			final double z = g.mesh.vertices().z( v );
			assertEquals( 1.0, Math.sqrt( y * y + z * z ), 1e-5 );
		}
	}
	
	@Test
	public void testColorsAndTransparency()
	{
		final SkeletonData data = new SkeletonData();
		data.addBranch( 0, new double[] {0, 0, 0, 1, 0, 0}, null, 0xFFFF0000, -1, 0, 0 );
		//no colors: default color
		data.addBranch( 1, new double[] {0, 0, 0, 0, 1, 0}, null, (int[]) null, 0, 0, 0 );
		Geometry g = SkeletonMeshBuilder.build( data, params() );
		assertNotNull( g.colors );
		assertEquals( g.mesh.vertices().size() * 4, g.colors.limit() );
		assertEquals( (byte) 0xFF, g.colors.get( 0 ) );
		assertEquals( (byte) 0x00, g.colors.get( 1 ) );
		assertEquals( (byte) 0xFF, g.colors.get( 3 ) );
		assertFalse( g.bTransparentNodes );
		
		final SkeletonData dataT = new SkeletonData()
				.addBranch( 0, new double[] {0, 0, 0, 1, 0, 0}, null, 0x80FF0000, -1, 0, 0 );
		g = SkeletonMeshBuilder.build( dataT, params() );
		assertTrue( g.bTransparentNodes );
	}
	
	@Test
	public void testDuplicateNodesAndNoRadii()
	{
		//repeated nodes and a U-turn must not give NaN
		final SkeletonData data = new SkeletonData()
				.addBranch( 0, new double[] {0, 0, 0, 0, 0, 0, 2, 0, 0, 2, 0, 0, 0, 0, 0}, null, (int[]) null, -1, 0, 0 );
		final Geometry g = SkeletonMeshBuilder.build( data, params() );
		checkMesh( g );
		//all nodes the same point: drawn as a sphere
		final SkeletonData point = new SkeletonData()
				.addBranch( 0, new double[] {1, 1, 1, 1, 1, 1}, null, (int[]) null, -1, 0, 0 );
		assertEquals( SPHERE_VERTS, SkeletonMeshBuilder.build( point, params() ).mesh.vertices().size() );
	}
	
	@Test
	public void testLargeCoordinates()
	{
		final double off = 40000.0;
		final SkeletonData data = new SkeletonData()
				.addBranch( 0, new double[] {off, off, off, off + 1, off, off}, new double[] {0.1, 0.1}, (int[]) null, -1, 0, 0 );
		final Geometry g = SkeletonMeshBuilder.build( data, params() );
		assertBounds( g.bounds, new double[] {off - 0.1, off - 0.1, off - 0.1}, new double[] {off + 1.1, off + 0.1, off + 0.1}, 1e-3 );
		checkMesh( g );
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
			final double[] r = new double[20];
			final int[] c = new int[20];
			double x = rnd.nextDouble() * 1000, y = rnd.nextDouble() * 1000, z = rnd.nextDouble() * 1000;
			for(int i = 0; i < 20; i++)
			{
				x += rnd.nextGaussian();
				y += rnd.nextGaussian();
				z += rnd.nextGaussian();
				xyz[i * 3] = x;
				xyz[i * 3 + 1] = y;
				xyz[i * 3 + 2] = z;
				r[i] = 0.5;
				c[i] = 0xFF000000 | rnd.nextInt( 0xFFFFFF );
			}
			data.addBranch( b, xyz, r, c, b > 0 ? b - 1 : -1, 19, 3 );
		}
		//warm up
		SkeletonMeshBuilder.build( data, params() );
		final long t0 = System.nanoTime();
		final Geometry g = SkeletonMeshBuilder.build( data, params() );
		final double ms = ( System.nanoTime() - t0 ) / 1e6;
		System.out.printf( "Skeleton of 10k branches (200k nodes): %d vertices, %d triangles, built in %.0f ms%n", 
				g.mesh.vertices().size(), g.mesh.triangles().size(), ms );
		checkMesh( g );
	}
	
	static Params params()
	{
		final Params p = new Params();
		p.nTubeSides = SIDES;
		return p;
	}
	
	/** indices in range, finite positions, unit normals **/
	static void checkMesh( final Geometry g )
	{
		final long nV = g.mesh.vertices().size();
		final IntBuffer idx = g.mesh.triangles().indices();
		for(int i = 0; i < idx.limit(); i++)
		{
			assertTrue( idx.get( i ) >= 0 && idx.get( i ) < nV );
		}
		final FloatBuffer v = g.mesh.vertices().verts();
		final FloatBuffer n = g.mesh.vertices().normals();
		for(int i = 0; i < nV; i++)
		{
			for(int d = 0; d < 3; d++)
			{
				assertTrue( Float.isFinite( v.get( i * 3 + d ) ) );
			}
			final double len = Math.sqrt( n.get( i * 3 ) * n.get( i * 3 ) + n.get( i * 3 + 1 ) * n.get( i * 3 + 1 ) + n.get( i * 3 + 2 ) * n.get( i * 3 + 2 ) );
			assertEquals( 1.0, len, 1e-4 );
		}
	}
	
	static void assertBounds( final RealInterval in, final double[] min, final double[] max, final double tol )
	{
		for(int d = 0; d < 3; d++)
		{
			assertEquals( min[d], in.realMin( d ), tol );
			assertEquals( max[d], in.realMax( d ), tol );
		}
	}
	
	static void expectFail( final Runnable r )
	{
		try
		{
			r.run();
			fail( "Expected IllegalArgumentException" );
		}
		catch ( IllegalArgumentException e )
		{
			//expected
		}
	}
}
