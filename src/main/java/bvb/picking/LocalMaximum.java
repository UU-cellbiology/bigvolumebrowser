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

import net.imglib2.RandomAccess;
import net.imglib2.RandomAccessibleInterval;
import net.imglib2.type.numeric.RealType;

/** Moves a picked voxel to the brightest visible voxel near it (for tracing: onto the centre of a neurite). **/
class LocalMaximum
{
	/**
	 * Moves pos to the brightest voxel within a sphere of radius (voxels) around it, inside the image and not 
	 * hidden by clipping; of equally bright voxels the one closest to pos. 
	 * @return the value at the new pos
	 */
	static < T extends RealType< T > > double moveToBrightest(final RandomAccessibleInterval< T > img, final long [] pos, final int radius, 
			final ClipRegion.InVoxels clip)
	{
		final RandomAccess< T > ra = img.randomAccess();
		ra.setPosition( pos );
		double best = ra.get().getRealDouble();
		final long [] centre = pos.clone(), q = new long[3];
		final double [] qd = new double[3];
		long bestDist = 0;
		for(long z = -radius; z <= radius; z++)
			for(long y = -radius; y <= radius; y++)
				for(long x = -radius; x <= radius; x++)
				{
					final long dist = x * x + y * y + z * z;
					if(dist > ( long ) radius * radius)
						continue;
					q[0] = centre[0] + x; 
					q[1] = centre[1] + y; 
					q[2] = centre[2] + z;
					if(!inside( img, q ))
						continue;
					for(int d = 0; d < 3; d++)
						qd[d] = q[d];
					if(clip.hides( qd ))
						continue;
					ra.setPosition( q );
					final double v = ra.get().getRealDouble();
					if(v > best || (v == best && dist < bestDist))
					{
						best = v;
						bestDist = dist;
						System.arraycopy( q, 0, pos, 0, 3 );
					}
				}
		return best;
	}
	
	private static boolean inside(final RandomAccessibleInterval< ? > img, final long [] q)
	{
		for(int d = 0; d < 3; d++)
			if(q[d] < img.min( d ) || q[d] > img.max( d ))
				return false;
		return true;
	}
}
