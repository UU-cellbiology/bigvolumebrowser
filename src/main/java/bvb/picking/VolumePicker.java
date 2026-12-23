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

import java.awt.Point;
import java.util.ArrayList;
import java.util.List;

import net.imglib2.RandomAccessibleInterval;
import net.imglib2.realtransform.AffineTransform3D;
import net.imglib2.type.numeric.RealType;
import net.imglib2.util.LinAlgHelpers;

import bdv.viewer.Source;
import bdv.viewer.SourceAndConverter;
import bvb.core.BigVolumeBrowser;
import bvb.gui.CanvasSelection;
import bvvpg.vistools.BvvStackSource;

/**
 * Finds the point of a volume that a click on the viewer lands on, the way the volume is rendered
 * (maximum intensity, volumetric or surface, see {@link RenderSettings}), skipping what clipping hides 
 * ({@link ClipRegion}).
 * <p>
 * A pick goes in four steps:
 * <ol>
 * <li><b>rays</b>: to make clicks forgiving, rays are cast through a square of (2 &times; {@link #getHalfWindow()} + 1)&sup2; 
 * pixels around the click;</li>
 * <li><b>cast</b>: each ray is walked through the volume in its own voxel space ({@link RayCaster});</li>
 * <li><b>choose</b>: for maximum intensity and volumetric the brightest of the rays' hits, for surface the closest one;</li>
 * <li><b>refine</b>: volumetric and surface picks move to the brightest voxel within {@link #getRefineRadius()} 
 * ({@link LocalMaximum}), so a click snaps onto the centre of a bright structure.</li>
 * </ol>
 * Each source is searched in its own voxel space (calibration, mipmap transform, BVB's Transform card),
 * so volumes with different voxel sizes and positions can be picked in one viewer. For big data the rays
 * can walk a coarser resolution level ({@link #setLevel(int)}); the pick is then refined at full resolution.
 * <p>
 * Adapted from BigTrace (findPointLocationFromClick), by the same author.
 * Picking reads pixels and waits for them to load: call it from a background thread, not the Swing thread.
 */
public class VolumePicker
{
	/** {@link #setLevel(int)}: per source, the finest level no bigger than {@link #FAST_MAX_SIZE} voxels along any axis **/
	public static final int LEVEL_FAST = -1;
	
	/** largest size, voxels, of the level searched with {@link #LEVEL_FAST} **/
	public static final long FAST_MAX_SIZE = 512;
	
	private int halfWindow = 5;
	
	private int level = 0;
	
	private int refineRadius = 3;
	
	private boolean selectedOnly = false;
	
	/** half size of the square of rays around the click, in screen pixels (0: a single ray). Default 5, as in BigTrace. **/
	public int getHalfWindow() { return halfWindow; }
	
	public VolumePicker setHalfWindow(final int halfWindow) { this.halfWindow = Math.max( 0, halfWindow ); return this; }

	/** resolution level the rays walk: 0 (default) is full resolution, {@link #LEVEL_FAST} a level chosen per source 
	 * for speed; a source without the level uses its coarsest one. The pick is always refined and reported at full resolution. **/
	public int getLevel() { return level; }
	
	public VolumePicker setLevel(final int level) { this.level = Math.max( LEVEL_FAST, level ); return this; }
	
	/** whether {@link #pick(BigVolumeBrowser, Point)} lands only on the volumes selected in BVB 
	 * (when none of them is selected and visible, on all visible volumes) **/
	public boolean isSelectedOnly() { return selectedOnly; }
	
	public VolumePicker setSelectedOnly(final boolean selectedOnly) { this.selectedOnly = selectedOnly; return this; }

	/** radius, in voxels, within which volumetric and surface picks move to the brightest voxel
	 * (default 3, as in BigTrace; 0 keeps the point where the ray stopped) **/
	public int getRefineRadius() { return refineRadius; }
	
	public VolumePicker setRefineRadius(final int refineRadius) { this.refineRadius = Math.max( 0, refineRadius ); return this; }
	
	// ---- picking in the viewer ----
	
	/**
	 * Picks one source at a point of the viewer canvas (pixels, as in a mouse event on the canvas),
	 * at the current timepoint, as it is rendered now. 
	 * @return null if the click misses the source, finds nothing visible in it, or the source has no data at this timepoint
	 */
	public VolumePick pick(final BigVolumeBrowser bvb, final Point canvasPoint, final BvvStackSource< ? > bvvSource)
	{
		return pickSource( bvb, rays( bvb, canvasPoint ), bvvSource, bvb.bvvViewer.state().getCurrentTimepoint() );
	}
	
