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
import java.util.ArrayList;
import java.util.Random;

import bvb.core.BigVolumeBrowser;
import bvb.scene.VisMesh;
import bvb.shapes.SkeletonData;
import bvb.shapes.SkeletonShape;
import ij.ImageJ;

/** 
 * Skeletons (traced neurons) through the hosted API:
 * addSkeleton, replaceSkeleton, removeSkeleton and the close listener,
 * all called from a background thread, as a host like SNT would do.
 */
public class Example005Skeleton
{
	/** far from the origin, to check that large world coordinates are fine **/
	static final double OFFSET = 20000.0;
	
	public static void main( final String[] args ) throws InterruptedException
	{
		new ImageJ();
		
		final BigVolumeBrowser bvb = new BigVolumeBrowser();
		bvb.startBVB( "Skeletons" );
		
		final Thread worker = new Thread( () -> runDemo( bvb ), "skeleton-host" );
		
		bvb.addBVBListener( new BigVolumeBrowser.Listener()
		{
			@Override
			public void bvbRestarted() {}
			
			@Override
			public void bvbClosed()
			{
				System.out.println( "BVB closed, stopping updates." );
				worker.interrupt();
			}
		});
		worker.start();
	}
	
	static void runDemo( final BigVolumeBrowser bvb )
	{
		//neuron with per-node colors (by distance from the soma)
		final SkeletonData neuron1 = randomNeuron( new Random( 1 ), OFFSET, OFFSET, OFFSET, true );
		final SkeletonShape sk1 = bvb.addSkeleton( "neuron colored", neuron1, true );
		
		//neuron without colors: uses the shape color
		final SkeletonData neuron2 = randomNeuron( new Random( 2 ), OFFSET + 300, OFFSET, OFFSET, false );
		final SkeletonShape sk2 = bvb.addSkeleton( "neuron plain", neuron2 );
		sk2.setColor( Color.ORANGE );
		sk2.setSurfaceRender( VisMesh.SURFACE_SHINY );
		
		//"path being traced": one branch, replaced 30 times a second
		final ArrayList<double[]> path = new ArrayList<>();
		path.add( new double[] {OFFSET + 150, OFFSET - 200, OFFSET} );
		final SkeletonShape tracing = bvb.addSkeleton( "tracing", pathData( path ) );
		tracing.setColor( Color.MAGENTA );
		
		final Random rnd = new Random( 3 );
		final double[] dir = new double[] {0, 1, 0};
		long nTotalTime = 0;
		int nUpdates = 0;
		try
		{
			for(int i = 0; i < 300; i++)
			{
				Thread.sleep( 33 );
				final double[] last = path.get( path.size() - 1 );
				for(int d = 0; d < 3; d++)
				{
					dir[d] += 0.3 * rnd.nextGaussian();
				}
				normalize( dir );
				path.add( new double[] {last[0] + 3 * dir[0], last[1] + 3 * dir[1], last[2] + 3 * dir[2]} );
				final long t0 = System.nanoTime();
				bvb.replaceSkeleton( tracing, pathData( path ) );
				nTotalTime += System.nanoTime() - t0;
				nUpdates++;
				
				//recolor the first neuron now and then (replace with new colors)
				if(i % 60 == 59)
				{
					bvb.replaceSkeleton( sk1, recolor( neuron1, rnd.nextFloat() ) );
				}
			}
			System.out.printf( "replaceSkeleton of the tracing path: %.2f ms on average%n", nTotalTime / 1e6 / nUpdates );
			
			//done tracing: remove the temporary path, keep it as part of the second neuron
			Thread.sleep( 1000 );
			bvb.removeSkeleton( tracing );
		}
		catch ( InterruptedException e )
		{
			//BVB was closed
		}
	}
	
	static SkeletonData pathData( final ArrayList<double[]> path )
	{
		final double[] xyz = new double[path.size() * 3];
		for(int i = 0; i < path.size(); i++)
		{
			System.arraycopy( path.get( i ), 0, xyz, i * 3, 3 );
		}
		return new SkeletonData().addBranch( 0, xyz, null, (int[]) null, SkeletonData.NO_PARENT, 0, SkeletonData.TYPE_UNDEFINED );
	}
	
