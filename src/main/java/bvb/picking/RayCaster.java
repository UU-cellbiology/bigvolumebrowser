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

import java.util.List;

import net.imglib2.RandomAccess;
import net.imglib2.RandomAccessibleInterval;
import net.imglib2.realtransform.AffineTransform3D;
import net.imglib2.type.numeric.RealType;
import net.imglib2.util.LinAlgHelpers;

/**
 * Casts a click ray through one image, in the image's voxel space, and finds where it lands
 * for the image's render type:
 * <ul>
 * <li>maximum intensity: the brightest voxel along the ray;</li>
 * <li>volumetric: where the opacity accumulated along the ray reaches {@link #OPAQUE}, the surface one sees;
 *  if it never does, the voxel adding the most opacity; nothing if the ray stays nearly transparent;</li>
 * <li>surface: the first voxel at or above the threshold.</li>
 * </ul>
 * Only the parts of the ray visible after clipping are walked ({@link ClipRegion}); at the ends of those parts,
 * voxels whose centre is clipped are skipped too. Not thread-safe: one caster per thread.
 */
class RayCaster< T extends RealType< T > >
{
	/** step along the ray, in voxels **/
	static final double STEP = 0.5;
	
	/** accumulated opacity at which a volumetric ray stops (as in BigTrace) **/
	static final double OPAQUE = 0.99;
	
	/** below this accumulated opacity a volumetric ray has hit nothing visible **/
	static final double TRANSPARENT = 0.01;
	
	/** where a ray landed **/
	static class RayHit
	{
		final long [] voxel;
		final double value;
		/** position along the ray: 0 at its near end, 1 at its far end **/
		final double t;
		
		RayHit(final long [] voxel, final double value, final double t)
		{
			this.voxel = voxel.clone();
			this.value = value;
			this.t = t;
		}
	}
	
	private final RandomAccessibleInterval< T > img;
	
	private final RandomAccess< T > ra;
	
	private final AffineTransform3D worldToVoxel;
	
	private final RenderSettings render;
	
	private final ClipRegion.InVoxels clip;
	
	RayCaster(final RandomAccessibleInterval< T > img, final AffineTransform3D voxelToWorld, final RenderSettings render, final ClipRegion clip)
	{
		this.img = img;
		this.ra = img.randomAccess();
		this.worldToVoxel = voxelToWorld.inverse();
		this.render = render;
		this.clip = clip.inVoxels( voxelToWorld );
	}
	
	/** @param worldRay {near end, far end} in world coordinates; @return null if the ray misses or finds nothing visible **/
	RayHit cast(final double [][] worldRay)
	{
		final Samples samples = samplesAlong( worldRay );
		if(samples == null)
			return null;
		switch(render.type)
		{
		case RenderSettings.MAX_INTENSITY:
			return brightest( samples );
		case RenderSettings.SURFACE:
			return firstOpaque( samples );
		default:
			return volumetric( samples );
		}
	}
	
	/**
	 * The places along a ray where a click could land, for a pick near a given depth:
	 * for maximum intensity every local maximum, for surface every entry into an opaque part,
	 * for volumetric the one hit of {@link #cast}. 
	 * @param worldRay {near end, far end} in world coordinates
	 * @param out the candidates are added to it, near end first
	 * @return the lowest value sampled along the ray, NaN if the ray finds nothing to sample
	 */
	double candidates(final double [][] worldRay, final List< RayHit > out)
	{
		if(render.type == RenderSettings.VOLUMETRIC)
		{
			final RayHit h = cast( worldRay );
			if(h != null)
				out.add( h );
			return h == null ? Double.NaN : h.value;
		}
		final Samples s = samplesAlong( worldRay );
		if(s == null)
			return Double.NaN;
		return render.type == RenderSettings.SURFACE ? opaqueEntries( s, out ) : localMaxima( s, out );
	}
	
	/** local maxima of the samples (the first sample of a plateau); returns the lowest sample **/
	private double localMaxima(final Samples s, final List< RayHit > out)
	{
		RayHit top = null;
		double last = Double.NaN, lowest = Double.POSITIVE_INFINITY;
		boolean falling = false;
		while(s.next())
		{
			final double v = s.value;
			lowest = Math.min( lowest, v );
			if(falling)
			{
				if(v > last)
				{
					falling = false;
					top = s.hit();
				}
			}
			else if(top == null || v > top.value)
			{
				top = s.hit();
			}
			else if(v < top.value)
			{
				out.add( top );
				top = null;
				falling = true;
			}
			last = v;
		}
		if(top != null)
			out.add( top );
		return Double.isInfinite( lowest ) ? Double.NaN : lowest;
	}
	
