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

import java.awt.Color;
import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import com.jogamp.opengl.GL3;

import net.imglib2.FinalRealInterval;
import net.imglib2.mesh.Mesh;
import net.imglib2.realtransform.AffineTransform3D;

import org.joml.Matrix4fc;

import bvb.scene.VisMesh;
import bvb.scene.AbstractClipTransformVis;
import bvb.scene.VisSkeletonLines;
import bvb.scene.VisSpots;
import bvb.shapes.SkeletonMeshBuilder.Colors;
import bvb.shapes.SkeletonMeshBuilder.Geometry;
import bvb.shapes.SkeletonMeshBuilder.Nodes;
import bvb.shapes.SkeletonMeshBuilder.Params;

/**
 * Skeleton (for example, a traced neuron) drawn as tubes along its branches, 
 * see {@link SkeletonData}. It is a mesh shape, so it supports the same
 * surface render modes, clipping, transforms and transparency as meshes.
 * <p>
 * Threads: {@link #setSkeletonData} and the setters that change geometry 
 * build the mesh on the calling thread (it takes time for large skeletons,
 * so call them from a background thread) and can be called from any thread.
 * The new mesh goes to the GPU at the next repaint, from the rendering thread.
 */
public class SkeletonShape extends MeshShape
{
	/** render modes: tubes (mesh with per-node radius) or centre lines (fixed width in pixels) **/
	public static final int RENDER_TUBES = 0, RENDER_LINES = 1;
	
	private SkeletonData data;
	
	/** renders centre lines (lines mode), the mesh renderer does tubes **/
	private final VisSkeletonLines linesRender = new VisSkeletonLines();
	
	/** renders node spheres, if shown **/
	private final VisSpots nodesRender = new VisSpots( 1.0f, Color.WHITE, VisSpots.SHAPE_ROUND, VisSpots.RENDER_FILLED );
	
	/** no nodes (hidden), as a pending value **/
	private static final Nodes NO_NODES = new Nodes( new float[0], new float[0], null );
	
	/** nodes built, not uploaded to GPU yet **/
	private final AtomicReference<Nodes> pendingNodes = new AtomicReference<>();
	
	/** nodes are on the GPU side (rendering thread only) **/
	private boolean bNodesApplied = false;
	
	private final Params params = new Params();
	
	/** mesh built, but not uploaded to GPU yet **/
	private final AtomicReference<Geometry> pendingGeometry = new AtomicReference<>();
	
	/** the last mesh built (guarded by params) **/
	private Geometry lastBuilt = null;
	
	/** new vertex colors for a built mesh, not uploaded yet **/
	private static final class PendingColors
	{
		final Geometry geometry;
		final ByteBuffer colors;
		
		PendingColors(final Geometry geometry, final ByteBuffer colors)
		{
			this.geometry = geometry;
			this.colors = colors;
		}
	}
	
	private final AtomicReference<PendingColors> pendingColors = new AtomicReference<>();
	
	/** mesh on the GPU side (rendering thread only) **/
	private Geometry appliedGeometry = null;
	
	/** whether the mesh on the GPU side has vertex colors (rendering thread only) **/
	private boolean bAppliedColors = false;
	
	private boolean bTransparentNodes = false;
	
	public SkeletonShape(final SkeletonData data_)
	{
		super( (Mesh) null );
		visRender = new VisMesh();
		nodesRender.setShade( VisSpots.SHADE_INDIVIDUAL );
		setSkeletonData( data_ );
	}
	
	public SkeletonShape(final SkeletonData data_, final String sName_)
	{
		this( data_ );
		setName( sName_ );
	}
	
	/** replaces the skeleton geometry. Builds the mesh on the calling thread. **/
	public void setSkeletonData(final SkeletonData data_)
	{
		if(data_ == null)
		{
			throw new IllegalArgumentException("Skeleton data cannot be null.");
		}
		synchronized(params)
		{
			data = data_;
			rebuild();
		}
	}
	
	public SkeletonData getSkeletonData()
	{
		synchronized(params)
		{
			return data;
		}
	}
	
