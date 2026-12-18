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

import java.util.concurrent.atomic.AtomicReference;

import com.jogamp.opengl.GL3;

import net.imglib2.mesh.Mesh;

import org.joml.Matrix4fc;

import bvb.scene.VisMesh;
import bvb.shapes.SkeletonMeshBuilder.Geometry;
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
	private SkeletonData data;
	
	private final Params params = new Params();
	
	/** mesh built, but not uploaded to GPU yet **/
	private final AtomicReference<Geometry> pendingGeometry = new AtomicReference<>();
	
	private boolean bTransparentNodes = false;
	
	public SkeletonShape(final SkeletonData data_)
	{
		super( (Mesh) null );
		visRender = new VisMesh();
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
		pendingGeometry.set( geom );
		defineTransparency();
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
		((VisMesh)visRender).useVertexColors( bUse );
		defineTransparency();
	}
	
	/** true if node colors are shown (the data has them and they are switched on) **/
	public boolean isNodeColorsUsed()
	{
		return ((VisMesh)visRender).isVertexColorUsed();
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
		if(bTransparentNodes && data != null && data.hasColors() && ((VisMesh)visRender).isVertexColorUsed())
		{
			bTransparent = true;
		}
	}
	
	@Override
	public void draw( final GL3 gl, final Matrix4fc pvm, final Matrix4fc vm, final int[] screen_size , final int nTimePoint_, final AlphaType alphaType)
	{
		//new geometry: hand it to the renderer (we are on the rendering thread now)
		final Geometry geom = pendingGeometry.getAndSet( null );
		if(geom != null)
		{
			((VisMesh)visRender).setMeshData( geom.mesh, geom.colors );
		}
		super.draw( gl, pvm, vm, screen_size, nTimePoint_, alphaType );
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