	/**
	 * Picks the volumes visible at the current timepoint (only the selected ones with {@link #setSelectedOnly(boolean)}) 
	 * and returns the hit closest to the viewer. Sources without a single value per pixel (ARGB) are skipped.
	 * @return null if nothing is hit
	 */
	public VolumePick pick(final BigVolumeBrowser bvb, final Point canvasPoint)
	{
		final List< double[][] > rays = rays( bvb, canvasPoint );
		final int t = bvb.bvvViewer.state().getCurrentTimepoint();
		VolumePick closest = null;
		for(final BvvStackSource< ? > src : candidates( bvb ))
		{
			final VolumePick p = pickSource( bvb, rays, src, t );
			if(p != null && (closest == null || p.depth < closest.depth))
				closest = p;
		}
		return closest;
	}
	
	/** the visible volumes a click can land on: the selected ones with {@link #isSelectedOnly()} (if any), otherwise all **/
	private List< BvvStackSource< ? > > candidates(final BigVolumeBrowser bvb)
	{
		final List< BvvStackSource< ? > > visible = new ArrayList<>(), selected = new ArrayList<>();
		final List< SourceAndConverter< ? > > selection = selectedOnly && bvb.selectedObjects != null 
				? bvb.selectedObjects.getSelectedSources() : new ArrayList<>();
		for(final BvvStackSource< ? > src : bvb.getAllSources())
		{
			final SourceAndConverter< ? > sac = src.getSources().get( 0 );
			if(!bvb.bvvViewer.state().isSourceVisible( sac ))
				continue;
			visible.add( src );
			if(selection.contains( sac ))
				selected.add( src );
		}
		return selected.isEmpty() ? visible : selected;
	}
	
	/** the click rays around a canvas point, each {near end, far end} in world coordinates, the one through the point first;
	 * null if the point is null **/
	public List< double[][] > rays(final BigVolumeBrowser bvb, final Point canvasPoint)
	{
		if(canvasPoint == null)
			return null;
		final List< double[][] > rays = new ArrayList<>();
		rays.add( CanvasSelection.findClickRayEnds( bvb, canvasPoint, false ) );
		for(int dx = -halfWindow; dx <= halfWindow; dx++)
			for(int dy = -halfWindow; dy <= halfWindow; dy++)
				if(dx != 0 || dy != 0)
					rays.add( CanvasSelection.findClickRayEnds( bvb, new Point( canvasPoint.x + dx, canvasPoint.y + dy ), false ) );
		return rays;
	}

	@SuppressWarnings( { "rawtypes", "unchecked" } )
	private VolumePick pickSource(final BigVolumeBrowser bvb, final List< double[][] > rays, final BvvStackSource< ? > bvvSource, final int timePoint)
	{
		final Source< ? > src = bvb.getSpimSource( bvvSource );
		if(rays == null || !src.isPresent( timePoint ) || !( src.getType() instanceof RealType ))
			return null;
		final int searchLevel = level == LEVEL_FAST ? fastLevel( src, timePoint ) : Math.min( level, src.getNumMipmapLevels() - 1 );
		final VolumePick p = pick( rays, 
				( RandomAccessibleInterval ) src.getSource( timePoint, searchLevel ), bvb.getSourceTransform( bvvSource, timePoint, searchLevel ),
				( RandomAccessibleInterval ) src.getSource( timePoint, 0 ), bvb.getSourceTransform( bvvSource, timePoint, 0 ), 
				RenderSettings.of( bvvSource ), ClipRegion.of( bvvSource ) );
		if(p != null)
		{
			p.source = bvvSource;
			p.timePoint = timePoint;
		}
		return p;
	}
	
	/** the finest level of a source no bigger than {@link #FAST_MAX_SIZE} along any axis (else the coarsest) **/
	static int fastLevel(final Source< ? > src, final int timePoint)
	{
		final int n = src.getNumMipmapLevels();
		for(int l = 0; l < n; l++)
		{
			final RandomAccessibleInterval< ? > img = src.getSource( timePoint, l );
			long max = 0;
			for(int d = 0; d < img.numDimensions(); d++)
				max = Math.max( max, img.dimension( d ) );
			if(max <= FAST_MAX_SIZE)
				return l;
		}
		return n - 1;
	}
	
	// ---- picking an image, without a viewer ----
	