	/** must hold params lock **/
	private void rebuild()
	{
		final Geometry geom = SkeletonMeshBuilder.build( data, params.copy() );
		boundBox = geom.bounds;
		bTransparentNodes = geom.bTransparentNodes;
		lastBuilt = geom;
		//colors computed for an older mesh are not valid anymore
		pendingColors.set( null );
		pendingGeometry.set( geom );
		rebuildNodes();
		defineTransparency();
	}
	
	/** must hold params lock **/
	private void rebuildNodes()
	{
		if(params.bNodes)
		{
			pendingNodes.set( SkeletonMeshBuilder.buildNodes( data, params, isNodeColorsWanted() ) );
		}
		else
		{
			pendingNodes.set( NO_NODES );
		}
	}
	
	/**
	 * Changes colors of some branches without rebuilding the mesh (fast). 
	 * Can be called from any thread, the colors are uploaded at the next repaint.
	 * @param colors branch id → ARGB: one value for the whole branch, one per node, 
	 * or null to use the shape color for that branch. Unknown ids are ignored.
	 */
	public void setBranchColors(final Map<Integer, int[]> colors)
	{
		synchronized(params)
		{
			data = data.withBranchColors( colors );
			final Colors newColors = SkeletonMeshBuilder.fillColors( data, lastBuilt.layout, params.defaultARGB );
			if(newColors == null)
			{
				//no branch has colors anymore
				rebuild();
				return;
			}
			bTransparentNodes = newColors.bTransparent;
			pendingColors.set( new PendingColors( lastBuilt, newColors.rgba ) );
			if(params.bNodes)
			{
				rebuildNodes();
			}
			defineTransparency();
		}
	}
	
	/** one color (ARGB) for a whole branch, see {@link #setBranchColors(Map)} **/
	public void setBranchColor(final int branchId, final int argb)
	{
		setBranchColors( Collections.singletonMap( branchId, new int[] {argb} ) );
	}
	
	/** 
	 * {@link #RENDER_TUBES} or {@link #RENDER_LINES}. Lines do not build a tube mesh,
	 * so they are faster to build and lighter for very large skeletons. Rebuilds the geometry.
	 */
	public void setSkeletonRenderMode(final int nMode)
	{
		if(nMode != RENDER_TUBES && nMode != RENDER_LINES)
		{
			throw new IllegalArgumentException("Unknown skeleton render mode " + nMode);
		}
		synchronized(params)
		{
			if(params.bLines == (nMode == RENDER_LINES))
				return;
			params.bLines = nMode == RENDER_LINES;
			rebuild();
		}
	}
	
	public int getSkeletonRenderMode()
	{
		synchronized(params)
		{
			return params.bLines ? RENDER_LINES : RENDER_TUBES;
		}
	}
	
	/** width of centre lines in pixels (lines mode) **/
	public void setLineWidth(final float fWidth)
	{
		linesRender.setLineWidth( fWidth );
	}
	
	public float getLineWidth()
	{
		return linesRender.getLineWidth();
	}
	
	/** draws a sphere at each node (diameter: see {@link #setNodeScale(double)}), with the node colors **/
	public void setShowNodes(final boolean bShow)
	{
		synchronized(params)
		{
			if(params.bNodes == bShow)
				return;
			params.bNodes = bShow;
			rebuildNodes();
		}
	}
	
	public boolean isNodesShown()
	{
		synchronized(params)
		{
			return params.bNodes;
		}
	}
	
	/** node sphere radius = node radius (after radius scale, see {@link #setRadiusScale(double)}) times this. Default 1.5. **/
	public void setNodeScale(final double dScale)
	{
		synchronized(params)
		{
			if(params.nodeScale == dScale)
				return;
			params.nodeScale = dScale;
			if(params.bNodes)
			{
				rebuildNodes();
			}
		}
	}
	
	public double getNodeScale()
	{
		synchronized(params)
		{
			return params.nodeScale;
		}
	}
	