	/** same branches, colors from a hue shift **/
	static SkeletonData recolor( final SkeletonData in, final float hueShift )
	{
		final SkeletonData out = new SkeletonData();
		for(final SkeletonData.Branch br : in.branches())
		{
			final int n = br.size();
			final double[] xyz = new double[n * 3];
			final double[] r = new double[n];
			final int[] argb = new int[n];
			for(int i = 0; i < n; i++)
			{
				xyz[i * 3] = br.x( i );
				xyz[i * 3 + 1] = br.y( i );
				xyz[i * 3 + 2] = br.z( i );
				r[i] = br.radius( i );
				final float[] hsb = Color.RGBtoHSB( (br.argb( i, 0 ) >> 16) & 255, (br.argb( i, 0 ) >> 8) & 255, br.argb( i, 0 ) & 255, null );
				argb[i] = Color.HSBtoRGB( hsb[0] + hueShift, hsb[1], hsb[2] );
			}
			out.addBranch( br.getId(), xyz, r, argb, br.getParentId(), br.getParentNode(), br.getType() );
		}
		return out;
	}
	
	/** soma (one node) with dendrites made by a branching random walk **/
	static SkeletonData randomNeuron( final Random rnd, final double cx, final double cy, final double cz, final boolean bColors )
	{
		final SkeletonData data = new SkeletonData();
		final double somaR = 8.0;
		data.addBranch( 0, new double[] {cx, cy, cz}, new double[] {somaR}, 
				bColors ? new int[] {Color.WHITE.getRGB()} : null, 
				SkeletonData.NO_PARENT, 0, SkeletonData.TYPE_SOMA );
		final int[] nextId = new int[] {1};
		for(int i = 0; i < 6; i++)
		{
			final double[] dir = new double[] {rnd.nextGaussian(), rnd.nextGaussian(), rnd.nextGaussian()};
			normalize( dir );
			final double[] start = new double[] {cx + somaR * dir[0], cy + somaR * dir[1], cz + somaR * dir[2]};
			growBranch( data, rnd, nextId, 0, 0, start, dir, 2.0, 0, 0.0, bColors );
		}
		return data;
	}
	
	static void growBranch( final SkeletonData data, final Random rnd, final int[] nextId, 
			final int parentId, final int parentNode, final double[] start, final double[] dirIn, 
			final double r0, final int depth, final double dist0, final boolean bColors )
	{
		final int id = nextId[0]++;
		final int nNodes = 10 + rnd.nextInt( 20 );
		final double step = 3.0;
		final double[] xyz = new double[nNodes * 3];
		final double[] rad = new double[nNodes];
		final int[] argb = new int[nNodes];
		final double[] dir = dirIn.clone();
		final double[] p = start.clone();
		double dist = dist0;
		for(int i = 0; i < nNodes; i++)
		{
			if(i > 0)
			{
				for(int d = 0; d < 3; d++)
					dir[d] += 0.25 * rnd.nextGaussian();
				normalize( dir );
				for(int d = 0; d < 3; d++)
					p[d] += step * dir[d];
				dist += step;
			}
			System.arraycopy( p, 0, xyz, i * 3, 3 );
			rad[i] = Math.max( 0.3, r0 * ( 1.0 - 0.6 * i / nNodes ) );
			argb[i] = Color.HSBtoRGB( (float) ( dist / 400.0 ), 0.8f, 1.0f );
		}
		data.addBranch( id, xyz, rad, bColors ? argb : null, parentId, parentNode, SkeletonData.TYPE_BASAL_DENDRITE );
		if(depth < 4)
		{
			final int nChildren = 1 + rnd.nextInt( 2 );
			for(int c = 0; c < nChildren; c++)
			{
				final int node = nNodes / 2 + rnd.nextInt( nNodes - nNodes / 2 );
				final double[] cdir = dir.clone();
				for(int d = 0; d < 3; d++)
					cdir[d] += 0.8 * rnd.nextGaussian();
				normalize( cdir );
				final double[] cstart = new double[] {xyz[node * 3], xyz[node * 3 + 1], xyz[node * 3 + 2]};
				growBranch( data, rnd, nextId, id, node, cstart, cdir, rad[node], depth + 1, 
						dist0 + node * step, bColors );
			}
		}
	}
	
	static void normalize( final double[] v )
	{
		final double len = Math.sqrt( v[0] * v[0] + v[1] * v[1] + v[2] * v[2] );
		if(len > 0)
		{
			v[0] /= len;
			v[1] /= len;
			v[2] /= len;
		}
	}
}