	/**
	 * Picks an image along rays.
	 * @param rays each {near end, far end} in world coordinates, the central one first (its direction gives the depth)
	 * @param search the image the rays walk (any resolution level)
	 * @param searchToWorld its voxel to world transform
	 * @param full the full resolution image, where the pick is refined and reported (can be the same as search)
	 * @param fullToWorld its voxel to world transform
	 * @return null if nothing is hit
	 */
	public < T extends RealType< T >, S extends RealType< S > > VolumePick pick(final List< double[][] > rays, 
			final RandomAccessibleInterval< T > search, final AffineTransform3D searchToWorld,
			final RandomAccessibleInterval< S > full, final AffineTransform3D fullToWorld, 
			final RenderSettings render, final ClipRegion clip)
	{
		final RayCaster.RayHit hit = castAndChoose( rays, new RayCaster<>( search, searchToWorld, render, clip ), render );
		if(hit == null)
			return null;
		
		final long [] voxel = toFullResolution( hit.voxel, searchToWorld, full, fullToWorld );
		final int radius = refineRadius( render, search != full ? searchVoxelInFullVoxels( searchToWorld, fullToWorld ) : 0 );
		final double value = LocalMaximum.moveToBrightest( full, voxel, radius, clip.inVoxels( fullToWorld ) );
		
		final VolumePick p = new VolumePick();
		System.arraycopy( voxel, 0, p.voxel, 0, 3 );
		p.value = value;
		p.renderType = render.type;
		fullToWorld.apply( new double[] { voxel[0], voxel[1], voxel[2] }, p.world );
		p.depth = depthAlong( rays.get( 0 ), p.world );
		return p;
	}
	
	/** casts all rays, keeps the brightest hit (the closest one for a surface) **/
	private static RayCaster.RayHit castAndChoose(final List< double[][] > rays, final RayCaster< ? > caster, final RenderSettings render)
	{
		RayCaster.RayHit best = null;
		for(final double[][] ray : rays)
		{
			final RayCaster.RayHit h = caster.cast( ray );
			if(h != null && (best == null || isBetter( h, best, render )))
				best = h;
		}
		return best;
	}
	
	private static boolean isBetter(final RayCaster.RayHit h, final RayCaster.RayHit best, final RenderSettings render)
	{
		if(render.type == RenderSettings.SURFACE)
			return h.t < best.t;
		return h.value > best.value || (h.value == best.value && h.t < best.t);
	}
	
	/** a voxel of the searched level, as the nearest voxel of the full resolution image **/
	private static long [] toFullResolution(final long [] searchVoxel, final AffineTransform3D searchToWorld, 
			final RandomAccessibleInterval< ? > full, final AffineTransform3D fullToWorld)
	{
		final double [] p = new double[] { searchVoxel[0], searchVoxel[1], searchVoxel[2] };
		searchToWorld.apply( p, p );
		fullToWorld.inverse().apply( p, p );
		final long [] voxel = new long[3];
		for(int d = 0; d < 3; d++)
			voxel[d] = Math.min( Math.max( Math.round( p[d] ), full.min( d ) ), full.max( d ) );
		return voxel;
	}
	
	/** refine radius: the setting for volumetric and surface, none for maximum intensity (already the brightest),
	 *  but at least one searched voxel when the search ran on a coarser level **/
	private int refineRadius(final RenderSettings render, final double searchVoxelSize)
	{
		final int radius = render.type == RenderSettings.MAX_INTENSITY ? 0 : refineRadius;
		return Math.max( radius, ( int ) Math.ceil( searchVoxelSize ) );
	}
	
	/** the largest side of a voxel of the searched level, in full resolution voxels **/
	private static double searchVoxelInFullVoxels(final AffineTransform3D searchToWorld, final AffineTransform3D fullToWorld)
	{
		final AffineTransform3D searchToFull = fullToWorld.inverse().copy().concatenate( searchToWorld );
		double size = 0;
		for(int d = 0; d < 3; d++)
		{
			final double [] column = new double[] { searchToFull.get( 0, d ), searchToFull.get( 1, d ), searchToFull.get( 2, d ) };
			size = Math.max( size, LinAlgHelpers.length( column ) );
		}
		return size;
	}
	
	/** distance from the near end of a ray to a point, measured along the ray **/
	private static double depthAlong(final double [][] ray, final double [] world)
	{
		final double [] dir = new double[3], rel = new double[3];
		LinAlgHelpers.subtract( ray[1], ray[0], dir );
		LinAlgHelpers.normalize( dir );
		LinAlgHelpers.subtract( world, ray[0], rel );
		return LinAlgHelpers.dot( rel, dir );
	}
}