	/** number of sides of the tubes (3 or more), rebuilds the mesh **/
	public void setTubeSides(final int nSides)
	{
		synchronized(params)
		{
			if(params.nTubeSides == Math.max( 3, nSides ))
				return;
			params.nTubeSides = Math.max( 3, nSides );
			rebuild();
		}
	}
	
	public int getTubeSides()
	{
		synchronized(params)
		{
			return params.nTubeSides;
		}
	}
	
	/** multiplier of all radii, rebuilds the mesh **/
	public void setRadiusScale(final double dScale)
	{
		synchronized(params)
		{
			if(params.radiusScale == dScale)
				return;
			params.radiusScale = dScale;
			rebuild();
		}
	}
	
	public double getRadiusScale()
	{
		synchronized(params)
		{
			return params.radiusScale;
		}
	}
	
	/** if false, node radii are ignored and all tubes get the default radius. Rebuilds the mesh. **/
	public void setUseRadii(final boolean bUse)
	{
		synchronized(params)
		{
			if(params.bUseRadii == bUse)
				return;
			params.bUseRadii = bUse;
			rebuild();
		}
	}
	
	public boolean isRadiiUsed()
	{
		synchronized(params)
		{
			return params.bUseRadii;
		}
	}
	
	/** Radius (world units) of nodes without a radius. 
	 *  NaN (default) picks it from the data: the median node radius, 
	 *  or half of the median node spacing. Rebuilds the mesh. **/
	public void setDefaultRadius(final double dRadius)
	{
		synchronized(params)
		{
			params.defaultRadius = dRadius;
			rebuild();
		}
	}
	
	public double getDefaultRadius()
	{
		synchronized(params)
		{
			return params.defaultRadius;
		}
	}
	
	/** whether node colors (if the data has them) are used instead of the shape color **/
	public void setUseNodeColors(final boolean bUse)
	{
		synchronized(params)
		{
			if(((VisMesh)visRender).getUseVertexColors() == bUse)
				return;
			((VisMesh)visRender).useVertexColors( bUse );
			if(params.bNodes)
			{
				rebuildNodes();
			}
			defineTransparency();
		}
	}
	
	/** true if node colors are shown (the data has them and they are switched on) **/
	public boolean isNodeColorsUsed()
	{
		final SkeletonData d = data;
		return isNodeColorsWanted() && d != null && d.hasColors();
	}
	
	/** the setting: show node colors when the data has them (on by default) **/
	public boolean isNodeColorsWanted()
	{
		return ((VisMesh)visRender).getUseVertexColors();
	}
	
	@Override
	void defineTransparency()
	{
		super.defineTransparency();
		if(isLines())
		{
			//no silhouette for lines
			bTransparent = getColor().getAlpha() < BasicShape.TRANSPARENCY_THRESHOLD;
		}
		if(bTransparentNodes && isNodeColorsUsed())
		{
			bTransparent = true;
		}
	}
	
	private boolean isLines()
	{
		//no lock: it is read on the rendering thread
		return params.bLines;
	}
	
	/** drawn as centre lines without node spheres (no lock, it is read on the rendering thread) **/
	public boolean isLinesOnly()
	{
		return params.bLines && !params.bNodes;
	}
	
