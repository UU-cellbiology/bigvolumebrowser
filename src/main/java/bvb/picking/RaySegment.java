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

import java.util.ArrayList;
import java.util.List;

/**
 * A stretch [t0, t1] of a ray p(t) = a + t * dir. An affine transform keeps a ray straight and keeps
 * positions along it, so a stretch found in one space (voxels, clip box) holds in any other.
 */
public class RaySegment
{
	public final double t0, t1;
	
	public RaySegment(final double t0, final double t1)
	{
		this.t0 = t0;
		this.t1 = t1;
	}
	
	/** the stretch of the ray a + t * dir inside the box [min, max] (slab method); null if the ray misses it **/
	public static RaySegment throughBox(final double [] a, final double [] dir, final double [] min, final double [] max)
	{
		double t0 = Double.NEGATIVE_INFINITY, t1 = Double.POSITIVE_INFINITY;
		for(int d = 0; d < 3; d++)
		{
			if(Math.abs( dir[d] ) < 1e-12)
			{
				// parallel to these faces: in or out everywhere
				if(a[d] < min[d] || a[d] > max[d])
					return null;
				continue;
			}
			final double ta = ( min[d] - a[d] ) / dir[d], tb = ( max[d] - a[d] ) / dir[d];
			t0 = Math.max( t0, Math.min( ta, tb ) );
			t1 = Math.min( t1, Math.max( ta, tb ) );
		}
		return t0 > t1 ? null : new RaySegment( t0, t1 );
	}
	
	/** the overlap with another stretch, or null **/
	public RaySegment intersect(final RaySegment other)
	{
		if(other == null)
			return null;
		final double s0 = Math.max( t0, other.t0 ), s1 = Math.min( t1, other.t1 );
		return s0 > s1 ? null : new RaySegment( s0, s1 );
	}
	
	/** this stretch without another one: none, one or two stretches **/
	public List< RaySegment > subtract(final RaySegment other)
	{
		final List< RaySegment > out = new ArrayList<>();
		if(other == null || other.t1 < t0 || other.t0 > t1)
		{
			out.add( this );
			return out;
		}
		if(other.t0 > t0)
			out.add( new RaySegment( t0, other.t0 ) );
		if(other.t1 < t1)
			out.add( new RaySegment( other.t1, t1 ) );
		return out;
	}
	
	@Override
	public String toString()
	{
		return "[" + t0 + ", " + t1 + "]";
	}
}
