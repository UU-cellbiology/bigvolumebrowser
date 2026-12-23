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

import net.imglib2.FinalRealInterval;
import net.imglib2.RealInterval;
import net.imglib2.realtransform.AffineTransform3D;
import net.imglib2.util.LinAlgHelpers;

import bvvpg.source.converters.GammaConverterSetup;
import bvvpg.vistools.BvvStackSource;

/**
 * The part of a volume hidden by BVB's clipping, so that picking never lands on what is not shown.
 * <p>
 * A source has a clip box and a clip transform. A world point is tested in the box's own space 
 * (the inverse of the clip transform applied to it), as bvv-playground's shader does. Two modes:
 * <ul>
 * <li>{@link #SHOW_INSIDE} (clip state 1): only what is inside the box is shown;</li>
 * <li>{@link #SHOW_OUTSIDE} (clip state 2): only what is outside the box is shown.</li>
 * </ul>
 * Along a ray, the visible parts come from intersecting the ray with the box ({@link InVoxels#visibleParts}); 
 * single voxels are tested with {@link InVoxels#hides}.
 */
public class ClipRegion
{
	public static final int NONE = 0, SHOW_INSIDE = 1, SHOW_OUTSIDE = 2;
	
	/** no clipping: nothing is hidden **/
	public static final ClipRegion NO_CLIPPING = new ClipRegion( NONE, null, new AffineTransform3D() );
	
	/** {@link #NONE}, {@link #SHOW_INSIDE} or {@link #SHOW_OUTSIDE} **/
	public final int mode;
	
	/** the clip box, in its own space **/
	public final RealInterval box;
	
	/** world to the box's space **/
	private final AffineTransform3D worldToBox;
	
	/**
	 * @param mode {@link #NONE}, {@link #SHOW_INSIDE} or {@link #SHOW_OUTSIDE}
	 * @param box the clip box, in its own space
	 * @param clipTransform box space to world (as stored in the converter setup)
	 */
	public ClipRegion(final int mode, final RealInterval box, final AffineTransform3D clipTransform)
	{
		this.mode = box == null ? NONE : mode;
		this.box = box == null ? null : new FinalRealInterval( box );
		this.worldToBox = clipTransform.inverse();
	}
	
	/** the current clipping of a source in BVB **/
	public static ClipRegion of(final BvvStackSource< ? > bvvSource)
	{
		final GammaConverterSetup gc = ( GammaConverterSetup ) bvvSource.getConverterSetups().get( 0 );
		final AffineTransform3D clipTransform = new AffineTransform3D();
		gc.getClipTransform( clipTransform );
		return new ClipRegion( gc.getClipState(), gc.getClipInterval(), clipTransform );
	}
	
	public boolean isActive()
	{
		return mode != NONE;
	}
	
	/** whether a world point is hidden **/
	public boolean hidesWorld(final double [] world)
	{
		if(!isActive())
			return false;
		final double [] p = new double[3];
		worldToBox.apply( world, p );
		return hidesBoxPoint( p );
	}
	
	/** the same test for the voxel coordinates of one image, cheaper when testing many voxels **/
	public InVoxels inVoxels(final AffineTransform3D voxelToWorld)
	{
		return new InVoxels( voxelToWorld );
	}
	
	/** clipping test in the voxel coordinates of an image **/
	public class InVoxels
	{
		private final AffineTransform3D voxelToBox;
		
		private final double [] p = new double[3];
		
		InVoxels(final AffineTransform3D voxelToWorld)
		{
			voxelToBox = worldToBox.copy().concatenate( voxelToWorld );
		}
		
		/**
		 * The visible parts of a stretch of the ray a + t * dir (voxel coordinates): 
		 * with {@link #SHOW_INSIDE} its overlap with the clip box (at most one stretch), 
		 * with {@link #SHOW_OUTSIDE} the stretch minus the clip box (up to two), without clipping the stretch itself.
		 */
		public List< RaySegment > visibleParts(final double [] a, final double [] dir, final RaySegment stretch)
		{
			final List< RaySegment > parts = new ArrayList<>();
			if(!isActive())
			{
				parts.add( stretch );
				return parts;
			}
			// the same ray in the box's space: positions along it (t) do not change
			final double [] aBox = new double[3], bBox = new double[3], dirBox = new double[3], b = new double[3];
			LinAlgHelpers.add( a, dir, b );
			voxelToBox.apply( a, aBox );
			voxelToBox.apply( b, bBox );
			LinAlgHelpers.subtract( bBox, aBox, dirBox );
			final RaySegment inBox = RaySegment.throughBox( aBox, dirBox, box.minAsDoubleArray(), box.maxAsDoubleArray() );
			if(mode == SHOW_INSIDE)
			{
				final RaySegment visible = stretch.intersect( inBox );
				if(visible != null)
					parts.add( visible );
				return parts;
			}
			return stretch.subtract( inBox );
		}
		
		/** whether a point in voxel coordinates (not necessarily integer) is hidden; not thread-safe **/
		public boolean hides(final double [] voxel)
		{
			if(!isActive())
				return false;
			voxelToBox.apply( voxel, p );
			return hidesBoxPoint( p );
		}
	}
	
	private boolean hidesBoxPoint(final double [] p)
	{
		return mode == SHOW_INSIDE ? !insideBox( p ) : insideBox( p );
	}
	
	/** inside means min <= p < max on every axis, as in the shader **/
	private boolean insideBox(final double [] p)
	{
		for(int d = 0; d < 3; d++)
			if(p[d] < box.realMin( d ) || p[d] >= box.realMax( d ))
				return false;
		return true;
	}
}