	/** the first sample of each opaque run; returns the lowest sample **/
	private double opaqueEntries(final Samples s, final List< RayHit > out)
	{
		boolean inside = false;
		double lowest = Double.POSITIVE_INFINITY;
		while(s.next())
		{
			lowest = Math.min( lowest, s.value );
			final boolean opaque = render.opacity( s.value ) > 0;
			if(opaque && !inside)
				out.add( s.hit() );
			inside = opaque;
		}
		return Double.isInfinite( lowest ) ? Double.NaN : lowest;
	}
	
	private RayHit brightest(final Samples s)
	{
		RayHit hit = null;
		while(s.next())
			if(hit == null || s.value > hit.value)
				hit = s.hit();
		return hit;
	}
	
	private RayHit firstOpaque(final Samples s)
	{
		while(s.next())
			if(render.opacity( s.value ) > 0)
				return s.hit();
		return null;
	}
	
	/** front-to-back compositing of opacity, as the shader does **/
	private RayHit volumetric(final Samples s)
	{
		RayHit strongest = null;
		double alpha = 0, maxContribution = 0;
		while(s.next())
		{
			final double contribution = ( 1 - alpha ) * render.opacity( s.value );
			alpha += contribution;
			if(alpha > OPAQUE)
				return s.hit();
			if(contribution > maxContribution)
			{
				maxContribution = contribution;
				strongest = s.hit();
			}
		}
		return alpha < TRANSPARENT ? null : strongest;
	}
	
	/** the visible samples of a ray inside the image, from the near end on; null if there are none **/
	private Samples samplesAlong(final double [][] worldRay)
	{
		final double [] a = new double[3], b = new double[3], dir = new double[3];
		worldToVoxel.apply( worldRay[0], a );
		worldToVoxel.apply( worldRay[1], b );
		LinAlgHelpers.subtract( b, a, dir );
		final double length = LinAlgHelpers.length( dir );
		if(length == 0)
			return null;
		// the ray between its near and far ends (t 0 to 1), inside the image (voxels are +-0.5 around integer positions)
		final double [] min = new double[3], max = new double[3];
		for(int d = 0; d < 3; d++)
		{
			min[d] = img.min( d ) - 0.5;
			max[d] = img.max( d ) + 0.5;
		}
		final RaySegment inImage = new RaySegment( 0, 1 ).intersect( RaySegment.throughBox( a, dir, min, max ) );
		if(inImage == null)
			return null;
		final List< RaySegment > visible = clip.visibleParts( a, dir, inImage );
		if(visible.isEmpty())
			return null;
		return new Samples( a, dir, visible, STEP / length );
	}
	
	/** walks in steps along the visible parts of a ray, giving the nearest voxel and its value **/
	private class Samples
	{
		final double [] a, dir, p = new double[3];
		final List< RaySegment > parts;
		final double dt;
		final long [] voxel = new long[3];
		final double [] centreD = new double[3];
		int part = 0;
		double t, value;
		boolean started = false;
		
		Samples(final double [] a, final double [] dir, final List< RaySegment > parts, final double dt)
		{
			this.a = a;
			this.dir = dir;
			this.parts = parts;
			this.dt = dt;
			this.t = parts.get( 0 ).t0;
		}
		
		/** moves to the next sample; false at the end of the ray **/
		boolean next()
		{
			if(started)
				t += dt;
			started = true;
			// past the end of this part: on to the next one
			while(t > parts.get( part ).t1)
			{
				part++;
				if(part == parts.size())
					return false;
				t = parts.get( part ).t0;
			}
			for(int d = 0; d < 3; d++)
			{
				p[d] = a[d] + t * dir[d];
				voxel[d] = Math.min( Math.max( Math.round( p[d] ), img.min( d ) ), img.max( d ) );
			}
			// near the end of a visible part, the nearest voxel can lie across the clip box face
			if(nearPartEnd() && clip.hides( centre() ))
				return next();
			ra.setPosition( voxel );
			value = ra.get().getRealDouble();
			return true;
		}
		
		/** within one voxel of either end of the current part **/
		private boolean nearPartEnd()
		{
			final RaySegment s = parts.get( part );
			return t - s.t0 < 2 * dt || s.t1 - t < 2 * dt;
		}
		
		private double [] centre()
		{
			for(int d = 0; d < 3; d++)
				centreD[d] = voxel[d];
			return centreD;
		}
		
		RayHit hit()
		{
			return new RayHit( voxel, value, t );
		}
	}
}
