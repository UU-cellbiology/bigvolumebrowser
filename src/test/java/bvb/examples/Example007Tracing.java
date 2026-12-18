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
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import ij.ImageJ;

import bvb.core.BigVolumeBrowser;
import bvb.shapes.SkeletonData;
import bvb.shapes.SkeletonShape;

/**
 * Hosted-mode demo of an interactive tracing session, without SNT:
 * a forest of about 100 neurons (one skeleton, thousands of branches) is recolored
 * twice a second without rebuilding its mesh ({@link BigVolumeBrowser#recolorSkeleton}),
 * while a transient path (drawn on top, not listed, not saved) grows 30 times a second 
 * ({@link BigVolumeBrowser#addTransientSkeleton}).
 * Timings are printed to the console.
 */
public class Example007Tracing
{
	public static void main( final String[] args )
	{
		new ImageJ();
		
		final BigVolumeBrowser bvb = new BigVolumeBrowser();
		bvb.startBVB( "Tracing" );
		
		final Thread worker = new Thread( () -> runDemo( bvb ), "tracing-host" );
		bvb.addBVBListener( new BigVolumeBrowser.Listener()
		{
			@Override
			public void bvbRestarted() {}
			
			@Override
			public void bvbClosed()
			{
				worker.interrupt();
			}
		});
		worker.start();
	}
	
	static void runDemo( final BigVolumeBrowser bvb )
	{
		//forest: 10 x 10 neurons in one skeleton
		final Random rnd = new Random( 1 );
		final SkeletonData forest = new SkeletonData();
		int nextId = 0;
		for(int i = 0; i < 10; i++)
		{
			for(int j = 0; j < 10; j++)
			{
				final SkeletonData neuron = Example005Skeleton.randomNeuron( rnd, i * 150, j * 150, 0, false );
				final int offset = nextId;
				for(final SkeletonData.Branch br : neuron.branches())
				{
					final double[] xyz = new double[br.size() * 3];
					final double[] r = new double[br.size()];
					for(int n = 0; n < br.size(); n++)
					{
						xyz[n * 3] = br.x( n );
						xyz[n * 3 + 1] = br.y( n );
						xyz[n * 3 + 2] = br.z( n );
						r[n] = br.radius( n );
					}
					final int parent = br.getParentId() == SkeletonData.NO_PARENT ? SkeletonData.NO_PARENT : br.getParentId() + offset;
					forest.addBranch( br.getId() + offset, xyz, r, 0xFFB0B0B0, parent, br.getParentNode(), br.getType() );
					nextId = Math.max( nextId, br.getId() + offset + 1 );
				}
			}
		}
		final long tb = System.nanoTime();
		final SkeletonShape forestShape = bvb.addSkeleton( "forest", forest, true );
		System.out.printf( "Forest: %d branches, %d nodes, built in %.0f ms%n", 
				forest.numBranches(), forest.numNodes(), ( System.nanoTime() - tb ) / 1e6 );
		
		//path being traced: transient, grows through the forest
		final ArrayList<double[]> path = new ArrayList<>();
		path.add( new double[] {-100, 700, 0} );
		final SkeletonShape tracing = bvb.addTransientSkeleton( Example005Skeleton.pathData( path ) );
		tracing.setColor( Color.YELLOW );
		
		final double[] dir = new double[] {1, 0, 0};
		long tTrace = 0, tRecolor = 0;
		int nTrace = 0, nRecolor = 0;
		final Map<Integer, int[]> colors = new HashMap<>();
		try
		{
			for(int frame = 0; frame < 600; frame++)
			{
				Thread.sleep( 33 );
				final double[] last = path.get( path.size() - 1 );
				for(int d = 0; d < 2; d++)
					dir[d] += 0.15 * rnd.nextGaussian();
				dir[2] = 0;
				Example005Skeleton.normalize( dir );
				path.add( new double[] {last[0] + 3 * dir[0], last[1] + 3 * dir[1], last[2] + 0.5 * rnd.nextGaussian()} );
				long t0 = System.nanoTime();
				bvb.replaceSkeleton( tracing, Example005Skeleton.pathData( path ) );
				tTrace += System.nanoTime() - t0;
				nTrace++;
				
				//recolor all branches by distance from the tracing tip ("a metric"), twice a second
				if(frame % 15 == 14)
				{
					colors.clear();
					for(final SkeletonData.Branch br : forest.branches())
					{
						final double dx = br.x( 0 ) - last[0];
						final double dy = br.y( 0 ) - last[1];
						final float hue = (float) Math.min( 0.7, Math.sqrt( dx * dx + dy * dy ) / 1500.0 );
						colors.put( br.getId(), new int[] {Color.HSBtoRGB( hue, 0.9f, 1.0f )} );
					}
					t0 = System.nanoTime();
					bvb.recolorSkeleton( forestShape, colors );
					tRecolor += System.nanoTime() - t0;
					nRecolor++;
				}
				if(frame % 150 == 149)
				{
					System.out.printf( "tracing path (%d nodes): replace %.2f ms on average; recolor of %d branches: %.1f ms on average%n", 
							path.size(), tTrace / 1e6 / nTrace, forest.numBranches(), tRecolor / 1e6 / Math.max( 1, nRecolor ) );
				}
			}
			//done tracing
			bvb.removeSkeleton( tracing );
		}
		catch ( InterruptedException e )
		{
			//BVB was closed
		}
	}
}
