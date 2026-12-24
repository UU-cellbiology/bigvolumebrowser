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

import com.jogamp.opengl.GL3;

import net.imglib2.RealInterval;
import net.imglib2.realtransform.AffineTransform3D;

import org.joml.Matrix4fc;

import bvvpg.source.converters.Clippable3D;

public interface BasicShape extends Clippable3D
{
	
	public static final int TRANSPARENCY_THRESHOLD = 250;
	
	public enum AlphaType {
		OPAQUE(0),        // max(sx, sy, sz)
		OIT(1),        // mean (sx, sy, sz)
		ALPHA_OVER(2);  // cbrt(sx * sy * sz) 
		
		private final int id;
		
		AlphaType(int id) {
	        this.id = id;
	    }

	    public int getId() {
	        return id;
	    }
	    
		public static AlphaType fromId(int id) 
		{
		    for (AlphaType type : values()) {
		        if (type.getId() == id) {
		            return type;
		        }
		    }
		    throw new IllegalArgumentException("Unknown RenderType ID: " + id);
		}
    }
	
	/** method to draw GPU primitives **/
	public void draw( final GL3 gl, final Matrix4fc pvm,  final Matrix4fc vm, final int [] screen_size, final int nTimePoint, final AlphaType alphaType);

	/** method required to reload GPU shader/primitives 
	 * during BVV restart **/
	public void reload();
	
	/** switch visibility **/
	public void setVisible(boolean bVisible_);
	
	/**report visibility **/
	public boolean isVisible();
	
	/** report transparency of the shape **/
	public boolean isTransparent();
	
	/** returns bounding box with applied transform **/
	public RealInterval boundingBox();
	
	/** returns bounding box without applied transform **/
	public RealInterval boundingBoxNotTransformed();
	
	public void setTimePoint(final int nTP);
	
	public int getTimePoint();	

	public void getTransform(final AffineTransform3D t);
	
	public void setTransform(final AffineTransform3D t);	
	
	public void setName(String sName_);
	
	/** frees GPU resources of the shape. BVB calls it from the rendering thread 
	 * after the shape was removed from the scene. 
	 * @param gl opengl context**/
	default void releaseGPU(final GL3 gl) {}


}