	@Override
	public void draw( final GL3 gl, final Matrix4fc pvm, final Matrix4fc vm, final int[] screen_size , final int nTimePoint_, final AlphaType alphaType)
	{
		//new geometry: hand it to the renderer (we are on the rendering thread now)
		final VisMesh visMesh = (VisMesh)visRender;
		final Geometry geom = pendingGeometry.getAndSet( null );
		if(geom != null)
		{
			if(geom.lines != null)
			{
				linesRender.setData( geom.lines, geom.lineSteps, geom.colors );
				//drop the tubes
				visMesh.releaseGPU( gl );
				visMesh.setMeshData( null, null );
			}
			else
			{
				visMesh.setMeshData( geom.mesh, geom.colors );
				linesRender.releaseGPU( gl );
				linesRender.clearData();
			}
			appliedGeometry = geom;
			bAppliedColors = geom.colors != null;
		}
		//new colors only (if they were made for the geometry we have)
		final PendingColors pc = pendingColors.getAndSet( null );
		if(pc != null && pc.geometry == appliedGeometry)
		{
			if(appliedGeometry.lines != null)
			{
				linesRender.updateColors( gl, pc.colors );
			}
			else if(bAppliedColors)
			{
				visMesh.updateVertexColors( gl, pc.colors );
			}
			else
			{
				visMesh.setMeshData( appliedGeometry.mesh, pc.colors );
			}
			bAppliedColors = true;
		}
		//new nodes
		final Nodes nodes = pendingNodes.getAndSet( null );
		if(nodes != null)
		{
			//buffer layout depends on colors present, start anew
			nodesRender.releaseGPU( gl );
			if(nodes == NO_NODES || nodes.size() == 0)
			{
				bNodesApplied = false;
				nodesRender.setSpots( new float[0], null, null );
			}
			else
			{
				nodesRender.setSpots( nodes.xyz, nodes.diameters, nodes.rgba );
				bNodesApplied = true;
			}
		}
		
		if(appliedGeometry != null && appliedGeometry.lines != null)
		{
			if(isShownAt( nTimePoint_ ))
			{
				syncState( linesRender );
				linesRender.setColor( visMesh.getColor() );
				linesRender.setUseColors( isNodeColorsWanted() );
				linesRender.draw( gl, pvm, vm, screen_size, nTimePoint_, alphaType );
			}
		}
		else
		{
			super.draw( gl, pvm, vm, screen_size, nTimePoint_, alphaType );
		}
		
		if(bNodesApplied && isShownAt( nTimePoint_ ))
		{
			syncState( nodesRender );
			final Color c = visMesh.getColor();
			nodesRender.setColor( c );
			//per-node colors ignore the color alpha, so the shape opacity goes here
			nodesRender.setExtraAlphaCoefficient( nodesRender.hasColors() ? c.getAlpha() / 255.0f : 1.0f );
			nodesRender.draw( gl, pvm, vm, screen_size, nTimePoint_, alphaType );
		}
	}
	
	private boolean isShownAt(final int nTimePoint_)
	{
		return bVisible && (nTimePoint < 0 || nTimePoint == nTimePoint_);
	}
	
	/** same clipping and transform as the mesh renderer **/
	private void syncState(final AbstractClipTransformVis vis)
	{
		final VisMesh visMesh = (VisMesh)visRender;
		vis.setClipState( visMesh.getClipState() );
		final FinalRealInterval clip = visMesh.getClipInterval();
		if(clip != null)
			vis.setClipInterval( clip );
		final AffineTransform3D t = new AffineTransform3D();
		visMesh.getClipTransform( t );
		vis.setClipTransform( t );
		visMesh.getTransform( t );
		vis.setTransform( t );
	}
	
	@Override
	public void reload()
	{
		super.reload();
		linesRender.reload();
		nodesRender.reload();
	}
	
	@Override
	public void releaseGPU(final GL3 gl)
	{
		super.releaseGPU( gl );
		linesRender.releaseGPU( gl );
		nodesRender.releaseGPU( gl );
	}
	
	/** node radius as drawn, in the skeleton's own coordinates (before its transform) **/
	public interface DrawnRadii
	{
		double radius(SkeletonData.Branch branch, int node);
	}
	
	/** the radii as the tubes are drawn now (radius scale, default and automatic radius), for picking **/
	public DrawnRadii getDrawnRadii()
	{
		final Params p;
		final SkeletonData d;
		synchronized(params)
		{
			p = params.copy();
			d = data;
		}
		final double defaultR = SkeletonMeshBuilder.defaultRadius( d, p );
		return (br, node) -> SkeletonMeshBuilder.nodeRadius( br, node, p, defaultR );
	}

	@Override
	public String toString()
	{
		if(sName.equals( "" ))
		{
			if(nTimePoint < 0)
			{
				return "skeleton" + this.hashCode();
			}
			return "skeleton_t" + Integer.toString( nTimePoint ) + "_" + this.hashCode();
		}
		return sName;
	}
}
